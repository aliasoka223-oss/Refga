package com.example.storage

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.local.PostEntity
import com.example.data.local.RecordingEntity
import com.example.data.local.VideoLectureEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class StorageFileItem(
    val name: String,
    val uriString: String,
    val isDirectory: Boolean,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val relativePath: String
)

data class StorageUsageStats(
    val totalBytes: Long,
    val audioBytes: Long,
    val videoBytes: Long,
    val backupBytes: Long,
    val fileCount: Int,
    val isSafConfigured: Boolean,
    val safPermissionLost: Boolean = false
)

data class PendingIncompleteRecording(
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val createdAt: Long
)

data class VerifiedRestorePackage(
    val manifestJson: String,
    val restoredUriOverrides: Map<String, String>,
    val restoredMediaCount: Int
)

data class SavedPublicVideoResult(
    val uriString: String,
    val fileName: String,
    val sizeBytes: Long,
    val displayFolder: String
)

class RafiqStorageManager(private val context: Context) {

    companion object {
        const val ROOT_FOLDER = "رفيق الشيخ"
        const val BOOKS_FOLDER = "الكتب"
        const val BOOK_AUDIO_SUBFOLDER = "الدروس الصوتية"
        const val BOOK_VIDEO_SUBFOLDER = "الفيديوهات"
        const val SERIES_FOLDER = "الدروس العامة"
        const val AUDIO_LECTURES_FOLDER = "المحاضرات الصوتية"
        const val VIDEO_LECTURES_FOLDER = "المحاضرات المرئية"
        const val POSTS_FOLDER = "المنشورات"
        const val BACKUPS_FOLDER = "النسخ الاحتياطية"

        private const val STREAM_BUFFER_SIZE = 64 * 1024
    }

