package io.github.roc9579.biliflow.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.roc9579.biliflow.player.PlaybackProgress
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * B 站播放器风格底部进度条：
 * - 右侧「当前时间 / 总时长」，拖动时切换为预览时间
 * - 三层轨道：半透明剩余、已缓冲浅白、已播放层（正常速度浅粉 / 倍速彩虹猫流动效果）
 * - 点击任意位置跳转、横向拖动只预览松手跳转；拖动时轨道加粗 + 白色滑块 + 上方时间气泡
 * - 文字、轨道高度、滑块、气泡尺寸均按屏幕宽度比例自适应，轨道用 weight 占满剩余宽度
 * - boosted 为真时（非 1 倍速播放）已播放层改为像素风彩虹色带向左流动 + 白色像素星星，
 *   进度头部绘制像素风彩虹猫（Pop-Tart 身体、灰猫头、尾巴与四脚随节奏摆动），拖动时显示白色滑块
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
        // 倍速播放时轨道略微加高，让像素彩虹色带更清晰；拖动时仍统一用加粗高度
        val boostedBarHeight = barHeight * 1.45f
        val shownBarHeight = if (dragging) activeBarHeight else if (boosted) boostedBarHeight else barHeight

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
                // 只在绘制阶段读取 state.value，避免每帧重组：
                // nyanFlow 驱动彩虹色带向左流动与星星漂移，nyanBob 驱动彩虹猫尾巴 / 四脚 / 上下浮动
                val nyanFlow = rememberInfiniteTransition(label = "nyanFlow").animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1050, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "nyanFlowShift"
                )
                val nyanBob = rememberInfiniteTransition(label = "nyanBob").animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(420, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "nyanBobPhase"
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
                                if (boosted) {
                                    // 彩虹猫尾迹：像素风彩虹色带随时间向左流动
                                    drawNyanRainbowTail(flow = nyanFlow.value)
                                } else {
                                    drawRoundRect(
                                        color = BiliFlowTokens.BiliPink,
                                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                                    )
                                }
                            }
                    )
                }

                // 倍速播放时的像素彩虹猫：站在当前进度头部（拖动进度时让位给白色滑块）
                if (boosted && !dragging) {
                    val catHeight = trackTouchHeight * 0.94f
                    val catHeightPx = with(LocalDensity.current) { catHeight.toPx() }
                    val catWidthPx = catHeightPx * (NyanSpriteWidthCells / NyanSpriteHeightCells)
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset {
                                val rawX = trackWidthPx * fraction - catWidthPx * 0.52f
                                IntOffset(
                                    rawX.coerceIn(0f, (trackWidthPx - catWidthPx).coerceAtLeast(0f)).roundToInt(),
                                    0
                                )
                            }
                            .size(width = with(LocalDensity.current) { catWidthPx.toDp() }, height = catHeight)
                    ) {
                        drawNyanCat(phase = nyanBob.value)
                    }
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

/** 经典像素风彩虹猫配色：红橙黄绿蓝紫。 */
private val NyanRainbowColors = listOf(
    Color(0xFFFF5A5A),
    Color(0xFFFFA24D),
    Color(0xFFFFE066),
    Color(0xFF5FD97A),
    Color(0xFF4FC3F7),
    Color(0xFF9B7BFF)
)

/** 彩虹猫像素网格：18 列 × 12 行，所有部件按该网格的整数倍坐标绘制。 */
private const val NyanSpriteWidthCells = 18f
private const val NyanSpriteHeightCells = 12f

/**
 * 在进度条已播放区域绘制 Nyan Cat 式像素彩虹尾迹：
 * 色带宽度约为条高的 1.15 倍，随 [flow]（0..1 循环）整体向左流动；
 * 叠加几颗向左漂移的白色像素星星，增强流动的动感。
 */
private fun DrawScope.drawNyanRainbowTail(flow: Float) {
    val h = size.height
    val w = size.width
    if (h <= 0f || w <= 0f) return
    val band = (h * 1.15f).coerceAtLeast(2f)
    val total = band * NyanRainbowColors.size
    val offset = (flow % 1f + 1f) % 1f * total
    val startIndex = floor(offset / band).toInt() - 1
    val count = ceil(w / band).toInt() + 2
    for (i in 0 until count) {
        val idx = startIndex + i
        val left = idx * band - offset
        if (left > w) break
        val colorIndex = ((idx % NyanRainbowColors.size) + NyanRainbowColors.size) % NyanRainbowColors.size
        drawRect(
            color = NyanRainbowColors[colorIndex],
            topLeft = Offset(left, 0f),
            size = Size(band + 0.5f, h)
        )
    }
    // 像素星星：沿尾迹向左漂移、上下错落
    if (w > h * 4f) {
        val starSize = (h * 0.24f).coerceAtLeast(1.2f)
        for (k in 0 until 3) {
            val p = ((1f - flow) + k * 0.37f) % 1f
            val sx = p * (w - starSize)
            val sy = if (k % 2 == 0) h * 0.26f else h * 0.58f
            drawRect(Color.White.copy(alpha = 0.92f), topLeft = Offset(sx, sy), size = Size(starSize, starSize))
        }
    }
}

