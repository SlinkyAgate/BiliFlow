package io.github.roc9579.biliflow.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.roc9579.biliflow.player.PlaybackProgress
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens

/**
 * B 站播放器风格底部进度条：
 * - 右侧「当前时间 / 总时长」，拖动时切换为预览时间
 * - 三层轨道：半透明剩余、已缓冲浅白、已播放层（正常速度粉色 / 倍速彩虹流动）
 * - 点击任意位置跳转、横向拖动只预览松手跳转；拖动时轨道加粗 + 白色滑块 + 上方时间气泡
 * - 文字、轨道高度、滑块、气泡尺寸均按屏幕宽度比例自适应，轨道用 weight 占满剩余宽度
 * - boosted 为真时（非 1 倍速播放）已播放层改为横向流动的彩虹渐变，轨道本身不加粗
 * - horizontalPadding 由外层传入统一横向基准，让轨道左顶点与时间文字右缘对齐其它 UI
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoProgressBar(
    progress: PlaybackProgress,
    onSeek: (Long) -> Unit,
    boosted: Boolean = false,
    horizontalPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // 底部进度条声明系统手势排除区，避免横滑拖动被手势导航抢断
            .systemGestureExclusion()
    ) {
        val w = maxWidth
        // 与外层顶栏 / 右侧栏 / 文案共用同一横向基准，保证左右端点对齐
        val sidePadding = horizontalPadding
        val timeFontSize = (w.value * 0.030f).coerceIn(10f, 14f).sp
        val bubbleFontSize = (w.value * 0.046f).coerceIn(15f, 22f).sp
        // 时间区按文字实际宽度收紧，去掉轨道末端与时间之间的大片空白；
        // 文字仍靠右与右侧圆形按钮右缘对齐，轨道因此向时间方向补齐
        val timeAreaWidth = (w * 0.24f).coerceIn(84.dp, 120.dp)
        // 常态保持细轨道，仅拖动时加粗作为反馈
        val barHeight = (w * 0.008f).coerceIn(3.dp, 6.dp)
        val activeBarHeight = barHeight * 1.7f
        val trackTouchHeight = (w * 0.075f).coerceIn(28.dp, 40.dp)
        val thumbSize = (w * 0.032f).coerceIn(10.dp, 16.dp)
        val bubbleOffset = trackTouchHeight * 0.6f
        val shownBarHeight = if (dragging) activeBarHeight else barHeight

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sidePadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 轨道：手势与绘制都在这一层，宽度由 weight 自适应
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(trackTouchHeight)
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
                                // 拖动过程只更新预览时间与滑块，不真正 seek，避免反复缓冲
                                dragFraction = fractionAt(change.position.x)
                                change.consume()
                                if (change.changedToUp() || !change.pressed) {
                                    // 抬手时统一跳转：点击即定位，拖动即落到松手位置
                                    if (duration > 0L) onSeek((dragFraction * duration).toLong())
                                    finished = true
                                }
                            }
                            dragging = false
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                val trackWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
                // 只在绘制阶段读取 state.value，避免每帧重组
                val rainbowShift = rememberInfiniteTransition(label = "rainbow").animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "rainbowShift"
                )

                // 底色 + 缓冲层 + 已播放层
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(shownBarHeight)
                            .clip(RoundedCornerShape(50))
                            .drawBehind {
                                val brush = if (boosted) {
                                    Brush.linearGradient(
                                        colors = RainbowColors,
                                        start = Offset(trackWidthPx * (rainbowShift.value - 1f), 0f),
                                        end = Offset(trackWidthPx * rainbowShift.value, 0f),
                                        tileMode = TileMode.Repeated
                                    )
                                } else {
                                    SolidColor(BiliFlowTokens.BiliPink)
                                }
                                drawRoundRect(
                                    brush = brush,
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                                )
                            }
                    )
                }

                // 拖动滑块：跟随进度位置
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

                    // 上方时间气泡（跟随滑块，边界内收敛）
                    val bubbleHalf = (bubbleFontSize.value * 1.9f).dp
                    val bubbleX = (maxWidth * fraction - bubbleHalf)
                        .coerceIn(0.dp, (maxWidth - bubbleHalf * 2f).coerceAtLeast(0.dp))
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
            // 当前时间 / 总时长：固定在轨道右侧，靠右对齐避免拖动时轨道抖动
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
                    maxLines = 1
                )
            }
        }
    }
}

/** 首尾同色，配合 TileMode.Repeated 让彩虹流动无缝循环。 */
private val RainbowColors = listOf(
    Color(0xFFFF5E7A),
    Color(0xFFFFB35C),
    Color(0xFFFFE66B),
    Color(0xFF6BE0A8),
    Color(0xFF5BC8FF),
    Color(0xFFA97BFF),
    Color(0xFFFF5E7A)
)

/** mm:ss，超过一小时用 h:mm:ss，和 B 站控制栏一致。 */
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
