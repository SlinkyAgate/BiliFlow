package io.github.roc9579.biliflow.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import kotlinx.coroutines.launch

private val Emojis = listOf("😀", "😂", "😍", "👍", "❤️", "🎉", "😭", "🔥", "[doge]", "[笑哭]", "[打call]")

/**
 * 半屏评论抽屉：排序（热度 / 时间）、分页加载、楼中楼回复、点赞 / 点踩、删除自己的评论、
 * @ 用户与表情输入；不打断视频播放。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentSheet(
    video: io.github.roc9579.biliflow.data.model.VideoItem,
    repository: FeedRepository,
    ownMid: Long = 0L,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit,
    onCountLoaded: (Int) -> Unit,
    onOpenLogin: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val scope = rememberCoroutineScope()
    var sort by remember(video.id) { mutableStateOf("2") }
    var page by remember(video.id) { mutableIntStateOf(1) }
    var comments by remember(video.id) { mutableStateOf(emptyList<CommentItem>()) }
    var totalCount by remember(video.id) { mutableStateOf<Int?>(null) }
    var hasMore by remember(video.id) { mutableStateOf(false) }
    var loading by remember(video.id) { mutableStateOf(true) }
    var error by remember(video.id) { mutableStateOf<String?>(null) }
    var expandedReplies by remember(video.id) { mutableStateOf(emptyMap<String, List<CommentItem>>()) }
    var replyTarget by remember(video.id) { mutableStateOf<CommentItem?>(null) }
    var draft by remember(video.id) { mutableStateOf("") }
    var showEmoji by remember(video.id) { mutableStateOf(false) }

    LaunchedEffect(video.id, sort) {
        page = 1
        loading = true
        error = null
        expandedReplies = emptyMap()
        try {
            val first = repository.comments(video, 1, sort)
            comments = first.comments
            totalCount = first.totalCount
            hasMore = first.hasMore
            onCountLoaded(first.totalCount ?: first.comments.size)
        } catch (e: Exception) {
            error = e.message ?: "评论加载失败"
        } finally {
            loading = false
        }
    }

    fun loadMore() {
        if (loading || !hasMore) return
        val nextPage = page + 1
        scope.launch {
            loading = true
            try {
                val next = repository.comments(video, nextPage, sort)
                comments = (comments + next.comments).distinctBy { it.id }
                page = nextPage
                hasMore = next.hasMore
                totalCount = next.totalCount ?: totalCount
            } catch (e: Exception) {
                error = e.message ?: "加载更多评论失败"
            } finally {
                loading = false
            }
        }
    }

    fun requireLogin(): Boolean {
        if (repository.isLoggedIn) return true
        onNotice("登录后才能使用该功能")
        onOpenLogin()
        return false
    }

    fun toggleLike(comment: CommentItem) {
        if (!requireLogin()) return
        val nextLiked = !comment.liked
        comments = comments.map {
            if (it.id == comment.id) it.copy(
                liked = nextLiked,
                likeCount = (it.likeCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
            ) else it
        }
        scope.launch {
            try {
                repository.commentAction(video, comment.id, if (nextLiked) 1 else 2)
            } catch (e: Exception) {
                comments = comments.map {
                    if (it.id == comment.id) it.copy(
                        liked = comment.liked,
                        likeCount = comment.likeCount
                    ) else it
                }
                onNotice(e.message ?: "点赞失败")
            }
        }
    }

    fun deleteComment(comment: CommentItem) {
        if (!requireLogin()) return
        val snapshot = comments
        comments = comments.filter { it.id != comment.id }
        scope.launch {
            try {
                repository.deleteComment(video, comment.id)
                onNotice("评论已删除")
            } catch (e: Exception) {
                comments = snapshot
                onNotice(e.message ?: "删除失败")
            }
        }
    }

    fun expandReplies(comment: CommentItem) {
        if (expandedReplies.containsKey(comment.id)) {
            expandedReplies = expandedReplies - comment.id
            return
        }
        scope.launch {
            try {
                val replies = repository.commentReplies(video, comment.id, 1)
                expandedReplies = expandedReplies + (comment.id to replies.comments)
            } catch (e: Exception) {
                onNotice(e.message ?: "回复加载失败")
            }
        }
    }

    fun submitComment() {
        val text = draft.trim().take(200)
        if (text.isEmpty()) return
        val target = replyTarget
        val rootId = target?.rootId?.ifEmpty { target.id }
        val parentId = target?.id
        if (!requireLogin()) return
        draft = ""
        replyTarget = null
        scope.launch {
            try {
                val added = repository.addComment(video, text, rootId, parentId)
                val inserted = (added ?: CommentItem("local-${System.currentTimeMillis()}", "我", text)).copy(
                    author = "我",
                    timeText = "刚刚",
                    rootId = rootId.orEmpty()
                )
                if (rootId != null) {
                    expandedReplies = expandedReplies + (
                        rootId to (expandedReplies[rootId].orEmpty() + inserted)
                    )
                } else {
                    comments = listOf(inserted) + comments
                    totalCount = (totalCount ?: 0) + 1
                    onCountLoaded(totalCount ?: comments.size)
                }
            } catch (e: Exception) {
                draft = text
                onNotice(e.message ?: "评论发表失败")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BiliFlowTokens.Surface
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "评论（${totalCount ?: comments.size}）",
                    style = MaterialThemeTypographyTitle(),
                    color = BiliFlowTokens.TextPrimary
                )
                Spacer(Modifier.weight(1f))
                listOf("2" to "最热", "0" to "最新").forEach { (key, label) ->
                    val selected = sort == key
                    Text(
                        label,
                        color = if (selected) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { if (sort != key) sort = key }
                    )
                }
            }
            Text(
                text = video.title,
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color.White.copy(alpha = 0.08f))

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(comments, key = { it.id }) { comment ->
                    Column {
                        CommentRow(
                            comment = comment,
                            isOwn = ownMid > 0L && comment.mid == ownMid || comment.author == "我",
                            onLike = { toggleLike(comment) },
                            onReply = {
                                if (requireLogin()) {
                                    replyTarget = comment
                                    draft = "@${comment.author} $draft".take(200)
                                }
                            },
                            onDelete = { deleteComment(comment) },
                            onExpandReplies = { expandReplies(comment) },
                            replyCount = expandedReplies[comment.id]?.size ?: comment.replies.size
                        )
                        val replies = expandedReplies[comment.id]
                        if (replies != null) {
                            Column(modifier = Modifier.padding(start = 28.dp, top = 6.dp)) {
                                replies.forEach { reply ->
                                    CommentRow(
                                        comment = reply,
                                        isOwn = ownMid > 0L && reply.mid == ownMid || reply.author == "我",
                                        onLike = {},
                                        onReply = {
                                            if (requireLogin()) {
                                                replyTarget = comment
                                                draft = "@${reply.author} $draft".take(200)
                                            }
                                        },
                                        onDelete = { deleteComment(reply) },
                                        onExpandReplies = {},
                                        replyCount = 0,
                                        compact = true
                                    )
                                }
                                if (replies.isEmpty()) {
                                    Text("暂无回复", color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
                                }
                            }
                        } else if (comment.replies.isNotEmpty()) {
                            Text(
                                text = "查看 ${comment.replies.size} 条回复",
                                color = BiliFlowTokens.BiliPink,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .padding(start = 28.dp, top = 4.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { expandReplies(comment) }
                            )
                        }
                    }
                }
                item {
                    when {
                        loading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = BiliFlowTokens.BiliPink, modifier = Modifier.size(20.dp))
                        }
                        error != null -> Text(
                            error ?: "",
                            color = BiliFlowTokens.BiliPink,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { error = null; loadMore() }
                        )
                        hasMore -> Text(
                            "点击加载更多评论",
                            color = BiliFlowTokens.TextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { loadMore() }
                                .padding(vertical = 12.dp)
                        )
                        else -> Text(
                            if (comments.isEmpty()) "还没有评论，来发第一条吧" else "已加载全部评论",
                            color = BiliFlowTokens.TextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
            }

            if (replyTarget != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "回复 @${replyTarget!!.author}",
                        color = BiliFlowTokens.BiliPink,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "取消",
                        color = BiliFlowTokens.TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { replyTarget = null }
                    )
                }
            }
            if (showEmoji) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 6.dp)
                ) {
                    Emojis.forEach { emoji ->
                        Text(
                            emoji,
                            fontSize = 18.sp,
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { draft = (draft + emoji).take(200) }
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(200) },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(if (repository.isLoggedIn) "说点什么…" else "写评论（登录后可发表）")
                    },
                    maxLines = 3
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "😊",
                    fontSize = 20.sp,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showEmoji = !showEmoji }
                        .padding(4.dp)
                )
                Spacer(Modifier.width(4.dp))
                Button(onClick = { submitComment() }, enabled = draft.isNotBlank()) { Text("发送") }
            }
            Text(
                "${draft.length}/200",
                color = BiliFlowTokens.TextMuted,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.End).padding(top = 2.dp)
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MaterialThemeTypographyTitle() = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(
    fontWeight = FontWeight.Bold,
    fontSize = 16.sp
)

@Composable
private fun CommentRow(
    comment: CommentItem,
    isOwn: Boolean,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onExpandReplies: () -> Unit,
    replyCount: Int,
    compact: Boolean = false
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(if (compact) 26.dp else 32.dp)
                .clip(CircleShape)
                .background(BiliFlowTokens.BiliPinkSoft),
            contentAlignment = Alignment.Center
        ) {
            if (comment.authorAvatar.isNotBlank()) {
                AsyncImage(model = comment.authorAvatar, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                Text(comment.author.take(1), color = BiliFlowTokens.BiliPink, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    comment.author,
                    color = BiliFlowTokens.TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                if (comment.timeText.isNotBlank()) {
                    Text(" · ${comment.timeText}", color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
                }
            }
            Text(comment.content, color = BiliFlowTokens.TextPrimary, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    if (comment.liked) "♥ ${comment.likeCount}" else "♡ ${comment.likeCount}",
                    color = if (comment.liked) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onLike() }
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    "回复",
                    color = BiliFlowTokens.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onReply() }
                )
                if (replyCount > 0 && !compact) {
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "$replyCount 条回复",
                        color = BiliFlowTokens.TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onExpandReplies() }
                    )
                }
                if (isOwn) {
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "删除",
                        color = BiliFlowTokens.TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onDelete() }
                    )
                }
            }
        }
    }
}
