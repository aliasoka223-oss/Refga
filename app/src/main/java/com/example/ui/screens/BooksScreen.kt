package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BookEntity
import com.example.data.local.BookLessonEntity
import com.example.data.local.RecordingEntity
import com.example.ui.components.EmptyStateCard

@Composable
fun BooksScreen(
    books: List<BookEntity>,
    allLessons: List<BookLessonEntity>,
    allRecordings: List<RecordingEntity>,
    onOpenBook: (String) -> Unit,
    onCreateBook: (title: String, author: String, description: String) -> Unit,
    onUpdateBook: (BookEntity) -> Unit,
    onToggleArchiveBook: (BookEntity) -> Unit,
    onDeleteBook: (BookEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Active, 1 = Archived
    var showAddDialog by remember { mutableStateOf(false) }
    var editingBook by remember { mutableStateOf<BookEntity?>(null) }
    var deletingBook by remember { mutableStateOf<BookEntity?>(null) }

    val filteredBooks = remember(books, selectedTab) {
        if (selectedTab == 0) books.filter { !it.isArchived } else books.filter { it.isArchived }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("books_screen"),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("كتاب جديد") },
                modifier = Modifier.testTag("add_book_fab")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = "الكتب العلمية",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "يمكنك متابعة عدة كتب نشطة في وقت واحد مع ترقيم تلقائي للدروس",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("الكتب النشطة (${books.count { !it.isArchived }})") },
                    modifier = Modifier.testTag("tab_active_books")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("المؤرشفة (${books.count { it.isArchived }})") },
                    modifier = Modifier.testTag("tab_archived_books")
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (filteredBooks.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.AutoStories,
                            title = if (selectedTab == 0) "لا توجد كتب نشطة" else "لا توجد كتب مؤرشفة",
                            subtitle = if (selectedTab == 0) {
                                "أضف كتاباً لبدء تنظيم الدروس والملاحظات والتسجيلات الخاصة به."
                            } else {
                                "الكتب التي تنهيها وتؤرشفها تظهر هنا مع بقاء جميع دروسها محفوظة."
                            },
                            actionLabel = if (selectedTab == 0) "إضافة كتاب جديد" else null,
                            onAction = if (selectedTab == 0) ({ showAddDialog = true }) else null
                        )
                    }
                } else {
                    items(filteredBooks, key = { it.id }) { book ->
                        val lessonCount = allLessons.count { it.bookId == book.id }
                        val recCount = allRecordings.count { it.bookId == book.id }
                        BookCardItem(
                            book = book,
                            lessonCount = lessonCount,
                            recordingCount = recCount,
                            onClick = { onOpenBook(book.id) },
                            onEdit = { editingBook = book },
                            onToggleArchive = { onToggleArchiveBook(book) },
                            onDelete = { deletingBook = book }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        BookFormDialog(
            initialBook = null,
            onDismiss = { showAddDialog = false },
            onConfirm = { title, author, desc ->
                onCreateBook(title, author, desc)
                showAddDialog = false
            }
        )
    }

    editingBook?.let { book ->
        BookFormDialog(
            initialBook = book,
            onDismiss = { editingBook = null },
            onConfirm = { title, author, desc ->
                onUpdateBook(book.copy(title = title.trim(), author = author.trim(), description = desc.trim()))
                editingBook = null
            }
        )
    }

    deletingBook?.let { book ->
        AlertDialog(
            onDismissRequest = { deletingBook = null },
            title = { Text("حذف الكتاب") },
            text = {
                Text(
                    "هل تريد حذف كتاب «${book.title}» من القائمة؟\n" +
                        "ملاحظة مطمئنة: لن يتم حذف ملفات التسجيل الصوتي أو المرئي المحفوظة في مجلد الكتاب أبداً."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteBook(book)
                    deletingBook = null
                }) {
                    Text("حذف من القائمة")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingBook = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun BookCardItem(
    book: BookEntity,
    lessonCount: Int,
    recordingCount: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("book_card_${book.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoStories,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (book.author.isNotBlank()) {
                        Text(
                            text = "المؤلف: ${book.author}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                androidx.compose.foundation.layout.Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.MoreVert,
                            contentDescription = "خيارات الكتاب"
                        )
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("تعديل") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(if (book.isArchived) "استعادة للقائمة النشطة" else "أرشفة الكتاب") },
                            leadingIcon = {
                                Icon(
                                    if (book.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleArchive()
                            }
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("حذف من القائمة") },
                            leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
            if (book.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = book.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "$lessonCount درس • $recordingCount تسجيل",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun BookFormDialog(
    initialBook: BookEntity?,
    onDismiss: () -> Unit,
    onConfirm: (title: String, author: String, description: String) -> Unit
) {
    var title by remember { mutableStateOf(initialBook?.title ?: "") }
    var author by remember { mutableStateOf(initialBook?.author ?: "") }
    var description by remember { mutableStateOf(initialBook?.description ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialBook == null) "إضافة كتاب جديد" else "تعديل بيانات الكتاب") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("اسم الكتاب *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_title_input")
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("اسم المؤلف (اختياري)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("book_author_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("وصف أو ملاحظات (اختياري)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = { onConfirm(title, author, description) },
                modifier = Modifier.testTag("save_book_button")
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
