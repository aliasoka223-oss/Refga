package com.example.data.model

enum class RecordingOwnerType {
    BOOK_LESSON,
    SERIES_PART,
    AUDIO_LECTURE,
    VIDEO_LECTURE
}

enum class MediaType {
    AUDIO,
    VIDEO
}

enum class PostStatus(val label: String) {
    DRAFT("مسودة"),
    READY("جاهز للنشر"),
    PUBLISHED("تم النشر")
}

enum class AudioQualityPreset(
    val label: String,
    val description: String,
    val sampleRateHz: Int,
    val bitRateBps: Int
) {
    ECONOMY_32K(
        label = "اقتصادي (32 kbps)",
        description = "AAC / M4A • أحادي (Mono) • 32 kHz • 32 kbps",
        sampleRateHz = 32000,
        bitRateBps = 32000
    ),
    BALANCED_48K(
        label = "متوازن مستحسن (48 kbps)",
        description = "AAC / M4A • أحادي (Mono) • 32 kHz • 48 kbps",
        sampleRateHz = 32000,
        bitRateBps = 48000
    ),
    HIGH_64K(
        label = "جودة مرتفعة (64 kbps)",
        description = "AAC / M4A • أحادي (Mono) • 32 kHz • 64 kbps",
        sampleRateHz = 32000,
        bitRateBps = 64000
    )
}
