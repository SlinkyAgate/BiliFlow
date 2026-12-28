package io.github.roc9579.biliflow.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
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
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens

/**
 * Compose Canvas 弹幕引擎：轨道预分配 + 按播放进度驱动，不拦触摸、不参与重组。
 *
 * - 由调用方决定绘制矩形：默认整块填充，也可上移到画面上方的黑边区（不遮挡视频）；
 * - `lanes > 0` 时固定轨道数并铺满区域高度，每行文字在轨道内垂直居中（默认 4 行）；
 * - 滚动 / 顶部 / 底部三类弹幕分轨道排布，同轨按「不追尾」间隔投放，超出轨道数即限制密度；
 * - 位置来自播放器的当前进度，暂停时弹幕同步静止，循环播放时自然重播；
 * - 柔和浮层效果：上淡下浓的极轻渐变底色、贴画面上沿的分界细线、左右边缘渐隐，
 *   让黑边里的弹幕不像硬贴上去的一块文字；
 * - 用 rememberInfiniteTransition 只在绘制阶段驱动重绘，避免每帧重组。
 */
@Composable
fun DanmakuLayer(
    items: List<DanmakuItem>,
    positionMs: () -> Long,
    enabled: Boolean,
    lanes: Int = 0,
    opacity: Float = 0.9f,
    blockLevel: Int = 0,
    blockWords: List<String> = emptyList(),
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
    BoxWithConstraints(
        modifier = modifier
            // 极轻的浮层底色：上部融入黑边、下部靠近画面处带一点 B 站粉的晕染
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.55f to Color.White.copy(alpha = 0.018f),
                    1f to BiliFlowTokens.BiliPink.copy(alpha = 0.07f)
                )
            )
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        // 固定轨道模式下轨道高度由区域高度均分，文字在每条轨道内垂直居中
        val laneHeightPx = if (lanes > 0) heightPx / lanes else with(density) { 30.dp.toPx() }
        val topPaddingPx = if (lanes > 0) 0f else with(density) { 8.dp.toPx() }
        val bottomPaddingPx = if (lanes > 0) 0f else with(density) { 10.dp.toPx() }
        val laneCount = if (lanes > 0) lanes else ((heightPx * 0.62f) / laneHeightPx).toInt().coerceIn(1, 12)
        val prepared = remember(items, widthPx, heightPx, laneCount, blockLevel, blockWords) {
            prepare(items, widthPx, laneCount, laneHeightPx, textMeasurer, density, blockLevel, blockWords)
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // 离屏合成 + DstIn 遮罩：弹幕从左右边缘柔和淡入淡出，整体略降不透明度
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.07f to Color.White.copy(alpha = opacity),
                            0.93f to Color.White.copy(alpha = opacity),
                            1f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                    // 再叠一层纵向渐隐：上沿柔和淡入、贴画面处略收亮度，四边都不硬切
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.14f to Color.White,
                            0.9f to Color.White,
                            1f to Color.White.copy(alpha = 0.85f)
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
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
                val textHeight = item.layout.size.height.toFloat()
                val laneCenterOffset = ((laneHeightPx - textHeight) * 0.5f).coerceAtLeast(0f)
                val y = if (item.mode == 4) {
                    heightPx - bottomPaddingPx - (item.lane + 1) * laneHeightPx + laneCenterOffset
                } else {
                    topPaddingPx + item.lane * laneHeightPx + laneCenterOffset
                }
                drawText(item.layout, topLeft = Offset(x, y))
            }
        }
        // 贴着画面上沿的一条极淡分界线，让弹幕区与视频画面之间的过渡更自然
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        0.5f to BiliFlowTokens.BiliPink.copy(alpha = 0.32f),
                        1f to Color.Transparent
                    )
                )
        )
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
    density: Density,
    blockLevel: Int,
    blockWords: List<String>
): List<PreparedDanmaku> {
    // 按时间排序后再贪心分配轨道；屏蔽等级与屏蔽词在此一次性过滤，绘制阶段不再判断
    val visible = items.sortedBy { it.timeSec }.filter { item ->
        val blockedType = blockLevel >= 1 && item.mode != 1
        val blockedColor = blockLevel >= 2 && (item.color and 0xFFFFFF) != 0xFFFFFF
        val blockedWord = blockWords.any { word -> item.text.contains(word, ignoreCase = true) }
        !blockedType && !blockedColor && !blockedWord
    }
    // 滚动与固定弹幕共用同一套轨道占用表：同一时刻一条轨道只放一条，避免文字叠在一起
    val free = FloatArray(laneCount)
    val gapPx = with(density) { 24.dp.toPx() }
    val result = ArrayList<PreparedDanmaku>(visible.size)
    for (item in visible) {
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
