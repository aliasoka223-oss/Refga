package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.BookEntity
import com.example.data.local.BookLessonEntity
import com.example.data.local.PostEntity
import com.example.data.local.RecordingEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.SeriesPartEntity
import com.example.data.local.VideoLectureEntity
import com.example.data.model.MediaType
import com.example.data.model.PostStatus
import com.example.data.model.RecordingOwnerType
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class RafiqRepository(private val db: AppDatabase) {
    private val bookDao = db.bookDao()
    private val lessonDao = db.bookLessonDao()
    private val seriesDao = db.seriesDao()
    private val partDao = db.seriesPartDao()
    private val recordingDao = db.recordingDao()
    private val videoLectureDao = db.videoLectureDao()
    private val postDao = db.postDao()

    val allBooks: Flow<List<BookEntity>> = bookDao.observeAllBooks()
    val allSeries: Flow<List<SeriesEntity>> = seriesDao.observeAllSeries()
    val allBookLessons: Flow<List<BookLessonEntity>> = lessonDao.observeAllLessons()
    val allSeriesParts: Flow<List<SeriesPartEntity>> = partDao.observeAllParts()
    val allRecordings: Flow<List<RecordingEntity>> = recordingDao.observeAllRecordings()
    val allVideoLectures: Flow<List<VideoLectureEntity>> = videoLectureDao.observeAllVideoLectures()
    val allPosts: Flow<List<PostEntity>> = postDao.observeAllPosts()

    fun observeBook(bookId: String): Flow<BookEntity?> = bookDao.observeBookById(bookId)
    fun observeLessonsForBook(bookId: String): Flow<List<BookLessonEntity>> = lessonDao.observeLessonsForBook(bookId)
    fun observeRecordingsForBook(bookId: String): Flow<List<RecordingEntity>> = recordingDao.observeRecordingsForBook(bookId)

    fun observeSeries(seriesId: String): Flow<SeriesEntity?> = seriesDao.observeSeriesById(seriesId)
    fun observePartsForSeries(seriesId: String): Flow<List<SeriesPartEntity>> = partDao.observePartsForSeries(seriesId)
    fun observeRecordingsForSeries(seriesId: String): Flow<List<RecordingEntity>> = recordingDao.observeRecordingsForSeries(seriesId)
    fun observePost(postId: String): Flow<PostEntity?> = postDao.observePostById(postId)

    suspend fun getBookById(bookId: String): BookEntity? = bookDao.getBookById(bookId)
    suspend fun getSeriesById(seriesId: String): SeriesEntity? = seriesDao.getSeriesById(seriesId)
    suspend fun getLessonById(lessonId: String): BookLessonEntity? = lessonDao.getLessonById(lessonId)
    suspend fun getPartById(partId: String): SeriesPartEntity? = partDao.getPartById(partId)
    suspend fun getRecordingById(id: String): RecordingEntity? = recordingDao.getRecordingById(id)
    suspend fun getPostById(id: String): PostEntity? = postDao.getById(id)

    suspend fun createBook(title: String, author: String, description: String): BookEntity {
        val cleanTitle = title.trim()
        val now = System.currentTimeMillis()
        val book = BookEntity(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            author = author.trim(),
            description = description.trim(),
            folderName = sanitizeFileName(cleanTitle),
            isArchived = false,
            createdAt = now,
            updatedAt = now
        )
        bookDao.insertBook(book)
        return book
    }

    suspend fun updateBook(book: BookEntity) {
        bookDao.updateBook(book.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun setBookArchived(bookId: String, archived: Boolean) {
        bookDao.setArchived(bookId, archived)
    }

    // Deletes book metadata only; NEVER deletes physical recordings from storage
    suspend fun deleteBookMetadataOnly(bookId: String) {
        bookDao.deleteBookById(bookId)
    }

    suspend fun addBookLesson(
        bookId: String,
        title: String,
        dateMillis: Long,
        durationMs: Long,
        notes: String
    ): BookLessonEntity {
        val lesson = lessonDao.insertAutoNumberedLesson(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            title = title,
            dateMillis = dateMillis,
            durationMs = durationMs,
            notes = notes
        )
        bookDao.getBookById(bookId)?.let {
            bookDao.updateBook(it.copy(updatedAt = System.currentTimeMillis()))
        }
        return lesson
    }

    // Never changes lessonNumber when editing
    suspend fun updateBookLessonPreservingNumber(
        lessonId: String,
        newTitle: String,
        newDurationMs: Long,
        newNotes: String
    ) {
        val existing = lessonDao.getLessonById(lessonId) ?: return
        val updated = existing.copy(
            title = newTitle.trim().ifEmpty { "الدرس ${existing.lessonNumber}" },
            durationMs = newDurationMs,
            notes = newNotes.trim()
        )
        lessonDao.updateLesson(updated)
        bookDao.getBookById(existing.bookId)?.let {
            bookDao.updateBook(it.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun updateBookLesson(lesson: BookLessonEntity) {
        lessonDao.updateLesson(lesson)
        bookDao.getBookById(lesson.bookId)?.let {
            bookDao.updateBook(it.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteBookLessonMetadataOnly(lessonId: String) {
        lessonDao.deleteLessonById(lessonId)
    }

    suspend fun createSeries(title: String, topic: String, description: String): SeriesEntity {
        val cleanTitle = title.trim()
        val now = System.currentTimeMillis()
        val series = SeriesEntity(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            topic = topic.trim(),
            description = description.trim(),
            folderName = sanitizeFileName(cleanTitle),
            isArchived = false,
            createdAt = now,
            updatedAt = now
        )
        seriesDao.insertSeries(series)
        return series
    }

    suspend fun updateSeries(series: SeriesEntity) {
        seriesDao.updateSeries(series.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun setSeriesArchived(seriesId: String, archived: Boolean) {
        seriesDao.setArchived(seriesId, archived)
    }

    // Deletes series metadata only; NEVER deletes physical recordings from storage
    suspend fun deleteSeriesMetadataOnly(seriesId: String) {
        seriesDao.deleteSeriesById(seriesId)
    }

    suspend fun addSeriesPart(
        seriesId: String,
        title: String,
        dateMillis: Long,
        durationMs: Long,
        notes: String
    ): SeriesPartEntity {
        val part = partDao.insertAutoNumberedPart(
            id = UUID.randomUUID().toString(),
            seriesId = seriesId,
            title = title,
            dateMillis = dateMillis,
            durationMs = durationMs,
            notes = notes
        )
        seriesDao.getSeriesById(seriesId)?.let {
            seriesDao.updateSeries(it.copy(updatedAt = System.currentTimeMillis()))
        }
        return part
    }

    suspend fun updateSeriesPartPreservingNumber(
        partId: String,
        newTitle: String,
        newDurationMs: Long,
        newNotes: String
    ) {
        val existing = partDao.getPartById(partId) ?: return
        val updated = existing.copy(
            title = newTitle.trim().ifEmpty { "الجزء ${existing.partNumber}" },
            durationMs = newDurationMs,
            notes = newNotes.trim()
        )
        partDao.updatePart(updated)
        seriesDao.getSeriesById(existing.seriesId)?.let {
            seriesDao.updateSeries(it.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun updateSeriesPart(part: SeriesPartEntity) {
        partDao.updatePart(part)
        seriesDao.getSeriesById(part.seriesId)?.let {
            seriesDao.updateSeries(it.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteSeriesPartMetadataOnly(partId: String) {
        partDao.deletePartById(partId)
    }

    suspend fun saveRecording(recording: RecordingEntity) {
        recordingDao.insertRecording(recording)
        if (recording.ownerType == RecordingOwnerType.BOOK_LESSON && recording.bookLessonId != null) {
            lessonDao.getLessonById(recording.bookLessonId)?.let { lesson ->
                if (recording.durationMs > 0L && lesson.durationMs == 0L) {
                    lessonDao.updateLesson(lesson.copy(durationMs = recording.durationMs))
                }
            }
        } else if (recording.ownerType == RecordingOwnerType.SERIES_PART && recording.seriesPartId != null) {
            partDao.getPartById(recording.seriesPartId)?.let { part ->
                if (recording.durationMs > 0L && part.durationMs == 0L) {
                    partDao.updatePart(part.copy(durationMs = recording.durationMs))
                }
            }
        }
    }

    suspend fun updateRecording(recording: RecordingEntity) {
        recordingDao.updateRecording(recording)
    }

    suspend fun removeRecordingMetadataOnly(id: String) {
        recordingDao.deleteRecordingById(id)
    }

    // Video Lectures
    suspend fun saveVideoLecture(lecture: VideoLectureEntity) {
        videoLectureDao.insertVideoLecture(lecture)
    }

    suspend fun updateVideoLecture(lecture: VideoLectureEntity) {
        videoLectureDao.updateVideoLecture(lecture)
    }

    suspend fun deleteVideoLectureMetadataOnly(id: String) {
        videoLectureDao.deleteById(id)
    }

    // Posts
    suspend fun createOrUpdatePost(post: PostEntity) {
        postDao.insertPost(post.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deletePost(id: String) {
        postDao.deleteById(id)
    }

    suspend fun getAllRecordingsSnapshot(): List<RecordingEntity> = recordingDao.getAllRecordingsSnapshot()
    suspend fun getAllVideoLecturesSnapshot(): List<VideoLectureEntity> = videoLectureDao.getAllSnapshot()
    suspend fun getAllPostsSnapshot(): List<PostEntity> = postDao.getAllSnapshot()

    suspend fun exportBackupJson(uriOverrides: Map<String, String> = emptyMap()): String {
        val root = JSONObject()
        root.put("app", "رفيق الشيخ")
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        val booksArray = JSONArray()
        bookDao.getAllBooksSnapshot().forEach { b ->
            booksArray.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("author", b.author)
                put("description", b.description)
                put("folderName", b.folderName)
                put("isArchived", b.isArchived)
                put("createdAt", b.createdAt)
                put("updatedAt", b.updatedAt)
            })
        }
        root.put("books", booksArray)

        val lessonsArray = JSONArray()
        lessonDao.getAllLessonsSnapshot().forEach { l ->
            lessonsArray.put(JSONObject().apply {
                put("id", l.id)
                put("bookId", l.bookId)
                put("lessonNumber", l.lessonNumber)
                put("title", l.title)
                put("dateMillis", l.dateMillis)
                put("durationMs", l.durationMs)
                put("notes", l.notes)
                put("createdAt", l.createdAt)
            })
        }
        root.put("bookLessons", lessonsArray)

        val seriesArray = JSONArray()
        seriesDao.getAllSeriesSnapshot().forEach { s ->
            seriesArray.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("topic", s.topic)
                put("description", s.description)
                put("folderName", s.folderName)
                put("isArchived", s.isArchived)
                put("createdAt", s.createdAt)
                put("updatedAt", s.updatedAt)
            })
        }
        root.put("series", seriesArray)

        val partsArray = JSONArray()
        partDao.getAllPartsSnapshot().forEach { p ->
            partsArray.put(JSONObject().apply {
                put("id", p.id)
                put("seriesId", p.seriesId)
                put("partNumber", p.partNumber)
                put("title", p.title)
                put("dateMillis", p.dateMillis)
                put("durationMs", p.durationMs)
                put("notes", p.notes)
                put("createdAt", p.createdAt)
            })
        }
        root.put("seriesParts", partsArray)

        val recordingsArray = JSONArray()
        recordingDao.getAllRecordingsSnapshot().forEach { r ->
            recordingsArray.put(JSONObject().apply {
                put("id", r.id)
                put("ownerType", r.ownerType.name)
                put("bookId", r.bookId ?: JSONObject.NULL)
                put("bookLessonId", r.bookLessonId ?: JSONObject.NULL)
                put("seriesId", r.seriesId ?: JSONObject.NULL)
                put("seriesPartId", r.seriesPartId ?: JSONObject.NULL)
                put("title", r.title)
                put("fileName", r.fileName)
                put("uriString", uriOverrides[r.id] ?: r.uriString)
                put("relativeFolder", r.relativeFolder)
                put("mediaType", r.mediaType.name)
                put("mimeType", r.mimeType)
                put("durationMs", r.durationMs)
                put("sizeBytes", r.sizeBytes)
                put("sampleRateHz", r.sampleRateHz)
                put("bitRateBps", r.bitRateBps)
                put("isImported", r.isImported)
                put("ownerLabelSnapshot", r.ownerLabelSnapshot)
                put("createdAt", r.createdAt)
            })
        }
        root.put("recordings", recordingsArray)

        val videosArray = JSONArray()
        videoLectureDao.getAllSnapshot().forEach { v ->
            videosArray.put(JSONObject().apply {
                put("id", v.id)
                put("title", v.title)
                put("dateMillis", v.dateMillis)
                put("notes", v.notes)
                put("fileName", v.fileName)
                put("uriString", uriOverrides[v.id] ?: v.uriString)
                put("relativeFolder", v.relativeFolder)
                put("mimeType", v.mimeType)
                put("durationMs", v.durationMs)
                put("sizeBytes", v.sizeBytes)
                put("linkedBookId", v.linkedBookId ?: JSONObject.NULL)
                put("linkedSeriesId", v.linkedSeriesId ?: JSONObject.NULL)
                put("createdAt", v.createdAt)
            })
        }
        root.put("videoLectures", videosArray)

        val postsArray = JSONArray()
        postDao.getAllSnapshot().forEach { p ->
            postsArray.put(JSONObject().apply {
                put("id", p.id)
                put("title", p.title)
                put("content", p.content)
                put("category", p.category)
                put("status", p.status.name)
                put("createdAt", p.createdAt)
                put("updatedAt", p.updatedAt)
            })
        }
        root.put("posts", postsArray)

        return root.toString(2)
    }

    suspend fun importBackupJson(jsonText: String, restoredUris: Map<String, String> = emptyMap()): Int {
        val root = JSONObject(jsonText)
        require(root.optString("app") == "رفيق الشيخ") { "ملف النسخة الاحتياطية لا يخص تطبيق رفيق الشيخ" }
        var restoredItems = 0

        db.withTransaction {
            val booksArray = root.optJSONArray("books") ?: JSONArray()
            for (i in 0 until booksArray.length()) {
                val o = booksArray.getJSONObject(i)
                bookDao.insertBook(
                    BookEntity(
                        id = o.getString("id"),
                        title = o.getString("title"),
                        author = o.optString("author", ""),
                        description = o.optString("description", ""),
                        folderName = o.optString("folderName", sanitizeFileName(o.getString("title"))),
                        isArchived = o.optBoolean("isArchived", false),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
                restoredItems++
            }

            val lessonsArray = root.optJSONArray("bookLessons") ?: JSONArray()
            for (i in 0 until lessonsArray.length()) {
                val o = lessonsArray.getJSONObject(i)
                lessonDao.upsertLesson(
                    BookLessonEntity(
                        id = o.getString("id"),
                        bookId = o.getString("bookId"),
                        lessonNumber = o.getInt("lessonNumber"),
                        title = o.getString("title"),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        durationMs = o.optLong("durationMs", 0L),
                        notes = o.optString("notes", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                restoredItems++
            }

            val seriesArray = root.optJSONArray("series") ?: JSONArray()
            for (i in 0 until seriesArray.length()) {
                val o = seriesArray.getJSONObject(i)
                seriesDao.insertSeries(
                    SeriesEntity(
                        id = o.getString("id"),
                        title = o.getString("title"),
                        topic = o.optString("topic", ""),
                        description = o.optString("description", ""),
                        folderName = o.optString("folderName", sanitizeFileName(o.getString("title"))),
                        isArchived = o.optBoolean("isArchived", false),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
                restoredItems++
            }

            val partsArray = root.optJSONArray("seriesParts") ?: JSONArray()
            for (i in 0 until partsArray.length()) {
                val o = partsArray.getJSONObject(i)
                partDao.upsertPart(
                    SeriesPartEntity(
                        id = o.getString("id"),
                        seriesId = o.getString("seriesId"),
                        partNumber = o.getInt("partNumber"),
                        title = o.getString("title"),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        durationMs = o.optLong("durationMs", 0L),
                        notes = o.optString("notes", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                restoredItems++
            }

            val recordingsArray = root.optJSONArray("recordings") ?: JSONArray()
            for (i in 0 until recordingsArray.length()) {
                val o = recordingsArray.getJSONObject(i)
                val id = o.getString("id")
                recordingDao.insertRecording(
                    RecordingEntity(
                        id = id,
                        ownerType = RecordingOwnerType.entries.firstOrNull { it.name == o.optString("ownerType") }
                            ?: RecordingOwnerType.AUDIO_LECTURE,
                        bookId = o.optString("bookId").takeIf { !o.isNull("bookId") && it.isNotBlank() },
                        bookLessonId = o.optString("bookLessonId").takeIf { !o.isNull("bookLessonId") && it.isNotBlank() },
                        seriesId = o.optString("seriesId").takeIf { !o.isNull("seriesId") && it.isNotBlank() },
                        seriesPartId = o.optString("seriesPartId").takeIf { !o.isNull("seriesPartId") && it.isNotBlank() },
                        title = o.getString("title"),
                        fileName = o.getString("fileName"),
                        uriString = restoredUris[id] ?: o.getString("uriString"),
                        relativeFolder = o.optString("relativeFolder", ""),
                        mediaType = MediaType.entries.firstOrNull { it.name == o.optString("mediaType") }
                            ?: MediaType.AUDIO,
                        mimeType = o.optString("mimeType", "audio/mp4"),
                        durationMs = o.optLong("durationMs", 0L),
                        sizeBytes = o.optLong("sizeBytes", 0L),
                        sampleRateHz = o.optInt("sampleRateHz", 32000),
                        bitRateBps = o.optInt("bitRateBps", 48000),
                        isImported = o.optBoolean("isImported", false),
                        ownerLabelSnapshot = o.optString("ownerLabelSnapshot", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                restoredItems++
            }

            val videosArray = root.optJSONArray("videoLectures") ?: JSONArray()
            for (i in 0 until videosArray.length()) {
                val o = videosArray.getJSONObject(i)
                val id = o.getString("id")
                videoLectureDao.insertVideoLecture(
                    VideoLectureEntity(
                        id = id,
                        title = o.getString("title"),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        notes = o.optString("notes", ""),
                        fileName = o.getString("fileName"),
                        uriString = restoredUris[id] ?: o.getString("uriString"),
                        relativeFolder = o.optString("relativeFolder", ""),
                        mimeType = o.optString("mimeType", "video/mp4"),
                        durationMs = o.optLong("durationMs", 0L),
                        sizeBytes = o.optLong("sizeBytes", 0L),
                        linkedBookId = o.optString("linkedBookId").takeIf { !o.isNull("linkedBookId") && it.isNotBlank() },
                        linkedSeriesId = o.optString("linkedSeriesId").takeIf { !o.isNull("linkedSeriesId") && it.isNotBlank() },
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                restoredItems++
            }

            val postsArray = root.optJSONArray("posts") ?: JSONArray()
            for (i in 0 until postsArray.length()) {
                val o = postsArray.getJSONObject(i)
                postDao.insertPost(
                    PostEntity(
                        id = o.getString("id"),
                        title = o.getString("title"),
                        content = o.optString("content", ""),
                        category = o.optString("category", "فائدة"),
                        status = PostStatus.entries.firstOrNull { it.name == o.optString("status") } ?: PostStatus.DRAFT,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
                restoredItems++
            }
        }
        return restoredItems
    }

    companion object {
        fun sanitizeFileName(raw: String): String {
            val cleaned = raw.trim()
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim('.')
            return cleaned.ifBlank { "مجلد_${System.currentTimeMillis() % 10000}" }
        }
    }
}
