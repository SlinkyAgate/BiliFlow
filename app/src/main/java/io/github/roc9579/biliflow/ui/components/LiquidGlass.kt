package io.github.roc9579.biliflow.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens

/**
 * 液体玻璃表面：半透明渐变玻璃底 + 高光描边 + 顶部镜面反光 + 柔和投影。
 * 不依赖全屏 Haze 离屏层，避免与 ExoPlayer SurfaceView 叠放冲突。
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: RoundedCornerShape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
    tint: Color = BiliFlowTokens.Surface,
    highlighted: Boolean = false,
    contentPadding: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val glassBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.24f),
            tint.copy(alpha = 0.48f),
            tint.copy(alpha = 0.72f)
        )
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.62f),
            Color.White.copy(alpha = 0.10f),
            if (highlighted) BiliFlowTokens.BiliPink.copy(alpha = 0.65f)
            else Color.White.copy(alpha = 0.24f)
        ),
        start = Offset(0f, 0f),
        end = Offset(1000f, 1000f)
    )
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .then(clickModifier)
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.28f),
                spotColor = Color.Black.copy(alpha = 0.42f)
            )
            .background(glassBrush, shape)
            .border(BorderStroke(1.2.dp, rimBrush), shape)
            .drawWithContent {
                drawContent()
                val radius = shape.topStart.toPx(size, this)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0f)
                        )
                    ),
                    topLeft = Offset(0f, 0f),
                    size = Size(size.width, size.height * 0.42f),
                    cornerRadius = CornerRadius(radius, radius)
                )
                if (highlighted) {
                    drawRoundRect(
                        color = BiliFlowTokens.BiliPink.copy(alpha = 0.12f),
                        size = size,
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content
    )
}
