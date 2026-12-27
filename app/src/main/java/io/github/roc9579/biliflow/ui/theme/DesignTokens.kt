package io.github.roc9579.biliflow.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** 视觉规范：暗色深灰蓝底 + B 站粉点缀、20–28dp 圆角与胶囊 Bar。 */
object BiliFlowTokens {
    val Background = Color(0xFF0F1623)
    val Surface = Color(0xFF1A2436)
    val SurfaceElevated = Color(0xFF243149)
    val BiliPink = Color(0xFFFB7299)
    val BiliPinkSoft = Color(0xFFFB7299).copy(alpha = 0.18f)
    val TextPrimary = Color(0xFFF4F7FB)
    val TextMuted = Color(0xFF9AA8C0)

    val CornerMedium = 20.dp
    val CornerLarge = 28.dp
    val Capsule = 50.dp
}
