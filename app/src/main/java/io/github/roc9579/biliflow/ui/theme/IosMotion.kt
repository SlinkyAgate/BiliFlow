package io.github.roc9579.biliflow.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Apple / iOS 风格动效规范（参考 HIG 的「有目的、可中断、有层级」原则）：
 * - 标准曲线接近 iOS 的 ease-out：cubic-bezier(0.32, 0.72, 0, 1)
 * - 全屏页面推入 420ms / 推出 320ms，底层页面同步向左视差 30% 并轻微缩小、压暗
 * - 抽屉 420ms 从左侧滑入，底层页面缩放 0.945 并向右让位
 * - 弹层 / 评论面板使用低回弹 spring；所有时长均遵循系统「移除动画」缩放
 */
object IosMotion {
    const val PUSH_MS = 420
    const val POP_MS = 320
    const val SHEET_MS = 400
    const val FADE_MS = 220
    const val EXPAND_MS = 300

    /** iOS 标准缓动（近似 ease-out）。 */
    val Standard: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    /** 强调缓出，用于弹层底部的自然落位。 */
    val Decelerate: Easing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1f)

    /** 强调缓入，用于退出 / 收起。 */
    val Accelerate: Easing = CubicBezierEasing(0.4f, 0.0f, 1.0f, 1f)

    fun pushEnter(): EnterTransition =
        slideInHorizontally(tween(PUSH_MS, easing = Standard)) { it } +
            fadeIn(tween(FADE_MS))

    fun pushExit(): ExitTransition =
        slideOutHorizontally(tween(POP_MS, easing = Standard)) { it } +
            fadeOut(tween(180))

    fun tabEnter(): EnterTransition =
        fadeIn(tween(FADE_MS)) + slideInVertically(tween(260, easing = Standard)) { it / 14 }

    fun tabExit(): ExitTransition = fadeOut(tween(160))

    /** 抽屉子页（菜单 <-> 设置 / 关于）的推入推出转场。 */
    fun subPageTransform(forward: Boolean): ContentTransform {
        val enter = slideInHorizontally(tween(300, easing = Standard)) { if (forward) it / 3 else -it / 3 } +
            fadeIn(tween(FADE_MS))
        val exit = slideOutHorizontally(tween(240, easing = Standard)) { if (forward) -it / 3 else it / 3 } +
            fadeOut(tween(150))
        return enter togetherWith exit
    }

    /** 评论面板 / 底部弹层的 spring 上滑与加速收起。 */
    fun sheetEnter(): EnterTransition =
        slideInVertically(animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f)) { it } +
            fadeIn(tween(180))

    fun sheetExit(): ExitTransition =
        slideOutVertically(tween(280, easing = Accelerate)) { it } + fadeOut(tween(200))
}

/** iOS 式底部弹层圆角（24dp）。 */
val IosSheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

/** iOS 式底部弹层遮罩。 */
val IosSheetScrim: Color = Color.Black.copy(alpha = 0.56f)

/** iOS 式短横条 drag handle。 */
@Composable
fun IosSheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 5.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.26f))
        )
    }
}
