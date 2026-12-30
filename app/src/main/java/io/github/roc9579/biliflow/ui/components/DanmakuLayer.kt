package io.github.roc9579.biliflow.ui.components

import android.graphics.Paint
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.roc9579.biliflow.data.model.DanmakuItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Compose Canvas 弹幕引擎：轨道预分配 + 按播放进度驱动，不拦触摸、不参与重组。
 *
 * 性能优化：
 * - 用 State<Float> 在 Canvas 绘制阶段读取帧信号（不在 Composition 拆箱），每秒 0 次重组；
 * - 过滤、排序与轨道宽度估算全部下沉到 Dispatchers.Default 后台线程完成，杜绝主线程一次性 measure 240 条弹幕的 40-80ms 卡顿；
 * - 仅对当前屏幕时间窗内真正可见的少数弹幕按需缓存 TextLayoutResult（有界 LRU），滑过即淘汰；
 * - 边缘羽化使用 drawWithCache 缓存渐变 Brush，120fps 零对象分配；流畅模式下跳过离屏合成遮罩。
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
    val smoothMode = LocalSmoothMode.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // 保留 State 引用，仅在 Canvas 绘制 lambda 内读取 .value，完全不触发 Composable 重组
    val frameState = rememberInfiniteTransition(label = "danmaku frame").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "danmaku tick"
    )

    val widthPx = canvasSize.width.toFloat()
    val heightPx = canvasSize.height.toFloat()
    val laneHeightPx = if (lanes > 0 && heightPx > 0f) heightPx / lanes else with(density) { 30.dp.toPx() }
    val topPaddingPx = if (lanes > 0) 0f else with(density) { 8.dp.toPx() }
    val bottomPaddingPx = if (lanes > 0) 0f else with(density) { 10.dp.toPx() }
    val laneCount = if (lanes > 0) lanes else ((heightPx * 0.62f) / laneHeightPx).toInt().coerceIn(1, 12)
    val gapPx = with(density) { 24.dp.toPx() }
    val scaledDensity = density.density * density.fontScale
    val textAlpha = if (smoothMode) opacity else 1f

    // 在后台线程完成过滤、排序与轨道分配，彻底消除切视频后弹幕到达时的主线程同步测量掉帧
    val prepared by produceState<List<ScheduledDanmaku>>(
        initialValue = emptyList(),
        items, widthPx, heightPx, laneCount, blockLevel, blockWords, scaledDensity
    ) {
        value = if (widthPx <= 0f || heightPx <= 0f) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                scheduleDanmaku(
                    items = items,
                    widthPx = widthPx,
                    laneCount = laneCount,
                    gapPx = gapPx,
                    scaledDensity = scaledDensity,
                    blockLevel = blockLevel,
                    blockWords = blockWords
                )
            }
        }
    }

    // 仅缓存当前屏附近真正可见弹幕的 TextLayoutResult（通常 0..12 条），避免一次性预测量几百条
    val layoutCache = remember(prepared, textAlpha) { LinkedHashMap<Int, TextLayoutResult>(32) }

    val edgeFadeModifier = if (smoothMode) {
        Modifier
    } else {
        Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val horizontalMask = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    0.07f to Color.White.copy(alpha = opacity),
                    0.93f to Color.White.copy(alpha = opacity),
                    1f to Color.Transparent
                )
                val verticalMask = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.14f to Color.White,
                    0.9f to Color.White,
                    1f to Color.White.copy(alpha = 0.85f)
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = horizontalMask, blendMode = BlendMode.DstIn)
                    drawRect(brush = verticalMask, blendMode = BlendMode.DstIn)
                }
            }
    }

    Box(
        modifier = modifier.onSizeChanged { if (canvasSize != it) canvasSize = it }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().then(edgeFadeModifier)) {
            @Suppress("UNUSED_VARIABLE")
            val redrawTick = frameState.value
            val nowSec = positionMs() / 1000f
            for (index in prepared.indices) {
                val item = prepared[index]
                val elapsed = nowSec - item.timeSec
                // prepared 已按 timeSec 升序排列：未到出现时间的后续条目无需继续遍历
                if (elapsed < 0f) break
                if (elapsed > item.durationSec) continue
                val layout = layoutCache[index] ?: run {
                    if (layoutCache.size >= MAX_VISIBLE_LAYOUT_CACHE) {
                        val oldestKey = layoutCache.keys.firstOrNull()
                        if (oldestKey != null) layoutCache.remove(oldestKey)
                    }
                    val style = TextStyle(
                        fontSize = item.fontSizeSp.sp,
                        color = Color(item.argb).copy(alpha = textAlpha),
                        shadow = DanmakuShadow
                    )
                    textMeasurer.measure(item.text, style).also { layoutCache[index] = it }
                }
                val textWidth = layout.size.width.toFloat()
                val x = if (item.mode == 1) {
                    widthPx - (widthPx + textWidth) * (elapsed / item.durationSec)
                } else {
                    (widthPx - textWidth) * 0.5f
                }
                val textHeight = layout.size.height.toFloat()
                val laneCenterOffset = ((laneHeightPx - textHeight) * 0.5f).coerceAtLeast(0f)
                val y = if (item.mode == 4) {
                    heightPx - bottomPaddingPx - (item.lane + 1) * laneHeightPx + laneCenterOffset
                } else {
                    topPaddingPx + item.lane * laneHeightPx + laneCenterOffset
                }
                drawText(layout, topLeft = Offset(x, y))
            }
        }
    }
}

