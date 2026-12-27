package io.github.roc9579.biliflow.data.model

/**
 * 一条只读弹幕（来自 Web 播放器公开弹幕列表）。
 *
 * mode：1 滚动、4 底部固定、5 顶部固定；其余高级 / 代码弹幕不进入 Canvas 引擎。
 * fontSize：18 小、25 标准、36 大；color 为十进制 RGB（不含 alpha）。
 */
data class DanmakuItem(
    val timeSec: Float,
    val mode: Int,
    val fontSize: Int,
    val color: Int,
    val text: String
)
