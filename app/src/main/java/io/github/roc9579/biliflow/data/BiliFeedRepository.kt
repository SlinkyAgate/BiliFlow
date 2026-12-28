package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.data.model.AuthorProfile
import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.data.model.CommentPage
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.DanmakuItem
import io.github.roc9579.biliflow.data.model.HotSearchItem
import io.github.roc9579.biliflow.data.model.PlayStreams
import io.github.roc9579.biliflow.data.model.QualityOption
import io.github.roc9579.biliflow.data.model.SearchAuthor
import io.github.roc9579.biliflow.data.model.SearchResult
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
            authorMid = author?.optLong("mid") ?: 0L,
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
            authorMid = owner?.optLong("mid") ?: 0L,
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

    override suspend fun comments(video: VideoItem, page: Int, sort: String): CommentPage {
        val aid = if (video.aid > 0L) video.aid else view(video.bvid)?.optLong("aid") ?: 0L
        if (aid <= 0L) return CommentPage(emptyList())
        val json = api.get(
            BiliEndpoints.REPLY,
            mapOf(
                "type" to "1",
                "oid" to aid.toString(),
                "pn" to page.toString(),
                "ps" to "20",
                "sort" to sort
            )
        )
        return parseCommentPage(json.optJSONObject("data"))
    }

    override suspend fun commentReplies(video: VideoItem, rootId: String, page: Int): CommentPage {
        requireLogin()
        val aid = if (video.aid > 0L) video.aid else view(video.bvid)?.optLong("aid") ?: 0L
        if (aid <= 0L) return CommentPage(emptyList())
        val json = api.get(
            BiliEndpoints.REPLY,
            mapOf(
                "type" to "1",
                "oid" to aid.toString(),
                "root" to rootId,
                "pn" to page.toString(),
                "ps" to "20"
            )
        )
        return parseCommentPage(json.optJSONObject("data"))
    }

    override suspend fun commentAction(video: VideoItem, rpid: String, action: Int): Boolean {
        requireLogin()
        val aid = if (video.aid > 0L) video.aid else view(video.bvid)?.optLong("aid") ?: 0L
        if (aid <= 0L) return false
        api.postForm(
            BiliEndpoints.REPLY_ACTION,
            mapOf(
                "type" to "1",
                "oid" to aid.toString(),
                "rpid" to rpid,
                "action" to action.toString(),
                "csrf" to credentials.csrf()
            )
        )
        return true
    }

    override suspend fun deleteComment(video: VideoItem, rpid: String): Boolean {
        requireLogin()
        val aid = if (video.aid > 0L) video.aid else view(video.bvid)?.optLong("aid") ?: 0L
        if (aid <= 0L) return false
        api.postForm(
            BiliEndpoints.REPLY_DEL,
            mapOf(
                "type" to "1",
                "oid" to aid.toString(),
                "rpid" to rpid,
                "csrf" to credentials.csrf()
            )
        )
        return true
    }

    private fun parseCommentPage(data: JSONObject?): CommentPage {
        if (data == null) return CommentPage(emptyList())
        val replies = data.optJSONArray("replies")
        val comments = if (replies == null) emptyList() else
            (0 until replies.length()).mapNotNull { index ->
                replies.optJSONObject(index)?.toCommentItem()
            }
        val pageObj = data.optJSONObject("page")
        val total = pageObj?.optInt("count")?.takeIf { it > 0 }
        val num = pageObj?.optInt("num", 1) ?: 1
        val pages = pageObj?.optInt("pages", 1) ?: 1
        return CommentPage(comments, total, hasMore = num < pages && comments.isNotEmpty())
    }

    private fun JSONObject.toCommentItem(): CommentItem? {
        val message = optJSONObject("content")?.optString("message").orEmpty()
        if (message.isEmpty()) return null
        val member = optJSONObject("member")
        val preview = optJSONObject("reply")?.let { r ->
            val text = r.optJSONObject("content")?.optString("message").orEmpty()
            if (text.isEmpty()) emptyList() else listOf(
                CommentItem(
                    id = optString("rpid") + "-preview",
                    author = r.optJSONObject("member")?.optString("uname").orEmpty().ifEmpty { "用户" },
                    content = text
                )
            )
        }.orEmpty()
        return CommentItem(
            id = optString("rpid"),
            author = member?.optString("uname").orEmpty().ifEmpty { "用户" },
            content = message,
            timeText = relativeTime(optLong("ctime")),
            likeCount = optInt("like", 0),
            authorAvatar = member?.optString("avatar").orEmpty().https(),
            mid = member?.optLong("mid") ?: 0L,
            liked = optInt("is_liked", 0) == 1,
            replies = preview,
            rootId = optString("root")
        )
    }

    private fun relativeTime(ctimeSec: Long): String {
        if (ctimeSec <= 0L) return ""
        val diff = System.currentTimeMillis() / 1000L - ctimeSec
        return when {
            diff < 60 -> "刚刚"
            diff < 3600 -> "${diff / 60}分钟前"
            diff < 86400 -> "${diff / 3600}小时前"
            diff < 86400 * 30 -> "${diff / 86400}天前"
            else -> java.text.SimpleDateFormat("MM-dd", java.util.Locale.CHINA).format(java.util.Date(ctimeSec * 1000L))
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

    override suspend fun addComment(
        video: VideoItem,
        text: String,
        rootId: String?,
        parentId: String?
    ): CommentItem {
        requireLogin()
        val aid = if (video.aid > 0L) video.aid else view(video.bvid)?.optLong("aid") ?: 0L
        if (aid <= 0L) throw BiliApiException(-400, "无法定位该视频的评论区")
        val json = api.postForm(
            BiliEndpoints.REPLY_ADD,
            buildMap {
                put("type", "1")
                put("oid", aid.toString())
                put("message", text)
                put("csrf", credentials.csrf())
                rootId?.takeIf { it.isNotEmpty() }?.let { put("root", it) }
                parentId?.takeIf { it.isNotEmpty() }?.let { put("parent", it) }
            }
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

    // ---------- 搜索：热搜 / 联想 / 分类结果 ----------

    override suspend fun hotSearch(): List<HotSearchItem> {
        val array = api.get(BiliEndpoints.SEARCH_HOT, mapOf("limit" to "10"))
            .optJSONObject("data")?.optJSONObject("trending")?.optJSONArray("list") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val keyword = obj.optString("keyword").ifEmpty { obj.optString("show_name") }
            keyword.takeIf { it.isNotEmpty() }?.let {
                HotSearchItem(it, obj.optString("show_name").ifEmpty { it }, obj.optInt("heat_score", 0))
            }
        }
    }

    override suspend fun searchSuggest(term: String): List<String> {
        if (term.isBlank()) return emptyList()
        val array = api.get(
            BiliEndpoints.SEARCH_SUGGEST,
            mapOf(
                "term" to term,
                "main_ver" to "v3",
                "search_type" to "all",
                "user_id" to "0",
                "bonus_num" to "10"
            ),
            base = BiliEndpoints.SEARCH_SUGGEST_HOST
        ).optJSONObject("result")?.optJSONArray("tag") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            array.optJSONObject(i)?.optString("value")?.takeIf { it.isNotEmpty() }
        }
    }

    override suspend fun search(
        keyword: String,
        tab: String,
        order: String,
        duration: Int,
        partition: String,
        page: Int
    ): SearchResult {
        require(keyword.isNotBlank())
        buvid.ensure()
        val params = buildMap {
            put("search_type", tab)
            put("keyword", keyword)
            put("page", page.toString())
            put("page_size", "20")
            if (tab == "video") {
                put("order", order)
                if (duration > 0) put("duration", duration.toString())
                if (partition.isNotEmpty()) put("tids", partition)
            }
        }
        val json = api.getSigned(BiliEndpoints.SEARCH_TYPE, signer.signQuery(params))
        val data = json.optJSONObject("data") ?: return SearchResult()
        val result = data.optJSONArray("result") ?: return SearchResult()
        val total = data.optJSONObject("pageinfo")?.optInt("total")?.takeIf { it > 0 }
        if (tab == "bili_user") {
            return SearchResult(
                authors = (0 until result.length()).mapNotNull { i ->
                    result.optJSONObject(i)?.toSearchAuthor()
                },
                totalCount = total
            )
        }
        return SearchResult(
            videos = (0 until result.length()).mapNotNull { i ->
                result.optJSONObject(i)?.toSearchVideoItem()
            },
            totalCount = total
        )
    }

    private fun JSONObject.toSearchVideoItem(): VideoItem? {
        val bvid = optString("bvid")
        if (bvid.isEmpty()) return null
        val owner = optJSONObject("owner")
        val stat = optJSONObject("stat")
        return VideoItem(
            id = bvid,
            bvid = bvid,
            aid = optLong("aid"),
            cid = optLong("cid"),
            title = cleanHtml(optString("title")),
            // 搜索结果视频项用顶层 author / mid，而不是 owner 对象
            author = optString("author").ifEmpty { owner?.optString("name").orEmpty() }.ifEmpty { "UP 主" },
            authorAvatar = optString("face").ifEmpty { owner?.optString("face").orEmpty() }.https(),
            authorMid = optLong("mid").takeIf { it > 0L } ?: owner?.optLong("mid") ?: 0L,
            coverUrl = optString("pic").https(),
            likeCount = stat?.optInt("like") ?: 0,
            commentCount = stat?.optInt("review") ?: 0,
            durationSec = parseDurationText(optString("duration"))
        )
    }

    private fun JSONObject.toSearchAuthor(): SearchAuthor? {
        val mid = optLong("mid")
        if (mid <= 0L) return null
        return SearchAuthor(
            mid = mid,
            name = cleanHtml(optString("uname")),
            face = optString("face").https(),
            fans = optLong("fans"),
            sign = cleanHtml(optString("usign")),
            videoCount = optInt("videos")
        )
    }

    /** 搜索结果标题带 <em class="keyword"> 高亮标签与 HTML 实体，统一清洗为纯文本。 */
    private fun cleanHtml(raw: String): String = raw
        .replace(Regex("<[^>]+>"), "")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&#39;", "'")
        .trim()

    // ---------- UP 主资料与关注 ----------

    override suspend fun authorProfile(mid: Long): AuthorProfile? {
        val data = api.get(BiliEndpoints.CARD, mapOf("mid" to mid.toString(), "photo" to "false"))
            .optJSONObject("data") ?: return null
        val card = data.optJSONObject("card") ?: return null
        return AuthorProfile(
            mid = mid,
            name = card.optString("name").ifEmpty { "UP 主" },
            face = card.optString("face").https(),
            fans = card.optLong("fans"),
            sign = card.optString("sign"),
            videoCount = data.optInt("archive_count"),
            following = card.optInt("attention", 0) == 1 || data.optBoolean("following")
        )
    }

    override suspend fun follow(mid: Long, follow: Boolean): Boolean {
        requireLogin()
        api.postForm(
            BiliEndpoints.RELATION_MODIFY,
            mapOf(
                "fid" to mid.toString(),
                "act" to if (follow) "1" else "2",
                "csrf" to credentials.csrf()
            )
        )
        return true
    }

    override suspend fun checkLogin(): Boolean {
        val data = api.getUnchecked(BiliEndpoints.NAV).optJSONObject("data") ?: return false
        return data.optBoolean("isLogin")
    }

    // ---------- 临时刷流来源：搜索 / UP 主投稿 / 历史 / 稍后再看 / 收藏夹 ----------

    private var historyCursorMax: Long = 0L

    override suspend fun feedCustom(spec: CustomFeedSpec, page: Int, pageSize: Int): List<VideoItem> {
        buvid.ensure()
        return when (spec) {
            is CustomFeedSpec.Search -> search(spec.keyword, spec.tab, spec.order, spec.duration, spec.partition, page).videos
            is CustomFeedSpec.Author -> authorVideos(spec.mid, page, pageSize)
            CustomFeedSpec.History -> history(page, pageSize)
            CustomFeedSpec.WatchLater -> watchLater(page, pageSize)
            CustomFeedSpec.Favorites -> favorites(page, pageSize)
        }
    }

    private suspend fun authorVideos(mid: Long, page: Int, pageSize: Int): List<VideoItem> {
        val params = mapOf(
            "mid" to mid.toString(),
            "pn" to page.toString(),
            "ps" to pageSize.toString(),
            "order" to "pubdate"
        )
        val array = api.getSigned(BiliEndpoints.SPACE_ARC, signer.signQuery(params))
            .optJSONObject("data")?.optJSONObject("list")?.optJSONArray("vlist") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            array.optJSONObject(i)?.toSpaceVideoItem()
        }
    }

    private fun JSONObject.toSpaceVideoItem(): VideoItem? {
        val bvid = optString("bvid")
        if (bvid.isEmpty()) return null
        val stat = optJSONObject("stat")
        return VideoItem(
            id = bvid,
            bvid = bvid,
            aid = optLong("aid"),
            title = cleanHtml(optString("title")),
            author = optString("author").ifEmpty { "UP 主" },
            authorMid = optLong("mid"),
            coverUrl = optString("pic").https(),
            likeCount = 0,
            commentCount = stat?.optInt("video_review") ?: 0,
            durationSec = parseDurationText(optString("length"))
        )
    }

    private suspend fun history(page: Int, pageSize: Int): List<VideoItem> {
        if (page <= 1) historyCursorMax = 0L
        val data = api.get(
            BiliEndpoints.HISTORY_CURSOR,
            mapOf("max" to historyCursorMax.toString(), "ps" to pageSize.toString(), "business" to "archive")
        ).optJSONObject("data") ?: return emptyList()
        historyCursorMax = data.optJSONObject("cursor")?.optLong("max") ?: historyCursorMax
        val array = data.optJSONArray("list") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.toArchiveItem() }
    }

    private suspend fun watchLater(page: Int, pageSize: Int): List<VideoItem> {
        val array = api.get(BiliEndpoints.WATCH_LATER).optJSONObject("data")?.optJSONArray("list")
            ?: return emptyList()
        val all = (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.toArchiveItem() }
        val from = (page - 1) * pageSize
        return if (from >= all.size) emptyList() else all.drop(from).take(pageSize)
    }

    private suspend fun favorites(page: Int, pageSize: Int): List<VideoItem> {
        val mid = credentials.mid()
        if (mid <= 0L) throw BiliApiException(-101, "收藏夹需要登录后才能使用")
        val folders = api.get(BiliEndpoints.FAV_FOLDERS, mapOf("up_mid" to mid.toString()))
            .optJSONObject("data")?.optJSONArray("list") ?: return emptyList()
        val mediaId = folders.optJSONObject(0)?.optLong("id") ?: 0L
        if (mediaId <= 0L) return emptyList()
        val array = api.get(
            BiliEndpoints.FAV_RESOURCES,
            mapOf(
                "media_id" to mediaId.toString(),
                "pn" to page.toString(),
                "ps" to pageSize.toString(),
                "platform" to "web"
            )
        ).optJSONObject("data")?.optJSONArray("medias") ?: return emptyList()
        return (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.toArchiveItem() }
    }

    /** 历史 / 稍后再看 / 收藏夹共用的稿件条目字段。 */
    private fun JSONObject.toArchiveItem(): VideoItem? {
        val bvid = optString("bvid")
        if (bvid.isEmpty()) return null
        // 收藏夹 / 历史 / 稍后再看的 UP 主字段可能是 owner 或 upper
        val owner = optJSONObject("owner") ?: optJSONObject("upper")
        val stat = optJSONObject("stat")
        return VideoItem(
            id = bvid,
            bvid = bvid,
            aid = optLong("aid"),
            cid = optLong("cid"),
            title = cleanHtml(optString("title")),
            author = owner?.optString("name").orEmpty().ifEmpty { "UP 主" },
            authorAvatar = owner?.optString("face").orEmpty().https(),
            authorMid = owner?.optLong("mid") ?: 0L,
            coverUrl = optString("pic").ifEmpty { optString("cover") }.https(),
            likeCount = stat?.optInt("like") ?: 0,
            commentCount = stat?.optInt("reply") ?: 0,
            durationSec = optInt("duration")
        )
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

    private fun String.https(): String = when {
        startsWith("//") -> "https:$this"
        startsWith("http://") -> replaceFirst("http://", "https://")
        else -> this
    }
}
