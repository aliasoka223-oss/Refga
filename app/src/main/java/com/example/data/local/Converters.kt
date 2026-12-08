package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.model.MediaType
import com.example.data.model.PostStatus
import com.example.data.model.RecordingOwnerType

class Converters {
    @TypeConverter
    fun fromOwnerType(value: RecordingOwnerType): String = value.name

    @TypeConverter
    fun toOwnerType(value: String): RecordingOwnerType =
        RecordingOwnerType.entries.firstOrNull { it.name == value } ?: RecordingOwnerType.AUDIO_LECTURE

    @TypeConverter
    fun fromMediaType(value: MediaType): String = value.name

    @TypeConverter
    fun toMediaType(value: String): MediaType =
        MediaType.entries.firstOrNull { it.name == value } ?: MediaType.AUDIO

    @TypeConverter
    fun fromPostStatus(value: PostStatus): String = value.name

    @TypeConverter
    fun toPostStatus(value: String): PostStatus =
        PostStatus.entries.firstOrNull { it.name == value } ?: PostStatus.DRAFT
}
