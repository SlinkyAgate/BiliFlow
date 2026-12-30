package io.github.roc9579.biliflow.ui.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.ui.components.AppIcons
import io.github.roc9579.biliflow.ui.components.LocalSmoothMode
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosMotion
import io.github.roc9579.biliflow.ui.theme.IosSheetShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Emojis = listOf(
    "😀", "😂", "😍", "🥰", "😭", "😡", "👍", "❤️", "🔥", "🎉",
    "🤔", "😅", "🥺", "👏", "🙏", "[doge]", "[笑哭]", "[打call]"
)

/** 评论区面板高度比例范围：默认贴合视频底边，高视频时保留最小高度并由面板覆盖画面下方。 */
internal const val CommentSheetMinHeightFraction = 0.52f
internal const val CommentSheetMaxHeightFraction = 0.70f

/** 评论区展开后的排版结果：面板占屏高比例 + 视频中心相对屏幕中心的位移比例（负值向上）。 */
internal data class CommentLayout(
    val sheetHeightFraction: Float,
    val videoLiftFraction: Float
)

/**
 * 抖音式评论展开排版：
 * - 面板顶边尽量与视频底边贴合（视频底边 = 面板顶边）；
 * - 高视频（如竖屏）放不进上方区域时不再把视频缩得很小，而是让视频保持原尺寸上移，
 *   由不透明评论面板覆盖视频下方一部分；
 * - 面板高度限制在 [minSheetFraction, maxSheetFraction] 之间，横屏视频不会把评论压得过矮。
 */
internal fun computeCommentLayout(
    screenWidth: Float,
    screenHeight: Float,
    videoAspect: Float,
    topInsetFraction: Float = 0.05f,
    minSheetFraction: Float = CommentSheetMinHeightFraction,
    maxSheetFraction: Float = CommentSheetMaxHeightFraction
): CommentLayout {
    if (screenWidth <= 0f || screenHeight <= 0f) return CommentLayout(minSheetFraction, 0f)
    val aspect = videoAspect.coerceIn(0.3f, 4f)
    val fitWidth = minOf(screenWidth, screenHeight * aspect)
    val fitHeight = fitWidth / aspect
    val topInset = screenHeight * topInsetFraction
    val sheetHeight = (screenHeight - topInset - fitHeight)
        .coerceIn(screenHeight * minSheetFraction, screenHeight * maxSheetFraction)
    val sheetTop = screenHeight - sheetHeight
    // 视频放得下时底边贴着面板顶边；放不下时顶边停在安全区内，下方由评论区覆盖
    val videoTop = if (fitHeight <= sheetTop - topInset) sheetTop - fitHeight else topInset
    val lift = videoTop + fitHeight * 0.5f - screenHeight * 0.5f
    return CommentLayout(
        sheetHeightFraction = sheetHeight / screenHeight,
        videoLiftFraction = lift / screenHeight
    )
}

/** 抖音式评论区配色：暖粉调近黑底、柔白正文、粉灰辅助信息，强调色统一为浅粉。 */
private val CommentBackground = Color(0xFF18131B)
private val CommentText = Color(0xFFF8F3F7)
private val CommentMuted = Color(0xFFAD9DA9)
private val CommentDivider = Color.White.copy(alpha = 0.07f)

