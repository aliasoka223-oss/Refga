package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BookEntity
import com.example.data.local.RecordingEntity
import com.example.data.local.SeriesEntity
import com.example.data.model.MediaType
import com.example.data.preferences.UserSettings
import com.example.recording.PlaybackState
import com.example.storage.RafiqStorageManager
import com.example.storage.StorageFileItem
import com.example.storage.StorageUsageStats
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RecordingRowCard
import com.example.ui.components.formatArabicDate
import com.example.ui.components.formatFileSizeArabic
import com.example.ui.components.launchExternalViewer
import com.example.ui.components.launchShareRecording

@Composable
fun FilesScreen(
    settings: UserSettings,
    currentFolderPath: String,
    folderFiles: List<StorageFileItem>,
    isLoadingFiles: Boolean,
    storageUsage: StorageUsageStats,
    allRecordings: List<RecordingEntity>,
    books: List<BookEntity>,
    series: List<SeriesEntity>,
    playbackState: PlaybackState,
    storageManager: RafiqStorageManager,
    onSelectSafFolder: (Uri?) -> Unit,
    onOpenFolder: (String) -> Unit,
    onNavigateUpFolder: () -> Unit,
    onRefreshFiles: () -> Unit,
    onOpenImportDialog: () -> Unit,
    onExportBackup: () -> Unit,
    onCopyFileToFolder: (StorageFileItem, String) -> Unit,
    onToggleAudioPlayback: (uriString: String, title: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Folder Browser, 1 = Indexed Recordings
    var copyTargetItem by remember { mutableStateOf<StorageFileItem?>(null) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        onSelectSafFolder(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("files_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "مدير الملفات والتسجيلات",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onRefreshFiles) {
                    Icon(Icons.Default.Refresh, contentDescription = "تحديث")
                }
            }

            // SAF Storage Banner
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        storageUsage.safPermissionLost -> MaterialTheme.colorScheme.errorContainer
                        storageUsage.isSafConfigured -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                )
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = when {
                            storageUsage.safPermissionLost ->
                                "تم فقدان صلاحية الوصول للمجلد الخارجي (${settings.storageDisplayName}) — أعد اختياره ليتم الحفظ الخارجي بأمان."
                            storageUsage.isSafConfigured ->
                                "مجلد الهاتف النشط: ${settings.storageDisplayName}"
                            else ->
                                "اختر مجلداً في هاتفك (مثل المستندات) ليظهر مجلد «رفيق الشيخ» وأقسامه في مدير ملفات Android"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (storageUsage.safPermissionLost) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { folderPickerLauncher.launch(null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("choose_saf_folder_button")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    storageUsage.safPermissionLost -> "إعادة منح الإذن"
                                    storageUsage.isSafConfigured -> "تغيير المجلد"
                                    else -> "اختيار المجلد"
                                }
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenImportDialog,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("files_import_button")
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد ملف")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "المستخدم: ${formatFileSizeArabic(storageUsage.totalBytes)} (${storageUsage.fileCount} ملف)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onExportBackup) {
                    Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("نسخة احتياطية")
                }
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("مجلدات رفيق الشيخ") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("كل التسجيلات (${allRecordings.size})") }
            )
        }

        if (selectedTab == 0) {
            // Breadcrumb header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentFolderPath.isNotBlank()) {
                    IconButton(onClick = onNavigateUpFolder) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع للمجلد الأعلى")
                    }
                }
                Text(
                    text = if (currentFolderPath.isBlank()) RafiqStorageManager.ROOT_FOLDER else "${RafiqStorageManager.ROOT_FOLDER}/$currentFolderPath",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isLoadingFiles) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (folderFiles.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Folder,
                                title = "هذا المجلد فارغ حالياً",
                                subtitle = "التسجيلات والملفات المستوردة والنسخ الاحتياطية الخاصة بهذا القسم ستظهر هنا."
                            )
                        }
                    } else {
                        items(folderFiles, key = { it.uriString + it.name }) { item ->
                            FileBrowserItemCard(
                                item = item,
                                onClick = {
                                    if (item.isDirectory) {
                                        onOpenFolder(item.relativePath)
                                    } else if (item.mimeType.startsWith("audio/")) {
                                        onToggleAudioPlayback(item.uriString, item.name)
                                    } else {
                                        launchExternalViewer(context, storageManager, item.uriString, item.mimeType)
                                    }
                                },
                                onCopy = { copyTargetItem = item },
                                onShare = {
                                    launchShareRecording(context, storageManager, item.uriString, item.mimeType, item.name)
                                }
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (allRecordings.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.AudioFile,
                            title = "لا توجد تسجيلات بعد",
                            subtitle = "ابدأ بتسجيل درس أو استيراد ملف صوتي أو مرئي من الهاتف."
                        )
                    }
                } else {
                    items(allRecordings, key = { it.id }) { rec ->
                        RecordingRowCard(
                            recording = rec,
                            isPlayingThis = playbackState.activeUri == rec.uriString && playbackState.isPlaying,
                            onPlayOrOpen = {
                                if (rec.mediaType == MediaType.VIDEO) {
                                    launchExternalViewer(context, storageManager, rec.uriString, rec.mimeType)
                                } else {
                                    onToggleAudioPlayback(rec.uriString, rec.title)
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

    copyTargetItem?.let { item ->
        val destinations = buildList {
            add(RafiqStorageManager.AUDIO_LECTURES_FOLDER to "المحاضرات الصوتية")
            add(RafiqStorageManager.VIDEO_LECTURES_FOLDER to "المحاضرات المرئية")
            add(RafiqStorageManager.BACKUPS_FOLDER to "النسخ الاحتياطية")
            books.forEach { b -> add("${RafiqStorageManager.BOOKS_FOLDER}/${b.folderName}" to "كتاب: ${b.title}") }
            series.forEach { s -> add("${RafiqStorageManager.SERIES_FOLDER}/${s.folderName}" to "سلسلة: ${s.title}") }
        }
        AlertDialog(
            onDismissRequest = { copyTargetItem = null },
            title = { Text("نسخ «${item.name}» إلى:") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(destinations) { (relFolder, label) ->
                        OutlinedButton(
                            onClick = {
                                onCopyFileToFolder(item, relFolder)
                                copyTargetItem = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { copyTargetItem = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun FileBrowserItemCard(
    item: StorageFileItem,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when {
                    item.isDirectory -> Icons.Default.Folder
                    item.mimeType.startsWith("video/") -> Icons.Default.VideoFile
                    else -> Icons.Default.AudioFile
                },
                contentDescription = null,
                tint = if (item.isDirectory) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!item.isDirectory) {
                    val datePart = if (item.lastModified > 0) " • ${formatArabicDate(item.lastModified)}" else ""
                    Text(
                        text = "${formatFileSizeArabic(item.sizeBytes)}$datePart",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "مجلد",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!item.isDirectory) {
                IconButton(onClick = onClick) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "فتح أو تشغيل", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "نسخ إلى مجلد آخر")
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = "مشاركة")
                }
            }
        }
    }
}
