package io.github.roc9579.biliflow.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import io.github.roc9579.biliflow.data.SettingsStore
import io.github.roc9579.biliflow.data.model.PlayStreams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.Collections
import java.util.TreeSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** 预加载请求：按视频时长与清晰度自适应把开头音视频片段写入共享磁盘缓存（长视频绝不全量预载）。 */
data class PreloadRequest(
    val streams: PlayStreams,
    val cacheKey: String,
    val title: String = "",
    val author: String = "",
    val durationSec: Int = 0
)

data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L
)

/** 双槽乒乓单个播放槽位的状态快照，用于把两个视频精准贴合到对应页面并按各自宽高比无缝衔接。 */
data class PlayerSlotState(
    val slotIndex: Int,
    val pageIndex: Int = -1,
    val videoKey: String = "",
    val firstFrameRendered: Boolean = false,
    val videoSize: VideoSize = VideoSize.UNKNOWN
)

data class DualSlotSnapshot(
    val activeSlot: Int = 0,
    val slot0: PlayerSlotState = PlayerSlotState(0),
    val slot1: PlayerSlotState = PlayerSlotState(1)
) {
    fun stateOf(slot: Int): PlayerSlotState = if (slot == 0) slot0 else slot1
    fun activeState(): PlayerSlotState = stateOf(activeSlot)
    fun standbyState(): PlayerSlotState = stateOf(1 - activeSlot)
}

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
@OptIn(UnstableApi::class)
class PlayerController(
    context: Context,
    initialMaxCacheMb: Int = SettingsStore.DEFAULT_CACHE_MB,
    private val cookieProvider: () -> String = { "" }
) {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.cacheDir, "media_cache")
    private val cacheEvictor = DynamicLruCacheEvictor(
        initialMaxCacheMb.coerceIn(SettingsStore.MIN_CACHE_MB, SettingsStore.MAX_CACHE_MB).toLong() * BYTES_PER_MB
    )
    @Volatile
    private var cacheInitialized = false

    /**
     * 主播放与预载共用的高速 OkHttpClient：
     * - 保持 6 条长连接复用（HTTP/2 + TLS 复用），在保障秒开吞吐的同时避免过多空闲 HTTP/2 接收窗口占用 Java 堆；
     * - 配合 2 路并发 + 音视频并行预载与 10GB 磁盘页缓存，兼顾带宽与内存安全。
     */
    private val streamHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(6, 2, TimeUnit.MINUTES))
        .dispatcher(Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 6
        })
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /**
     * 主播放器与预加载共用的磁盘媒体缓存（LRU 上限可热调，最大 10GB，依托内核 Page Cache 加速）。
     * 按稳定 cacheKey 存（由调用方传入「bvid_cid_qn」），不随官方带时效签名的 URL 变化。
     */
    private val mediaCache: SimpleCache by lazy {
        cacheInitialized = true
        SimpleCache(
            cacheDir,
            cacheEvictor,
            StandaloneDatabaseProvider(appContext)
        )
    }

    /** 本次会话解析出的播放地址 → 稳定缓存 key（同一视频重新解析 URL 不同，但缓存 key 不变） */
    private val urlCacheKeys = ConcurrentHashMap<String, String>()

    /**
     * 纯 IO 后台预加载队列（Media3 CacheWriter + OkHttp 连接池）：
     * - 零额外 ExoPlayer 实例、零解码器与主线程 IPC 负担；
     * - 2 路并发 + 单条视频音视频并行拉取，按时长/画质自适应截取开头片段（长视频绝不全量预载）；
     * - 主播放器接管同 key 时毫秒级中断对应 OkHttp 连接与 CacheWriter，已写入字节保留并直接秒开。
     */
    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preloadSemaphore = Semaphore(MAX_CONCURRENT_PRELOADS)
    private val activePreloadJobs = ConcurrentHashMap<String, Job>()
    private val activeWriters = ConcurrentHashMap<String, MutableList<CacheWriter>>()
    private val preloadedKeys = ConcurrentHashMap.newKeySet<String>()

    /**
     * 双槽乒乓复用播放器（固定 2 个实例，进程退出统一释放）：
     * - 活跃槽：前台正在播放当前视频；
     * - 热备槽：后台提前 prepare 下一条视频并把真实第 1 帧解码渲染到屏幕下方 TextureView 待命；
     * - 滑到下一页时 0ms 翻转槽位直接出声起播，上下两个视频画面严丝合缝衔接，不重配 MediaCodec。
     */
    private val slotPlayers: List<ExoPlayer> = List(2) { createFastPlayer() }

    @Volatile
    private var activeSlotIndex: Int = 0
    private val standbySlotIndex: Int get() = 1 - activeSlotIndex

    /** 当前前台活跃播放器（乒乓切换后动态指向当前槽位）。 */
    val player: ExoPlayer get() = slotPlayers[activeSlotIndex]

    /** 供 PlaybackService 订阅：双槽切换时同步把新活跃播放器交给 MediaSession。 */
    var onActivePlayerChanged: ((ExoPlayer) -> Unit)? = null

    fun playerForSlot(slotIndex: Int): ExoPlayer = slotPlayers[slotIndex.coerceIn(0, 1)]

    private val _slots = MutableStateFlow(DualSlotSnapshot())
    val slots: StateFlow<DualSlotSnapshot> = _slots.asStateFlow()

    /** 当前视频播完后是否自动切到下一条，由设置页控制。 */
    var autoPlayNext: Boolean = true

    private val _state = MutableStateFlow<PlaybackState>(PlaybackState.Idle)
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    /** 当前活跃视频的解码尺寸。 */
    private val _videoSize = MutableStateFlow(VideoSize.UNKNOWN)
    val videoSize: StateFlow<VideoSize> = _videoSize.asStateFlow()

    /** 当前活跃视频是否已渲染首帧。 */
    private val _firstFrameRendered = MutableStateFlow(false)
    val firstFrameRendered: StateFlow<Boolean> = _firstFrameRendered.asStateFlow()

    /** 每个槽位当前正在读取/占用的缓存 key：避免后台 CacheWriter 再次写入同一 key 与播放器争夺缓存锁。 */
    private val slotCacheKeys = arrayOf("", "")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val deferredMainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickerJob: Job? = null

    private fun createFastPlayer(): ExoPlayer {
        val delegate = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                6_000,
                15_000,
                100,
                500
            )
            // 单槽严格限制 20MB Java 堆缓冲并优先遵守字节上限，避免 4K / 1080P60 高码率下双槽撑爆 256MB 堆 OOM；
            // 已开启 10GB 磁盘 SimpleCache（依托内核页缓存），无需在 Java 堆里强塞 35 秒视频数据。
            .setTargetBufferBytes(SLOT_TARGET_BUFFER_BYTES)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        return ExoPlayer.Builder(appContext)
            .setLoadControl(ShortVideoLoadControl(delegate))
            .build().apply {
                repeatMode = Player.REPEAT_MODE_OFF
            }
    }

    private fun updateSlot(slotIndex: Int, transform: (PlayerSlotState) -> PlayerSlotState) {
        val current = _slots.value
        _slots.value = if (slotIndex == 0) {
            current.copy(slot0 = transform(current.slot0))
        } else {
            current.copy(slot1 = transform(current.slot1))
        }
    }

    private val slotListeners: List<Player.Listener> = List(2) { slotIdx ->
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (slotIdx == activeSlotIndex) {
                    syncState()
                    syncProgress()
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (slotIdx == activeSlotIndex) {
                    syncState()
                    syncProgress()
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    updateSlot(slotIdx) { it.copy(videoSize = videoSize) }
                    if (slotIdx == activeSlotIndex) {
                        _videoSize.value = videoSize
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                updateSlot(slotIdx) { it.copy(firstFrameRendered = true) }
                if (slotIdx == activeSlotIndex) {
                    _firstFrameRendered.value = true
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (slotIdx == activeSlotIndex) {
                    _state.value = PlaybackState.Error(error.message ?: "播放失败")
                } else {
                    // 热备槽出错时清空该槽标记，切到该页时会走正常冷加载重试
                    updateSlot(slotIdx) { it.copy(videoKey = "", firstFrameRendered = false) }
                }
            }
        }
    }

    init {
        slotPlayers.forEachIndexed { idx, p -> p.addListener(slotListeners[idx]) }
        // 后台线程提前初始化 SimpleCache（目录扫描 + SQLite），避免首次起播在主线程触发磁盘 IO
        preloadScope.launch { runCatching { mediaCache } }
        startTicker()
    }

    /** M1 内置示例资源（android.resource://）走原有路径。 */
    fun load(mediaItem: MediaItem, speed: Float = 1f, pageIndex: Int = -1, videoKey: String = "") {
        cancelPreload()
        clearStandby()
        slotCacheKeys[activeSlotIndex] = ""
        beginLoad(activeSlotIndex, pageIndex, videoKey, speed)
        player.volume = 1f
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    /**
     * 双槽乒乓激活入口（核心秒开逻辑）：
     * 1. 若热备槽已经预渲染好目标 [videoKey]，0ms 乒乓翻转直接出声开播（零 setMediaSource / 零重配解码器）；
     *    即便需要续播或从已结束状态重播，也直接复用该槽 seekTo 而不冷重载；
     * 2. 若当前活跃槽已经承载该视频且非强制重载，直接继续播放（若已处于 STATE_ENDED 则回到起点重播）；
     * 3. 否则冷加载：若当前活跃槽正显示其它页面，则切到后台热备槽加载并保留旧页画面，避免旧页瞬黑或被抢占。
     *
     * @return true 表示命中热备 / 同视频零重载瞬切，false 表示执行了冷加载。
     */
    fun activateOrLoad(
        pageIndex: Int,
        videoKey: String,
        streams: PlayStreams,
        speed: Float = 1f,
        startPositionMs: Long = 0L,
        title: String = "",
        author: String = "",
        cacheKey: String = "",
        forceReload: Boolean = false
    ): Boolean {
        val currentSlots = _slots.value
        val activeState = currentSlots.activeState()
        val standbyIdx = standbySlotIndex
        val standbyState = currentSlots.standbyState()
        val standbyPlayer = slotPlayers[standbyIdx]

        // 路径 1：命中热备槽 -> 0ms 乒乓秒切！
        if (!forceReload &&
            videoKey.isNotEmpty() &&
            standbyState.videoKey == videoKey &&
            standbyPlayer.playerError == null
        ) {
            val oldActive = slotPlayers[activeSlotIndex]
            oldActive.playWhenReady = false
            oldActive.volume = 0f

            activeSlotIndex = standbyIdx
            if (cacheKey.isNotEmpty()) slotCacheKeys[standbyIdx] = cacheKey
            val updatedStandby = standbyState.copy(pageIndex = pageIndex)
            _slots.value = if (standbyIdx == 0) {
                currentSlots.copy(activeSlot = standbyIdx, slot0 = updatedStandby)
            } else {
                currentSlots.copy(activeSlot = standbyIdx, slot1 = updatedStandby)
            }

            if (standbyPlayer.playbackState == Player.STATE_ENDED) {
                standbyPlayer.seekTo(startPositionMs.coerceAtLeast(0L))
            } else if (startPositionMs > 0L && kotlin.math.abs(standbyPlayer.currentPosition - startPositionMs) > 1_500L) {
                standbyPlayer.seekTo(startPositionMs)
            } else if (startPositionMs == 0L && standbyPlayer.currentPosition > 1_500L) {
                standbyPlayer.seekTo(0L)
            }
            standbyPlayer.playbackParameters = PlaybackParameters(speed)
            standbyPlayer.volume = 1f
            standbyPlayer.playWhenReady = true

            _videoSize.value = updatedStandby.videoSize
            _firstFrameRendered.value = updatedStandby.firstFrameRendered
            syncState()
            syncProgress()
            notifyActivePlayerChangedAsync(standbyPlayer)
            return true
        }

        // 路径 2：当前活跃槽已承载同一视频且无需重载
        if (!forceReload &&
            videoKey.isNotEmpty() &&
            activeState.videoKey == videoKey &&
            player.playerError == null
        ) {
            updateSlot(activeSlotIndex) { it.copy(pageIndex = pageIndex) }
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(startPositionMs.coerceAtLeast(0L))
            } else if (startPositionMs > 0L && kotlin.math.abs(player.currentPosition - startPositionMs) > 1_500L) {
                player.seekTo(startPositionMs)
            } else if (startPositionMs == 0L && player.currentPosition > 1_500L) {
                player.seekTo(0L)
            }
            player.playbackParameters = PlaybackParameters(speed)
            player.volume = 1f
            player.playWhenReady = true
            syncState()
            syncProgress()
            return true
        }

        // 路径 3：未命中热备槽，需要冷加载。
        // 若活跃槽正绑定在另一个页面上（例如上滑回看前一条或快速连滑），切用空闲的热备槽承接新视频，
        // 保留旧页最后画面不瞬黑，同时回滑时还可 0ms 复用旧槽。
        if (!forceReload &&
            pageIndex >= 0 &&
            activeState.pageIndex >= 0 &&
            activeState.pageIndex != pageIndex
        ) {
            val oldActive = slotPlayers[activeSlotIndex]
            oldActive.playWhenReady = false
            oldActive.volume = 0f
            activeSlotIndex = standbyIdx
            _slots.value = _slots.value.copy(activeSlot = standbyIdx)
            notifyActivePlayerChangedAsync(slotPlayers[standbyIdx])
        }

        loadStreams(
            streams = streams,
            speed = speed,
            startPositionMs = startPositionMs,
            title = title,
            author = author,
            cacheKey = cacheKey,
            pageIndex = pageIndex,
            videoKey = videoKey
        )
        return false
    }

    /** 延后到下一帧主线程消息通知 MediaSession 切槽，避免在起播关键帧同步触发系统 Binder IPC。 */
    private fun notifyActivePlayerChangedAsync(activePlayer: ExoPlayer) {
        val callback = onActivePlayerChanged ?: return
        deferredMainScope.launch {
            if (player === activePlayer) {
                callback(activePlayer)
            }
        }
    }

    /**
     * 惯性滑行期间的 0ms 秒播抢跑：仅当热备槽已提前绑定目标 [videoKey] 且无错误时，
     * 立刻暂停旧槽并翻转热备槽出声起播，不触发冷加载与 FeedScreen 整页重组，兼得 120fps 零卡顿与真正秒播。
     * 若目标视频已在当前活跃槽且正常播放，也直接返回 true。
     */
    fun tryInstantSwapForStandby(
        pageIndex: Int,
        videoKey: String,
        speed: Float = 1f,
        startPositionMs: Long = 0L
    ): Boolean {
        if (videoKey.isEmpty() || pageIndex < 0) return false
        val currentSlots = _slots.value
        val activeState = currentSlots.activeState()
        if (activeState.videoKey == videoKey && player.playerError == null) {
            if (activeState.pageIndex != pageIndex) {
                updateSlot(activeSlotIndex) { it.copy(pageIndex = pageIndex) }
            }
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(startPositionMs.coerceAtLeast(0L))
            }
            player.playbackParameters = PlaybackParameters(speed)
            player.volume = 1f
            if (!player.playWhenReady) player.playWhenReady = true
            syncState()
            syncProgress()
            return true
        }
        val standbyIdx = standbySlotIndex
        val standbyState = currentSlots.standbyState()
        val standbyPlayer = slotPlayers[standbyIdx]
        if (standbyState.videoKey != videoKey || standbyPlayer.playerError != null) {
            return false
        }

        val oldActive = slotPlayers[activeSlotIndex]
        oldActive.playWhenReady = false
        oldActive.volume = 0f

        activeSlotIndex = standbyIdx
        val updatedStandby = standbyState.copy(pageIndex = pageIndex)
        _slots.value = if (standbyIdx == 0) {
            currentSlots.copy(activeSlot = standbyIdx, slot0 = updatedStandby)
        } else {
            currentSlots.copy(activeSlot = standbyIdx, slot1 = updatedStandby)
        }

        if (standbyPlayer.playbackState == Player.STATE_ENDED) {
            standbyPlayer.seekTo(startPositionMs.coerceAtLeast(0L))
        } else if (startPositionMs > 0L && kotlin.math.abs(standbyPlayer.currentPosition - startPositionMs) > 1_500L) {
            standbyPlayer.seekTo(startPositionMs)
        } else if (startPositionMs == 0L && standbyPlayer.currentPosition > 1_500L) {
            standbyPlayer.seekTo(0L)
        }
        standbyPlayer.playbackParameters = PlaybackParameters(speed)
        standbyPlayer.volume = 1f
        standbyPlayer.playWhenReady = true

        _videoSize.value = updatedStandby.videoSize
        _firstFrameRendered.value = updatedStandby.firstFrameRendered
        syncState()
        syncProgress()
        notifyActivePlayerChangedAsync(standbyPlayer)
        return true
    }

    /**
     * 在后台热备槽预渲染下一条视频：静音 prepare 并在目标起播帧（含续播进度）就绪后停驻待命，
     * 使下一页在屏幕正下方提前具备真实画面，松手瞬间即可 0ms 出声秒播。
     */
    fun warmUpStandby(
        pageIndex: Int,
        videoKey: String,
        streams: PlayStreams,
        title: String = "",
        author: String = "",
        cacheKey: String = "",
        startPositionMs: Long = 0L
    ) {
        if (videoKey.isEmpty() || pageIndex < 0) return
        val currentSlots = _slots.value
        if (currentSlots.activeState().videoKey == videoKey) return
        val standbyIdx = standbySlotIndex
        val standbyState = currentSlots.standbyState()
        val standbyPlayer = slotPlayers[standbyIdx]
        if (standbyState.videoKey == videoKey && standbyPlayer.playerError == null) {
            if (standbyState.pageIndex != pageIndex) {
                updateSlot(standbyIdx) { it.copy(pageIndex = pageIndex) }
            }
            return
        }
        // 热备槽即将读取缓存，停掉同 key 的后台 CacheWriter 并登记占用，避免写锁竞争
        if (cacheKey.isNotEmpty()) stopPreload(cacheKey)
        slotCacheKeys[standbyIdx] = cacheKey
        updateSlot(standbyIdx) {
            PlayerSlotState(
                slotIndex = standbyIdx,
                pageIndex = pageIndex,
                videoKey = videoKey,
                firstFrameRendered = false,
                videoSize = VideoSize.UNKNOWN
            )
        }
        val source = buildOrDirectSource(streams, title, author, cacheKey)
        standbyPlayer.playWhenReady = false
        standbyPlayer.volume = 0f
        standbyPlayer.setMediaSource(source)
        if (startPositionMs > 0L) standbyPlayer.seekTo(startPositionMs)
        standbyPlayer.prepare()
    }

    /** 清空热备槽（切换来源 / 列表重置时调用，避免残留旧列表的视频画面）。 */
    fun clearStandby() {
        val standbyIdx = standbySlotIndex
        slotCacheKeys[standbyIdx] = ""
        runCatching {
            slotPlayers[standbyIdx].playWhenReady = false
            slotPlayers[standbyIdx].stop()
            slotPlayers[standbyIdx].clearMediaItems()
        }
        updateSlot(standbyIdx) { PlayerSlotState(slotIndex = standbyIdx) }
    }

    /** 暂停全部槽位（退后台或大页遮挡时保证绝不串音）。 */
    fun pauseAll() {
        slotPlayers.forEach { runCatching { it.pause() } }
    }

    /** 是否已为某个 videoKey 完成了热备（用于切页时判断是否跳过 invalidateFirstFrame 黑屏）。 */
    fun isStandbyReadyFor(videoKey: String): Boolean {
        if (videoKey.isEmpty()) return false
        val standby = _slots.value.standbyState()
        return standby.videoKey == videoKey && slotPlayers[standbySlotIndex].playerError == null
    }

    /**
     * M2 真实播放地址：DASH 时把视频流与音频流用 MergingMediaSource 合并；切档可续播。
     */
    fun loadStreams(
        streams: PlayStreams,
        speed: Float = 1f,
        startPositionMs: Long = 0L,
        title: String = "",
        author: String = "",
        cacheKey: String = "",
        pageIndex: Int = _slots.value.activeState().pageIndex,
        videoKey: String = _slots.value.activeState().videoKey
    ) {
        if (cacheKey.isNotEmpty()) stopPreload(cacheKey)
        slotCacheKeys[activeSlotIndex] = cacheKey
        beginLoad(activeSlotIndex, pageIndex, videoKey, speed, startPositionMs)
        val source = buildOrDirectSource(streams, title, author, cacheKey)
        player.volume = 1f
        player.setMediaSource(source)
        if (startPositionMs > 0L) player.seekTo(startPositionMs)
        player.prepare()
        player.playWhenReady = true
    }

    private fun buildOrDirectSource(
        streams: PlayStreams,
        title: String,
        author: String,
        cacheKey: String
    ): MediaSource = if (cacheKey.isNotEmpty()) {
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

    /**
     * 预加载后面若干条视频：通过后台 IO 队列（CacheWriter）按顺序将每条视频的开头音视频片段
     * 写入共享 SimpleCache，不创建额外播放器实例也不阻塞主线程。
     * 不在本次目标集合中的旧预加载任务会被取消，已写入缓存的字节保留。
     */
    fun preloadVideos(requests: List<PreloadRequest>) {
        val wanted = requests.mapNotNull { it.cacheKey.takeIf(String::isNotEmpty) }.toSet()
        activePreloadJobs.keys.toList().forEach { existingKey ->
            if (existingKey !in wanted) stopPreload(existingKey)
        }
        requests.forEach { request ->
            val key = request.cacheKey
            if (key.isEmpty()) return@forEach
            // 活跃槽或热备槽正在通过 CacheDataSource 读取该 key 时，跳过后台 CacheWriter，杜绝缓存写锁竞争
            if (key == slotCacheKeys[0] || key == slotCacheKeys[1]) return@forEach
            if (activePreloadJobs.containsKey(key)) return@forEach
            val (videoTargetBytes, audioTargetBytes) = computePreloadBytes(
                durationSec = request.durationSec,
                qn = request.streams.currentQn
            )
            if (isPreloaded(key, videoTargetBytes)) return@forEach
            lateinit var job: Job
            job = preloadScope.launch {
                try {
                    preloadSemaphore.withPermit {
                        if (!currentCoroutineContext().isActive) return@withPermit
                        // 单条视频的画面流与音频流并行预载，消除串行等待并提升大带宽吞吐
                        coroutineScope {
                            val videoJob = async {
                                cacheSegment(
                                    cacheKey = key,
                                    url = request.streams.videoUrl,
                                    segmentKey = "$key-v",
                                    targetBytes = videoTargetBytes
                                )
                            }
                            val audioUrl = request.streams.audioUrl?.takeIf { it.isNotEmpty() }
                            val audioJob = if (audioUrl != null) {
                                async {
                                    cacheSegment(
                                        cacheKey = key,
                                        url = audioUrl,
                                        segmentKey = "$key-a",
                                        targetBytes = audioTargetBytes
                                    )
                                }
                            } else null
                            listOfNotNull(videoJob, audioJob).awaitAll()
                        }
                        if (currentCoroutineContext().isActive) {
                            preloadedKeys.add(key)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // 预加载失败不影响正常播放；主播放器切到时仍可直接流式播放
                } finally {
                    activeWriters.remove(key)
                    activePreloadJobs.remove(key, job)
                }
            }
            activePreloadJobs[key] = job
        }
    }

    private fun isPreloaded(cacheKey: String, videoTargetBytes: Long): Boolean {
        if (cacheKey !in preloadedKeys) return false
        // 核实缓存未被 LRU 淘汰
        val cached = runCatching { mediaCache.getCachedBytes("$cacheKey-v", 0L, videoTargetBytes) }
            .getOrDefault(0L)
        if (cached <= 0L) {
            preloadedKeys.remove(cacheKey)
            return false
        }
        return true
    }

    private suspend fun cacheSegment(
        cacheKey: String,
        url: String,
        segmentKey: String,
        targetBytes: Long
    ) {
        if (url.isBlank()) return
        val existing = runCatching { mediaCache.getCachedBytes(segmentKey, 0L, targetBytes) }
            .getOrDefault(0L)
        if (existing >= targetBytes) return
        val dataSource = CacheDataSource.Factory()
            .setCache(mediaCache)
            .setUpstreamDataSourceFactory(httpFactory(requestTag = cacheKey))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .createDataSourceForDownloading()
        val dataSpec = DataSpec.Builder()
            .setUri(url)
            .setPosition(0L)
            .setLength(targetBytes)
            .setKey(segmentKey)
            .build()
        val writer = CacheWriter(dataSource, dataSpec, ByteArray(PRELOAD_BUFFER_BYTES), null)
        val list = activeWriters.computeIfAbsent(cacheKey) { Collections.synchronizedList(mutableListOf()) }
        list.add(writer)
        if (!currentCoroutineContext().isActive) {
            writer.cancel()
            return
        }
        try {
            writer.cache()
        } finally {
            list.remove(writer)
        }
    }

    /** 预加载单条视频（保留旧入口）。 */
    fun preload(streams: PlayStreams, cacheKey: String, title: String = "", author: String = "") {
        preloadVideos(listOf(PreloadRequest(streams, cacheKey, title, author)))
    }

    /** 主播放器接管某个缓存 key 时立即取消对应 CacheWriter 与 OkHttp 连接，释放缓存写锁并保留已写入字节。 */
    fun stopPreload(cacheKey: String) {
        activeWriters.remove(cacheKey)?.let { writers ->
            synchronized(writers) {
                writers.forEach { runCatching { it.cancel() } }
            }
        }
        activePreloadJobs.remove(cacheKey)?.cancel()
        cancelTaggedHttpCalls(cacheKey)
    }

    private fun cancelTaggedHttpCalls(tag: String) {
        streamHttpClient.dispatcher.queuedCalls().forEach { call ->
            if (call.request().tag() == tag) call.cancel()
        }
        streamHttpClient.dispatcher.runningCalls().forEach { call ->
            if (call.request().tag() == tag) call.cancel()
        }
    }

    /** 取消全部预加载（切走 / 关闭预加载 / 非 Wi-Fi 时调用）；已写入缓存的字节保留。 */
    fun cancelPreload() {
        activePreloadJobs.keys.toList().forEach { stopPreload(it) }
        activeWriters.keys.toList().forEach { stopPreload(it) }
    }

    /** 热更新磁盘 LRU 缓存上限（256MB–10GB）；调小时会在后台按 LRU 立即淘汰多余旧分片。 */
    fun setMaxCacheSizeMb(maxMb: Int) {
        val clampedBytes = maxMb.coerceIn(SettingsStore.MIN_CACHE_MB, SettingsStore.MAX_CACHE_MB).toLong() * BYTES_PER_MB
        cacheEvictor.maxBytes = clampedBytes
        if (cacheInitialized) {
            preloadScope.launch {
                runCatching { cacheEvictor.evictToLimit(mediaCache) }
            }
        }
    }

    /** 当前媒体缓存占用的磁盘字节数（已初始化时 O(1) 读取，否则扫描目录）。 */
    suspend fun mediaCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        if (cacheInitialized) {
            runCatching { mediaCache.cacheSpace }.getOrDefault(0L)
        } else {
            runCatching { directorySize(cacheDir) }.getOrDefault(0L)
        }
    }

    /** 清理全部未锁定的媒体磁盘缓存，返回清理后剩余字节数。 */
    suspend fun clearMediaCache(): Long {
        cancelPreload()
        preloadedKeys.clear()
        return withContext(Dispatchers.IO) {
            if (cacheInitialized) {
                runCatching {
                    val keys = mediaCache.keys.toList()
                    keys.forEach { key -> runCatching { mediaCache.removeResource(key) } }
                    mediaCache.cacheSpace
                }.getOrDefault(0L)
            } else {
                runCatching {
                    cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                    directorySize(cacheDir)
                }.getOrDefault(0L)
            }
        }
    }

    private fun directorySize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { directorySize(it) } ?: 0L
    }

    private fun httpFactory(requestTag: String? = null): OkHttpStreamDataSource.Factory =
        OkHttpStreamDataSource.Factory(streamHttpClient, cookieProvider, requestTag)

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
        if (urlCacheKeys.size > MAX_URL_CACHE_KEYS) {
            val active0 = slotCacheKeys[0]
            val active1 = slotCacheKeys[1]
            urlCacheKeys.entries.removeIf { (_, v) ->
                (active0.isEmpty() || !v.startsWith(active0)) &&
                    (active1.isEmpty() || !v.startsWith(active1))
            }
        }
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

    private fun beginLoad(
        slotIndex: Int,
        pageIndex: Int,
        videoKey: String,
        speed: Float,
        startPositionMs: Long = 0L
    ) {
        updateSlot(slotIndex) {
            PlayerSlotState(
                slotIndex = slotIndex,
                pageIndex = pageIndex,
                videoKey = videoKey,
                firstFrameRendered = false,
                videoSize = VideoSize.UNKNOWN
            )
        }
        _state.value = PlaybackState.Loading
        _progress.value = PlaybackProgress(positionMs = startPositionMs)
        _videoSize.value = VideoSize.UNKNOWN
        _firstFrameRendered.value = false
        slotPlayers[slotIndex].playbackParameters = PlaybackParameters(speed)
    }

    /**
     * 切到未热备的新视频时调用：撤下活跃槽首帧标记并进入 Loading，避免露出上一条残影。
     */
    fun invalidateFirstFrame() {
        updateSlot(activeSlotIndex) { it.copy(firstFrameRendered = false) }
        _firstFrameRendered.value = false
        _state.value = PlaybackState.Loading
    }

    /** 跨页冷加载解析地址阶段仅切换状态为 Loading，不清空旧页面槽位画面。 */
    fun markLoading() {
        _state.value = PlaybackState.Loading
    }

    /** 播放地址解析失败：状态落到 Error，界面可展示失败提示并支持点击重试。 */
    fun reportLoadError(message: String) {
        _state.value = PlaybackState.Error(message)
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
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
        cancelPreload()
        preloadScope.cancel()
        deferredMainScope.cancel()
        tickerJob?.cancel()
        scope.cancel()
        slotPlayers.forEachIndexed { idx, p ->
            runCatching { p.removeListener(slotListeners[idx]) }
            runCatching { p.release() }
        }
    }

    private fun startTicker() {
        tickerJob = scope.launch {
            while (true) {
                delay(200L)
                when (_state.value) {
                    PlaybackState.Playing, PlaybackState.Buffering, PlaybackState.Loading, PlaybackState.Ready ->
                        syncProgress()
                    else -> Unit
                }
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
        /** 后台磁盘预加载最大并发数：2 路并发 + 音视频并行，防止过多 HTTP/2 接收窗口叠加引发 OOM。 */
        const val MAX_CONCURRENT_PRELOADS = 2

        /** 64KB IO 缓冲区，兼顾预载吞吐与低内存占用。 */
        const val PRELOAD_BUFFER_BYTES = 64 * 1024

        /** 单槽 ExoPlayer Java 堆缓冲硬上限（20MB），双槽叠加远低于 256MB 堆红线。 */
        const val SLOT_TARGET_BUFFER_BYTES = 20 * 1024 * 1024

        const val MAX_URL_CACHE_KEYS = 200

        const val BYTES_PER_MB = 1024L * 1024L
    }
}

/**
 * 短视频双槽专用 LoadControl：
 * - 活跃播放槽（playWhenReady = true）按 20MB / 15s 缓冲，流畅不卡顿；
 * - 暂停/热备槽（playWhenReady = false）最多在 Java 堆缓冲 3 秒（够 0ms 秒播），
 *   彻底杜绝热备槽与刚划走的旧槽各自在 Java 堆滞留上百 MB 4K 缓冲导致 OOM。
 * - 显式转发全部 LoadControl 方法（含 Java default 方法），避免 Kotlin `by` 委托漏掉 default 方法导致运行期崩溃。
 */
@UnstableApi
internal class ShortVideoLoadControl(
    private val delegate: DefaultLoadControl
) : LoadControl {
    override fun onPrepared(playerId: PlayerId) = delegate.onPrepared(playerId)

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>
    ) = delegate.onTracksSelected(parameters, trackGroups, trackSelections)

    override fun onStopped(playerId: PlayerId) = delegate.onStopped(playerId)

    override fun onReleased(playerId: PlayerId) = delegate.onReleased(playerId)

    override fun getAllocator(playerId: PlayerId): Allocator = delegate.getAllocator(playerId)

    override fun getBackBufferDurationUs(playerId: PlayerId): Long =
        delegate.getBackBufferDurationUs(playerId)

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean =
        delegate.retainBackBufferFromKeyframe(playerId)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (!parameters.playWhenReady && parameters.bufferedDurationUs >= STANDBY_MAX_BUFFER_US) {
            return false
        }
        return delegate.shouldContinueLoading(parameters)
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean =
        delegate.shouldStartPlayback(parameters)

    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        bufferedDurationUs: Long
    ): Boolean = delegate.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)

    private companion object {
        const val STANDBY_MAX_BUFFER_US = 3_000_000L
    }
}

