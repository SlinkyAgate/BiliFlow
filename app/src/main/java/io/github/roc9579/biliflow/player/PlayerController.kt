package io.github.roc9579.biliflow.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L
)

/**
 * App 级全局单例 Player 容器：复用同一个 ExoPlayer，切页只换 MediaItem，
 * 并通过 StateFlow 对外暴露显式播放状态与进度。
 */
class PlayerController(context: Context) {
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
    }

    private val _state = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    /** 当前视频的解码尺寸，用于按真实宽高比排布画面（横屏占满宽度 / 竖屏尽量大且不拉伸）。 */
    private val _videoSize = MutableStateFlow(VideoSize.UNKNOWN)
    val videoSize: StateFlow<VideoSize> = _videoSize.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickerJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            syncState()
            syncProgress()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            syncState()
            syncProgress()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _videoSize.value = videoSize
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _state.value = PlaybackState.Error(error.message ?: "播放失败")
        }
    }

    init {
        player.addListener(listener)
        startTicker()
    }

    fun load(mediaItem: MediaItem, speed: Float = 1f) {
        _state.value = PlaybackState.Loading
        _progress.value = PlaybackProgress()
        player.playbackParameters = PlaybackParameters(speed)
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun setSpeed(speed: Float) {
        player.playbackParameters = PlaybackParameters(speed)
    }

    fun seekTo(positionMs: Long) {
        val duration = player.duration.coerceAtLeast(0L)
        player.seekTo(positionMs.coerceIn(0L, duration))
        syncProgress()
    }

    fun release() {
        tickerJob?.cancel()
        player.removeListener(listener)
        player.release()
    }

    private fun startTicker() {
        tickerJob = scope.launch {
            while (true) {
                delay(200L)
                syncProgress()
            }
        }
    }

    private fun syncProgress() {
        _progress.value = PlaybackProgress(
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration.takeIf { it != androidx.media3.common.C.TIME_UNSET } ?: 0L,
            bufferedMs = player.bufferedPosition.takeIf { it != androidx.media3.common.C.TIME_UNSET } ?: 0L
        )
    }

    private fun syncState() {
        _state.value = when (player.playbackState) {
            Player.STATE_IDLE -> PlaybackState.Idle
            Player.STATE_BUFFERING -> PlaybackState.Buffering
            Player.STATE_READY -> if (player.playWhenReady) PlaybackState.Playing else PlaybackState.Paused
            Player.STATE_ENDED -> PlaybackState.Ended
            else -> PlaybackState.Idle
        }
    }
}
