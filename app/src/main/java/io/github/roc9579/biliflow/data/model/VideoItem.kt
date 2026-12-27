package io.github.roc9579.biliflow.data.model

/**
 * 刷流中的一条视频。
 *
 * M1 只含播放与基础展示字段；M2 扩展为可承接真实数据源（bvid/aid/cid/封面/作者头像/时长）。
 * localResId 仅用于 M1 离线示例与接口失败时的兜底，真实数据使用 coverUrl + resolvePlayback。
 */
data class VideoItem(
    val id: String,
    val title: String,
    val author: String,
    val likeCount: Int,
    val commentCount: Int,
    val videoUrl: String = "",
    val localResId: Int? = null,
    val coverUrl: String = "",
    val authorAvatar: String = "",
    val durationSec: Int = 0,
    val aid: Long = 0L,
    val cid: Long = 0L,
    val bvid: String = ""
)

data class CommentItem(
    val id: String,
    val author: String,
    val content: String
)

/** playurl 返回的清晰度档位；available 表示本次响应实际下发了该档位的视频流。 */
data class QualityOption(
    val qn: Int,
    val label: String,
    val shortLabel: String = label,
    val available: Boolean = true
)

/** playurl 解析结果：视频流必选，DASH 时音频流分离需由播放器合并。 */
data class PlayStreams(
    val videoUrl: String,
    val audioUrl: String? = null,
    val currentQn: Int = 0,
    val qualities: List<QualityOption> = emptyList()
)
