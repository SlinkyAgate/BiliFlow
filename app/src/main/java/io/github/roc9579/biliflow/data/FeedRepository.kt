package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.CommentPage
import io.github.roc9579.biliflow.data.model.DanmakuItem
import io.github.roc9579.biliflow.data.model.PlayStreams
import io.github.roc9579.biliflow.data.model.VideoItem

/**
 * 可插拔数据源抽象：把「内容从哪来、如何鉴权」与「怎么刷」隔离。
 *
 * M2 起改为挂起 + 分页：UI 只消费分页结果，示例源与真实源可无缝互换；
 * 互动、评论与播放地址解析同层抽象，避免把接口细节散落到 Compose 里。
 */
interface FeedRepository {
    suspend fun feed(source: FeedSource, page: Int, pageSize: Int = 20): List<VideoItem>
    suspend fun comments(video: VideoItem, page: Int = 1): CommentPage
    suspend fun like(video: VideoItem, liked: Boolean): Boolean
    suspend fun addComment(video: VideoItem, text: String): CommentItem?
    /** qn = 0 表示自动（由平台本次下发的档位决定）；指定 qn 时只取平台实际提供的同级流。 */
    suspend fun resolvePlayback(video: VideoItem, qn: Int = 0): PlayStreams?
    /** 只读公开弹幕列表；示例源可返回本地占位，便于离线验证渲染引擎。 */
    suspend fun danmaku(video: VideoItem): List<DanmakuItem>
    val isLoggedIn: Boolean
}
