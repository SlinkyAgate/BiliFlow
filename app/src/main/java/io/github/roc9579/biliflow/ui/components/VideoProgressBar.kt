package io.github.roc9579.biliflow.ui.components

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import io.github.roc9579.biliflow.R
import io.github.roc9579.biliflow.player.PlaybackProgress
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** 全局共享缓存的 Nyan Cat 6 帧精灵：仅在真正倍速播放时懒解码一次，避免每次滑页主线程重复解码 6 张图。 */
@Volatile
private var cachedNyanFrames: List<ImageBitmap>? = null

private fun loadNyanFrames(context: Context): List<ImageBitmap> {
    cachedNyanFrames?.let { return it }
    val appCtx = context.applicationContext
    val resIds = intArrayOf(
        R.drawable.nyan_frame_1,
        R.drawable.nyan_frame_2,
        R.drawable.nyan_frame_3,
        R.drawable.nyan_frame_4,
        R.drawable.nyan_frame_5,
        R.drawable.nyan_frame_6
    )
    return resIds.map { id ->
        ContextCompat.getDrawable(appCtx, id)!!.toBitmap().asImageBitmap()
    }.also { cachedNyanFrames = it }
}

/**
 * 隔离进度订阅的进度条包装：仅在内部 collect [progressFlow]，
 * 避免每 200ms 进度刷新触发外层整个 FeedScreen 重组；
 * 仅在当前激活页且 Pager 未滚动时才注册系统手势排除区，杜绝竖向滑动期间每帧触发 WindowManager Binder IPC 导致掉帧。
 */
@Composable
fun LiveVideoProgressBar(
    progressFlow: StateFlow<PlaybackProgress>,
    active: Boolean,
    onSeek: (Long) -> Unit,
    boosted: Boolean = false,
    horizontalPadding: Dp = 0.dp,
    pagerState: PagerState? = null,
    modifier: Modifier = Modifier
) {
    val progress = if (active) {
        progressFlow.collectAsState().value
    } else {
        PlaybackProgress()
    }
    val exclusionEnabled = active && (pagerState == null || !pagerState.isScrollInProgress)
    VideoProgressBar(
        progress = progress,
        onSeek = onSeek,
        boosted = boosted,
        horizontalPadding = horizontalPadding,
        enableSystemGestureExclusion = exclusionEnabled,
        modifier = modifier
    )
}

/**
 * B 站播放器风格底部进度条：
 * - 右侧「当前时间 / 总时长」，拖动时切换为预览时间
 * - 三层轨道：半透明剩余、已缓冲浅白、已播放层（正常速度浅粉 / 倍速经典彩虹猫流动效果）
 * - 点击任意位置跳转、横向拖动只预览松手跳转；拖动时轨道加粗 + 白色滑块 + 上方时间气泡
 * - 去掉嵌套 BoxWithConstraints（SubcomposeLayout），并仅在倍速播放时才启动彩虹动画与加载精灵帧，
 *   避免滑动翻页时新建页面产生子组合和主线程 Bitmap 解码卡顿。
 */
