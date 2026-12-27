package io.github.roc9579.biliflow.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.github.roc9579.biliflow.player.PlaybackProgress
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens

/** 抖音式底部细进度条：支持点击与横向拖动跳转。 */
@Composable
fun VideoProgressBar(
    progress: PlaybackProgress,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val fraction = if (dragging) {
        dragFraction
    } else if (progress.durationMs > 0) {
        (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val barHeight = if (dragging) 6.dp else 3.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(progress.durationMs) {
                val width = size.width.toFloat().coerceAtLeast(1f)
                fun seekAt(x: Float) {
                    val f = (x / width).coerceIn(0f, 1f)
                    dragFraction = f
                    if (progress.durationMs > 0) onSeek((f * progress.durationMs).toLong())
                }
                val inputScope = this
                coroutineScope {
                    launch {
                        inputScope.detectTapGestures(onPress = { seekAt(it.x) })
                    }
                    launch {
                        inputScope.detectHorizontalDragGestures(
                            onDragStart = { dragging = true; seekAt(it.x) },
                            onHorizontalDrag = { change, _ -> seekAt(change.position.x) },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false }
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(barHeight)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.28f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(barHeight)
                    .clip(RoundedCornerShape(50))
                    .background(BiliFlowTokens.BiliPink)
            )
            if (dragging) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
    }
}
