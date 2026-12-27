package io.github.roc9579.biliflow.ui.components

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.roc9579.biliflow.player.PlaybackProgress
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens

/**
 * B 站播放器风格底部进度条：
 * - 右侧「当前时间 / 总时长」，拖动时切换为预览时间
 * - 三层轨道：半透明剩余、已缓冲浅白、已播放 B 站粉
 * - 点击任意位置跳转、横向拖动只预览松手跳转；拖动时轨道加粗 + 白色滑块 + 上方时间气泡
 * - 文字、轨道高度、滑块、气泡尺寸均按屏幕宽度比例自适应，轨道用 weight 占满剩余宽度
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoProgressBar(
    progress: PlaybackProgress,
    onSeek: (Long) -> Unit,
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
        val sidePadding = w * 0.04f
        val timeFontSize = (w.value * 0.030f).coerceIn(10f, 14f).sp
        val bubbleFontSize = (w.value * 0.046f).coerceIn(15f, 22f).sp
        val timeAreaWidth = (w * 0.30f).coerceIn(104.dp, 150.dp)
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
                            .background(BiliFlowTokens.BiliPink)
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

            Spacer(Modifier.width(w * 0.02f))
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
