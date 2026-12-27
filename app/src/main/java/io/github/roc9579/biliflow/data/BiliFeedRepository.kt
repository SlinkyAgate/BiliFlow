package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.CommentPage
import io.github.roc9579.biliflow.data.model.DanmakuItem
import io.github.roc9579.biliflow.data.model.PlayStreams
import io.github.roc9579.biliflow.data.model.QualityOption
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.data.remote.BiliApiClient
import io.github.roc9579.biliflow.data.remote.BiliApiException
import io.github.roc9579.biliflow.data.remote.BiliEndpoints
import io.github.roc9579.biliflow.data.remote.BuvidProvider
import io.github.roc9579.biliflow.data.remote.CredentialStore
import io.github.roc9579.biliflow.data.remote.DanmakuXmlParser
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
            FeedSource.FOLLOWING -> following(page, pageSize)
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

    // 关注动态按官方 offset 顺序翻页，不排序、不加权、不自建推荐
    private var followingOffset: String? = null
    private var followingHasMore = true

    private suspend fun following(page: Int, @Suppress("UNUSED_PARAMETER") pageSize: Int): List<VideoItem> {
        if (!credentials.isLoggedIn) {
            throw BiliApiException(-101, "关注流需要登录后才能使用")
        }
        if (page <= 1) {
            followingOffset = null
            followingHasMore = true
        }
        if (!followingHasMore) return emptyList()
        val params = buildMap {
            put("timezone_offset", "-480")
            put("type", "video")
            followingOffset?.let { put("offset", it) }
        }
        val json = api.get(BiliEndpoints.DYNAMIC_FEED_ALL, params)
        val data = json.optJSONObject("data") ?: return emptyList()
        followingOffset = data.optString("offset").takeIf { it.isNotEmpty() } ?: followingOffset
        followingHasMore = data.optBoolean("has_more", false)
        val items = data.optJSONArray("items") ?: return emptyList()
        return (0 until items.length())
            .mapNotNull { index -> items.optJSONObject(index)?.toDynamicVideoItem() }
            .distinctBy { it.id }
    }

    /** 把「视频型动态」解析成刷流条目；只取官方返回字段，缺失的计数不臆造。 */
    private fun JSONObject.toDynamicVideoItem(): VideoItem? {
        val modules = optJSONObject("modules") ?: return null
        val major = modules.optJSONObject("module_dynamic")?.optJSONObject("major") ?: return null
        val archive = major.optJSONObject("archive") ?: return null
        val bvid = archive.optString("bvid")
        if (bvid.isEmpty()) return null
        val author = modules.optJSONObject("module_author")
        val stat = archive.optJSONObject("stat")
        return VideoItem(
            id = bvid,
            bvid = bvid,
            aid = archive.optLong("aid"),
            cid = archive.optLong("cid"),
            title = archive.optString("title").ifEmpty { archive.optString("desc") },
            author = author?.optString("name").orEmpty().ifEmpty { "UP 主" },
            authorAvatar = author?.optString("face").orEmpty().https(),
            coverUrl = archive.optString("cover").https(),
            likeCount = 0,
            commentCount = stat?.optInt("reply") ?: 0,
            durationSec = parseDurationText(archive.optString("duration_text"))
        )
    }

    private fun parseDurationText(text: String): Int {
        val parts = text.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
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

    override suspend fun resolvePlayback(video: VideoItem, qn: Int): PlayStreams? {
        if (video.bvid.isEmpty()) return null
        buvid.ensure()
        val cid = if (video.cid > 0L) video.cid else view(video.bvid)?.optLong("cid") ?: 0L
        if (cid <= 0L) return null
        // qn = 0 为自动：以 720P 请求，最终只取平台本次实际下发的档位
        val requestedQn = if (qn > 0) qn else 64
        val params = mapOf(
            "bvid" to video.bvid,
            "cid" to cid.toString(),
            "qn" to requestedQn.toString(),
            "fnval" to "16",
            "fnver" to "0",
            "fourk" to "0"
        )
        val json = api.getSigned(BiliEndpoints.PLAYURL, signer.signQuery(params))
        val data = json.optJSONObject("data") ?: return null
        val dash = data.optJSONObject("dash")
        val videos = dash?.optJSONArray("video")
        // 只把「本次响应真的给了流」的档位标为可播放，不臆造会员 / 付费清晰度
        val availableIds = videos?.let { array ->
            (0 until array.length())
                .mapNotNull { array.optJSONObject(it)?.optInt("id", 0) }
                .filter { it > 0 }.toSet()
        }.orEmpty()
        val options = parseQualities(data)
            .map { it.copy(available = it.qn in availableIds) }
            .ifEmpty { availableIds.sortedDescending().map { defaultQuality(it) } }
        val targetQn = pickQuality(requestedQn, availableIds)
        val videoUrl = videos?.urlForQuality(targetQn)
        if (!videoUrl.isNullOrEmpty()) {
            return PlayStreams(
                videoUrl = videoUrl,
                audioUrl = dash?.optJSONArray("audio")?.lowestBandwidthUrl(),
                currentQn = targetQn,
                qualities = options
            )
        }
        // 部分低清资源仍返回 durl 单文件（自带音频）
        val durl = data.optJSONArray("durl")
        val url = durl?.optJSONObject(0)?.optString("url").orEmpty()
        return url.takeIf { it.isNotEmpty() }?.let {
            PlayStreams(
                videoUrl = it.https(),
                currentQn = data.optInt("quality", targetQn),
                qualities = options
            )
        }
    }

    /** 档位来自 playurl 的 support_formats（官方返回的 quality / 描述），不自建清晰度表。 */
    private fun parseQualities(data: JSONObject): List<QualityOption> {
        val formats = data.optJSONArray("support_formats") ?: return emptyList()
        return (0 until formats.length()).mapNotNull { index ->
            val format = formats.optJSONObject(index) ?: return@mapNotNull null
            val qn = format.optInt("quality", 0)
            if (qn <= 0) return@mapNotNull null
            val label = format.optString("new_description")
                .ifEmpty { format.optString("display_desc") }
                .ifEmpty { defaultQualityName(qn) }
            val short = format.optString("display_desc").ifEmpty { defaultQualityName(qn) }
            QualityOption(qn, label, short)
        }
    }

    private fun defaultQuality(qn: Int) = QualityOption(qn, defaultQualityName(qn))

    private fun defaultQualityName(qn: Int): String = when (qn) {
        16 -> "流畅 360P"
        32 -> "清晰 480P"
        64 -> "高清 720P"
        74 -> "高清 720P60"
        80 -> "高清 1080P"
        112 -> "1080P 高码率"
        116 -> "超清 4K"
        else -> "${qn}P"
    }

    /** 自动 / 手动切档都只在本次下发的 id 集合里选，绝不请求超出平台允许的流。 */
    private fun pickQuality(requested: Int, ids: Set<Int>): Int = when {
        ids.isEmpty() -> requested
        requested in ids -> requested
        else -> ids.filter { it <= requested }.maxOrNull() ?: ids.minOrNull() ?: requested
    }

    /** 只读弹幕列表：Web 播放器正常访问的公开接口，免登录可用，不涉及任何写操作。 */
    override suspend fun danmaku(video: VideoItem): List<DanmakuItem> {
        val cid = if (video.cid > 0L) video.cid else view(video.bvid)?.optLong("cid") ?: 0L
        if (cid <= 0L) return emptyList()
        val bytes = api.getBytes(BiliEndpoints.DM_LIST, mapOf("oid" to cid.toString()))
        return DanmakuXmlParser.parse(DanmakuXmlParser.decode(bytes))
    }

    override suspend fun comments(video: VideoItem, page: Int): CommentPage {
        val aid = if (video.aid > 0L) video.aid else view(video.bvid)?.optLong("aid") ?: 0L
        if (aid <= 0L) return CommentPage(emptyList())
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
        val data = json.optJSONObject("data")
        val replies = data?.optJSONArray("replies") ?: return CommentPage(emptyList())
        val total = data.optJSONObject("page")?.optInt("count")?.takeIf { it > 0 }
        val comments = (0 until replies.length()).mapNotNull { index ->
            val item = replies.optJSONObject(index) ?: return@mapNotNull null
            val content = item.optJSONObject("content")?.optString("message").orEmpty()
            if (content.isEmpty()) return@mapNotNull null
            CommentItem(
                id = item.optString("rpid"),
                author = item.optJSONObject("member")?.optString("uname").orEmpty().ifEmpty { "用户" },
                content = content
            )
        }
        return CommentPage(comments, total)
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

    /** 同一 qn 下可能有多条编码 / 码率不同的流：优先 AVC，其次低带宽，保证兼容与稳定。 */
    private fun JSONArray.urlForQuality(qn: Int): String? {
        val candidates = (0 until length())
            .mapNotNull { optJSONObject(it) }
            .filter { it.optInt("id", 0) == qn }
        val best = candidates.minWithOrNull(
            compareBy<JSONObject> { if (it.optInt("codecid", 7) == 7) 0 else 1 }
                .thenBy { it.optLong("bandwidth", Long.MAX_VALUE) }
        ) ?: return null
        val url = best.optString("baseUrl").orEmpty().ifEmpty {
            best.optJSONArray("backupUrl")?.optString(0).orEmpty()
        }
        return url.takeIf { it.isNotEmpty() }?.https()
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
