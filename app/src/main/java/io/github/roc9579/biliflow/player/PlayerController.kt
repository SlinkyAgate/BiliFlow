package io.github.roc9579.biliflow.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import io.github.roc9579.biliflow.data.model.PlayStreams
import io.github.roc9579.biliflow.data.remote.BiliEndpoints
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
 * App 级全局单例 Player 容器：复用同一个 ExoPlayer，切页只换播放源，
 * 并通过 StateFlow 对外暴露显式播放状态与进度。
 *
 * M2 增加 DASH 音视频合并与 CDN 请求头（Referer / UA / Cookie），
 * 让真实 playurl 产出的分离流能在同一个播放器里正常播放。
 */
class PlayerController(
    context: Context,
    private val cookieProvider: () -> String = { "" }
) {
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
        // 自动连播由 FeedScreen 在 Ended 时切到下一页；关闭时停在结束帧，不做单曲循环
        repeatMode = Player.REPEAT_MODE_OFF
    }

    /** 当前视频播完后是否自动切到下一条，由设置页控制。 */
    var autoPlayNext: Boolean = true

    private val _state = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    /** 当前视频的解码尺寸，用于按真实宽高比排布画面（横屏占满宽度 / 竖屏尽量大且不拉伸）。 */
    private val _videoSize = MutableStateFlow(VideoSize.UNKNOWN)
    val videoSize: StateFlow<VideoSize> = _videoSize.asStateFlow()

    /**
     * 本次加载是否已有可展示的画面。切条时先置 false，界面据此用封面占位盖在播放层之上；
     * 播放器进入 READY / PLAYING 等可播放状态后置 true 撤下占位。
     * 不依赖 onRenderedFirstFrame：PlayerView 换页重建 Surface 时它会为旧画面误触发。
     */
    private val _firstFrameRendered = MutableStateFlow(false)
    val firstFrameRendered: StateFlow<Boolean> = _firstFrameRendered.asStateFlow()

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

    /** M1 内置示例资源（android.resource://）走原有路径。 */
    fun load(mediaItem: MediaItem, speed: Float = 1f) {
        beginLoad(speed)
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    /**
     * M2 真实播放地址：DASH 时把视频流与音频流用 MergingMediaSource 合并；切档可续播。
     * title / author 写进 MediaMetadata，供 MediaSession 的系统通知与锁屏媒体卡片展示。
     */
    fun loadStreams(
        streams: PlayStreams,
        speed: Float = 1f,
        startPositionMs: Long = 0L,
        title: String = "",
        author: String = ""
    ) {
        beginLoad(speed, startPositionMs)
        val headers = buildMap {
            put("Referer", BiliEndpoints.REFERER)
            put("Origin", BiliEndpoints.ORIGIN)
            val cookie = cookieProvider()
            if (cookie.isNotEmpty()) put("Cookie", cookie)
        }
        val factory = DefaultHttpDataSource.Factory()
            .setUserAgent(BiliEndpoints.UA)
            .setDefaultRequestProperties(headers)
        val sourceFactory = ProgressiveMediaSource.Factory(factory)
        val videoSource = sourceFactory.createMediaSource(mediaItem(streams.videoUrl, title, author))
        val merged = streams.audioUrl?.takeIf { it.isNotEmpty() }?.let { audioUrl ->
            MergingMediaSource(
                videoSource,
                sourceFactory.createMediaSource(mediaItem(audioUrl, title, author))
            )
        } ?: videoSource
        player.setMediaSource(merged)
        if (startPositionMs > 0L) player.seekTo(startPositionMs)
        player.prepare()
        player.playWhenReady = true
    }

    private fun mediaItem(uri: String, title: String, author: String): MediaItem =
        MediaItem.Builder()
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(author)
                    .build()
            )
            .build()

    private fun beginLoad(speed: Float, startPositionMs: Long = 0L) {
        _state.value = PlaybackState.Loading
        _progress.value = PlaybackProgress(positionMs = startPositionMs)
        _videoSize.value = VideoSize.UNKNOWN
        _firstFrameRendered.value = false
        player.playbackParameters = PlaybackParameters(speed)
    }

    /**
     * 切到新视频时立即调用（解析播放地址之前）：撤下「首帧已就绪」标记并进入 Loading，
     * 让界面立刻用封面占位盖住上一条视频残留画面，而不是等 beginLoad 才切换。
     */
    fun invalidateFirstFrame() {
        _firstFrameRendered.value = false
        _state.value = PlaybackState.Loading
    }

    /** 播放地址解析失败：状态落到 Error，界面可展示失败提示并支持点击重试。 */
    fun reportLoadError(message: String) {
        _state.value = PlaybackState.Error(message)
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
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
            bufferedMs = player.bufferedPosition.takeIf { it != C.TIME_UNSET } ?: 0L
        )
    }

    private fun syncState() {
        val next: PlaybackState = when (player.playbackState) {
            Player.STATE_IDLE -> PlaybackState.Idle
            Player.STATE_BUFFERING -> PlaybackState.Buffering
            Player.STATE_READY -> if (player.playWhenReady) PlaybackState.Playing else PlaybackState.Paused
            Player.STATE_ENDED -> PlaybackState.Ended
            else -> PlaybackState.Idle
        }
        _state.value = next
        // 进入可播放 / 可展示状态即视为已有画面；中途重新缓冲（Buffering）不清除，
        // 避免弱网重缓冲时视频画面被封面占位盖住
        if (next is PlaybackState.Ready || next is PlaybackState.Playing ||
            next is PlaybackState.Paused || next is PlaybackState.Ended
        ) {
            _firstFrameRendered.value = true
        }
    }
}