/**
 * 像素风彩虹猫：Pop-Tart 身体（酥皮 + 粉色糖霜 + 糖粒）+ 灰猫头 + 耳朵 + 眼睛 + 腮红 + 嘴，
 * 尾巴左右摆动、四脚交替迈步、整体随 [phase]（0..1 往复）上下浮动。
 */
private fun DrawScope.drawNyanCat(phase: Float) {
    val unitX = size.width / NyanSpriteWidthCells
    val unitY = size.height / NyanSpriteHeightCells
    fun block(x: Float, y: Float, w: Float, h: Float, color: Color, radius: Float = 0f) {
        val left = x * unitX
        val top = y * unitY
        val bw = w * unitX
        val bh = h * unitY
        if (radius > 0f) {
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(radius * unitX, radius * unitY)
            )
        } else {
            drawRect(color = color, topLeft = Offset(left, top), size = Size(bw, bh))
        }
    }

    val grey = Color(0xFFB9B7C9)
    val greyDark = Color(0xFF918EA6)
    val crust = Color(0xFFE7B57C)
    val frosting = Color(0xFFFF9FBD)
    val cheek = Color(0xFFFF7FA3)
    val ink = Color(0xFF3E3A4D)
    val white = Color(0xFFFFFFFF)
    val yellow = Color(0xFFFFE066)
    val cyan = Color(0xFF7FE3FF)

    val bob = (phase - 0.5f) * 0.7f
    // 尾巴：随节奏左右摆动
    val tailShift = (phase - 0.5f) * 1.3f
    block(0.3f + tailShift, 5.2f + bob, 2.2f, 1.6f, grey)
    block(0.0f + tailShift * 1.4f, 4.6f + bob, 1.2f, 1.2f, greyDark)

    // 四脚：交替迈步
    val step = if (phase > 0.5f) 0.55f else -0.2f
    block(2.9f, 9.2f + bob, 1.5f, 1.9f + step * 0.35f, greyDark)
    block(5.3f, 9.2f + bob, 1.5f, 2.0f - step * 0.35f, grey)
    block(7.7f, 9.2f + bob, 1.5f, 1.9f + step * 0.35f, greyDark)

    // Pop-Tart 身体：酥皮外壳 + 粉色糖霜 + 糖粒
    block(2.2f, 2.4f + bob, 8.8f, 7.4f, crust, radius = 0.9f)
    block(3.0f, 3.2f + bob, 7.2f, 5.8f, frosting, radius = 0.7f)
    block(3.9f, 4.1f + bob, 0.7f, 0.7f, white)
    block(6.1f, 3.8f + bob, 0.7f, 0.7f, yellow)
    block(8.2f, 4.8f + bob, 0.7f, 0.7f, cyan)
    block(4.4f, 6.5f + bob, 0.7f, 0.7f, yellow)
    block(6.8f, 6.8f + bob, 0.7f, 0.7f, white)
    block(8.6f, 7.3f + bob, 0.7f, 0.7f, yellow)

    // 灰色猫头：圆角头 + 两只耳朵 + 眼睛 + 腮红 + 嘴
    block(11.2f, 2.6f + bob, 6.2f, 6.5f, grey, radius = 2.0f)
    block(11.6f, 1.2f + bob, 2.0f, 2.0f, grey, radius = 0.6f)
    block(15.0f, 1.2f + bob, 2.0f, 2.0f, grey, radius = 0.6f)
    block(12.9f, 5.0f + bob, 0.9f, 1.4f, ink)
    block(15.2f, 5.0f + bob, 0.9f, 1.4f, ink)
    block(11.8f, 6.6f + bob, 1.1f, 0.8f, cheek)
    block(15.9f, 6.6f + bob, 1.1f, 0.8f, cheek)
    block(13.9f, 7.3f + bob, 1.2f, 0.5f, ink)
}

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
