package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.recording.formatDurationTimer
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatArabicDate
import com.example.ui.viewmodel.HomeUiState
import com.example.ui.viewmodel.RecentLessonItem

@Composable
fun HomeScreen(
    homeState: HomeUiState,
    pendingIncompleteCount: Int,
    onOpenRecoveryDialog: () -> Unit,
    onNavigateToBooks: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToRecord: () -> Unit,
    onNavigateToFiles: () -> Unit,
    onNavigateToVideos: () -> Unit,
    onNavigateToPosts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onQuickStartLesson: () -> Unit,
    onQuickContinueSeries: () -> Unit,
    onOpenBook: (String) -> Unit,
    onOpenSeries: (String) -> Unit,
    onOpenAddBookDialog: () -> Unit,
    onOpenImportDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Header Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "رفيق الشيخ",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "تنظيم الكتب والدروس والمحاضرات والمنشورات دون إنترنت",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                        IconButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "الإعدادات",
                                tint = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = onQuickStartLesson,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("home_quick_record_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "بدء درس أو تسجيل جديد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Crash / Interruption Recovery Alert
        if (pendingIncompleteCount > 0) {
            item {
                Card(
                    onClick = onOpenRecoveryDialog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_recovery_banner"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "يوجد $pendingIncompleteCount تسجيل غير مكتمل لم يُحفظ نهائياً",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "اضغط هنا لاسترداده وربطه بكتاب أو سلسلة",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        // Summary Stats Grid (2 rows x 3 cards)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatCard(
                        title = "الكتب",
                        count = homeState.activeBooksCount,
                        subtitle = "نشط • ${homeState.archivedBooksCount} مؤرشف",
                        icon = Icons.Default.AutoStories,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onNavigateToBooks,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_books_card")
                    )
                    SummaryStatCard(
                        title = "السلاسل",
                        count = homeState.totalSeriesCount,
                        subtitle = "${homeState.activeSeriesCount} نشطة",
                        icon = Icons.AutoMirrored.Filled.LibraryBooks,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = onNavigateToSeries,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_series_card")
                    )
                    SummaryStatCard(
                        title = "الدروس",
                        count = homeState.recordedLessonsCount,
                        subtitle = "درس وجزء",
                        icon = Icons.Default.Mic,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onNavigateToRecord,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_lessons_card")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatCard(
                        title = "الصوتيات",
                        count = homeState.audioLecturesCount,
                        subtitle = "ملف صوتي",
                        icon = Icons.Default.AudioFile,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = onNavigateToFiles,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_audio_card")
                    )
                    SummaryStatCard(
                        title = "المرئيات",
                        count = homeState.videoLecturesCount,
                        subtitle = "محاضرة فيديو",
                        icon = Icons.Default.VideoFile,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = onNavigateToVideos,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_video_card")
                    )
                    SummaryStatCard(
                        title = "المنشورات",
                        count = homeState.postsCount,
                        subtitle = "مقال وفائدة",
                        icon = Icons.AutoMirrored.Filled.Article,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = onNavigateToPosts,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_posts_card")
                    )
                }
            }
        }

        // Quick Actions
        item {
            Text(
                text = "الوصول السريع",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        label = "إضافة كتاب",
                        icon = Icons.Default.Add,
                        onClick = onOpenAddBookDialog,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_add_book")
                    )
                    QuickActionButton(
                        label = "استكمال سلسلة",
                        icon = Icons.Default.PlayCircle,
                        onClick = onQuickContinueSeries,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_continue_series")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        label = "المحاضرات المرئية",
                        icon = Icons.Default.VideoFile,
                        onClick = onNavigateToVideos,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_open_videos")
                    )
                    QuickActionButton(
                        label = "المنشورات",
                        icon = Icons.AutoMirrored.Filled.Article,
                        onClick = onNavigateToPosts,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_open_posts")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        label = "استيراد ملف",
                        icon = Icons.Default.FileUpload,
                        onClick = onOpenImportDialog,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_import_file")
                    )
                    QuickActionButton(
                        label = "مدير الملفات",
                        icon = Icons.Default.FolderOpen,
                        onClick = onNavigateToFiles,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_open_files")
                    )
                }
            }
        }

        // Recent Lessons & Parts
        item {
            Text(
                text = "آخر الدروس والأجزاء المضافة",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (homeState.recentItems.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.AutoStories,
                    title = "لا توجد دروس مسجلة بعد",
                    subtitle = "أضف كتاباً أو سلسلة دروس عامة ثم ابدأ بتسجيل أول درس أو استيراد تسجيلاتك.",
                    actionLabel = "إضافة أول كتاب",
                    onAction = onOpenAddBookDialog
                )
            }
        } else {
            items(homeState.recentItems, key = { "${it.isBook}_${it.id}" }) { item ->
                RecentLessonCard(
                    item = item,
                    onClick = {
                        if (item.isBook) onOpenBook(item.parentId) else onOpenSeries(item.parentId)
                    }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SummaryStatCard(
    title: String,
    count: Int,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 10.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecentLessonCard(
    item: RecentLessonItem,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (item.isBook) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (item.isBook) Icons.Default.AutoStories else Icons.AutoMirrored.Filled.LibraryBooks,
                        contentDescription = null,
                        tint = if (item.isBook) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${item.numberLabel}: ${item.title}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.parentTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val durationPart = if (item.durationMs > 0L) " • ${formatDurationTimer(item.durationMs)}" else ""
                Text(
                    text = "${formatArabicDate(item.dateMillis)}$durationPart",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
