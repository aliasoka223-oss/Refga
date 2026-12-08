package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.MediaType
import com.example.data.model.PostStatus
import com.example.data.model.RecordingOwnerType
import java.util.UUID

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val author: String = "",
    val description: String = "",
    val folderName: String,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "book_lessons",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("bookId"),
        Index(value = ["bookId", "lessonNumber"], unique = true)
    ]
)
data class BookLessonEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val bookId: String,
    val lessonNumber: Int,
    val title: String,
    val dateMillis: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "series")
data class SeriesEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val topic: String = "",
    val description: String = "",
    val folderName: String,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "series_parts",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("seriesId"),
        Index(value = ["seriesId", "partNumber"], unique = true)
    ]
)
data class SeriesPartEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val seriesId: String,
    val partNumber: Int,
    val title: String,
    val dateMillis: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recordings",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = BookLessonEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookLessonId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = SeriesPartEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesPartId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("bookId"),
        Index("bookLessonId"),
        Index("seriesId"),
        Index("seriesPartId")
    ]
)
data class RecordingEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val ownerType: RecordingOwnerType,
    val bookId: String? = null,
    val bookLessonId: String? = null,
    val seriesId: String? = null,
    val seriesPartId: String? = null,
    val title: String,
    val fileName: String,
    val uriString: String,
    val relativeFolder: String,
    val mediaType: MediaType = MediaType.AUDIO,
    val mimeType: String = "audio/mp4",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val sampleRateHz: Int = 32000,
    val bitRateBps: Int = 48000,
    val isImported: Boolean = false,
    val ownerLabelSnapshot: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "video_lectures")
data class VideoLectureEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val dateMillis: Long = System.currentTimeMillis(),
    val notes: String = "",
    val fileName: String,
    val uriString: String,
    val relativeFolder: String,
    val mimeType: String = "video/mp4",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val linkedBookId: String? = null,
    val linkedSeriesId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "posts")
data class PostEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val category: String = "فائدة",
    val status: PostStatus = PostStatus.DRAFT,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
