package io.github.roc9579.biliflow.ui.feed

/**
 * 不依赖 Compose 的纯 Kotlin 手势消歧状态机。
 *
 * 交互冲突的根因：单击暂停与双击快进 / 打开评论区都在「抬起手指」时产生，
 * 如果单击立即生效，第二次按下就必然先暂停一次。这里把「第一次抬起」
 * 放进 [Phase.WaitingSecondTap] 挂起，只有在双击窗口超时后才输出单击动作；
 * 窗口内出现第二击则直接输出双击动作并彻底丢弃单击，绝不会串出暂停。
 * 拖动 / 捏合 / 长按都会取消待判定的点击，避免与 VerticalPager 抢事件。
 */

/** 按下点的横向分区（左 / 中 / 右）。 */
enum class TapZone(val label: String) {
    LEFT("左侧"),
    CENTER("中央"),
    RIGHT("右侧");

    companion object {
        /** 点击分区：左 1/4、中央 2/4、右 1/4（对齐 UX_SPEC §4）。 */
        fun of(xRatio: Float): TapZone = when {
            xRatio < 0.25f -> LEFT
            xRatio > 0.75f -> RIGHT
            else -> CENTER
        }

        /** 长按分区：左 1/3、中央 1/3、右 1/3。 */
        fun ofThirds(xRatio: Float): TapZone = when {
            xRatio < 1f / 3f -> LEFT
            xRatio > 2f / 3f -> RIGHT
            else -> CENTER
        }
    }
}

/** 播放页可绑定的自定义手势行为。 */
enum class GestureBehavior(val label: String, val longPressOnly: Boolean = false) {
    NONE("无操作"),
    TOGGLE_PLAY("播放 / 暂停"),
    SEEK_BACK("快退 10 秒"),
    SEEK_FORWARD("快进 10 秒"),
    OPEN_COMMENTS("打开评论区"),
    LIKE("点赞 / 取消点赞"),
    TRIPLE_ACTION("一键三连"),
    TOGGLE_DANMAKU("开关弹幕"),
    OPEN_QUICK_ACTIONS("打开功能面板"),
    OPEN_DETAIL("打开视频详情"),
    TOGGLE_CLEAN_MODE("开关清爽模式"),
    SPEED_BOOST("长按倍速（下滑锁定）", longPressOnly = true);

    companion object {
        fun optionsFor(slot: GestureSlot): List<GestureBehavior> =
            if (slot.supportsSpeedBoost) entries else entries.filterNot { it.longPressOnly }

        fun fromNameOrDefault(raw: String?, default: GestureBehavior): GestureBehavior =
            entries.firstOrNull { it.name == raw } ?: default
    }
}

/** 屏幕左 / 中 / 右三个区域 × 单击 / 双击 / 长按共 9 个可自定义槽位。 */
enum class GestureSlot(
    val key: String,
    val zone: TapZone,
    val kindLabel: String,
    val label: String,
    val supportsSpeedBoost: Boolean,
    val defaultBehavior: GestureBehavior
) {
    SINGLE_LEFT("single_left", TapZone.LEFT, "单击", "左侧单击", false, GestureBehavior.TOGGLE_PLAY),
    SINGLE_CENTER("single_center", TapZone.CENTER, "单击", "中央单击", false, GestureBehavior.TOGGLE_PLAY),
    SINGLE_RIGHT("single_right", TapZone.RIGHT, "单击", "右侧单击", false, GestureBehavior.TOGGLE_PLAY),
    DOUBLE_LEFT("double_left", TapZone.LEFT, "双击", "左侧双击", false, GestureBehavior.SEEK_BACK),
    DOUBLE_CENTER("double_center", TapZone.CENTER, "双击", "中央双击", false, GestureBehavior.OPEN_COMMENTS),
    DOUBLE_RIGHT("double_right", TapZone.RIGHT, "双击", "右侧双击", false, GestureBehavior.SEEK_FORWARD),
    LONG_LEFT("long_left", TapZone.LEFT, "长按", "左侧长按", true, GestureBehavior.SPEED_BOOST),
    LONG_CENTER("long_center", TapZone.CENTER, "长按", "中央长按", true, GestureBehavior.OPEN_QUICK_ACTIONS),
    LONG_RIGHT("long_right", TapZone.RIGHT, "长按", "右侧长按", true, GestureBehavior.SPEED_BOOST)
}

