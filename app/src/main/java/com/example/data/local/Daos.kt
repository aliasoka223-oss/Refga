package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY updatedAt DESC, createdAt DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :bookId")
    fun observeBookById(bookId: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId")
    suspend fun getBookById(bookId: String): BookEntity?

    @Query("SELECT COUNT(*) FROM books WHERE isArchived = 0")
    fun observeActiveBooksCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM books")
    fun observeTotalBooksCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: BookEntity)

    @Update
    suspend fun updateBook(book: BookEntity)

    @Query("UPDATE books SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :bookId")
    suspend fun setArchived(bookId: String, archived: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBookById(bookId: String)

    @Query("SELECT * FROM books")
    suspend fun getAllBooksSnapshot(): List<BookEntity>
}

@Dao
interface BookLessonDao {
    @Query("SELECT * FROM book_lessons WHERE bookId = :bookId ORDER BY lessonNumber ASC, createdAt ASC")
    fun observeLessonsForBook(bookId: String): Flow<List<BookLessonEntity>>

    @Query("SELECT * FROM book_lessons ORDER BY dateMillis DESC, createdAt DESC LIMIT :limit")
    fun observeRecentLessons(limit: Int = 10): Flow<List<BookLessonEntity>>

    @Query("SELECT * FROM book_lessons ORDER BY dateMillis DESC")
    fun observeAllLessons(): Flow<List<BookLessonEntity>>

    @Query("SELECT COALESCE(MAX(lessonNumber), 0) + 1 FROM book_lessons WHERE bookId = :bookId")
    suspend fun getNextLessonNumber(bookId: String): Int

    @Query("SELECT * FROM book_lessons WHERE id = :lessonId")
    suspend fun getLessonById(lessonId: String): BookLessonEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLessonStrict(lesson: BookLessonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLesson(lesson: BookLessonEntity)

    @Transaction
    suspend fun insertAutoNumberedLesson(
        id: String,
        bookId: String,
        title: String,
        dateMillis: Long,
        durationMs: Long,
        notes: String
    ): BookLessonEntity {
        val nextNum = getNextLessonNumber(bookId)
        val cleanTitle = title.trim().ifEmpty { "الدرس $nextNum" }
        val lesson = BookLessonEntity(
            id = id,
            bookId = bookId,
            lessonNumber = nextNum,
            title = cleanTitle,
            dateMillis = dateMillis,
            durationMs = durationMs,
            notes = notes.trim(),
            createdAt = System.currentTimeMillis()
        )
        insertLessonStrict(lesson)
        return lesson
    }

    @Update
    suspend fun updateLesson(lesson: BookLessonEntity)

    @Query("DELETE FROM book_lessons WHERE id = :lessonId")
    suspend fun deleteLessonById(lessonId: String)

    @Query("SELECT * FROM book_lessons")
    suspend fun getAllLessonsSnapshot(): List<BookLessonEntity>
}

@Dao
interface SeriesDao {
    @Query("SELECT * FROM series ORDER BY updatedAt DESC, createdAt DESC")
    fun observeAllSeries(): Flow<List<SeriesEntity>>

    @Query("SELECT * FROM series WHERE id = :seriesId")
    fun observeSeriesById(seriesId: String): Flow<SeriesEntity?>

    @Query("SELECT * FROM series WHERE id = :seriesId")
    suspend fun getSeriesById(seriesId: String): SeriesEntity?

    @Query("SELECT COUNT(*) FROM series WHERE isArchived = 0")
    fun observeActiveSeriesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM series")
    fun observeTotalSeriesCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSeries(series: SeriesEntity)

    @Update
    suspend fun updateSeries(series: SeriesEntity)

    @Query("UPDATE series SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :seriesId")
    suspend fun setArchived(seriesId: String, archived: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM series WHERE id = :seriesId")
    suspend fun deleteSeriesById(seriesId: String)

    @Query("SELECT * FROM series")
    suspend fun getAllSeriesSnapshot(): List<SeriesEntity>
}

@Dao
interface SeriesPartDao {
    @Query("SELECT * FROM series_parts WHERE seriesId = :seriesId ORDER BY partNumber ASC, createdAt ASC")
    fun observePartsForSeries(seriesId: String): Flow<List<SeriesPartEntity>>

