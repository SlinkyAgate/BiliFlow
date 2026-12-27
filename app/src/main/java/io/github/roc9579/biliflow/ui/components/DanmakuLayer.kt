package io.github.roc9579.biliflow.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.roc9579.biliflow.data.model.DanmakuItem

/**
 * Compose Canvas 弹幕引擎：轨道预分配 + 按播放进度驱动，不拦触摸、不参与重组。
 *
 * - 只在视频画面矩形内绘制（由调用方传入的 modifier 决定），黑边上不出现弹幕；
 * - 滚动 / 顶部 / 底部三类弹幕分轨道排布，同轨按「不追尾」间隔投放，超出轨道数即限制密度；
 * - 位置来自播放器的当前进度，暂停时弹幕同步静止，循环播放时自然重播；
 * - 用 rememberInfiniteTransition 只在绘制阶段驱动重绘，避免每帧重组。
 */
@Composable
fun DanmakuLayer(
    items: List<DanmakuItem>,
    positionMs: () -> Long,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled || items.isEmpty()) return
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    // 每帧读一次动画值建立绘制依赖；真正的节奏仍由播放进度决定
    val frame by rememberInfiniteTransition(label = "danmaku frame").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "danmaku tick"
    )
    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val laneHeightPx = with(density) { 30.dp.toPx() }
        val topPaddingPx = with(density) { 8.dp.toPx() }
        val bottomPaddingPx = with(density) { 10.dp.toPx() }
        val laneCount = ((heightPx * 0.62f) / laneHeightPx).toInt().coerceIn(1, 12)
        val prepared = remember(items, widthPx, heightPx) {
            prepare(items, widthPx, laneCount, laneHeightPx, textMeasurer, density)
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val redrawTick = frame
            val nowSec = positionMs() / 1000f
            for (item in prepared) {
                val elapsed = nowSec - item.timeSec
                if (elapsed < 0f || elapsed > item.durationSec) continue
                val x = if (item.mode == 1) {
                    widthPx - (widthPx + item.widthPx) * (elapsed / item.durationSec)
                } else {
                    (widthPx - item.widthPx) * 0.5f
                }
                val y = if (item.mode == 4) {
                    heightPx - bottomPaddingPx - (item.lane + 1) * laneHeightPx
                } else {
                    topPaddingPx + item.lane * laneHeightPx
                }
                drawText(item.layout, topLeft = Offset(x, y))
            }
        }
    }
}

private data class PreparedDanmaku(
    val timeSec: Float,
    val mode: Int,
    val lane: Int,
    val widthPx: Float,
    val durationSec: Float,
    val layout: TextLayoutResult
)

/** 一次性测量文字并分配轨道；同轨投放间隔保证后一条不会追上前一条。 */
private fun prepare(
    items: List<DanmakuItem>,
    widthPx: Float,
    laneCount: Int,
    laneHeightPx: Float,
    textMeasurer: TextMeasurer,
    density: Density
): List<PreparedDanmaku> {
    val rollFree = FloatArray(laneCount)
    val fixedFree = FloatArray(laneCount)
    val gapPx = with(density) { 24.dp.toPx() }
    val result = ArrayList<PreparedDanmaku>(items.size)
    for (item in items) {
        val fontSizeSp = (item.fontSize / 25f * 15f).coerceIn(10f, 24f).sp
        val argb = 0xFF000000.toInt() or (item.color and 0xFFFFFF)
        val style = TextStyle(
            fontSize = fontSizeSp,
            color = Color(argb),
            shadow = Shadow(Color.Black, Offset(1.5f, 1.5f), blurRadius = 3f)
        )
        val layout = textMeasurer.measure(item.text, style)
        val width = layout.size.width.toFloat()
        if (width <= 0f) continue
        val duration = if (item.mode == 1) 8f else 4f
        val free = if (item.mode == 1) rollFree else fixedFree
        var lane = -1
        for (i in 0 until laneCount) {
            if (free[i] <= item.timeSec) {
                lane = i
                break
            }
        }
        if (lane < 0) continue
        free[lane] = if (item.mode == 1) {
            val speed = (widthPx + width) / duration
            item.timeSec + (width + gapPx) / speed
        } else {
            item.timeSec + duration
        }
        result.add(
            PreparedDanmaku(
                timeSec = item.timeSec,
                mode = item.mode,
                lane = lane,
                widthPx = width,
                durationSec = duration,
                layout = layout
            )
        )
    }
    return result
}
