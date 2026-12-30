package io.github.roc9579.biliflow.ui.feed

/**
 * 不依赖 Compose 的纯 Kotlin 手势消歧状态机。
 *
 * 交互冲突的根因：单击暂停与双击快进 / 打开评论区都在「抬起手指」时产生，
 * 如果单击立即生效，第二次按下就必然先暂停一次。这里把「第一次抬起」
 * 放进 [Phase.WaitingSecondTap] 挂起，只有在双击窗口超时后才输出 [GestureAction.TogglePlay]；
 * 窗口内出现第二击则直接输出双击动作并彻底丢弃单击，绝不会串出暂停。
 * 拖动 / 捏合 / 长按都会取消待判定的点击，避免与 VerticalPager 抢事件。
 */

/** 按下点的横向分区（用于双击快退 / 打开评论区 / 快进）。 */
enum class TapZone {
    LEFT, CENTER, RIGHT;

    companion object {
        fun of(xRatio: Float): TapZone = when {
            xRatio < 0.25f -> LEFT
            xRatio > 0.75f -> RIGHT
            else -> CENTER
        }
    }
}

/** 手势状态机对外输出的唯一动作集合：UI 只执行动作，不再自行组合布尔标志。 */
sealed interface GestureAction {
    data object TogglePlay : GestureAction
    data object SeekBack : GestureAction
    data object SeekForward : GestureAction
    /** 双击画面中央打开评论区（UX_SPEC §4）：不得触发 [TogglePlay]。 */
    data object OpenComments : GestureAction
    data object Ignore : GestureAction
}

enum class Phase {
    Idle,
    /** 手指按下、尚未确认是点击还是拖动 / 长按。 */
    TapPending,
    /** 第一击已抬起，等待双击窗口内的第二击。 */
    WaitingSecondTap,
    LongPressing,
    Dragging,
    Pinching
}

/**
 * @param doubleTapTimeoutMs 两次点击的最大间隔（对齐 UX_SPEC §4：250ms）
 * @param touchSlopPx 判定为拖动的最小累计位移
 * @param secondTapSlopPx 第二击相对第一击允许的最大横向偏移
 */
class GestureStateMachine(
    private val doubleTapTimeoutMs: Long = 250L,
    private val touchSlopPx: Float = 8f,
    private val secondTapSlopPx: Float = 48f
) {
    var phase: Phase = Phase.Idle
        private set

    private var firstTapTimeMs = -1L
    private var firstTapX = 0f
    private var firstTapZone = TapZone.CENTER

    /** 恢复操作：任何异常 / 页面切走时调用，清空全部待判定状态，防止下一次手势被旧窗口污染。 */
    fun reset() {
        phase = Phase.Idle
        firstTapTimeMs = -1L
        firstTapX = 0f
        firstTapZone = TapZone.CENTER
    }

    /** 手指按下：进入点击候选态。 */
    fun onDown() {
        phase = Phase.TapPending
    }

    /** 累计位移超过 touchSlop：放弃点击与双击窗口，把后续事件让给 VerticalPager。 */
    fun onMoved(accumulatedDistancePx: Float): Boolean {
        if (accumulatedDistancePx <= touchSlopPx) return false
        reset()
        phase = Phase.Dragging
        return true
    }

    /** 长按 / 捏合开始：同样取消待判定点击。 */
    fun onNonTapGesture(pinching: Boolean = false) {
        reset()
        phase = if (pinching) Phase.Pinching else Phase.LongPressing
    }

    /**
     * 第一击抬起：不立刻返回 TogglePlay，而是挂起等待第二击。
     * @return 双击窗口剩余时长（毫秒）；<= 0 表示本次手势不进入等待。
     */
    fun onFirstUp(timeMs: Long, xRatio: Float): Long {
        if (phase != Phase.TapPending) return 0L
        firstTapTimeMs = timeMs
        firstTapX = xRatio
        firstTapZone = TapZone.of(xRatio)
        phase = Phase.WaitingSecondTap
        return doubleTapTimeoutMs
    }

    /** 双击窗口剩余时长。 */
    fun remainingDoubleTapWaitMs(nowMs: Long): Long =
        (doubleTapTimeoutMs - (nowMs - firstTapTimeMs)).coerceAtLeast(0L)

    /**
     * 窗口内出现第二击：按横向分区输出双击动作，并彻底吞掉第一击的单击暂停。
     * 第二击横向偏移过大时视为两次独立单击，不合并为双击。
     */
    fun onSecondDown(xRatio: Float, nowMs: Long): GestureAction {
        if (phase != Phase.WaitingSecondTap || remainingDoubleTapWaitMs(nowMs) <= 0L ||
            kotlin.math.abs(xRatio - firstTapX) * 1000f > secondTapSlopPx
        ) {
            reset()
            return GestureAction.Ignore
        }
        val zone = TapZone.of(xRatio)
        // 左右 1/4 快退 / 快进；中央 2/4 打开评论区（UX_SPEC §4）；分区以第二击为准
        val action = when {
            zone == TapZone.LEFT && firstTapZone == TapZone.LEFT -> GestureAction.SeekBack
            zone == TapZone.RIGHT && firstTapZone == TapZone.RIGHT -> GestureAction.SeekForward
            else -> GestureAction.OpenComments
        }
        reset()
        return action
    }

    /** 双击窗口超时：确认是真正的单击，此时才输出暂停 / 播放。 */
    fun onDoubleTapTimeout(): GestureAction {
        if (phase != Phase.WaitingSecondTap) return GestureAction.Ignore
        reset()
        return GestureAction.TogglePlay
    }
}