/**
 * 抖音式评论面板：
 * - 面板顶边与视频底边贴合（由 [computeCommentLayout] 计算高度比例），高视频允许覆盖画面下方；
 *   带 spring 上滑 + 遮罩淡入，支持手柄 / 顶部栏 / 列表滑到第一条后继续下拉关闭
 * - 顶部居中「X 条评论」+ 左侧最热 / 最新切换 + 右侧关闭
 * - 主楼展示头像 / 昵称 / 正文 / 时间 / 回复 / 点赞（点赞带弹跳），3 条楼中楼预览，
 *   「展开 N 条回复」按页加载更多；回复任意一条自动定位正确的 root / parent
 * - 长按评论复制内容并触感反馈；自己的评论支持删除；评论总数变化实时回传刷流页
 * - 底部固定输入条：回复目标提示、表情面板、发送按钮，支持键盘 Send 快捷发送
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun CommentSheet(
    video: VideoItem,
    repository: FeedRepository,
    ownMid: Long = 0L,
    visible: Boolean,
    heightFraction: Float = CommentSheetMinHeightFraction,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit,
    onCountLoaded: (Int) -> Unit,
    onOpenLogin: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current

    var sort by remember(video.id) { mutableStateOf("2") }
    var loadedSort by remember(video.id) { mutableStateOf("") }
    var page by remember(video.id) { mutableIntStateOf(1) }
    var comments by remember(video.id) { mutableStateOf(emptyList<CommentItem>()) }
    var totalCount by remember(video.id) { mutableStateOf<Int?>(null) }
    var hasMore by remember(video.id) { mutableStateOf(false) }
    var loading by remember(video.id) { mutableStateOf(true) }
    var loadingMore by remember(video.id) { mutableStateOf(false) }
    var error by remember(video.id) { mutableStateOf<String?>(null) }
    var moreError by remember(video.id) { mutableStateOf<String?>(null) }
    var reloadKey by remember(video.id) { mutableIntStateOf(0) }

    // 楼中楼：展开后的完整回复列表 / 是否还有下一页 / 当前页 / 正在加载的 rootId
    var expandedReplies by remember(video.id) { mutableStateOf(emptyMap<String, List<CommentItem>>()) }
    var replyHasMore by remember(video.id) { mutableStateOf(emptyMap<String, Boolean>()) }
    var replyPages by remember(video.id) { mutableStateOf(emptyMap<String, Int>()) }
    var replyLoadingFor by remember(video.id) { mutableStateOf<String?>(null) }

    var replyTarget by remember(video.id) { mutableStateOf<CommentItem?>(null) }
    var replyRootId by remember(video.id) { mutableStateOf<String?>(null) }
    var draft by remember(video.id) { mutableStateOf("") }
    var showEmoji by remember(video.id) { mutableStateOf(false) }
    var sending by remember(video.id) { mutableStateOf(false) }

    val dragOffset = remember { Animatable(0f) }
    // 未经压缩的原始拖拽量：只在拖拽回调里读写，不参与重组；用于让橡胶边界严格按原始越界量衰减
    val dragRaw = remember { mutableFloatStateOf(0f) }
    val dragThresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    val sheetHeightPx = with(LocalDensity.current) {
        (LocalConfiguration.current.screenHeightDp * heightFraction).dp.toPx().coerceAtLeast(1f)
    }

    fun dismissSheet() {
        focusManager.clearFocus()
        keyboard?.hide()
        onDismiss()
    }

    // 手柄拖拽：向下 1:1 跟手，向上越界走橡胶阻力；松手后按动量投射决定关闭或弹簧回弹
    val dragState = rememberDraggableState { delta ->
        scope.launch {
            val raw = (dragRaw.floatValue + delta).coerceAtMost(sheetHeightPx)
            dragRaw.floatValue = raw
            val next = if (raw >= 0f) raw else -IosMotion.rubberBand(-raw, sheetHeightPx)
            dragOffset.snapTo(next)
        }
    }

    // 每次结算递增：松手兜底逻辑据此判断本次手势是否已由嵌套滚动 / 手柄拖拽结算过
    var settleSeq by remember { mutableIntStateOf(0) }

    fun settleSheetDrag(velocity: Float) {
        settleSeq++
        dragRaw.floatValue = 0f
        scope.launch {
            if (IosMotion.shouldDismiss(dragOffset.value, velocity, dragThresholdPx)) {
                // 惯性落点越过阈值：顺势把面板抛出屏幕再关闭（onDismiss 会让刷流页恢复视频与控制层）
                dragOffset.animateTo(
                    targetValue = sheetHeightPx,
                    animationSpec = tween(180, easing = IosMotion.Accelerate)
                )
                dismissSheet()
            } else {
                // 原地回弹：把松手速度交接给弹簧，从当前位置与速度继续
                dragOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = IosMotion.SheetSpring,
                    initialVelocity = velocity
                )
            }
        }
    }

    fun reportCount(nextTotal: Int) {
        totalCount = nextTotal
        onCountLoaded(nextTotal)
    }

    /**
     * 列表滚到第一条（顶部）后继续下拉：把剩余的手指拖动量交给面板整体位移，
     * 松手后按动量投射关闭或回弹。只响应用户手指输入（UserInput），
     * 惯性 fling 的剩余滚动量不驱动面板——否则快速下滑滚到顶部时，
     * 动量会把面板直接平移到屏幕外（面板消失、onDismiss 未触发、视频停留在评论态）。
     * 只有面板确实被手指拖下（dragRaw > 0）时甩动才会触发关闭结算。
     */
    val sheetNestedScroll = remember(sheetHeightPx, dragThresholdPx, visible) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!visible || source != NestedScrollSource.UserInput) return Offset.Zero
                val raw = dragRaw.floatValue
                if (available.y < 0f && raw > 0f) {
                    val next = (raw + available.y).coerceAtLeast(0f)
                    dragRaw.floatValue = next
                    scope.launch { dragOffset.snapTo(next) }
                    return Offset(0f, next - raw)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!visible || source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f) {
                    val next = (dragRaw.floatValue + available.y).coerceAtMost(sheetHeightPx)
                    dragRaw.floatValue = next
                    scope.launch { dragOffset.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!visible) return Velocity.Zero
                // 仅当面板已被手指拖下时才结算；单纯在列表顶部向下甩动不关闭面板
                if (dragRaw.floatValue > 0f) {
                    settleSheetDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                // 兜底：惯性结束后面板仍有未结算位移时按剩余速度回弹或关闭
                if (visible && dragRaw.floatValue > 0f) {
                    settleSheetDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    // 松手兜底：手指拖动面板后以零速度松手时，列表未产生 fling，onPreFling 不会被调用；
    // 这里检测抬手后若短时间内部件没有结算且面板仍有位移，就主动结算（回弹或关闭）
    val sheetReleaseWatcher = Modifier.pointerInput(visible) {
        if (!visible) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var pressed = true
            while (pressed) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                pressed = event.changes.any { it.pressed }
            }
            val before = settleSeq
            val pendingRaw = dragRaw.floatValue
            if (pendingRaw > 0f) {
                scope.launch {
                    delay(70)
                    if (settleSeq == before && dragRaw.floatValue > 0f) settleSheetDrag(0f)
                }
            }
        }
    }

    fun requireLogin(): Boolean {
        if (repository.isLoggedIn) return true
        onNotice("登录后才能使用该功能")
        onOpenLogin()
        return false
    }

    fun copyComment(comment: CommentItem) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        clipboard.setText(AnnotatedString(comment.content))
        onNotice("已复制评论内容")
    }

    // 每次打开面板刷新第一页；切换排序时清空旧列表
    LaunchedEffect(video.id, sort, visible, reloadKey) {
        if (!visible) return@LaunchedEffect
        if (loadedSort != sort) {
            loadedSort = sort
            comments = emptyList()
            totalCount = null
            page = 1
            hasMore = false
            expandedReplies = emptyMap()
            replyHasMore = emptyMap()
            replyPages = emptyMap()
            moreError = null
            error = null
        }
        loading = true
        error = null
        moreError = null
        try {
            val first = repository.comments(video, 1, sort)
            comments = first.comments
            hasMore = first.hasMore
            page = 1
            reportCount(first.totalCount ?: first.comments.size)
        } catch (e: Exception) {
            val message = e.message ?: "评论加载失败"
            if (comments.isEmpty()) error = message else moreError = message
        } finally {
            loading = false
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            // 重新打开前复位上次拖拽位移，避免面板从屏幕外出现
            dragRaw.floatValue = 0f
            if (dragOffset.value != 0f) dragOffset.snapTo(0f)
        } else {
            showEmoji = false
            replyTarget = null
            replyRootId = null
            focusManager.clearFocus()
            keyboard?.hide()
            // 等退出动画播完再把拖拽位移归零，避免关闭瞬间面板闪回原位
            delay(320)
            dragRaw.floatValue = 0f
            dragOffset.snapTo(0f)
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !hasMore) return
        val nextPage = page + 1
        scope.launch {
            loadingMore = true
            moreError = null
            try {
                val next = repository.comments(video, nextPage, sort)
                comments = (comments + next.comments).distinctBy { it.id }
                page = nextPage
                hasMore = next.hasMore
                next.totalCount?.let { reportCount(it) }
            } catch (e: Exception) {
                moreError = e.message ?: "加载更多评论失败"
            } finally {
                loadingMore = false
            }
        }
    }

    // 列表滑到接近底部自动加载下一页（抖音式无限下拉）
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(shouldLoadMore, hasMore, loadingMore, visible) {
        if (visible && shouldLoadMore && hasMore && !loadingMore) loadMore()
    }

    fun updateCommentEverywhere(id: String, transform: (CommentItem) -> CommentItem) {
        comments = comments.map { c ->
            if (c.id == id) transform(c)
            else c.copy(replies = c.replies.map { r -> if (r.id == id) transform(r) else r })
        }
        expandedReplies = expandedReplies.mapValues { (_, list) ->
            list.map { r -> if (r.id == id) transform(r) else r }
        }
    }

    fun toggleLike(comment: CommentItem) {
        if (!requireLogin()) return
        val nextLiked = !comment.liked
        val prevComments = comments
        val prevExpanded = expandedReplies
        updateCommentEverywhere(comment.id) {
            it.copy(
                liked = nextLiked,
                likeCount = (it.likeCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
            )
        }
        scope.launch {
            try {
                // 官方接口约定：action = 1 点赞、0 取消点赞
                repository.commentAction(video, comment.id, if (nextLiked) 1 else 0)
            } catch (e: Exception) {
                comments = prevComments
                expandedReplies = prevExpanded
                onNotice(e.message ?: "点赞失败")
            }
        }
    }

    fun deleteComment(target: CommentItem, rootId: String?) {
        if (!requireLogin()) return
        val prevComments = comments
        val prevExpanded = expandedReplies
        val prevTotal = totalCount
        if (rootId == null) {
            comments = comments.filter { it.id != target.id }
            val nextTotal = ((totalCount ?: comments.size + 1) - 1).coerceAtLeast(0)
            reportCount(nextTotal)
        } else {
            comments = comments.map { c ->
                when {
                    c.id == target.id -> null
                    c.replies.any { it.id == target.id } ->
                        c.copy(
                            replies = c.replies.filter { it.id != target.id },
                            replyCount = (c.replyCount - 1).coerceAtLeast(0)
                        )
                    c.id == rootId -> c.copy(replyCount = (c.replyCount - 1).coerceAtLeast(0))
                    else -> c
                }
            }.filterNotNull()
            expandedReplies = expandedReplies.mapValues { (_, list) -> list.filter { it.id != target.id } }
            // 楼中楼同样计入视频评论总数，删除后同步回传
            val nextTotal = ((totalCount ?: (comments.size + 1)) - 1).coerceAtLeast(0)
            reportCount(nextTotal)
        }
        scope.launch {
            try {
                repository.deleteComment(video, target.id)
                onNotice("评论已删除")
            } catch (e: Exception) {
                comments = prevComments
                expandedReplies = prevExpanded
                reportCount(prevTotal ?: comments.size)
                onNotice(e.message ?: "删除失败")
            }
        }
    }

    fun loadReplies(root: CommentItem, pageToLoad: Int) {
        if (replyLoadingFor != null) return
        replyLoadingFor = root.id
        scope.launch {
            try {
                val res = repository.commentReplies(video, root.id, pageToLoad)
                val prev = expandedReplies[root.id].orEmpty()
                val merged = if (pageToLoad == 1) res.comments else (prev + res.comments).distinctBy { it.id }
                expandedReplies = expandedReplies + (root.id to merged)
                replyHasMore = replyHasMore + (root.id to res.hasMore)
                replyPages = replyPages + (root.id to pageToLoad)
            } catch (e: Exception) {
                if (pageToLoad == 1 && root.replies.isNotEmpty()) {
                    expandedReplies = expandedReplies + (root.id to root.replies)
                    replyHasMore = replyHasMore + (root.id to false)
                }
                onNotice(e.message ?: "回复加载失败")
            } finally {
                replyLoadingFor = null
            }
        }
    }

    fun toggleReplies(root: CommentItem) {
        if (expandedReplies.containsKey(root.id)) {
            expandedReplies = expandedReplies - root.id
            replyHasMore = replyHasMore - root.id
            replyPages = replyPages - root.id
        } else {
            loadReplies(root, 1)
        }
    }

    fun startReply(target: CommentItem, rootId: String) {
        if (!requireLogin()) return
        replyTarget = target
        replyRootId = rootId
        scope.launch {
            delay(60)
            focusRequester.requestFocus()
        }
    }

    fun clearReply() {
        replyTarget = null
        replyRootId = null
    }

    fun submitComment() {
        val text = draft.trim().take(200)
        if (text.isEmpty() || sending) return
        if (!requireLogin()) return
        val target = replyTarget
        val rootId = replyRootId
        val parentId = target?.id
        sending = true
        draft = ""
        showEmoji = false
        clearReply()
        focusManager.clearFocus()
        keyboard?.hide()
        scope.launch {
            try {
                val added = repository.addComment(video, text, rootId, parentId)
                val inserted = (added ?: CommentItem("local-${System.currentTimeMillis()}", "我", text)).copy(
                    author = "我",
                    timeText = "刚刚",
                    rootId = rootId.orEmpty()
                )
                if (rootId != null) {
                    val rootComment = comments.firstOrNull { it.id == rootId }
                    val current = expandedReplies[rootId] ?: rootComment?.replies.orEmpty()
                    expandedReplies = expandedReplies + (rootId to (current + inserted))
                    replyHasMore = replyHasMore + (rootId to false)
                    comments = comments.map {
                        if (it.id == rootId) it.copy(replyCount = it.replyCount + 1) else it
                    }
                    reportCount((totalCount ?: comments.size) + 1)
                } else {
                    comments = listOf(inserted) + comments
                    val nextTotal = (totalCount ?: comments.size - 1) + 1
                    reportCount(nextTotal)
                    listState.animateScrollToItem(0)
                }
            } catch (e: Exception) {
                draft = text
                replyTarget = target
                replyRootId = rootId
                onNotice(e.message ?: "评论发表失败")
            } finally {
                sending = false
            }
        }
    }

    val headerCount = totalCount ?: comments.size

    Box(modifier = Modifier.fillMaxSize().zIndex(2.5f)) {
        // 遮罩
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(220))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val progress = if (sheetHeightPx > 0f) {
                            (dragOffset.value / sheetHeightPx).coerceIn(0f, 1f)
                        } else 0f
                        // 遮罩随下拉距离实时变淡（在绘制阶段读取状态，不触发重组）；整体更轻以保留上方视频画面
                        drawRect(Color.Black.copy(alpha = 0.30f * (1f - progress)))
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { dismissSheet() }
            )
        }

        // 面板
        val smoothMode = LocalSmoothMode.current
        AnimatedVisibility(
            visible = visible,
            enter = IosMotion.sheetEnter(smoothMode),
            exit = IosMotion.sheetExit(smoothMode),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(heightFraction)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = dragOffset.value }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(IosSheetShape)
                        .background(CommentBackground)
                        // 列表滚动与面板下拉联动：滚到第一条后继续下拉即可拖动并关闭面板
                        .nestedScroll(sheetNestedScroll)
                        // 抬手兜底：零速度松手等未触发 fling 的情况也能及时回弹 / 关闭
                        .then(sheetReleaseWatcher)
                ) {
                    // 下拉手柄（可拖动关闭）
                    val handleDragModifier = Modifier.draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStarted = {
                            dragRaw.floatValue = dragOffset.value
                            scope.launch { dragOffset.stop() }
                        },
                        onDragStopped = { velocity -> settleSheetDrag(velocity) }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .then(handleDragModifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.24f))
                        )
                    }

                    // 顶部栏：排序胶囊 / 居中标题 / 关闭（整栏同样支持下拉关闭）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .then(handleDragModifier)
                            .padding(horizontal = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.07f))
                                .padding(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("2" to "最热", "0" to "最新").forEach { (key, label) ->
                                val selected = sort == key
                                Text(
                                    text = label,
                                    color = if (selected) CommentText else CommentMuted,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            if (sort != key) {
                                                sort = key
                                                scope.launch { listState.scrollToItem(0) }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Text(
                            text = if (headerCount > 0) "${headerCount}条评论" else "评论",
                            color = CommentText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.Center)
                        )

                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { dismissSheet() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "关闭评论",
                                tint = CommentMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // 评论列表 / 加载 / 错误 / 空态
                    when {
                        loading && comments.isEmpty() -> Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = BiliFlowTokens.BiliPink,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text("评论加载中…", color = CommentMuted, fontSize = 12.sp)
                            }
                        }

                        error != null && comments.isEmpty() -> Column(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = error ?: "评论加载失败",
                                color = CommentMuted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White.copy(alpha = 0.09f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        error = null
                                        reloadKey++
                                    }
                                    .padding(horizontal = 18.dp, vertical = 8.dp)
                            ) {
                                Text("重新加载", color = CommentText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }

                        comments.isEmpty() -> Column(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("还没有评论", color = CommentText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            Text("来发第一条评论吧", color = CommentMuted, fontSize = 12.sp)
                        }

                        else -> LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp)
                        ) {
                            items(comments, key = { it.id }) { comment ->
                                val isOwn = (ownMid > 0L && comment.mid == ownMid) || comment.author == "我"
                                val isUp = video.authorMid > 0L && comment.mid == video.authorMid
                                val expanded = expandedReplies[comment.id]
                                val preview = comment.replies
                                val totalReplies = maxOf(comment.replyCount, preview.size, expanded?.size ?: 0)
                                Column {
                                    CommentRow(
                                        comment = comment,
                                        isOwn = isOwn,
                                        isUp = isUp,
                                        onClick = {
                                            if (totalReplies > 0) toggleReplies(comment)
                                        },
                                        onLike = { toggleLike(comment) },
                                        onReply = { startReply(comment, comment.id) },
                                        onDelete = { deleteComment(comment, null) },
                                        onLongPress = { copyComment(comment) }
                                    )

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 62.dp, end = 16.dp)
                                            .animateContentSize(tween(260))
                                    ) {
                                        if (expanded == null) {
                                            preview.take(2).forEach { reply ->
                                                ReplyRow(
                                                    reply = reply,
                                                    isOwn = (ownMid > 0L && reply.mid == ownMid) || reply.author == "我",
                                                    isUp = video.authorMid > 0L && reply.mid == video.authorMid,
                                                    onLike = { toggleLike(reply) },
                                                    onReply = { startReply(reply, comment.id) },
                                                    onDelete = { deleteComment(reply, comment.id) },
                                                    onLongPress = { copyComment(reply) }
                                                )
                                            }
                                            if (totalReplies > 0) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null
                                                        ) { toggleReplies(comment) }
                                                        .padding(vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = if (replyLoadingFor == comment.id) "加载回复中…"
                                                        else "展开 $totalReplies 条回复",
                                                        color = CommentMuted,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                    Spacer(Modifier.width(2.dp))
                                                    Icon(
                                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                                        contentDescription = null,
                                                        tint = CommentMuted,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            expanded.forEach { reply ->
                                                ReplyRow(
                                                    reply = reply,
                                                    isOwn = (ownMid > 0L && reply.mid == ownMid) || reply.author == "我",
                                                    isUp = video.authorMid > 0L && reply.mid == video.authorMid,
                                                    onLike = { toggleLike(reply) },
                                                    onReply = { startReply(reply, comment.id) },
                                                    onDelete = { deleteComment(reply, comment.id) },
                                                    onLongPress = { copyComment(reply) }
                                                )
                                            }
                                            if (expanded.isEmpty()) {
                                                Text(
                                                    "暂无回复",
                                                    color = CommentMuted,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(vertical = 6.dp)
                                                )
                                            }
                                            if (replyHasMore[comment.id] == true) {
                                                Text(
                                                    text = if (replyLoadingFor == comment.id) "加载中…" else "展开更多回复",
                                                    color = CommentMuted,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null
                                                        ) {
                                                            loadReplies(comment, (replyPages[comment.id] ?: 1) + 1)
                                                        }
                                                        .padding(vertical = 8.dp)
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null
                                                    ) {
                                                        expandedReplies = expandedReplies - comment.id
                                                        replyHasMore = replyHasMore - comment.id
                                                        replyPages = replyPages - comment.id
                                                    }
                                                    .padding(vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "收起",
                                                    color = CommentMuted,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Spacer(Modifier.width(2.dp))
                                                Icon(
                                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                                    contentDescription = null,
                                                    tint = CommentMuted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        loadingMore -> CircularProgressIndicator(
                                            color = BiliFlowTokens.BiliPink,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        moreError != null -> Text(
                                            "加载失败，点击重试",
                                            color = CommentMuted,
                                            fontSize = 11.sp,
                                            modifier = Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                moreError = null
                                                loadMore()
                                            }
                                        )
                                        hasMore -> Text("上拉加载更多", color = CommentMuted, fontSize = 11.sp)
                                        else -> Text(
                                            "— 没有更多评论了 —",
                                            color = CommentMuted.copy(alpha = 0.7f),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CommentDivider))

                    // 底部输入区
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CommentBackground)
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        AnimatedVisibility(
                            visible = replyTarget != null,
                            enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 10.dp, top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "回复 @${replyTarget?.author.orEmpty()}",
                                    color = CommentMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { clearReply() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "取消回复",
                                        tint = CommentMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showEmoji,
                            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Emojis.forEach { emoji ->
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) { draft = (draft + emoji).take(200) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(emoji, fontSize = 19.sp)
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it.take(200) },
                                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                                textStyle = TextStyle(color = CommentText, fontSize = 14.sp, lineHeight = 20.sp),
                                cursorBrush = SolidColor(BiliFlowTokens.BiliPink),
                                maxLines = 3,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submitComment() }),
                                decorationBox = { innerTextField ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 42.dp)
                                            .clip(RoundedCornerShape(21.dp))
                                            .background(Color.White.copy(alpha = 0.09f))
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            if (draft.isEmpty()) {
                                                Text(
                                                    text = if (replyTarget != null) "回复 @${replyTarget?.author.orEmpty()}…"
                                                    else "留下你的精彩评论吧",
                                                    color = CommentMuted,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            innerTextField()
                                        }
                                    }
                                }
                            )
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { showEmoji = !showEmoji },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("😊", fontSize = 20.sp)
                            }
                            AnimatedVisibility(
                                visible = draft.isNotBlank(),
                                enter = fadeIn(tween(140)),
                                exit = fadeOut(tween(120))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 4.dp)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(19.dp))
                                        .background(
                                            if (!sending) BiliFlowTokens.BiliPink
                                            else BiliFlowTokens.BiliPink.copy(alpha = 0.55f)
                                        )
                                        .clickable(
                                            enabled = !sending,
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { submitComment() }
                                        .padding(horizontal = 15.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (sending) "发送中" else "发送",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommentRow(
    comment: CommentItem,
    isOwn: Boolean,
    isUp: Boolean,
    onClick: () -> Unit,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onLongPress: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongPress
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        CommentAvatar(name = comment.author, url = comment.authorAvatar, size = 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.author,
                    color = CommentMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isUp) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(BiliFlowTokens.BiliPink.copy(alpha = 0.18f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            "UP",
                            color = BiliFlowTokens.BiliPink,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = comment.content,
                color = CommentText,
                fontSize = 15.sp,
                lineHeight = 21.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (comment.timeText.isNotBlank()) {
                    Text(comment.timeText, color = CommentMuted.copy(alpha = 0.86f), fontSize = 11.sp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = "回复",
                    color = CommentMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onReply() }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                )
                if (isOwn) {
                    Text(
                        text = "删除",
                        color = CommentMuted,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onDelete() }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        LikeButton(liked = comment.liked, count = comment.likeCount, onClick = onLike)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReplyRow(
    reply: CommentItem,
    isOwn: Boolean,
    isUp: Boolean,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onLongPress: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = onLongPress
            )
            .padding(vertical = 6.dp)
    ) {
        CommentAvatar(name = reply.author, url = reply.authorAvatar, size = 22.dp)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = reply.author,
                    color = CommentMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isUp) {
                    Spacer(Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(BiliFlowTokens.BiliPink.copy(alpha = 0.18f))
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    ) {
                        Text(
                            "UP",
                            color = BiliFlowTokens.BiliPink,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = reply.content,
                color = CommentText.copy(alpha = 0.94f),
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (reply.timeText.isNotBlank()) {
                    Text(reply.timeText, color = CommentMuted.copy(alpha = 0.82f), fontSize = 10.5.sp)
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = "回复",
                    color = CommentMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onReply() }
                        .padding(vertical = 5.dp, horizontal = 3.dp)
                )
                if (isOwn) {
                    Text(
                        text = "删除",
                        color = CommentMuted,
                        fontSize = 10.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onDelete() }
                            .padding(vertical = 5.dp, horizontal = 3.dp)
                    )
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        LikeButton(liked = reply.liked, count = reply.likeCount, onClick = onLike, compact = true)
    }
}

@Composable
private fun LikeButton(
    liked: Boolean,
    count: Int,
    onClick: () -> Unit,
    compact: Boolean = false
) {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(liked) {
        if (liked) {
            scale.snapTo(0.86f)
            scale.animateTo(1.32f, tween(110))
            scale.animateTo(1f, IosMotion.LikeSpring)
        } else {
            scale.animateTo(1f, tween(120))
        }
    }
    val hitSize = if (compact) 34.dp else 40.dp
    val iconSize = if (compact) 19.dp else 24.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(hitSize)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (liked) AppIcons.HeartFilled else AppIcons.HeartOutline,
                contentDescription = if (liked) "取消点赞" else "点赞",
                tint = if (liked) BiliFlowTokens.BiliPink else CommentMuted,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }
            )
        }
        Text(
            text = if (count > 0) formatCommentCount(count) else "赞",
            color = if (liked) BiliFlowTokens.BiliPink else CommentMuted,
            fontSize = if (compact) 10.sp else 11.sp
        )
    }
}

@Composable
private fun CommentAvatar(name: String, url: String, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = name.take(1).ifEmpty { "评" },
                color = CommentMuted,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun formatCommentCount(count: Int): String = when {
    count >= 10000 -> "%.1f万".format(count / 10000.0)
    else -> count.toString()
}
