package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RafiqApplication
import com.example.data.local.BookEntity
import com.example.data.local.BookLessonEntity
import com.example.data.local.PostEntity
import com.example.data.local.RecordingEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.SeriesPartEntity
import com.example.data.local.VideoLectureEntity
import com.example.data.model.AudioQualityPreset
import com.example.data.model.MediaType
import com.example.data.model.PostStatus
import com.example.data.model.RecordingOwnerType
import com.example.data.preferences.UserSettings
import com.example.data.repository.RafiqRepository
import com.example.recording.AudioRecordingService
import com.example.recording.PlaybackState
import com.example.recording.RecordingStateHolder
import com.example.recording.RecordingTarget
import com.example.recording.RecordingUiState
import com.example.storage.PendingIncompleteRecording
import com.example.storage.RafiqStorageManager
import com.example.storage.StorageFileItem
import com.example.storage.StorageUsageStats
import com.example.ui.theme.FontSizePreset
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class RecentLessonItem(
    val id: String,
    val title: String,
    val parentTitle: String,
    val numberLabel: String,
    val dateMillis: Long,
    val durationMs: Long,
    val isBook: Boolean,
    val parentId: String
)

data class HomeUiState(
    val activeBooksCount: Int = 0,
    val archivedBooksCount: Int = 0,
    val totalBooksCount: Int = 0,
    val activeSeriesCount: Int = 0,
    val archivedSeriesCount: Int = 0,
    val totalSeriesCount: Int = 0,
    val recordedLessonsCount: Int = 0,
    val audioLecturesCount: Int = 0,
    val videoLecturesCount: Int = 0,
    val postsCount: Int = 0,
    val latestActiveBookId: String? = null,
    val latestActiveSeriesId: String? = null,
    val recentItems: List<RecentLessonItem> = emptyList()
)

class RafiqViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as RafiqApplication
    private val repository = app.repository
    private val settingsStore = app.settingsDataStore
    val storageManager = app.storageManager
    val playerManager = app.audioPlayerManager

    val settings: StateFlow<UserSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val books: StateFlow<List<BookEntity>> = repository.allBooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val series: StateFlow<List<SeriesEntity>> = repository.allSeries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBookLessons: StateFlow<List<BookLessonEntity>> = repository.allBookLessons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSeriesParts: StateFlow<List<SeriesPartEntity>> = repository.allSeriesParts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recordings: StateFlow<List<RecordingEntity>> = repository.allRecordings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val videoLectures: StateFlow<List<VideoLectureEntity>> = repository.allVideoLectures
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val posts: StateFlow<List<PostEntity>> = repository.allPosts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playbackState: StateFlow<PlaybackState> = playerManager.state
    val recordingState: StateFlow<RecordingUiState> = RecordingStateHolder.state

    val homeState: StateFlow<HomeUiState> = combine(
        books,
        series,
        allBookLessons,
        allSeriesParts,
        recordings,
        videoLectures,
        posts
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val bookList = values[0] as List<BookEntity>
        @Suppress("UNCHECKED_CAST")
        val seriesList = values[1] as List<SeriesEntity>
        @Suppress("UNCHECKED_CAST")
        val lessonList = values[2] as List<BookLessonEntity>
        @Suppress("UNCHECKED_CAST")
        val partList = values[3] as List<SeriesPartEntity>
        @Suppress("UNCHECKED_CAST")
        val recList = values[4] as List<RecordingEntity>
        @Suppress("UNCHECKED_CAST")
        val videoList = values[5] as List<VideoLectureEntity>
        @Suppress("UNCHECKED_CAST")
        val postList = values[6] as List<PostEntity>

        val bookMap = bookList.associateBy { it.id }
        val seriesMap = seriesList.associateBy { it.id }

        val bookRecent = lessonList.mapNotNull { lesson ->
            val parent = bookMap[lesson.bookId] ?: return@mapNotNull null
            RecentLessonItem(
                id = lesson.id,
                title = lesson.title,
                parentTitle = parent.title,
                numberLabel = "الدرس ${lesson.lessonNumber}",
                dateMillis = lesson.dateMillis,
                durationMs = lesson.durationMs,
                isBook = true,
                parentId = parent.id
            )
        }
        val seriesRecent = partList.mapNotNull { part ->
            val parent = seriesMap[part.seriesId] ?: return@mapNotNull null
            RecentLessonItem(
                id = part.id,
                title = part.title,
                parentTitle = parent.title,
                numberLabel = "الجزء ${part.partNumber}",
                dateMillis = part.dateMillis,
                durationMs = part.durationMs,
                isBook = false,
                parentId = parent.id
            )
        }

        val combined = (bookRecent + seriesRecent)
            .sortedByDescending { it.dateMillis }
            .take(8)

        val activeBooks = bookList.filter { !it.isArchived }
        val activeSeries = seriesList.filter { !it.isArchived }

        HomeUiState(
            activeBooksCount = activeBooks.size,
            archivedBooksCount = bookList.count { it.isArchived },
            totalBooksCount = bookList.size,
            activeSeriesCount = activeSeries.size,
            archivedSeriesCount = seriesList.count { it.isArchived },
            totalSeriesCount = seriesList.size,
            recordedLessonsCount = lessonList.size + partList.size,
            audioLecturesCount = recList.count { it.mediaType == MediaType.AUDIO },
            videoLecturesCount = videoList.size + recList.count { it.mediaType == MediaType.VIDEO },
            postsCount = postList.size,
            latestActiveBookId = activeBooks.firstOrNull()?.id,
            latestActiveSeriesId = activeSeries.firstOrNull()?.id,
            recentItems = combined
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    private val _currentFolderPath = MutableStateFlow("")
    val currentFolderPath: StateFlow<String> = _currentFolderPath.asStateFlow()

    private val _folderFiles = MutableStateFlow<List<StorageFileItem>>(emptyList())
    val folderFiles: StateFlow<List<StorageFileItem>> = _folderFiles.asStateFlow()

    private val _isLoadingFiles = MutableStateFlow(false)
    val isLoadingFiles: StateFlow<Boolean> = _isLoadingFiles.asStateFlow()

    private val _storageUsage = MutableStateFlow(
        StorageUsageStats(0L, 0L, 0L, 0L, 0, false, false)
    )
    val storageUsage: StateFlow<StorageUsageStats> = _storageUsage.asStateFlow()

    private val _pendingIncompleteRecordings = MutableStateFlow<List<PendingIncompleteRecording>>(emptyList())
    val pendingIncompleteRecordings: StateFlow<List<PendingIncompleteRecording>> =
        _pendingIncompleteRecordings.asStateFlow()

    private val _isBusyBackup = MutableStateFlow(false)
    val isBusyBackup: StateFlow<Boolean> = _isBusyBackup.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            val currentSettings = settingsStore.settingsFlow.first()
            storageManager.ensureBaseFolders(currentSettings.storageTreeUri)
            scanIncompleteRecordings()
            refreshFilesAndUsage()
        }
    }

    fun observeBook(bookId: String) = repository.observeBook(bookId)
    fun observeLessonsForBook(bookId: String) = repository.observeLessonsForBook(bookId)
    fun observeRecordingsForBook(bookId: String) = repository.observeRecordingsForBook(bookId)

    fun observeSeries(seriesId: String) = repository.observeSeries(seriesId)
    fun observePartsForSeries(seriesId: String) = repository.observePartsForSeries(seriesId)
    fun observeRecordingsForSeries(seriesId: String) = repository.observeRecordingsForSeries(seriesId)
    fun observePost(postId: String) = repository.observePost(postId)

    fun scanIncompleteRecordings() {
        val activePath = RecordingStateHolder.state.value.activeWorkingFilePath
        _pendingIncompleteRecordings.value = storageManager.listIncompletePendingRecordings(activePath)
    }

    fun recoverPendingRecording(
        pending: PendingIncompleteRecording,
        ownerType: RecordingOwnerType,
        bookId: String?,
        seriesId: String?,
        customTitle: String
    ) {
        viewModelScope.launch {
            runCatching {
                val srcFile = File(pending.filePath)
                if (!srcFile.exists() || srcFile.length() == 0L) {
                    throw IllegalStateException("الملف المؤقت غير موجود")
                }
                val dateStamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(pending.createdAt))
                val relativeFolder: String
                val ownerSnapshot: String
                val title: String
                var resolvedBookId: String? = null
                var resolvedLessonId: String? = null
                var resolvedSeriesId: String? = null
                var resolvedPartId: String? = null

                when (ownerType) {
                    RecordingOwnerType.BOOK_LESSON -> {
                        val book = bookId?.let { repository.getBookById(it) }
                            ?: throw IllegalStateException("اختر كتاباً للاسترداد")
                        val lesson = repository.addBookLesson(
                            bookId = book.id,
                            title = customTitle.ifBlank { "درس مسترد $dateStamp" },
                            dateMillis = pending.createdAt,
                            durationMs = pending.durationMs,
                            notes = "تم استرداده من تسجيل غير مكتمل"
                        )
                        resolvedBookId = book.id
                        resolvedLessonId = lesson.id
                        relativeFolder = "${RafiqStorageManager.BOOKS_FOLDER}/${book.folderName}/${RafiqStorageManager.BOOK_AUDIO_SUBFOLDER}"
                        ownerSnapshot = "كتاب: ${book.title} • الدرس ${lesson.lessonNumber}"
                        title = lesson.title
                    }

                    RecordingOwnerType.SERIES_PART -> {
                        val ser = seriesId?.let { repository.getSeriesById(it) }
                            ?: throw IllegalStateException("اختر سلسلة للاسترداد")
                        val part = repository.addSeriesPart(
                            seriesId = ser.id,
                            title = customTitle.ifBlank { "جزء مسترد $dateStamp" },
                            dateMillis = pending.createdAt,
                            durationMs = pending.durationMs,
                            notes = "تم استرداده من تسجيل غير مكتمل"
                        )
                        resolvedSeriesId = ser.id
                        resolvedPartId = part.id
                        relativeFolder = "${RafiqStorageManager.SERIES_FOLDER}/${ser.folderName}"
                        ownerSnapshot = "سلسلة: ${ser.title} • الجزء ${part.partNumber}"
                        title = part.title
                    }

                    else -> throw IllegalStateException("يجب ربط التسجيل بكتاب أو سلسلة")
                }

                val fileName = "مسترد_${RafiqRepository.sanitizeFileName(title)}_$dateStamp.m4a"
                val (savedUri, savedSize) = storageManager.saveFileToRelativeFolder(
                    sourceFile = srcFile,
                    relativeSubfolder = relativeFolder,
                    fileName = fileName,
                    mimeType = "audio/mp4",
                    treeUriString = settings.value.storageTreeUri
                )
                if (savedSize <= 0L || !storageManager.verifyUriExistsAndReadable(savedUri)) {
                    throw IllegalStateException("فشل التحقق من حفظ الملف المسترد")
                }

                repository.saveRecording(
                    RecordingEntity(
                        id = UUID.randomUUID().toString(),
                        ownerType = ownerType,
                        bookId = resolvedBookId,
                        bookLessonId = resolvedLessonId,
                        seriesId = resolvedSeriesId,
                        seriesPartId = resolvedPartId,
                        title = title,
                        fileName = fileName,
                        uriString = savedUri,
                        relativeFolder = "${RafiqStorageManager.ROOT_FOLDER}/$relativeFolder",
                        mediaType = MediaType.AUDIO,
                        mimeType = "audio/mp4",
                        durationMs = pending.durationMs,
                        sizeBytes = savedSize,
                        isImported = false,
                        ownerLabelSnapshot = ownerSnapshot,
                        createdAt = pending.createdAt
                    )
                )
                srcFile.delete()
                scanIncompleteRecordings()
                refreshFilesAndUsage()
                _messages.tryEmit("تم استرداد التسجيل وحفظه بنجاح")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "تعذر استرداد التسجيل")
            }
        }
    }

    fun dismissPendingRecording(pending: PendingIncompleteRecording) {
        viewModelScope.launch {
            runCatching { File(pending.filePath).delete() }
            scanIncompleteRecordings()
        }
    }

    // Books
    fun createBook(title: String, author: String, description: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val book = repository.createBook(title, author, description)
            storageManager.ensureBaseFolders(
                settings.value.storageTreeUri,
                bookFolders = listOf(book.folderName)
            )
            _messages.tryEmit("تمت إضافة الكتاب: ${book.title}")
            refreshFilesAndUsage()
        }
    }

    fun updateBook(book: BookEntity) {
        viewModelScope.launch {
            repository.updateBook(book)
            _messages.tryEmit("تم تحديث بيانات الكتاب")
        }
    }

    fun toggleBookArchived(book: BookEntity) {
        viewModelScope.launch {
            val target = !book.isArchived
            repository.setBookArchived(book.id, target)
            _messages.tryEmit(if (target) "تمت أرشفة الكتاب" else "تمت استعادة الكتاب للقائمة النشطة")
        }
    }

    fun deleteBookMetadataOnly(book: BookEntity) {
        viewModelScope.launch {
            repository.deleteBookMetadataOnly(book.id)
            _messages.tryEmit("تم حذف الكتاب مع بقاء التسجيلات محفوظة في مجلداتها")
        }
    }

    fun addBookLesson(bookId: String, title: String, dateMillis: Long, durationMs: Long, notes: String) {
        viewModelScope.launch {
            val lesson = repository.addBookLesson(bookId, title, dateMillis, durationMs, notes)
            _messages.tryEmit("تمت إضافة الدرس رقم ${lesson.lessonNumber}")
        }
    }

    fun updateBookLessonPreservingNumber(lessonId: String, title: String, durationMs: Long, notes: String) {
        viewModelScope.launch {
            repository.updateBookLessonPreservingNumber(lessonId, title, durationMs, notes)
            _messages.tryEmit("تم حفظ تعديلات الدرس")
        }
    }

    fun deleteBookLessonMetadataOnly(lessonId: String) {
        viewModelScope.launch {
            repository.deleteBookLessonMetadataOnly(lessonId)
            _messages.tryEmit("تم حذف بيانات الدرس مع الإبقاء على الملفات الصوتية")
        }
    }

    // Series
    fun createSeries(title: String, topic: String, description: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val item = repository.createSeries(title, topic, description)
            storageManager.ensureBaseFolders(
                settings.value.storageTreeUri,
                seriesFolders = listOf(item.folderName)
            )
            _messages.tryEmit("تم إنشاء سلسلة: ${item.title}")
            refreshFilesAndUsage()
        }
    }

    fun updateSeries(series: SeriesEntity) {
        viewModelScope.launch {
            repository.updateSeries(series)
            _messages.tryEmit("تم تحديث بيانات السلسلة")
        }
    }

    fun toggleSeriesArchived(series: SeriesEntity) {
        viewModelScope.launch {
            val target = !series.isArchived
            repository.setSeriesArchived(series.id, target)
            _messages.tryEmit(if (target) "تمت أرشفة السلسلة" else "تمت استعادة السلسلة للقائمة النشطة")
        }
    }

    fun deleteSeriesMetadataOnly(series: SeriesEntity) {
        viewModelScope.launch {
            repository.deleteSeriesMetadataOnly(series.id)
            _messages.tryEmit("تم حذف السلسلة مع بقاء التسجيلات محفوظة في مجلداتها")
        }
    }

    fun addSeriesPart(seriesId: String, title: String, dateMillis: Long, durationMs: Long, notes: String) {
        viewModelScope.launch {
            val part = repository.addSeriesPart(seriesId, title, dateMillis, durationMs, notes)
            _messages.tryEmit("تمت إضافة الجزء رقم ${part.partNumber}")
        }
    }

    fun updateSeriesPartPreservingNumber(partId: String, title: String, durationMs: Long, notes: String) {
        viewModelScope.launch {
            repository.updateSeriesPartPreservingNumber(partId, title, durationMs, notes)
            _messages.tryEmit("تم حفظ تعديلات الجزء")
        }
    }

    fun deleteSeriesPartMetadataOnly(partId: String) {
        viewModelScope.launch {
            repository.deleteSeriesPartMetadataOnly(partId)
            _messages.tryEmit("تم حذف بيانات الجزء مع الإبقاء على الملفات")
        }
    }

    // Recording controls
    fun prepareRecordingTargetForBook(book: BookEntity, lesson: BookLessonEntity? = null) {
        RecordingStateHolder.setTarget(
            RecordingTarget(
                ownerType = RecordingOwnerType.BOOK_LESSON,
                bookId = book.id,
                bookTitle = book.title,
                bookFolderName = book.folderName,
                bookLessonId = lesson?.id,
                lessonNumber = lesson?.lessonNumber,
                customTitle = lesson?.title ?: ""
            )
        )
    }

    fun prepareRecordingTargetForSeries(series: SeriesEntity, part: SeriesPartEntity? = null) {
        RecordingStateHolder.setTarget(
            RecordingTarget(
                ownerType = RecordingOwnerType.SERIES_PART,
                seriesId = series.id,
                seriesTitle = series.title,
                seriesFolderName = series.folderName,
                seriesPartId = part?.id,
                partNumber = part?.partNumber,
                customTitle = part?.title ?: ""
            )
        )
    }

    fun setRecordingTarget(target: RecordingTarget) {
        RecordingStateHolder.setTarget(target)
    }

    fun startRecording() {
        val ok = AudioRecordingService.startRecording(app)
        if (!ok) {
            _messages.tryEmit("يجب ربط التسجيل بكتاب أو سلسلة دروس قبل البدء")
        }
    }

    fun pauseRecording() {
        AudioRecordingService.pauseRecording(app)
    }

    fun resumeRecording() {
        AudioRecordingService.resumeRecording(app)
    }

    fun stopAndSaveRecording() {
        AudioRecordingService.stopAndSaveRecording(app)
        viewModelScope.launch {
            refreshFilesAndUsage()
        }
    }

    // Import Audio / Video without deleting original
    fun importMediaFile(
        sourceUri: Uri,
        ownerType: RecordingOwnerType,
        bookId: String? = null,
        bookLessonId: String? = null,
        seriesId: String? = null,
        seriesPartId: String? = null,
        customTitle: String = ""
    ) {
        viewModelScope.launch {
            runCatching {
                val detectedMime = app.contentResolver.getType(sourceUri) ?: "audio/*"
                val isVideo = detectedMime.startsWith("video/")
                val mediaType = if (isVideo) MediaType.VIDEO else MediaType.AUDIO
                val originalName = storageManager.queryDisplayName(sourceUri) ?: "ملف_مستورد"
                val (durationMs, _) = storageManager.extractMediaMetadata(sourceUri)

                var finalOwnerType = ownerType
                var resolvedBookId: String? = null
                var resolvedLessonId: String? = null
                var resolvedSeriesId: String? = null
                var resolvedPartId: String? = null
                val relativeFolder: String
                val ownerSnapshot: String

                when (ownerType) {
                    RecordingOwnerType.BOOK_LESSON -> {
                        val book = bookId?.let { repository.getBookById(it) }
                            ?: throw IllegalStateException("يرجى اختيار الكتاب")
                        resolvedBookId = book.id
                        val lesson = if (bookLessonId != null) {
                            repository.getLessonById(bookLessonId)
                        } else {
                            repository.addBookLesson(
                                bookId = book.id,
                                title = customTitle.ifBlank { originalName.substringBeforeLast('.') },
                                dateMillis = System.currentTimeMillis(),
                                durationMs = durationMs,
                                notes = "ملف مستورد"
                            )
                        }
                        resolvedLessonId = lesson?.id
                        val sub = if (isVideo) RafiqStorageManager.BOOK_VIDEO_SUBFOLDER else RafiqStorageManager.BOOK_AUDIO_SUBFOLDER
                        relativeFolder = "${RafiqStorageManager.BOOKS_FOLDER}/${book.folderName}/$sub"
                        ownerSnapshot = if (lesson != null) {
                            "كتاب: ${book.title} • الدرس ${lesson.lessonNumber}"
                        } else {
                            "كتاب: ${book.title}"
                        }
                    }

                    RecordingOwnerType.SERIES_PART -> {
                        val ser = seriesId?.let { repository.getSeriesById(it) }
                            ?: throw IllegalStateException("يرجى اختيار السلسلة")
                        resolvedSeriesId = ser.id
                        val part = if (seriesPartId != null) {
                            repository.getPartById(seriesPartId)
                        } else {
                            repository.addSeriesPart(
                                seriesId = ser.id,
                                title = customTitle.ifBlank { originalName.substringBeforeLast('.') },
                                dateMillis = System.currentTimeMillis(),
                                durationMs = durationMs,
                                notes = "ملف مستورد"
                            )
                        }
                        resolvedPartId = part?.id
                        relativeFolder = "${RafiqStorageManager.SERIES_FOLDER}/${ser.folderName}"
                        ownerSnapshot = if (part != null) {
                            "سلسلة: ${ser.title} • الجزء ${part.partNumber}"
                        } else {
                            "سلسلة: ${ser.title}"
                        }
                    }

                    RecordingOwnerType.AUDIO_LECTURE,
                    RecordingOwnerType.VIDEO_LECTURE -> {
                        finalOwnerType = if (isVideo) {
                            RecordingOwnerType.VIDEO_LECTURE
                        } else {
                            RecordingOwnerType.AUDIO_LECTURE
                        }
                        relativeFolder = if (isVideo) {
                            RafiqStorageManager.VIDEO_LECTURES_FOLDER
                        } else {
                            RafiqStorageManager.AUDIO_LECTURES_FOLDER
                        }
                        ownerSnapshot = if (isVideo) "محاضرة مرئية" else "محاضرة صوتية"
                    }
                }

                val preferredName = if (customTitle.isNotBlank()) {
                    val ext = originalName.substringAfterLast('.', "")
                    if (ext.isNotBlank()) "${RafiqRepository.sanitizeFileName(customTitle)}.$ext"
                    else RafiqRepository.sanitizeFileName(customTitle)
                } else {
                    originalName
                }

                val (destUri, savedName, savedSize) = storageManager.copySourceUriToRelativeFolder(
                    sourceUri = sourceUri,
                    relativeSubfolder = relativeFolder,
                    preferredFileName = preferredName,
                    mimeType = detectedMime,
                    treeUriString = settings.value.storageTreeUri
                )

                if (savedSize <= 0L || !storageManager.verifyUriExistsAndReadable(destUri)) {
                    throw IllegalStateException("تعذر التحقق من حفظ الملف المستورد")
                }

                val title = customTitle.ifBlank { originalName.substringBeforeLast('.') }
                if (isVideo && finalOwnerType == RecordingOwnerType.VIDEO_LECTURE) {
                    repository.saveVideoLecture(
                        VideoLectureEntity(
                            id = UUID.randomUUID().toString(),
                            title = title,
                            dateMillis = System.currentTimeMillis(),
                            notes = "محاضرة مرئية مستوردة",
                            fileName = savedName,
                            uriString = destUri,
                            relativeFolder = "${RafiqStorageManager.ROOT_FOLDER}/$relativeFolder",
                            mimeType = detectedMime,
                            durationMs = durationMs,
                            sizeBytes = savedSize
                        )
                    )
                } else {
                    repository.saveRecording(
                        RecordingEntity(
                            id = UUID.randomUUID().toString(),
                            ownerType = finalOwnerType,
                            bookId = resolvedBookId,
                            bookLessonId = resolvedLessonId,
                            seriesId = resolvedSeriesId,
                            seriesPartId = resolvedPartId,
                            title = title,
                            fileName = savedName,
                            uriString = destUri,
                            relativeFolder = "${RafiqStorageManager.ROOT_FOLDER}/$relativeFolder",
                            mediaType = mediaType,
                            mimeType = detectedMime,
                            durationMs = durationMs,
                            sizeBytes = savedSize,
                            sampleRateHz = 0,
                            bitRateBps = 0,
                            isImported = true,
                            ownerLabelSnapshot = ownerSnapshot,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
                _messages.tryEmit("تم استيراد الملف بنجاح دون حذف الأصل")
                refreshFilesAndUsage()
            }.onFailure { err ->
                _messages.tryEmit("تعذر استيراد الملف: ${err.localizedMessage ?: "خطأ غير معروف"}")
            }
        }
    }

    // Video Lectures dedicated actions
    fun importVideoLecture(sourceUri: Uri, title: String, notes: String, linkedBookId: String?, linkedSeriesId: String?) {
        viewModelScope.launch {
            runCatching {
                val detectedMime = app.contentResolver.getType(sourceUri) ?: "video/mp4"
                val originalName = storageManager.queryDisplayName(sourceUri) ?: "محاضرة_مرئية.mp4"
                val (durationMs, _) = storageManager.extractMediaMetadata(sourceUri)

                val book = linkedBookId?.let { repository.getBookById(it) }
                val ser = if (book == null) linkedSeriesId?.let { repository.getSeriesById(it) } else null
                val relativeFolder = when {
                    book != null -> "${RafiqStorageManager.BOOKS_FOLDER}/${book.folderName}/${RafiqStorageManager.BOOK_VIDEO_SUBFOLDER}"
                    ser != null -> "${RafiqStorageManager.SERIES_FOLDER}/${ser.folderName}"
                    else -> RafiqStorageManager.VIDEO_LECTURES_FOLDER
                }

                val cleanTitle = title.trim().ifBlank { originalName.substringBeforeLast('.') }
                val ext = originalName.substringAfterLast('.', "mp4")
                val preferredName = "${RafiqRepository.sanitizeFileName(cleanTitle)}.$ext"

                val (destUri, savedName, savedSize) = storageManager.copySourceUriToRelativeFolder(
                    sourceUri = sourceUri,
                    relativeSubfolder = relativeFolder,
                    preferredFileName = preferredName,
                    mimeType = detectedMime,
                    treeUriString = settings.value.storageTreeUri
                )
                if (savedSize <= 0L) throw IllegalStateException("تعذر التحقق من ملف الفيديو")

                repository.saveVideoLecture(
                    VideoLectureEntity(
                        id = UUID.randomUUID().toString(),
                        title = cleanTitle,
                        dateMillis = System.currentTimeMillis(),
                        notes = notes.trim(),
                        fileName = savedName,
                        uriString = destUri,
                        relativeFolder = "${RafiqStorageManager.ROOT_FOLDER}/$relativeFolder",
                        mimeType = detectedMime,
                        durationMs = durationMs,
                        sizeBytes = savedSize,
                        linkedBookId = book?.id,
                        linkedSeriesId = ser?.id
                    )
                )
                refreshFilesAndUsage()
                _messages.tryEmit("تم حفظ المحاضرة المرئية دون حذف الفيديو الأصلي")
            }.onFailure { err ->
                _messages.tryEmit("تعذر استيراد الفيديو: ${err.localizedMessage ?: "خطأ"}")
            }
        }
    }

    fun saveRecordedVideoLecture(
        draftFile: File,
        title: String,
        notes: String,
        linkedBookId: String?,
        linkedSeriesId: String?,
        recordedDurationMs: Long,
        explicitTargetUri: Uri? = null,
        onResult: (Result<VideoLectureEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching {
                val (extractedDur, _) = storageManager.extractMediaMetadata(Uri.fromFile(draftFile))
                val finalDurationMs = if (extractedDur > 0L) extractedDur else recordedDurationMs
                val displayStamp = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date())
                val fileStamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
                val cleanTitle = title.trim().ifBlank { "محاضرة مرئية $displayStamp" }
                val preferredName = "${RafiqRepository.sanitizeFileName(cleanTitle)}_$fileStamp.mp4"

                val saved = storageManager.saveRecordedVideoToPublicFolder(
                    sourceFile = draftFile,
                    fileName = preferredName,
                    treeUriString = settings.value.storageTreeUri,
                    explicitTargetUri = explicitTargetUri
                )

                val book = linkedBookId?.let { repository.getBookById(it) }
                val ser = if (book == null) linkedSeriesId?.let { repository.getSeriesById(it) } else null

                val entity = VideoLectureEntity(
                    id = UUID.randomUUID().toString(),
                    title = cleanTitle,
                    dateMillis = System.currentTimeMillis(),
                    notes = notes.trim(),
                    fileName = saved.fileName,
                    uriString = saved.uriString,
                    relativeFolder = saved.displayFolder,
                    mimeType = "video/mp4",
                    durationMs = finalDurationMs,
                    sizeBytes = saved.sizeBytes,
                    linkedBookId = book?.id,
                    linkedSeriesId = ser?.id
                )
                repository.saveVideoLecture(entity)
                runCatching { draftFile.delete() }
                refreshFilesAndUsage()
                _messages.tryEmit("تم حفظ المحاضرة المرئية في ${saved.displayFolder}")
                entity
            }
            result.onFailure { err ->
                _messages.tryEmit("تعذر حفظ المحاضرة المرئية: ${err.localizedMessage ?: "خطأ غير متوقع"}")
            }
            onResult(result)
        }
    }

    fun updateVideoLecture(lecture: VideoLectureEntity) {
        viewModelScope.launch {
            repository.updateVideoLecture(lecture)
            _messages.tryEmit("تم تحديث بيانات المحاضرة المرئية")
        }
    }

    fun deleteVideoLectureMetadataOnly(id: String) {
        viewModelScope.launch {
            repository.deleteVideoLectureMetadataOnly(id)
            _messages.tryEmit("تمت إزالة المحاضرة من القائمة مع بقاء ملف الفيديو محفوظاً")
        }
    }

    // Posts (المنشورات) with auto-save
    fun savePost(post: PostEntity, exportTextFile: Boolean = false) {
        viewModelScope.launch {
            repository.createOrUpdatePost(post)
            if (exportTextFile || post.status != PostStatus.DRAFT) {
                storageManager.writePostTextFile(post, settings.value.storageTreeUri)
            }
        }
    }

    fun deletePost(id: String) {
        viewModelScope.launch {
            repository.deletePost(id)
            _messages.tryEmit("تم حذف المنشور")
        }
    }

    // File Manager & Playback
    fun openFolder(relativePath: String) {
        _currentFolderPath.value = relativePath
        refreshFilesAndUsage()
    }

    fun navigateUpFolder() {
        val current = _currentFolderPath.value
        if (current.isBlank()) return
        val parent = current.substringBeforeLast('/', "")
        _currentFolderPath.value = parent
        refreshFilesAndUsage()
    }

    fun refreshFilesAndUsage() {
        viewModelScope.launch {
            _isLoadingFiles.value = true
            val treeUri = settings.value.storageTreeUri
            val bookFolders = books.value.map { it.folderName }
            val seriesFolders = series.value.map { it.folderName }
            storageManager.ensureBaseFolders(treeUri, bookFolders, seriesFolders)
            _folderFiles.value = storageManager.listFolderContents(_currentFolderPath.value, treeUri)
            _storageUsage.value = storageManager.computeStorageUsage(treeUri)
            _isLoadingFiles.value = false
        }
    }

    fun copyFileToFolder(item: StorageFileItem, targetRelativeFolder: String) {
        viewModelScope.launch {
            runCatching {
                storageManager.copyExistingFileToFolder(
                    sourceUriString = item.uriString,
                    fileName = item.name,
                    mimeType = item.mimeType,
                    targetRelativeFolder = targetRelativeFolder,
                    treeUriString = settings.value.storageTreeUri
                )
                _messages.tryEmit("تم نسخ الملف إلى $targetRelativeFolder")
                refreshFilesAndUsage()
            }.onFailure {
                _messages.tryEmit("تعذر نسخ الملف")
            }
        }
    }

    fun toggleAudioPlayback(uriString: String, title: String) {
        playerManager.togglePlay(uriString, title)
    }

    fun seekAudio(positionMs: Long) {
        playerManager.seekTo(positionMs)
    }

    fun stopAudioPlayback() {
        playerManager.stop()
    }

    // Settings & Full ZIP Backup / Verified Restore
    fun setAudioQuality(preset: AudioQualityPreset) {
        viewModelScope.launch {
            settingsStore.setAudioQuality(preset)
            _messages.tryEmit("تم تحديث جودة التسجيل الصوتي")
        }
    }

    fun setFontSizePreset(preset: FontSizePreset) {
        viewModelScope.launch {
            settingsStore.setFontSizePreset(preset)
        }
    }

    fun onStorageTreeSelected(treeUri: Uri?) {
        if (treeUri == null) return
        viewModelScope.launch {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                app.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val displayName = storageManager.getTreeDisplayName(treeUri)
            settingsStore.setStorageTree(treeUri.toString(), displayName)
            val bookFolders = books.value.map { it.folderName }
            val seriesFolders = series.value.map { it.folderName }
            storageManager.ensureBaseFolders(treeUri.toString(), bookFolders, seriesFolders)
            refreshFilesAndUsage()
            _messages.tryEmit("تم ربط مجلد التخزين: $displayName")
        }
    }

    fun exportBackup(explicitTargetUri: Uri? = null) {
        viewModelScope.launch {
            _isBusyBackup.value = true
            runCatching {
                val manifestJson = repository.exportBackupJson()
                val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
                val fileName = "نسخة_رفيق_الشيخ_$stamp.zip"
                val (_, mediaCount) = storageManager.createFullZipBackup(
                    manifestJson = manifestJson,
                    recordings = repository.getAllRecordingsSnapshot(),
                    videoLectures = repository.getAllVideoLecturesSnapshot(),
                    posts = repository.getAllPostsSnapshot(),
                    fileName = fileName,
                    treeUriString = settings.value.storageTreeUri,
                    explicitTargetUri = explicitTargetUri
                )
                refreshFilesAndUsage()
                _messages.tryEmit("تم إنشاء نسخة احتياطية شاملة ($mediaCount ملف صوتي/مرئي)")
            }.onFailure { err ->
                _messages.tryEmit("تعذر إنشاء النسخة الاحتياطية: ${err.localizedMessage ?: ""}")
            }
            _isBusyBackup.value = false
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            _isBusyBackup.value = true
            runCatching {
                val mime = app.contentResolver.getType(uri) ?: ""
                val name = storageManager.queryDisplayName(uri) ?: ""
                if (mime == "application/json" || name.endsWith(".json", ignoreCase = true)) {
                    val json = storageManager.readTextFromUri(uri)
                    val count = repository.importBackupJson(json)
                    refreshFilesAndUsage()
                    _messages.tryEmit("تمت استعادة البيانات النصية بنجاح ($count عنصر)")
                } else {
                    // Full integrity-verified ZIP restore: validates SHA-256 & manifest BEFORE modifying DB
                    val verified = storageManager.verifyAndPrepareRestoreFromZip(uri, settings.value.storageTreeUri)
                    val count = repository.importBackupJson(verified.manifestJson, verified.restoredUriOverrides)
                    refreshFilesAndUsage()
                    _messages.tryEmit("تم التحقق من السلامة واستعادة $count عنصر و${verified.restoredMediaCount} ملف وسائط")
                }
            }.onFailure { err ->
                _messages.tryEmit("تم إلغاء الاستعادة حفاظاً على بياناتك: ${err.localizedMessage ?: "ملف غير صالح"}")
            }
            _isBusyBackup.value = false
        }
    }
}
