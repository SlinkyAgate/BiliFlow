package io.github.roc9579.biliflow.ui.feed

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.FeedSource
import io.github.roc9579.biliflow.data.SettingsStore
import io.github.roc9579.biliflow.data.SampleFeedRepository
import io.github.roc9579.biliflow.data.remote.AccountProfile
import io.github.roc9579.biliflow.data.remote.AccountSession
import io.github.roc9579.biliflow.data.remote.BiliApiException
import io.github.roc9579.biliflow.data.remote.CredentialStore
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.DanmakuItem
import io.github.roc9579.biliflow.data.model.FavoriteFolder
import io.github.roc9579.biliflow.data.model.InteractionState
import io.github.roc9579.biliflow.data.model.PagePart
import io.github.roc9579.biliflow.data.model.PlayStreams
import io.github.roc9579.biliflow.data.model.QualityOption
import io.github.roc9579.biliflow.data.model.QuickFavoriteDecision
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.data.model.resolveQuickFavoriteDecision
import io.github.roc9579.biliflow.player.PlaybackState
import io.github.roc9579.biliflow.player.PlayerController
import io.github.roc9579.biliflow.player.PreloadRequest
import io.github.roc9579.biliflow.player.VideoPlayer
import io.github.roc9579.biliflow.ui.components.AppIcons
import io.github.roc9579.biliflow.ui.components.DanmakuLayer
import io.github.roc9579.biliflow.ui.components.LiquidGlassSurface
import io.github.roc9579.biliflow.ui.components.LiveVideoProgressBar
import io.github.roc9579.biliflow.ui.components.LoadingDots
import io.github.roc9579.biliflow.ui.components.LocalSmoothMode
import io.github.roc9579.biliflow.ui.components.rememberGlassRefractionEffect
import io.github.roc9579.biliflow.ui.account.AccountSheet
import io.github.roc9579.biliflow.ui.library.LibraryScreen
import io.github.roc9579.biliflow.ui.account.AuthorSheet
import io.github.roc9579.biliflow.ui.drawer.DrawerSheet
import io.github.roc9579.biliflow.ui.search.SearchScreen
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosMotion
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 抖音式排版 + 液体玻璃控件 + 底部进度条：
 * 顶部胶囊来源栏、右侧竖排互动栏、左下作者与文案、底部细进度条；
 * 所有控件尺寸与间距按屏幕宽高比例计算。
 */
