package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.BookLessonEntity
import com.example.data.local.PostEntity
import com.example.data.local.RecordingEntity
import com.example.data.local.VideoLectureEntity
import com.example.data.model.MediaType
import com.example.data.model.PostStatus
import com.example.data.model.RecordingOwnerType
import com.example.data.repository.RafiqRepository
import com.example.recording.AudioRecordingService
import com.example.recording.RecordingStateHolder
import com.example.recording.RecordingTarget
import com.example.recording.VideoQualityOption
import com.example.recording.isRecoverableVideoError
import com.example.recording.mapVideoFinalizeErrorToArabic
import com.example.storage.RafiqStorageManager
import androidx.camera.video.VideoRecordEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name and complete folder hierarchy created cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("رفيق الشيخ", context.getString(R.string.app_name))

        val storage = RafiqStorageManager(context)
        storage.ensureBaseFolders(
            treeUriString = null,
            bookFolders = listOf("الأصول الثلاثة"),
            seriesFolders = listOf("آداب طالب العلم")
        )
        val rootItems = storage.listFolderContents("", null)
        val dirNames = rootItems.filter { it.isDirectory }.map { it.name }
        assertTrue(dirNames.contains(RafiqStorageManager.BOOKS_FOLDER))
        assertTrue(dirNames.contains(RafiqStorageManager.SERIES_FOLDER))
        assertTrue(dirNames.contains(RafiqStorageManager.AUDIO_LECTURES_FOLDER))
        assertTrue(dirNames.contains(RafiqStorageManager.VIDEO_LECTURES_FOLDER))
        assertTrue(dirNames.contains(RafiqStorageManager.POSTS_FOLDER))
        assertTrue(dirNames.contains(RafiqStorageManager.BACKUPS_FOLDER))

        val bookChildren = storage.listFolderContents("${RafiqStorageManager.BOOKS_FOLDER}/الأصول الثلاثة", null)
            .filter { it.isDirectory }
            .map { it.name }
        assertTrue(bookChildren.contains(RafiqStorageManager.BOOK_AUDIO_SUBFOLDER))
        assertTrue(bookChildren.contains(RafiqStorageManager.BOOK_VIDEO_SUBFOLDER))
    }

    @Test
    fun `multiple active books isolation unique numbers edit preservation and db reopen`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_reopen_${System.nanoTime()}.db"

        val db1 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo1 = RafiqRepository(db1)

        // Two active books simultaneously
        val bookA = repo1.createBook("الأصول الثلاثة", "ابن عبد الوهاب", "شرح مبسط")
        val bookB = repo1.createBook("متن الآجرومية", "ابن آجروم", "نحو")
        val lessonA1 = repo1.addBookLesson(bookA.id, "المقدمة", 1_000L, 120_000L, "ملاحظة 1")
        val lessonA2 = repo1.addBookLesson(bookA.id, "الأصل الأول", 2_000L, 180_000L, "ملاحظة 2")
        val lessonB1 = repo1.addBookLesson(bookB.id, "أقسام الكلام", 3_000L, 90_000L, "نحو 1")
        assertEquals(1, lessonA1.lessonNumber)
        assertEquals(2, lessonA2.lessonNumber)
        assertEquals(1, lessonB1.lessonNumber)

        // Prevent duplicate lessonNumber within the same book
        try {
            db1.bookLessonDao().insertLessonStrict(
                BookLessonEntity(
                    id = UUID.randomUUID().toString(),
                    bookId = bookA.id,
                    lessonNumber = 1,
                    title = "مكرر",
                    dateMillis = 4_000L
                )
            )
            fail("Expected SQLiteConstraintException for duplicate lessonNumber in same book")
        } catch (_: SQLiteConstraintException) {
            // Expected
        }

        // Edit metadata without changing lessonNumber
        repo1.updateBookLessonPreservingNumber(lessonA2.id, "الأصل الأول - معدل", 210_000L, "ملاحظة محدثة")
        val edited = repo1.getLessonById(lessonA2.id)
        assertNotNull(edited)
        assertEquals(2, edited!!.lessonNumber)
        assertEquals("الأصل الأول - معدل", edited.title)
        assertEquals(210_000L, edited.durationMs)

        // Series continuation across different days without creating a new series
        val series = repo1.createSeries("خطب الجمعة", "وعظ", "سلسلة مستمرة")
        val part1 = repo1.addSeriesPart(series.id, "فضل العلم", 10_000L, 240_000L, "اليوم الأول")
        val part2 = repo1.addSeriesPart(series.id, "أدب الطلب", 96_400_000L, 300_000L, "اليوم الثاني")
        assertEquals(1, part1.partNumber)
        assertEquals(2, part2.partNumber)
        assertEquals(1, repo1.allSeries.first().size)

        val dummyAudio = File(context.filesDir, "sample_lesson_${System.nanoTime()}.m4a").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6))
        }
        repo1.saveRecording(
            RecordingEntity(
                ownerType = RecordingOwnerType.BOOK_LESSON,
                bookId = bookA.id,
                bookLessonId = lessonA1.id,
                title = "تسجيل الدرس 1",
                fileName = dummyAudio.name,
                uriString = Uri.fromFile(dummyAudio).toString(),
                relativeFolder = "رفيق الشيخ/الكتب/الأصول الثلاثة/الدروس الصوتية",
                mediaType = MediaType.AUDIO,
                durationMs = 120_000L,
                sizeBytes = dummyAudio.length()
            )
        )
        repo1.saveRecording(
            RecordingEntity(
                ownerType = RecordingOwnerType.SERIES_PART,
                seriesId = series.id,
                seriesPartId = part1.id,
                title = "تسجيل الجزء 1",
                fileName = "part1.m4a",
                uriString = Uri.fromFile(dummyAudio).toString(),
                relativeFolder = "رفيق الشيخ/الدروس العامة/خطب الجمعة",
                mediaType = MediaType.AUDIO,
                durationMs = 240_000L,
                sizeBytes = dummyAudio.length()
            )
        )
        db1.close()

        // Reopen DB (simulates app restart / reboot persistence)
        val db2 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo2 = RafiqRepository(db2)

        assertEquals(2, repo2.allBooks.first().size)
        assertEquals(1, repo2.allSeries.first().size)
        val bookARecs = repo2.observeRecordingsForBook(bookA.id).first()
        val seriesRecs = repo2.observeRecordingsForSeries(series.id).first()
        assertEquals(1, bookARecs.size)
        assertEquals(1, seriesRecs.size)
        assertNull(bookARecs.first().seriesId)
        assertNull(seriesRecs.first().bookId)

        // Non-destructive delete keeps physical file and recording record
        repo2.deleteBookMetadataOnly(bookA.id)
        assertEquals(2, repo2.allRecordings.first().size)
        assertTrue(dummyAudio.exists())

        db2.close()
        dummyAudio.delete()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `recording rejects unlinked target and detects incomplete pending recordings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = RafiqStorageManager(context)

        // 1. Unlinked target (AUDIO_LECTURE or missing bookId/seriesId) must be blocked
        RecordingStateHolder.setTarget(RecordingTarget(ownerType = RecordingOwnerType.AUDIO_LECTURE))
        assertFalse(RecordingStateHolder.state.value.target.isValidLink())
        assertFalse(AudioRecordingService.startRecording(context))

        RecordingStateHolder.setTarget(RecordingTarget(ownerType = RecordingOwnerType.BOOK_LESSON, bookId = null))
        assertFalse(RecordingStateHolder.state.value.target.isValidLink())
        assertFalse(AudioRecordingService.startRecording(context))

        // 2. Incomplete file in active_recordings is detected for recovery
        val pendingFile = File(storage.getPendingRecordingsDir(), "pending_crash_test.m4a").apply {
            writeBytes(ByteArray(512) { 0x4A })
        }
        val detected = storage.listIncompletePendingRecordings(excludeFilePath = null)
        assertTrue(detected.any { it.filePath == pendingFile.absolutePath })
        pendingFile.delete()
    }

    @Test
    fun `posts auto save status and video import preserves original file`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_posts_video_${System.nanoTime()}.db"
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo = RafiqRepository(db)
        val storage = RafiqStorageManager(context)

        // Posts CRUD + text export
        val post = PostEntity(
            id = UUID.randomUUID().toString(),
            title = "فضل طلب العلم",
            content = "نص طويل في بيان فضل العلم والعمل به...",
            category = "فائدة",
            status = PostStatus.READY
        )
        repo.createOrUpdatePost(post)
        val savedPost = repo.getPostById(post.id)
        assertNotNull(savedPost)
        assertEquals(PostStatus.READY, savedPost!!.status)

        storage.writePostTextFile(savedPost, null)
        val postFiles = storage.listFolderContents(RafiqStorageManager.POSTS_FOLDER, null)
        val exportedFile = postFiles.firstOrNull { it.name.contains("فضل طلب العلم") && it.name.endsWith(".txt") }
        assertNotNull(exportedFile)
        assertTrue(storage.verifyUriExistsAndReadable(exportedFile!!.uriString))

        // Video import without deleting original
        val originalVideo = File(context.filesDir, "source_lecture_${System.nanoTime()}.mp4").apply {
            writeBytes(ByteArray(4096) { (it % 127).toByte() })
        }
        val (destUri, savedName, savedSize) = storage.copySourceUriToRelativeFolder(
            sourceUri = Uri.fromFile(originalVideo),
            relativeSubfolder = RafiqStorageManager.VIDEO_LECTURES_FOLDER,
            preferredFileName = "محاضرة_الزهد.mp4",
            mimeType = "video/mp4",
            treeUriString = null
        )
        assertTrue(originalVideo.exists())
        assertEquals(originalVideo.length(), savedSize)
        assertTrue(storage.verifyUriExistsAndReadable(destUri))

        val videoEntity = VideoLectureEntity(
            title = "محاضرة الزهد",
            notes = "ملخص",
            fileName = savedName,
            uriString = destUri,
            relativeFolder = "${RafiqStorageManager.ROOT_FOLDER}/${RafiqStorageManager.VIDEO_LECTURES_FOLDER}",
            mimeType = "video/mp4",
            sizeBytes = savedSize
        )
        repo.saveVideoLecture(videoEntity)
        assertEquals(1, repo.allVideoLectures.first().size)

        db.close()
        originalVideo.delete()
        Uri.parse(destUri).path?.let { p -> File(p).delete() }
        Uri.parse(exportedFile.uriString).path?.let { p -> File(p).delete() }
        context.deleteDatabase(dbName)
    }

    @Test
    fun `full zip backup verifies sha256 on restore and rejects corrupted archive safely`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_backup_${System.nanoTime()}.db"
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo = RafiqRepository(db)
        val storage = RafiqStorageManager(context)

        val book = repo.createBook("رياض الصالحين", "النووي", "حديث")
        val lesson = repo.addBookLesson(book.id, "باب الإخلاص", 1_000L, 60_000L, "مهم")
        val audioFile = File(context.filesDir, "backup_audio_${System.nanoTime()}.m4a").apply {
            writeBytes(ByteArray(2048) { (it % 64).toByte() })
        }
        val rec = RecordingEntity(
            ownerType = RecordingOwnerType.BOOK_LESSON,
            bookId = book.id,
            bookLessonId = lesson.id,
            title = "تسجيل الإخلاص",
            fileName = audioFile.name,
            uriString = Uri.fromFile(audioFile).toString(),
            relativeFolder = "${RafiqStorageManager.ROOT_FOLDER}/${RafiqStorageManager.BOOKS_FOLDER}/${book.folderName}/${RafiqStorageManager.BOOK_AUDIO_SUBFOLDER}",
            mediaType = MediaType.AUDIO,
            durationMs = 60_000L,
            sizeBytes = audioFile.length()
        )
        repo.saveRecording(rec)

        val post = PostEntity(
            id = UUID.randomUUID().toString(),
            title = "منشور الإخلاص",
            content = "إنما الأعمال بالنيات",
            category = "فائدة",
            status = PostStatus.PUBLISHED
        )
        repo.createOrUpdatePost(post)

        // Create comprehensive ZIP backup
        val zipUriString = storage.createFullZipBackup(
            manifestJson = repo.exportBackupJson(),
            recordings = repo.getAllRecordingsSnapshot(),
            videoLectures = repo.getAllVideoLecturesSnapshot(),
            posts = repo.getAllPostsSnapshot(),
            fileName = "test_full_backup_${System.nanoTime()}.zip",
            treeUriString = null,
            explicitTargetUri = null
        ).first
        val zipFile = File(Uri.parse(zipUriString).path!!)
        assertTrue(zipFile.exists())
        assertTrue(zipFile.length() > 0L)

        // Delete book and post, then restore with SHA-256 verification
        repo.deleteBookMetadataOnly(book.id)
        repo.deletePost(post.id)
        assertNull(repo.getBookById(book.id))

        val verified = storage.verifyAndPrepareRestoreFromZip(Uri.fromFile(zipFile), null)
        assertEquals(1, verified.restoredMediaCount)
        val restoredCount = repo.importBackupJson(verified.manifestJson, verified.restoredUriOverrides)
        assertTrue(restoredCount >= 4)
        assertNotNull(repo.getBookById(book.id))
        assertNotNull(repo.getPostById(post.id))

        // Corrupt the ZIP media bytes to verify SHA-256 rejection leaves existing DB intact
        val corruptedZip = File(context.cacheDir, "corrupt_backup_${System.nanoTime()}.zip")
        ZipInputStream(FileInputStream(zipFile)).use { zin ->
            ZipOutputStream(FileOutputStream(corruptedZip)).use { zout ->
                var entry = zin.nextEntry
                while (entry != null) {
                    val outBytes = if (entry.name.startsWith("media/")) {
                        "CORRUPTED_BYTES".toByteArray()
                    } else {
                        val baos = ByteArrayOutputStream()
                        zin.copyTo(baos)
                        baos.toByteArray()
                    }
                    zout.putNextEntry(ZipEntry(entry.name))
                    zout.write(outBytes)
                    zout.closeEntry()
                    entry = zin.nextEntry
                }
            }
        }

        val sentinelBook = repo.createBook("كتاب باقٍ بعد الفشل", "مؤلف", "")
        var threwIntegrityError = false
        try {
            storage.verifyAndPrepareRestoreFromZip(Uri.fromFile(corruptedZip), null)
        } catch (_: Exception) {
            threwIntegrityError = true
        }
        assertTrue("Expected corrupted ZIP to fail integrity verification", threwIntegrityError)
        assertNotNull(repo.getBookById(sentinelBook.id))

        db.close()
        audioFile.delete()
        zipFile.delete()
        corruptedZip.delete()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `navigation across all screens book detail continue card and linked recording lock`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()

        // Navigate to Books and create a book
        composeRule.onNodeWithTag("nav_books").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("books_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("add_book_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("book_title_input").performTextInput("كتاب التوحيد")
        composeRule.onNodeWithTag("save_book_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.waitForIdle()
            composeRule.onAllNodes(hasTestTag("book_title_input")).fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodes(hasText("كتاب التوحيد")).fetchSemanticsNodes().isNotEmpty()
        }

        // Open book detail, add Lesson 1, and verify "آخر درس تم تسجيله" + Continue Explanation card
        composeRule.onNodeWithText("كتاب التوحيد").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.waitForIdle()
            composeRule.onAllNodes(hasTestTag("book_detail_screen")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("add_book_lesson_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lesson_title_input").performTextInput("باب فضل التوحيد")
        composeRule.onNodeWithTag("save_lesson_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.waitForIdle()
            composeRule.onAllNodes(hasTestTag("lesson_title_input")).fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodes(hasText("الدرس 1: باب فضل التوحيد")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("last_book_lesson_card").assertIsDisplayed()
        composeRule.onNodeWithTag("continue_book_explanation_button").assertIsDisplayed()

        // Navigate to Recording screen: verify start disabled when target is unlinked, enabled when linked
        composeRule.onNodeWithTag("book_detail_back").performClick()
        composeRule.waitForIdle()
        RecordingStateHolder.setTarget(RecordingTarget(ownerType = RecordingOwnerType.BOOK_LESSON, bookId = null))
        composeRule.onNodeWithTag("nav_record").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recording_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("recording_screen")
            .performScrollToNode(hasTestTag("start_recording_button"))
        composeRule.onNodeWithTag("start_recording_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("recording_screen")
            .performScrollToNode(hasTestTag("record_target_book_chip"))
        composeRule.onNodeWithTag("record_target_book_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recording_screen")
            .performScrollToNode(hasTestTag("start_recording_button"))
        composeRule.onNodeWithTag("start_recording_button").assertIsEnabled()

        // Navigate to Series, Files, Home -> Videos -> Posts -> Settings
        composeRule.onNodeWithTag("nav_series").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("series_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_files").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("quick_open_videos"))
        composeRule.onNodeWithTag("quick_open_videos").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_lectures_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("record_new_video_button").assertIsDisplayed()
        composeRule.onNodeWithTag("import_video_button").assertIsDisplayed()
        composeRule.onNodeWithTag("videos_back").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("quick_open_posts"))
        composeRule.onNodeWithTag("quick_open_posts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("posts_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("posts_back").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_settings_button"))
        composeRule.onNodeWithTag("home_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    }

    @Test
    fun `video capture options error protection and public save validation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = RafiqStorageManager(context)

        // Default quality option is 480p and 720p is available
        assertEquals(VideoQualityOption.SD_480P, VideoQualityOption.entries.first())
        assertEquals("480p", VideoQualityOption.SD_480P.shortLabel)
        assertEquals("720p", VideoQualityOption.HD_720P.shortLabel)

        // Interruption / low-storage error protection flags
        assertTrue(isRecoverableVideoError(VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE))
        assertTrue(isRecoverableVideoError(VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE))
        assertFalse(isRecoverableVideoError(VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA))
        assertNotNull(mapVideoFinalizeErrorToArabic(VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE))

        // Saving missing/empty draft throws clearly instead of writing 0-byte record
        val missingDraft = File(storage.getPendingVideoDir(), "missing_${System.nanoTime()}.mp4")
        var failedOnMissing = false
        try {
            storage.saveRecordedVideoToPublicFolder(missingDraft, "محاضرة_مفقودة.mp4", null)
        } catch (_: IllegalStateException) {
            failedOnMissing = true
        }
        assertTrue(failedOnMissing)

        // Valid draft saves cleanly and verifies readable output
        val validDraft = File(storage.getPendingVideoDir(), "draft_${System.nanoTime()}.mp4").apply {
            writeBytes(ByteArray(8192) { (it % 120).toByte() })
        }
        val destOut = File(context.cacheDir, "saved_public_${System.nanoTime()}.mp4")
        val saved = storage.saveRecordedVideoToPublicFolder(
            sourceFile = validDraft,
            fileName = "محاضرة_تفسير.mp4",
            treeUriString = null,
            explicitTargetUri = Uri.fromFile(destOut)
        )
        assertEquals(validDraft.length(), saved.sizeBytes)
        assertTrue(storage.verifyUriExistsAndReadable(saved.uriString))
        assertTrue(saved.displayFolder.contains(RafiqStorageManager.VIDEO_LECTURES_FOLDER))

        validDraft.delete()
        destOut.delete()
    }
}
