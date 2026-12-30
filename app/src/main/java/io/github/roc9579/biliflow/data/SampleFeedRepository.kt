package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.R
import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.CommentPage
import io.github.roc9579.biliflow.data.model.DanmakuItem
import io.github.roc9579.biliflow.data.model.PlayStreams
import io.github.roc9579.biliflow.data.model.VideoItem

/**
 * M1 示例数据源：使用随包内置的 MDN CC0 公共示例视频，离线可稳定验证刷流手感。
 *
 * M2 保留为兜底实现：网络不可用、风控拦截或未登录时仍可退回离线示例，
 * 保证交互链路始终可验证；不含任何真实用户数据、账号凭据或平台接口调用。
 */
class SampleFeedRepository : FeedRepository {

    private val samples = listOf(
        VideoItem(
            id = "sample-1",
            title = "示例视频 01 · 竖屏刷流手感验证",
            author = "BiliFlow Demo",
            likeCount = 1280,
            commentCount = 42,
            favoriteCount = 320,
            localResId = R.raw.sample_flower
        ),
        VideoItem(
            id = "sample-2",
            title = "示例视频 02 · 上滑切换下一条",
            author = "BiliFlow Demo",
            likeCount = 964,
            commentCount = 31,
            favoriteCount = 218,
            localResId = R.raw.sample_friday
        ),
        VideoItem(
            id = "sample-3",
            title = "示例视频 03 · 双击点赞、长按倍速",
            author = "BiliFlow Demo",
            likeCount = 2310,
            commentCount = 87,
            favoriteCount = 615,
            localResId = R.raw.sample_flower
        ),
        VideoItem(
            id = "sample-4",
            title = "示例视频 04 · 半屏评论抽屉",
            author = "BiliFlow Demo",
            likeCount = 745,
            commentCount = 19,
            favoriteCount = 184,
            localResId = R.raw.sample_friday
        ),
        VideoItem(
            id = "sample-5",
            title = "示例视频 05 · 推荐 / 关注 / 热门来源切换",
            author = "BiliFlow Demo",
            likeCount = 5320,
            commentCount = 204,
            favoriteCount = 1420,
            localResId = R.raw.sample_flower
        )
    )

    override val isLoggedIn: Boolean = false

    override suspend fun feed(source: FeedSource, page: Int, pageSize: Int): List<VideoItem> =
        if (page > 1) emptyList() else when (source) {
            FeedSource.RECOMMEND -> samples
            FeedSource.FOLLOWING -> samples.take(3)
            FeedSource.TRENDING -> samples.asReversed()
        }

    override suspend fun comments(video: VideoItem, page: Int, sort: String): CommentPage = CommentPage(
        comments = listOf(
            CommentItem(
                "c-1", "示例用户 A", "离线示例评论：网络恢复后这里会显示真实评论。",
                timeText = "2分钟前", likeCount = 12, replyCount = 2,
                replies = listOf(
                    CommentItem("r-1", "示例用户 B", "离线示例楼中楼预览 1", timeText = "1分钟前", likeCount = 3, rootId = "c-1"),
                    CommentItem("r-2", "示例用户 C", "离线示例楼中楼预览 2", timeText = "刚刚", likeCount = 1, rootId = "c-1")
                )
            ),
            CommentItem("c-2", "示例用户 B", "上滑切换很顺手，长视频一键横屏也保留。", timeText = "5分钟前", likeCount = 6),
            CommentItem("c-3", "示例用户 C", "当前播放的是内置 CC0 示例视频，不含任何个人信息。", timeText = "1小时前", likeCount = 2)
        ),
        totalCount = video.commentCount,
        hasMore = page < 2
    )

    override suspend fun commentReplies(video: VideoItem, rootId: String, page: Int): CommentPage {
        if (rootId != "c-1" || page > 1) return CommentPage(emptyList())
        val replies = listOf(
            CommentItem("r-1", "示例用户 B", "离线示例楼中楼预览 1", timeText = "1分钟前", likeCount = 3, rootId = "c-1"),
            CommentItem("r-2", "示例用户 C", "离线示例楼中楼预览 2", timeText = "刚刚", likeCount = 1, rootId = "c-1")
        )
        return CommentPage(replies, totalCount = replies.size, hasMore = false)
    }

    override suspend fun like(video: VideoItem, liked: Boolean): Boolean = true

    override suspend fun addComment(
        video: VideoItem,
        text: String,
        rootId: String?,
        parentId: String?
    ): CommentItem = CommentItem("local-${System.currentTimeMillis()}", "我", text)

    override suspend fun resolvePlayback(video: VideoItem, qn: Int): PlayStreams? = null

    /** 本地占位弹幕：仅用于离线兜底时验证 Canvas 渲染，不含任何真实用户内容。 */
    override suspend fun danmaku(video: VideoItem): List<DanmakuItem> = listOf(
        DanmakuItem(1f, 1, 25, 0xFFFFFF, "离线示例弹幕"),
        DanmakuItem(3f, 5, 25, 0xFFFFFF, "示例顶部弹幕"),
        DanmakuItem(5f, 1, 25, 0xFF79C3, "上滑切换很顺手")
    )
}
