package io.github.roc9579.biliflow.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App 级全局单例 Player 容器：复用同一个 ExoPlayer，切页只换 MediaItem，
 * 并通过 StateFlow 对外暴露显式播放状态。
 */
class PlayerController(context: Context) {
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
    }

    private val _state = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) = syncState()
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = syncState()
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _state.value = PlaybackState.Error(error.message ?: "播放失败")
        }
    }

    init {
        player.addListener(listener)
    }

    fun load(mediaItem: MediaItem, speed: Float = 1f) {
        _state.value = PlaybackState.Loading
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

    fun release() {
        player.removeListener(listener)
        player.release()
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
