package com.example.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.RafiqApplication
import com.example.data.local.RecordingEntity
import com.example.data.model.AudioQualityPreset
import com.example.data.model.MediaType
import com.example.data.model.RecordingOwnerType
import com.example.data.repository.RafiqRepository
import com.example.storage.RafiqStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class RecordingPhase {
    IDLE,
    RECORDING,
    PAUSED,
    SAVING
}

data class RecordingTarget(
    val ownerType: RecordingOwnerType = RecordingOwnerType.BOOK_LESSON,
    val bookId: String? = null,
    val bookTitle: String? = null,
    val bookFolderName: String? = null,
    val bookLessonId: String? = null,
    val lessonNumber: Int? = null,
    val seriesId: String? = null,
    val seriesTitle: String? = null,
    val seriesFolderName: String? = null,
    val seriesPartId: String? = null,
    val partNumber: Int? = null,
    val customTitle: String = ""
) {
    fun isValidLink(): Boolean = when (ownerType) {
        RecordingOwnerType.BOOK_LESSON -> !bookId.isNullOrBlank()
        RecordingOwnerType.SERIES_PART -> !seriesId.isNullOrBlank()
        else -> false
    }
}

data class RecordingUiState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val elapsedMs: Long = 0L,
    val amplitude: Int = 0,
    val target: RecordingTarget = RecordingTarget(),
    val requestedSampleRateHz: Int = 32000,
    val requestedBitRateBps: Int = 48000,
    val sampleRateHz: Int = 32000,
    val bitRateBps: Int = 48000,
    val channels: Int = 1,
    val usedCompatibilityFallback: Boolean = false,
    val activeWorkingFilePath: String? = null,
    val interruptionNote: String? = null,
    val lastSavedRecording: RecordingEntity? = null,
    val errorMessage: String? = null
)

object RecordingStateHolder {
    private val _state = MutableStateFlow(RecordingUiState())
    val state: StateFlow<RecordingUiState> = _state.asStateFlow()

    fun update(transform: (RecordingUiState) -> RecordingUiState) {
        _state.update(transform)
    }

    fun setTarget(target: RecordingTarget) {
        _state.update { it.copy(target = target, errorMessage = null) }
    }

    fun clearLastSaved() {
        _state.update { it.copy(lastSavedRecording = null, errorMessage = null, interruptionNote = null) }
    }
}

class AudioRecordingService : Service() {

