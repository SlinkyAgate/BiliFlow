package io.github.roc9579.biliflow.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens

/** 全局流畅模式标志：默认开启，关闭液态玻璃折射/高光/阴影与复杂视差，只保留最基本动画。 */
val LocalSmoothMode = compositionLocalOf { true }

/**
 * 苹果风格 Liquid Glass 表面：高透玻璃 + 弱高光边 + 顶部镜面反光。
 * 真正的边缘透镜折射由 [rememberGlassRefractionEffect] 作用于背后画面层，
 * 这里只负责玻璃本体的通透着色与光泽，避免用粗白描边冒充折射。
 * 当 [LocalSmoothMode] 为 true 时自动退化为极简纯色半透明表面，零阴影与复杂渐变重绘。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    /** 长按回调（如长按点赞一键三连）；与 [onClick] 共存时不会在长按结束后误触发点击 */
    onLongPress: (() -> Unit)? = null,
    shape: RoundedCornerShape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
    tint: Color = BiliFlowTokens.Surface,
    highlighted: Boolean = false,
    // 选中高光的色彩：默认浅粉，顶栏来源胶囊传白色以与浅粉强调色区分
    accent: Color = BiliFlowTokens.BiliPink,
    // 不透明玻璃：弹层专用，避免背后的文案透过玻璃与弹层文字重叠
    opaque: Boolean = false,
    /** 在滚动容器（VerticalPager）内部可关闭实时硬件阴影投射，避免 120fps 滑动时每帧重算阴影。 */
    castShadow: Boolean = true,
    contentPadding: Dp = 0.dp,
    onBounds: ((Rect) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val smoothMode = LocalSmoothMode.current
    val interactive = onClick != null || onLongPress != null
    val interactionSource = if (interactive) remember { MutableInteractionSource() } else null
    val clickModifier = when {
        onLongPress != null && interactionSource != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick ?: {},
            onLongClick = onLongPress
        )
        onClick != null && interactionSource != null -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
        else -> Modifier
    }
    val boundsModifier = if (onBounds != null) {
        Modifier.onGloballyPositioned { onBounds(it.boundsInRoot()) }
    } else {
        Modifier
    }
    if (smoothMode) {
        val flatBackground = when {
            opaque -> Color(0xFF1E1826)
            highlighted -> accent.copy(alpha = 0.28f)
            else -> Color(0xFF18131E).copy(alpha = 0.72f)
        }
        val flatBorder = if (highlighted) {
            accent.copy(alpha = 0.45f)
        } else {
            Color.White.copy(alpha = 0.14f)
        }
        Box(
            modifier = modifier
                .then(clickModifier)
                .then(boundsModifier)
                .background(flatBackground, shape)
                .border(BorderStroke(1.dp, flatBorder), shape)
                .padding(contentPadding),
            contentAlignment = Alignment.Center,
            content = content
        )
        return
    }
    val baseTint = if (highlighted) {
        accent.copy(alpha = 0.34f)
    } else {
        tint
    }
    val glassBrush = remember(opaque, baseTint) {
        if (opaque) {
            // 深色实底 + 极弱顶部反光：保留玻璃质感但完全不透视；底色统一为暖粉调深色
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF302433),
                    0.45f to Color(0xFF211926),
                    1.0f to Color(0xFF171019)
                )
            )
        } else {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.12f),
                    0.45f to baseTint.copy(alpha = 0.20f),
                    1.0f to baseTint.copy(alpha = 0.38f)
                )
            )
        }
    }
    val rimBrush = remember(highlighted, accent) {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.42f),
                0.4f to Color.White.copy(alpha = 0.06f),
                // 玻璃底缘高光：未选中为柔和强调色，选中 / 激活态更明显
                1.0f to if (highlighted) accent.copy(alpha = 0.55f)
                else accent.copy(alpha = 0.24f)
            ),
            start = Offset(0f, 0f),
            end = Offset(1400f, 1400f)
        )
    }
    // 关闭默认 ripple：未指定 shape 时 clickable 的水波纹边界是矩形，
    // 在深色玻璃上会闪出黑色方块；改用「中心内容按压弹跳」作为点击反馈。
    // 仅在可交互表面监听按压，并在 graphicsLayer 阶段读 state.value，按压弹跳零重组。
    val contentScaleState = if (interactionSource != null) {
        val pressed by interactionSource.collectIsPressedAsState()
        animateFloatAsState(
            targetValue = if (pressed) 0.82f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessHigh
            ),
            label = "glass content bounce"
        )
    } else {
        null
    }

    val shadowModifier = if (castShadow) {
        Modifier.shadow(
            elevation = 16.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.18f),
            spotColor = Color.Black.copy(alpha = 0.26f)
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(clickModifier)
            .then(boundsModifier)
            .then(shadowModifier)
            .background(glassBrush, shape)
            .border(BorderStroke(1.dp, rimBrush), shape)
            // 使用 drawWithCache 缓存全部渐变 Brush 与几何参数，滑动期间每帧 0 临时对象分配
            .drawWithCache {
                val radius = shape.topStart.toPx(size, this)
                val inset = 1.2.dp.toPx()
                val topHighlightSize = Size(size.width, size.height * 0.38f)
                val topCornerRadius = CornerRadius(radius, radius)
                val topHighlightBrush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.28f),
                        0.5f to Color.White.copy(alpha = 0.03f),
                        1.0f to Color.Transparent
                    ),
                    startY = 0f,
                    endY = topHighlightSize.height
                )
                val lensCenter = Offset(size.width * 0.24f, size.height * 0.10f)
                val lensRadius = (maxOf(size.width, size.height) * 0.55f).coerceAtLeast(1f)
                val lensBrush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.16f),
                        0.6f to Color.White.copy(alpha = 0.02f),
                        1.0f to Color.Transparent
                    ),
                    center = lensCenter,
                    radius = lensRadius
                )
                val bevelTopLeft = Offset(inset, inset)
                val bevelSize = Size(
                    (size.width - inset * 2f).coerceAtLeast(0f),
                    (size.height - inset * 2f).coerceAtLeast(0f)
                )
                val bevelRadius = (radius - inset).coerceAtLeast(0f)
                val bevelCornerRadius = CornerRadius(bevelRadius, bevelRadius)
                val bevelStroke = Stroke(width = 0.8.dp.toPx())
                val bevelBrush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.24f),
                        0.55f to Color.White.copy(alpha = 0.02f),
                        1.0f to Color.Transparent
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )

                onDrawWithContent {
                    drawContent()
                    drawRoundRect(
                        brush = topHighlightBrush,
                        topLeft = Offset.Zero,
                        size = topHighlightSize,
                        cornerRadius = topCornerRadius
                    )
                    drawCircle(
                        brush = lensBrush,
                        radius = lensRadius,
                        center = lensCenter
                    )
                    drawRoundRect(
                        brush = bevelBrush,
                        topLeft = bevelTopLeft,
                        size = bevelSize,
                        cornerRadius = bevelCornerRadius,
                        style = bevelStroke
                    )
                }
            }
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        if (contentScaleState != null) {
            // 只让中心的图标/文字跳动，玻璃本体保持不动
            Box(
                modifier = Modifier.graphicsLayer {
                    val s = contentScaleState.value
                    scaleX = s
                    scaleY = s
                },
                contentAlignment = Alignment.Center,
                content = content
            )
        } else {
            content()
        }
    }
}
