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
 * 播放页统一手势层（支持屏幕左 / 中 / 右区域单击、双击、长按完全自定义）：
 * - 单击 / 双击：按左 1/4、中央 2/4、右 1/4 查询 [GestureConfig]；若该区域未绑定双击，单击零延迟直出
 * - 长按：按左 1/3、中央 1/3、右 1/3 查询 [GestureConfig]；绑定 [GestureBehavior.SPEED_BOOST] 时
 *   触发临时倍速 + 下滑锁定（任意区域均可绑定）；绑定其它行为时直接执行对应自定义操作
 * - 双指捏合：放大 / 缩小画面
 *
 * 所有状态读取均通过稳定函数引用完成，`pointerInput(machine)` 不会在滚动或重组时重建。
 */
internal fun Modifier.playerGestures(
    machine: GestureStateMachine,
    gestureConfig: () -> GestureConfig,
    onBehavior: (GestureBehavior) -> Unit,
    onLongPressSpeedStart: () -> Unit,
    onLongPressSpeedEnd: (locked: Boolean) -> Unit,
    onLockProgress: (Float) -> Unit,
    onZoom: (Float) -> Unit,
    currentZoom: () -> Float,
    lockThresholdPx: Float
): Modifier = pointerInput(machine) {
    val width = size.width.coerceAtLeast(1).toFloat()
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val slop = viewConfiguration.touchSlop

    awaitEachGesture {
        machine.reset()
        val down = awaitFirstDown(requireUnconsumed = false)
        machine.onDown()
        val xRatio = (down.position.x / width).coerceIn(0f, 1f)
        val longPressZone = TapZone.ofThirds(xRatio)
        var longPressFired = false
        var longPressIsSpeed = false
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
                val longBehavior = gestureConfig().forLongPress(longPressZone)
                longPressIsSpeed = longBehavior == GestureBehavior.SPEED_BOOST
                when (longBehavior) {
                    GestureBehavior.SPEED_BOOST -> onLongPressSpeedStart()
                    GestureBehavior.NONE -> Unit
                    else -> onBehavior(longBehavior)
                }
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
                        onLongPressSpeedEnd(locked)
                        longPressFired = false
                        longPressIsSpeed = false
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

                // 长按中：倍速模式跟踪下滑锁定进度；其它长按行为仅消费事件避免穿透
                longPressFired -> {
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.first()
                    if (change.changedToUp()) {
                        if (longPressIsSpeed) {
                            onLockProgress(0f)
                            onLongPressSpeedEnd(locked)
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
            val config = gestureConfig()
            val tapZone = TapZone.of(xRatio)
            if (!config.hasDoubleTapIn(tapZone)) {
                // 该区域未配置双击行为：零延迟直接执行单击行为
                machine.reset()
                val single = config.forSingleTap(tapZone)
                if (single != GestureBehavior.NONE) onBehavior(single)
            } else {
                machine.onFirstUp(SystemClock.uptimeMillis(), xRatio)
                val behavior = waitForSecondTapBehavior(machine, slop, width, config)
                if (behavior != GestureBehavior.NONE) onBehavior(behavior)
            }
        }
        onLockProgress(0f)
    }
}

/** 等待双击窗口内的第二击；超时由状态机按第一击区域输出自定义单击行为。 */
private suspend fun AwaitPointerEventScope.waitForSecondTapBehavior(
    machine: GestureStateMachine,
    slop: Float,
    width: Float,
    config: GestureConfig
): GestureBehavior {
    val waitMs = machine.remainingDoubleTapWaitMs(SystemClock.uptimeMillis()).coerceAtLeast(1L)
    val result = withTimeoutOrNull(waitMs) {
        var moved = 0f
        var resolved: GestureBehavior? = null
        while (resolved == null) {
            val event = awaitPointerEvent()
            for (change in event.changes) {
                if (change.pressed) moved += (change.position - change.previousPosition).getDistance()
            }
            if (moved > slop) {
                machine.reset()
                resolved = GestureBehavior.NONE
            } else {
                val newDown = event.changes.firstOrNull { it.changedToDown() }
                if (newDown != null && event.changes.count { it.pressed } == 1) {
                    do {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    resolved = machine.onSecondDownBehavior(
                        (newDown.position.x / width).coerceIn(0f, 1f),
                        SystemClock.uptimeMillis(),
                        config
                    )
                }
            }
        }
        resolved
    }
    return result ?: machine.onDoubleTapTimeoutBehavior(config)
}
