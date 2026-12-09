package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.RecordingOwnerType
import com.example.ui.components.ActiveRecordingBanner
import com.example.ui.components.ImportMediaDialog
import com.example.ui.components.IncompleteRecordingsRecoveryDialog
import com.example.ui.components.MiniAudioPlayerBar
import com.example.ui.screens.BookDetailScreen
import com.example.ui.screens.BookFormDialog
import com.example.ui.screens.BooksScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PostsScreen
import com.example.ui.screens.RecordingScreen
import com.example.ui.screens.SeriesDetailScreen
import com.example.ui.screens.SeriesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideoCaptureScreen
import com.example.ui.screens.VideoLecturesScreen
import com.example.ui.theme.RafiqAlSheikhTheme
import com.example.ui.viewmodel.RafiqViewModel

object Routes {
    const val HOME = "home"
    const val BOOKS = "books"
    const val RECORD = "record"
    const val SERIES = "series"
    const val FILES = "files"
    const val VIDEO_LECTURES = "video_lectures"
    const val VIDEO_CAMERA = "video_camera"
    const val POSTS = "posts"
    const val SETTINGS = "settings"
    const val BOOK_DETAIL = "book_detail/{bookId}"
    const val SERIES_DETAIL = "series_detail/{seriesId}"

    fun bookDetail(bookId: String) = "book_detail/$bookId"
    fun seriesDetail(seriesId: String) = "series_detail/$seriesId"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private data class ImportDialogContext(
    val ownerType: RecordingOwnerType = RecordingOwnerType.AUDIO_LECTURE,
    val bookId: String? = null,
    val lessonId: String? = null,
    val seriesId: String? = null,
    val partId: String? = null
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: RafiqViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            RafiqAlSheikhTheme(fontScale = settings.fontSizePreset.scale) {
                RafiqAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun RafiqAppRoot(viewModel: RafiqViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val books by viewModel.books.collectAsStateWithLifecycle()
    val series by viewModel.series.collectAsStateWithLifecycle()
    val allBookLessons by viewModel.allBookLessons.collectAsStateWithLifecycle()
    val allSeriesParts by viewModel.allSeriesParts.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val videoLectures by viewModel.videoLectures.collectAsStateWithLifecycle()
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val currentFolderPath by viewModel.currentFolderPath.collectAsStateWithLifecycle()
    val folderFiles by viewModel.folderFiles.collectAsStateWithLifecycle()
    val isLoadingFiles by viewModel.isLoadingFiles.collectAsStateWithLifecycle()
    val storageUsage by viewModel.storageUsage.collectAsStateWithLifecycle()
    val pendingIncompleteRecordings by viewModel.pendingIncompleteRecordings.collectAsStateWithLifecycle()
    val isBusyBackup by viewModel.isBusyBackup.collectAsStateWithLifecycle()

    var showQuickAddBook by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var importDialogContext by remember { mutableStateOf<ImportDialogContext?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val topDestinations = remember {
        listOf(
            TopLevelDestination(Routes.HOME, "الرئيسية", Icons.Default.Home, "nav_home"),
            TopLevelDestination(Routes.BOOKS, "الكتب", Icons.Default.AutoStories, "nav_books"),
            TopLevelDestination(Routes.RECORD, "التسجيل", Icons.Default.Mic, "nav_record"),
            TopLevelDestination(Routes.SERIES, "الدروس العامة", Icons.AutoMirrored.Filled.LibraryBooks, "nav_series"),
            TopLevelDestination(Routes.FILES, "الملفات", Icons.Default.FolderOpen, "nav_files")
        )
    }

    val isTopLevel = topDestinations.any { it.route == currentRoute }

    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding()
                )
            },
            bottomBar = {
                if (isTopLevel && !useNavRail) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        MiniAudioPlayerBar(
                            playbackState = playbackState,
                            onTogglePlay = {
                                playbackState.activeUri?.let { uri ->
                                    viewModel.toggleAudioPlayback(uri, playbackState.title)
                                }
                            },
                            onSeek = { viewModel.seekAudio(it) },
                            onClose = { viewModel.stopAudioPlayback() }
                        )
                        NavigationBar {
                            topDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                } else if (!isTopLevel && playbackState.activeUri != null) {
                    Box(modifier = Modifier.navigationBarsPadding()) {
                        MiniAudioPlayerBar(
                            playbackState = playbackState,
                            onTogglePlay = {
                                playbackState.activeUri?.let { uri ->
                                    viewModel.toggleAudioPlayback(uri, playbackState.title)
                                }
                            },
                            onSeek = { viewModel.seekAudio(it) },
                            onClose = { viewModel.stopAudioPlayback() }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevel && useNavRail) {
                    NavigationRail(modifier = Modifier.statusBarsPadding()) {
                        topDestinations.forEach { dest ->
                            NavigationRailItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    if (currentRoute != Routes.RECORD) {
                        ActiveRecordingBanner(
                            recordingState = recordingState,
                            onClick = { navigateTopLevel(Routes.RECORD) }
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                homeState = homeState,
                                pendingIncompleteCount = pendingIncompleteRecordings.size,
                                onOpenRecoveryDialog = { showRecoveryDialog = true },
                                onNavigateToBooks = { navigateTopLevel(Routes.BOOKS) },
                                onNavigateToSeries = { navigateTopLevel(Routes.SERIES) },
                                onNavigateToRecord = { navigateTopLevel(Routes.RECORD) },
                                onNavigateToFiles = { navigateTopLevel(Routes.FILES) },
                                onNavigateToVideos = { navController.navigate(Routes.VIDEO_LECTURES) },
                                onNavigateToPosts = { navController.navigate(Routes.POSTS) },
                                onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                                onQuickStartLesson = {
                                    val activeBook = books.firstOrNull { !it.isArchived }
                                    if (activeBook != null && !recordingState.target.isValidLink()) {
                                        viewModel.prepareRecordingTargetForBook(activeBook, null)
                                    }
                                    navigateTopLevel(Routes.RECORD)
                                },
                                onQuickContinueSeries = {
                                    val latestSeriesId = homeState.latestActiveSeriesId
                                    if (latestSeriesId != null) {
                                        navController.navigate(Routes.seriesDetail(latestSeriesId))
                                    } else {
                                        navigateTopLevel(Routes.SERIES)
                                    }
                                },
                                onOpenBook = { bookId -> navController.navigate(Routes.bookDetail(bookId)) },
                                onOpenSeries = { seriesId -> navController.navigate(Routes.seriesDetail(seriesId)) },
                                onOpenAddBookDialog = { showQuickAddBook = true },
                                onOpenImportDialog = { importDialogContext = ImportDialogContext() }
                            )
                        }

                        composable(Routes.BOOKS) {
                            BooksScreen(
                                books = books,
                                allLessons = allBookLessons,
                                allRecordings = recordings,
                                onOpenBook = { bookId -> navController.navigate(Routes.bookDetail(bookId)) },
                                onCreateBook = { t, a, d -> viewModel.createBook(t, a, d) },
                                onUpdateBook = { viewModel.updateBook(it) },
                                onToggleArchiveBook = { viewModel.toggleBookArchived(it) },
                                onDeleteBook = { viewModel.deleteBookMetadataOnly(it) }
                            )
                        }

                        composable(
                            route = Routes.BOOK_DETAIL,
                            arguments = listOf(navArgument("bookId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val bookId = backStackEntry.arguments?.getString("bookId") ?: ""
                            BackHandler { navController.popBackStack() }
                            val book by viewModel.observeBook(bookId).collectAsStateWithLifecycle(initialValue = null)
                            val lessons by viewModel.observeLessonsForBook(bookId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val bookRecs by viewModel.observeRecordingsForBook(bookId).collectAsStateWithLifecycle(initialValue = emptyList())

                            BookDetailScreen(
                                book = book,
                                lessons = lessons,
                                recordings = bookRecs,
                                playbackState = playbackState,
                                storageManager = viewModel.storageManager,
                                onBack = { navController.popBackStack() },
                                onAddLesson = { title, date, dur, notes ->
                                    viewModel.addBookLesson(bookId, title, date, dur, notes)
                                },
                                onUpdateLesson = { id, title, dur, notes ->
                                    viewModel.updateBookLessonPreservingNumber(id, title, dur, notes)
                                },
                                onDeleteLesson = { viewModel.deleteBookLessonMetadataOnly(it) },
                                onRecordNewLesson = { b ->
                                    viewModel.prepareRecordingTargetForBook(b, null)
                                    navigateTopLevel(Routes.RECORD)
                                },
                                onRecordForLesson = { b, l ->
                                    viewModel.prepareRecordingTargetForBook(b, l)
                                    navigateTopLevel(Routes.RECORD)
                                },
                                onImportForBook = { b, l ->
                                    importDialogContext = ImportDialogContext(
                                        ownerType = RecordingOwnerType.BOOK_LESSON,
                                        bookId = b.id,
                                        lessonId = l?.id
                                    )
                                },
                                onTogglePlayRecording = { rec ->
                                    viewModel.toggleAudioPlayback(rec.uriString, rec.title)
                                }
                            )
                        }

                        composable(Routes.SERIES) {
                            SeriesScreen(
                                seriesList = series,
                                allParts = allSeriesParts,
                                allRecordings = recordings,
                                onOpenSeries = { seriesId -> navController.navigate(Routes.seriesDetail(seriesId)) },
                                onCreateSeries = { t, top, d -> viewModel.createSeries(t, top, d) },
                                onUpdateSeries = { viewModel.updateSeries(it) },
                                onToggleArchiveSeries = { viewModel.toggleSeriesArchived(it) },
                                onDeleteSeries = { viewModel.deleteSeriesMetadataOnly(it) }
                            )
                        }

                        composable(
                            route = Routes.SERIES_DETAIL,
                            arguments = listOf(navArgument("seriesId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val seriesId = backStackEntry.arguments?.getString("seriesId") ?: ""
                            BackHandler { navController.popBackStack() }
                            val seriesItem by viewModel.observeSeries(seriesId).collectAsStateWithLifecycle(initialValue = null)
                            val parts by viewModel.observePartsForSeries(seriesId).collectAsStateWithLifecycle(initialValue = emptyList())
                            val seriesRecs by viewModel.observeRecordingsForSeries(seriesId).collectAsStateWithLifecycle(initialValue = emptyList())

                            SeriesDetailScreen(
                                series = seriesItem,
                                parts = parts,
                                recordings = seriesRecs,
                                playbackState = playbackState,
                                storageManager = viewModel.storageManager,
                                onBack = { navController.popBackStack() },
                                onAddPart = { title, date, dur, notes ->
                                    viewModel.addSeriesPart(seriesId, title, date, dur, notes)
                                },
                                onUpdatePart = { id, title, dur, notes ->
                                    viewModel.updateSeriesPartPreservingNumber(id, title, dur, notes)
                                },
                                onDeletePart = { viewModel.deleteSeriesPartMetadataOnly(it) },
                                onContinueSeriesRecording = { s ->
                                    viewModel.prepareRecordingTargetForSeries(s, null)
                                    navigateTopLevel(Routes.RECORD)
                                },
                                onRecordForPart = { s, p ->
                                    viewModel.prepareRecordingTargetForSeries(s, p)
                                    navigateTopLevel(Routes.RECORD)
                                },
                                onImportForSeries = { s, p ->
                                    importDialogContext = ImportDialogContext(
                                        ownerType = RecordingOwnerType.SERIES_PART,
                                        seriesId = s.id,
                                        partId = p?.id
                                    )
                                },
                                onTogglePlayRecording = { rec ->
                                    viewModel.toggleAudioPlayback(rec.uriString, rec.title)
                                }
                            )
                        }

                        composable(Routes.RECORD) {
                            RecordingScreen(
                                recordingState = recordingState,
                                audioQuality = settings.audioQuality,
                                books = books,
                                series = series,
                                pendingIncompleteCount = pendingIncompleteRecordings.size,
                                playbackState = playbackState,
                                storageManager = viewModel.storageManager,
                                onOpenRecoveryDialog = { showRecoveryDialog = true },
                                onUpdateTarget = { viewModel.setRecordingTarget(it) },
                                onStartRecording = { viewModel.startRecording() },
                                onPauseRecording = { viewModel.pauseRecording() },
                                onResumeRecording = { viewModel.resumeRecording() },
                                onStopAndSaveRecording = { viewModel.stopAndSaveRecording() },
                                onTogglePlaySaved = { rec ->
                                    viewModel.toggleAudioPlayback(rec.uriString, rec.title)
                                }
                            )
                        }

                        composable(Routes.FILES) {
                            FilesScreen(
                                settings = settings,
                                currentFolderPath = currentFolderPath,
                                folderFiles = folderFiles,
                                isLoadingFiles = isLoadingFiles,
                                storageUsage = storageUsage,
                                allRecordings = recordings,
                                books = books,
                                series = series,
                                playbackState = playbackState,
                                storageManager = viewModel.storageManager,
                                onSelectSafFolder = { viewModel.onStorageTreeSelected(it) },
                                onOpenFolder = { viewModel.openFolder(it) },
                                onNavigateUpFolder = { viewModel.navigateUpFolder() },
                                onRefreshFiles = { viewModel.refreshFilesAndUsage() },
                                onOpenImportDialog = { importDialogContext = ImportDialogContext() },
                                onExportBackup = { viewModel.exportBackup() },
                                onCopyFileToFolder = { item, folder -> viewModel.copyFileToFolder(item, folder) },
                                onToggleAudioPlayback = { uri, title -> viewModel.toggleAudioPlayback(uri, title) }
                            )
                        }

                        composable(Routes.VIDEO_LECTURES) {
                            BackHandler { navController.popBackStack() }
                            VideoLecturesScreen(
                                videoLectures = videoLectures,
                                books = books,
                                series = series,
                                storageManager = viewModel.storageManager,
                                onBack = { navController.popBackStack() },
                                onOpenCameraCapture = { navController.navigate(Routes.VIDEO_CAMERA) },
                                onImportVideo = { uri, title, notes, bookId, seriesId ->
                                    viewModel.importVideoLecture(uri, title, notes, bookId, seriesId)
                                },
                                onUpdateVideo = { viewModel.updateVideoLecture(it) },
                                onDeleteVideoMetadataOnly = { viewModel.deleteVideoLectureMetadataOnly(it) }
                            )
                        }

                        composable(Routes.VIDEO_CAMERA) {
                            VideoCaptureScreen(
                                books = books,
                                series = series,
                                storageManager = viewModel.storageManager,
                                onBack = { navController.popBackStack() },
                                onSaveRecordedVideo = { draftFile, title, notes, bookId, seriesId, durationMs, explicitUri, onResult ->
                                    viewModel.saveRecordedVideoLecture(
                                        draftFile = draftFile,
                                        title = title,
                                        notes = notes,
                                        linkedBookId = bookId,
                                        linkedSeriesId = seriesId,
                                        recordedDurationMs = durationMs,
                                        explicitTargetUri = explicitUri
                                    ) { saveResult ->
                                        onResult(saveResult.map { Unit })
                                        if (saveResult.isSuccess) {
                                            navController.popBackStack()
                                        }
                                    }
                                }
                            )
                        }

                        composable(Routes.POSTS) {
                            BackHandler { navController.popBackStack() }
                            PostsScreen(
                                posts = posts,
                                onBack = { navController.popBackStack() },
                                onSavePost = { post, exportText -> viewModel.savePost(post, exportText) },
                                onDeletePost = { viewModel.deletePost(it) }
                            )
                        }

                        composable(Routes.SETTINGS) {
                            BackHandler { navController.popBackStack() }
                            SettingsScreen(
                                settings = settings,
                                storageUsage = storageUsage,
                                isBusyBackup = isBusyBackup,
                                onBack = { navController.popBackStack() },
                                onAudioQualityChange = { viewModel.setAudioQuality(it) },
                                onFontSizeChange = { viewModel.setFontSizePreset(it) },
                                onSelectSafFolder = { viewModel.onStorageTreeSelected(it) },
                                onExportBackup = { targetUri -> viewModel.exportBackup(targetUri) },
                                onImportBackup = { viewModel.importBackup(it) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQuickAddBook) {
        BookFormDialog(
            initialBook = null,
            onDismiss = { showQuickAddBook = false },
            onConfirm = { title, author, desc ->
                viewModel.createBook(title, author, desc)
                showQuickAddBook = false
            }
        )
    }

    if (showRecoveryDialog && pendingIncompleteRecordings.isNotEmpty()) {
        IncompleteRecordingsRecoveryDialog(
            pendingList = pendingIncompleteRecordings,
            books = books,
            series = series,
            onRecover = { pending, ownerType, bookId, seriesId, title ->
                viewModel.recoverPendingRecording(pending, ownerType, bookId, seriesId, title)
            },
            onDismissPending = { pending ->
                viewModel.dismissPendingRecording(pending)
            },
            onClose = { showRecoveryDialog = false }
        )
    }

    importDialogContext?.let { ctx ->
        ImportMediaDialog(
            books = books,
            series = series,
            allLessons = allBookLessons,
            allParts = allSeriesParts,
            initialOwnerType = ctx.ownerType,
            initialBookId = ctx.bookId,
            initialLessonId = ctx.lessonId,
            initialSeriesId = ctx.seriesId,
            initialPartId = ctx.partId,
            onDismiss = { importDialogContext = null },
            onConfirmImport = { uri, ownerType, bookId, lessonId, seriesId, partId, customTitle ->
                viewModel.importMediaFile(
                    sourceUri = uri,
                    ownerType = ownerType,
                    bookId = bookId,
                    bookLessonId = lessonId,
                    seriesId = seriesId,
                    seriesPartId = partId,
                    customTitle = customTitle
                )
                importDialogContext = null
            }
        )
    }
}