    companion object {
        const val CHANNEL_ID = "rafiq_recording_channel"
        const val NOTIFICATION_ID = 2001

        const val ACTION_START = "com.example.recording.ACTION_START"
        const val ACTION_PAUSE = "com.example.recording.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.recording.ACTION_RESUME"
        const val ACTION_STOP_SAVE = "com.example.recording.ACTION_STOP_SAVE"
        const val ACTION_DISCARD = "com.example.recording.ACTION_DISCARD"

        fun startRecording(context: Context): Boolean {
            if (!RecordingStateHolder.state.value.target.isValidLink()) {
                RecordingStateHolder.update {
                    it.copy(errorMessage = "لا يمكن بدء التسجيل قبل ربطه بكتاب أو سلسلة دروس.")
                }
                return false
            }
            val intent = Intent(context, AudioRecordingService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            return true
        }

        fun pauseRecording(context: Context) {
            val intent = Intent(context, AudioRecordingService::class.java).apply { action = ACTION_PAUSE }
            context.startService(intent)
        }

        fun resumeRecording(context: Context) {
            val intent = Intent(context, AudioRecordingService::class.java).apply { action = ACTION_RESUME }
            context.startService(intent)
        }

        fun stopAndSaveRecording(context: Context) {
            val intent = Intent(context, AudioRecordingService::class.java).apply { action = ACTION_STOP_SAVE }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaRecorder: MediaRecorder? = null
    private var workingFile: File? = null
    private var timerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var accumulatedMs: Long = 0L
    private var activeSegmentStartMs: Long = 0L
    private var actualSampleRate: Int = 32000
    private var actualBitRate: Int = 48000
    private var usedFallback: Boolean = false
    private var audioFocusRequest: AudioFocusRequest? = null

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (RecordingStateHolder.state.value.phase == RecordingPhase.RECORDING) {
                    pauseInternal(interruption = "تم إيقاف التسجيل مؤقتاً لحمايته أثناء مكالمة أو مقاطعة صوتية")
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startNewRecording()
            ACTION_PAUSE -> pauseInternal(interruption = null)
            ACTION_RESUME -> resumeInternal()
            ACTION_STOP_SAVE -> stopAndSaveInternal()
            ACTION_DISCARD -> discardInternal()
        }
        return START_NOT_STICKY
    }

    private fun startNewRecording() {
        val currentPhase = RecordingStateHolder.state.value.phase
        if (currentPhase == RecordingPhase.RECORDING || currentPhase == RecordingPhase.PAUSED) {
            return
        }

        val target = RecordingStateHolder.state.value.target
        if (!target.isValidLink()) {
            RecordingStateHolder.update {
                it.copy(errorMessage = "لا يمكن بدء تسجيل غير مرتبط بكتاب أو سلسلة.")
            }
            stopSelf()
            return
        }

        val app = application as RafiqApplication
        serviceScope.launch {
            val settings = app.settingsDataStore.settingsFlow.first()
            val preset = settings.audioQuality

            val pendingDir = app.storageManager.getPendingRecordingsDir()
            val tempFile = File(pendingDir, "rec_${System.currentTimeMillis()}.m4a")
            workingFile = tempFile

            val notification = buildNotification(isPaused = false, elapsedMs = 0L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            acquireWakeLock()
            requestAudioFocus()

            val started = startMediaRecorderWithFallback(tempFile, preset)
            if (!started) {
                releaseResources()
                tempFile.delete()
                workingFile = null
                RecordingStateHolder.update {
                    it.copy(
                        phase = RecordingPhase.IDLE,
                        activeWorkingFilePath = null,
                        errorMessage = "تعذر بدء التسجيل الصوتي. تأكد من صلاحية الميكروفون."
                    )
                }
                stopForegroundCompat()
                stopSelf()
                return@launch
            }

            accumulatedMs = 0L
            activeSegmentStartMs = System.currentTimeMillis()
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.RECORDING,
                    elapsedMs = 0L,
                    amplitude = 0,
                    requestedSampleRateHz = preset.sampleRateHz,
                    requestedBitRateBps = preset.bitRateBps,
                    sampleRateHz = actualSampleRate,
                    bitRateBps = actualBitRate,
                    channels = 1,
                    usedCompatibilityFallback = usedFallback,
                    activeWorkingFilePath = tempFile.absolutePath,
                    interruptionNote = null,
                    lastSavedRecording = null,
                    errorMessage = null
                )
            }
            startTimerLoop()
        }
    }

    private fun startMediaRecorderWithFallback(outputFile: File, preset: AudioQualityPreset): Boolean {
        val candidates = listOf(
            preset.sampleRateHz to preset.bitRateBps,
            44100 to preset.bitRateBps,
            44100 to 64000
        ).distinct()

        candidates.forEachIndexed { index, (sampleRate, bitRate) ->
            var recorder: MediaRecorder? = null
            try {
                recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(this)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                recorder.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioChannels(1)
                    setAudioSamplingRate(sampleRate)
                    setAudioEncodingBitRate(bitRate)
                    setOutputFile(outputFile.absolutePath)
                    prepare()
                    start()
                }
                mediaRecorder = recorder
                actualSampleRate = sampleRate
                actualBitRate = bitRate
                usedFallback = index > 0
                return true
            } catch (_: Exception) {
                runCatching { recorder?.reset() }
                runCatching { recorder?.release() }
            }
        }
        return false
    }

