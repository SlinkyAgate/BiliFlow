package io.github.roc9579.biliflow.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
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
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** 预加载请求：把某条视频的开头数据写入共享磁盘缓存。 */
data class PreloadRequest(
    val streams: PlayStreams,
    val cacheKey: String,
    val title: String = "",
    val author: String = ""
)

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
 *
 * M15 增加共享磁盘媒体缓存（SimpleCache）与独立的不出声预加载播放器：
 * 预加载把下一条视频开头若干秒写进缓存，主播放器滑到该条时直接命中缓存秒开；
 * 回看 / 切回来源时同样复用缓存，不再从网络重新缓冲。
 */
class PlayerController(
    context: Context,
    private val cookieProvider: () -> String = { "" }
) {
    private val appContext = context.applicationContext

    /**
     * 主播放器与预加载播放器共用的磁盘媒体缓存（LRU 160MB）。
     * 按稳定 cacheKey 存（由调用方传入「bvid_cid_qn」），不随官方带时效签名的 URL 变化。
     */
    private val mediaCache: SimpleCache by lazy {
        SimpleCache(
            File(appContext.cacheDir, "media_cache"),
            LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
            StandaloneDatabaseProvider(appContext)
        )
    }

    /** 本次会话解析出的播放地址 → 稳定缓存 key（同一视频重新解析 URL 不同，但缓存 key 不变） */
    private val urlCacheKeys = ConcurrentHashMap<String, String>()

    /**
     * 预加载专用播放器池（2 路）：不出声、不渲染，只提前把后面两条视频的开头
     * 缓冲写入共享缓存，滑到任意一条时主播放器都能直接命中缓存秒开。
     * LoadControl 收紧到 12s / 16s，避免提前拉取过多流量。
     */
    private val preloadPlayers: List<ExoPlayer> = List(PRELOAD_SLOTS) {
        ExoPlayer.Builder(appContext)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(12_000, 16_000, 1_000, 2_000)
                    .build()
            )
            .build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_OFF
            }
    }
    private val preloadKeys = arrayOfNulls<String>(PRELOAD_SLOTS)

    val player: ExoPlayer = ExoPlayer.Builder(appContext).build().apply {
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

        // 只有真正把首帧渲染到当前 Surface 之后才撤下占位：
        // 预加载命中时播放器可能先进入 READY，但新建的 TextureView 还没出画面，
        // 若此时就撤占位会露出一两帧黑屏；以渲染回调为准才能全程有画面。
        override fun onRenderedFirstFrame() {
            _firstFrameRendered.value = true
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
        cancelPreload()
        beginLoad(speed)
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    /**
     * M2 真实播放地址：DASH 时把视频流与音频流用 MergingMediaSource 合并；切档可续播。
     * title / author 写进 MediaMetadata，供 MediaSession 的系统通知与锁屏媒体卡片展示。
     *
     * @param cacheKey 稳定缓存键（bvid_cid_qn）。非空时走共享磁盘缓存：已预加载 / 看过的字节直接命中，
     *   主播放器无需重新走网络缓冲；为空时退回不带缓存的直连。
     */
    fun loadStreams(
        streams: PlayStreams,
        speed: Float = 1f,
        startPositionMs: Long = 0L,
        title: String = "",
        author: String = "",
        cacheKey: String = ""
    ) {
        // 主播放器即将接管该视频：只停掉同一缓存 key 的预加载，避免并发读写；
        // 其余预加载（后面第二条）继续写缓存，不浪费已经拉取的流量
        if (cacheKey.isNotEmpty()) stopPreload(cacheKey)
        beginLoad(speed, startPositionMs)
        val source = if (cacheKey.isNotEmpty()) {
            buildMediaSource(streams, title, author, cacheKey)
        } else {
            val sourceFactory = ProgressiveMediaSource.Factory(httpFactory())
            val videoSource = sourceFactory.createMediaSource(mediaItem(streams.videoUrl, title, author))
            streams.audioUrl?.takeIf { it.isNotEmpty() }?.let { audioUrl ->
                MergingMediaSource(
                    videoSource,
                    sourceFactory.createMediaSource(mediaItem(audioUrl, title, author))
                )
            } ?: videoSource
        }
        player.setMediaSource(source)
        if (startPositionMs > 0L) player.seekTo(startPositionMs)
        player.prepare()
        player.playWhenReady = true
    }

    /**
     * 预加载后面若干条视频：用无声播放器池把每条开头约 12s 写进共享磁盘缓存。
     * 不在本次请求里的旧预加载会被停掉，避免占带宽。
     */
    fun preloadVideos(requests: List<PreloadRequest>) {
        val wanted = requests.map { it.cacheKey }.toSet()
        preloadPlayers.indices.forEach { index ->
            val key = preloadKeys[index]
            if (key != null && key !in wanted) {
                runCatching { preloadPlayers[index].stop() }
                preloadKeys[index] = null
            }
        }
        requests.forEach { request ->
            if (request.cacheKey.isEmpty()) return@forEach
            if (preloadKeys.any { it == request.cacheKey }) return@forEach
            val slot = preloadPlayers.indices.firstOrNull { preloadKeys[it] == null }
                ?: preloadPlayers.indices.firstOrNull { preloadKeys[it] !in wanted }
                ?: return@forEach
            preloadKeys[slot] = request.cacheKey
            runCatching {
                preloadPlayers[slot].stop()
                preloadPlayers[slot].setMediaSource(
                    buildMediaSource(request.streams, request.title, request.author, request.cacheKey)
                )
                preloadPlayers[slot].prepare()
                preloadPlayers[slot].playWhenReady = false
            }
        }
    }

    /** 预加载单条视频（保留旧入口）。 */
    fun preload(streams: PlayStreams, cacheKey: String, title: String = "", author: String = "") {
        preloadVideos(listOf(PreloadRequest(streams, cacheKey, title, author)))
    }

    /** 主播放器接管某个缓存 key 时只停掉对应的预加载槽位，已写入缓存的字节保留。 */
    fun stopPreload(cacheKey: String) {
        preloadPlayers.indices.forEach { index ->
            if (preloadKeys[index] == cacheKey) {
                preloadKeys[index] = null
                runCatching { preloadPlayers[index].stop() }
            }
        }
    }

    /** 取消全部预加载（切走 / 关闭预加载 / 非 Wi-Fi 时调用）；已写入缓存的字节保留。 */
    fun cancelPreload() {
        preloadPlayers.indices.forEach { index ->
            preloadKeys[index] = null
            runCatching { preloadPlayers[index].stop() }
        }
    }

    private fun httpFactory(): DefaultHttpDataSource.Factory {
        val headers = buildMap {
            put("Referer", BiliEndpoints.REFERER)
            put("Origin", BiliEndpoints.ORIGIN)
            val cookie = cookieProvider()
            if (cookie.isNotEmpty()) put("Cookie", cookie)
        }
        return DefaultHttpDataSource.Factory()
            .setUserAgent(BiliEndpoints.UA)
            .setDefaultRequestProperties(headers)
    }

    /** 走共享缓存的 MediaSource：缓存 key 由 URL 映射到稳定 key，忽略缓存异常避免影响播放。 */
    private fun buildMediaSource(
        streams: PlayStreams,
        title: String,
        author: String,
        cacheKey: String
    ): MediaSource {
        val cacheFactory = CacheDataSource.Factory()
            .setCache(mediaCache)
            .setUpstreamDataSourceFactory(httpFactory())
            .setCacheKeyFactory { spec: DataSpec -> urlCacheKeys[spec.uri.toString()] ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val sourceFactory = ProgressiveMediaSource.Factory(cacheFactory)
        urlCacheKeys[streams.videoUrl] = "$cacheKey-v"
        val videoSource = sourceFactory.createMediaSource(mediaItem(streams.videoUrl, title, author))
        val audioUrl = streams.audioUrl?.takeIf { it.isNotEmpty() }
        return if (audioUrl != null) {
            urlCacheKeys[audioUrl] = "$cacheKey-a"
            MergingMediaSource(videoSource, sourceFactory.createMediaSource(mediaItem(audioUrl, title, author)))
        } else {
            videoSource
        }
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
        preloadPlayers.forEach { runCatching { it.release() } }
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
    }

    private companion object {
        /** 预加载播放器槽位数：提前缓冲后面两条，连续快滑也能命中缓存。 */
        const val PRELOAD_SLOTS = 2

        /** 媒体缓存上限：保留最近若干条看过的视频片段（含预加载开头），同时不占用过多手机空间。 */
        const val MAX_CACHE_BYTES = 256L * 1024 * 1024
    }
}