    private fun getLocalRootDir(): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, ROOT_FOLDER).apply { if (!exists()) mkdirs() }
    }

    fun getPendingRecordingsDir(): File {
        return File(context.filesDir, "active_recordings").apply { if (!exists()) mkdirs() }
    }

    fun getPendingVideoDir(): File {
        return File(context.filesDir, "pending_video_recordings").apply { if (!exists()) mkdirs() }
    }

    fun getAvailableStorageBytes(targetDir: File = context.filesDir): Long {
        return runCatching {
            val checkPath = if (targetDir.exists()) targetDir else context.filesDir
            val stat = StatFs(checkPath.absolutePath)
            if (stat.totalBytes > 0L) stat.availableBytes else Long.MAX_VALUE
        }.getOrDefault(Long.MAX_VALUE)
    }

    fun listIncompletePendingRecordings(excludeFilePath: String? = null): List<PendingIncompleteRecording> {
        val dir = getPendingRecordingsDir()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".m4a") && it.length() > 128L && it.absolutePath != excludeFilePath }
            ?.map { file ->
                val (dur, _) = extractMediaMetadata(Uri.fromFile(file))
                PendingIncompleteRecording(
                    filePath = file.absolutePath,
                    fileName = file.name,
                    sizeBytes = file.length(),
                    durationMs = dur,
                    createdAt = file.lastModified()
                )
            }
            ?.sortedByDescending { it.createdAt }
            ?: emptyList()
    }

    fun hasValidSafPermission(treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        val hasPersisted = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
        if (!hasPersisted) return false
        return runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(uri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(uri, treeDocId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { it.moveToFirst() } == true
        }.getOrDefault(false)
    }

    suspend fun ensureBaseFolders(
        treeUriString: String?,
        bookFolders: List<String> = emptyList(),
        seriesFolders: List<String> = emptyList()
    ) = withContext(Dispatchers.IO) {
        val localRoot = getLocalRootDir()
        val booksDir = File(localRoot, BOOKS_FOLDER).apply { mkdirs() }
        val seriesDir = File(localRoot, SERIES_FOLDER).apply { mkdirs() }
        File(localRoot, AUDIO_LECTURES_FOLDER).mkdirs()
        File(localRoot, VIDEO_LECTURES_FOLDER).mkdirs()
        File(localRoot, POSTS_FOLDER).mkdirs()
        File(localRoot, BACKUPS_FOLDER).mkdirs()
        bookFolders.forEach { folder ->
            val bookDir = File(booksDir, sanitize(folder)).apply { mkdirs() }
            File(bookDir, BOOK_AUDIO_SUBFOLDER).mkdirs()
            File(bookDir, BOOK_VIDEO_SUBFOLDER).mkdirs()
        }
        seriesFolders.forEach { File(seriesDir, sanitize(it)).mkdirs() }

        val treeUri = parseValidTreeUri(treeUriString) ?: return@withContext
        runCatching {
            val rootDoc = getOrCreateRafiqRootSaf(treeUri) ?: return@runCatching
            val safBooks = findOrCreateSafDir(treeUri, rootDoc, BOOKS_FOLDER)
            val safSeries = findOrCreateSafDir(treeUri, rootDoc, SERIES_FOLDER)
            findOrCreateSafDir(treeUri, rootDoc, AUDIO_LECTURES_FOLDER)
            findOrCreateSafDir(treeUri, rootDoc, VIDEO_LECTURES_FOLDER)
            findOrCreateSafDir(treeUri, rootDoc, POSTS_FOLDER)
            findOrCreateSafDir(treeUri, rootDoc, BACKUPS_FOLDER)
            if (safBooks != null) {
                bookFolders.forEach { folder ->
                    val bookDoc = findOrCreateSafDir(treeUri, safBooks, sanitize(folder))
                    if (bookDoc != null) {
                        findOrCreateSafDir(treeUri, bookDoc, BOOK_AUDIO_SUBFOLDER)
                        findOrCreateSafDir(treeUri, bookDoc, BOOK_VIDEO_SUBFOLDER)
                    }
                }
            }
            if (safSeries != null) {
                seriesFolders.forEach { findOrCreateSafDir(treeUri, safSeries, sanitize(it)) }
            }
        }
    }

    suspend fun saveFileToRelativeFolder(
        sourceFile: File,
        relativeSubfolder: String,
        fileName: String,
        mimeType: String,
        treeUriString: String?
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        val cleanName = ensureExtension(sanitize(fileName), mimeType)
        val treeUri = parseValidTreeUri(treeUriString)
        if (treeUri != null) {
            val safUri = runCatching {
                val targetDirUri = resolveRelativeSafDir(treeUri, relativeSubfolder)
                if (targetDirUri != null) {
                    val uniqueName = resolveUniqueSafFileName(treeUri, targetDirUri, cleanName)
                    val docUri = DocumentsContract.createDocument(
                        context.contentResolver,
                        targetDirUri,
                        mimeType,
                        uniqueName
                    )
                    if (docUri != null) {
                        context.contentResolver.openOutputStream(docUri)?.use { out ->
                            BufferedInputStream(FileInputStream(sourceFile), STREAM_BUFFER_SIZE).use { input ->
                                input.copyTo(out, bufferSize = STREAM_BUFFER_SIZE)
                            }
                        }
                        docUri
                    } else null
                } else null
            }.getOrNull()

            if (safUri != null && verifyUriExistsAndReadable(safUri.toString())) {
                val size = queryUriSize(safUri).takeIf { it > 0L } ?: sourceFile.length()
                return@withContext safUri.toString() to size
            }
        }

        val targetDir = resolveLocalDir(relativeSubfolder)
        val destFile = resolveUniqueLocalFile(targetDir, cleanName)
        BufferedInputStream(FileInputStream(sourceFile), STREAM_BUFFER_SIZE).use { input ->
            BufferedOutputStream(FileOutputStream(destFile), STREAM_BUFFER_SIZE).use { output ->
                input.copyTo(output, bufferSize = STREAM_BUFFER_SIZE)
            }
        }
        MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
        return@withContext Uri.fromFile(destFile).toString() to destFile.length()
    }

    suspend fun copySourceUriToRelativeFolder(
        sourceUri: Uri,
        relativeSubfolder: String,
        preferredFileName: String?,
        mimeType: String,
        treeUriString: String?
    ): Triple<String, String, Long> = withContext(Dispatchers.IO) {
        val detectedName = preferredFileName?.takeIf { it.isNotBlank() }
            ?: queryDisplayName(sourceUri)
            ?: "ملف_${System.currentTimeMillis()}"
        val cleanName = ensureExtension(sanitize(detectedName), mimeType)
        val treeUri = parseValidTreeUri(treeUriString)

        if (treeUri != null) {
            val safResult = runCatching {
                val targetDirUri = resolveRelativeSafDir(treeUri, relativeSubfolder)
                if (targetDirUri != null) {
                    val uniqueName = resolveUniqueSafFileName(treeUri, targetDirUri, cleanName)
                    val docUri = DocumentsContract.createDocument(
                        context.contentResolver,
                        targetDirUri,
                        mimeType,
                        uniqueName
                    )
                    if (docUri != null) {
                        context.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
                            BufferedInputStream(rawIn, STREAM_BUFFER_SIZE).use { input ->
                                context.contentResolver.openOutputStream(docUri)?.use { rawOut ->
                                    BufferedOutputStream(rawOut, STREAM_BUFFER_SIZE).use { out ->
                                        input.copyTo(out, bufferSize = STREAM_BUFFER_SIZE)
                                    }
                                }
                            }
                        }
                        val size = queryUriSize(docUri)
                        if (size > 0L && verifyUriExistsAndReadable(docUri.toString())) {
                            Triple(docUri.toString(), uniqueName, size)
                        } else null
                    } else null
                } else null
            }.getOrNull()
            if (safResult != null) return@withContext safResult
        }

        val targetDir = resolveLocalDir(relativeSubfolder)
        val destFile = resolveUniqueLocalFile(targetDir, cleanName)
        context.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
            BufferedInputStream(rawIn, STREAM_BUFFER_SIZE).use { input ->
                BufferedOutputStream(FileOutputStream(destFile), STREAM_BUFFER_SIZE).use { output ->
                    input.copyTo(output, bufferSize = STREAM_BUFFER_SIZE)
                }
            }
        } ?: throw IllegalStateException("تعذر فتح الملف الأصلي")

        MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
        return@withContext Triple(Uri.fromFile(destFile).toString(), destFile.name, destFile.length())
    }

    suspend fun saveRecordedVideoToPublicFolder(
        sourceFile: File,
        fileName: String,
        treeUriString: String?,
        explicitTargetUri: Uri? = null
    ): SavedPublicVideoResult = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            throw IllegalStateException("ملف الفيديو المصوّر غير موجود أو فارغ")
        }

        val requiredBytes = sourceFile.length() + 4L * 1024L * 1024L
        val availableBytes = getAvailableStorageBytes(
            context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        )
        if (availableBytes < requiredBytes) {
            throw IllegalStateException("مساحة التخزين غير كافية لإتمام الحفظ؛ فرّغ مساحة ثم أعد المحاولة دون فقدان التسجيل.")
        }

        val cleanName = ensureExtension(sanitize(fileName), "video/mp4")

        if (explicitTargetUri != null) {
            context.contentResolver.openOutputStream(explicitTargetUri)?.use { rawOut ->
                BufferedInputStream(FileInputStream(sourceFile), STREAM_BUFFER_SIZE).use { input ->
                    BufferedOutputStream(rawOut, STREAM_BUFFER_SIZE).use { out ->
                        input.copyTo(out, bufferSize = STREAM_BUFFER_SIZE)
                    }
                }
            } ?: throw IllegalStateException("تعذر الكتابة إلى المجلد المحدد")
            if (!verifyUriExistsAndReadable(explicitTargetUri.toString())) {
                throw IllegalStateException("فشل التحقق من قراءة ملف الفيديو بعد الحفظ")
            }
            val size = queryUriSize(explicitTargetUri).takeIf { it > 0L } ?: sourceFile.length()
            return@withContext SavedPublicVideoResult(
                uriString = explicitTargetUri.toString(),
                fileName = queryDisplayName(explicitTargetUri) ?: cleanName,
                sizeBytes = size,
                displayFolder = "$ROOT_FOLDER/$VIDEO_LECTURES_FOLDER"
            )
        }

        val treeUri = parseValidTreeUri(treeUriString)
        if (treeUri != null) {
            val safUri = runCatching {
                val targetDirUri = resolveRelativeSafDir(treeUri, VIDEO_LECTURES_FOLDER)
                if (targetDirUri != null) {
                    val uniqueName = resolveUniqueSafFileName(treeUri, targetDirUri, cleanName)
                    val docUri = DocumentsContract.createDocument(
                        context.contentResolver,
                        targetDirUri,
                        "video/mp4",
                        uniqueName
                    )
                    if (docUri != null) {
                        context.contentResolver.openOutputStream(docUri)?.use { rawOut ->
                            BufferedInputStream(FileInputStream(sourceFile), STREAM_BUFFER_SIZE).use { input ->
                                BufferedOutputStream(rawOut, STREAM_BUFFER_SIZE).use { out ->
                                    input.copyTo(out, bufferSize = STREAM_BUFFER_SIZE)
                                }
                            }
                        } ?: throw IllegalStateException("تعذر فتح ملف الوجهة")
                        if (verifyUriExistsAndReadable(docUri.toString())) {
                            val size = queryUriSize(docUri).takeIf { it > 0L } ?: sourceFile.length()
                            SavedPublicVideoResult(
                                uriString = docUri.toString(),
                                fileName = uniqueName,
                                sizeBytes = size,
                                displayFolder = "$ROOT_FOLDER/$VIDEO_LECTURES_FOLDER"
                            )
                        } else {
                            runCatching { DocumentsContract.deleteDocument(context.contentResolver, docUri) }
                            null
                        }
                    } else null
                } else null
            }.getOrNull()

            if (safUri != null) return@withContext safUri
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val publicRelativePath = "${Environment.DIRECTORY_MOVIES}/$ROOT_FOLDER/$VIDEO_LECTURES_FOLDER"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, cleanName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, publicRelativePath)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val mediaUri = context.contentResolver.insert(collection, values)
                ?: throw IllegalStateException("تعذر إنشاء ملف الفيديو في مجلد التخزين العام")

            try {
                context.contentResolver.openOutputStream(mediaUri)?.use { rawOut ->
                    BufferedInputStream(FileInputStream(sourceFile), STREAM_BUFFER_SIZE).use { input ->
                        BufferedOutputStream(rawOut, STREAM_BUFFER_SIZE).use { out ->
                            input.copyTo(out, bufferSize = STREAM_BUFFER_SIZE)
                        }
                    }
                } ?: throw IllegalStateException("تعذر الكتابة إلى ملف الفيديو في مجلد التخزين العام")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(mediaUri, doneValues, null, null)

                if (!verifyUriExistsAndReadable(mediaUri.toString())) {
                    throw IllegalStateException("فشل التحقق من ملف الفيديو المحفوظ")
                }
                val finalSize = queryUriSize(mediaUri).takeIf { it > 0L } ?: sourceFile.length()
                val actualName = queryDisplayName(mediaUri) ?: cleanName
                return@withContext SavedPublicVideoResult(
                    uriString = mediaUri.toString(),
                    fileName = actualName,
                    sizeBytes = finalSize,
                    displayFolder = "$ROOT_FOLDER/$VIDEO_LECTURES_FOLDER (${Environment.DIRECTORY_MOVIES})"
                )
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(mediaUri, null, null) }
                throw IllegalStateException(
                    e.localizedMessage ?: "فشل حفظ الفيديو في مجلد التخزين العام (تأكد من توفر مساحة كافية)",
                    e
                )
            }
        }

        val hasLegacyWrite = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasLegacyWrite) {
            throw SecurityException("يتطلب الحفظ في المجلد العام إذن التخزين أو اختيار مجلد عبر النظام")
        }

        @Suppress("DEPRECATION")
        val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val publicDir = File(moviesDir, "$ROOT_FOLDER/$VIDEO_LECTURES_FOLDER").apply {
            if (!exists() && !mkdirs()) {
                throw IllegalStateException("تعذر إنشاء مجلد $ROOT_FOLDER/$VIDEO_LECTURES_FOLDER في التخزين العام")
            }
        }
        val destFile = resolveUniqueLocalFile(publicDir, cleanName)
        try {
            BufferedInputStream(FileInputStream(sourceFile), STREAM_BUFFER_SIZE).use { input ->
                BufferedOutputStream(FileOutputStream(destFile), STREAM_BUFFER_SIZE).use { output ->
                    input.copyTo(output, bufferSize = STREAM_BUFFER_SIZE)
                }
            }
            if (!destFile.exists() || destFile.length() <= 0L) {
                throw IllegalStateException("تعذر التحقق من حجم ملف الفيديو المحفوظ")
            }
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf("video/mp4"), null)
            return@withContext SavedPublicVideoResult(
                uriString = Uri.fromFile(destFile).toString(),
                fileName = destFile.name,
                sizeBytes = destFile.length(),
                displayFolder = "$ROOT_FOLDER/$VIDEO_LECTURES_FOLDER (${Environment.DIRECTORY_MOVIES})"
            )
        } catch (e: Exception) {
            runCatching { if (destFile.exists()) destFile.delete() }
            throw IllegalStateException(e.localizedMessage ?: "فشل حفظ الفيديو في مجلد التخزين العام", e)
        }
    }

    fun verifyUriExistsAndReadable(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val file = uri.path?.let { File(it) } ?: return false
            file.exists() && file.isFile && file.length() > 0L
        } else {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArray(1)
                    stream.read(buf) > 0
                } ?: false
            }.getOrDefault(false)
        }
    }

    suspend fun writePostTextFile(post: PostEntity, treeUriString: String?) = withContext(Dispatchers.IO) {
        val fileName = "${sanitize(post.title)}.txt"
        val body = buildString {
            appendLine(post.title)
            appendLine("التصنيف: ${post.category} | الحالة: ${post.status.label}")
            appendLine("----------------------------------------")
            appendLine(post.content)
        }
        val tempFile = File(context.cacheDir, "post_${post.id}.txt").apply {
            writeText(body, Charsets.UTF_8)
        }
        runCatching {
            val localFile = File(resolveLocalDir(POSTS_FOLDER), fileName)
            localFile.writeText(body, Charsets.UTF_8)
            val treeUri = parseValidTreeUri(treeUriString)
            if (treeUri != null) {
                val postsDir = resolveRelativeSafDir(treeUri, POSTS_FOLDER)
                if (postsDir != null && findSafChildByName(treeUri, postsDir, fileName) == null) {
                    DocumentsContract.createDocument(context.contentResolver, postsDir, "text/plain", fileName)?.let { doc ->
                        context.contentResolver.openOutputStream(doc)?.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    }
                }
            }
        }
        tempFile.delete()
    }

    suspend fun createFullZipBackup(
        manifestJson: String,
        recordings: List<RecordingEntity>,
        videoLectures: List<VideoLectureEntity>,
        posts: List<PostEntity>,
        fileName: String,
        treeUriString: String?,
        explicitTargetUri: Uri? = null
    ): Pair<String, Int> = withContext(Dispatchers.IO) {
        val tempZip = File(context.cacheDir, "backup_tmp_${System.currentTimeMillis()}.zip")
        var packagedMediaCount = 0
        val checksumsArray = JSONArray()

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip), STREAM_BUFFER_SIZE)).use { zos ->
                // 1. Write manifest JSON
                zos.putNextEntry(ZipEntry("backup_manifest.json"))
                zos.write(manifestJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                // 2. Write Posts as readable .txt inside المنشورات/
                posts.forEach { post ->
                    val entryName = "$POSTS_FOLDER/${sanitize(post.title)}_${post.id.take(6)}.txt"
                    zos.putNextEntry(ZipEntry(entryName))
                    val text = "${post.title}\nالتصنيف: ${post.category}\nالحالة: ${post.status.label}\n\n${post.content}"
                    zos.write(text.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }

                // 3. Stream all audio/video files without loading full files into RAM
                val allMedia = buildList {
                    recordings.forEach { rec ->
                        add(MediaBackupEntry(rec.id, rec.relativeFolder, rec.fileName, rec.uriString))
                    }
                    videoLectures.forEach { vid ->
                        add(MediaBackupEntry(vid.id, vid.relativeFolder, vid.fileName, vid.uriString))
                    }
                }

                for (media in allMedia) {
                    val uri = runCatching { Uri.parse(media.uriString) }.getOrNull() ?: continue
                    val entryPath = "media/${media.id}/${sanitize(media.fileName)}"
                    val digest = MessageDigest.getInstance("SHA-256")
                    var byteCount = 0L
                    val opened = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { rawIn ->
                            zos.putNextEntry(ZipEntry(entryPath))
                            val buffer = ByteArray(STREAM_BUFFER_SIZE)
                            while (true) {
                                val read = rawIn.read(buffer)
                                if (read <= 0) break
                                zos.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                byteCount += read
                            }
                            zos.closeEntry()
                            true
                        } ?: false
                    }.getOrDefault(false)

                    if (opened && byteCount > 0L) {
                        packagedMediaCount++
                        checksumsArray.put(JSONObject().apply {
                            put("id", media.id)
                            put("entryPath", entryPath)
                            put("fileName", media.fileName)
                            put("relativeFolder", media.relativeFolder)
                            put("sizeBytes", byteCount)
                            put("sha256", digest.digest().joinToString("") { "%02x".format(it) })
                        })
                    }
                }

                zos.putNextEntry(ZipEntry("media_checksums.json"))
                zos.write(checksumsArray.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            if (explicitTargetUri != null) {
                context.contentResolver.openOutputStream(explicitTargetUri)?.use { rawOut ->
                    BufferedInputStream(FileInputStream(tempZip), STREAM_BUFFER_SIZE).use { input ->
                        BufferedOutputStream(rawOut, STREAM_BUFFER_SIZE).use { out ->
                            input.copyTo(out, bufferSize = STREAM_BUFFER_SIZE)
                        }
                    }
                } ?: throw IllegalStateException("تعذر الكتابة إلى الملف المحدد")
                return@withContext explicitTargetUri.toString() to packagedMediaCount
            }

            val (savedUri, savedSize) = saveFileToRelativeFolder(
                sourceFile = tempZip,
                relativeSubfolder = BACKUPS_FOLDER,
                fileName = fileName,
                mimeType = "application/zip",
                treeUriString = treeUriString
            )
            if (savedSize <= 0L) throw IllegalStateException("فشل التحقق من حجم ملف النسخة الاحتياطية")
            return@withContext savedUri to packagedMediaCount
        } finally {
            tempZip.delete()
        }
    }

    suspend fun verifyAndPrepareRestoreFromZip(
        zipUri: Uri,
        treeUriString: String?
    ): VerifiedRestorePackage = withContext(Dispatchers.IO) {
        val stagingDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            // 1. Extract ZIP safely into staging directory
            context.contentResolver.openInputStream(zipUri)?.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn, STREAM_BUFFER_SIZE)).use { zis ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) {
                            zis.closeEntry()
                            continue
                        }
                        val target = File(stagingDir, entry.name)
                        // Prevent zip-slip path traversal
                        if (!target.canonicalPath.startsWith(stagingDir.canonicalPath)) {
                            throw SecurityException("مسار غير آمن داخل النسخة الاحتياطية")
                        }
                        target.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(target), STREAM_BUFFER_SIZE).use { out ->
                            while (true) {
                                val count = zis.read(buffer)
                                if (count <= 0) break
                                out.write(buffer, 0, count)
                            }
                        }
                        zis.closeEntry()
                    }
                }
            } ?: throw IllegalStateException("تعذر فتح ملف النسخة الاحتياطية")

            // 2. Verify manifest exists and belongs to Rafiq Al-Sheikh
            val manifestFile = File(stagingDir, "backup_manifest.json")
            if (!manifestFile.exists()) {
                throw IllegalStateException("النسخة الاحتياطية تالفة: لا تحتوي على سجل البيانات")
            }
            val manifestJson = manifestFile.readText(Charsets.UTF_8)
            val root = JSONObject(manifestJson)
            if (root.optString("app") != "رفيق الشيخ") {
                throw IllegalStateException("هذا الملف لا يخص تطبيق رفيق الشيخ")
            }

            // 3. Verify integrity (existence, size, SHA-256) of all packaged media BEFORE modifying app data
            val checksumFile = File(stagingDir, "media_checksums.json")
            val verifiedEntries = mutableListOf<Triple<String, File, String>>() // id, stagedFile, relativeSubfolder
            if (checksumFile.exists()) {
                val array = JSONArray(checksumFile.readText(Charsets.UTF_8))
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val entryPath = obj.getString("entryPath")
                    val expectedSize = obj.getLong("sizeBytes")
                    val expectedSha = obj.getString("sha256")
                    val relativeFolder = obj.optString("relativeFolder", AUDIO_LECTURES_FOLDER)
                        .removePrefix("$ROOT_FOLDER/")

                    val stagedFile = File(stagingDir, entryPath)
                    if (!stagedFile.exists() || stagedFile.length() != expectedSize) {
                        throw IllegalStateException("فشل التحقق من سلامة أحد ملفات النسخة الاحتياطية")
                    }
                    val actualSha = computeSha256(stagedFile)
                    if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                        throw IllegalStateException("تلف في البصمة الرقمية لأحد الملفات داخل النسخة")
                    }
                    verifiedEntries.add(Triple(id, stagedFile, relativeFolder))
                }
            }

            // 4. All integrity checks passed! Now place verified media files into storage
            val restoredUris = mutableMapOf<String, String>()
            for ((id, stagedFile, relFolder) in verifiedEntries) {
                val mime = guessMimeType(stagedFile.name, false)
                val (destUri, _) = saveFileToRelativeFolder(
                    sourceFile = stagedFile,
                    relativeSubfolder = relFolder,
                    fileName = stagedFile.name,
                    mimeType = mime,
                    treeUriString = treeUriString
                )
                restoredUris[id] = destUri
            }

            VerifiedRestorePackage(
                manifestJson = manifestJson,
                restoredUriOverrides = restoredUris,
                restoredMediaCount = restoredUris.size
            )
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    suspend fun readTextFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("تعذر قراءة الملف")
    }

    suspend fun copyExistingFileToFolder(
        sourceUriString: String,
        fileName: String,
        mimeType: String,
        targetRelativeFolder: String,
        treeUriString: String?
    ): Pair<String, Long> {
        val uri = Uri.parse(sourceUriString)
        val (newUri, _, size) = copySourceUriToRelativeFolder(
            sourceUri = uri,
            relativeSubfolder = targetRelativeFolder,
            preferredFileName = fileName,
            mimeType = mimeType,
            treeUriString = treeUriString
        )
        return newUri to size
    }

    suspend fun listFolderContents(
        relativePath: String,
        treeUriString: String?
    ): List<StorageFileItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<StorageFileItem>()
        val seenKeys = mutableSetOf<String>()
        val treeUri = parseValidTreeUri(treeUriString)

        if (treeUri != null) {
            runCatching {
                val dirUri = resolveRelativeSafDir(treeUri, relativePath, createIfMissing = false)
                if (dirUri != null) {
                    val docId = DocumentsContract.getDocumentId(dirUri)
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                    val projection = arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED
                    )
                    context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                        val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                        val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                        while (cursor.moveToNext()) {
                            val childId = cursor.getString(idIdx)
                            val name = cursor.getString(nameIdx) ?: continue
                            val mime = cursor.getString(mimeIdx) ?: "application/octet-stream"
                            val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                            val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                            val mod = if (cursor.isNull(modIdx)) 0L else cursor.getLong(modIdx)
                            val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            val childRel = if (relativePath.isBlank()) name else "$relativePath/$name"
                            seenKeys.add("$isDir:$name")
                            results.add(
                                StorageFileItem(
                                    name = name,
                                    uriString = childUri.toString(),
                                    isDirectory = isDir,
                                    mimeType = mime,
                                    sizeBytes = size,
                                    lastModified = mod,
                                    relativePath = childRel
                                )
                            )
                        }
                    }
                }
            }
        }

        val localDir = resolveLocalDir(relativePath, createIfMissing = false)
        if (localDir.exists() && localDir.isDirectory) {
            localDir.listFiles()?.forEach { file ->
                val isDir = file.isDirectory
                val key = "$isDir:${file.name}"
                if (!seenKeys.contains(key)) {
                    val mime = guessMimeType(file.name, isDir)
                    val childRel = if (relativePath.isBlank()) file.name else "$relativePath/${file.name}"
                    results.add(
                        StorageFileItem(
                            name = file.name,
                            uriString = Uri.fromFile(file).toString(),
                            isDirectory = isDir,
                            mimeType = mime,
                            sizeBytes = if (isDir) 0L else file.length(),
                            lastModified = file.lastModified(),
                            relativePath = childRel
                        )
                    )
                }
            }
        }

        if (relativePath == VIDEO_LECTURES_FOLDER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val projection = arrayOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.MIME_TYPE,
                    MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.DATE_MODIFIED,
                    MediaStore.Video.Media.RELATIVE_PATH
                )
                val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
                val args = arrayOf("%$ROOT_FOLDER/$VIDEO_LECTURES_FOLDER%")
                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
                )?.use { c ->
                    val idIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val mimeIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                    val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val modIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                    while (c.moveToNext()) {
                        val name = c.getString(nameIdx) ?: continue
                        val key = "false:$name"
                        if (!seenKeys.contains(key)) {
                            seenKeys.add(key)
                            val mediaId = c.getLong(idIdx)
                            val uri = Uri.withAppendedPath(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                mediaId.toString()
                            )
                            val mime = c.getString(mimeIdx) ?: "video/mp4"
                            val size = if (c.isNull(sizeIdx)) 0L else c.getLong(sizeIdx)
                            val modMillis = if (c.isNull(modIdx)) 0L else c.getLong(modIdx) * 1000L
                            results.add(
                                StorageFileItem(
                                    name = name,
                                    uriString = uri.toString(),
                                    isDirectory = false,
                                    mimeType = mime,
                                    sizeBytes = size,
                                    lastModified = modMillis,
                                    relativePath = "$VIDEO_LECTURES_FOLDER/$name"
                                )
                            )
                        }
                    }
                }
            }
        }

        results.sortedWith(compareByDescending<StorageFileItem> { it.isDirectory }.thenByDescending { it.lastModified })
    }

    suspend fun computeStorageUsage(treeUriString: String?): StorageUsageStats = withContext(Dispatchers.IO) {
        var total = 0L
        var audio = 0L
        var video = 0L
        var backup = 0L
        var count = 0

        fun scanLocal(dir: File) {
            if (!dir.exists()) return
            dir.listFiles()?.forEach { file ->
                if (file.isDirectory) {
                    scanLocal(file)
                } else {
                    count++
                    val len = file.length()
                    total += len
                    val lower = file.name.lowercase()
                    when {
                        lower.endsWith(".json") || lower.endsWith(".zip") -> backup += len
                        lower.endsWith(".mp4") && (file.parentFile?.name == VIDEO_LECTURES_FOLDER || file.parentFile?.name == BOOK_VIDEO_SUBFOLDER) -> video += len
                        lower.endsWith(".mkv") || lower.endsWith(".mov") || lower.endsWith(".avi") || lower.endsWith(".webm") -> video += len
                        else -> audio += len
                    }
                }
            }
        }

        scanLocal(getLocalRootDir())

        val hasConfiguredUri = !treeUriString.isNullOrBlank()
        val validTreeUri = parseValidTreeUri(treeUriString)
        val permissionLost = hasConfiguredUri && validTreeUri == null

        if (validTreeUri != null) {
            runCatching {
                val rootSaf = resolveRelativeSafDir(validTreeUri, "", createIfMissing = false)
                if (rootSaf != null) {
                    fun scanSaf(dirUri: Uri, folderName: String) {
                        val docId = DocumentsContract.getDocumentId(dirUri)
                        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(validTreeUri, docId)
                        val projection = arrayOf(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE,
                            DocumentsContract.Document.COLUMN_SIZE
                        )
                        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                            val idIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                            val nameIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                            val mimeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                            val sizeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                            while (c.moveToNext()) {
                                val cId = c.getString(idIdx)
                                val cName = c.getString(nameIdx) ?: ""
                                val mime = c.getString(mimeIdx) ?: ""
                                val childUri = DocumentsContract.buildDocumentUriUsingTree(validTreeUri, cId)
                                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                    scanSaf(childUri, cName)
                                } else {
                                    count++
                                    val size = if (c.isNull(sizeIdx)) 0L else c.getLong(sizeIdx)
                                    total += size
                                    when {
                                        mime.startsWith("video/") || folderName == VIDEO_LECTURES_FOLDER || folderName == BOOK_VIDEO_SUBFOLDER -> video += size
                                        cName.endsWith(".json", ignoreCase = true) || cName.endsWith(".zip", ignoreCase = true) || folderName == BACKUPS_FOLDER -> backup += size
                                        else -> audio += size
                                    }
                                }
                            }
                        }
                    }
                    scanSaf(rootSaf, ROOT_FOLDER)
                }
            }
        }

        StorageUsageStats(
            totalBytes = total,
            audioBytes = audio,
            videoBytes = video,
            backupBytes = backup,
            fileCount = count,
            isSafConfigured = validTreeUri != null,
            safPermissionLost = permissionLost
        )
    }

    fun extractMediaMetadata(uri: Uri): Pair<Long, Long> {
        var durationMs = 0L
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durationMs = durStr?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        val size = queryUriSize(uri)
        return durationMs to size
    }

    fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            return uri.path?.let { File(it).name }
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    fun queryUriSize(uri: Uri): Long {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            return uri.path?.let { File(it).length() } ?: 0L
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else 0L
                } else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    fun getTreeDisplayName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        return if (docId != null) {
            val cleaned = docId.substringAfter(':', docId).ifBlank { "التخزين الرئيسي" }
            "$cleaned / $ROOT_FOLDER"
        } else {
            ROOT_FOLDER
        }
    }

    fun createShareIntent(uriString: String, mimeType: String, title: String): Intent {
        val shareUri = resolveSharableUri(Uri.parse(uriString))
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createOpenExternalIntent(uriString: String, mimeType: String): Intent {
        val viewUri = resolveSharableUri(Uri.parse(uriString))
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(viewUri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(FileInputStream(file), STREAM_BUFFER_SIZE).use { input ->
            val buf = ByteArray(STREAM_BUFFER_SIZE)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun resolveSharableUri(uri: Uri): Uri {
        return if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val file = File(requireNotNull(uri.path))
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            uri
        }
    }

    private fun parseValidTreeUri(treeUriString: String?): Uri? {
        if (!hasValidSafPermission(treeUriString)) return null
        return runCatching { Uri.parse(treeUriString) }.getOrNull()
    }

    private fun resolveLocalDir(relativeSubfolder: String, createIfMissing: Boolean = true): File {
        var dir = getLocalRootDir()
        if (relativeSubfolder.isNotBlank()) {
            relativeSubfolder.split("/").filter { it.isNotBlank() }.forEach { part ->
                dir = File(dir, sanitize(part))
            }
        }
        if (createIfMissing && !dir.exists()) dir.mkdirs()
        return dir
    }

    private fun resolveRelativeSafDir(
        treeUri: Uri,
        relativeSubfolder: String,
        createIfMissing: Boolean = true
    ): Uri? {
        var current = getOrCreateRafiqRootSaf(treeUri, createIfMissing) ?: return null
        if (relativeSubfolder.isBlank()) return current
        val parts = relativeSubfolder.split("/").filter { it.isNotBlank() }
        for (part in parts) {
            val next = if (createIfMissing) {
                findOrCreateSafDir(treeUri, current, sanitize(part))
            } else {
                findSafChildByName(treeUri, current, sanitize(part), dirsOnly = true)
            }
            if (next == null) return null
            current = next
        }
        return current
    }

    private fun getOrCreateRafiqRootSaf(treeUri: Uri, createIfMissing: Boolean = true): Uri? {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val treeDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val folderName = queryDisplayName(treeDocUri)
        if (folderName == ROOT_FOLDER) return treeDocUri
        return if (createIfMissing) {
            findOrCreateSafDir(treeUri, treeDocUri, ROOT_FOLDER)
        } else {
            findSafChildByName(treeUri, treeDocUri, ROOT_FOLDER, dirsOnly = true)
        }
    }

    private fun findOrCreateSafDir(treeUri: Uri, parentDocUri: Uri, dirName: String): Uri? {
        val existing = findSafChildByName(treeUri, parentDocUri, dirName, dirsOnly = true)
        if (existing != null) return existing
        return runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                dirName
            )
        }.getOrNull()
    }

    private fun findSafChildByName(
        treeUri: Uri,
        parentDocUri: Uri,
        name: String,
        dirsOnly: Boolean = false
    ): Uri? {
        val parentId = DocumentsContract.getDocumentId(parentDocUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        return runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (c.moveToNext()) {
                    val childName = c.getString(nameIdx)
                    val mime = c.getString(mimeIdx)
                    if (childName == name) {
                        if (!dirsOnly || mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(idIdx))
                        }
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun resolveUniqueSafFileName(treeUri: Uri, dirUri: Uri, desiredName: String): String {
        if (findSafChildByName(treeUri, dirUri, desiredName) == null) return desiredName
        val dotIdx = desiredName.lastIndexOf('.')
        val base = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
        val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""
        var counter = 2
        while (counter < 999) {
            val candidate = "${base}_$counter$ext"
            if (findSafChildByName(treeUri, dirUri, candidate) == null) return candidate
            counter++
        }
        return "${base}_${System.currentTimeMillis()}$ext"
    }

    private fun resolveUniqueLocalFile(dir: File, desiredName: String): File {
        val first = File(dir, desiredName)
        if (!first.exists()) return first
        val dotIdx = desiredName.lastIndexOf('.')
        val base = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
        val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""
        var counter = 2
        while (counter < 999) {
            val candidate = File(dir, "${base}_$counter$ext")
            if (!candidate.exists()) return candidate
            counter++
        }
        return File(dir, "${base}_${System.currentTimeMillis()}$ext")
    }

    private fun ensureExtension(name: String, mimeType: String): String {
        val lower = name.lowercase()
        val hasKnownExt = listOf(".m4a", ".mp3", ".aac", ".wav", ".ogg", ".opus", ".mp4", ".mkv", ".mov", ".webm", ".json", ".zip", ".txt")
            .any { lower.endsWith(it) }
        if (hasKnownExt) return name
        return when {
            mimeType == "application/zip" -> "$name.zip"
            mimeType == "application/json" -> "$name.json"
            mimeType == "text/plain" -> "$name.txt"
            mimeType.startsWith("video/") -> "$name.mp4"
            else -> "$name.m4a"
        }
    }

    private fun guessMimeType(name: String, isDir: Boolean): String {
        if (isDir) return DocumentsContract.Document.MIME_TYPE_DIR
        val lower = name.lowercase()
        return when {
            lower.endsWith(".m4a") || lower.endsWith(".aac") -> "audio/mp4"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".ogg") || lower.endsWith(".opus") -> "audio/ogg"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".zip") -> "application/zip"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".txt") -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    private fun sanitize(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim('.')
        return cleaned.ifBlank { "مجلد" }
    }

    private data class MediaBackupEntry(
        val id: String,
        val relativeFolder: String,
        val fileName: String,
        val uriString: String
    )
}
