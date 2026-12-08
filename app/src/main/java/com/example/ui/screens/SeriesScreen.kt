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
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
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
import com.example.data.local.RecordingEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.SeriesPartEntity
import com.example.ui.components.EmptyStateCard

@Composable
fun SeriesScreen(
    seriesList: List<SeriesEntity>,
    allParts: List<SeriesPartEntity>,
    allRecordings: List<RecordingEntity>,
    onOpenSeries: (String) -> Unit,
    onCreateSeries: (title: String, topic: String, description: String) -> Unit,
    onUpdateSeries: (SeriesEntity) -> Unit,
    onToggleArchiveSeries: (SeriesEntity) -> Unit,
    onDeleteSeries: (SeriesEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingSeries by remember { mutableStateOf<SeriesEntity?>(null) }
    var deletingSeries by remember { mutableStateOf<SeriesEntity?>(null) }

    val filteredSeries = remember(seriesList, selectedTab) {
        if (selectedTab == 0) seriesList.filter { !it.isArchived } else seriesList.filter { it.isArchived }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("series_screen"),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("سلسلة جديدة") },
                modifier = Modifier.testTag("add_series_fab")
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
                    text = "الدروس العامة والسلاسل",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "سلاسل مستقلة عن الكتب بأجزاء مرقمة تلقائياً ويمكن استكمالها في أي يوم",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("السلاسل النشطة (${seriesList.count { !it.isArchived }})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("المؤرشفة (${seriesList.count { it.isArchived }})") }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (filteredSeries.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Filled.LibraryBooks,
                            title = if (selectedTab == 0) "لا توجد سلاسل دروس عامة" else "لا توجد سلاسل مؤرشفة",
                            subtitle = "أنشئ سلسلة موضوعية (مثل: سلسلة الآداب أو خطب الجمعة) وأضف أجزاءها في أيام مختلفة.",
                            actionLabel = if (selectedTab == 0) "إنشاء سلسلة جديدة" else null,
                            onAction = if (selectedTab == 0) ({ showAddDialog = true }) else null
                        )
                    }
                } else {
                    items(filteredSeries, key = { it.id }) { seriesItem ->
                        val partsCount = allParts.count { it.seriesId == seriesItem.id }
                        val recCount = allRecordings.count { it.seriesId == seriesItem.id }
                        SeriesCardItem(
                            series = seriesItem,
                            partsCount = partsCount,
                            recordingCount = recCount,
                            onClick = { onOpenSeries(seriesItem.id) },
                            onEdit = { editingSeries = seriesItem },
                            onToggleArchive = { onToggleArchiveSeries(seriesItem) },
                            onDelete = { deletingSeries = seriesItem }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        SeriesFormDialog(
            initialSeries = null,
            onDismiss = { showAddDialog = false },
            onConfirm = { title, topic, desc ->
                onCreateSeries(title, topic, desc)
                showAddDialog = false
            }
        )
    }

    editingSeries?.let { item ->
        SeriesFormDialog(
            initialSeries = item,
            onDismiss = { editingSeries = null },
            onConfirm = { title, topic, desc ->
                onUpdateSeries(item.copy(title = title.trim(), topic = topic.trim(), description = desc.trim()))
                editingSeries = null
            }
        )
    }

    deletingSeries?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingSeries = null },
            title = { Text("حذف السلسلة") },
            text = {
                Text(
                    "هل تريد حذف سلسلة «${item.title}» من القائمة؟\n" +
                        "ملاحظة مطمئنة: لن يتم حذف ملفات التسجيل المحفوظة في مجلد السلسلة."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteSeries(item)
                    deletingSeries = null
                }) {
                    Text("حذف من القائمة")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSeries = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun SeriesCardItem(
    series: SeriesEntity,
    partsCount: Int,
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
            .testTag("series_card_${series.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = series.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (series.topic.isNotBlank()) {
                        Text(
                            text = "الموضوع: ${series.topic}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                androidx.compose.foundation.layout.Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "خيارات السلسلة")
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
                            text = { Text(if (series.isArchived) "استعادة للقائمة النشطة" else "أرشفة السلسلة") },
                            leadingIcon = {
                                Icon(
                                    if (series.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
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
            if (series.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = series.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "$partsCount جزء • $recordingCount تسجيل",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
fun SeriesFormDialog(
    initialSeries: SeriesEntity?,
    onDismiss: () -> Unit,
    onConfirm: (title: String, topic: String, description: String) -> Unit
) {
    var title by remember { mutableStateOf(initialSeries?.title ?: "") }
    var topic by remember { mutableStateOf(initialSeries?.topic ?: "") }
    var description by remember { mutableStateOf(initialSeries?.description ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialSeries == null) "سلسلة دروس جديدة" else "تعديل السلسلة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان السلسلة *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("series_title_input")
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("الموضوع العام (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("ملاحظات ووصف السلسلة") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = { onConfirm(title, topic, description) },
                modifier = Modifier.testTag("save_series_button")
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
