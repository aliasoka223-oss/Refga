package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PostEntity
import com.example.data.model.PostStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatArabicDate
import kotlinx.coroutines.delay
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostsScreen(
    posts: List<PostEntity>,
    onBack: () -> Unit,
    onSavePost: (PostEntity, Boolean) -> Unit,
    onDeletePost: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var editingPost by remember { mutableStateOf<PostEntity?>(null) }
    var filterStatus by remember { mutableStateOf<PostStatus?>(null) }

    if (editingPost != null) {
        PostEditorView(
            initialPost = editingPost!!,
            onAutoSave = { updated ->
                onSavePost(updated, false)
            },
            onBack = { latest ->
                if (latest.title.isNotBlank() || latest.content.isNotBlank()) {
                    onSavePost(latest, true)
                }
                editingPost = null
            }
        )
        return
    }

    val visiblePosts = remember(posts, filterStatus) {
        if (filterStatus == null) posts else posts.filter { it.status == filterStatus }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("posts_screen"),
        topBar = {
            TopAppBar(
                title = { Text("المنشورات والمقالات") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("posts_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingPost = PostEntity(
                        id = UUID.randomUUID().toString(),
                        title = "",
                        content = "",
                        category = "فائدة",
                        status = PostStatus.DRAFT
                    )
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("منشور جديد") },
                modifier = Modifier.testTag("add_post_fab")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterStatus == null,
                    onClick = { filterStatus = null },
                    label = { Text("الكل (${posts.size})") }
                )
                PostStatus.entries.forEach { status ->
                    FilterChip(
                        selected = filterStatus == status,
                        onClick = { filterStatus = status },
                        label = { Text(status.label) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (visiblePosts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Filled.Article,
                            title = "لا توجد منشورات بعد",
                            subtitle = "اكتب الخطب والفوائد والمقالات الدينية الطويلة مع الحفظ التلقائي ونسخها أو مشاركتها مباشرة."
                        )
                    }
                } else {
                    items(visiblePosts, key = { it.id }) { post ->
                        Card(
                            onClick = { editingPost = post },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("post_card_${post.id}"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = post.title.ifBlank { "منشور بدون عنوان" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AssistChip(
                                        onClick = { editingPost = post },
                                        label = { Text(post.status.label) }
                                    )
                                }
                                Text(
                                    text = "${post.category} • ${formatArabicDate(post.updatedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (post.content.isNotBlank()) {
                                    Text(
                                        text = post.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val text = "${post.title}\n\n${post.content}".trim()
                                            clipboard.setText(AnnotatedString(text))
                                            Toast.makeText(context, "تم نسخ النص", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("نسخ")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val text = "${post.title}\n\n${post.content}".trim()
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, post.title)
                                                putExtra(Intent.EXTRA_TEXT, text)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "مشاركة المنشور"))
                                        }
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("مشاركة")
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = { onDeletePost(post.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "حذف")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostEditorView(
    initialPost: PostEntity,
    onAutoSave: (PostEntity) -> Unit,
    onBack: (PostEntity) -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var title by remember(initialPost.id) { mutableStateOf(initialPost.title) }
    var category by remember(initialPost.id) { mutableStateOf(initialPost.category) }
    var content by remember(initialPost.id) { mutableStateOf(initialPost.content) }
    var status by remember(initialPost.id) { mutableStateOf(initialPost.status) }
    var savedBadge by remember { mutableStateOf(false) }

    val currentSnapshot = remember(title, category, content, status) {
        initialPost.copy(
            title = title,
            category = category.ifBlank { "فائدة" },
            content = content,
            status = status,
            updatedAt = System.currentTimeMillis()
        )
    }

    // Debounced auto-save
    LaunchedEffect(title, category, content, status) {
        if (title.isNotBlank() || content.isNotBlank()) {
            savedBadge = false
            delay(700L)
            onAutoSave(currentSnapshot)
            savedBadge = true
        }
    }

    BackHandler {
        onBack(currentSnapshot)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("post_editor_screen"),
        topBar = {
            TopAppBar(
                title = { Text("تحرير المنشور") },
                navigationIcon = {
                    IconButton(onClick = { onBack(currentSnapshot) }, modifier = Modifier.testTag("post_editor_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val text = "$title\n\n$content".trim()
                            clipboard.setText(AnnotatedString(text))
                            Toast.makeText(context, "تم نسخ النص", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "نسخ النص")
                    }
                    IconButton(
                        onClick = {
                            val text = "$title\n\n$content".trim()
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(intent, "مشاركة المنشور"))
                        }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "مشاركة النص")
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (savedBadge) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "تم الحفظ تلقائياً",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("عنوان المنشور") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_title_input")
            )

            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                label = { Text("التصنيف (مثل: فائدة، خطبة، موعظة)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("حالة النشر:", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PostStatus.entries.forEach { st ->
                    FilterChip(
                        selected = status == st,
                        onClick = { status = st },
                        label = { Text(st.label) }
                    )
                }
            }

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("نص المنشور الطويل") },
                minLines = 10,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_content_input")
            )
        }
    }
}
