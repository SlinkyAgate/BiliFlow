package io.github.roc9579.biliflow.data.model

/** 刷流中的一条视频；M1 只包含播放与基础展示所需字段。 */
data class VideoItem(
    val id: String,
    val title: String,
    val author: String,
    val videoUrl: String,
    val likeCount: Int,
    val commentCount: Int
)

data class CommentItem(
    val id: String,
    val author: String,
    val content: String
)