@Composable
fun FeedScreen(
    vm: FeedViewModel = viewModel(),
    accountSession: AccountSession = koinInject(),
    credentials: CredentialStore = koinInject(),
    pipMode: Boolean = false
) {
    // 唯一状态与播放器归属在 Activity 作用域 ViewModel；Composable 只读状态、只发事件
    val repository: FeedRepository = vm.repository
    val controller: PlayerController = vm.controller
    val settings: SettingsStore = vm.settings
    // 订阅设置版本号：流畅模式 / 预载数量 / 默认清晰度 / 自定义手势等变更后本页即时响应
    val settingsRevision = settings.revision
    val smoothMode = remember(settingsRevision) { settings.smoothMode }
    val preloadCount = remember(settingsRevision) { settings.preloadCount }
    val defaultQualityPref = remember(settingsRevision) { settings.defaultQuality }
    val gestureConfig = remember(settingsRevision) { settings.gestureConfig() }
    val gestureMachine = remember { GestureStateMachine() }
    // 清爽模式：完全隐藏全部界面 UI，只保留纯视频画面；可通过自定义手势、功能面板、设置或返回键开关
    var cleanMode by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    fun onWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
    // 播放状态 / 首帧 / 视频尺寸 / 进度 / 原始状态全部下沉到独立子 Composable 或独立协程中订阅，
    // 绝不在 FeedScreen 顶层 collect，彻底消除切页与滑动期间的全屏级联重组。
    val runtime = remember { FeedRuntimeState() }

    var source by remember {
        mutableStateOf(
            runCatching { FeedSource.valueOf(settings.defaultSource) }
                .getOrDefault(FeedSource.RECOMMEND)
        )
    }
    val fallbackRepository = remember { SampleFeedRepository() }
    // 默认真实数据源；接口不可用 / 风控拦截时降级到离线示例，交互链路始终可用
    var activeRepository by remember { mutableStateOf<FeedRepository>(repository) }
    var feedItems by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { feedItems.size })
    // 切来源 / 恢复现场时先把「目标页」当作当前页：列表替换与滚动到位之间不会对中间页误触发播放加载
    var pendingPage by remember { mutableStateOf<Int?>(null) }
    // 滑动过程中由 DualVideoStage 双槽在 GPU 1:1 渲染上下两条真实视频画面；
    // 松手惯性滑行瞬间先零重组翻转热备槽出声秒播，待画面完全停稳在 0px 目标位置后再同步 playbackPage，
    // 绝不在未到位（如偏移 8%）时提前触发 FeedScreen 重组导致画面停在偏下位置后再往上跳一截。
    var playbackPage by remember { mutableIntStateOf(0) }
    val currentPage = (pendingPage ?: playbackPage).coerceIn(0, (feedItems.size - 1).coerceAtLeast(0))
    val currentVideo = feedItems.getOrNull(currentPage)
    var isLoading by remember { mutableStateOf(false) }
    var loadedPage by remember { mutableStateOf(1) }
    var notice by remember { mutableStateOf<String?>(null) }
    // 登录态变化后重建当前流（关注流、点赞状态都依赖凭据）
    var accountVersion by remember { mutableStateOf(0) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showDrawer by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    /** 历史 / 稍后再看 / 收藏夹的有序视频卡片页；null 表示未打开 */
    var showLibrary by remember { mutableStateOf<CustomFeedSpec?>(null) }
    var showQuickActions by remember { mutableStateOf(false) }
    /** 长按收藏按钮唤起的多选收藏夹面板目标视频；null 表示未打开 */
    var favoritePickerVideo by remember { mutableStateOf<VideoItem?>(null) }
    /** 若单击收藏时已拉取过收藏夹状态并转入多选面板，直接复用首屏数据避免重复请求 */
    var favoritePickerPrefetched by remember { mutableStateOf<List<FavoriteFolder>?>(null) }
    var favoriteActionBusy by remember { mutableStateOf(false) }
    /** 功能面板「发弹幕」独立的输入弹层；视频详情半屏页已移除 */
    var showDanmakuInput by remember { mutableStateOf(false) }
    /** 左下详细简介是否展开（默认折叠，抖音式点击展开） */
    var captionExpanded by remember { mutableStateOf(false) }
    /** 每个视频的官方简介 / 发布时间 / 播放量，来自 view 接口 */
    val captionMeta = remember { mutableStateMapOf<String, VideoCaptionMeta>() }
    /** 每个视频的实时「xx 人正在看」文案，来自 /x/player/online/total */
    val onlineCounts = remember { mutableStateMapOf<String, String>() }
    /** 展开简介下方按需加载的官方相关推荐 */
    val relatedCache = remember { mutableStateMapOf<String, List<VideoItem>>() }
    /** 长按点赞一键三连的蓄力进度（0..1） */
    var tripleCharge by remember { mutableFloatStateOf(0f) }
    var tripleCharging by remember { mutableStateOf(false) }
    var showAuthorSheet by remember { mutableStateOf<AuthorTarget?>(null) }
    // 来源 / 临时刷流切换：整页水平弹簧滑动；切换瞬间抓取当前视频帧作为旧页冻结底图，
    // 新页带内容从对应方向滑入覆盖并在其上方轻微视差，全程不露黑底、不闪清晰封面
    val feedEnter = remember { Animatable(0f) }
    var feedDir by remember { mutableIntStateOf(0) }
    var feedSwitching by remember { mutableStateOf(false) }
    var showOutgoingBackdrop by remember { mutableStateOf(false) }
    var feedLoadedOnce by remember { mutableStateOf(false) }
    var outgoingVideo by remember { mutableStateOf<VideoItem?>(null) }
    /** 双槽乒乓两个常驻 TextureView 引用，供非流畅模式切来源/遮挡时抓当前活跃槽帧 */
    val slotTextures = remember { arrayOfNulls<TextureView>(2) }
    /** 独立计数覆盖表（videoId -> 点赞/评论/收藏数）：回填统计时不替换 feedItems，避免打断滑动与预载 */
    val videoCountsOverride = remember { mutableStateMapOf<String, VideoCounts>() }
    /** 切换瞬间冻结的旧视频帧（不依赖网络封面，避免重新加载造成黑帧） */
    var outgoingFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    /** 已加载刷流缓存：切换 Tab 先命中缓存；历史 / 稍后再看 / 收藏始终实时请求不入缓存 */
    val feedCache = remember { LinkedHashMap<FeedKey, List<VideoItem>>() }
    /** 返回上层刷流时恢复的现场，命中后直接还原列表与滚动位置，不重新请求 */
    var restoringSnapshot by remember { mutableStateOf<FeedSnapshot?>(null) }
    var feedBackStack by remember { mutableStateOf<List<FeedSnapshot>>(emptyList()) }
    var lastAccountVersion by remember { mutableIntStateOf(accountVersion) }
    // 每次从个人内容卡片页进入或返回时递增，确保即使目标 customFeed 与上次相同也能可靠恢复列表与定位
    var feedRestoreNonce by remember { mutableIntStateOf(0) }
    // 分 P 选集与当前分 P 序号（playUrl 缓存统一归属 FeedViewModel.urlCache，避免额外 mutableStateOf 引发整屏重组）
    var pageParts by remember { mutableStateOf(emptyList<PagePart>()) }
    // M5 互动状态：登录态下从官方接口拉取，写操作后乐观更新，切视频时重置
    var interaction by remember { mutableStateOf(InteractionState()) }
    var coinedIds by remember { mutableStateOf(emptySet<String>()) }
    var favedIds by remember { mutableStateOf(emptySet<String>()) }
    // 分 P 选集：非 0 时用该 cid 重新解析同一 BV 的播放地址
    var partCid by remember { mutableStateOf(0L) }
    // M7 不感兴趣：本地跳过集合
    var dislikedIds by remember { mutableStateOf(emptySet<String>()) }
    /** 从搜索结果 / 作者页进入刷流时，加载完成后定位到被点击的那条视频。 */
    var pendingScrollVideoId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(feedItems, pendingScrollVideoId) {
        val target = pendingScrollVideoId ?: return@LaunchedEffect
        val index = feedItems.indexOfFirst { it.id == target }
        if (index >= 0) {
            pendingPage = index
            try {
                pagerState.scrollToPage(index)
            } finally {
                playbackPage = index
                pendingPage = null
            }
            pendingScrollVideoId = null
        }
    }
    /** 每个正式来源上次停留的页索引：推荐 / 关注 / 热门来回切时回到原视频而不是第一条 */
    val feedIndexMemory = remember { mutableMapOf<FeedKey, Int>() }
    /** 本次会话看过的视频的播放会话（地址 / 画质 / 精确进度）：滑回或切回来源时直接续播不重新加载 */
    val playbackMemory = remember { mutableMapOf<String, PlaybackMemory>() }

    /** 计算指定视频应恢复的续播起点（毫秒）；记忆播放关闭或接近结尾时返回 0。 */
    fun resolveSavedResumeMs(base: VideoItem, partCidValue: Long = 0L): Long {
        if (!settings.rememberProgress || partCidValue != 0L) return 0L
        val memory = playbackMemory[base.id]
        val remembered = memory?.streams
        return if (remembered != null) {
            val durationMs = memory.durationMs.takeIf { it > 0L } ?: base.durationSec * 1000L
            memory.positionMs.takeIf { pos ->
                pos > 0L && (durationMs <= 0L || pos < durationMs - 1_500L)
            } ?: 0L
        } else {
            settings.savedProgress(base.bvid)
                .takeIf { it > 5_000L && (base.durationSec <= 0 || it < base.durationSec * 900L) }
                ?: 0L
        }
    }
    /** 每个视频最近一次离开时的画面帧：返回该视频时作为占位帧，视觉上像从未离开 */
    val lastFrames = remember { mutableStateMapOf<String, ImageBitmap>() }
    /** 从历史 / 稍后再看 / 收藏夹卡片进入刷流时记录入口，返回时先回到卡片页而不是主页 */
    var libraryReturn by remember { mutableStateOf<CustomFeedSpec?>(null) }
    /** 个人内容卡片页退出后，等 push 收回动画结束再唤出侧边栏（避免底层视频流视差冲突） */
    var pendingDrawerAfterPush by remember { mutableStateOf(false) }
    /** 大页面遮挡期间冻结当前视频真实画面，避免暂停时 TextureView 被遮挡后露出黑帧 */
    var overlayFreeze by remember { mutableStateOf(false) }
    /** 临时刷流来源：搜索结果 / UP 主投稿 / 历史 / 稍后再看 / 收藏夹；null 表示三源正式流。 */
    var customFeed by remember { mutableStateOf<CustomFeedSpec?>(null) }
    /** 顶栏胶囊当前高亮的来源：仅在内容真正切换的那一帧更新，与整页推入同一条弹簧同起同止 */
    var pillSource by remember { mutableStateOf(source) }
    // 上一次的正式来源与是否处于临时刷流，用于计算切换方向（首次加载不播放退出动画）
    var lastSource by remember { mutableStateOf(source) }
    var lastWasCustom by remember { mutableStateOf(customFeed != null) }
    val profile by produceState<AccountProfile?>(initialValue = null, showDrawer, accountVersion) {
        if (showDrawer) value = try { accountSession.profile() } catch (e: Exception) { null }
    }
    val scope = rememberCoroutineScope()

    /**
     * 切换前抓取当前正在渲染的视频帧（半分辨率，约 5–10ms），作为旧页冻结底图。
     * 相比网络封面占位，抓帧不依赖异步加载，切换瞬间不会出现黑帧或清晰大封面。
     */
    fun captureCurrentFrame(): ImageBitmap? {
        val activeSlot = controller.slots.value.activeSlot
        val texture = slotTextures[activeSlot] ?: return null
        if (!texture.isAvailable || texture.width <= 0 || texture.height <= 0) return null
        return runCatching {
            val frameWidth = (texture.width / 2).coerceAtLeast(1)
            val frameHeight = (texture.height / 2).coerceAtLeast(1)
            val bitmap = texture.getBitmap(frameWidth, frameHeight) ?: return null
            // TextureView 在硬件视频层尚未就绪 / 刚切页时可能返回全黑位图：
            // 抽样检测整体亮度，全黑就当作抓帧失败，改用已预取的虚化封面兜底，避免黑底
            var luminance = 0L
            var samples = 0
            for (sy in 0 until 6) {
                val y = (frameHeight - 1) * (sy * 2 + 1) / 12
                for (sx in 0 until 6) {
                    val x = (frameWidth - 1) * (sx * 2 + 1) / 12
                    val pixel = bitmap.getPixel(x, y)
                    luminance += ((pixel shr 16) and 0xFF) + ((pixel shr 8) and 0xFF) + (pixel and 0xFF)
                    samples += 3
                }
            }
            if (samples == 0 || luminance / samples < 12) {
                bitmap.recycle()
                null
            } else {
                bitmap.asImageBitmap()
            }
        }.getOrNull()
    }

    /** 记录视频当前播放进度（原地更新，不触发重组）；超过 24 条时淘汰最早的其它视频。 */
    fun rememberVideoProgress(videoId: String, positionMs: Long, durationMs: Long) {
        val old = playbackMemory[videoId] ?: PlaybackMemory()
        playbackMemory[videoId] = old.copy(
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L)
        )
        if (playbackMemory.size > 24) {
            playbackMemory.keys.firstOrNull { it != videoId }?.let { playbackMemory.remove(it) }
        }
    }

    /** 记住某条视频最近一帧画面，作为大页遮挡退场时的冻结帧（最多保留 8 条）。 */
    fun storeLastFrame(videoId: String, frame: ImageBitmap?) {
        if (frame == null) return
        lastFrames.remove(videoId)
        lastFrames[videoId] = frame
        while (lastFrames.size > 8) lastFrames.remove(lastFrames.keys.first())
    }

    /** 把分页滚到指定页，并在这期间把目标页视为当前页（见 pendingPage）。 */
    suspend fun scrollPagerTo(index: Int) {
        pendingPage = index
        try {
            pagerState.scrollToPage(index)
        } finally {
            playbackPage = index
            pendingPage = null
        }
    }

    /** 共享媒体缓存的稳定 key：同一视频 / 分 P / 清晰度的播放地址即使重新解析签名变化，也命中同一份缓存。 */
    fun streamCacheKey(video: VideoItem, streams: PlayStreams): String =
        "${video.bvid}_${video.cid}_${streams.currentQn}"

    fun currentFeedKey(): FeedKey = customFeed?.let { FeedKey.Custom(it) } ?: FeedKey.Source(source)

    fun cacheFeed(key: FeedKey, items: List<VideoItem>) {
        // 历史 / 稍后再看 / 收藏与官方账号实时同步，每次进入都重新请求，不写入本地缓存
        if (key is FeedKey.Custom && key.spec.isLibrary) return
        feedCache.remove(key)
        feedCache[key] = items
        while (feedCache.size > 6) feedCache.remove(feedCache.keys.first())
    }

    suspend fun fetchPage(page: Int): List<VideoItem> {
        val list = (customFeed?.let { activeRepository.feedCustom(it, page) }
            ?: activeRepository.feed(source, page)).filter { it.id !in dislikedIds }
        if (page == 1) {
            cacheFeed(currentFeedKey(), list)
        }
        return list
    }

    suspend fun loadPage(page: Int, reset: Boolean) {
        if (!reset && isLoading) return
        isLoading = true
        try {
            val list = fetchPage(page)
            if (reset) {
                controller.clearStandby()
                runtime.hasMorePages = true
                feedItems = list.distinctBy { it.id }
                loadedPage = page
                scrollPagerTo(0)
            } else {
                val seen = feedItems.mapTo(HashSet()) { it.id }
                val added = list.filter { it.id !in seen }
                if (added.isNotEmpty()) {
                    feedItems = feedItems + added
                    loadedPage = page
                } else if (customFeed != null || source == FeedSource.FOLLOWING) {
                    // 收藏夹 / 稍后再看 / 历史 / 投稿 / 搜索 / 关注流到达最后一页后停止无效续拉
                    runtime.hasMorePages = false
                }
            }
            if (reset) notice = null
        } catch (e: Exception) {
            val message = e.message ?: "内容加载失败"
            if (e is BiliApiException && e.code == -101) {
                // 需要登录的来源（关注流 / 个人内容）不降级到离线示例，直接引导登录
                notice = message
                showAccountSheet = true
                if (customFeed == null) source = FeedSource.RECOMMEND
                else customFeed = null
            } else if (reset && feedItems.isEmpty()) {
                activeRepository = fallbackRepository
                feedItems = fallbackRepository.feed(source, 1)
                notice = "接口不可用，已切换到离线示例：$message"
            } else {
                notice = message
            }
        } finally {
            isLoading = false
        }
    }

    /** 切换前保存当前刷流现场，供返回时原样恢复。 */
    fun pushFeedSnapshot() {
        val snap = FeedSnapshot(currentFeedKey(), feedItems, loadedPage, currentPage)
        feedBackStack = (feedBackStack + snap).takeLast(12)
    }

    /** 进入临时刷流（搜索 / 作者 / 历史 / 稍后再看 / 收藏 / 相关）：记录来源现场，返回时可回到原处。 */
    fun openCustomFeed(spec: CustomFeedSpec, scrollToVideoId: String? = null) {
        if (currentFeedKey() == FeedKey.Custom(spec)) return
        libraryReturn = null
        pendingScrollVideoId = scrollToVideoId
        pushFeedSnapshot()
        customFeed = spec
    }

    /**
     * 从历史 / 稍后再看 / 收藏夹卡片页点击某条视频：把整份有序列表直接带入刷流，
     * 定位到被点条目并返回该列表的已加载页数，供继续按官方顺序翻页；同时入栈保存原现场。
     */
    fun openLibraryStream(
        spec: CustomFeedSpec,
        items: List<VideoItem>,
        videoId: String,
        loadedPage: Int
    ) {
        val ordered = items.filter { it.id !in dislikedIds }
        val index = ordered.indexOfFirst { it.id == videoId }.coerceAtLeast(0)
        pushFeedSnapshot()
        restoringSnapshot = FeedSnapshot(FeedKey.Custom(spec), ordered, loadedPage, index)
        pendingScrollVideoId = null
        libraryReturn = spec
        customFeed = spec
        feedRestoreNonce++
        showLibrary = null
    }

    /** 从临时刷流返回：按栈逐层回到进入前的来源与滚动位置；从个人内容卡片页进入的则先回到该卡片页。 */
    fun popFeedSnapshot() {
        val returnToLibrary = libraryReturn
        libraryReturn = null
        val target = feedBackStack.lastOrNull()
        if (target == null) {
            customFeed = null
            if (returnToLibrary != null) showLibrary = returnToLibrary
            return
        }
        feedBackStack = feedBackStack.dropLast(1)
        restoringSnapshot = target
        customFeed = (target.key as? FeedKey.Custom)?.spec
        source = (target.key as? FeedKey.Source)?.source ?: source
        feedRestoreNonce++
        // 历史 / 稍后再看 / 收藏夹：返回时先回到入口卡片页（底层同步还原为主页现场，关闭卡片页即回主页）
        if (returnToLibrary != null) showLibrary = returnToLibrary
    }

    /**
     * 历史 / 稍后再看 / 收藏夹从侧边栏进入，返回时回到侧边栏菜单，
     * 与官方 B 站完全一致：抽屉先在卡片页下方展开，卡片页再按搜索页同款 push 弹簧向右收回，
     * 全程不先露出裸视频流；底层视频流保持原位、不重载、不黑屏。
     */
    fun closeLibraryToDrawer() {
        if (showLibrary == null) {
            pendingDrawerAfterPush = false
            showDrawer = true
            return
        }
        showDrawer = true
        pendingDrawerAfterPush = true
        showLibrary = null
    }

    fun selectSource(next: FeedSource) {
        if (customFeed == null && source == next) return
        // 未登录点击关注流时直接引导登录，避免顶部胶囊先滑到关注再弹回推荐
        if (next == FeedSource.FOLLOWING && !activeRepository.isLoggedIn) {
            notice = "关注流需要登录后才能使用"
            showAccountSheet = true
            return
        }
        customFeed = null
        source = next
    }

    LaunchedEffect(source, accountVersion, customFeed, feedRestoreNonce) {
        activeRepository = repository
        if (accountVersion != lastAccountVersion) {
            // 登录态变化后清空缓存，关注流 / 互动状态重新拉取
            feedCache.clear()
            lastAccountVersion = accountVersion
        }
        val key = currentFeedKey()
        val isCustom = customFeed != null
        // 切换前所在的正式来源键（lastSource / lastWasCustom 还未被覆盖），用于保存离开时的页索引
        val previousKey: FeedKey? = if (!lastWasCustom) FeedKey.Source(lastSource) else null
        // 切换方向：+1 新页从右侧滑入（更靠右的标签 / 进入临时刷流），-1 从左侧滑入，0 原地刷新
        val direction = when {
            !feedLoadedOnce -> 0
            isCustom && !lastWasCustom -> 1
            !isCustom && lastWasCustom -> -1
            !isCustom -> (source.ordinal - lastSource.ordinal).coerceIn(-1, 1)
            else -> 0
        }
        lastSource = source
        lastWasCustom = isCustom
        // 返回上层刷流或从收藏夹/个人内容卡片页切入：直接还原列表与位置，清理旧列表残留的热备槽
        val restore = restoringSnapshot
        restoringSnapshot = null
        if (restore != null) {
            controller.clearStandby()
            runtime.hasMorePages = true
            showOutgoingBackdrop = false
            outgoingVideo = null
            outgoingFrame = null
            pillSource = source
            feedItems = restore.items
            loadedPage = restore.loadedPage
            scrollPagerTo(restore.scrollIndex.coerceIn(0, (restore.items.size - 1).coerceAtLeast(0)))
            feedEnter.snapTo(0f)
            feedSwitching = false
            return@LaunchedEffect
        }
        if (!feedLoadedOnce) {
            loadPage(1, reset = true)
            feedLoadedOnce = true
            // 空闲时后台预取另外两个来源的首屏写入缓存：首次点其它标签也能立刻起动画，不出现「点了没反应」
            scope.launch {
                FeedSource.entries.forEach { other ->
                    if (other == source) return@forEach
                    if (other == FeedSource.FOLLOWING && !activeRepository.isLoggedIn) return@forEach
                    val key = FeedKey.Source(other)
                    if (feedCache.containsKey(key)) return@forEach
                    try {
                        val list = activeRepository.feed(other, 1).filter { it.id !in dislikedIds }
                        if (list.isNotEmpty()) {
                            cacheFeed(key, list)
                        }
                    } catch (_: Exception) {
                        // 预取失败不影响正常切换时再请求
                    }
                }
            }
            return@LaunchedEffect
        }
        if (direction == 0) {
            // 同页刷新（如登录态变化）：保留当前画面，有缓存才替换
            pillSource = source
            feedCache[key]?.let { cached ->
                feedItems = cached
                scrollPagerTo(0)
                loadedPage = 1
            } ?: loadPage(1, reset = true)
            return@LaunchedEffect
        }
        feedSwitching = true
        try {
            // 当前真正正在看的视频（而非列表第一条），作为旧页底图信息
            val prevVideo = feedItems.getOrNull(currentPage)
            feedDir = direction
            val list = feedCache[key] ?: try {
                fetchPage(1)
            } catch (e: Exception) {
                val message = e.message ?: "内容加载失败"
                notice = message
                if (e is BiliApiException && e.code == -101) {
                    showAccountSheet = true
                    if (customFeed == null) source = FeedSource.RECOMMEND else customFeed = null
                }
                null
            }
            if (list != null) {
                controller.clearStandby()
                runtime.hasMorePages = true
                // 保存旧来源停留页 + 当前视频的精确进度与画面帧，切回来时回到同一视频同一位置
                previousKey?.let { feedIndexMemory[it] = currentPage }
                val frame = if (smoothMode) null else captureCurrentFrame()
                prevVideo?.let { prev ->
                    rememberVideoProgress(
                        prev.id,
                        controller.player.currentPosition,
                        controller.player.duration.takeIf { it > 0L } ?: 0L
                    )
                    if (frame != null) storeLastFrame(prev.id, frame)
                }
                // 回到该来源上次停留的视频（首次进入为第一条）；搜索结果指定了目标视频时优先定位到它
                val scrollTarget = pendingScrollVideoId
                    ?.let { id -> list.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
                val targetIndex = scrollTarget
                    ?: (if (key is FeedKey.Source) feedIndexMemory[key] else null)
                        ?.coerceIn(0, (list.size - 1).coerceAtLeast(0))
                    ?: 0
                if (smoothMode) {
                    // 流畅模式：跳过旧页抓帧与整页水平弹簧，直接切换列表，仅保留顶栏基本切换过渡
                    outgoingVideo = null
                    outgoingFrame = null
                    showOutgoingBackdrop = false
                    feedEnter.snapTo(0f)
                    feedItems = list
                    loadedPage = 1
                    scrollPagerTo(targetIndex)
                    pendingScrollVideoId = null
                    notice = null
                    pillSource = source
                } else {
                    // 关键顺序：先抓当前视频帧 → 新页移到屏外并替换列表（同一帧生效，画面连续）→ 弹簧推入。
                    outgoingVideo = prevVideo
                    outgoingFrame = frame
                    showOutgoingBackdrop = frame != null
                    feedEnter.snapTo(1f)
                    feedItems = list
                    loadedPage = 1
                    scrollPagerTo(targetIndex)
                    pendingScrollVideoId = null
                    notice = null
                    // 胶囊与内容在同一帧开始运动，避免「胶囊先到、内容后到」的割裂感
                    pillSource = source
                    // 即将播放的那条（不是列表第一条）若还没解析过地址则异步预解析写入 ViewModel 缓存，不阻塞整页滑入动画
                    val first = list.getOrNull(targetIndex)
                    if (first != null && first.localResId == null && first.bvid.isNotEmpty() &&
                        vm.cachedPlayUrl(first, 0L, settings.defaultQuality) == null
                    ) {
                        scope.launch {
                            try {
                                vm.playUrl(first, 0L, settings.defaultQuality)
                            } catch (_: Exception) {
                                // 预解析失败由页面正式加载流程重试
                            }
                        }
                    }
                    // 使用与顶部胶囊同一条物理弹簧曲线推入，可随时被再次切换打断
                    feedEnter.animateTo(0f, IosMotion.TabSpring)
                }
            } else {
                showOutgoingBackdrop = false
                outgoingVideo = null
                outgoingFrame = null
            }
        } finally {
            if (feedEnter.value > 0.001f) feedEnter.snapTo(0f)
            // 旧页冻结底图不在这里撤下：等新页首帧真正渲染完成后再清（见下方效果），
            // 避免新页换列表 / 定位的那一帧整页被移到屏外时露出纯黑底
            feedSwitching = false
        }
    }
    // 接近当前流末尾时提前按官方顺序续拉下一页，保证后续有足够条目可供预载
    LaunchedEffect(currentPage, feedItems.size, preloadCount) {
        val threshold = (preloadCount + 2).coerceAtLeast(3)
        if (runtime.hasMorePages && feedItems.isNotEmpty() && currentPage >= feedItems.size - threshold && !isLoading) {
            loadPage(loadedPage + 1, reset = false)
        }
    }

    // 修改默认清晰度后清空旧清晰度预载缓存，确保后续视频按新清晰度预载与起播
    LaunchedEffect(defaultQualityPref) {
        vm.clearPlayUrlCache()
        controller.cancelPreload()
    }

    var playbackSpeed by remember {
        mutableFloatStateOf(if (settings.rememberSpeed) settings.lastSpeed else 1f)
    }
    var speedBeforeLongPress by remember { mutableFloatStateOf(1f) }
    var speedLocked by remember { mutableStateOf(false) }
    // 本次长按是否处于「解除锁定、恢复 1 倍速」模式（供 onLongPressEnd 判定）
    var restoreOnLongPress by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var gestureHint by remember { mutableStateOf<String?>(null) }
    var likedIds by remember { mutableStateOf(emptySet<String>()) }
    // 本次会话内手动点过赞 / 收藏的视频：避免稍后返回的 view 统计覆盖本地乐观计数
    var locallyToggledLikes by remember { mutableStateOf(emptySet<String>()) }
    var locallyToggledFavs by remember { mutableStateOf(emptySet<String>()) }
    var showComments by remember { mutableStateOf(false) }
    // 长按下滑锁定的实时进度 0..1，驱动顶部倍速锁定浮层的圆环动画
    var lockProgress by remember { mutableFloatStateOf(0f) }
    var glassRects by remember { mutableStateOf(List(6) { Rect.Zero }) }
    // 清晰度档位：0 表示自动，档位列表只来自 playurl 的 support_formats
    var qualityQn by remember { mutableStateOf(0) }
    var currentQn by remember { mutableStateOf(0) }
    var qualityOptions by remember { mutableStateOf(emptyList<QualityOption>()) }
    var showQualityPicker by remember { mutableStateOf(false) }
    /** 唤出底部视频详情面板：与评论区互斥，并收起画质档位弹层 */
    fun openDetailSheet() {
        showComments = false
        showQualityPicker = false
        captionExpanded = true
    }
    /** 双击画面中央 / 评论按钮唤出评论区：与详情面板、画质档位互斥，不暂停视频 */
    fun openComments() {
        captionExpanded = false
        showQualityPicker = false
        showComments = true
    }
    // 画质面板锚点：记录根容器与画质入口的实际位置，面板才能贴着入口正上方弹出
    var rootRect by remember { mutableStateOf(Rect.Zero) }
    var qualityAnchor by remember { mutableStateOf(Rect.Zero) }
    // 弹幕：只读公开列表 + 本地开关（偏好持久化）
    var danmakuEnabled by remember { mutableStateOf(settings.danmakuEnabled) }
    var danmakuItems by remember { mutableStateOf(emptyList<DanmakuItem>()) }
    // 自动连播：当前视频结束后自动切到下一条，可在设置页关闭
    var autoPlayNext by remember { mutableStateOf(settings.autoPlayNext) }
    // 当前视频的背景音乐（来自官方 tag 接口的 bgm 标签），无则为 null
    var currentBgm by remember { mutableStateOf<String?>(null) }
    // 评论区展开进度：0 正常全屏播放，1 视频缩小上移、交互控件淡出，露出下方评论区
    val commentFractionState = animateFloatAsState(
        targetValue = if (showComments) 1f else 0f,
        animationSpec = if (smoothMode) IosMotion.BasicFloatTween else IosMotion.SheetSpring,
        label = "commentVideoShrink"
    )
    // 视频详情面板展开进度：与评论区共用同一条弹簧，视频上挤 / 控件淡出节奏完全一致
    val detailFractionState = animateFloatAsState(
        targetValue = if (captionExpanded) 1f else 0f,
        animationSpec = if (smoothMode) IosMotion.BasicFloatTween else IosMotion.SheetSpring,
        label = "detailVideoShrink"
    )
    // iOS 式页面层级视差：流畅模式关闭底层整屏缩放与视差，避免打开抽屉 / 搜索时整层视频重绘
    val pushFractionState = animateFloatAsState(
        targetValue = if (!smoothMode && (showSearch || showLibrary != null)) 1f else 0f,
        animationSpec = if (smoothMode) IosMotion.BasicFloatTween else IosMotion.PageSpring,
        label = "pushParallax"
    )
    val drawerFractionState = animateFloatAsState(
        targetValue = if (!smoothMode && showDrawer) 1f else 0f,
        animationSpec = if (smoothMode) IosMotion.BasicFloatTween else IosMotion.PageSpring,
        label = "drawerParallax"
    )
    // 个人内容卡片页返回抽屉期间：底层刷流视差按抽屉姿态保持，卡片页在其上方滑出；
    // 卡片页收回落定后清除交接标记（不再延迟弹抽屉，避免先露裸视频流）
    LaunchedEffect(pendingDrawerAfterPush) {
        if (!pendingDrawerAfterPush) return@LaunchedEffect
        while (pendingDrawerAfterPush && pushFractionState.value > 0.001f &&
            showLibrary == null && !showSearch && !pipMode
        ) {
            delay(16L)
        }
        pendingDrawerAfterPush = false
    }
    // 滑动防抖后的折射开关标记：仅在 DualVideoStage 的 graphicsLayer 绘制阶段读取，
    // 绝不在 FeedScreen 组合阶段订阅，避免每次开始/停止滑动触发整页重组与离屏图层反复重建。
    var effectsScrollSettled by remember { mutableStateOf(true) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                effectsScrollSettled = false
            } else {
                delay(180L)
                if (!pagerState.isScrollInProgress) {
                    effectsScrollSettled = true
                }
            }
        }
    }
    fun isVisualEffectsIdle(): Boolean =
        !smoothMode &&
            !cleanMode &&
            !feedSwitching &&
            effectsScrollSettled &&
            pushFractionState.value < 0.002f &&
            drawerFractionState.value < 0.002f &&
            commentFractionState.value < 0.002f &&
            detailFractionState.value < 0.002f &&
            feedEnter.value < 0.002f &&
            !pagerState.isScrollInProgress

    // 任何遮挡视频的大页面（抽屉 / 设置 / 关于 / 搜索 / 账号 / 发弹幕 / 作者页）
    // 打开时立即暂停播放并在页面打开期间持续保持暂停；返回后由用户主动点击播放（不自动续播）
    // 长按中间弹出的「更多」功能面板是半屏轻操作，视频继续播放，不纳入暂停条件
    val obscuresVideo = showDrawer || showSearch || showLibrary != null || showAccountSheet ||
        showDanmakuInput || showAuthorSheet != null
    // 只在进入遮挡态的那一刻抓帧（流畅模式跳过主线程抓帧避免卡顿）
    LaunchedEffect(obscuresVideo, smoothMode) {
        if (obscuresVideo && !smoothMode) {
            val frame = captureCurrentFrame()
            val video = currentVideo
            if (video != null && frame != null) storeLastFrame(video.id, frame)
            overlayFreeze = true
        } else if (smoothMode) {
            overlayFreeze = false
        }
    }
    LaunchedEffect(obscuresVideo) {
        if (obscuresVideo) {
            controller.pauseAll()
            vm.state.collect { state ->
                if (state is PlayState.Playing) controller.pauseAll()
            }
        } else if (overlayFreeze) {
            vm.state.collect { state ->
                if (state is PlayState.Playing) {
                    // 用户主动恢复播放、新帧开始渲染后再平滑撤下冻结帧
                    kotlinx.coroutines.delay(120L)
                    overlayFreeze = false
                }
            }
        }
    }
    val overlayFreezeAlpha by animateFloatAsState(
        targetValue = if (overlayFreeze) 1f else 0f,
        animationSpec = tween(220),
        label = "overlayFreeze"
    )

    LaunchedEffect(autoPlayNext) { controller.autoPlayNext = autoPlayNext }

    // 登录过期检测：已登录时先延迟 3s 校验一次，之后每分钟校验 nav；
    // 网络异常不误判过期，只有明确 isLogin=false 才清除失效凭据并引导重新登录。
    LaunchedEffect(accountVersion, activeRepository.isLoggedIn) {
        if (!activeRepository.isLoggedIn) return@LaunchedEffect
        var first = true
        while (true) {
            kotlinx.coroutines.delay(if (first) 3_000L else 60_000L)
            first = false
            val valid = try { activeRepository.checkLogin() } catch (_: Exception) { true }
            if (!valid) {
                notice = "登录已过期，请重新登录"
                accountSession.logout()
                accountVersion++
                showAccountSheet = true
                break
            }
        }
    }
    // 自动连播：独立协程订阅 vm.rawState，绝不把 currentPage / rawState / feedItems.size / pageParts.size
    // 作为 LaunchedEffect key，彻底避免 animateScrollToPage 刚启动时修改状态并把自己取消，
    // 解决收藏夹等流视频播完不会自动下滑的问题；处于列表页末尾时若正在翻页会等待加载完毕再自动下滑。
    val latestAutoPlayNext by rememberUpdatedState(autoPlayNext)
    val latestPipMode by rememberUpdatedState(pipMode)
    val latestObscuresVideo by rememberUpdatedState(obscuresVideo)
    val latestFeedItems by rememberUpdatedState(feedItems)
    val latestPageParts by rememberUpdatedState(pageParts)
    val latestPartCid by rememberUpdatedState(partCid)
    val latestLoadedPage by rememberUpdatedState(loadedPage)
    val latestIsLoading by rememberUpdatedState(isLoading)
    val latestCurrentPage by rememberUpdatedState(currentPage)
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)

    // 零重组秒播抢跑 + 精准落位：
    // 1. 不在 snapshotFlow 中读取每帧变化的 currentPageOffsetFraction，仅监听离散状态（仅 ~3 次唤醒/次滑动）；
    // 2. 手指松开进入惯性滑行（或自动连播滑行）的瞬间，若热备槽已就绪立刻 0ms 翻转出声起播，零 FeedScreen 重组；
    // 3. 配合干脆的 Pager 弹簧（stiffness = 950f）滑至准确 0px 落定后再切换 playbackPage，彻底消除停顿与二次上移。
    LaunchedEffect(pagerState) {
        val isDraggedState = mutableStateOf(false)
        var prefetchedTargetKey: String? = null
        launch {
            pagerState.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> isDraggedState.value = true
                    is DragInteraction.Stop, is DragInteraction.Cancel -> isDraggedState.value = false
                }
            }
        }
        snapshotFlow {
            PagerMotionSnapshot(
                scrolling = pagerState.isScrollInProgress,
                dragged = isDraggedState.value,
                settled = pagerState.settledPage,
                target = pagerState.targetPage
            )
        }.collect { motion ->
            if (!motion.scrolling) {
                prefetchedTargetKey = null
                if (playbackPage != motion.settled) {
                    playbackPage = motion.settled
                }
                // 若此前滑行中途抢跑切到了相邻页、但用户又拉回原页落定，立刻 0ms 切回原页继续播放
                if (!latestObscuresVideo && controller.slots.value.activeState().pageIndex != motion.settled) {
                    val settledVideo = latestFeedItems.getOrNull(motion.settled)
                    if (settledVideo != null) {
                        val settledKey = "${settledVideo.id}_0"
                        if (controller.tryInstantSwapForStandby(
                                pageIndex = motion.settled,
                                videoKey = settledKey,
                                speed = latestPlaybackSpeed,
                                startPositionMs = resolveSavedResumeMs(settledVideo)
                            )
                        ) {
                            runtime.loadedPlaybackKey = settledKey
                        }
                    }
                }
                return@collect
            }
            if (!motion.dragged && !latestObscuresVideo) {
                val target = motion.target
                if (target != controller.slots.value.activeState().pageIndex) {
                    val targetVideo = latestFeedItems.getOrNull(target)
                    if (targetVideo != null) {
                        val targetKey = "${targetVideo.id}_0"
                        val swapped = controller.tryInstantSwapForStandby(
                            pageIndex = target,
                            videoKey = targetKey,
                            speed = latestPlaybackSpeed,
                            startPositionMs = resolveSavedResumeMs(targetVideo)
                        )
                        if (swapped) {
                            runtime.loadedPlaybackKey = targetKey
                        } else if (prefetchedTargetKey != targetKey &&
                            targetVideo.localResId == null &&
                            targetVideo.bvid.isNotEmpty() &&
                            vm.cachedPlayUrl(targetVideo, 0L, settings.defaultQuality) == null
                        ) {
                            // 热备尚未就绪且未解析地址时，后台先异步解析一次，落定立刻命中缓存加载
                            prefetchedTargetKey = targetKey
                            launch {
                                try {
                                    vm.playUrl(targetVideo, 0L, settings.defaultQuality)
                                } catch (_: Exception) { }
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        var lastHandledEndKey: String? = null
        vm.rawState.collect { playbackState ->
            if (playbackState !is PlaybackState.Ended) {
                if (playbackState is PlaybackState.Playing || playbackState is PlaybackState.Loading) {
                    lastHandledEndKey = null
                }
                return@collect
            }
            if (!latestAutoPlayNext || latestPipMode || latestObscuresVideo) return@collect
            val itemsSnapshot = latestFeedItems
            if (itemsSnapshot.isEmpty()) return@collect
            val endedPage = pagerState.settledPage
                .takeIf { it in itemsSnapshot.indices }
                ?: latestCurrentPage.coerceIn(0, itemsSnapshot.lastIndex)
            val endedVideo = itemsSnapshot.getOrNull(endedPage) ?: return@collect
            val curPartCid = latestPartCid
            val endKey = "${endedVideo.id}_${curPartCid}_$endedPage"
            if (lastHandledEndKey == endKey) return@collect
            lastHandledEndKey = endKey

            // 1. 分 P 优先，其次按官方顺序自动下滑（在分页边界先等待或续拉下一页）
            val action = resolveAutoAdvanceAction(
                endedPage = endedPage,
                itemCount = latestFeedItems.size,
                parts = latestPageParts,
                currentPartCid = curPartCid,
                hasMorePages = runtime.hasMorePages
            )
            when (action) {
                is AutoAdvanceAction.NextPart -> {
                    partCid = action.part.cid
                    notice = "自动播放 P${action.part.page} · ${action.part.part}"
                    return@collect
                }
                AutoAdvanceAction.NeedLoadMore -> {
                    if (latestIsLoading) {
                        snapshotFlow { latestIsLoading }.first { !it }
                    }
                    if (endedPage + 1 >= latestFeedItems.size && runtime.hasMorePages && !latestIsLoading) {
                        loadPage(latestLoadedPage + 1, reset = false)
                    }
                }
                is AutoAdvanceAction.ScrollToPage, AutoAdvanceAction.None -> Unit
            }
            // 等待续拉期间若用户手动切走、暂停/打开遮挡页或换了流，不再抢控下滑
            if (!latestAutoPlayNext || latestPipMode || latestObscuresVideo) return@collect
            if (vm.rawState.value !is PlaybackState.Ended) return@collect
            if (pagerState.isScrollInProgress || pagerState.settledPage != endedPage) return@collect
            if (latestFeedItems.getOrNull(endedPage)?.id != endedVideo.id) return@collect

            val nextPage = endedPage + 1
            if (nextPage < latestFeedItems.size) {
                pagerState.animateScrollToPage(
                    page = nextPage,
                    animationSpec = PagerSnapSpring
                )
            }
        }
    }

    fun updateGlassRect(index: Int, rect: Rect) {
        // 流畅模式或转场 / 滑动期间不采集玻璃边界，且忽略 <1px 抖动，避免每帧更新状态并重建折射 shader
        if (smoothMode || !isVisualEffectsIdle()) return
        val prev = glassRects[index]
        if (abs(prev.left - rect.left) > 1f ||
            abs(prev.top - rect.top) > 1f ||
            abs(prev.right - rect.right) > 1f ||
            abs(prev.bottom - rect.bottom) > 1f
        ) {
            glassRects = glassRects.toMutableList().also { it[index] = rect }
        }
    }

    // 推荐流 / 关注流等条目的 stat 不含 reply / favorite：写入独立覆盖表，绝不替换 feedItems 列表触发 Pager 全量重组
    fun updateVideoCounts(
        videoId: String,
        commentCount: Int? = null,
        likeCount: Int? = null,
        favoriteCount: Int? = null
    ) {
        val base = feedItems.firstOrNull { it.id == videoId }
        val prev = videoCountsOverride[videoId]
        val nextCounts = VideoCounts(
            likeCount = likeCount ?: prev?.likeCount ?: base?.likeCount ?: 0,
            commentCount = commentCount ?: prev?.commentCount ?: base?.commentCount ?: 0,
            favoriteCount = favoriteCount ?: prev?.favoriteCount ?: base?.favoriteCount ?: 0
        )
        if (prev != nextCounts) {
            if (videoCountsOverride.size >= 120 && !videoCountsOverride.containsKey(videoId)) {
                videoCountsOverride.keys.firstOrNull()?.let { videoCountsOverride.remove(it) }
            }
            videoCountsOverride[videoId] = nextCounts
        }
    }

    // 切到当前视频后短防抖再补全详情与计数：快速连滑划过中间视频时不白发请求与重组
    LaunchedEffect(currentVideo?.id, activeRepository) {
        val video = currentVideo ?: return@LaunchedEffect
        delay(180L)
        val detail = try {
            activeRepository.videoDetail(video)
        } catch (e: Exception) {
            null
        } ?: return@LaunchedEffect
        if (captionMeta.size >= 80 && !captionMeta.containsKey(video.id)) {
            captionMeta.keys.firstOrNull()?.let { captionMeta.remove(it) }
        }
        captionMeta[video.id] = VideoCaptionMeta(
            desc = detail.desc,
            pubdate = detail.pubdate,
            viewCount = detail.stat.view
        )
        if (detail.pages.isNotEmpty()) pageParts = detail.pages
        updateVideoCounts(
            videoId = video.id,
            commentCount = detail.stat.reply,
            likeCount = if (video.id in locallyToggledLikes) null else detail.stat.like.takeIf { it > 0 },
            favoriteCount = if (video.id in locallyToggledFavs) null else detail.stat.favorite.takeIf { it > 0 }
        )
    }

    // 实时「xx 人正在看」：与官方 Web 播放器一致，按 30 秒时间窗刷新；首次短防抖避免快滑浪费请求
    LaunchedEffect(currentVideo?.id, partCid, activeRepository) {
        val base = currentVideo ?: return@LaunchedEffect
        val video = if (partCid > 0L) base.copy(cid = partCid) else base
        delay(220L)
        while (isActive) {
            try {
                activeRepository.onlineCount(video)?.let {
                    if (onlineCounts.size >= 80 && !onlineCounts.containsKey(base.id)) {
                        onlineCounts.keys.firstOrNull()?.let { k -> onlineCounts.remove(k) }
                    }
                    onlineCounts[base.id] = it
                }
            } catch (_: Exception) { }
            delay(30_000L)
        }
    }

    // 展开详细简介后才按需加载官方相关推荐，整合在简介下方
    LaunchedEffect(captionExpanded, currentVideo?.id, activeRepository) {
        val video = currentVideo ?: return@LaunchedEffect
        if (!captionExpanded || video.bvid.isEmpty() || relatedCache.containsKey(video.id)) return@LaunchedEffect
        val list = try { activeRepository.related(video) } catch (e: Exception) { emptyList() }
        if (list.isNotEmpty()) {
            if (relatedCache.size >= 24 && !relatedCache.containsKey(video.id)) {
                relatedCache.keys.firstOrNull()?.let { relatedCache.remove(it) }
            }
            relatedCache[video.id] = list
        }
    }

    // 切换视频时恢复原始画面缩放、清除手势提示、折叠简介并回到默认清晰度偏好
    LaunchedEffect(currentVideo?.id) {
        zoom = 1f
        gestureHint = null
        qualityQn = settings.defaultQuality
        currentQn = 0
        qualityOptions = emptyList()
        showQualityPicker = false
        captionExpanded = false
        tripleCharging = false
        tripleCharge = 0f
        danmakuItems = emptyList()
        partCid = 0L
        pageParts = emptyList()
    }

    // 切到新视频或切换分 P：优先命中双槽热备 0ms 瞬切（不调用 invalidateFirstFrame、不重配解码器）；
    // 未命中时在活跃槽按磁盘缓存 + 250ms 极速 LoadControl 起播。
    LaunchedEffect(currentVideo?.id, partCid, activeRepository) {
        val base = currentVideo ?: return@LaunchedEffect
        val pageIdx = currentPage
        val video = if (partCid > 0L) base.copy(cid = partCid) else base
        val playbackKey = "${base.id}_$partCid"
        val activeSlot = controller.slots.value.activeState()
        // 若已在惯性滑行阶段完成 0ms 秒播瞬切，或从抽屉/卡片返回且主播放器仍承载本条视频：
        // 同步清晰度选项与会话记忆后跳过重载，避免打断正在流畅播放的画面。
        if (runtime.loadedPlaybackKey == playbackKey &&
            activeSlot.videoKey == playbackKey &&
            activeSlot.pageIndex == pageIdx &&
            vm.rawState.value !is PlaybackState.Ended
        ) {
            val existingStreams = (if (partCid == 0L) playbackMemory[base.id]?.streams else null)
                ?: vm.cachedPlayUrl(base, partCid, settings.defaultQuality)
            if (existingStreams != null) {
                qualityOptions = existingStreams.qualities
                currentQn = existingStreams.currentQn
                if (partCid == 0L && playbackMemory[base.id]?.streams == null) {
                    playbackMemory[base.id] = PlaybackMemory(
                        streams = existingStreams,
                        positionMs = controller.player.currentPosition,
                        qualityQn = qualityQn,
                        currentQn = existingStreams.currentQn
                    )
                }
            }
            return@LaunchedEffect
        }
        runtime.loadedPlaybackKey = playbackKey
        val memory = if (partCid == 0L) playbackMemory[video.id] else null
        val remembered = memory?.streams
        val savedResumeMs = resolveSavedResumeMs(base, partCid)
        // 热备槽已预渲染该视频时（无论是否续播），绝不调用 invalidateFirstFrame，直接 0ms 无缝接管画面！
        val canInstantSwap = controller.isStandbyReadyFor(playbackKey)
        if (!canInstantSwap) {
            if (controller.slots.value.activeState().pageIndex == pageIdx) {
                controller.invalidateFirstFrame()
            } else {
                controller.markLoading()
            }
        }
        video.localResId?.let { resId ->
            controller.load(
                MediaItem.fromUri("android.resource://${context.packageName}/$resId"),
                speed = playbackSpeed,
                pageIndex = pageIdx,
                videoKey = playbackKey
            )
            return@LaunchedEffect
        }
        if (remembered != null) {
            qualityOptions = remembered.qualities
            currentQn = memory.currentQn.takeIf { it > 0 } ?: remembered.currentQn
            qualityQn = memory.qualityQn
            vm.onPageChanged(
                video = base,
                pageIndex = pageIdx,
                partCid = partCid,
                speed = playbackSpeed,
                qn = qualityQn,
                startPositionMs = savedResumeMs,
                remembered = remembered,
                title = video.title,
                author = "@${video.author}",
                cacheKeyPrefix = "${base.bvid}_${video.cid}"
            )
            return@LaunchedEffect
        }
        var result: PlayLoadResult? = null
        repeat(2) { attempt ->
            if (result != null) return@repeat
            result = vm.onPageChanged(
                video = base,
                pageIndex = pageIdx,
                partCid = partCid,
                speed = playbackSpeed,
                qn = settings.defaultQuality,
                startPositionMs = savedResumeMs,
                remembered = null,
                title = video.title,
                author = "@${video.author}",
                cacheKeyPrefix = "${base.bvid}_${video.cid}"
            )
            if (result == null && attempt == 0) {
                vm.evictPlayUrl(base, partCid, settings.defaultQuality)
                kotlinx.coroutines.delay(1_200L)
            }
        }
        val loaded = result
        if (loaded != null) {
            qualityOptions = loaded.streams.qualities
            currentQn = loaded.streams.currentQn
            if (partCid == 0L) {
                playbackMemory[base.id] = PlaybackMemory(
                    streams = loaded.streams,
                    positionMs = controller.player.currentPosition,
                    qualityQn = qualityQn,
                    currentQn = loaded.streams.currentQn
                )
            }
        } else {
            notice = "无法获取该视频的播放地址"
        }
    }

    /** 手动切档：重新请求同一 qn 的公开播放地址，并从当前进度续播，不跳回开头。 */
    fun switchQuality(qn: Int) {
        val base = currentVideo ?: return
        val pageIdx = currentPage
        val video = if (partCid > 0L) base.copy(cid = partCid) else base
        showQualityPicker = false
        qualityQn = qn
        runtime.loadedPlaybackKey = "${base.id}_$partCid"
        vm.evictPlayUrl(base, partCid, qn)
        val currentPosMs = controller.player.currentPosition.coerceAtLeast(0L)
        scope.launch {
            val loaded = vm.onPageChanged(
                video = base,
                pageIndex = pageIdx,
                partCid = partCid,
                speed = playbackSpeed,
                qn = qn,
                startPositionMs = currentPosMs,
                title = video.title,
                author = "@${video.author}",
                cacheKeyPrefix = "${base.bvid}_${video.cid}",
                forceReload = true
            )
            if (loaded != null) {
                qualityOptions = loaded.streams.qualities
                currentQn = loaded.streams.currentQn
                // 同步播放会话记忆：再次滑回该视频时保持手动选择的清晰度与进度
                if (partCid == 0L) {
                    playbackMemory[base.id] = (playbackMemory[base.id] ?: PlaybackMemory()).copy(
                        streams = loaded.streams,
                        qualityQn = qn,
                        currentQn = loaded.streams.currentQn,
                        positionMs = currentPosMs
                    )
                }
            } else {
                notice = "无法获取该清晰度的播放地址"
            }
        }
    }

    // 登录态下读取官方互动状态（点赞 / 投币 / 收藏），短防抖避免快速滑过中间视频时触发多余请求
    LaunchedEffect(currentVideo?.id, accountVersion, activeRepository.isLoggedIn) {
        val video = currentVideo ?: return@LaunchedEffect
        delay(180L)
        interaction = try {
            activeRepository.interactionState(video)
        } catch (e: Exception) {
            InteractionState()
        }
        likedIds = if (interaction.liked) likedIds + video.id else likedIds - video.id
        coinedIds = if (interaction.coined) coinedIds + video.id else coinedIds - video.id
        favedIds = if (interaction.faved) favedIds + video.id else favedIds - video.id
    }

    /** 统一互动入口：未登录引导登录，失败展示官方错误信息，成功给轻提示。 */
    fun performInteraction(success: String, block: suspend () -> Boolean) {
        if (!activeRepository.isLoggedIn) {
            notice = "该操作需要登录后才能使用"
            showAccountSheet = true
            return
        }
        scope.launch {
            try {
                if (block()) notice = success
            } catch (e: Exception) {
                notice = e.message ?: "操作失败"
            }
        }
    }

    /** 点赞 / 取消点赞：右侧栏与「更多」面板共用同一套乐观更新逻辑（计数来自服务端 stat）。 */
    fun toggleLike() {
        val video = currentVideo ?: return
        val nextLiked = !likedIds.contains(video.id)
        likedIds = if (nextLiked) likedIds + video.id else likedIds - video.id
        interaction = interaction.copy(liked = nextLiked)
        if (!activeRepository.isLoggedIn) {
            notice = "该操作需要登录后才能使用"
            showAccountSheet = true
            likedIds = if (nextLiked) likedIds - video.id else likedIds + video.id
            interaction = interaction.copy(liked = !nextLiked)
            return
        }
        val prevLikeCount = videoCountsOverride[video.id]?.likeCount ?: video.likeCount
        locallyToggledLikes = locallyToggledLikes + video.id
        updateVideoCounts(video.id, likeCount = (prevLikeCount + if (nextLiked) 1 else -1).coerceAtLeast(0))
        scope.launch {
            try {
                activeRepository.like(video, nextLiked)
                notice = if (nextLiked) "已点赞" else "已取消点赞"
            } catch (e: Exception) {
                likedIds = if (nextLiked) likedIds - video.id else likedIds + video.id
                interaction = interaction.copy(liked = !nextLiked)
                locallyToggledLikes = locallyToggledLikes - video.id
                // 回滚乐观更新：恢复点赞前的计数
                updateVideoCounts(video.id, likeCount = prevLikeCount)
                notice = e.message ?: "点赞失败"
            }
        }
    }

    // ViewModel 事件副作用：双击中央打开评论区，不暂停、不误触单击；与详情面板互斥
    val latestOpenComments = rememberUpdatedState { videoId: String ->
        if (currentVideo?.id == videoId) openComments()
    }
    LaunchedEffect(Unit) {
        vm.effects.collect { effect ->
            when (effect) {
                is FeedUiEffect.OpenComments -> latestOpenComments.value(effect.videoId)
            }
        }
    }

    /** 长按点赞触发的官方一键三连（点赞 + 投 2 币 + 收藏），复用现有登录与错误提示入口。 */
    fun performTriple() {
        val video = currentVideo ?: return
        val wasLiked = video.id in likedIds
        val wasFaved = video.id in favedIds
        performInteraction("已一键三连") {
            activeRepository.tripleAction(video).also {
                likedIds = likedIds + video.id
                coinedIds = coinedIds + video.id
                favedIds = favedIds + video.id
                interaction = InteractionState(true, true, 2, true)
                val prevLike = videoCountsOverride[video.id]?.likeCount ?: video.likeCount
                val prevFav = videoCountsOverride[video.id]?.favoriteCount ?: video.favoriteCount
                if (!wasLiked) locallyToggledLikes = locallyToggledLikes + video.id
                if (!wasFaved) locallyToggledFavs = locallyToggledFavs + video.id
                updateVideoCounts(
                    videoId = video.id,
                    likeCount = if (wasLiked) prevLike else (prevLike + 1).coerceAtLeast(0),
                    favoriteCount = if (wasFaved) prevFav else (prevFav + 1).coerceAtLeast(0)
                )
            }
        }
    }

    /** 长按收藏按钮 / 快捷面板唤起手动多选收藏夹面板。 */
    fun openFavoriteFolderPicker(video: VideoItem) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!activeRepository.isLoggedIn) {
            notice = "该操作需要登录后才能使用"
            showAccountSheet = true
            return
        }
        showQualityPicker = false
        favoritePickerPrefetched = null
        favoritePickerVideo = video
    }

    /**
     * 首页单击收藏按钮：默认收藏夹一键收藏 / 取消收藏；
     * 若视频已归属自定义或多个收藏夹，则直接复用刚拉取的状态展开多选面板，避免误删或 11202 报错。
     */
    fun toggleDefaultFavorite(video: VideoItem) {
        if (favoriteActionBusy) return
        if (!activeRepository.isLoggedIn) {
            notice = "该操作需要登录后才能使用"
            showAccountSheet = true
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val wasFaved = favedIds.contains(video.id)
        val optimisticAdded = !wasFaved
        val prevFavCount = videoCountsOverride[video.id]?.favoriteCount ?: video.favoriteCount
        favoriteActionBusy = true
        if (optimisticAdded) {
            favedIds = favedIds + video.id
            if (currentVideo?.id == video.id) interaction = interaction.copy(faved = true)
            locallyToggledFavs = locallyToggledFavs + video.id
            updateVideoCounts(video.id, favoriteCount = (prevFavCount + 1).coerceAtLeast(0))
        }
        scope.launch {
            try {
                val folders = activeRepository.favoriteFoldersForVideo(video)
                when (val decision = resolveQuickFavoriteDecision(folders)) {
                    is QuickFavoriteDecision.AddToDefault -> {
                        activeRepository.updateFavoriteFolders(
                            video = video,
                            addFolderIds = listOf(decision.folder.id),
                            removeFolderIds = emptyList()
                        )
                        favedIds = favedIds + video.id
                        if (currentVideo?.id == video.id) interaction = interaction.copy(faved = true)
                        locallyToggledFavs = locallyToggledFavs + video.id
                        if (!optimisticAdded) {
                            updateVideoCounts(video.id, favoriteCount = (prevFavCount + 1).coerceAtLeast(0))
                        }
                        notice = "已收藏到${decision.folder.title}"
                    }

                    is QuickFavoriteDecision.RemoveFromDefault -> {
                        activeRepository.updateFavoriteFolders(
                            video = video,
                            addFolderIds = emptyList(),
                            removeFolderIds = listOf(decision.folder.id)
                        )
                        favedIds = favedIds - video.id
                        if (currentVideo?.id == video.id) interaction = interaction.copy(faved = false)
                        locallyToggledFavs = locallyToggledFavs + video.id
                        updateVideoCounts(video.id, favoriteCount = (prevFavCount - 1).coerceAtLeast(0))
                        notice = "已取消收藏"
                    }

                    is QuickFavoriteDecision.OpenPicker -> {
                        favedIds = favedIds + video.id
                        if (currentVideo?.id == video.id) interaction = interaction.copy(faved = true)
                        if (optimisticAdded) {
                            locallyToggledFavs = locallyToggledFavs - video.id
                            updateVideoCounts(video.id, favoriteCount = prevFavCount)
                        }
                        favoritePickerPrefetched = decision.folders
                        favoritePickerVideo = video
                    }

                    QuickFavoriteDecision.NoFolders -> {
                        if (optimisticAdded) {
                            favedIds = favedIds - video.id
                            if (currentVideo?.id == video.id) interaction = interaction.copy(faved = false)
                            locallyToggledFavs = locallyToggledFavs - video.id
                            updateVideoCounts(video.id, favoriteCount = prevFavCount)
                        }
                        notice = "未找到可用收藏夹"
                    }
                }
            } catch (e: Exception) {
                if (optimisticAdded) {
                    favedIds = favedIds - video.id
                    if (currentVideo?.id == video.id) interaction = interaction.copy(faved = false)
                    locallyToggledFavs = locallyToggledFavs - video.id
                    updateVideoCounts(video.id, favoriteCount = prevFavCount)
                }
                notice = e.message ?: "收藏失败"
            } finally {
                favoriteActionBusy = false
            }
        }
    }

    /** 快捷面板循环切换播放倍速（0.75 → 1 → 1.25 → 1.5 → 2 → 3）。 */
    fun cyclePlaybackSpeed() {
        val nextIndex = SpeedOptions
            .indexOfFirst { it >= playbackSpeed - 0.01f }
            .let { if (it == -1) 0 else (it + 1) % SpeedOptions.size }
        speedLocked = false
        restoreOnLongPress = false
        playbackSpeed = SpeedOptions[nextIndex]
    }

    /** 长按点赞蓄力动画：点赞 / 投币 / 收藏依次点亮，走满即提交一键三连 */
    fun startTripleCharge() {
        if (tripleCharging) return
        if (!activeRepository.isLoggedIn) {
            notice = "该操作需要登录后才能使用"
            showAccountSheet = true
            return
        }
        tripleCharging = true
        scope.launch {
            val charge = Animatable(0f)
            charge.animateTo(1f, animationSpec = tween(700)) { tripleCharge = value }
            tripleCharging = false
            tripleCharge = 0f
            performTriple()
        }
    }

    // 预加载（offset = 2..preloadCount）：下一条（offset = 1）交由热备槽直接通过 CacheDataSource
    // 单流写入磁盘缓存并解码首帧，避免与后台 CacheWriter 争夺缓存写锁；
    // 更靠后的视频由后台 IO CacheWriter 提前写入磁盘缓存，轮到热备时直接从本地页缓存 ~40ms 出首帧。
    LaunchedEffect(currentPage, feedItems, settingsRevision, activeRepository) {
        if (!settings.preloadEnabled) {
            controller.cancelPreload()
            return@LaunchedEffect
        }
        if (settings.wifiOnlyPreload && !onWifi()) {
            controller.cancelPreload()
            return@LaunchedEffect
        }
        val targetCount = settings.preloadCount
        val nextItems = (2..targetCount)
            .mapNotNull { offset -> feedItems.getOrNull(currentPage + offset) }
            .filter { it.localResId == null && it.bvid.isNotEmpty() && it.id != currentVideo?.id }
        if (nextItems.isEmpty()) {
            controller.cancelPreload()
            return@LaunchedEffect
        }
        val resolvedStreams = LinkedHashMap<String, PlayStreams>()
        nextItems.forEach { next ->
            val cached = vm.cachedPlayUrl(next, 0L, settings.defaultQuality)
            if (cached != null) resolvedStreams[next.id] = cached
        }
        fun submitPreloadQueue() {
            val requests = nextItems.mapNotNull { next ->
                val streams = resolvedStreams[next.id] ?: return@mapNotNull null
                PreloadRequest(
                    streams = streams,
                    cacheKey = streamCacheKey(next, streams),
                    title = next.title,
                    author = "@${next.author}",
                    durationSec = next.durationSec
                )
            }
            if (requests.isNotEmpty()) controller.preloadVideos(requests)
        }
        // 已命中地址缓存的先立刻开始写磁盘缓存，零等待
        submitPreloadQueue()

        val missing = nextItems.filter { it.id !in resolvedStreams }
        if (missing.isEmpty()) return@LaunchedEffect

        // 其余未解析条目并发请求 playUrl（写入 ViewModel 缓存，不触发 Compose 状态重组），每解析完成一条立刻入队开始预缓冲
        vm.prefetchPlayUrls(missing, settings.defaultQuality) { video, streams ->
            resolvedStreams[video.id] = streams
            submitPreloadQueue()
        }
    }

    // 双槽热备预渲染（offset = 1，最高优先级）：
    // 先立刻解析下一条地址（通常已命中 ViewModel 缓存 0ms 返回），
    // 待上一条视频完全滑出屏幕（!isScrollInProgress）后零延迟启动热备槽解码目标起播帧，
    // 下一条从本地磁盘缓存约 40ms 即可完成首帧预渲染，下次松手即可 0ms 秒播。
    LaunchedEffect(currentPage, feedItems, settingsRevision, activeRepository) {
        if (!settings.preloadEnabled) {
            controller.clearStandby()
            return@LaunchedEffect
        }
        if (settings.wifiOnlyPreload && !onWifi()) return@LaunchedEffect
        val nextPage = currentPage + 1
        val nextVideo = feedItems.getOrNull(nextPage) ?: return@LaunchedEffect
        if (nextVideo.localResId != null || nextVideo.bvid.isEmpty()) return@LaunchedEffect
        val streams = vm.cachedPlayUrl(nextVideo, 0L, settings.defaultQuality)
            ?: vm.playUrl(nextVideo, 0L, settings.defaultQuality)
            ?: return@LaunchedEffect
        snapshotFlow { pagerState.isScrollInProgress }.first { !it }
        if (!pagerState.isScrollInProgress && pagerState.settledPage == currentPage) {
            vm.warmUpStandby(
                video = nextVideo,
                pageIndex = nextPage,
                streams = streams,
                startPositionMs = resolveSavedResumeMs(nextVideo)
            )
        }
    }

    // 旧页冻结底图在新页推入动画结束并稳定后再撤下：换列表 / 定位那一帧即使整页短暂被移到屏外，
    // 下面也有旧视频帧垫底而不是纯黑；多留 400ms 覆盖首帧切换，页面本身已有占位遮挡不影响观感
    LaunchedEffect(feedSwitching, currentVideo?.id) {
        if (!feedSwitching && showOutgoingBackdrop) {
            kotlinx.coroutines.delay(400L)
            showOutgoingBackdrop = false
            outgoingVideo = null
            outgoingFrame = null
        }
    }

    // 实时记录当前视频的精确进度到播放会话记忆（原地更新，不触发重组），
    // 滑走 / 切来源后回来可续播到离开时的位置
    LaunchedEffect(currentVideo?.id, partCid) {
        val video = currentVideo ?: return@LaunchedEffect
        if (partCid != 0L) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(250L)
            if (currentVideo?.id == video.id && partCid == 0L && !runtime.isPagerDragging) {
                val player = controller.player
                rememberVideoProgress(
                    video.id,
                    player.currentPosition,
                    player.duration.takeIf { it > 0L } ?: 0L
                )
            }
        }
    }

    // 用户开始拖动翻页 / 自动连播离开的瞬间：仅保存播放进度（写入非 Compose 字段，零重组），
    // 不在主线程同步 getBitmap() 抓帧，彻底消除每次手指刚滑动时 GPU 纹理回读导致的主线程掉帧卡顿
    val latestVideo by rememberUpdatedState(currentVideo)
    val latestPartCidForScroll by rememberUpdatedState(partCid)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            runtime.isPagerDragging = scrolling
            if (scrolling && latestPartCidForScroll == 0L) {
                latestVideo?.let { video ->
                    val player = controller.player
                    rememberVideoProgress(
                        video.id,
                        player.currentPosition,
                        player.duration.takeIf { it > 0L } ?: 0L
                    )
                }
            }
        }
    }

    // 观看进度：每 10s 保存本地续播位置，并向官方历史接口上报进度；
    // 切条 / 离开当前视频时补报一次，保证「历史记录」与官方历史保持同步（不再维护本地观看记录列表）
    LaunchedEffect(currentVideo?.id) {
        val video = currentVideo ?: return@LaunchedEffect
        try {
            while (true) {
                kotlinx.coroutines.delay(10_000L)
                val positionMs = controller.player.currentPosition
                if (positionMs <= 0L) continue
                if (settings.rememberProgress && video.bvid.isNotEmpty()) {
                    settings.saveProgress(video.bvid, positionMs)
                }
                try { activeRepository.reportHistory(video, positionMs / 1000L) } catch (_: Exception) { }
            }
        } finally {
            val positionMs = controller.player.currentPosition
            if (positionMs > 0L) {
                if (settings.rememberProgress && video.bvid.isNotEmpty()) {
                    settings.saveProgress(video.bvid, positionMs)
                }
                withContext(NonCancellable) {
                    try { activeRepository.reportHistory(video, positionMs / 1000L) } catch (_: Exception) { }
                }
            }
        }
    }

    // 暂停 / 播完时立即同步一次官方历史进度，避免未满 10s 就切走导致历史记录不同步
    LaunchedEffect(currentVideo?.id) {
        val video = currentVideo ?: return@LaunchedEffect
        vm.state.collect { state ->
            if (state is PlayState.Paused) {
                val positionMs = controller.player.currentPosition
                if (positionMs > 0L) {
                    if (settings.rememberProgress && video.bvid.isNotEmpty()) {
                        settings.saveProgress(video.bvid, positionMs)
                    }
                    try { activeRepository.reportHistory(video, positionMs / 1000L) } catch (_: Exception) { }
                }
            }
        }
    }

    LaunchedEffect(playbackSpeed) {
        controller.setSpeed(playbackSpeed)
        if (settings.rememberSpeed) settings.lastSpeed = playbackSpeed
    }

    // 定时关闭：到点后暂停播放并给出提示，不影响视频流本身
    LaunchedEffect(settings.sleepTimerMinutes) {
        val minutes = settings.sleepTimerMinutes
        if (minutes <= 0) return@LaunchedEffect
        kotlinx.coroutines.delay(minutes * 60_000L)
        controller.player.pause()
        notice = "定时关闭已到点，播放已暂停"
    }

    // 只读公开弹幕列表：短防抖避免快滑连划时白发请求，接口异常时静默降级为空
    LaunchedEffect(currentVideo?.id, activeRepository, partCid) {
        val base = currentVideo ?: return@LaunchedEffect
        val video = if (partCid > 0L) base.copy(cid = partCid) else base
        delay(200L)
        danmakuItems = try {
            activeRepository.danmaku(video)
        } catch (e: Exception) {
            emptyList()
        }
    }

    // 当前视频的背景音乐：按视频 / 分 P 从官方 tag 接口获取，切换视频时先清空避免串台
    LaunchedEffect(currentVideo?.id, activeRepository, partCid) {
        currentBgm = null
        val base = currentVideo ?: return@LaunchedEffect
        val video = if (partCid > 0L) base.copy(cid = partCid) else base
        delay(220L)
        currentBgm = try {
            activeRepository.videoBgm(video)
        } catch (e: Exception) {
            null
        }
    }

    // 进入小窗时收起全部覆盖层（抽屉 / 搜索 / 评论 / 弹层等），小窗里只保留视频画面
    LaunchedEffect(pipMode) {
        if (pipMode) {
            showDrawer = false
            showSearch = false
            showLibrary = null
            showComments = false
            showQualityPicker = false
            showQuickActions = false
            favoritePickerVideo = null
            favoritePickerPrefetched = null
            showDanmakuInput = false
            captionExpanded = false
            showAuthorSheet = null
            showAccountSheet = false
        }
    }

    // 系统返回 / 侧滑返回：按层级逐页关闭当前覆盖层，清爽模式下优先退出清爽模式，只有回到主刷流页才退出应用
    BackHandler(
        enabled = !pipMode && (
            showQualityPicker || showComments || captionExpanded || showSearch ||
                showLibrary != null || showDrawer || cleanMode || customFeed != null
            )
    ) {
        when {
            showQualityPicker -> showQualityPicker = false
            showComments -> showComments = false
            captionExpanded -> captionExpanded = false
            showSearch -> showSearch = false
            showLibrary != null -> closeLibraryToDrawer()
            showDrawer -> showDrawer = false
            cleanMode -> cleanMode = false
            customFeed != null -> popFeedSnapshot()
        }
    }

    CompositionLocalProvider(LocalSmoothMode provides smoothMode) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            // 抖音式 letterbox：视频区域外一律纯黑，不再用封面 / 首帧填充全屏
            .background(Color.Black)
            // 记录根容器坐标，画质入口的 boundsInRoot 需换算成容器内的相对偏移
            .onGloballyPositioned {
                val rect = it.boundsInRoot()
                if (rootRect != rect) rootRect = rect
            }
    ) {
        val w = maxWidth
        val h = maxHeight
        // 全屏唯一横向基准：顶栏、右侧栏、左下文案与底部进度条共用。
        // 「左上角按钮左缘 / 文案左缘 / 进度条左顶点」与「右上角按钮右缘 /
        // 右侧栏按钮右缘 / 进度条时间右缘」因此分别落在同一条竖直基线上。
        val sidePadding = w * 0.038f
        // 统一控件基准：左上、右上与右侧四个圆形按钮取原两档直径的中间值
        // ((1 + 0.78) / 2 = 0.89)，比顶栏原尺寸略大、比右侧栏原尺寸略小；
        // 所有控件共用同一套尺寸 / 图标 / 字号 / 间距，圆心落在同一条竖直基线上。
        val rawControlSize: Dp = (w * 0.125f).coerceIn(46.dp, 62.dp)
        val controlSize: Dp = rawControlSize * 0.89f
        val iconSize = controlSize * 0.48f
        val controlGap = (w * 0.024f).coerceIn(6.dp, 12.dp)
        // 底部内容（左下文案 / 右侧栏）统一底边距：删掉手势提示行后一起下移，
        // 补齐胶囊行与进度条之间原先留出的空档，两者仍处在同一水平基准
        val contentBottom = h * 0.078f
        val controlTextSize = (w.value * 0.034f).coerceIn(12f, 16f).sp
        val captionTextStyle = MaterialTheme.typography.bodyMedium.copy(
            fontSize = (w.value * 0.036f).coerceIn(13f, 17f).sp,
            color = BiliFlowTokens.TextPrimary,
            shadow = Shadow(Color.Black.copy(alpha = 0.65f), blurRadius = 4f)
        )
        val authorStyle = captionTextStyle.copy(
            fontSize = (w.value * 0.042f).coerceIn(15f, 19f).sp,
            fontWeight = FontWeight.Bold
        )
        val countStyle = MaterialTheme.typography.labelMedium.copy(
            fontSize = controlTextSize * 0.82f,
            color = BiliFlowTokens.TextPrimary,
            fontWeight = FontWeight.Medium
        )
        val density = LocalDensity.current
        val refractionEdgePx = with(density) { (w * 0.065f).toPx() }
        val refractionStrengthPx = with(density) { (w * 0.032f).toPx() }
        val refractionEffect = if (smoothMode) {
            null
        } else {
            rememberGlassRefractionEffect(
                rects = glassRects,
                edgePx = refractionEdgePx,
                strengthPx = refractionStrengthPx
            )
        }

        // 与全屏页推入共用同一条弹簧曲线，保证页面位移与底层视差同起同止、可中断重定向
        val pushFraction by pushFractionState
        val drawerFraction by drawerFractionState
        val commentFraction by commentFractionState
        val detailFraction by detailFractionState
        // 评论区与视频详情面板互斥，共用同一条视频上挤与控件淡出进度
        val sheetFraction = maxOf(commentFraction, detailFraction)

        // 评论区 / 详情面板未展开时不订阅 videoSize，避免普通刷流切页因视频尺寸变化触发全屏重组
        val activeVideoSize = if (showComments || captionExpanded || sheetFraction > 0.001f) {
            controller.videoSize.collectAsState().value
        } else {
            controller.videoSize.value
        }
        val videoAspect = if (activeVideoSize.width > 0 && activeVideoSize.height > 0) {
            (activeVideoSize.width * activeVideoSize.pixelWidthHeightRatio / activeVideoSize.height)
                .coerceIn(0.3f, 4f)
        } else {
            16f / 9f
        }
        val fitWidth = minOf(w, h * videoAspect)
        val fitHeight = fitWidth / videoAspect
        // 评论区展开排版：面板顶边与视频底边贴合；较高视频由评论面板覆盖视频下方一部分
        val commentLayout = remember(w, h, videoAspect) {
            computeCommentLayout(w.value, h.value, videoAspect)
        }

        val latestGestureConfig by rememberUpdatedState(gestureConfig)
        val latestExecuteBehavior = rememberUpdatedState { behavior: GestureBehavior ->
            when (behavior) {
                GestureBehavior.NONE -> Unit
                GestureBehavior.TOGGLE_PLAY -> vm.onGestureAction(GestureAction.TogglePlay, currentVideo)
                GestureBehavior.SEEK_BACK -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.onGestureAction(GestureAction.SeekBack, currentVideo)
                }
                GestureBehavior.SEEK_FORWARD -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.onGestureAction(GestureAction.SeekForward, currentVideo)
                }
                GestureBehavior.OPEN_COMMENTS -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.onGestureAction(GestureAction.OpenComments, currentVideo)
                }
                GestureBehavior.LIKE -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    toggleLike()
                }
                GestureBehavior.TRIPLE_ACTION -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    performTriple()
                }
                GestureBehavior.TOGGLE_DANMAKU -> {
                    danmakuEnabled = !danmakuEnabled
                    settings.danmakuEnabled = danmakuEnabled
                    if (!cleanMode) notice = if (danmakuEnabled) "弹幕已开启" else "弹幕已关闭"
                }
                GestureBehavior.OPEN_QUICK_ACTIONS -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showQuickActions = true
                }
                GestureBehavior.OPEN_DETAIL -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    openDetailSheet()
                }
                GestureBehavior.TOGGLE_CLEAN_MODE -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val next = !cleanMode
                    cleanMode = next
                    if (next) {
                        showQualityPicker = false
                        gestureHint = null
                    }
                }
                GestureBehavior.SPEED_BOOST -> Unit
            }
        }
        val latestSpeedStart = rememberUpdatedState {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (speedLocked) {
                restoreOnLongPress = true
                speedLocked = false
                speedBeforeLongPress = 1f
                playbackSpeed = 1f
            } else {
                restoreOnLongPress = false
                val current = controller.player.playbackParameters.speed
                speedBeforeLongPress = current
                playbackSpeed = (current * 2f).coerceAtMost(4f)
            }
        }
        val latestSpeedEnd = rememberUpdatedState { locked: Boolean ->
            if (locked) {
                if (restoreOnLongPress) playbackSpeed = 2f
                speedLocked = true
            } else {
                playbackSpeed = speedBeforeLongPress
            }
            restoreOnLongPress = false
        }
        val latestZoomGetter = rememberUpdatedState { zoom }
        val lockThresholdPx = with(density) { (h * 0.055f).toPx() }
        // 播放页统一自定义手势层：使用 remember 缓存稳定 Modifier，避免滚动重组时反复重建 pointerInput
        val gestureModifier = remember(gestureMachine, lockThresholdPx) {
            Modifier.playerGestures(
                machine = gestureMachine,
                gestureConfig = { latestGestureConfig },
                onBehavior = { latestExecuteBehavior.value(it) },
                onLongPressSpeedStart = { latestSpeedStart.value() },
                onLongPressSpeedEnd = { latestSpeedEnd.value(it) },
                onLockProgress = { lockProgress = it },
                onZoom = { value ->
                    zoom = value
                    gestureHint = if (!cleanMode && value > 1.01f) "画面 ${"%.1f".format(value)}x" else null
                },
                currentZoom = { latestZoomGetter.value() },
                lockThresholdPx = lockThresholdPx
            )
        }

        // 底层刷流统一放进可变换容器：全屏页推入 / 抽屉打开时做 iOS 式缩放、视差与压暗；
        // 不再动态切换圆角裁切，避免为整层视频额外创建离屏图层导致转场掉帧
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // 抽屉与个人内容页交接时以抽屉姿态为准，push 视差权重随抽屉展开衰减到 0，
                    // 避免 -0.30w 与 +0.06w 同时反向拉扯底层视频流露出黑色空隙
                    val pushWeight = pushFraction * (1f - drawerFraction)
                    val scale = 1f - 0.055f * drawerFraction - 0.035f * pushWeight
                    scaleX = scale
                    scaleY = scale
                    translationX = size.width * (0.06f * drawerFraction - 0.30f * pushWeight)
                }
        ) {
        // 切换来源时的旧页冻结底图（流畅模式跳过）：只使用抓到的真实视频帧，不再用全屏封面兜底
        if (!smoothMode && showOutgoingBackdrop && outgoingFrame != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .graphicsLayer {
                        val progress = (1f - feedEnter.value).coerceIn(0f, 1f)
                        translationX = -feedDir * progress * size.width * 0.22f
                    }
            ) {
                Image(
                    bitmap = outgoingFrame!!,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val progress = (1f - feedEnter.value).coerceIn(0f, 1f)
                            drawRect(Color.Black.copy(alpha = 0.06f + 0.24f * progress))
                        }
                )
            }
        }

        // 双槽常驻无缝衔接视频舞台（独立 Composable）：
        // - 内部订阅 controller.slots，不触发外层 FeedScreen 重组；
        // - 槽 0 与槽 1 各自按所绑定 pageIndex 精确跟随 Pager 滑动，上下两个视频严丝合缝衔接；
        // - 固定保留同一 graphicsLayer 节点，renderEffect / zoom / sheetLift 均在绘制阶段通过 lambda 读取，
        //   滑动开始与结束全程零重组、零 RenderNode 重建。
        if (!pipMode) {
            DualVideoStage(
                controller = controller,
                pagerState = pagerState,
                zoomProvider = { zoom },
                feedDir = feedDir,
                feedEnter = { feedEnter.value },
                sheetLiftFraction = { commentLayout.videoLiftFraction * maxOf(commentFractionState.value, detailFractionState.value) },
                renderEffectProvider = { if (isVisualEffectsIdle()) refractionEffect else null },
                overlayFreezeVisible = overlayFreeze || overlayFreezeAlpha > 0.001f,
                overlayFreezeAlpha = { overlayFreezeAlpha },
                freezeFrame = currentVideo?.let { lastFrames[it.id] },
                onSlotTexture = { slot, texture -> slotTextures[slot] = texture }
            )
        }

        // 1. 分页层只承载透明手势区、弹幕与交互 UI，绝不放 PlayerView；
        //    每页底色透明，直接透出下方 DualVideoStage 中双槽严丝合缝衔接的两个视频画面；
        //    采用干脆的抖音式临界阻尼高刚度弹簧（stiffness = 950f），消除默认 StiffnessMediumLow 的拖尾感。
        val pagerFlingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
            snapPositionalThreshold = 0.25f,
            snapAnimationSpec = PagerSnapSpring
        )
        VerticalPager(
            state = pagerState,
            key = { index -> feedItems.getOrNull(index)?.id ?: index },
            flingBehavior = pagerFlingBehavior,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                // 推荐 / 关注 / 热门切换：新页带内容从目标方向整页推入覆盖旧页，不淡出、不缩放
                .graphicsLayer {
                    val enter = feedEnter.value
                    translationX = if (enter > 0.001f) feedDir * enter * size.width else 0f
                    alpha = 1f
                }
        ) { page ->
            val currentVideo = feedItems.getOrNull(page)
            val isCurrentPage = page == currentPage
            val isVideoPage = isCurrentPage
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent)
                    .then(
                        if (cleanMode) Modifier else Modifier.background(FeedPageVignetteBrush)
                    )
            ) {
                if (isVideoPage && !pipMode && !cleanMode) {
                    // 弹幕区固定在「视频画面顶边之上」的黑边里，4 行完整高度始终不被压扁；
                    // 评论区 / 详情面板展开时随共享视频画面一起上挤并淡出
                    val laneHeight = (w * 0.062f).coerceIn(22.dp, 28.dp)
                    val zoneGap = 6.dp
                    val zoneHeight = laneHeight * 4
                    val idealCenterOffset = fitHeight * 0.5f + zoneGap + zoneHeight * 0.5f
                    val maxCenterOffset = h * 0.5f - h * 0.16f - zoneHeight * 0.5f
                    val centerOffset = minOf(idealCenterOffset, maxCenterOffset)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (sheetFraction > 0.001f) {
                                    translationY = size.height * commentLayout.videoLiftFraction * sheetFraction
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset(y = -centerOffset)
                                .fillMaxWidth()
                                .height(zoneHeight)
                        ) {
                            DanmakuLayer(
                                items = danmakuItems,
                                positionMs = { controller.player.currentPosition },
                                enabled = danmakuEnabled,
                                lanes = settings.danmakuLines,
                                opacity = settings.danmakuOpacity,
                                blockLevel = settings.danmakuBlockLevel,
                                blockWords = remember(settings.revision) { settings.blockWords() },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = (1f - sheetFraction).coerceIn(0f, 1f) }
                            )
                        }
                    }
                }

                // 手势层置于本页 UI 之下：UI 控件声明在其后，命中时消费点击不误触暂停；清爽模式下依然完整响应全部自定义手势
                Box(modifier = Modifier.fillMaxSize().then(gestureModifier))

                // 4b. 清晰度档位面板：清爽模式下隐藏
                if (!cleanMode && isVideoPage && showQualityPicker && qualityAnchor != Rect.Zero && rootRect != Rect.Zero) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { showQualityPicker = false }
                    )
                    val anchorLeft = with(density) { (qualityAnchor.left - rootRect.left).toDp() }
                    val anchorTop = with(density) { (qualityAnchor.top - rootRect.top).toDp() }
                    // 外层 Box 底边固定在「入口顶边 - 6dp」，内容高度自适应向上生长，
                    // 因此无需预先测量面板高度即可稳定贴在入口正上方。
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .zIndex(1f)
                            .padding(start = anchorLeft, bottom = h - anchorTop + 6.dp)
                    ) {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
                            opaque = true,
                            contentPadding = 6.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(w * 0.36f)
                                    .clip(RoundedCornerShape(BiliFlowTokens.CornerMedium * 0.7f))
                                    .background(BiliFlowTokens.Background.copy(alpha = 0.97f))
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "清晰度",
                                    color = BiliFlowTokens.TextMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
                                )
                                if (qualityOptions.isEmpty()) {
                                    Text(
                                        text = "当前视频暂无可选档位",
                                        color = BiliFlowTokens.TextPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                    )
                                }
                                qualityOptions.forEach { option ->
                                    val selected = option.available && option.qn == currentQn
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(BiliFlowTokens.Capsule))
                                            .then(
                                                if (option.available) {
                                                    Modifier.clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null
                                                    ) { switchQuality(option.qn) }
                                                } else Modifier
                                            )
                                            .background(
                                                if (selected) BiliFlowTokens.BiliPink.copy(alpha = 0.30f)
                                                else Color.Transparent
                                            )
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = if (option.available) option.label else "${option.shortLabel} · 需登录",
                                            color = when {
                                                !option.available -> BiliFlowTokens.TextMuted
                                                selected -> BiliFlowTokens.BiliPink
                                                else -> BiliFlowTokens.TextPrimary
                                            },
                                            // 不可用档位带上「需登录」后缀，略收字号保持单行，
                                            // 避免面板被换行撑高、多遮挡一块画面
                                            fontSize = if (option.available) 12.sp else 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!cleanMode && currentVideo != null) {
                    val liked = likedIds.contains(currentVideo.id)
                    // 四个按钮统一「圆形玻璃 + 计数占位」的组结构，组间等距；
                    // 计数占位把点赞/评论底下的数字也算进间距基准，四个圆心因此严格等距
                    // 组间距取上一版（约 10dp）与当前版（约 21dp）之间的中间值，约 16dp
                    val actionGap = (h * 0.020f).coerceIn(12.dp, 20.dp)
                    val countGap = controlGap * 0.5f
                    val countSlotHeight = (h * 0.020f).coerceIn(14.dp, 20.dp)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            // 层级高于展开简介的深色承托底，保证三连蓄力浮层不被遮住
                            .zIndex(1f)
                            .graphicsLayer { alpha = 1f - sheetFraction }
                            .navigationBarsPadding()
                            .padding(end = sidePadding, bottom = contentBottom)
                            // 列宽固定为统一按钮直径：四个圆心与右上角搜索按钮圆心、
                            // 右边缘与进度条时间右缘都落在同一条竖直基线上
                            .width(controlSize),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(actionGap)
                    ) {
                        // 头像（计数位留空，保持组高一致）
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                LiquidGlassSurface(
                                    shape = CircleShape,
                                    castShadow = false,
                                    // 打开作者半屏页，同时消费点击避免穿透到手势层误触发暂停
                                    onClick = {
                                        showAuthorSheet = AuthorTarget(
                                            mid = currentVideo?.authorMid ?: 0L,
                                            name = currentVideo?.author.orEmpty(),
                                            avatar = currentVideo?.authorAvatar.orEmpty()
                                        )
                                    },
                                    onBounds = if (smoothMode) null else ({ rect -> if (isCurrentPage) updateGlassRect(1, rect) }),
                                modifier = Modifier.size(controlSize)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    // 头像加载中 / 失败 / 离线示例无头像时露出作者首字兜底
                                    Text(
                                        text = currentVideo?.author?.take(1) ?: "B",
                                        color = BiliFlowTokens.TextPrimary,
                                        fontSize = (controlSize.value * 0.42f).sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    val avatar = currentVideo?.authorAvatar.orEmpty()
                                    if (avatar.isNotBlank()) {
                                        val avatarRequest = remember(avatar, context) {
                                            ImageRequest.Builder(context)
                                                .data(avatar)
                                                .size(Size(128, 128))
                                                .build()
                                        }
                                        AsyncImage(
                                            model = avatarRequest,
                                            contentDescription = "作者头像",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(controlSize * 0.86f)
                                                .clip(CircleShape)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(countGap))
                            Spacer(Modifier.height(countSlotHeight))
                        }
                        // 点赞（B 站官方大拇指）：单击点赞 / 取消，长按约 0.7s 蓄力一键三连
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(modifier = Modifier.size(controlSize), contentAlignment = Alignment.Center) {
                                LiquidGlassSurface(
                                    shape = CircleShape,
                                    castShadow = false,
                                    onClick = { toggleLike() },
                                    onLongPress = { startTripleCharge() },
                                    highlighted = liked || tripleCharging,
                                    onBounds = if (smoothMode) null else ({ rect -> if (isCurrentPage) updateGlassRect(2, rect) }),
                                    modifier = Modifier.size(controlSize)
                                ) {
                                    Icon(
                                        imageVector = if (liked || tripleCharge >= 0.12f) AppIcons.ThumbUpFilled else AppIcons.ThumbUpOutline,
                                        contentDescription = "点赞，长按一键三连",
                                        tint = if (liked || tripleCharging) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                                        modifier = Modifier.size(iconSize)
                                    )
                                }
                                if (tripleCharging) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawArc(
                                            color = BiliFlowTokens.BiliPink,
                                            startAngle = -90f,
                                            sweepAngle = 360f * tripleCharge.coerceIn(0f, 1f),
                                            useCenter = false,
                                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                    }
                                    // 三连蓄力浮层：点赞 / 投币 / 收藏依次点亮
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .offset(x = -controlSize * 1.05f, y = -controlSize * 0.62f)
                                            .requiredWidth(92.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(BiliFlowTokens.Surface.copy(alpha = 0.92f))
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            AppIcons.ThumbUpFilled to 0.12f,
                                            AppIcons.Coin to 0.42f,
                                            AppIcons.StarFilled to 0.72f
                                        ).forEach { (icon, threshold) ->
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (tripleCharge >= threshold) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(countGap))
                            Box(modifier = Modifier.height(countSlotHeight), contentAlignment = Alignment.Center) {
                                // 优先读独立计数覆盖表，避免回填统计时替换 feedItems 导致滑页卡顿
                                val shownLikes = videoCountsOverride[currentVideo.id]?.likeCount ?: currentVideo.likeCount
                                Text(
                                    text = formatCount(shownLikes),
                                    style = countStyle
                                )
                            }
                        }
                        // 评论
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LiquidGlassSurface(
                                shape = CircleShape,
                                castShadow = false,
                                onClick = { openComments() },
                                onBounds = if (smoothMode) null else ({ rect -> if (isCurrentPage) updateGlassRect(3, rect) }),
                                modifier = Modifier.size(controlSize)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Comment,
                                    contentDescription = "评论",
                                    tint = BiliFlowTokens.TextPrimary,
                                    modifier = Modifier.size(iconSize)
                                )
                            }
                            Spacer(Modifier.height(countGap))
                            Box(modifier = Modifier.height(countSlotHeight), contentAlignment = Alignment.Center) {
                                val shownComments = videoCountsOverride[currentVideo.id]?.commentCount ?: currentVideo.commentCount
                                Text(
                                    text = formatCount(shownComments),
                                    style = countStyle
                                )
                            }
                        }
                        // 收藏（B 站官方五角星）：单击默认收藏夹一键收藏 / 取消，长按手动多选收藏夹
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val faved = favedIds.contains(currentVideo.id)
                            LiquidGlassSurface(
                                shape = CircleShape,
                                castShadow = false,
                                onClick = { toggleDefaultFavorite(currentVideo) },
                                onLongPress = { openFavoriteFolderPicker(currentVideo) },
                                highlighted = faved,
                                onBounds = if (smoothMode) null else ({ rect -> if (isCurrentPage) updateGlassRect(4, rect) }),
                                modifier = Modifier.size(controlSize)
                            ) {
                                Icon(
                                    imageVector = if (faved) AppIcons.StarFilled else AppIcons.StarOutline,
                                    contentDescription = if (faved) "已收藏，长按选择收藏夹" else "收藏到默认收藏夹，长按选择收藏夹",
                                    tint = if (faved) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                                    modifier = Modifier.size(iconSize)
                                )
                            }
                            Spacer(Modifier.height(countGap))
                            Box(modifier = Modifier.height(countSlotHeight), contentAlignment = Alignment.Center) {
                                val shownFavs = videoCountsOverride[currentVideo.id]?.favoriteCount ?: currentVideo.favoriteCount
                                Text(
                                    text = if (shownFavs > 0) formatCount(shownFavs) else "收藏",
                                    style = countStyle
                                )
                            }
                        }
                    }

                    // 6. 左下作者与文案（抖音式直接压在画面上；点标题 / 简介唤出底部视频详情面板）
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .graphicsLayer { alpha = 1f - sheetFraction }
                            .navigationBarsPadding()
                            .padding(
                                start = sidePadding,
                                bottom = contentBottom,
                                end = sidePadding + controlSize + controlGap
                            )
                    ) {
                        Text(text = "@${currentVideo.author}", style = authorStyle)
                        Spacer(Modifier.height(h * 0.006f))
                        val meta = captionMeta[currentVideo.id]
                        // B 站有大量视频把简介填成 "-" / "。" 等纯占位符，这类视为无简介
                        val desc = meta?.desc.orEmpty().trim()
                            .takeIf { raw -> raw.any { ch -> ch.isLetterOrDigit() } }.orEmpty()
                        val onlineText = onlineCounts[currentVideo.id]
                        val infoLine = listOfNotNull(
                            meta?.pubdate?.takeIf { it > 0L }?.let { formatPublishDate(it) },
                            onlineText?.let { "${it}人正在看" }
                        ).joinToString(" · ")
                        Text(
                            text = currentVideo.title,
                            style = captionTextStyle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { openDetailSheet() }
                        )
                        // 官方视频信息行：发布时间 · 多少人正在看（每 30 秒刷新）
                        if (infoLine.isNotEmpty()) {
                            Spacer(Modifier.height(h * 0.004f))
                            Text(
                                text = infoLine,
                                // Apple 光学字号：辅助信息不低于 11sp，保证小屏可读性
                                style = countStyle.copy(fontSize = 11.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // 详细简介默认折叠 2 行；点「展开」/ 简介 / 标题唤出底部视频详情面板
                        if (desc.isNotEmpty()) {
                            Spacer(Modifier.height(h * 0.003f))
                            Text(
                                text = desc,
                                style = countStyle.copy(fontSize = 11.sp, lineHeight = 16.sp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { openDetailSheet() }
                            )
                            Text(
                                text = "展开",
                                color = BiliFlowTokens.BiliPink,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { openDetailSheet() }
                            )
                        }
                        Spacer(Modifier.height(h * 0.005f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = BiliFlowTokens.TextPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text(
                                // 音频信息按当前视频从官方 tag 接口获取；无 BGM 时回退为视频原声
                                text = (if (isCurrentPage) currentBgm else null)?.let { "BGM · $it" }
                                    ?: currentVideo.author.takeIf { it.isNotBlank() }?.let { "原声 · @$it" }
                                    ?: "原声",
                                style = countStyle.copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 3f)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // 手势提示文案已移除，留白由下方胶囊行与进度条上移补齐
                        Spacer(Modifier.height(h * 0.008f))
                        // 弹幕开关与画质调节独立成行：两个等高同款胶囊，间距沿用统一基准
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(controlGap)
                        ) {
                            LiquidGlassSurface(
                                shape = RoundedCornerShape(BiliFlowTokens.Capsule),
                                castShadow = false,
                                onClick = {
                                    danmakuEnabled = !danmakuEnabled
                                    settings.danmakuEnabled = danmakuEnabled
                                },
                                highlighted = danmakuEnabled
                            ) {
                                Text(
                                    text = if (danmakuEnabled) "弹幕 开" else "弹幕 关",
                                    color = if (danmakuEnabled) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            // 画质调节入口：仅在 Pager 静止时采集锚点，杜绝滑动期间每帧改写 qualityAnchor 触发高频状态写入
                            LiquidGlassSurface(
                                shape = RoundedCornerShape(BiliFlowTokens.Capsule),
                                castShadow = false,
                                onClick = { showQualityPicker = !showQualityPicker },
                                highlighted = isCurrentPage && showQualityPicker,
                                onBounds = { rect ->
                                    if (isCurrentPage && !pagerState.isScrollInProgress &&
                                        (abs(qualityAnchor.left - rect.left) > 1f ||
                                            abs(qualityAnchor.top - rect.top) > 1f)
                                    ) {
                                        qualityAnchor = rect
                                    }
                                }
                            ) {
                                Text(
                                    text = "画质 ${
                                        if (isCurrentPage) {
                                            qualityOptions.find { it.qn == currentQn && it.available }?.shortLabel ?: "自动"
                                        } else {
                                            "自动"
                                        }
                                    }",
                                    color = if (isCurrentPage && showQualityPicker) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            // 多 P 视频显示选集入口（仅当前页展示，避免相邻页串显）
                            if (isCurrentPage && pageParts.size > 1) {
                                val partIndex = (if (partCid > 0L) pageParts.indexOfFirst { it.cid == partCid } else 0)
                                    .coerceAtLeast(0) + 1
                                LiquidGlassSurface(
                                    shape = RoundedCornerShape(BiliFlowTokens.Capsule),
                                    castShadow = false,
                                    onClick = { openDetailSheet() },
                                    highlighted = partCid > 0L || captionExpanded
                                ) {
                                    Text(
                                        text = "选集 $partIndex/${pageParts.size}",
                                        color = if (partCid > 0L || captionExpanded) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                }

                if (isCurrentPage) {
                    // 7. 播放状态提示抽成独立 Composable 局部订阅 vm.state，状态变化不再重组整个 FeedScreen
                    PlayStateOverlay(
                        stateFlow = vm.state,
                        cleanMode = cleanMode,
                        screenWidth = w,
                        sheetFraction = sheetFraction,
                        onTogglePlay = { controller.togglePlay() },
                        onRetry = { switchQuality(qualityQn) },
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // 10. 底部 B 站风格进度条：局部订阅进度避免触发外层重组；传入 pagerState 在滑动期间关闭系统手势排除区避免 Binder IPC 掉帧
                if (!cleanMode) {
                    LiveVideoProgressBar(
                        progressFlow = controller.progress,
                        active = isVideoPage,
                        onSeek = { controller.seekTo(it) },
                        boosted = isVideoPage && playbackSpeed != 1f,
                        horizontalPadding = sidePadding,
                        pagerState = pagerState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .graphicsLayer { alpha = 1f - sheetFraction }
                            .navigationBarsPadding()
                            .padding(bottom = h * 0.030f)
                    )
                }
            }
        }

        // 空列表（如账号历史 / 稍后再看为空）时给出明确提示，避免整屏纯黑无反馈
        if (!cleanMode && feedItems.isEmpty() && !isLoading) {
            Text(
                text = if (customFeed != null) "${customFeed!!.label}：暂无内容" else "暂时没有可刷的内容",
                color = BiliFlowTokens.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (!cleanMode && feedItems.isEmpty() && isLoading && !feedSwitching) {
            LoadingDots(modifier = Modifier.align(Alignment.Center), dotSize = 8.dp)
        }

        // 4. 顶部 Bar（左菜单 / 中来源切换 / 右搜索）：清爽模式下完全隐藏
        if (!cleanMode) {
        val optionHeight = controlSize
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = 1f - sheetFraction }
                .statusBarsPadding()
                .padding(horizontal = sidePadding, vertical = h * 0.012f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(controlGap)
        ) {
            LiquidGlassSurface(
                shape = CircleShape,
                onClick = { if (customFeed != null) popFeedSnapshot() else showDrawer = true },
                modifier = Modifier.size(controlSize)
            ) {
                Icon(
                    imageVector = if (customFeed != null) Icons.AutoMirrored.Filled.ArrowBack else AppIcons.Menu,
                    contentDescription = if (customFeed != null) "返回" else "菜单",
                    tint = BiliFlowTokens.TextPrimary,
                    modifier = Modifier.size(iconSize)
                )
            }
            if (customFeed != null) {
                Box(
                    modifier = Modifier.weight(1f).height(optionHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = customFeed!!.label,
                        color = BiliFlowTokens.TextPrimary,
                        fontSize = controlTextSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else Box(
                modifier = Modifier.weight(1f).height(optionHeight),
                contentAlignment = Alignment.Center
            ) {
                // 抖音式来源标签：等宽标签 + 收窄的中性玻璃胶囊，只做单一水平位移的弹簧滑动。
                // 选中态不改字重（全部 Bold，仅文字颜色过渡），标签宽度恒定，
                // 避免因选中后字体变粗导致标签重新测量、胶囊目标位置滞后而错位或抖动。
                val tabs = FeedSource.entries
                val selectedIndex = tabs.indexOf(pillSource).coerceIn(0, tabs.size - 1)
                // 胶囊只比文字略宽，选项间距收紧，整体在顶栏中间居中
                val tabsMaxWidth = w - sidePadding * 2f - controlSize * 2f - controlGap * 2f
                val tabWidth = (tabsMaxWidth / tabs.size * 0.72f).coerceIn(56.dp, 72.dp)
                val tabGap = 8.dp
                val tabStride = tabWidth + tabGap
                val tabStridePx = with(density) { tabStride.toPx() }
                val pillLeft = remember { Animatable(selectedIndex * tabStridePx) }
                var pillPlaced by remember { mutableStateOf(false) }
                LaunchedEffect(selectedIndex, tabStridePx, smoothMode) {
                    val target = selectedIndex * tabStridePx
                    if (!pillPlaced) {
                        // 首次布局 / 从临时刷流切回时直接就位，不播放滑入动画
                        pillLeft.snapTo(target)
                        pillPlaced = true
                    } else {
                        pillLeft.animateTo(
                            target,
                            if (smoothMode) IosMotion.BasicFloatTween else IosMotion.TabSpring
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(tabWidth * tabs.size + tabGap * (tabs.size - 1))
                        .height(optionHeight)
                ) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(BiliFlowTokens.Capsule),
                        // 与其他圆形按钮使用同一套透亮玻璃，不用高亮实白底，避免胶囊发白
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(pillLeft.value.roundToInt(), 0) }
                            .width(tabWidth)
                            .height(optionHeight)
                    ) { }
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(tabGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabs.forEach { option ->
                            val selected = option == pillSource
                            val textColor by animateColorAsState(
                                targetValue = if (selected) BiliFlowTokens.TextPrimary
                                else BiliFlowTokens.TextMuted,
                                animationSpec = tween(200, easing = IosMotion.Standard),
                                label = "tabTextColor"
                            )
                            Box(
                                modifier = Modifier
                                    .width(tabWidth)
                                    .height(optionHeight)
                                    .clip(RoundedCornerShape(BiliFlowTokens.Capsule))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        selectSource(option)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = option.label,
                                    color = textColor,
                                    fontSize = controlTextSize,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            // 右上角还原为搜索按钮：与其它圆形玻璃同尺寸同图标基准，
            // 右边缘与下方右侧栏圆形按钮右边缘处在同一竖直基线。
            // 空点击仅消费事件（沿用中心图标弹跳），避免穿透手势层误暂停；搜索功能不在本期范围。
            LiquidGlassSurface(
                shape = CircleShape,
                onClick = { showSearch = true },
                modifier = Modifier.size(controlSize)
            ) {
                Icon(
                    imageVector = AppIcons.Search,
                    contentDescription = "搜索",
                    tint = BiliFlowTokens.TextPrimary,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
        }


        // 9. 手势状态提示（长按倍速下滑锁定浮层 / 缩放提示，清爽模式下隐藏）
        if (!cleanMode && lockProgress > 0f) {
            val animatedLock by animateFloatAsState(
                targetValue = lockProgress,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "speed lock pill"
            )
            LiquidGlassSurface(
                shape = RoundedCornerShape(BiliFlowTokens.Capsule),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = h * 0.12f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = Color.White.copy(alpha = 0.25f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 2.dp.toPx())
                            )
                            drawArc(
                                color = if (lockProgress >= 1f) Color.White else BiliFlowTokens.BiliPink,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedLock.coerceIn(0f, 1f),
                                useCenter = false,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    Text(
                        text = if (lockProgress >= 1f) {
                            "松手锁定 ${formatSpeed(playbackSpeed)}x"
                        } else {
                            "${formatSpeed(playbackSpeed)}x · 下滑锁定"
                        },
                        color = if (lockProgress >= 1f) Color.White else BiliFlowTokens.BiliPink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else if (!cleanMode) gestureHint?.let { hint ->
            LiquidGlassSurface(
                shape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
                contentPadding = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = h * 0.12f)
            ) {
                Text(
                    text = hint,
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 全屏页推入时底层刷流轻微压暗，形成 iOS 式前后层级
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val pushWeight = pushFraction * (1f - drawerFraction)
                    drawRect(Color.Black.copy(alpha = 0.22f * pushWeight + 0.16f * drawerFraction))
                }
        )
        } // end 底层刷流（可缩放 / 视差容器）

        // 切换板块时不再常驻居中加载动画：只在切到新页面后、该页视频真正处于
        // Loading / Buffering 或首帧未就绪时，由该页自己的 VideoPlaceholder 与 LoadingDots 呈现

        // 8. 数据源状态提示（降级 / 登录 / 风控拦截），数秒后自动消失，点击可立即关闭
        LaunchedEffect(notice) {
            if (notice != null) {
                kotlinx.coroutines.delay(5000)
                notice = null
            }
        }

        // 评论区：仅展开或退场动画期间组合，平时刷流切页 0 重组开销
        if (currentVideo != null && (showComments || commentFraction > 0.001f)) {
            CommentSheet(
                video = currentVideo,
                repository = activeRepository,
                ownMid = credentials.mid(),
                visible = showComments,
                heightFraction = commentLayout.sheetHeightFraction,
                onDismiss = { showComments = false },
                onNotice = { notice = it },
                onCountLoaded = { updateVideoCounts(currentVideo.id, commentCount = it) },
                onOpenLogin = { showAccountSheet = true }
            )
        }

        // 视频详情底部面板：仅展开或退场动画期间组合，平时刷流切页 0 重组开销
        if (currentVideo != null && (captionExpanded || detailFraction > 0.001f)) {
            val detailVideo = currentVideo
            VideoDetailSheet(
                video = detailVideo,
                visible = captionExpanded,
                desc = captionMeta[detailVideo.id]?.desc.orEmpty().trim()
                    .takeIf { raw -> raw.any { ch -> ch.isLetterOrDigit() } }.orEmpty(),
                pubdate = captionMeta[detailVideo.id]?.pubdate ?: 0L,
                viewCount = captionMeta[detailVideo.id]?.viewCount ?: 0,
                onlineText = onlineCounts[detailVideo.id],
                parts = pageParts,
                activeCid = partCid,
                related = relatedCache[detailVideo.id].orEmpty(),
                heightFraction = commentLayout.sheetHeightFraction,
                onDismiss = { captionExpanded = false },
                onSelectPart = { part ->
                    partCid = part.cid
                    captionExpanded = false
                    notice = "已切换到 P${part.page} · ${part.part}"
                },
                onOpenRelated = { item ->
                    openCustomFeed(
                        CustomFeedSpec.Related(detailVideo.bvid, detailVideo.title.take(12)),
                        item.id
                    )
                    captionExpanded = false
                }
            )
        }

        // 11. 账号面板（扫码 / Cookie 导入 / 凭据管理），由顶栏左侧菜单入口唤起
        if (showAccountSheet) {
            AccountSheet(
                onDismiss = { showAccountSheet = false },
                // 沿用抽屉已读取的资料；已登录时不再重复请求 nav，也不会闪出扫码登录页
                initialProfile = profile,
                onAuthChanged = { message ->
                    notice = message
                    accountVersion++
                }
            )
        }

        // 10a. 长按中间 1/3 弹出的抖音式「更多」网格面板
        if (showQuickActions && currentVideo != null) {
            QuickActionPanel(
                title = currentVideo.title,
                bvid = currentVideo.bvid,
                loggedIn = activeRepository.isLoggedIn,
                interaction = interaction,
                playbackSpeed = playbackSpeed,
                cleanMode = cleanMode,
                onDismiss = { showQuickActions = false },
                onNotice = { notice = it },
                onCoin = {
                    val video = currentVideo
                    performInteraction("已投币 1 枚") {
                        activeRepository.coin(video, 1).also {
                            coinedIds = coinedIds + video.id
                            interaction = interaction.copy(coined = true)
                        }
                    }
                },
                onFavorite = { openFavoriteFolderPicker(currentVideo) },
                onCycleSpeed = { cyclePlaybackSpeed() },
                onWatchLater = {
                    performInteraction("已加入稍后再看") { activeRepository.addWatchLater(currentVideo) }
                },
                onShare = {
                    scope.launch { activeRepository.share(currentVideo) }
                },
                onSendDanmaku = { showDanmakuInput = true },
                onToggleCleanMode = {
                    val next = !cleanMode
                    cleanMode = next
                    if (next) {
                        showQualityPicker = false
                        gestureHint = null
                    }
                },
                onNotInterested = {
                    val video = currentVideo
                    dislikedIds = dislikedIds + video.id
                    feedItems = feedItems.filter { it.id != video.id }
                    notice = "已标记为不喜欢"
                },
                onRefreshFeed = {
                    scope.launch {
                        activeRepository.refreshFeed()
                        feedCache.remove(currentFeedKey())
                        loadPage(1, reset = true)
                        notice = "已换一批内容"
                    }
                }
            )
        }

        // 10b. 长按收藏按钮弹出的多选收藏夹面板
        favoritePickerVideo?.let { targetVideo ->
            FavoriteFolderSheet(
                video = targetVideo,
                repository = activeRepository,
                initialFolders = favoritePickerPrefetched,
                onDismiss = {
                    favoritePickerVideo = null
                    favoritePickerPrefetched = null
                },
                onCompleted = { favedAfter, message ->
                    val wasFaved = favedIds.contains(targetVideo.id)
                    favedIds = if (favedAfter) favedIds + targetVideo.id else favedIds - targetVideo.id
                    if (currentVideo?.id == targetVideo.id) {
                        interaction = interaction.copy(faved = favedAfter)
                    }
                    if (wasFaved != favedAfter) {
                        locallyToggledFavs = locallyToggledFavs + targetVideo.id
                        val prevFav = videoCountsOverride[targetVideo.id]?.favoriteCount ?: targetVideo.favoriteCount
                        updateVideoCounts(
                            videoId = targetVideo.id,
                            favoriteCount = (prevFav + if (favedAfter) 1 else -1).coerceAtLeast(0)
                        )
                    }
                    notice = message
                },
                onError = { notice = it }
            )
        }

        // 10a-2. 功能面板「发弹幕」独立输入弹层：不用再打开视频详情页打断刷流
        if (showDanmakuInput && currentVideo != null) {
            val video = currentVideo
            SendDanmakuSheet(
                title = video.title,
                loggedIn = activeRepository.isLoggedIn,
                currentPositionMs = controller.player.currentPosition,
                onDismiss = { showDanmakuInput = false },
                onNotice = { notice = it },
                onSend = { text, progressMs -> activeRepository.sendDanmaku(video, text, progressMs) },
                onOpenLogin = { showAccountSheet = true }
            )
        }

        // 10b. 作者半屏页：资料 / 关注 / TA 的视频，点击投稿进作者刷流
        showAuthorSheet?.let { target ->
            AuthorSheet(
                mid = target.mid,
                fallbackName = target.name,
                fallbackAvatar = target.avatar,
                repository = activeRepository,
                onDismiss = { showAuthorSheet = null },
                onOpenAuthorFeed = { spec, videoId ->
                    openCustomFeed(spec, videoId)
                    showSearch = false
                },
                onNotice = { notice = it }
            )
        }

        // 11a. 全屏搜索页：热搜 / 历史 / 联想 / 分类结果，点结果直接进刷流
        // iOS 式推入：整页从右侧滑入，底层刷流同步向左视差并缩小压暗；返回时反向收回
        AnimatedVisibility(
            visible = showSearch,
            enter = IosMotion.pushEnter(smoothMode),
            exit = IosMotion.pushExit(smoothMode),
            modifier = Modifier.fillMaxSize().zIndex(2f)
        ) {
            SearchScreen(
                repository = activeRepository,
                settings = settings,
                onDismiss = { showSearch = false },
                onOpenSearchFeed = { spec, videoId ->
                    openCustomFeed(spec, videoId)
                    showSearch = false
                },
                // 从搜索结果点作者：保留搜索页在底层，关闭作者面板后回到原搜索结果
                onOpenAuthor = { mid, name ->
                    showAuthorSheet = AuthorTarget(mid, name)
                }
            )
        }

        // 11a-2. 历史 / 稍后再看 / 收藏夹：官方实时同步的有序视频卡片页，
        // 点击卡片再把有序列表带入沉浸式刷流并定位到该条
        LibraryScreen(
            visible = showLibrary != null,
            spec = showLibrary ?: CustomFeedSpec.History,
            repository = activeRepository,
            // 从侧边栏进入：返回时回到侧边栏菜单（与设置 / 关于一致）
            onDismiss = { closeLibraryToDrawer() },
            onOpenVideo = { activeSpec, items, videoId, libPage ->
                openLibraryStream(activeSpec, items, videoId, libPage)
            }
        )

        // 11b. 左侧抽屉：左上菜单唤出，账号卡 / 个人内容入口 / 设置 / 关于
        DrawerSheet(
            visible = showDrawer,
            profile = profile,
            loggedIn = activeRepository.isLoggedIn,
            settings = settings,
            cleanMode = cleanMode,
            onToggleCleanMode = { enabled ->
                cleanMode = enabled
                if (enabled) {
                    showQualityPicker = false
                    gestureHint = null
                }
            },
            onReadCacheSizeBytes = { controller.mediaCacheSizeBytes() },
            onCacheLimitChanged = { mb -> controller.setMaxCacheSizeMb(mb) },
            onClearCache = {
                val remaining = controller.clearMediaCache()
                notice = "已清理媒体缓存"
                remaining
            },
            onDismiss = { showDrawer = false },
            onOpenAccount = {
                showDrawer = false
                showAccountSheet = true
            },
            onSelectCustomFeed = { spec ->
                if (spec.isLibrary) {
                    // 个人内容先进入官方实时同步的有序卡片页，点击某条再进视频流
                    showLibrary = spec
                } else {
                    openCustomFeed(spec)
                }
            },
            onSettingsChanged = {
                autoPlayNext = settings.autoPlayNext
                danmakuEnabled = settings.danmakuEnabled
            }
        )

        // 8. 数据源状态提示（清爽模式下隐藏）
        if (!cleanMode) notice?.let { message ->
            LiquidGlassSurface(
                shape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
                contentPadding = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(5f)
                    .statusBarsPadding()
                    // 评论面板打开时提示条上移到面板上方的视频区域，避免遮住评论标题
                    .padding(top = if (showComments || captionExpanded) h * 0.025f else h * 0.16f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { notice = null }
            ) {
                Text(
                    text = message,
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 12.sp
                )
            }
        }

        // 12. 画中画：小窗只保留视频画面，遮住全部交互 UI（提到所有覆盖层之上）；播放与状态不中断
        if (pipMode) {
            Box(modifier = Modifier.fillMaxSize().zIndex(10f).background(Color.Black)) {
                VideoPlayer(player = controller.player, modifier = Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { }
                )
            }
        }
    }
    }
}

/** 作者半屏页的目标 UP 主。 */
private data class AuthorTarget(val mid: Long, val name: String, val avatar: String = "")

/** 刷流导航键：正式来源 Tab 或临时刷流（搜索 / 作者 / 历史 / 稍后再看 / 收藏夹 / 相关）。 */
private sealed interface FeedKey {
    data class Source(val source: FeedSource) : FeedKey
    data class Custom(val spec: CustomFeedSpec) : FeedKey
}

/** 返回上层刷流时恢复的现场，保证「从哪里来就回哪里去」。 */
private data class FeedSnapshot(
    val key: FeedKey,
    val items: List<VideoItem>,
    val loadedPage: Int,
    val scrollIndex: Int
)

/** 本次会话内某条视频的播放现场：再次滑回 / 切回来源时直接复用地址、画质与精确进度，不重新加载。 */
private data class PlaybackMemory(
    val streams: PlayStreams? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val qualityQn: Int = 0,
    val currentQn: Int = 0
)

/** 倍速档位文字：去掉尾部的 0 与小数点（1f → "1"，0.75f → "0.75"，1.25f → "1.25"）。 */
private fun formatSpeed(speed: Float): String =
    "%.2f".format(speed).trimEnd('0').trimEnd('.').ifEmpty { "1" }

/** 抖音式倍速档位。 */
private val SpeedOptions = listOf(0.75f, 1f, 1.25f, 1.5f, 2f, 3f)

internal fun formatCount(count: Int): String = when {
    count >= 10000 -> "%.1f万".format(count / 10000.0)
    else -> count.toString()
}

/** 视频公开计数覆写（回填 view 统计与本地乐观更新共用）。 */
private data class VideoCounts(
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val favoriteCount: Int = 0
)

/** 当前视频的官方文案元信息（简介 / 发布时间 / 播放量）。 */
private data class VideoCaptionMeta(
    val desc: String = "",
    val pubdate: Long = 0L,
    val viewCount: Int = 0
)

/** 自动连播决策结果（纯 Kotlin，便于单测验证分 P / 收藏夹翻页边界 / 末尾停止逻辑）。 */
internal sealed interface AutoAdvanceAction {
    data class NextPart(val part: PagePart) : AutoAdvanceAction
    data class ScrollToPage(val pageIndex: Int) : AutoAdvanceAction
    data object NeedLoadMore : AutoAdvanceAction
    data object None : AutoAdvanceAction
}

internal fun resolveAutoAdvanceAction(
    endedPage: Int,
    itemCount: Int,
    parts: List<PagePart>,
    currentPartCid: Long,
    hasMorePages: Boolean
): AutoAdvanceAction {
    val partIndex = if (currentPartCid > 0L) parts.indexOfFirst { it.cid == currentPartCid } else 0
    if (parts.size > 1 && partIndex in 0 until parts.size - 1) {
        return AutoAdvanceAction.NextPart(parts[partIndex + 1])
    }
    val nextPage = endedPage + 1
    return when {
        nextPage < itemCount -> AutoAdvanceAction.ScrollToPage(nextPage)
        hasMorePages -> AutoAdvanceAction.NeedLoadMore
        else -> AutoAdvanceAction.None
    }
}

/** 抖音式干脆切页弹簧（临界阻尼 + 高刚度）：约 180-220ms 精准落位到 0px，无拖尾慢爬感。 */
private val PagerSnapSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 950f
)

/** 离散滑动状态快照（不订阅每帧变化的 offsetFraction，每次滑动仅触发 ~3 次）。 */
private data class PagerMotionSnapshot(
    val scrolling: Boolean,
    val dragged: Boolean,
    val settled: Int,
    val target: Int
)

/** 非 UI 渲染用的运行期状态容器：读写完全不触发 Compose 重组。 */
private class FeedRuntimeState {
    var loadedPlaybackKey: String = ""
    var isPagerDragging: Boolean = false
    var hasMorePages: Boolean = true
}

/** 刷流页上下暗角渐变：静态复用，避免每次页面重组重复分配 Brush。 */
private val FeedPageVignetteBrush = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.42f),
    0.18f to Color.Transparent,
    0.74f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.52f)
)

/**
 * 双槽常驻无缝衔接视频舞台（独立 Composable）：
 * - 内部订阅 [PlayerController.slots]，切页、热备出首帧、视频尺寸变化均不触发外层 FeedScreen 重组；
 * - 两个常驻 PlayerView 始终保持全屏尺寸，由内置 AspectRatioFrameLayout(resize_mode="fit") 按原比例居中适配，
 *   避免每次切视频时先按 16:9 缩放一次、出分辨率后再重新测量缩放一次 TextureView；
 * - 滑动平移、画面缩放、评论区上挤与折射 RenderEffect 全部在 graphicsLayer 绘制阶段通过 lambda 读取，滑动全程零重组。
 */
@Composable
private fun DualVideoStage(
    controller: PlayerController,
    pagerState: PagerState,
    zoomProvider: () -> Float,
    feedDir: Int,
    feedEnter: () -> Float,
    sheetLiftFraction: () -> Float,
    renderEffectProvider: () -> RenderEffect?,
    overlayFreezeVisible: Boolean,
    overlayFreezeAlpha: () -> Float,
    freezeFrame: ImageBitmap?,
    onSlotTexture: (slot: Int, texture: TextureView?) -> Unit
) {
    val snapshot by controller.slots.collectAsState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // 始终保留同一个 graphicsLayer 节点，只切 renderEffect 字段，绝不动态增删 Modifier 导致重建 RenderNode
            .graphicsLayer {
                val effect = renderEffectProvider()
                clip = effect != null
                this.renderEffect = effect
                val enter = feedEnter()
                translationX = if (enter > 0.001f) feedDir * enter * size.width else 0f
            }
    ) {
        for (slotIdx in 0..1) {
            val slotState = snapshot.stateOf(slotIdx)
            val isActive = snapshot.activeSlot == slotIdx

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pageIdx = slotState.pageIndex
                        if (pageIdx < 0) {
                            alpha = 0f
                            translationY = size.height * 2f
                        } else {
                            val offsetPages = (pagerState.currentPage - pageIdx) +
                                pagerState.currentPageOffsetFraction
                            val liftFraction = if (isActive) sheetLiftFraction() else 0f
                            val liftPx = if (liftFraction != 0f) size.height * liftFraction else 0f
                            translationY = -offsetPages * size.height + liftPx
                            alpha = 1f
                        }
                    }
            ) {
                VideoPlayer(
                    player = controller.playerForSlot(slotIdx),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val z = if (isActive) zoomProvider() else 1f
                            if (z != 1f) {
                                scaleX = z
                                scaleY = z
                            }
                        },
                    onTextureView = { onSlotTexture(slotIdx, it) }
                )
                if (!slotState.firstFrameRendered) {
                    Box(Modifier.fillMaxSize().background(Color.Black))
                }
                if (isActive && overlayFreezeVisible && freezeFrame != null) {
                    Image(
                        bitmap = freezeFrame,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = overlayFreezeAlpha() }
                    )
                }
            }
        }
    }
}

/**
 * 隔离播放状态订阅的中央状态浮层：仅自身响应 Loading / Paused / Error，
 * 避免播放器状态切换触发外层 FeedScreen 与 VerticalPager 重组。
 */
@Composable
private fun PlayStateOverlay(
    stateFlow: StateFlow<PlayState>,
    cleanMode: Boolean,
    screenWidth: Dp,
    sheetFraction: Float,
    onTogglePlay: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playState by stateFlow.collectAsState()
    when (playState) {
        PlayState.Paused -> if (!cleanMode) {
            val playButtonSize = (screenWidth * 0.14f).coerceIn(48.dp, 62.dp)
            LiquidGlassSurface(
                shape = CircleShape,
                onClick = onTogglePlay,
                modifier = modifier
                    .graphicsLayer { alpha = 1f - sheetFraction }
                    .size(playButtonSize)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "播放",
                    tint = BiliFlowTokens.TextPrimary,
                    modifier = Modifier.size(playButtonSize * 0.60f)
                )
            }
        }
        PlayState.Loading -> if (!cleanMode) {
            LiquidGlassSurface(
                shape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
                modifier = modifier.graphicsLayer { alpha = 1f - sheetFraction }
            ) {
                LoadingDots(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp))
            }
        }
        is PlayState.Error -> Text(
            text = "播放失败：${(playState as PlayState.Error).msg}（点击重试）",
            color = MaterialTheme.colorScheme.error,
            fontSize = 12.sp,
            modifier = modifier
                .graphicsLayer { alpha = 1f - sheetFraction }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onRetry() }
        )
        else -> Unit
    }
}

/** 官方风格发布时间：同年显示 MM-dd，跨年显示 yyyy-MM-dd。 */
internal fun formatPublishDate(epochSec: Long): String {
    val date = java.util.Date(epochSec * 1000L)
    val now = java.util.Calendar.getInstance()
    val cal = java.util.Calendar.getInstance().apply { time = date }
    val pattern = if (cal.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR))
        "MM-dd" else "yyyy-MM-dd"
    return java.text.SimpleDateFormat(pattern, java.util.Locale.CHINA).format(date)
}
