package io.github.roc9579.biliflow.ui.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import io.github.roc9579.biliflow.ui.components.AppIcons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.SettingsStore
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.HotSearchItem
import io.github.roc9579.biliflow.data.model.SearchAuthor
import io.github.roc9579.biliflow.data.model.SearchResult
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosMotion
import kotlinx.coroutines.delay

private val Orders = listOf(
    "totalrank" to "综合", "click" to "播放量", "pubdate" to "最新", "dm" to "弹幕", "stow" to "收藏"
)
private val Durations = listOf(0 to "全部", 1 to "10分钟内", 2 to "10-30分钟", 3 to "30-60分钟", 4 to "60分钟以上")
private val Partitions = listOf(
    "" to "全部分区", "1" to "动画", "4" to "游戏", "36" to "知识",
    "3" to "音乐", "160" to "生活", "188" to "科技", "181" to "影视"
)

/** 全屏搜索页：热搜 / 本地历史 / 联想 / 分类结果，点结果直接进刷流。 */
@Composable
fun SearchScreen(
    repository: FeedRepository,
    settings: SettingsStore,
    onDismiss: () -> Unit,
    onOpenSearchFeed: (CustomFeedSpec.Search, String?) -> Unit,
    onOpenAuthor: (Long, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("video") }
    var order by remember { mutableStateOf("totalrank") }
    var duration by remember { mutableStateOf(0) }
    var partition by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(1) }
    var result by remember { mutableStateOf(SearchResult()) }
    var hotList by remember { mutableStateOf(emptyList<HotSearchItem>()) }
    var suggestions by remember { mutableStateOf(emptyList<String>()) }
    var history by remember { mutableStateOf(settings.searchHistory()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var endReached by remember { mutableStateOf(false) }

    fun submit(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        query = clean
        submitted = true
        page = 1
        endReached = false
        result = SearchResult()
        suggestions = emptyList()
        settings.addSearchHistory(clean)
        history = settings.searchHistory()
    }

    LaunchedEffect(Unit) {
        try { hotList = repository.hotSearch() } catch (_: Exception) { }
    }
    // 输入联想：250ms 防抖，未提交时展示
    LaunchedEffect(query, submitted) {
        if (submitted || query.isBlank()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(250L)
        suggestions = try { repository.searchSuggest(query) } catch (_: Exception) { emptyList() }
    }
    LaunchedEffect(submitted, query, tab, order, duration, partition, page) {
        if (!submitted || query.isBlank()) return@LaunchedEffect
        busy = true
        error = null
        val next = try {
            repository.search(query, tab, order, duration, partition, page)
        } catch (e: Exception) {
            error = e.message ?: "搜索失败"
            SearchResult()
        } finally {
            busy = false
        }
        val current = result
        result = if (page > 1) SearchResult(
            videos = current.videos + next.videos,
            authors = current.authors + next.authors,
            totalCount = next.totalCount
        ) else next
        endReached = next.videos.size < 20 && next.authors.size < 20
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(2f)
            .background(BiliFlowTokens.Background)
            .statusBarsPadding()
    ) {
        // 顶部输入栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = BiliFlowTokens.TextPrimary,
                modifier = Modifier
                    .size(28.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
            )
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        submitted = false
                    },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = BiliFlowTokens.TextPrimary,
                        fontSize = 14.sp
                    ),
                    cursorBrush = SolidColor(BiliFlowTokens.BiliPink),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text("搜索视频、UP 主", color = BiliFlowTokens.TextMuted, fontSize = 14.sp)
                        }
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "清空",
                        tint = BiliFlowTokens.TextMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                query = ""
                                submitted = false
                                suggestions = emptyList()
                            }
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "搜索",
                color = BiliFlowTokens.BiliPink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { submit(query) }
            )
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        val contentMode = when {
            submitted -> 2
            query.isNotBlank() -> 1
            else -> 0
        }
        // 搜索页内部状态切换：历史/热搜 -> 输入联想 -> 搜索结果，iOS 式淡入 + 轻微上移
        AnimatedContent(
            targetState = contentMode,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(animationSpec = IosMotion.slideOffsetSpec()) { it / 20 }) togetherWith
                    fadeOut(tween(140))
            },
            label = "searchContent",
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) { mode ->
            when (mode) {
                2 -> ResultsContent(
                    result = result,
                    busy = busy,
                    error = error,
                    tab = tab,
                    order = order,
                    duration = duration,
                    partition = partition,
                    onTab = { tab = it; page = 1; result = SearchResult(); endReached = false },
                    onOrder = { order = it; page = 1; result = SearchResult(); endReached = false },
                    onDuration = { duration = it; page = 1; result = SearchResult(); endReached = false },
                    onPartition = { partition = it; page = 1; result = SearchResult(); endReached = false },
                    onLoadMore = { if (!endReached) page += 1 },
                    onOpenVideo = { video ->
                        val spec = CustomFeedSpec.Search(query, order, duration, partition, tab)
                        onOpenSearchFeed(spec, video.id)
                    },
                    onOpenAuthor = onOpenAuthor
                )
                1 -> SuggestContent(
                    suggestions = suggestions,
                    query = query,
                    onPick = { submit(it) }
                )
                else -> IdleContent(
                    history = history,
                    hotList = hotList,
                    onPick = { submit(it) },
                    onRemoveHistory = {
                        settings.removeSearchHistory(it)
                        history = settings.searchHistory()
                    },
                    onClearHistory = {
                        settings.clearSearchHistory()
                        history = emptyList()
                    }
                )
            }
        }
    }
}

