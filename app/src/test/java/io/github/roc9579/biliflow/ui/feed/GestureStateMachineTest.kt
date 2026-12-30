package io.github.roc9579.biliflow.ui.feed

import org.junit.Assert.assertEquals
import org.junit.Test

/** 验收清单（UX_SPEC §4 / §7）：双击中央打开评论区不得触发单击暂停；拖动与长按不得串出点击。 */
class GestureStateMachineTest {

    @Test
    fun doubleTapCenterOpensComments_neverEmitsSingleTapPause() {
        val machine = GestureStateMachine(doubleTapTimeoutMs = 250L)
        machine.onDown()
        assertEquals(250L, machine.onFirstUp(timeMs = 1000L, xRatio = 0.5f))
        val action = machine.onSecondDown(xRatio = 0.52f, nowMs = 1150L)
        assertEquals(GestureAction.OpenComments, action)
        assertEquals(Phase.Idle, machine.phase)
        // 双击窗口已作废，不会再输出 TogglePlay
        assertEquals(GestureAction.Ignore, machine.onDoubleTapTimeout())
    }

    @Test
    fun doubleTapInCenterQuarters_opensComments() {
        val machine = GestureStateMachine(doubleTapTimeoutMs = 250L)
        // 中央 2/4 区间两端（0.25 / 0.75）都属于评论区
        listOf(0.26f, 0.5f, 0.74f).forEach { x ->
            machine.onDown()
            machine.onFirstUp(timeMs = 2000L, xRatio = x)
            assertEquals(GestureAction.OpenComments, machine.onSecondDown(x, 2100L))
        }
    }

    @Test
    fun doubleTapLeftSeeksBack_withoutPause() {
        val machine = GestureStateMachine()
        machine.onDown()
        machine.onFirstUp(timeMs = 1000L, xRatio = 0.15f)
        assertEquals(GestureAction.SeekBack, machine.onSecondDown(0.16f, 1120L))
    }

    @Test
    fun doubleTapRightSeeksForward_withoutPause() {
        val machine = GestureStateMachine()
        machine.onDown()
        machine.onFirstUp(timeMs = 1000L, xRatio = 0.85f)
        assertEquals(GestureAction.SeekForward, machine.onSecondDown(0.84f, 1120L))
    }

    @Test
    fun slowSingleTap_emitsTogglePlayOnly() {
        val machine = GestureStateMachine(doubleTapTimeoutMs = 250L)
        machine.onDown()
        machine.onFirstUp(timeMs = 1000L, xRatio = 0.5f)
        assertEquals(0L, machine.remainingDoubleTapWaitMs(1400L))
        assertEquals(GestureAction.TogglePlay, machine.onDoubleTapTimeout())
    }

    @Test
    fun defaultDoubleTapWindowMatchesSpec250ms() {
        val machine = GestureStateMachine()
        machine.onDown()
        assertEquals(250L, machine.onFirstUp(timeMs = 1000L, xRatio = 0.5f))
    }

    @Test
    fun dragCancelsPendingTap() {
        val machine = GestureStateMachine(touchSlopPx = 8f)
        machine.onDown()
        assertEquals(true, machine.onMoved(12f))
        assertEquals(Phase.Dragging, machine.phase)
        assertEquals(0L, machine.onFirstUp(1000L, 0.5f))
        assertEquals(GestureAction.Ignore, machine.onDoubleTapTimeout())
    }

    @Test
    fun longPressCancelsPendingTap() {
        val machine = GestureStateMachine()
        machine.onDown()
        machine.onNonTapGesture()
        assertEquals(Phase.LongPressing, machine.phase)
        assertEquals(0L, machine.onFirstUp(1000L, 0.5f))
    }

    @Test
    fun secondTapOutsideTimeout_isIgnored() {
        val machine = GestureStateMachine(doubleTapTimeoutMs = 250L)
        machine.onDown()
        machine.onFirstUp(timeMs = 1000L, xRatio = 0.5f)
        assertEquals(GestureAction.Ignore, machine.onSecondDown(0.5f, 1400L))
    }

    @Test
    fun resetClearsHalfFinishedGesture() {
        val machine = GestureStateMachine()
        machine.onDown()
        machine.onFirstUp(timeMs = 1000L, xRatio = 0.5f)
        machine.reset()
        assertEquals(Phase.Idle, machine.phase)
        assertEquals(GestureAction.Ignore, machine.onDoubleTapTimeout())
    }

    @Test
    fun customPerZoneTapAndLongPressBindingsSupportCleanMode() {
        val config = GestureConfig(
            GestureConfig.defaultBindings() + mapOf(
                GestureSlot.SINGLE_LEFT to GestureBehavior.TOGGLE_CLEAN_MODE,
                GestureSlot.SINGLE_RIGHT to GestureBehavior.LIKE,
                GestureSlot.DOUBLE_CENTER to GestureBehavior.TOGGLE_CLEAN_MODE,
                GestureSlot.DOUBLE_LEFT to GestureBehavior.NONE,
                GestureSlot.LONG_CENTER to GestureBehavior.TOGGLE_CLEAN_MODE
            )
        )
        val machine = GestureStateMachine(doubleTapTimeoutMs = 250L)

        // 左侧单击（超时）输出绑定行为：开关清爽模式
        machine.onDown()
        machine.onFirstUp(timeMs = 1000L, xRatio = 0.12f)
        assertEquals(GestureBehavior.TOGGLE_CLEAN_MODE, machine.onDoubleTapTimeoutBehavior(config))

        // 右侧单击输出点赞
        machine.onDown()
        machine.onFirstUp(timeMs = 2000L, xRatio = 0.88f)
        assertEquals(GestureBehavior.LIKE, machine.onDoubleTapTimeoutBehavior(config))

        // 中央双击输出开关清爽模式，不触发单击
        machine.onDown()
        machine.onFirstUp(timeMs = 3000L, xRatio = 0.5f)
        assertEquals(GestureBehavior.TOGGLE_CLEAN_MODE, machine.onSecondDownBehavior(0.51f, 3120L, config))

        // 左侧双击设为 NONE，支持跳过 250ms 等待
        assertEquals(false, config.hasDoubleTapIn(TapZone.LEFT))
        assertEquals(true, config.hasDoubleTapIn(TapZone.CENTER))

        // 长按分区（三等分）支持绑定清爽模式
        assertEquals(GestureBehavior.TOGGLE_CLEAN_MODE, config.forLongPress(TapZone.ofThirds(0.5f)))
        assertEquals(GestureBehavior.SPEED_BOOST, config.forLongPress(TapZone.ofThirds(0.1f)))
    }

    @Test
    fun speedBoostIsOnlyAvailableForLongPressSlots() {
        assertEquals(false, GestureBehavior.SPEED_BOOST in GestureBehavior.optionsFor(GestureSlot.SINGLE_LEFT))
        assertEquals(false, GestureBehavior.SPEED_BOOST in GestureBehavior.optionsFor(GestureSlot.DOUBLE_CENTER))
        assertEquals(true, GestureBehavior.SPEED_BOOST in GestureBehavior.optionsFor(GestureSlot.LONG_CENTER))
        assertEquals(
            GestureBehavior.TOGGLE_PLAY,
            GestureBehavior.fromNameOrDefault("UNKNOWN_BEHAVIOR", GestureBehavior.TOGGLE_PLAY)
        )
    }
}
