package io.github.roc9579.biliflow.ui.feed

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput

/**
 * 播放页统一手势层：
 * - 单击：暂停/播放
 * - 双击：打开评论区
 * - 双指捏合：放大/缩小画面
 * - 长按：临时把当前播放速度翻倍
 * - 长按下滑：锁定该倍速（松手后不恢复）
 *
 * 关键约束：VerticalPager 必须接管普通竖向拖动，所以本层只在「已确认属于自己」的
 * 手势（长按、缩放、tap 抬起）上 consume 事件，其余一律放行给父级 pager。
 * 超时检测使用 AwaitPointerEventScope 自带的 withTimeoutOrNull（受限协程作用域可用）。
 */
internal fun Modifier.playerGestures(
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: (locked: Boolean) -> Unit,
    onLockProgress: (Float) -> Unit,
    onZoom: (Float) -> Unit,
    currentZoom: () -> Float,
    lockThresholdPx: Float
): Modifier = pointerInput(Unit) {
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
    val slop = viewConfiguration.touchSlop

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var longPressFired = false
        var locked = false
        var pinchActive = false
        var pinchStartSpan = 1f
        var pinchBaseZoom = 1f
        var dragAccum = 0f
        var tapValid = true
        val longPressY = down.position.y
        var upPos: Offset? = null
        var finished = false
        var elapsed = 0L

        while (!finished) {
            // 仍是 tap 候选时，用带超时的等待检测「按住不动」的长按
            val event: PointerEvent? = if (!longPressFired && !pinchActive && tapValid) {
                val remaining = longPressTimeout - elapsed
                if (remaining > 0L) {
                    withTimeoutOrNull(remaining) { awaitPointerEvent() }
                } else {
                    null
                }
            } else {
                awaitPointerEvent()
            }

            if (event == null) {
                longPressFired = true
                tapValid = false
                onLongPressStart()
                continue
            }

            elapsed = (event.changes.maxOfOrNull { it.uptimeMillis } ?: down.uptimeMillis) -
                down.uptimeMillis
            val pressed = event.changes.filter { it.pressed }

            when {
                // 双指：捏合缩放画面
                pressed.size >= 2 -> {
                    tapValid = false
                    if (longPressFired) {
                        onLockProgress(0f)
                        onLongPressEnd(locked)
                        longPressFired = false
                    }
                    val span = (pressed[0].position - pressed[1].position).getDistance()
                    if (!pinchActive) {
                        pinchActive = true
                        pinchStartSpan = span.coerceAtLeast(1f)
                        pinchBaseZoom = currentZoom()
                    } else {
                        onZoom((pinchBaseZoom * span / pinchStartSpan).coerceIn(1f, 4f))
                    }
                    event.changes.forEach { it.consume() }
                }

                // 双指回到单指：本手势不再参与其它判定
                pinchActive -> {
                    tapValid = false
                    pinchActive = false
                    event.changes.forEach { it.consume() }
                }

                // 长按中：消费移动，检测下滑锁定与松手恢复
                longPressFired -> {
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.first()
                    if (change.changedToUp()) {
                        onLockProgress(0f)
                        onLongPressEnd(locked)
                        change.consume()
                        tapValid = false
                    } else {
                        // 下滑距离映射到 0..1，驱动右下角速度按钮的圆环动画
                        val drag = change.position.y - longPressY
                        onLockProgress((drag / lockThresholdPx).coerceIn(0f, 1f))
                        if (drag > lockThresholdPx) locked = true
                        event.changes.forEach { it.consume() }
                    }
                }

                else -> {
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.first()
                    dragAccum += (change.position - change.previousPosition).getDistance()
                    when {
                        change.changedToUp() -> {
                            upPos = change.position
                            if (change.isConsumed) tapValid = false
                        }
                        // 明显位移：放弃 tap 与长按，把滑动让给 pager
                        dragAccum > slop -> tapValid = false
                        change.isConsumed -> tapValid = false
                    }
                }
            }
            if (event.changes.none { it.pressed }) finished = true
        }

        if (tapValid && upPos != null) {
            if (waitForSecondTap(doubleTapTimeout, slop)) onDoubleTap() else onTap()
        }
        onLockProgress(0f)
    }
}

/** 等待双击窗口内的第二击；期间出现拖动则取消 tap；返回是否构成双击。 */
private suspend fun AwaitPointerEventScope.waitForSecondTap(timeout: Long, slop: Float): Boolean {
    val result = withTimeoutOrNull(timeout) {
        var moved = 0f
        var secondTap = false
        var done = false
        while (!done) {
            val event = awaitPointerEvent()
            for (change in event.changes) {
                if (change.pressed) {
                    moved += (change.position - change.previousPosition).getDistance()
                }
            }
            if (moved > slop) {
                done = true
            } else {
                val newDown = event.changes.firstOrNull { it.changedToDown() }
                if (newDown != null && event.changes.count { it.pressed } == 1) {
                    // 消费掉第二击，避免 pager 或按钮误响应
                    do {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    secondTap = true
                    done = true
                }
            }
        }
        secondTap
    }
    return result ?: false
}
