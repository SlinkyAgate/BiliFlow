package io.github.roc9579.biliflow.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 视觉规范：暗色暖粉调底 + 全站统一的浅粉强调色（BiliPink，即「弹幕 开 / 已赞」所用浅粉）、
 * 20–28dp 圆角与胶囊 Bar。页面底色、玻璃、弹层、抽屉等全部围绕同一浅粉色系统一色调，
 * 不再混用偏蓝 / 偏紫的底色。
 */
object BiliFlowTokens {
    // 深色底：带一点暖粉调的近黑与层级表面
    val Background = Color(0xFF17121A)
    val Surface = Color(0xFF231C27)
    val SurfaceElevated = Color(0xFF2E2533)
    // 全站唯一强调色：浅粉
    val BiliPink = Color(0xFFFB7299)
    val BiliPinkSoft = Color(0xFFFB7299).copy(alpha = 0.18f)
    val TextPrimary = Color(0xFFF8F2F6)
    val TextMuted = Color(0xFFB7A7B3)

    val CornerMedium = 20.dp
    val CornerLarge = 28.dp
    val Capsule = 50.dp
}
