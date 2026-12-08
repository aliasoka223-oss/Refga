package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BookEntity
import com.example.data.local.BookLessonEntity
import com.example.data.local.RecordingEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.SeriesPartEntity
import com.example.data.model.MediaType
import com.example.data.model.RecordingOwnerType
import com.example.recording.PlaybackState
import com.example.recording.RecordingPhase
import com.example.recording.RecordingUiState
import com.example.recording.formatDurationTimer
import com.example.storage.PendingIncompleteRecording
import com.example.storage.RafiqStorageManager
import com.example.ui.theme.RecordingPausedAmber
import com.example.ui.theme.RecordingRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatArabicDate(millis: Long): String {
    val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.forLanguageTag("ar"))
    return sdf.format(Date(millis))
}

fun formatFileSizeArabic(bytes: Long): String {
    if (bytes <= 0L) return "0 ك.ب"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f ج.ب", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f م.ب", mb)
        else -> String.format(Locale.US, "%.0f ك.ب", kb.coerceAtLeast(1.0))
    }
}

fun launchShareRecording(
    context: Context,
    storageManager: RafiqStorageManager,
    uriString: String,
    mimeType: String,
    title: String
) {
    runCatching {
        val intent = storageManager.createShareIntent(uriString, mimeType, title)
        context.startActivity(Intent.createChooser(intent, "مشاركة عبر"))
    }.onFailure {
        Toast.makeText(context, "تعذر فتح نافذة المشاركة لهذا الملف", Toast.LENGTH_SHORT).show()
    }
}

