package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.RecordingEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.SeriesPartEntity
import com.example.data.model.MediaType
import com.example.recording.PlaybackState
import com.example.recording.formatDurationTimer
import com.example.storage.RafiqStorageManager
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RecordingRowCard
import com.example.ui.components.formatArabicDate
import com.example.ui.components.launchExternalViewer
import com.example.ui.components.launchShareRecording

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreen(
    series: SeriesEntity?,
    parts: List<SeriesPartEntity>,
    recordings: List<RecordingEntity>,
    playbackState: PlaybackState,
    storageManager: RafiqStorageManager,
    onBack: () -> Unit,
    onAddPart: (title: String, dateMillis: Long, durationMs: Long, notes: String) -> Unit,
    onUpdatePart: (partId: String, title: String, durationMs: Long, notes: String) -> Unit,
    onDeletePart: (String) -> Unit,
    onContinueSeriesRecording: (SeriesEntity) -> Unit,
    onRecordForPart: (SeriesEntity, SeriesPartEntity) -> Unit,
    onImportForSeries: (SeriesEntity, SeriesPartEntity?) -> Unit,
    onTogglePlayRecording: (RecordingEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAddPartDialog by remember { mutableStateOf(false) }
    var editingPart by remember { mutableStateOf<SeriesPartEntity?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("series_detail_screen"),
        topBar = {
            TopAppBar(
                title = { Text(series?.title ?: "تفاصيل السلسلة") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("series_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (series == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("تعذر العثور على السلسلة")
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = series.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (series.topic.isNotBlank()) {
                            Text(
                                text = "الموضوع: ${series.topic}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        if (series.description.isNotBlank()) {
                            Text(
                                text = series.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            text = "عدد الأجزاء: ${parts.size} • عدد التسجيلات: ${recordings.size}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            val nextPartNumber = (parts.maxOfOrNull { it.partNumber } ?: 0) + 1
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onContinueSeriesRecording(series) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("continue_series_record_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("استكمال السلسلة • تسجيل الجزء $nextPartNumber")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showAddPartDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("add_series_part_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إضافة جزء")
                        }
                        OutlinedButton(
                            onClick = { onImportForSeries(series, null) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد ملف")
                        }
                    }
                }
            }

            if (parts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Filled.LibraryBooks,
                        title = "لا توجد أجزاء مسجلة بعد",
                        subtitle = "ابدأ بتسجيل الجزء الأول أو أضف جزءاً يدوياً، ويمكنك استكمال السلسلة في أيام متفرقة."
                    )
                }
            } else {
                items(parts, key = { it.id }) { part ->
                    val partRecordings = recordings.filter { it.seriesPartId == part.id }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("series_part_card_${part.partNumber}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "الجزء ${part.partNumber}: ${part.title}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val durStr = if (part.durationMs > 0L) " • المدة: ${formatDurationTimer(part.durationMs)}" else ""
                                    Text(
                                        text = "التاريخ: ${formatArabicDate(part.dateMillis)}$durStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(onClick = { onRecordForPart(series, part) }) {
                                        Icon(
                                            Icons.Default.Mic,
                                            contentDescription = "تسجيل لهذا الجزء",
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    IconButton(onClick = { editingPart = part }) {
                                        Icon(Icons.Default.Edit, contentDescription = "تعديل الجزء")
                                    }
                                    IconButton(onClick = { onDeletePart(part.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "حذف الجزء")
                                    }
                                }
                            }

                            if (part.notes.isNotBlank()) {
                                Text(
                                    text = "ملاحظات: ${part.notes}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            partRecordings.forEach { rec ->
                                RecordingRowCard(
                                    recording = rec,
                                    isPlayingThis = playbackState.activeUri == rec.uriString && playbackState.isPlaying,
                                    onPlayOrOpen = {
                                        if (rec.mediaType == MediaType.VIDEO) {
                                            launchExternalViewer(context, storageManager, rec.uriString, rec.mimeType)
                                        } else {
                                            onTogglePlayRecording(rec)
                                        }
                                    },
                                    onShare = {
                                        launchShareRecording(context, storageManager, rec.uriString, rec.mimeType, rec.title)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPartDialog) {
        val nextNum = (parts.maxOfOrNull { it.partNumber } ?: 0) + 1
        LessonFormDialog(
            numberPreview = nextNum,
            initialTitle = "",
            initialNotes = "",
            initialDurationMinutes = 0,
            isPartLabel = true,
            onDismiss = { showAddPartDialog = false },
            onConfirm = { title, durationMins, notes ->
                onAddPart(title, System.currentTimeMillis(), durationMins * 60_000L, notes)
                showAddPartDialog = false
            }
        )
    }

    editingPart?.let { part ->
        LessonFormDialog(
            numberPreview = part.partNumber,
            initialTitle = part.title,
            initialNotes = part.notes,
            initialDurationMinutes = (part.durationMs / 60_000L).toInt(),
            isPartLabel = true,
            onDismiss = { editingPart = null },
            onConfirm = { title, durationMins, notes ->
                onUpdatePart(
                    part.id,
                    title.trim().ifEmpty { "الجزء ${part.partNumber}" },
                    if (durationMins > 0) durationMins * 60_000L else part.durationMs,
                    notes.trim()
                )
                editingPart = null
            }
        )
    }
}