@Composable
private fun IdleContent(
    history: List<String>,
    hotList: List<HotSearchItem>,
    onPick: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (history.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
                    Text("搜索历史", color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "清空历史",
                        tint = BiliFlowTokens.TextMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onClearHistory() }
                    )
                }
            }
            items(history.take(8), key = { "h-$it" }) { keyword ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onPick(keyword) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.Search, null, tint = BiliFlowTokens.TextMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(keyword, color = BiliFlowTokens.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "删除历史「$keyword」",
                        tint = BiliFlowTokens.TextMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onRemoveHistory(keyword) }
                    )
                }
            }
        }
        item {
            Text(
                "热搜榜",
                color = BiliFlowTokens.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 10.dp)
            )
        }
        items(hotList.take(20), key = { "hot-${it.keyword}" }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onPick(item.keyword) }
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (hotList.indexOf(item) + 1).toString(),
                    color = if (hotList.indexOf(item) < 3) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(24.dp)
                )
                Text(item.showName, color = BiliFlowTokens.TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SuggestContent(suggestions: List<String>, query: String, onPick: (String) -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Text(
                "搜索「$query」",
                color = BiliFlowTokens.BiliPink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onPick(query) }
                    .padding(vertical = 12.dp)
            )
        }
        items(suggestions, key = { it }) { text ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onPick(text) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Search, null, tint = BiliFlowTokens.TextMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(text, color = BiliFlowTokens.TextPrimary, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun ResultsContent(
    result: SearchResult,
    busy: Boolean,
    error: String?,
    tab: String,
    order: String,
    duration: Int,
    partition: String,
    onTab: (String) -> Unit,
    onOrder: (String) -> Unit,
    onDuration: (Int) -> Unit,
    onPartition: (String) -> Unit,
    onLoadMore: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onOpenAuthor: (Long, String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // 分类 Tab：视频 / UP 主
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            listOf("video" to "视频", "bili_user" to "UP 主").forEach { (key, label) ->
                val selected = tab == key
                Text(
                    text = label,
                    color = if (selected) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .padding(end = 20.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onTab(key) }
                )
            }
        }
        // 筛选行（仅视频结果）：排序 + 时长 + 分区
        if (tab == "video") {
            FilterRow(Orders.map { it.first to it.second }, order) { onOrder(it) }
            FilterRow(Durations.map { it.first.toString() to it.second }, duration.toString()) { onDuration(it.toInt()) }
            FilterRow(Partitions, partition) { onPartition(it) }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        if (busy && result.videos.isEmpty() && result.authors.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BiliFlowTokens.BiliPink, modifier = Modifier.size(28.dp))
            }
            return@Column
        }
        error?.let {
            Text(it, color = BiliFlowTokens.BiliPink, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
        }
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                fadeIn(tween(200)) togetherWith fadeOut(tween(130))
            },
            label = "searchTab",
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) { currentTab ->
            if (currentTab == "bili_user") {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(result.authors, key = { it.mid }) { author ->
                        AuthorRow(author) { onOpenAuthor(author.mid, author.name) }
                    }
                    item { LoadMoreRow(busy, result.authors.isNotEmpty()) { onLoadMore() } }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(result.videos, key = { it.id }) { video ->
                        VideoRow(video) { onOpenVideo(video) }
                    }
                    item { LoadMoreRow(busy, result.videos.isNotEmpty()) { onLoadMore() } }
                }
            }
        }
    }
}

@Composable
private fun FilterRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Text(
                text = label,
                color = if (active) BiliFlowTokens.TextPrimary else BiliFlowTokens.TextMuted,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (active) BiliFlowTokens.BiliPink.copy(alpha = 0.28f)
                        else Color.White.copy(alpha = 0.06f)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun VideoRow(video: VideoItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(120.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f))
        ) {
            if (video.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = video.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (video.durationSec > 0) {
                Text(
                    text = "${video.durationSec / 60}:${"%02d".format(video.durationSec % 60)}",
                    color = Color.White,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                video.title,
                color = BiliFlowTokens.TextPrimary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text("UP：${video.author}", color = BiliFlowTokens.TextMuted, fontSize = 11.sp, maxLines = 1)
            Text(
                "点赞 ${video.likeCount} · 评论 ${video.commentCount}",
                color = BiliFlowTokens.TextMuted,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun AuthorRow(author: SearchAuthor, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(BiliFlowTokens.BiliPinkSoft),
            contentAlignment = Alignment.Center
        ) {
            if (author.face.isNotBlank()) {
                AsyncImage(model = author.face, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                Text(author.name.take(1), color = BiliFlowTokens.BiliPink, fontSize = 18.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(author.name, color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                "粉丝 ${author.fans} · 投稿 ${author.videoCount}",
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp
            )
            Text(author.sign, color = BiliFlowTokens.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LoadMoreRow(busy: Boolean, hasItems: Boolean, onLoadMore: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !busy && hasItems
            ) { onLoadMore() }
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (busy) "加载中…" else if (hasItems) "点击加载更多" else "没有找到相关内容",
            color = BiliFlowTokens.TextMuted,
            fontSize = 12.sp
        )
    }
}
