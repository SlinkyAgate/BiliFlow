package io.github.roc9579.biliflow.ui.feed

import android.os.SystemClock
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
 * 播放页统一手势层（横向分区，抖音式）：
 * - 单击：暂停 / 播放（只在双击窗口超时后触发，绝不会被双击打断）
 * - 双击：左 1/4 快退 10s，中央 2/4 打开评论区（不暂停），右 1/4 快进 10s
 * - 双指捏合：放大 / 缩小画面
 * - 长按左 1/3 或右 1/3：临时把当前播放速度翻倍；长按下滑锁定该倍速（松手后不恢复），
 *   锁定进度随手指实时联动，滑满后未松手又上滑回阈值内即取消锁定
 * - 长按中间 1/3：通过 [onLongPressCenter] 呼出抖音式功能面板
 *
 * 点击与双击的消歧 / 状态迁移全部委托给纯 Kotlin 的 [GestureStateMachine]：
 * 拖动、捏合、长按一律取消待判定点击；VerticalPager 接管普通竖向拖动，
 * 本层只在「已确认属于自己」的手势上 consume 事件，其余放行给父级 pager。
 */
internal fun Modifier.playerGestures(
    machine: GestureStateMachine,
    onAction: (GestureAction) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: (locked: Boolean) -> Unit,
    onLockProgress: (Float) -> Unit,
    onZoom: (Float) -> Unit,
    currentZoom: () -> Float,
    lockThresholdPx: Float,
    onLongPressCenter: () -> Unit = {}
): Modifier = pointerInput(machine) {
    val width = size.width.coerceAtLeast(1).toFloat()
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val slop = viewConfiguration.touchSlop

    awaitEachGesture {
        machine.reset()
        val down = awaitFirstDown(requireUnconsumed = false)
        machine.onDown()
        // 按下点的横向比例决定长按分区：左右各 1/3 倍速，中间 1/3 预留功能面板
        val xRatio = (down.position.x / width).coerceIn(0f, 1f)
        val longPressIsSpeed = xRatio < 1f / 3f || xRatio > 2f / 3f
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
                machine.onNonTapGesture()
                if (longPressIsSpeed) onLongPressStart() else onLongPressCenter()
                continue
            }

            elapsed = (event.changes.maxOfOrNull { it.uptimeMillis } ?: down.uptimeMillis) -
                down.uptimeMillis
            val pressed = event.changes.filter { it.pressed }

            when {
                // 双指：捏合缩放画面
                pressed.size >= 2 -> {
                    tapValid = false
                    machine.onNonTapGesture(pinching = true)
                    if (longPressFired && longPressIsSpeed) {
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
                    event.changes.forEach { it.consume() }
                }

                // 长按中：仅左右 1/3 消费移动并检测下滑锁定；中间 1/3 不触发倍速
                longPressFired -> {
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.first()
                    if (change.changedToUp()) {
                        if (longPressIsSpeed) {
                            onLockProgress(0f)
                            onLongPressEnd(locked)
                        }
                        change.consume()
                        tapValid = false
                    } else if (longPressIsSpeed) {
                        val drag = change.position.y - longPressY
                        onLockProgress((drag / lockThresholdPx).coerceIn(0f, 1f))
                        locked = drag > lockThresholdPx
                        event.changes.forEach { it.consume() }
                    } else {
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
                        machine.onMoved(dragAccum) -> tapValid = false
                        change.isConsumed -> tapValid = false
                    }
                }
            }
            if (event.changes.none { it.pressed }) finished = true
        }

        if (tapValid && upPos != null) {
            // 第一击挂起等待双击窗口；窗口内第二击输出 OpenComments/Seek 并吞掉单击暂停
            machine.onFirstUp(SystemClock.uptimeMillis(), xRatio)
            onAction(waitForSecondTap(machine, slop, width))
        }
        onLockProgress(0f)
    }
}

/** 等待双击窗口内的第二击；超时才由状态机确认单击暂停。 */
private suspend fun AwaitPointerEventScope.waitForSecondTap(
    machine: GestureStateMachine,
    slop: Float,
    width: Float
): GestureAction {
    val waitMs = machine.remainingDoubleTapWaitMs(SystemClock.uptimeMillis()).coerceAtLeast(1L)
    val result = withTimeoutOrNull(waitMs) {
        var moved = 0f
        var action: GestureAction? = null
        while (action == null) {
            val event = awaitPointerEvent()
            for (change in event.changes) {
                if (change.pressed) moved += (change.position - change.previousPosition).getDistance()
            }
            if (moved > slop) {
                machine.reset()
                action = GestureAction.Ignore
            } else {
                val newDown = event.changes.firstOrNull { it.changedToDown() }
                if (newDown != null && event.changes.count { it.pressed } == 1) {
                    // 消费掉第二击，避免 pager 或按钮误响应
                    do {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    action = machine.onSecondDown(
                        (newDown.position.x / width).coerceIn(0f, 1f),
                        SystemClock.uptimeMillis()
                    )
                }
            }
        }
        action
    }
    return result ?: machine.onDoubleTapTimeout()
}
