package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.BookEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VideoLectureEntity
import com.example.recording.formatDurationTimer
import com.example.storage.RafiqStorageManager
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatFileSizeArabic
import com.example.ui.components.launchExternalViewer
import com.example.ui.components.launchShareRecording

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoLecturesScreen(
    videoLectures: List<VideoLectureEntity>,
    books: List<BookEntity>,
    series: List<SeriesEntity>,
    storageManager: RafiqStorageManager,
    onBack: () -> Unit,
    onOpenCameraCapture: () -> Unit,
    onImportVideo: (uri: Uri, title: String, notes: String, bookId: String?, seriesId: String?) -> Unit,
    onUpdateVideo: (VideoLectureEntity) -> Unit,
    onDeleteVideoMetadataOnly: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showImportDialog by remember { mutableStateOf(false) }
    var editingLecture by remember { mutableStateOf<VideoLectureEntity?>(null) }
    var playingLecture by remember { mutableStateOf<VideoLectureEntity?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("video_lectures_screen"),
        topBar = {
            TopAppBar(
                title = { Text("المحاضرات المرئية") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("videos_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showImportDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("استيراد فيديو") },
                modifier = Modifier.testTag("import_video_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "قسم المحاضرات المصورة",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "تصوير المحاضرات مباشرة بالكاميرا مع الصوت بجودة 480p أو 720p أو استيراد فيديوهات الهاتف بنسخ آمن دون حذف الأصل.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenCameraCapture,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("record_new_video_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("تصوير محاضرة جديدة")
                    }
                    FilledTonalButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("import_video_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("استيراد فيديو")
                    }
                }
            }

            if (videoLectures.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.VideoFile,
                        title = "لا توجد محاضرات مرئية مضافة",
                        subtitle = "استورد فيديوهات الدروس والمحاضرات من هاتفك لحفظها وتنظيمها ومشاركتها.",
                        actionLabel = "استيراد أول فيديو",
                        onAction = { showImportDialog = true }
                    )
                }
            } else {
                items(videoLectures, key = { it.id }) { video ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.VideoFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = video.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val meta = buildList {
                                        add(formatArabicDate(video.dateMillis))
                                        if (video.durationMs > 0L) add(formatDurationTimer(video.durationMs))
                                        if (video.sizeBytes > 0L) add(formatFileSizeArabic(video.sizeBytes))
                                    }.joinToString(" • ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (video.relativeFolder.isNotBlank()) {
                                        Text(
                                            text = "المجلد: ${video.relativeFolder}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            if (video.notes.isNotBlank()) {
                                Text(
                                    text = "ملاحظات: ${video.notes}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { playingLecture = video },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("تشغيل")
                                }
                                IconButton(
                                    onClick = {
                                        launchExternalViewer(context, storageManager, video.uriString, video.mimeType)
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "فتح بمشغل خارجي")
                                }
                                IconButton(
                                    onClick = {
                                        launchShareRecording(context, storageManager, video.uriString, video.mimeType, video.title)
                                    }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "مشاركة")
                                }
                                IconButton(onClick = { editingLecture = video }) {
                                    Icon(Icons.Default.Edit, contentDescription = "تعديل")
                                }
                                IconButton(onClick = { onDeleteVideoMetadataOnly(video.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "إزالة من القائمة")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        VideoImportDialog(
            books = books,
            series = series,
            onDismiss = { showImportDialog = false },
            onConfirm = { uri, title, notes, bookId, seriesId ->
                onImportVideo(uri, title, notes, bookId, seriesId)
                showImportDialog = false
            }
        )
    }

    editingLecture?.let { lec ->
        var title by remember { mutableStateOf(lec.title) }
        var notes by remember { mutableStateOf(lec.notes) }
        AlertDialog(
            onDismissRequest = { editingLecture = null },
            title = { Text("تعديل بيانات المحاضرة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("عنوان المحاضرة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("ملاحظات") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank(),
                    onClick = {
                        onUpdateVideo(lec.copy(title = title.trim(), notes = notes.trim()))
                        editingLecture = null
                    }
                ) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { editingLecture = null }) { Text("إلغاء") }
            }
        )
    }

    playingLecture?.let { lec ->
        AlertDialog(
            onDismissRequest = { playingLecture = null },
            title = { Text(lec.title) },
            text = {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(Uri.parse(lec.uriString))
                            requestFocus()
                            start()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            },
            confirmButton = {
                TextButton(onClick = { playingLecture = null }) { Text("إغلاق") }
            }
        )
    }
}

@Composable
private fun VideoImportDialog(
    books: List<BookEntity>,
    series: List<SeriesEntity>,
    onDismiss: () -> Unit,
    onConfirm: (Uri, String, String, String?, String?) -> Unit
) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var linkType by remember { mutableStateOf(0) } // 0 = general video, 1 = book, 2 = series
    var selectedBookId by remember { mutableStateOf<String?>(null) }
    var selectedSeriesId by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) selectedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("استيراد محاضرة مرئية") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("video/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedUri == null) "اختيار ملف فيديو من الهاتف" else "تم اختيار الفيديو")
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان المحاضرة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = linkType == 0,
                        onClick = { linkType = 0; selectedBookId = null; selectedSeriesId = null },
                        label = { Text("محاضرة مرئية") }
                    )
                    if (books.isNotEmpty()) {
                        FilterChip(
                            selected = linkType == 1,
                            onClick = { linkType = 1; selectedBookId = books.first().id; selectedSeriesId = null },
                            label = { Text("كتاب") }
                        )
                    }
                    if (series.isNotEmpty()) {
                        FilterChip(
                            selected = linkType == 2,
                            onClick = { linkType = 2; selectedSeriesId = series.first().id; selectedBookId = null },
                            label = { Text("سلسلة") }
                        )
                    }
                }
                if (linkType == 1) {
                    books.take(4).forEach { b ->
                        FilterChip(
                            selected = selectedBookId == b.id,
                            onClick = { selectedBookId = b.id },
                            label = { Text(b.title) }
                        )
                    }
                } else if (linkType == 2) {
                    series.take(4).forEach { s ->
                        FilterChip(
                            selected = selectedSeriesId == s.id,
                            onClick = { selectedSeriesId = s.id },
                            label = { Text(s.title) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedUri != null,
                onClick = {
                    selectedUri?.let { uri ->
                        onConfirm(uri, title, notes, selectedBookId, selectedSeriesId)
                    }
                }
            ) { Text("استيراد وحفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
