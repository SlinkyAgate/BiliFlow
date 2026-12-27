package io.github.roc9579.biliflow.ui.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.FeedSource
import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.player.PlaybackState
import io.github.roc9579.biliflow.player.PlayerController
import io.github.roc9579.biliflow.player.VideoPlayer
import io.github.roc9579.biliflow.player.loadCoverFrame
import io.github.roc9579.biliflow.ui.components.LiquidGlassSurface
import io.github.roc9579.biliflow.ui.components.rememberGlassRefractionEffect
import io.github.roc9579.biliflow.ui.components.VideoProgressBar
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * 抖音式排版 + 液体玻璃控件 + 底部进度条：
 * 顶部胶囊来源栏、右侧竖排互动栏、左下作者与文案、底部细进度条；
 * 所有控件尺寸与间距按屏幕宽高比例计算。
 */
@Composable
fun FeedScreen(
    repository: FeedRepository = koinInject(),
    controller: PlayerController = koinInject()
) {
    val context = LocalContext.current
    val playbackState by controller.state.collectAsState()
    val progress by controller.progress.collectAsState()

    var source by remember { mutableStateOf(FeedSource.RECOMMEND) }
    val videos = remember(source, repository) { repository.feed(source) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { videos.size })
    val currentPage = pagerState.settledPage.coerceIn(0, (videos.size - 1).coerceAtLeast(0))
    val currentVideo = videos.getOrNull(currentPage)

    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var speedBeforeLongPress by remember { mutableFloatStateOf(1f) }
    var speedLocked by remember { mutableStateOf(false) }
    // 本次长按是否处于「解除锁定、恢复 1 倍速」模式（供 onLongPressEnd 判定）
    var restoreOnLongPress by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var gestureHint by remember { mutableStateOf<String?>(null) }
    var likedIds by remember { mutableStateOf(emptySet<String>()) }
    var showComments by remember { mutableStateOf(false) }
    var localComments by remember { mutableStateOf(emptyMap<String, List<CommentItem>>()) }
    var glassRects by remember { mutableStateOf(List(6) { Rect.Zero }) }
    val hintScope = rememberCoroutineScope()

    fun updateGlassRect(index: Int, rect: Rect) {
        if (glassRects[index] != rect) {
            glassRects = glassRects.toMutableList().also { it[index] = rect }
        }
    }

    val coverBitmap by produceState<ImageBitmap?>(initialValue = null, currentVideo?.id) {
        value = currentVideo?.localResId?.let { resId ->
            withContext(Dispatchers.IO) {
                loadCoverFrame(
                    context,
                    android.net.Uri.parse("android.resource://${context.packageName}/$resId")
                )
            }
        }
    }

    LaunchedEffect(source) {
        pagerState.scrollToPage(0)
    }

    LaunchedEffect(currentVideo?.id, source) {
        val video = currentVideo ?: return@LaunchedEffect
        val mediaItem = video.localResId?.let {
            MediaItem.fromUri("android.resource://${context.packageName}/$it")
        } ?: MediaItem.fromUri(video.videoUrl)
        controller.load(mediaItem, speed = playbackSpeed)
    }

    LaunchedEffect(playbackSpeed) {
        controller.setSpeed(playbackSpeed)
    }

    // 切换视频时恢复原始画面缩放并清除手势提示
    LaunchedEffect(currentVideo?.id) {
        zoom = 1f
        gestureHint = null
    }

    // 锁定倍速的提示短暂显示后自动收起
    LaunchedEffect(speedLocked) {
        if (speedLocked) {
            kotlinx.coroutines.delay(1800L)
            gestureHint = null
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliFlowTokens.Background)
    ) {
        val w = maxWidth
        val h = maxHeight
        val sidePadding = w * 0.038f
        // 顶栏与右侧栏共用一套控件基准：尺寸、图标、字号、间距都由屏宽同一比例推导
        val controlSize: Dp = (w * 0.125f).coerceIn(46.dp, 62.dp)
        val topControlSize: Dp = controlSize * 0.78f
        val iconSize = controlSize * 0.48f
        val topIconSize = topControlSize * 0.48f
        val controlGap = (w * 0.024f).coerceIn(6.dp, 12.dp)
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
        val refractionEffect = rememberGlassRefractionEffect(
            rects = glassRects,
            edgePx = refractionEdgePx,
            strengthPx = refractionStrengthPx
        )

        // 播放页手势层：单击/双击/长按倍速/长按下滑锁定/双指捏合缩放
        val gestureModifier = Modifier.playerGestures(
            onTap = { controller.togglePlay() },
            onDoubleTap = { showComments = true },
            onLongPressStart = {
                if (speedLocked) {
                    // 已锁定倍速：再次长按不再翻倍，直接解除锁定并恢复 1 倍速
                    restoreOnLongPress = true
                    speedLocked = false
                    speedBeforeLongPress = 1f
                    playbackSpeed = 1f
                    gestureHint = "已恢复 1.0 倍速 · 下滑可重新锁定"
                } else {
                    restoreOnLongPress = false
                    val current = controller.player.playbackParameters.speed
                    speedBeforeLongPress = current
                    playbackSpeed = (current * 2f).coerceAtMost(4f)
                    gestureHint = "${formatSpeed(playbackSpeed)} 倍速 · 下滑锁定"
                }
            },
            onLongPressEnd = { locked ->
                when {
                    locked -> {
                        // 恢复模式下下滑则重新锁定到 2 倍速，而非停留在 1 倍速
                        if (restoreOnLongPress) playbackSpeed = 2f
                        speedLocked = true
                        gestureHint = "倍速已锁定 ${formatSpeed(playbackSpeed)}"
                    }
                    restoreOnLongPress -> {
                        // 解除锁定后松手：保持 1 倍速，不回到长按前的速度
                        gestureHint = "倍速已恢复 1.0"
                        hintScope.launch {
                            kotlinx.coroutines.delay(1500L)
                            gestureHint = null
                        }
                    }
                    else -> {
                        playbackSpeed = speedBeforeLongPress
                        gestureHint = null
                    }
                }
                restoreOnLongPress = false
            },
            onZoom = { value ->
                zoom = value
                gestureHint = if (value > 1.01f) "画面 ${"%.1f".format(value)}x" else null
            },
            currentZoom = { zoom },
            lockThresholdPx = with(density) { (h * 0.055f).toPx() }
        )

        // 1. 模糊底 + 上下渐变压暗，并施加玻璃边缘透镜折射
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (refractionEffect != null) {
                        Modifier.graphicsLayer(clip = true, renderEffect = refractionEffect)
                    } else {
                        Modifier
                    }
                )
        ) {
            coverBitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                BiliFlowTokens.Background.copy(alpha = 0.34f),
                                BiliFlowTokens.Background.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.58f)
                            )
                        )
                    )
            )

            // 2. 横屏视频：16:9 完整画面居中，不硬裁切；与模糊底同处折射层，
            //    让玻璃按钮能真实折射其背后的视频画面
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                VideoPlayer(
                    player = controller.player,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                        }
                )
            }
        }

        // 3. 透明分页层承载上下滑与播放手势
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            Box(modifier = Modifier.fillMaxSize().then(gestureModifier))
        }

        // 4. 顶部 Bar（左菜单 / 中来源切换 / 右搜索），全部共用统一控件基准
        val optionPaddingH = controlGap * 2f
        val optionPaddingV = controlGap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = sidePadding, vertical = h * 0.012f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(controlGap)
        ) {
            LiquidGlassSurface(
                shape = CircleShape,
                modifier = Modifier.size(topControlSize)
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "菜单",
                    tint = BiliFlowTokens.TextPrimary,
                    modifier = Modifier.size(topIconSize)
                )
            }
            // 中间不再有整块玻璃容器，只保留三个选项；仅选中项带独立玻璃
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FeedSource.entries.forEach { option ->
                    val selected = option == source
                    val label: @Composable () -> Unit = {
                        Text(
                            text = option.label,
                            color = if (selected) BiliFlowTokens.TextPrimary else BiliFlowTokens.TextMuted,
                            fontSize = controlTextSize,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (selected) {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(BiliFlowTokens.Capsule),
                            highlighted = true
                        ) {
                            Box(
                                modifier = Modifier.padding(
                                    horizontal = optionPaddingH,
                                    vertical = optionPaddingV
                                ),
                                contentAlignment = Alignment.Center
                            ) { label() }
                        }
                    } else {
                        // 未选中项只有文字，padding 与选中项完全一致避免切换跳动
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(BiliFlowTokens.Capsule))
                                .clickable { source = option }
                                .padding(horizontal = optionPaddingH, vertical = optionPaddingV),
                            contentAlignment = Alignment.Center
                        ) { label() }
                    }
                }
            }
            LiquidGlassSurface(
                shape = CircleShape,
                modifier = Modifier.size(topControlSize)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "搜索",
                    tint = BiliFlowTokens.TextPrimary,
                    modifier = Modifier.size(topIconSize)
                )
            }
        }

        Text(
            text = "M1 · 内置 CC0 示例",
            color = BiliFlowTokens.TextMuted,
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = sidePadding + 4.dp, top = h * 0.075f)
        )

        // 5. 右侧竖排互动栏（抖音式：头像 / 点赞 / 评论 / 倍速）
        if (currentVideo != null) {
            val liked = likedIds.contains(currentVideo.id)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = sidePadding, bottom = h * 0.105f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(controlGap)
            ) {
                // 头像
                LiquidGlassSurface(
                    shape = CircleShape,
                    highlighted = true,
                    onBounds = { updateGlassRect(1, it) },
                    modifier = Modifier.size(controlSize)
                ) {
                    Text(
                        text = "B",
                        color = BiliFlowTokens.BiliPink,
                        fontSize = (controlSize.value * 0.42f).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
                // 点赞：按钮与计数成一组，组内半档间距，组间统一 controlGap
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LiquidGlassSurface(
                        shape = CircleShape,
                        onClick = { likedIds = likedIds + currentVideo.id },
                        highlighted = liked,
                        onBounds = { updateGlassRect(2, it) },
                        modifier = Modifier.size(controlSize)
                    ) {
                        Icon(
                            imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "点赞",
                            tint = if (liked) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                    Spacer(Modifier.height(controlGap * 0.5f))
                    Text(
                        text = formatCount(currentVideo.likeCount + if (liked) 1 else 0),
                        style = countStyle
                    )
                }
                // 评论：同样结构
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LiquidGlassSurface(
                        shape = CircleShape,
                        onClick = { showComments = true },
                        onBounds = { updateGlassRect(3, it) },
                        modifier = Modifier.size(controlSize)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Comment,
                            contentDescription = "评论",
                            tint = BiliFlowTokens.TextPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                    Spacer(Modifier.height(controlGap * 0.5f))
                    Text(
                        text = formatCount(currentVideo.commentCount + (localComments[currentVideo.id]?.size ?: 0)),
                        style = countStyle
                    )
                }
                // 倍速：与其它按钮同尺寸、文字居中
                LiquidGlassSurface(
                    shape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
                    onClick = {
                        speedLocked = false
                        gestureHint = null
                        playbackSpeed = if (playbackSpeed == 1f) 2f else 1f
                    },
                    highlighted = playbackSpeed != 1f || speedLocked,
                    onBounds = { updateGlassRect(4, it) },
                    modifier = Modifier.size(controlSize)
                ) {
                    Text(
                        text = "${formatSpeed(playbackSpeed)}x",
                        color = if (playbackSpeed == 1f) BiliFlowTokens.TextPrimary else BiliFlowTokens.BiliPink,
                        fontSize = controlTextSize,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 6. 左下作者与文案（抖音式直接压在画面上，不加大卡片）
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(
                        start = sidePadding,
                        bottom = h * 0.105f,
                        end = sidePadding + controlSize + controlGap
                    )
            ) {
                Text(text = "@${currentVideo.author}", style = authorStyle)
                Spacer(Modifier.height(h * 0.008f))
                Text(text = currentVideo.title, style = captionTextStyle, maxLines = 2)
                Spacer(Modifier.height(h * 0.010f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = BiliFlowTokens.TextPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(
                        text = "BiliFlow · 示例音频",
                        style = countStyle.copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 3f))
                    )
                }
                Spacer(Modifier.height(h * 0.006f))
                Text(
                    text = "上滑切换 · 单击暂停 · 双击评论 · 长按倍速 · 捏合缩放",
                    color = BiliFlowTokens.TextMuted,
                    fontSize = 10.sp
                )
            }

            if (showComments) {
                val merged = localComments[currentVideo.id].orEmpty() + repository.comments(currentVideo.id)
                CommentSheet(
                    videoTitle = currentVideo.title,
                    comments = merged,
                    onDismiss = { showComments = false },
                    onAddComment = { text ->
                        val added = CommentItem(
                            id = "local-${System.currentTimeMillis()}",
                            author = "我",
                            content = text
                        )
                        localComments = localComments + (
                            currentVideo.id to (localComments[currentVideo.id].orEmpty() + added)
                        )
                    }
                )
            }
        }

        // 7. 播放状态提示（液体玻璃胶囊）
        when (playbackState) {
            PlaybackState.Buffering, PlaybackState.Loading, PlaybackState.Paused -> {
                val label = when (playbackState) {
                    PlaybackState.Paused -> "已暂停"
                    else -> "缓冲中"
                }
                LiquidGlassSurface(
                    shape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
                    contentPadding = 8.dp,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(text = label, color = BiliFlowTokens.TextPrimary, fontSize = 13.sp)
                }
            }
            is PlaybackState.Error -> Text(
                text = "播放失败：${(playbackState as PlaybackState.Error).message}",
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center)
            )
            else -> Unit
        }

        // 8. 手势状态提示（临时倍速 / 锁定 / 画面缩放）
        gestureHint?.let { hint ->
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

        // 9. 底部 B 站风格进度条（时间 / 缓冲 / 点击与拖动跳转）
        VideoProgressBar(
            progress = progress,
            onSeek = { controller.seekTo(it) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                // 与屏幕最下方留出一段区域（抖音式），避开系统手势区
                .padding(bottom = h * 0.030f)
        )
    }
}

private fun formatSpeed(speed: Float): String = "%.1f".format(speed)

private fun formatCount(count: Int): String = when {
    count >= 10000 -> "%.1f万".format(count / 10000.0)
    else -> count.toString()
}
