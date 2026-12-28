package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.data.model.AuthorProfile
import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.CommentPage
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.DanmakuItem
import io.github.roc9579.biliflow.data.model.HotSearchItem
import io.github.roc9579.biliflow.data.model.PlayStreams
import io.github.roc9579.biliflow.data.model.SearchResult
import io.github.roc9579.biliflow.data.model.VideoItem

/**
 * 可插拔数据源抽象：把「内容从哪来、如何鉴权」与「怎么刷」隔离。
 *
 * M2 起改为挂起 + 分页：UI 只消费分页结果，示例源与真实源可无缝互换；
 * 互动、评论与播放地址解析同层抽象，避免把接口细节散落到 Compose 里。
 * 扩展方法提供默认实现，离线示例源无需实现账号与搜索相关能力。
 */
interface FeedRepository {
    suspend fun feed(source: FeedSource, page: Int, pageSize: Int = 20): List<VideoItem>

    /** 临时来源（搜索结果 / UP 主投稿 / 历史 / 稍后再看 / 收藏夹），按官方返回顺序消费。 */
    suspend fun feedCustom(spec: CustomFeedSpec, page: Int, pageSize: Int = 20): List<VideoItem> = emptyList()

    suspend fun comments(video: VideoItem, page: Int = 1, sort: String = "2"): CommentPage = CommentPage(emptyList())

    /** 楼中楼回复列表。 */
    suspend fun commentReplies(video: VideoItem, rootId: String, page: Int = 1): CommentPage = CommentPage(emptyList())

    /** 评论点赞 / 点踩：action = 1 点赞、2 取消点赞。 */
    suspend fun commentAction(video: VideoItem, rpid: String, action: Int): Boolean = false

    /** 删除自己的评论。 */
    suspend fun deleteComment(video: VideoItem, rpid: String): Boolean = false

    suspend fun like(video: VideoItem, liked: Boolean): Boolean
    suspend fun addComment(
        video: VideoItem,
        text: String,
        rootId: String? = null,
        parentId: String? = null
    ): CommentItem?
    /** qn = 0 表示自动（由平台本次下发的档位决定）；指定 qn 时只取平台实际提供的同级流。 */
    suspend fun resolvePlayback(video: VideoItem, qn: Int = 0): PlayStreams?
    /** 只读公开弹幕列表；示例源可返回本地占位，便于离线验证渲染引擎。 */
    suspend fun danmaku(video: VideoItem): List<DanmakuItem>

    suspend fun hotSearch(): List<HotSearchItem> = emptyList()
    suspend fun searchSuggest(term: String): List<String> = emptyList()
    suspend fun search(
        keyword: String,
        tab: String = "video",
        order: String = "totalrank",
        duration: Int = 0,
        partition: String = "",
        page: Int = 1
    ): SearchResult = SearchResult()

    suspend fun authorProfile(mid: Long): AuthorProfile? = null

    /** 关注 / 取消关注（需登录，写操作）。 */
    suspend fun follow(mid: Long, follow: Boolean): Boolean = false

    /** 用 nav 校验登录态是否仍有效（过期检测）。 */
    suspend fun checkLogin(): Boolean = isLoggedIn

    val isLoggedIn: Boolean
}
