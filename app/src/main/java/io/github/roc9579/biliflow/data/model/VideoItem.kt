package io.github.roc9579.biliflow.data.model

/**
 * 刷流中的一条视频；M1 只包含播放与基础展示所需字段。
 * localResId 仅用于 M1 离线示例；M2 接入真实数据源后使用 videoUrl。
 */
data class VideoItem(
    val id: String,
    val title: String,
    val author: String,
    val likeCount: Int,
    val commentCount: Int,
    val videoUrl: String = "",
    val localResId: Int? = null
)

data class CommentItem(
    val id: String,
    val author: String,
    val content: String
)
