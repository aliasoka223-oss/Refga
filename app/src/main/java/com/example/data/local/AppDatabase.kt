package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        BookEntity::class,
        BookLessonEntity::class,
        SeriesEntity::class,
        SeriesPartEntity::class,
        RecordingEntity::class,
        VideoLectureEntity::class,
        PostEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun bookLessonDao(): BookLessonDao
    abstract fun seriesDao(): SeriesDao
    abstract fun seriesPartDao(): SeriesPartDao
    abstract fun recordingDao(): RecordingDao
    abstract fun videoLectureDao(): VideoLectureDao
    abstract fun postDao(): PostDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "rafiq_alsheikh.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
