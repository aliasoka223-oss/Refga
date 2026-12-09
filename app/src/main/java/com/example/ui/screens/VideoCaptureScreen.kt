package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.BookEntity
import com.example.data.local.SeriesEntity
import com.example.recording.MIN_VIDEO_CAPTURE_FREE_BYTES
import com.example.recording.VideoCapturePhase
import com.example.recording.VideoQualityOption
import com.example.recording.createVideoCaptureUseCase
import com.example.recording.formatDurationTimer
import com.example.recording.hasCameraAndAudioPermissions
import com.example.recording.isRecoverableVideoError
import com.example.recording.mapAudioStateWarning
import com.example.recording.mapVideoFinalizeErrorToArabic
import com.example.recording.requiredVideoPermissions
import com.example.recording.startCameraVideoRecording
import com.example.storage.RafiqStorageManager
import com.example.ui.components.formatFileSizeArabic
import com.example.ui.theme.RecordingPausedAmber
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
fun VideoCaptureScreen(
    books: List<BookEntity>,
    series: List<SeriesEntity>,
    storageManager: RafiqStorageManager,
    onBack: () -> Unit,
    onSaveRecordedVideo: (
        draftFile: File,
        title: String,
        notes: String,
        linkedBookId: String?,
        linkedSeriesId: String?,
        recordedDurationMs: Long,
        explicitTargetUri: Uri?,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var permissionsGranted by remember { mutableStateOf(hasCameraAndAudioPermissions(context)) }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionsGranted = hasCameraAndAudioPermissions(context)
    }

    LaunchedEffect(Unit) {
        if (!permissionsGranted && !permissionRequestedOnce) {
            permissionRequestedOnce = true
            permissionLauncher.launch(requiredVideoPermissions())
        }
    }

    var phase by remember { mutableStateOf(VideoCapturePhase.IDLE) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var selectedQuality by remember { mutableStateOf(VideoQualityOption.SD_480P) }
    var hasBackCamera by remember { mutableStateOf(true) }
    var hasFrontCamera by remember { mutableStateOf(true) }

    var elapsedMs by remember { mutableLongStateOf(0L) }
    var recordedBytes by remember { mutableLongStateOf(0L) }
    var audioWarning by remember { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var interruptionNote by remember { mutableStateOf<String?>(null) }
    var showLeaveActiveDialog by remember { mutableStateOf(false) }
    var discardOnFinalize by remember { mutableStateOf(false) }

    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var videoCaptureUseCase by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var currentDraftFile by remember { mutableStateOf<File?>(null) }
    var completedDraftFile by remember { mutableStateOf<File?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val stopRecordingNow: (Boolean) -> Unit = { discard ->
        val rec = activeRecording
        if (rec != null) {
            discardOnFinalize = discard
            phase = VideoCapturePhase.FINALIZING
            runCatching { rec.stop() }
        } else if (discard) {
            currentDraftFile?.delete()
            currentDraftFile = null
            onBack()
        }
    }

    BackHandler {
        when (phase) {
            VideoCapturePhase.RECORDING, VideoCapturePhase.PAUSED -> showLeaveActiveDialog = true
            VideoCapturePhase.FINALIZING -> Unit
            VideoCapturePhase.PREVIEW_REVIEW -> {
                completedDraftFile?.delete()
                completedDraftFile = null
                onBack()
            }
            VideoCapturePhase.IDLE -> onBack()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val rec = activeRecording
                if (rec != null && (phase == VideoCapturePhase.RECORDING || phase == VideoCapturePhase.PAUSED)) {
                    interruptionNote = "توقف التصوير عند الخروج من الشاشة وتم حفظ الفيديو المسجل للمعاينة."
                    discardOnFinalize = false
                    phase = VideoCapturePhase.FINALIZING
                    runCatching { rec.stop() }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val rec = activeRecording
            activeRecording = null
            runCatching { rec?.stop() }
            runCatching { cameraProvider?.unbindAll() }
            if (phase != VideoCapturePhase.PREVIEW_REVIEW) {
                currentDraftFile?.delete()
                completedDraftFile?.delete()
            }
        }
    }

    if (!permissionsGranted) {
        VideoPermissionsRationaleScreen(
            onBack = onBack,
            onRequestPermissions = { permissionLauncher.launch(requiredVideoPermissions()) },
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            },
            modifier = modifier
        )
        return
    }

    val isInPreviewReview = phase == VideoCapturePhase.PREVIEW_REVIEW

    LaunchedEffect(permissionsGranted, useFrontCamera, selectedQuality, isInPreviewReview) {
        if (!permissionsGranted) return@LaunchedEffect
        runCatching {
            val provider = cameraProvider ?: awaitCameraProvider(context).also { cameraProvider = it }
            if (isInPreviewReview) {
                provider.unbindAll()
                return@LaunchedEffect
            }

            val backAvailable = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
            val frontAvailable = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
            hasBackCamera = backAvailable
            hasFrontCamera = frontAvailable

            if (!backAvailable && !frontAvailable) {
                cameraError = "لم يتم العثور على كاميرا متاحة على هذا الجهاز."
                return@LaunchedEffect
            }
            if (useFrontCamera && !frontAvailable) {
                useFrontCamera = false
                return@LaunchedEffect
            }
            if (!useFrontCamera && !backAvailable && frontAvailable) {
                useFrontCamera = true
                return@LaunchedEffect
            }

            val selector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            val preview = Preview.Builder().build().apply {
                surfaceProvider = previewView.surfaceProvider
            }
            val vc = createVideoCaptureUseCase(selectedQuality)

            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, vc)
            videoCaptureUseCase = vc
            cameraError = null
        }.onFailure { err ->
            cameraError = "تعذر تشغيل الكاميرا: ${err.localizedMessage ?: "خطأ غير متوقع"}"
        }
    }

    if (phase == VideoCapturePhase.PREVIEW_REVIEW && completedDraftFile != null) {
        val draft = completedDraftFile!!
        VideoPreviewReviewScreen(
            draftFile = draft,
            recordedDurationMs = elapsedMs,
            qualityOption = selectedQuality,
            interruptionNote = interruptionNote,
            books = books,
            series = series,
            onRetake = {
                runCatching { draft.delete() }
                completedDraftFile = null
                elapsedMs = 0L
                recordedBytes = 0L
                interruptionNote = null
                audioWarning = null
                phase = VideoCapturePhase.IDLE
            },
            onCancel = {
                runCatching { draft.delete() }
                completedDraftFile = null
                onBack()
            },
            onSave = { title, notes, bookId, seriesId, explicitUri, callback ->
                onSaveRecordedVideo(
                    draft,
                    title,
                    notes,
                    bookId,
                    seriesId,
                    elapsedMs,
                    explicitUri,
                    callback
                )
            },
            modifier = modifier
        )
        return
    }

    val startRecordingAction: () -> Unit = {
        val vc = videoCaptureUseCase
        if (vc == null) {
            cameraError = "الكاميرا ما زالت قيد التهيئة، انتظر لحظة ثم أعد المحاولة."
        } else {
            val pendingDir = storageManager.getPendingVideoDir()
            val freeBytes = storageManager.getAvailableStorageBytes(pendingDir)
            if (freeBytes < MIN_VIDEO_CAPTURE_FREE_BYTES) {
                cameraError = "مساحة التخزين شبه ممتلئة (${formatFileSizeArabic(freeBytes)} متاح). فرّغ 25 ميجابايت على الأقل قبل التصوير."
            } else {
                val draftFile = File(pendingDir, "draft_video_${System.currentTimeMillis()}.mp4")
                currentDraftFile = draftFile
                completedDraftFile = null
                elapsedMs = 0L
                recordedBytes = 0L
                cameraError = null
                audioWarning = null
                interruptionNote = null
                discardOnFinalize = false

                runCatching {
                    val rec = startCameraVideoRecording(context, vc, draftFile) { event ->
                        when (event) {
                            is VideoRecordEvent.Start -> {
                                phase = VideoCapturePhase.RECORDING
                            }

                            is VideoRecordEvent.Pause -> {
                                phase = VideoCapturePhase.PAUSED
                            }

                            is VideoRecordEvent.Resume -> {
                                phase = VideoCapturePhase.RECORDING
                            }

                            is VideoRecordEvent.Status -> {
                                elapsedMs = event.recordingStats.recordedDurationNanos / 1_000_000L
                                recordedBytes = event.recordingStats.numBytesRecorded
                                audioWarning = mapAudioStateWarning(event.recordingStats.audioStats)
                            }

                            is VideoRecordEvent.Finalize -> {
                                activeRecording = null
                                val finalizedFile = currentDraftFile
                                currentDraftFile = null

                                if (discardOnFinalize) {
                                    discardOnFinalize = false
                                    runCatching { finalizedFile?.delete() }
                                    onBack()
                                    return@startCameraVideoRecording
                                }

                                val validFile = finalizedFile != null &&
                                    finalizedFile.exists() &&
                                    finalizedFile.length() > 4096L &&
                                    isRecoverableVideoError(event.error)

                                if (!event.hasError() && validFile) {
                                    completedDraftFile = finalizedFile
                                    phase = VideoCapturePhase.PREVIEW_REVIEW
                                } else if (validFile) {
                                    interruptionNote = interruptionNote ?: mapVideoFinalizeErrorToArabic(event.error)
                                    completedDraftFile = finalizedFile
                                    phase = VideoCapturePhase.PREVIEW_REVIEW
                                } else {
                                    runCatching { finalizedFile?.delete() }
                                    phase = VideoCapturePhase.IDLE
                                    cameraError = mapVideoFinalizeErrorToArabic(event.error)
                                        ?: "تعذر حفظ الفيديو المسجل."
                                }
                            }
                        }
                    }
                    activeRecording = rec
                    phase = VideoCapturePhase.RECORDING
                }.onFailure { err ->
                    runCatching { draftFile.delete() }
                    currentDraftFile = null
                    phase = VideoCapturePhase.IDLE
                    cameraError = "تعذر بدء التسجيل: ${err.localizedMessage ?: "خطأ في الكاميرا"}"
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_capture_screen")
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Top HUD Overlay
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (phase == VideoCapturePhase.RECORDING || phase == VideoCapturePhase.PAUSED) {
                            showLeaveActiveDialog = true
                        } else if (phase != VideoCapturePhase.FINALIZING) {
                            onBack()
                        }
                    },
                    modifier = Modifier.testTag("video_camera_back")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق الكاميرا",
                        tint = Color.White
                    )
                }

                // Timer & status pill
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    when (phase) {
                                        VideoCapturePhase.RECORDING -> RecordingRed
                                        VideoCapturePhase.PAUSED -> RecordingPausedAmber
                                        else -> Color.White.copy(alpha = 0.6f)
                                    }
                                )
                        )
                        val sizeText = if (recordedBytes > 0L) " • ${formatFileSizeArabic(recordedBytes)}" else ""
                        Text(
                            text = "${formatDurationTimer(elapsedMs)}$sizeText",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("video_recording_timer")
                        )
                    }
                }

                Spacer(Modifier.width(48.dp))
            }

            // Quality Selector Row (480p default vs 720p)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VideoQualityOption.entries.forEach { opt ->
                    val selected = selectedQuality == opt
                    FilterChip(
                        selected = selected,
                        enabled = phase == VideoCapturePhase.IDLE,
                        onClick = { selectedQuality = opt },
                        label = { Text(opt.description, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.Black.copy(alpha = 0.45f),
                            labelColor = Color.White,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = Color.Black.copy(alpha = 0.35f),
                            disabledLabelColor = Color.White.copy(alpha = 0.65f),
                            disabledSelectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .testTag("quality_${opt.shortLabel}_chip")
                    )
                }
            }
        }

        // Bottom Controls & Alerts
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val notice = cameraError ?: audioWarning
            if (notice != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = notice,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            when (phase) {
                VideoCapturePhase.IDLE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val canSwitch = hasFrontCamera && hasBackCamera
                        IconButton(
                            onClick = { useFrontCamera = !useFrontCamera },
                            enabled = canSwitch,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (canSwitch) 0.18f else 0.06f))
                                .testTag("switch_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cameraswitch,
                                contentDescription = if (useFrontCamera) "التبديل للكاميرا الخلفية" else "التبديل للكاميرا الأمامية",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Button(
                            onClick = startRecordingAction,
                            enabled = cameraError == null || videoCaptureUseCase != null,
                            colors = ButtonDefaults.buttonColors(containerColor = RecordingRed),
                            shape = RoundedCornerShape(32.dp),
                            modifier = Modifier
                                .height(60.dp)
                                .testTag("start_video_capture_button")
                        ) {
                            Icon(Icons.Default.FiberManualRecord, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "بدء التصوير",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "الصوت مفعّل",
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (useFrontCamera) "أمامية" else "خلفية",
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                VideoCapturePhase.RECORDING, VideoCapturePhase.PAUSED -> {
                    val isPaused = phase == VideoCapturePhase.PAUSED
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (isPaused) {
                                    runCatching { activeRecording?.resume() }
                                } else {
                                    runCatching { activeRecording?.pause() }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("pause_resume_video_button")
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isPaused) "استكمال" else "إيقاف مؤقت",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = { stopRecordingNow(false) },
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("stop_video_capture_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إنهاء ومعاينة", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                VideoCapturePhase.FINALIZING -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        Text("جاري إنهاء الفيديو وتجهيز المعاينة...", color = Color.White)
                    }
                }

                VideoCapturePhase.PREVIEW_REVIEW -> Unit
            }
        }
    }

    if (showLeaveActiveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveActiveDialog = false },
            title = { Text("التصوير قيد التشغيل") },
            text = { Text("هل تريد إنهاء التصوير الحالي ومعاينته قبل الحفظ أم تجاهله؟") },
            confirmButton = {
                Button(onClick = {
                    showLeaveActiveDialog = false
                    stopRecordingNow(false)
                }) {
                    Text("إنهاء ومعاينة")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showLeaveActiveDialog = false
                        stopRecordingNow(true)
                    }) {
                        Text("تجاهل والرجوع")
                    }
                    TextButton(onClick = { showLeaveActiveDialog = false }) {
                        Text("متابعة التصوير")
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPermissionsRationaleScreen(
    onBack: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("تصوير محاضرة جديدة") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Videocam,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "مطلوب أذونات الكاميرا والميكروفون",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "لتصوير المحاضرات المرئية بجودة واضحة مع تسجيل الصوت وحفظها مباشرة في مجلد «رفيق الشيخ/المحاضرات المرئية».",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onRequestPermissions,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("grant_video_permissions_button")
            ) {
                Text("منح الأذونات وتشغيل الكاميرا")
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("فتح إعدادات التطبيق")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPreviewReviewScreen(
    draftFile: File,
    recordedDurationMs: Long,
    qualityOption: VideoQualityOption,
    interruptionNote: String?,
    books: List<BookEntity>,
    series: List<SeriesEntity>,
    onRetake: () -> Unit,
    onCancel: () -> Unit,
    onSave: (
        title: String,
        notes: String,
        bookId: String?,
        seriesId: String?,
        explicitUri: Uri?,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val defaultStamp = remember {
        SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.forLanguageTag("ar")).format(Date())
    }
    var title by remember { mutableStateOf("محاضرة مرئية $defaultStamp") }
    var notes by remember { mutableStateOf("") }
    var linkType by remember { mutableStateOf(0) } // 0 = general, 1 = book, 2 = series
    var selectedBookId by remember { mutableStateOf<String?>(null) }
    var selectedSeriesId by remember { mutableStateOf<String?>(null) }

    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val triggerSave: (Uri?) -> Unit = { explicitUri ->
        isSaving = true
        saveError = null
        onSave(title, notes, selectedBookId, selectedSeriesId, explicitUri) { res ->
            isSaving = false
            res.onFailure { err ->
                saveError = err.localizedMessage ?: "تعذر حفظ الفيديو. تحقق من مساحة التخزين وأذونات المجلد."
            }
        }
    }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        if (uri != null) {
            triggerSave(uri)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("video_preview_review_screen"),
        topBar = {
            TopAppBar(
                title = { Text("معاينة وحفظ المحاضرة") },
                navigationIcon = {
                    IconButton(onClick = { if (!isSaving) onCancel() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "إلغاء")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (interruptionNote != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(interruptionNote, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .testTag("video_preview_player")
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(Uri.fromFile(draftFile))
                            setOnPreparedListener { mp ->
                                mp.isLooping = false
                                seekTo(100)
                                start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Text(
                text = "المدة: ${formatDurationTimer(recordedDurationMs)} • الحجم: ${formatFileSizeArabic(draftFile.length())} • الجودة: ${qualityOption.shortLabel}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = "سيُحفظ الفيديو مباشرة في: ${RafiqStorageManager.ROOT_FOLDER}/${RafiqStorageManager.VIDEO_LECTURES_FOLDER}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("عنوان المحاضرة") },
                singleLine = true,
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recorded_video_title_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات (اختياري)") },
                maxLines = 3,
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recorded_video_notes_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = linkType == 0,
                    enabled = !isSaving,
                    onClick = { linkType = 0; selectedBookId = null; selectedSeriesId = null },
                    label = { Text("محاضرة مرئية") }
                )
                if (books.isNotEmpty()) {
                    FilterChip(
                        selected = linkType == 1,
                        enabled = !isSaving,
                        onClick = { linkType = 1; selectedBookId = books.first().id; selectedSeriesId = null },
                        label = { Text("ربط بكتاب") }
                    )
                }
                if (series.isNotEmpty()) {
                    FilterChip(
                        selected = linkType == 2,
                        enabled = !isSaving,
                        onClick = { linkType = 2; selectedSeriesId = series.first().id; selectedBookId = null },
                        label = { Text("ربط بسلسلة") }
                    )
                }
            }

            if (linkType == 1) {
                books.take(4).forEach { b ->
                    FilterChip(
                        selected = selectedBookId == b.id,
                        enabled = !isSaving,
                        onClick = { selectedBookId = b.id },
                        label = { Text(b.title) }
                    )
                }
            } else if (linkType == 2) {
                series.take(4).forEach { s ->
                    FilterChip(
                        selected = selectedSeriesId == s.id,
                        enabled = !isSaving,
                        onClick = { selectedSeriesId = s.id },
                        label = { Text(s.title) }
                    )
                }
            }

            if (saveError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_save_error_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = saveError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        OutlinedButton(
                            onClick = { createDocLauncher.launch("محاضرة_مرئية_${System.currentTimeMillis()}.mp4") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("حفظ في مجلد يدوياً (SAF)")
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRetake,
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("retake_video_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة التصوير")
                }

                Button(
                    onClick = { triggerSave(null) },
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("save_recorded_video_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("حفظ")
                    }
                }
            }
        }
    }
}

private suspend fun awaitCameraProvider(context: android.content.Context): ProcessCameraProvider {
    return suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    cont.resume(future.get())
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }
}