@Composable
fun VideoProgressBar(
    progress: PlaybackProgress,
    onSeek: (Long) -> Unit,
    boosted: Boolean = false,
    horizontalPadding: Dp = 0.dp,
    enableSystemGestureExclusion: Boolean = true,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackWidthPx by remember { mutableIntStateOf(0) }

    val duration = progress.durationMs.coerceAtLeast(0L)
    val fraction = if (dragging) {
        dragFraction
    } else if (duration > 0L) {
        (progress.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val bufferedFraction = if (duration > 0L) {
        (progress.bufferedMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val positionText = if (dragging) (dragFraction * duration).toLong() else progress.positionMs

    val density = LocalDensity.current
    val w = LocalConfiguration.current.screenWidthDp.dp
    val sidePadding = horizontalPadding
    val timeFontSize = (w.value * 0.030f).coerceIn(10f, 14f).sp
    val bubbleFontSize = (w.value * 0.046f).coerceIn(15f, 22f).sp
    val timeAreaWidth = (w * 0.24f).coerceIn(84.dp, 120.dp)
    val barHeight = (w * 0.008f).coerceIn(3.dp, 6.dp)
    val activeBarHeight = barHeight * 1.7f
    val trackTouchHeight = (w * 0.075f).coerceIn(28.dp, 40.dp)
    val thumbSize = (w * 0.032f).coerceIn(10.dp, 16.dp)
    val bubbleOffset = trackTouchHeight * 0.6f
    val shownBarHeight = if (dragging) activeBarHeight else barHeight
    val nyanTailHeight = (barHeight * 1.25f).coerceIn(5.dp, 8.dp)
    val nyanCatHeight = (barHeight * 2.7f).coerceIn(13.dp, 18.dp)
    val nyanLaneHeight = nyanCatHeight + 4.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            // 仅在静止激活页声明系统手势排除区，避免滑动时每帧触发 WindowManager IPC
            .then(if (enableSystemGestureExclusion) Modifier.systemGestureExclusion() else Modifier)
            .padding(horizontal = sidePadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 轨道：普通 Box + onSizeChanged，彻底避免 SubcomposeLayout 测量开销
        Box(
            modifier = Modifier
                .weight(1f)
                .height(trackTouchHeight)
                .onSizeChanged { if (trackWidthPx != it.width) trackWidthPx = it.width }
                .pointerInput(duration) {
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    fun fractionAt(x: Float) = (x / widthPx).coerceIn(0f, 1f)
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        dragging = true
                        dragFraction = fractionAt(down.position.x)
                        var finished = false
                        while (!finished) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                finished = true
                                continue
                            }
                            dragFraction = fractionAt(change.position.x)
                            change.consume()
                            if (change.changedToUp() || !change.pressed) {
                                if (duration > 0L) onSeek((dragFraction * duration).toLong())
                                finished = true
                            }
                        }
                        dragging = false
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // 底色 + 缓冲层；倍速且非拖动时由经典阶梯彩虹尾迹覆盖已播放段
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(shownBarHeight)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.24f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bufferedFraction)
                        .height(shownBarHeight)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.24f))
                )
                if (!boosted || dragging) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(shownBarHeight)
                            .clip(RoundedCornerShape(50))
                            .background(BiliFlowTokens.BiliPink)
                    )
                }
            }

            // 仅在真正倍速播放且非拖动时才启动彩虹尾迹动画与加载 Nyan Cat 精灵
            if (boosted && !dragging) {
                NyanBoostOverlay(
                    fraction = fraction,
                    trackWidthPx = trackWidthPx.toFloat(),
                    nyanTailHeight = nyanTailHeight,
                    nyanCatHeight = nyanCatHeight,
                    nyanLaneHeight = nyanLaneHeight,
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            }

            // 拖动滑块 + 上方时间气泡
            if (dragging) {
                Box(
                    modifier = Modifier.fillMaxWidth(fraction),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(thumbSize)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
                val trackMaxWidth = with(density) { trackWidthPx.toDp() }
                val bubbleHalf = (bubbleFontSize.value * 1.9f).dp
                val bubbleX = (trackMaxWidth * fraction - bubbleHalf)
                    .coerceIn(0.dp, (trackMaxWidth - bubbleHalf * 2f).coerceAtLeast(0.dp))
                Text(
                    text = formatDuration((fraction * duration).toLong()),
                    color = Color.White,
                    fontSize = bubbleFontSize,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 6f)),
                    modifier = Modifier
                        .offset(x = bubbleX, y = -bubbleOffset)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.48f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(Modifier.width(w * 0.012f))
        Row(
            modifier = Modifier.width(timeAreaWidth),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatDuration(positionText),
                color = if (dragging) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                fontSize = timeFontSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = " / ${formatDuration(duration)}",
                color = BiliFlowTokens.TextMuted,
                fontSize = timeFontSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NyanBoostOverlay(
    fraction: Float,
    trackWidthPx: Float,
    nyanTailHeight: Dp,
    nyanCatHeight: Dp,
    nyanLaneHeight: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val catFrames = remember(context) { loadNyanFrames(context) }
    val nyanFlow = rememberInfiniteTransition(label = "nyanFlow").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(620, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "nyanFlowShift"
    )
    val tailH = with(density) { nyanTailHeight.toPx() }
    val catHeightPx = with(density) { nyanCatHeight.toPx() }
    val catWidthPx = catHeightPx * (NyanSpriteWidth / NyanSpriteHeight)

    Box(modifier = modifier.fillMaxWidth().height(nyanLaneHeight), contentAlignment = Alignment.CenterStart) {
        Canvas(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(fraction)
                .height(nyanLaneHeight)
        ) {
            val top = (size.height - tailH) / 2f
            drawNyanRainbowTail(flow = nyanFlow.value, tailHeight = tailH, top = top)
        }
        NyanCatSprite(
            frames = catFrames,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset {
                    val rawX = trackWidthPx * fraction - catWidthPx * 0.72f
                    IntOffset(
                        rawX.coerceIn(0f, (trackWidthPx - catWidthPx).coerceAtLeast(0f)).roundToInt(),
                        0
                    )
                }
                .size(width = with(density) { catWidthPx.toDp() }, height = nyanCatHeight)
        )
    }
}

/** 经典 Nyan Cat 彩虹六色：红橙黄绿蓝紫，取自经典像素彩虹尾迹。 */
private val NyanRainbowColors = listOf(
    Color(0xFFFF5555),
    Color(0xFFFF922B),
    Color(0xFFFFFF6E),
    Color(0xFF9EFF7D),
    Color(0xFF00BEFF),
    Color(0xFF9E7DFF)
)

/** 经典 34×21 精灵宽高比。 */
private const val NyanSpriteWidth = 34f
private const val NyanSpriteHeight = 21f

private fun DrawScope.drawNyanRainbowTail(flow: Float, tailHeight: Float, top: Float) {
    val w = size.width
    if (w <= 0f || tailHeight <= 0f) return
    val bandH = tailHeight / NyanRainbowColors.size
    val stepW = bandH * (5f / 3f)
    val period = stepW * 2f
    val shift = ((flow % 1f) + 1f) % 1f * period
    val firstStep = floor(shift / stepW).toInt() - 1
    val stepCount = ceil(w / stepW).toInt() + 3
    for (band in NyanRainbowColors.indices) {
        val y = top + band * bandH
        val own = NyanRainbowColors[band]
        val prev = if (band == 0) Color.Transparent else NyanRainbowColors[band - 1]
        drawRect(own, topLeft = Offset(0f, y + bandH / 3f), size = Size(w, bandH * 2f / 3f + 0.5f))
        for (i in firstStep until firstStep + stepCount) {
            val left = i * stepW - shift
            if (left > w) break
            val c = if ((i and 1) == 0) own else prev
            if (c != Color.Transparent) {
                drawRect(c, topLeft = Offset(left, y), size = Size(stepW + 0.5f, bandH / 3f + 0.5f))
            }
        }
    }
    val starUnit = (bandH * 0.45f).coerceAtLeast(1.5f)
    for (k in 0 until 3) {
        val p = ((1f - flow) + k * 0.33f) % 1f
        val sx = p * (w - starUnit * 3f).coerceAtLeast(0f)
        val sy = if (k % 2 == 0) top - starUnit * 2.4f else top + tailHeight + starUnit * 0.1f
        drawPixelStar(sx, sy, starUnit)
    }
}

private fun DrawScope.drawPixelStar(x: Float, y: Float, u: Float) {
    val white = Color.White.copy(alpha = 0.92f)
    drawRect(white, topLeft = Offset(x + u, y), size = Size(u, u))
    drawRect(white, topLeft = Offset(x, y + u), size = Size(u * 3f, u))
    drawRect(white, topLeft = Offset(x + u, y + u * 2f), size = Size(u, u))
}

@Composable
private fun NyanCatSprite(frames: List<ImageBitmap>, modifier: Modifier = Modifier) {
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(frames.size) {
        while (true) {
            delay(100)
            frame = (frame + 1) % frames.size
        }
    }
    Canvas(modifier = modifier) {
        val bitmap = frames[frame % frames.size]
        drawImage(
            image = bitmap,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.None
        )
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
