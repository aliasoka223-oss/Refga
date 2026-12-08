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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import com.example.data.local.BookEntity
import com.example.data.local.BookLessonEntity
import com.example.data.local.RecordingEntity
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
fun BookDetailScreen(
    book: BookEntity?,
    lessons: List<BookLessonEntity>,
    recordings: List<RecordingEntity>,
    playbackState: PlaybackState,
    storageManager: RafiqStorageManager,
    onBack: () -> Unit,
    onAddLesson: (title: String, dateMillis: Long, durationMs: Long, notes: String) -> Unit,
    onUpdateLesson: (lessonId: String, title: String, durationMs: Long, notes: String) -> Unit,
    onDeleteLesson: (String) -> Unit,
    onRecordNewLesson: (BookEntity) -> Unit,
    onRecordForLesson: (BookEntity, BookLessonEntity) -> Unit,
    onImportForBook: (BookEntity, BookLessonEntity?) -> Unit,
    onTogglePlayRecording: (RecordingEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAddLessonDialog by remember { mutableStateOf(false) }
    var editingLesson by remember { mutableStateOf<BookLessonEntity?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("book_detail_screen"),
        topBar = {
            TopAppBar(
                title = { Text(book?.title ?: "تفاصيل الكتاب") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("book_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (book == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("تعذر العثور على الكتاب")
            }
            return@Scaffold
        }

        val lastLesson = lessons.maxByOrNull { it.lessonNumber }
        val nextLessonNumber = (lastLesson?.lessonNumber ?: 0) + 1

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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (book.author.isNotBlank()) {
                            Text(
                                text = "المؤلف: ${book.author}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (book.description.isNotBlank()) {
                            Text(
                                text = book.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            text = "الحالة: ${if (book.isArchived) "مؤرشف" else "نشط"} • عدد الدروس: ${lessons.size} • التسجيلات: ${recordings.size}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (lastLesson != null) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("last_book_lesson_card"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "آخر درس تم تسجيله:",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "الدرس ${lastLesson.lessonNumber}: ${lastLesson.title}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "بتاريخ ${formatArabicDate(lastLesson.dateMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { onRecordNewLesson(book) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("continue_book_explanation_button")
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("استكمال الشرح • تسجيل الدرس $nextLessonNumber")
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (lastLesson == null) {
                        Button(
                            onClick = { onRecordNewLesson(book) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("record_book_lesson_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("تسجيل الدرس الأول")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showAddLessonDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("add_book_lesson_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إضافة درس")
                        }
                        OutlinedButton(
                            onClick = { onImportForBook(book, null) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_book_media_button")
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد ملف")
                        }
                    }
                }
            }

            if (lessons.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.AutoStories,
                        title = "لا توجد دروس في هذا الكتاب بعد",
                        subtitle = "اضغط على «تسجيل الدرس الأول» أو «إضافة درس» ليتم الترقيم تلقائياً."
                    )
                }
            } else {
                items(lessons, key = { it.id }) { lesson ->
                    val lessonRecordings = recordings.filter { it.bookLessonId == lesson.id }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("book_lesson_card_${lesson.lessonNumber}"),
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
                                        text = "الدرس ${lesson.lessonNumber}: ${lesson.title}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val durStr = if (lesson.durationMs > 0L) " • المدة: ${formatDurationTimer(lesson.durationMs)}" else ""
                                    Text(
                                        text = "التاريخ: ${formatArabicDate(lesson.dateMillis)}$durStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(onClick = { onRecordForLesson(book, lesson) }) {
                                        Icon(
                                            Icons.Default.Mic,
                                            contentDescription = "تسجيل لهذا الدرس",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { editingLesson = lesson }) {
                                        Icon(Icons.Default.Edit, contentDescription = "تعديل الدرس")
                                    }
                                    IconButton(onClick = { onDeleteLesson(lesson.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "حذف الدرس")
                                    }
                                }
                            }

                            if (lesson.notes.isNotBlank()) {
                                Text(
                                    text = "ملاحظات: ${lesson.notes}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            lessonRecordings.forEach { rec ->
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

            val unlinkedRecordings = recordings.filter { rec ->
                rec.bookLessonId == null || lessons.none { it.id == rec.bookLessonId }
            }
            if (unlinkedRecordings.isNotEmpty()) {
                item {
                    Text(
                        text = "تسجيلات أخرى مرتبطة بالكتاب",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(unlinkedRecordings, key = { it.id }) { rec ->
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

    if (showAddLessonDialog) {
        val nextNum = (lessons.maxOfOrNull { it.lessonNumber } ?: 0) + 1
        LessonFormDialog(
            numberPreview = nextNum,
            initialTitle = "",
            initialNotes = "",
            initialDurationMinutes = 0,
            isPartLabel = false,
            onDismiss = { showAddLessonDialog = false },
            onConfirm = { title, durationMins, notes ->
                onAddLesson(title, System.currentTimeMillis(), durationMins * 60_000L, notes)
                showAddLessonDialog = false
            }
        )
    }

    editingLesson?.let { lesson ->
        LessonFormDialog(
            numberPreview = lesson.lessonNumber,
            initialTitle = lesson.title,
            initialNotes = lesson.notes,
            initialDurationMinutes = (lesson.durationMs / 60_000L).toInt(),
            isPartLabel = false,
            onDismiss = { editingLesson = null },
            onConfirm = { title, durationMins, notes ->
                onUpdateLesson(
                    lesson.id,
                    title.trim().ifEmpty { "الدرس ${lesson.lessonNumber}" },
                    if (durationMins > 0) durationMins * 60_000L else lesson.durationMs,
                    notes.trim()
                )
                editingLesson = null
            }
        )
    }
}

@Composable
fun LessonFormDialog(
    numberPreview: Int,
    initialTitle: String,
    initialNotes: String,
    initialDurationMinutes: Int,
    isPartLabel: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (title: String, durationMinutes: Int, notes: String) -> Unit
) {
    val itemWord = if (isPartLabel) "الجزء" else "الدرس"
    var title by remember { mutableStateOf(initialTitle) }
    var durationStr by remember { mutableStateOf(if (initialDurationMinutes > 0) initialDurationMinutes.toString() else "") }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$itemWord رقم $numberPreview") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان $itemWord (أو يترك للافتراضي)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lesson_title_input")
                )
                OutlinedTextField(
                    value = durationStr,
                    onValueChange = { durationStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("المدة التقريبية بالدقائق (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات $itemWord (اختياري)") },
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lesson_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = durationStr.toIntOrNull() ?: 0
                    onConfirm(title, mins, notes)
                },
                modifier = Modifier.testTag("save_lesson_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