    private fun pauseInternal(interruption: String?) {
        val recorder = mediaRecorder ?: return
        if (RecordingStateHolder.state.value.phase != RecordingPhase.RECORDING) return
        runCatching {
            recorder.pause()
            accumulatedMs += (System.currentTimeMillis() - activeSegmentStartMs).coerceAtLeast(0L)
            timerJob?.cancel()
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.PAUSED,
                    elapsedMs = accumulatedMs,
                    amplitude = 0,
                    interruptionNote = interruption ?: it.interruptionNote
                )
            }
            updateNotification(isPaused = true, elapsedMs = accumulatedMs)
        }
    }

    private fun resumeInternal() {
        val recorder = mediaRecorder ?: return
        if (RecordingStateHolder.state.value.phase != RecordingPhase.PAUSED) return
        requestAudioFocus()
        runCatching {
            recorder.resume()
            activeSegmentStartMs = System.currentTimeMillis()
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.RECORDING,
                    interruptionNote = null
                )
            }
            startTimerLoop()
            updateNotification(isPaused = false, elapsedMs = accumulatedMs)
        }
    }

    private fun stopAndSaveInternal() {
        val currentPhase = RecordingStateHolder.state.value.phase
        if (currentPhase == RecordingPhase.IDLE || currentPhase == RecordingPhase.SAVING) {
            stopSelf()
            return
        }

        timerJob?.cancel()
        if (currentPhase == RecordingPhase.RECORDING) {
            accumulatedMs += (System.currentTimeMillis() - activeSegmentStartMs).coerceAtLeast(0L)
        }
        val finalDurationMs = accumulatedMs.coerceAtLeast(1000L)

        RecordingStateHolder.update {
            it.copy(phase = RecordingPhase.SAVING, elapsedMs = finalDurationMs, amplitude = 0)
        }

        val recorder = mediaRecorder
        mediaRecorder = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        releaseResources()

        val sourceFile = workingFile
        workingFile = null
        val targetSnapshot = RecordingStateHolder.state.value.target

        if (sourceFile == null || !sourceFile.exists() || sourceFile.length() == 0L) {
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.IDLE,
                    elapsedMs = 0L,
                    activeWorkingFilePath = null,
                    errorMessage = "التسجيل قصير جداً أو فارغ ولم يتم حفظه."
                )
            }
            stopForegroundCompat()
            stopSelf()
            return
        }

        serviceScope.launch {
            val savedEntity = persistRecordedFile(sourceFile, finalDurationMs, targetSnapshot)
            if (savedEntity != null) {
                // Only remove temporary working file after storage verification succeeds
                runCatching { sourceFile.delete() }
            }
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.IDLE,
                    elapsedMs = 0L,
                    amplitude = 0,
                    activeWorkingFilePath = null,
                    lastSavedRecording = savedEntity,
                    errorMessage = if (savedEntity == null) {
                        "تعذر التحقق من حفظ الملف في المجلد الخارجي؛ تم الإبقاء على نسخة مؤقتة لاستردادها."
                    } else null
                )
            }
            stopForegroundCompat()
            stopSelf()
        }
    }

    private suspend fun persistRecordedFile(
        sourceFile: File,
        durationMs: Long,
        target: RecordingTarget
    ): RecordingEntity? {
        return runCatching {
            val app = application as RafiqApplication
            val repo = app.repository
            val storage = app.storageManager
            val settings = app.settingsDataStore.settingsFlow.first()

            val dateStamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())

            var bookId = target.bookId
            var bookLessonId = target.bookLessonId
            var seriesId = target.seriesId
            var seriesPartId = target.seriesPartId
            val ownerType = target.ownerType

            val relativeFolder: String
            val recordingTitle: String
            val fileBaseName: String
            val ownerSnapshot: String

            when (ownerType) {
                RecordingOwnerType.BOOK_LESSON -> {
                    val book = bookId?.let { repo.getBookById(it) } ?: return null
                    val lesson = if (bookLessonId != null) {
                        repo.getLessonById(bookLessonId)
                    } else {
                        repo.addBookLesson(
                            bookId = book.id,
                            title = target.customTitle,
                            dateMillis = System.currentTimeMillis(),
                            durationMs = durationMs,
                            notes = ""
                        )
                    } ?: return null

                    bookLessonId = lesson.id
                    if (lesson.durationMs == 0L) {
                        repo.updateBookLesson(lesson.copy(durationMs = durationMs))
                    }
                    recordingTitle = target.customTitle.ifBlank {
                        "${book.title} - الدرس ${lesson.lessonNumber}"
                    }
                    fileBaseName = "درس_${lesson.lessonNumber}_${RafiqRepository.sanitizeFileName(lesson.title)}_$dateStamp"
                    ownerSnapshot = "كتاب: ${book.title} • الدرس ${lesson.lessonNumber}"
                    relativeFolder = "${RafiqStorageManager.BOOKS_FOLDER}/${book.folderName}/${RafiqStorageManager.BOOK_AUDIO_SUBFOLDER}"
                    seriesId = null
                    seriesPartId = null
                }

                RecordingOwnerType.SERIES_PART -> {
                    val series = seriesId?.let { repo.getSeriesById(it) } ?: return null
                    val part = if (seriesPartId != null) {
                        repo.getPartById(seriesPartId)
                    } else {
                        repo.addSeriesPart(
                            seriesId = series.id,
                            title = target.customTitle,
                            dateMillis = System.currentTimeMillis(),
                            durationMs = durationMs,
                            notes = ""
                        )
                    } ?: return null

                    seriesPartId = part.id
                    if (part.durationMs == 0L) {
                        repo.updateSeriesPart(part.copy(durationMs = durationMs))
                    }
                    recordingTitle = target.customTitle.ifBlank {
                        "${series.title} - الجزء ${part.partNumber}"
                    }
                    fileBaseName = "جزء_${part.partNumber}_${RafiqRepository.sanitizeFileName(part.title)}_$dateStamp"
                    ownerSnapshot = "سلسلة: ${series.title} • الجزء ${part.partNumber}"
                    relativeFolder = "${RafiqStorageManager.SERIES_FOLDER}/${series.folderName}"
                    bookId = null
                    bookLessonId = null
                }

                else -> return null
            }

            val finalFileName = "$fileBaseName.m4a"
            val (savedUriString, savedSize) = storage.saveFileToRelativeFolder(
                sourceFile = sourceFile,
                relativeSubfolder = relativeFolder,
                fileName = finalFileName,
                mimeType = "audio/mp4",
                treeUriString = settings.storageTreeUri
            )

            // Verify file exists and has valid non-zero size before declaring success
            if (savedSize <= 0L || !storage.verifyUriExistsAndReadable(savedUriString)) {
                return null
            }

            val entity = RecordingEntity(
                id = UUID.randomUUID().toString(),
                ownerType = ownerType,
                bookId = bookId,
                bookLessonId = bookLessonId,
                seriesId = seriesId,
                seriesPartId = seriesPartId,
                title = recordingTitle,
                fileName = finalFileName,
                uriString = savedUriString,
                relativeFolder = "${RafiqStorageManager.ROOT_FOLDER}/$relativeFolder",
                mediaType = MediaType.AUDIO,
                mimeType = "audio/mp4",
                durationMs = durationMs,
                sizeBytes = savedSize,
                sampleRateHz = actualSampleRate,
                bitRateBps = actualBitRate,
                isImported = false,
                ownerLabelSnapshot = ownerSnapshot,
                createdAt = System.currentTimeMillis()
            )
            repo.saveRecording(entity)
            entity
        }.getOrNull()
    }

    private fun discardInternal() {
        timerJob?.cancel()
        val recorder = mediaRecorder
        mediaRecorder = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        releaseResources()
        workingFile?.delete()
        workingFile = null
        RecordingStateHolder.update {
            it.copy(
                phase = RecordingPhase.IDLE,
                elapsedMs = 0L,
                amplitude = 0,
                activeWorkingFilePath = null,
                interruptionNote = null
            )
        }
        stopForegroundCompat()
        stopSelf()
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (RecordingStateHolder.state.value.phase == RecordingPhase.RECORDING) {
                val totalElapsed = accumulatedMs + (System.currentTimeMillis() - activeSegmentStartMs).coerceAtLeast(0L)
                val amp = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                RecordingStateHolder.update {
                    it.copy(elapsedMs = totalElapsed, amplitude = amp)
                }
                if ((totalElapsed / 1000L) != ((totalElapsed - 150L) / 1000L)) {
                    updateNotification(isPaused = false, elapsedMs = totalElapsed)
                }
                delay(150L)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.recording_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.recording_channel_description)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(isPaused: Boolean, elapsedMs: Long): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseOrResumeAction = if (isPaused) {
            val resumePi = PendingIntent.getService(
                this,
                1,
                Intent(this, AudioRecordingService::class.java).apply { action = ACTION_RESUME },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action(android.R.drawable.ic_media_play, "استكمال", resumePi)
        } else {
            val pausePi = PendingIntent.getService(
                this,
                2,
                Intent(this, AudioRecordingService::class.java).apply { action = ACTION_PAUSE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action(android.R.drawable.ic_media_pause, "إيقاف مؤقت", pausePi)
        }

        val stopPi = PendingIntent.getService(
            this,
            3,
            Intent(this, AudioRecordingService::class.java).apply { action = ACTION_STOP_SAVE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopAction = NotificationCompat.Action(android.R.drawable.ic_menu_save, "إنهاء وحفظ", stopPi)

        val statusText = if (isPaused) "التسجيل متوقف مؤقتاً" else "جاري تسجيل الدرس"
        val formattedTime = formatDurationTimer(elapsedMs)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("رفيق الشيخ • $statusText")
            .setContentText("المدة: $formattedTime")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(pauseOrResumeAction)
            .addAction(stopAction)
            .build()
    }

    private fun updateNotification(isPaused: Boolean, elapsedMs: Long) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(isPaused, elapsedMs))
    }

    private fun requestAudioFocus() {
        val am = getSystemService(AudioManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
            )
        }
    }

    private fun abandonAudioFocus() {
        val am = getSystemService(AudioManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(audioFocusListener)
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RafiqAlSheikh::RecordingLock").apply {
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun releaseResources() {
        abandonAudioFocus()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        val phase = RecordingStateHolder.state.value.phase
        if (phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED) {
            val recorder = mediaRecorder
            mediaRecorder = null
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
        timerJob?.cancel()
        releaseResources()
        serviceScope.cancel()
        super.onDestroy()
    }
}

fun formatDurationTimer(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
