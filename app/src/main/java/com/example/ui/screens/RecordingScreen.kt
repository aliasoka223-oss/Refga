package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.local.BookEntity
import com.example.data.local.RecordingEntity
import com.example.data.local.SeriesEntity
import com.example.data.model.AudioQualityPreset
import com.example.data.model.RecordingOwnerType
import com.example.recording.PlaybackState
import com.example.recording.RecordingPhase
import com.example.recording.RecordingTarget
import com.example.recording.RecordingUiState
import com.example.recording.formatDurationTimer
import com.example.storage.RafiqStorageManager
import com.example.ui.components.formatFileSizeArabic
import com.example.ui.components.launchShareRecording
import com.example.ui.theme.RecordingPausedAmber
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.SuccessGreen

@Composable
fun RecordingScreen(
    recordingState: RecordingUiState,
    audioQuality: AudioQualityPreset,
    books: List<BookEntity>,
    series: List<SeriesEntity>,
    pendingIncompleteCount: Int,
    playbackState: PlaybackState,
    storageManager: RafiqStorageManager,
    onOpenRecoveryDialog: () -> Unit,
    onUpdateTarget: (RecordingTarget) -> Unit,
    onStartRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopAndSaveRecording: () -> Unit,
    onTogglePlaySaved: (RecordingEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var permissionDeniedNote by remember { mutableStateOf(false) }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            permissionDeniedNote = false
            onStartRecording()
        } else {
            permissionDeniedNote = true
        }
    }

    val startWithPermissionCheck = {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

        if (hasMic && hasNotif) {
            permissionDeniedNote = false
            onStartRecording()
        } else {
            val reqs = buildList {
                if (!hasMic) add(Manifest.permission.RECORD_AUDIO)
                if (!hasNotif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionsLauncher.launch(reqs)
        }
    }

    val isIdle = recordingState.phase == RecordingPhase.IDLE
    val isRecording = recordingState.phase == RecordingPhase.RECORDING
    val isPaused = recordingState.phase == RecordingPhase.PAUSED
    val isSaving = recordingState.phase == RecordingPhase.SAVING
    val hasValidLink = recordingState.target.isValidLink()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("recording_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "التسجيل الصوتي",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${audioQuality.description} • يستمر في الخلفية وإغلاق الشاشة",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (pendingIncompleteCount > 0) {
            item {
                Card(
                    onClick = onOpenRecoveryDialog,
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "يوجد $pendingIncompleteCount تسجيل غير مكتمل متبقي — اضغط للاسترداد والحفظ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Giant Counter & Waveform Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isRecording -> RecordingRed.copy(alpha = 0.08f)
                        isPaused -> RecordingPausedAmber.copy(alpha = 0.10f)
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            isRecording -> RecordingRed
                            isPaused -> RecordingPausedAmber
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(14.dp)
                    ) {}
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when {
                            isRecording -> "جاري التسجيل..."
                            isPaused -> "متوقف مؤقتاً"
                            isSaving -> "جاري الحفظ والتحقق..."
                            else -> "جاهز للتسجيل"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isRecording -> RecordingRed
                            isPaused -> RecordingPausedAmber
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = formatDurationTimer(recordingState.elapsedMs),
                        fontSize = 54.sp,
                        lineHeight = 62.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("recording_timer_text")
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    AmplitudeLevelBar(
                        amplitude = if (isRecording) recordingState.amplitude else 0,
                        barColor = if (isRecording) RecordingRed else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val targetLabel = if (!hasValidLink) {
                        "اختر كتاباً أو سلسلة دروس أدناه لبدء التسجيل"
                    } else {
                        when (recordingState.target.ownerType) {
                            RecordingOwnerType.BOOK_LESSON -> {
                                val bName = recordingState.target.bookTitle ?: "كتاب"
                                val lNum = recordingState.target.lessonNumber?.let { " • الدرس $it" } ?: " • درس جديد"
                                "سيُحفظ في: $bName$lNum"
                            }
                            RecordingOwnerType.SERIES_PART -> {
                                val sName = recordingState.target.seriesTitle ?: "سلسلة"
                                val pNum = recordingState.target.partNumber?.let { " • الجزء $it" } ?: " • جزء جديد"
                                "سيُحفظ في: $sName$pNum"
                            }
                            else -> "اختر كتاباً أو سلسلة دروس"
                        }
                    }
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (hasValidLink) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )

                    if (isRecording || isPaused) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val channelLabel = if (recordingState.channels == 1) "Mono" else "Stereo"
                        val formatInfo = "AAC / M4A • $channelLabel • ${recordingState.sampleRateHz / 1000} kHz • ${recordingState.bitRateBps / 1000} kbps"
                        Text(
                            text = formatInfo,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (recordingState.usedCompatibilityFallback) {
                            Text(
                                text = "تم التعديل لإعداد التوافق المدعوم على هذا الجهاز",
                                style = MaterialTheme.typography.labelSmall,
                                color = RecordingPausedAmber
                            )
                        }
                    }
                }
            }
        }

        val alertMessage = when {
            permissionDeniedNote -> "يتطلب التسجيل الصوتي السماح بإذن الميكروفون."
            recordingState.errorMessage != null -> recordingState.errorMessage
            recordingState.interruptionNote != null -> recordingState.interruptionNote
            else -> null
        }
        if (alertMessage != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = alertMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Control Buttons
        item {
            if (isSaving) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (isIdle) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        enabled = hasValidLink,
                        onClick = startWithPermissionCheck,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .testTag("start_recording_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = RecordingRed),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "بدء التسجيل",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!hasValidLink) {
                        Text(
                            text = "ملاحظة: يجب ربط التسجيل بكتاب أو سلسلة دروس قبل التمكن من بدء التسجيل.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("unlinked_recording_notice")
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = if (isRecording) onPauseRecording else onResumeRecording,
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp)
                            .testTag("pause_resume_recording_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isRecording) "إيقاف مؤقت" else "استكمال",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onStopAndSaveRecording,
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp)
                            .testTag("stop_save_recording_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "إنهاء وحفظ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Strict Linked Target Selector (Book OR Series only)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ربط التسجيل بـ (إلزامي):",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = recordingState.target.customTitle,
                        onValueChange = { onUpdateTarget(recordingState.target.copy(customTitle = it)) },
                        label = { Text("عنوان الدرس / الجزء (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = recordingState.target.ownerType == RecordingOwnerType.BOOK_LESSON,
                            enabled = isIdle,
                            onClick = {
                                val firstBook = books.firstOrNull { !it.isArchived } ?: books.firstOrNull()
                                onUpdateTarget(
                                    RecordingTarget(
                                        ownerType = RecordingOwnerType.BOOK_LESSON,
                                        bookId = firstBook?.id,
                                        bookTitle = firstBook?.title,
                                        bookFolderName = firstBook?.folderName,
                                        customTitle = recordingState.target.customTitle
                                    )
                                )
                            },
                            label = { Text("كتاب") },
                            leadingIcon = { Icon(Icons.Default.AutoStories, null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("record_target_book_chip")
                        )
                        FilterChip(
                            selected = recordingState.target.ownerType == RecordingOwnerType.SERIES_PART,
                            enabled = isIdle,
                            onClick = {
                                val firstSeries = series.firstOrNull { !it.isArchived } ?: series.firstOrNull()
                                onUpdateTarget(
                                    RecordingTarget(
                                        ownerType = RecordingOwnerType.SERIES_PART,
                                        seriesId = firstSeries?.id,
                                        seriesTitle = firstSeries?.title,
                                        seriesFolderName = firstSeries?.folderName,
                                        customTitle = recordingState.target.customTitle
                                    )
                                )
                            },
                            label = { Text("سلسلة دروس عامة") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.LibraryBooks, null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("record_target_series_chip")
                        )
                    }

                    if (recordingState.target.ownerType == RecordingOwnerType.BOOK_LESSON) {
                        val activeBooks = books.filter { !it.isArchived }.ifEmpty { books }
                        if (activeBooks.isEmpty()) {
                            Text(
                                "لا توجد كتب بعد. أضف كتاباً من قسم الكتب أولاً لتسجيل شرحه.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            activeBooks.forEach { b ->
                                FilterChip(
                                    selected = recordingState.target.bookId == b.id,
                                    enabled = isIdle,
                                    onClick = {
                                        onUpdateTarget(
                                            recordingState.target.copy(
                                                ownerType = RecordingOwnerType.BOOK_LESSON,
                                                bookId = b.id,
                                                bookTitle = b.title,
                                                bookFolderName = b.folderName,
                                                bookLessonId = null,
                                                lessonNumber = null
                                            )
                                        )
                                    },
                                    label = { Text(b.title) }
                                )
                            }
                        }
                    } else {
                        val activeSeries = series.filter { !it.isArchived }.ifEmpty { series }
                        if (activeSeries.isEmpty()) {
                            Text(
                                "لا توجد سلاسل بعد. أضف سلسلة من قسم الدروس العامة أولاً.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            activeSeries.forEach { s ->
                                FilterChip(
                                    selected = recordingState.target.seriesId == s.id,
                                    enabled = isIdle,
                                    onClick = {
                                        onUpdateTarget(
                                            recordingState.target.copy(
                                                ownerType = RecordingOwnerType.SERIES_PART,
                                                seriesId = s.id,
                                                seriesTitle = s.title,
                                                seriesFolderName = s.folderName,
                                                seriesPartId = null,
                                                partNumber = null
                                            )
                                        )
                                    },
                                    label = { Text(s.title) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Last Saved Recording Card
        recordingState.lastSavedRecording?.let { saved ->
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("last_saved_recording_card"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "تم حفظ التسجيل والتحقق من سلامته",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = saved.title,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "المدة: ${formatDurationTimer(saved.durationMs)} • الحجم: ${formatFileSizeArabic(saved.sizeBytes)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        val savedFormat = buildString {
                            append("AAC/M4A • Mono")
                            if (saved.sampleRateHz > 0) append(" • ${saved.sampleRateHz / 1000} kHz")
                            if (saved.bitRateBps > 0) append(" • ${saved.bitRateBps / 1000} kbps")
                        }
                        Text(
                            text = "الصيغة الفعلية: $savedFormat",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "المجلد: ${saved.relativeFolder}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val isPlaying = playbackState.activeUri == saved.uriString && playbackState.isPlaying
                            Button(onClick = { onTogglePlaySaved(saved) }, modifier = Modifier.weight(1f)) {
                                Icon(
                                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (isPlaying) "إيقاف" else "تشغيل")
                            }
                            FilledTonalButton(
                                onClick = {
                                    launchShareRecording(context, storageManager, saved.uriString, saved.mimeType, saved.title)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("مشاركة")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmplitudeLevelBar(
    amplitude: Int,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val normalized = (amplitude.coerceIn(0, 28000) / 28000f)
    Canvas(modifier = modifier) {
        val barCount = 24
        val spacing = 6.dp.toPx()
        val barWidth = ((size.width - spacing * (barCount - 1)) / barCount).coerceAtLeast(3f)
        val center = barCount / 2f
        for (i in 0 until barCount) {
            val distanceFactor = 1f - (kotlin.math.abs(i - center) / center) * 0.55f
            val hFraction = (0.14f + normalized * distanceFactor * 0.86f).coerceIn(0.12f, 1f)
            val barHeight = size.height * hFraction
            val x = i * (barWidth + spacing)
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
