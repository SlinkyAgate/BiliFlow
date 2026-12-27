package io.github.roc9579.biliflow.player

/** 显式播放状态机：所有播放相关 UI 由状态驱动，避免散落的布尔标志。 */
sealed interface PlaybackState {
    data object Idle : PlaybackState
    data object Loading : PlaybackState
    data object Buffering : PlaybackState
    data object Ready : PlaybackState
    data object Playing : PlaybackState
    data object Paused : PlaybackState
    data object Ended : PlaybackState
    data class Error(val message: String) : PlaybackState
}
