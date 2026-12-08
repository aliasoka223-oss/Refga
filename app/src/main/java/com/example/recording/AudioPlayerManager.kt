package com.example.recording

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaybackState(
    val activeUri: String? = null,
    val title: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
)

class AudioPlayerManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun togglePlay(uriString: String, title: String) {
        val current = _state.value
        if (current.activeUri == uriString && mediaPlayer != null) {
            if (current.isPlaying) {
                runCatching { mediaPlayer?.pause() }
                _state.update { it.copy(isPlaying = false) }
                progressJob?.cancel()
            } else {
                runCatching { mediaPlayer?.start() }
                _state.update { it.copy(isPlaying = true) }
                startProgressLoop()
            }
            return
        }
        playNew(uriString, title)
    }

    private fun playNew(uriString: String, title: String) {
        stop()
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, Uri.parse(uriString))
                prepare()
                start()
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.update { s -> s.copy(isPlaying = false, positionMs = 0L) }
                    runCatching { seekTo(0) }
                }
            }
            mediaPlayer = player
            _state.value = PlaybackState(
                activeUri = uriString,
                title = title,
                isPlaying = true,
                positionMs = 0L,
                durationMs = player.duration.toLong().coerceAtLeast(0L)
            )
            startProgressLoop()
        }.onFailure {
            _state.value = PlaybackState(
                errorMessage = "تعذر تشغيل الملف الصوتي. تأكد من وجود الملف."
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        runCatching {
            player.seekTo(positionMs.toInt().coerceIn(0, player.duration))
            _state.update { it.copy(positionMs = positionMs) }
        }
    }

    fun stop() {
        progressJob?.cancel()
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _state.value = PlaybackState()
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (_state.value.isPlaying) {
                val pos = runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                _state.update { it.copy(positionMs = pos) }
                delay(250L)
            }
        }
    }
}
