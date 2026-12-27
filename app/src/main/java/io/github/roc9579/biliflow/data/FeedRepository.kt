package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.VideoItem

/**
 * 数据源抽象：把「内容从哪来、如何鉴权」与「怎么刷」隔离。
 * M2 接入真实数据源时只需替换实现，UI 与播放器无需改动。
 */
interface FeedRepository {
    fun feed(source: FeedSource): List<VideoItem>
    fun comments(videoId: String): List<CommentItem>
}
