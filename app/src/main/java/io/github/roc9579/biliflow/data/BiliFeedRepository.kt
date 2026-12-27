package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.PlayStreams
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.data.remote.BiliApiClient
import io.github.roc9579.biliflow.data.remote.BiliApiException
import io.github.roc9579.biliflow.data.remote.BiliEndpoints
import io.github.roc9579.biliflow.data.remote.BuvidProvider
import io.github.roc9579.biliflow.data.remote.CredentialStore
import io.github.roc9579.biliflow.data.remote.WbiSigner
import org.json.JSONArray
import org.json.JSONObject

/**
 * M2 真实数据源：只调用 Web 端公开接口，按官方返回顺序消费内容，不自建推荐算法。
 *
 * 能力边界：
 * - 免登录：热门流、推荐流、只读评论、低清播放地址；
 * - 需登录：点赞、发表评论、关注流（写操作必须用户主动授权）；
 * - 不做：App 私有签名、grpc 私有协议、风控绕过、付费/会员清晰度、下载与去广告。
 */
class BiliFeedRepository(
    private val api: BiliApiClient,
    private val signer: WbiSigner,
    private val buvid: BuvidProvider,
    private val credentials: CredentialStore
) : FeedRepository {

    override val isLoggedIn: Boolean get() = credentials.isLoggedIn

    override suspend fun feed(source: FeedSource, page: Int, pageSize: Int): List<VideoItem> {
        buvid.ensure()
        return when (source) {
            FeedSource.TRENDING -> popular(page, pageSize)
            FeedSource.RECOMMEND -> recommend(page, pageSize)
            FeedSource.FOLLOWING -> following()
        }
    }

    private suspend fun popular(page: Int, pageSize: Int): List<VideoItem> {
        val json = api.get(
            BiliEndpoints.POPULAR,
            mapOf("pn" to page.toString(), "ps" to pageSize.toString())
        )
        return parseList(json.optJSONObject("data")?.optJSONArray("list"))
    }

    private suspend fun recommend(page: Int, pageSize: Int): List<VideoItem> {
        val params = mapOf(
            "ps" to pageSize.toString(),
            "fresh_type" to "4",
            "feed_version" to "V8",
            "fresh_idx" to (page * pageSize).toString(),
            "fresh_idx_1h" to (page * pageSize).toString()
        )
        val json = api.getSigned(BiliEndpoints.RCMD, signer.signQuery(params))
        return parseList(json.optJSONObject("data")?.optJSONArray("item"))
    }

    private fun following(): List<VideoItem> {
        if (!credentials.isLoggedIn) {
            throw BiliApiException(-101, "关注流需要登录后才能使用")
        }
        // 关注流属于用户动态，按官方返回顺序消费；M2 首版先给出明确登录边界，
        // 动态内容的视频化解析留待下一阶段，避免半成品链路影响主流程。
        throw BiliApiException(-101, "关注流暂未接入，请先用推荐 / 热门浏览")
    }

    private fun parseList(array: JSONArray?): List<VideoItem> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.toVideoItem()
        }.distinctBy { it.id }
    }

    private fun JSONObject.toVideoItem(): VideoItem? {
        val bvid = optString("bvid")
        if (bvid.isEmpty()) return null
        val owner = optJSONObject("owner")
        val stat = optJSONObject("stat")
        val aid = optLong("id").takeIf { it > 0L } ?: optLong("aid")
        return VideoItem(
            id = bvid,
            bvid = bvid,
            aid = aid,
            cid = optLong("cid"),
            title = optString("title"),
            author = owner?.optString("name").orEmpty().ifEmpty { "UP 主" },
            authorAvatar = owner?.optString("face").orEmpty().https(),
            coverUrl = optString("pic").https(),
            likeCount = stat?.optInt("like") ?: 0,
            commentCount = stat?.optInt("reply") ?: 0,
            durationSec = optInt("duration")
        )
    }

    override suspend fun resolvePlayback(video: VideoItem): PlayStreams? {
        if (video.bvid.isEmpty()) return null
        buvid.ensure()
        val cid = if (video.cid > 0L) video.cid else view(video.bvid)?.optLong("cid") ?: 0L
        if (cid <= 0L) return null
        val params = mapOf(
            "bvid" to video.bvid,
            "cid" to cid.toString(),
            "qn" to "64",
            "fnval" to "16",
            "fnver" to "0",
            "fourk" to "0"
        )
        val json = api.getSigned(BiliEndpoints.PLAYURL, signer.signQuery(params))
        val data = json.optJSONObject("data") ?: return null
        val dash = data.optJSONObject("dash")
        val videoUrl = dash?.optJSONArray("video")?.lowestBandwidthUrl()
        if (!videoUrl.isNullOrEmpty()) {
            return PlayStreams(videoUrl, dash?.optJSONArray("audio")?.lowestBandwidthUrl())
        }
        // 部分低清资源仍返回 durl 单文件（自带音频）
        val durl = data.optJSONArray("durl")
        val url = durl?.optJSONObject(0)?.optString("url").orEmpty()
        return url.takeIf { it.isNotEmpty() }?.let { PlayStreams(it.https()) }
    }

    override suspend fun comments(video: VideoItem, page: Int): List<CommentItem> {
        val aid = if (video.aid > 0L) video.aid else view(video.bvid)?.optLong("aid") ?: 0L
        if (aid <= 0L) return emptyList()
        val json = api.get(
            BiliEndpoints.REPLY,
            mapOf(
                "type" to "1",
                "oid" to aid.toString(),
                "pn" to page.toString(),
                "ps" to "20",
                "sort" to "2"
            )
        )
        val replies = json.optJSONObject("data")?.optJSONArray("replies") ?: return emptyList()
        return (0 until replies.length()).mapNotNull { index ->
            val item = replies.optJSONObject(index) ?: return@mapNotNull null
            val content = item.optJSONObject("content")?.optString("message").orEmpty()
            if (content.isEmpty()) return@mapNotNull null
            CommentItem(
                id = item.optString("rpid"),
                author = item.optJSONObject("member")?.optString("uname").orEmpty().ifEmpty { "用户" },
                content = content
            )
        }
    }

    override suspend fun like(video: VideoItem, liked: Boolean): Boolean {
        requireLogin()
        api.postForm(
            BiliEndpoints.ARCHIVE_LIKE,
            mapOf(
                "bvid" to video.bvid,
                "like" to if (liked) "1" else "2",
                "csrf" to credentials.csrf()
            )
        )
        return true
    }

    override suspend fun addComment(video: VideoItem, text: String): CommentItem {
        requireLogin()
        val aid = if (video.aid > 0L) video.aid else view(video.bvid)?.optLong("aid") ?: 0L
        if (aid <= 0L) throw BiliApiException(-400, "无法定位该视频的评论区")
        val json = api.postForm(
            BiliEndpoints.REPLY_ADD,
            mapOf(
                "type" to "1",
                "oid" to aid.toString(),
                "message" to text,
                "csrf" to credentials.csrf()
            )
        )
        val rpid = json.optJSONObject("data")?.optJSONObject("reply_info")?.optString("rpid").orEmpty()
        return CommentItem(rpid.ifEmpty { "local-${System.currentTimeMillis()}" }, "我", text)
    }

    private suspend fun view(bvid: String): JSONObject? =
        api.get(BiliEndpoints.VIEW, mapOf("bvid" to bvid)).optJSONObject("data")

    private fun requireLogin() {
        if (!credentials.isLoggedIn) {
            throw BiliApiException(-101, "该操作需要登录后才能使用")
        }
    }

    private fun JSONArray.lowestBandwidthUrl(): String? {
        var best: JSONObject? = null
        var bestBandwidth = Long.MAX_VALUE
        for (i in 0 until length()) {
            val item = optJSONObject(i) ?: continue
            val bandwidth = item.optLong("bandwidth", Long.MAX_VALUE)
            if (bandwidth < bestBandwidth) {
                bestBandwidth = bandwidth
                best = item
            }
        }
        val url = best?.optString("baseUrl").orEmpty().ifEmpty {
            best?.optJSONArray("backupUrl")?.optString(0).orEmpty()
        }
        return url.takeIf { it.isNotEmpty() }?.https()
    }

    private fun String.https(): String =
        if (startsWith("http://")) replaceFirst("http://", "https://") else this
}