/**
 * 支持运行时动态调整上限的 LRU 缓存淘汰器：
 * 在设置页切换 256MB / 512MB / 1GB / 2GB / 5GB / 10GB 时无需重建 SimpleCache 即可立即生效。
 */
@UnstableApi
private class DynamicLruCacheEvictor(initialMaxBytes: Long) : CacheEvictor {
    @Volatile
    var maxBytes: Long = initialMaxBytes

    private val lock = Any()
    private val leastRecentlyUsed = TreeSet<CacheSpan> { lhs, rhs ->
        val diff = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
        if (diff == 0L) lhs.compareTo(rhs) else if (diff < 0L) -1 else 1
    }
    private var currentSize = 0L

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != C.LENGTH_UNSET.toLong()) {
            evictCache(cache, length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        synchronized(lock) {
            if (leastRecentlyUsed.add(span)) {
                currentSize += span.length
            }
        }
        evictCache(cache, 0L)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        synchronized(lock) {
            if (leastRecentlyUsed.remove(span)) {
                currentSize -= span.length
            }
        }
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun evictToLimit(cache: Cache) {
        evictCache(cache, 0L)
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val limit = maxBytes
        while (true) {
            val candidate = synchronized(lock) {
                if (currentSize + requiredSpace <= limit || leastRecentlyUsed.isEmpty()) null
                else leastRecentlyUsed.first()
            } ?: break
            cache.removeSpan(candidate)
            // 防护：若分片被锁定未能移除，中止循环避免死循环
            val stillHead = synchronized(lock) { leastRecentlyUsed.firstOrNull() === candidate }
            if (stillHead) break
        }
    }
}

/** 格式化媒体缓存占用文案（MB / GB）。 */
internal fun formatCacheSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    val mb = safe / (1024.0 * 1024.0)
    return when {
        mb >= 1024.0 -> "%.2f GB".format(mb / 1024.0)
        mb >= 0.1 -> "%.1f MB".format(mb)
        else -> "0 MB"
    }
}

/**
 * 按视频时长与画质自适应计算开头预载字节数（返回 videoBytes to audioBytes）：
 * - 长视频（> 90 秒）：仅预载开头足够秒开的一小段（约 1–3MB），绝不全量预载以免浪费带宽或冲爆缓存；
 * - 短视频（<= 90 秒）：适当多预载开头（约 1.2–4MB），提升连贯播放命中率。
 */
internal fun computePreloadBytes(durationSec: Int, qn: Int): Pair<Long, Long> {
    val isLongVideo = durationSec > 90
    return when {
        qn >= 112 -> if (isLongVideo) 3_000_000L to 320_000L else 4_000_000L to 384_000L
        qn in 1..48 -> if (isLongVideo) 1_000_000L to 192_000L else 1_200_000L to 192_000L
        else -> if (isLongVideo) 2_000_000L to 256_000L else 2_800_000L to 320_000L
    }
}