fun launchExternalViewer(
    context: Context,
    storageManager: RafiqStorageManager,
    uriString: String,
    mimeType: String
) {
    runCatching {
        val intent = storageManager.createOpenExternalIntent(uriString, mimeType)
        context.startActivity(Intent.createChooser(intent, "تشغيل عبر"))
    }.onFailure {
        Toast.makeText(context, "لا يوجد تطبيق مناسب لتشغيل هذا الملف", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun ActiveRecordingBanner(
    recordingState: RecordingUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (recordingState.phase != RecordingPhase.RECORDING && recordingState.phase != RecordingPhase.PAUSED) {
        return
    }
    val isPaused = recordingState.phase == RecordingPhase.PAUSED
    val bgColor = if (isPaused) RecordingPausedAmber.copy(alpha = 0.16f) else RecordingRed.copy(alpha = 0.14f)
    val dotColor = if (isPaused) RecordingPausedAmber else RecordingRed
    val label = if (isPaused) "التسجيل متوقف مؤقتاً" else "جاري التسجيل الآن"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("active_recording_banner"),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "$label • ${formatDurationTimer(recordingState.elapsedMs)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "فتح المسجل",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun MiniAudioPlayerBar(
    playbackState: PlaybackState,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (playbackState.activeUri == null) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mini_audio_player"),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("mini_player_toggle")
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "إيقاف مؤقت" else "تشغيل",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playbackState.title.ifBlank { "تشغيل الصوت" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatDurationTimer(playbackState.positionMs)} / ${formatDurationTimer(playbackState.durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("mini_player_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق المشغل"
                    )
                }
            }
            if (playbackState.durationMs > 0L) {
                Slider(
                    value = playbackState.positionMs.toFloat().coerceIn(0f, playbackState.durationMs.toFloat()),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..playbackState.durationMs.toFloat(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun RecordingRowCard(
    recording: RecordingEntity,
    isPlayingThis: Boolean,
    onPlayOrOpen: () -> Unit,
    onShare: () -> Unit,
    onDeleteMetadataOnly: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (recording.mediaType == MediaType.VIDEO) Icons.Default.VideoFile else Icons.Default.AudioFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recording.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val metaParts = buildList {
                    if (recording.durationMs > 0L) add(formatDurationTimer(recording.durationMs))
                    if (recording.sizeBytes > 0L) add(formatFileSizeArabic(recording.sizeBytes))
                    add(formatArabicDate(recording.createdAt))
                    if (recording.isImported) add("مستورد")
                }.joinToString(" • ")
                Text(
                    text = metaParts,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (recording.ownerLabelSnapshot.isNotBlank()) {
                    Text(
                        text = recording.ownerLabelSnapshot,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onPlayOrOpen,
                modifier = Modifier.testTag("play_recording_${recording.id}")
            ) {
                Icon(
                    imageVector = if (isPlayingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (recording.mediaType == MediaType.VIDEO) "تشغيل الفيديو" else "تشغيل الصوت",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onShare,
                modifier = Modifier.testTag("share_recording_${recording.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "مشاركة"
                )
            }
            if (onDeleteMetadataOnly != null) {
                IconButton(onClick = onDeleteMetadataOnly) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "إزالة الربط فقط"
                    )
                }
            }
        }
    }
}

@Composable
fun ImportMediaDialog(
    books: List<BookEntity>,
    series: List<SeriesEntity>,
    allLessons: List<BookLessonEntity>,
    allParts: List<SeriesPartEntity>,
    initialOwnerType: RecordingOwnerType = RecordingOwnerType.AUDIO_LECTURE,
    initialBookId: String? = null,
    initialLessonId: String? = null,
    initialSeriesId: String? = null,
    initialPartId: String? = null,
    onDismiss: () -> Unit,
    onConfirmImport: (
        uri: Uri,
        ownerType: RecordingOwnerType,
        bookId: String?,
        bookLessonId: String?,
        seriesId: String?,
        seriesPartId: String?,
        customTitle: String
    ) -> Unit
) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var ownerType by remember { mutableStateOf(initialOwnerType) }
    var selectedBookId by remember { mutableStateOf(initialBookId ?: books.firstOrNull { !it.isArchived }?.id) }
    var selectedLessonId by remember { mutableStateOf(initialLessonId) }
    var selectedSeriesId by remember { mutableStateOf(initialSeriesId ?: series.firstOrNull { !it.isArchived }?.id) }
    var selectedPartId by remember { mutableStateOf(initialPartId) }
    var customTitle by remember { mutableStateOf("") }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("استيراد ملف صوتي أو مرئي") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "يتم نسخ الملف إلى مجلدات رفيق الشيخ دون حذف الملف الأصلي من هاتفك.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = { pickerLauncher.launch(arrayOf("audio/*", "video/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_import_file_button")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedUri == null) "اختر ملف صوت أو فيديو من الهاتف" else "تم اختيار الملف (اضغط للتغيير)")
                }

                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("عنوان الملف (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("ربط الملف بـ:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = ownerType == RecordingOwnerType.BOOK_LESSON,
                        onClick = { ownerType = RecordingOwnerType.BOOK_LESSON },
                        label = { Text("كتاب") },
                        leadingIcon = { Icon(Icons.Default.AutoStories, null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = ownerType == RecordingOwnerType.SERIES_PART,
                        onClick = { ownerType = RecordingOwnerType.SERIES_PART },
                        label = { Text("سلسلة") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.LibraryBooks, null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = ownerType == RecordingOwnerType.AUDIO_LECTURE || ownerType == RecordingOwnerType.VIDEO_LECTURE,
                        onClick = { ownerType = RecordingOwnerType.AUDIO_LECTURE },
                        label = { Text("محاضرة عامة") }
                    )
                }

                if (ownerType == RecordingOwnerType.BOOK_LESSON) {
                    if (books.isEmpty()) {
                        Text(
                            "لا توجد كتب مضافة بعد. أضف كتاباً أولاً أو اختر محاضرة عامة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text("اختر الكتاب:", style = MaterialTheme.typography.labelMedium)
                        books.filter { !it.isArchived }.ifEmpty { books }.forEach { b ->
                            FilterChip(
                                selected = selectedBookId == b.id,
                                onClick = {
                                    selectedBookId = b.id
                                    selectedLessonId = null
                                },
                                label = { Text(b.title) }
                            )
                        }
                        val lessonsForBook = allLessons.filter { it.bookId == selectedBookId }
                        if (lessonsForBook.isNotEmpty()) {
                            Text("الدرس (أو اتركه فارغاً لإنشاء درس جديد تلقائياً):", style = MaterialTheme.typography.labelMedium)
                            FilterChip(
                                selected = selectedLessonId == null,
                                onClick = { selectedLessonId = null },
                                label = { Text("إنشاء درس جديد تلقائياً") }
                            )
                            lessonsForBook.takeLast(6).forEach { l ->
                                FilterChip(
                                    selected = selectedLessonId == l.id,
                                    onClick = { selectedLessonId = l.id },
                                    label = { Text("الدرس ${l.lessonNumber}: ${l.title}") }
                                )
                            }
                        }
                    }
                } else if (ownerType == RecordingOwnerType.SERIES_PART) {
                    if (series.isEmpty()) {
                        Text(
                            "لا توجد سلاسل مضافة بعد. أضف سلسلة أولاً أو اختر محاضرة عامة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text("اختر السلسلة:", style = MaterialTheme.typography.labelMedium)
                        series.filter { !it.isArchived }.ifEmpty { series }.forEach { s ->
                            FilterChip(
                                selected = selectedSeriesId == s.id,
                                onClick = {
                                    selectedSeriesId = s.id
                                    selectedPartId = null
                                },
                                label = { Text(s.title) }
                            )
                        }
                        val partsForSeries = allParts.filter { it.seriesId == selectedSeriesId }
                        if (partsForSeries.isNotEmpty()) {
                            Text("الجزء (أو اتركه فارغاً لإنشاء جزء جديد تلقائياً):", style = MaterialTheme.typography.labelMedium)
                            FilterChip(
                                selected = selectedPartId == null,
                                onClick = { selectedPartId = null },
                                label = { Text("إنشاء جزء جديد تلقائياً") }
                            )
                            partsForSeries.takeLast(6).forEach { p ->
                                FilterChip(
                                    selected = selectedPartId == p.id,
                                    onClick = { selectedPartId = p.id },
                                    label = { Text("الجزء ${p.partNumber}: ${p.title}") }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val canConfirm = selectedUri != null && when (ownerType) {
                RecordingOwnerType.BOOK_LESSON -> selectedBookId != null
                RecordingOwnerType.SERIES_PART -> selectedSeriesId != null
                else -> true
            }
            Button(
                enabled = canConfirm,
                onClick = {
                    selectedUri?.let { uri ->
                        onConfirmImport(
                            uri,
                            ownerType,
                            selectedBookId,
                            selectedLessonId,
                            selectedSeriesId,
                            selectedPartId,
                            customTitle
                        )
                    }
                }
            ) {
                Text("استيراد وحفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
fun IncompleteRecordingsRecoveryDialog(
    pendingList: List<PendingIncompleteRecording>,
    books: List<BookEntity>,
    series: List<SeriesEntity>,
    onRecover: (
        pending: PendingIncompleteRecording,
        ownerType: RecordingOwnerType,
        bookId: String?,
        seriesId: String?,
        customTitle: String
    ) -> Unit,
    onDismissPending: (PendingIncompleteRecording) -> Unit,
    onClose: () -> Unit
) {
    val first = pendingList.firstOrNull()
    if (first == null) {
        onClose()
        return
    }

    var ownerType by remember(first.filePath) {
        mutableStateOf(
            if (books.isNotEmpty()) RecordingOwnerType.BOOK_LESSON else RecordingOwnerType.SERIES_PART
        )
    }
    var selectedBookId by remember(first.filePath) {
        mutableStateOf(books.firstOrNull { !it.isArchived }?.id ?: books.firstOrNull()?.id)
    }
    var selectedSeriesId by remember(first.filePath) {
        mutableStateOf(series.firstOrNull { !it.isArchived }?.id ?: series.firstOrNull()?.id)
    }
    var customTitle by remember(first.filePath) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onClose,
        icon = { Icon(Icons.Default.Restore, contentDescription = null) },
        title = { Text("استرداد تسجيل غير مكتمل (${pendingList.size})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "تم العثور على ملف تسجيل توقف قبل الحفظ النهائي: ${first.fileName} " +
                        "(${formatFileSizeArabic(first.sizeBytes)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("عنوان الدرس المسترد (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = ownerType == RecordingOwnerType.BOOK_LESSON,
                        onClick = { ownerType = RecordingOwnerType.BOOK_LESSON },
                        label = { Text("كتاب") }
                    )
                    FilterChip(
                        selected = ownerType == RecordingOwnerType.SERIES_PART,
                        onClick = { ownerType = RecordingOwnerType.SERIES_PART },
                        label = { Text("سلسلة") }
                    )
                }
                if (ownerType == RecordingOwnerType.BOOK_LESSON) {
                    if (books.isEmpty()) {
                        Text(
                            "لا توجد كتب مضافة. أضف كتاباً أولاً أو اختر سلسلة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        books.take(6).forEach { b ->
                            FilterChip(
                                selected = selectedBookId == b.id,
                                onClick = { selectedBookId = b.id },
                                label = { Text(b.title) }
                            )
                        }
                    }
                } else {
                    if (series.isEmpty()) {
                        Text(
                            "لا توجد سلاسل مضافة. أضف سلسلة أولاً أو اختر كتاباً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        series.take(6).forEach { s ->
                            FilterChip(
                                selected = selectedSeriesId == s.id,
                                onClick = { selectedSeriesId = s.id },
                                label = { Text(s.title) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val canRecover = (ownerType == RecordingOwnerType.BOOK_LESSON && selectedBookId != null) ||
                (ownerType == RecordingOwnerType.SERIES_PART && selectedSeriesId != null)
            Button(
                enabled = canRecover,
                onClick = {
                    onRecover(first, ownerType, selectedBookId, selectedSeriesId, customTitle)
                }
            ) {
                Text("حفظ وربط")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDismissPending(first) }) {
                    Text("تجاهل وحذف المؤقت")
                }
                TextButton(onClick = onClose) {
                    Text("لاحقاً")
                }
            }
        }
    )
}

