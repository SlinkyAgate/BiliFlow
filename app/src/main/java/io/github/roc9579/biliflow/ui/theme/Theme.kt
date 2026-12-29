package io.github.roc9579.biliflow.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColors = darkColorScheme(
    primary = BiliFlowTokens.BiliPink,
    onPrimary = BiliFlowTokens.TextPrimary,
    background = BiliFlowTokens.Background,
    surface = BiliFlowTokens.Surface,
    surfaceVariant = BiliFlowTokens.SurfaceElevated,
    onSurface = BiliFlowTokens.TextPrimary,
    onSurfaceVariant = BiliFlowTokens.TextMuted,
    // 错误提示同样归入统一的浅粉配色，不再混入系统红色
    error = BiliFlowTokens.BiliPink,
    onError = BiliFlowTokens.TextPrimary
)

@Composable
fun BiliFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