/** 完整自定义手势映射表（纯 Kotlin，便于持久化与单测）。 */
data class GestureConfig(
    val bindings: Map<GestureSlot, GestureBehavior> = defaultBindings()
) {
    fun behaviorOf(slot: GestureSlot): GestureBehavior =
        bindings[slot] ?: slot.defaultBehavior

    fun forSingleTap(zone: TapZone): GestureBehavior = behaviorOf(
        when (zone) {
            TapZone.LEFT -> GestureSlot.SINGLE_LEFT
            TapZone.CENTER -> GestureSlot.SINGLE_CENTER
            TapZone.RIGHT -> GestureSlot.SINGLE_RIGHT
        }
    )

    fun forDoubleTap(zone: TapZone): GestureBehavior = behaviorOf(
        when (zone) {
            TapZone.LEFT -> GestureSlot.DOUBLE_LEFT
            TapZone.CENTER -> GestureSlot.DOUBLE_CENTER
            TapZone.RIGHT -> GestureSlot.DOUBLE_RIGHT
        }
    )

    fun forLongPress(zone: TapZone): GestureBehavior = behaviorOf(
        when (zone) {
            TapZone.LEFT -> GestureSlot.LONG_LEFT
            TapZone.CENTER -> GestureSlot.LONG_CENTER
            TapZone.RIGHT -> GestureSlot.LONG_RIGHT
        }
    )

    /** 该区域是否绑定了双击行为：若为 NONE，单击可跳过 250ms 等待立即触发。 */
    fun hasDoubleTapIn(zone: TapZone): Boolean = forDoubleTap(zone) != GestureBehavior.NONE

    companion object {
        fun defaultBindings(): Map<GestureSlot, GestureBehavior> =
            GestureSlot.entries.associateWith { it.defaultBehavior }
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
     * 第一击抬起：不立刻触发单击，而是挂起等待第二击。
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

    /** 窗口内出现第二击：默认映射（保留以兼容既有单测）。 */
    fun onSecondDown(xRatio: Float, nowMs: Long): GestureAction {
        val zone = consumeSecondDownZone(xRatio, nowMs) ?: return GestureAction.Ignore
        return when (zone) {
            TapZone.LEFT -> GestureAction.SeekBack
            TapZone.RIGHT -> GestureAction.SeekForward
            TapZone.CENTER -> GestureAction.OpenComments
        }
    }

    /** 窗口内出现第二击：按自定义配置输出对应区域的双击行为。 */
    fun onSecondDownBehavior(xRatio: Float, nowMs: Long, config: GestureConfig): GestureBehavior {
        val zone = consumeSecondDownZone(xRatio, nowMs) ?: return GestureBehavior.NONE
        return config.forDoubleTap(zone)
    }

    private fun consumeSecondDownZone(xRatio: Float, nowMs: Long): TapZone? {
        if (phase != Phase.WaitingSecondTap || remainingDoubleTapWaitMs(nowMs) <= 0L ||
            kotlin.math.abs(xRatio - firstTapX) * 1000f > secondTapSlopPx
        ) {
            reset()
            return null
        }
        val zone = TapZone.of(xRatio)
        val resolvedZone = when {
            zone == TapZone.LEFT && firstTapZone == TapZone.LEFT -> TapZone.LEFT
            zone == TapZone.RIGHT && firstTapZone == TapZone.RIGHT -> TapZone.RIGHT
            else -> TapZone.CENTER
        }
        reset()
        return resolvedZone
    }

    /** 双击窗口超时：确认是真正的单击（默认映射）。 */
    fun onDoubleTapTimeout(): GestureAction {
        if (phase != Phase.WaitingSecondTap) return GestureAction.Ignore
        reset()
        return GestureAction.TogglePlay
    }

    /** 双击窗口超时：按自定义配置输出第一击所在区域的单击行为。 */
    fun onDoubleTapTimeoutBehavior(config: GestureConfig): GestureBehavior {
        if (phase != Phase.WaitingSecondTap) return GestureBehavior.NONE
        val zone = firstTapZone
        reset()
        return config.forSingleTap(zone)
    }
}
