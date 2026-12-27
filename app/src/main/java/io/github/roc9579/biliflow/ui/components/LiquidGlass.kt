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
 * 苹果风格 Liquid Glass：高透玻璃底 + 亮银高光外缘 + 内倒角双层边缘 +
 * 顶部镜面光带与左上透镜反光 + 柔和弥散投影。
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
        colorStops = arrayOf(
            0.0f to Color.White.copy(alpha = 0.20f),
            0.45f to tint.copy(alpha = 0.28f),
            1.0f to tint.copy(alpha = 0.46f)
        )
    )
    val rimBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to Color.White.copy(alpha = 0.88f),
            0.35f to Color.White.copy(alpha = 0.24f),
            0.72f to Color.White.copy(alpha = 0.10f),
            1.0f to if (highlighted) BiliFlowTokens.BiliPink.copy(alpha = 0.75f)
            else Color.White.copy(alpha = 0.32f)
        ),
        start = Offset(0f, 0f),
        end = Offset(1400f, 1400f)
    )
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .then(clickModifier)
            .shadow(
                elevation = 18.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.32f)
            )
            .background(glassBrush, shape)
            .border(BorderStroke(1.4.dp, rimBrush), shape)
            .drawWithContent {
                drawContent()
                val radius = shape.topStart.toPx(size, this)
                val inset = 1.6.dp.toPx()

                // 1. 顶部镜面光带：模拟玻璃上缘的折射高光
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.36f),
                            0.55f to Color.White.copy(alpha = 0.05f),
                            1.0f to Color.Transparent
                        )
                    ),
                    topLeft = Offset(0f, 0f),
                    size = Size(size.width, size.height * 0.46f),
                    cornerRadius = CornerRadius(radius, radius)
                )

                // 2. 左上透镜反光点：让圆形按钮与胶囊呈现「凸起玻璃」质感
                val lensCenter = Offset(size.width * 0.26f, size.height * 0.12f)
                val lensRadius = maxOf(size.width, size.height) * 0.62f
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.22f),
                            0.55f to Color.White.copy(alpha = 0.04f),
                            1.0f to Color.Transparent
                        ),
                        center = lensCenter,
                        radius = lensRadius
                    ),
                    radius = lensRadius,
                    center = lensCenter
                )

                // 3. 内倒角：玻璃厚度形成的第二道细高光边
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.46f),
                            0.5f to Color.White.copy(alpha = 0.04f),
                            1.0f to if (highlighted) BiliFlowTokens.BiliPink.copy(alpha = 0.35f)
                            else Color.White.copy(alpha = 0.14f)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - inset * 2f).coerceAtLeast(0f),
                        (size.height - inset * 2f).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius(
                        (radius - inset).coerceAtLeast(0f),
                        (radius - inset).coerceAtLeast(0f)
                    ),
                    style = Stroke(width = 1.dp.toPx())
                )

                // 4. 选中态的粉色玻璃辉光
                if (highlighted) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to BiliFlowTokens.BiliPink.copy(alpha = 0.18f),
                                1.0f to BiliFlowTokens.BiliPink.copy(alpha = 0.04f)
                            )
                        ),
                        size = size,
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
            }
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content
    )
}