    @Query("SELECT * FROM series_parts ORDER BY dateMillis DESC, createdAt DESC LIMIT :limit")
    fun observeRecentParts(limit: Int = 10): Flow<List<SeriesPartEntity>>

    @Query("SELECT * FROM series_parts ORDER BY dateMillis DESC")
    fun observeAllParts(): Flow<List<SeriesPartEntity>>

    @Query("SELECT COALESCE(MAX(partNumber), 0) + 1 FROM series_parts WHERE seriesId = :seriesId")
    suspend fun getNextPartNumber(seriesId: String): Int

    @Query("SELECT * FROM series_parts WHERE id = :partId")
    suspend fun getPartById(partId: String): SeriesPartEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPartStrict(part: SeriesPartEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPart(part: SeriesPartEntity)

    @Transaction
    suspend fun insertAutoNumberedPart(
        id: String,
        seriesId: String,
        title: String,
        dateMillis: Long,
        durationMs: Long,
        notes: String
    ): SeriesPartEntity {
        val nextNum = getNextPartNumber(seriesId)
        val cleanTitle = title.trim().ifEmpty { "الجزء $nextNum" }
        val part = SeriesPartEntity(
            id = id,
            seriesId = seriesId,
            partNumber = nextNum,
            title = cleanTitle,
            dateMillis = dateMillis,
            durationMs = durationMs,
            notes = notes.trim(),
            createdAt = System.currentTimeMillis()
        )
        insertPartStrict(part)
        return part
    }

    @Update
    suspend fun updatePart(part: SeriesPartEntity)

    @Query("DELETE FROM series_parts WHERE id = :partId")
    suspend fun deletePartById(partId: String)

    @Query("SELECT * FROM series_parts")
    suspend fun getAllPartsSnapshot(): List<SeriesPartEntity>
}

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun observeAllRecordings(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeRecordingsForBook(bookId: String): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE seriesId = :seriesId ORDER BY createdAt DESC")
    fun observeRecordingsForSeries(seriesId: String): Flow<List<RecordingEntity>>

    @Query("SELECT COUNT(*) FROM recordings")
    fun observeRecordingsCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM recordings")
    fun observeTotalSizeBytes(): Flow<Long>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun getRecordingById(id: String): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecording(recording: RecordingEntity)

    @Update
    suspend fun updateRecording(recording: RecordingEntity)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteRecordingById(id: String)

    @Query("SELECT * FROM recordings")
    suspend fun getAllRecordingsSnapshot(): List<RecordingEntity>
}

@Dao
interface VideoLectureDao {
    @Query("SELECT * FROM video_lectures ORDER BY dateMillis DESC, createdAt DESC")
    fun observeAllVideoLectures(): Flow<List<VideoLectureEntity>>

    @Query("SELECT * FROM video_lectures WHERE id = :id")
    suspend fun getById(id: String): VideoLectureEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideoLecture(lecture: VideoLectureEntity)

    @Update
    suspend fun updateVideoLecture(lecture: VideoLectureEntity)

    @Query("DELETE FROM video_lectures WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM video_lectures")
    suspend fun getAllSnapshot(): List<VideoLectureEntity>
}

@Dao
interface PostDao {
    @Query("SELECT * FROM posts ORDER BY updatedAt DESC, createdAt DESC")
    fun observeAllPosts(): Flow<List<PostEntity>>

    @Query("SELECT * FROM posts WHERE id = :id")
    fun observePostById(id: String): Flow<PostEntity?>

    @Query("SELECT * FROM posts WHERE id = :id")
    suspend fun getById(id: String): PostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPost(post: PostEntity)

    @Update
    suspend fun updatePost(post: PostEntity)

    @Query("DELETE FROM posts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM posts")
    suspend fun getAllSnapshot(): List<PostEntity>
}