private const val MAX_SCHEDULED_DANMAKU = 360
private const val MAX_VISIBLE_LAYOUT_CACHE = 48
private val DanmakuShadow = Shadow(Color.Black, Offset(1.5f, 1.5f), blurRadius = 3f)

private data class ScheduledDanmaku(
    val timeSec: Float,
    val mode: Int,
    val lane: Int,
    val durationSec: Float,
    val text: String,
    val fontSizeSp: Float,
    val argb: Int
)

/** 在后台线程完成过滤、排序、宽度估算与轨道分配，全程不阻塞主线程。 */
private fun scheduleDanmaku(
    items: List<DanmakuItem>,
    widthPx: Float,
    laneCount: Int,
    gapPx: Float,
    scaledDensity: Float,
    blockLevel: Int,
    blockWords: List<String>
): List<ScheduledDanmaku> {
    val visible = items.asSequence()
        .filter { item ->
            val blockedType = blockLevel >= 1 && item.mode != 1
            val blockedColor = blockLevel >= 2 && (item.color and 0xFFFFFF) != 0xFFFFFF
            val blockedWord = blockWords.any { word -> item.text.contains(word, ignoreCase = true) }
            !blockedType && !blockedColor && !blockedWord && item.text.isNotEmpty()
        }
        .sortedBy { it.timeSec }
        .toList()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val free = FloatArray(laneCount)
    val result = ArrayList<ScheduledDanmaku>(minOf(visible.size, MAX_SCHEDULED_DANMAKU))
    for (item in visible) {
        if (result.size >= MAX_SCHEDULED_DANMAKU) break
        var lane = -1
        for (i in 0 until laneCount) {
            if (free[i] <= item.timeSec) {
                lane = i
                break
            }
        }
        if (lane < 0) continue
        val fontSizeSp = (item.fontSize / 25f * 15f).coerceIn(10f, 24f)
        paint.textSize = fontSizeSp * scaledDensity
        val width = paint.measureText(item.text)
        if (width <= 0f) continue
        val duration = if (item.mode == 1) 8f else 4f
        free[lane] = if (item.mode == 1) {
            val speed = (widthPx + width) / duration
            item.timeSec + (width + gapPx) / speed
        } else {
            item.timeSec + duration
        }
        result.add(
            ScheduledDanmaku(
                timeSec = item.timeSec,
                mode = item.mode,
                lane = lane,
                durationSec = duration,
                text = item.text,
                fontSizeSp = fontSizeSp,
                argb = 0xFF000000.toInt() or (item.color and 0xFFFFFF)
            )
        )
    }
    return result
}
