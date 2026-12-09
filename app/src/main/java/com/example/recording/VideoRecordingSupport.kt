package com.example.recording

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.camera.video.AudioStats
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import java.io.File

enum class VideoQualityOption(
    val shortLabel: String,
    val description: String,
    val quality: Quality
) {
    SD_480P(
        shortLabel = "480p",
        description = "480p (حجم أصغر موصى به)",
        quality = Quality.SD
    ),
    HD_720P(
        shortLabel = "720p",
        description = "720p (جودة HD عالية)",
        quality = Quality.HD
    )
}

enum class VideoCapturePhase {
    IDLE,
    RECORDING,
    PAUSED,
    FINALIZING,
    PREVIEW_REVIEW
}

const val MIN_VIDEO_CAPTURE_FREE_BYTES: Long = 25L * 1024L * 1024L

fun requiredVideoPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
        arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    } else {
        arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
    }
}

fun hasCameraAndAudioPermissions(context: Context): Boolean {
    val hasCamera = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
    val hasAudio = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
    return hasCamera && hasAudio
}

fun hasLegacyWritePermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

fun createVideoCaptureUseCase(qualityOption: VideoQualityOption): VideoCapture<Recorder> {
    val qualitySelector = QualitySelector.from(
        qualityOption.quality,
        FallbackStrategy.lowerQualityOrHigherThan(qualityOption.quality)
    )
    val recorder = Recorder.Builder()
        .setQualitySelector(qualitySelector)
        .build()
    return VideoCapture.withOutput(recorder)
}

@SuppressLint("MissingPermission")
fun startCameraVideoRecording(
    context: Context,
    videoCapture: VideoCapture<Recorder>,
    outputFile: File,
    onEvent: (VideoRecordEvent) -> Unit
): Recording {
    val outputOptions = FileOutputOptions.Builder(outputFile).build()
    var pending = videoCapture.output.prepareRecording(context, outputOptions)
    if (ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    ) {
        pending = pending.withAudioEnabled()
    }
    return pending.start(ContextCompat.getMainExecutor(context)) { event ->
        onEvent(event)
    }
}

fun isRecoverableVideoError(errorCode: Int): Boolean {
    return errorCode == VideoRecordEvent.Finalize.ERROR_NONE ||
        errorCode == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE ||
        errorCode == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE ||
        errorCode == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED ||
        errorCode == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED
}

fun mapVideoFinalizeErrorToArabic(errorCode: Int): String? {
    return when (errorCode) {
        VideoRecordEvent.Finalize.ERROR_NONE -> null
        VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE ->
            "توقف التصوير لامتلاء مساحة التخزين؛ تم حفظ الجزء المصوّر إن وُجد للمعاينة."
        VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE ->
            "توقف التصوير بسبب مقاطعة أو مغادرة شاشة الكاميرا؛ تم حفظ الجزء المصوّر للمعاينة."
        VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED ->
            "وصل الفيديو إلى الحد الأقصى للحجم وتم إنهاؤه بأمان."
        VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA ->
            "المدة قصيرة جداً ولم تُلتقط بيانات فيديو صالحة."
        else ->
            "حدث خطأ أثناء التسجيل (رمز $errorCode)."
    }
}

fun mapAudioStateWarning(audioStats: AudioStats): String? {
    return when (audioStats.audioState) {
        AudioStats.AUDIO_STATE_SOURCE_ERROR -> "تعذر الوصول إلى الميكروفون أثناء التسجيل."
        AudioStats.AUDIO_STATE_ENCODER_ERROR -> "حدث خطأ في ترميز الصوت."
        AudioStats.AUDIO_STATE_SOURCE_SILENCED -> "الميكروفون مكتوم من النظام أو قيد الاستخدام في تطبيق آخر."
        else -> null
    }
}
