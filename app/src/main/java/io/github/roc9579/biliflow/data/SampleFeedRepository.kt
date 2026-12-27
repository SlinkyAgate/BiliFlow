package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.VideoItem

/**
 * M1 示例数据源：仅使用公开示例视频，用于验证全屏竖屏刷流手感。
 * 不含任何真实用户数据、账号凭据或平台接口调用。
 */
class SampleFeedRepository : FeedRepository {

    private val samples = listOf(
        VideoItem(
            id = "sample-1",
            title = "示例视频 01 · 竖屏刷流手感验证",
            author = "BiliFlow Demo",
            videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
            likeCount = 1280,
            commentCount = 42
        ),
        VideoItem(
            id = "sample-2",
            title = "示例视频 02 · 上滑切换下一条",
            author = "BiliFlow Demo",
            videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            likeCount = 964,
            commentCount = 31
        ),
        VideoItem(
            id = "sample-3",
            title = "示例视频 03 · 双击点赞、长按倍速",
            author = "BiliFlow Demo",
            videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
            likeCount = 2310,
            commentCount = 87
        ),
        VideoItem(
            id = "sample-4",
            title = "示例视频 04 · 半屏评论抽屉",
            author = "BiliFlow Demo",
            videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4",
            likeCount = 745,
            commentCount = 19
        ),
        VideoItem(
            id = "sample-5",
            title = "示例视频 05 · 推荐 / 关注 / 热门来源切换",
            author = "BiliFlow Demo",
            videoUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            likeCount = 5320,
            commentCount = 204
        )
    )

    override fun feed(source: FeedSource): List<VideoItem> = when (source) {
        FeedSource.RECOMMEND -> samples
        FeedSource.FOLLOWING -> samples.take(3)
        FeedSource.TRENDING -> samples.asReversed()
    }

    override fun comments(videoId: String): List<CommentItem> = listOf(
        CommentItem("c-1", "示例用户 A", "这是 M1 的评论抽屉占位，M2 接入真实评论接口。"),
        CommentItem("c-2", "示例用户 B", "上滑切换很顺手，长视频一键横屏也保留。"),
        CommentItem("c-3", "示例用户 C", "当前播放的是公开示例视频，不含任何个人信息。")
    )
}
