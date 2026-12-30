package io.github.roc9579.biliflow.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.FavoriteFolder
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.data.model.resolveSelectedFavoriteFolder
import io.github.roc9579.biliflow.ui.components.LocalSmoothMode
import io.github.roc9579.biliflow.ui.components.VideoCardRow
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosMotion
import io.github.roc9579.biliflow.ui.theme.IosSheetDragHandle
import io.github.roc9579.biliflow.ui.theme.IosSheetScrim
import io.github.roc9579.biliflow.ui.theme.IosSheetShape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

/**
 * 个人内容列表页（历史记录 / 稍后再看 / 收藏夹）：
 * 每次进入都实时请求官方接口，按官方返回顺序以视频卡片纵向排列；
 * 收藏夹模式拉取账号全部创建的收藏夹与收藏/订阅的收藏夹/合集，支持顶部胶囊或全部列表切换；
 * 点击某条卡片时把当前列表及对应来源（含选中的收藏夹）带入沉浸式视频流并定位到被点条目，
 * 返回时按 FeedScreen 的返回栈回到进入前的现场。
 */
@Composable
fun LibraryScreen(
    visible: Boolean,
    spec: CustomFeedSpec,
    repository: FeedRepository,
    onDismiss: () -> Unit,
    onOpenVideo: (spec: CustomFeedSpec, items: List<VideoItem>, clickedId: String, loadedPage: Int) -> Unit
) {
    val isFavorites = spec is CustomFeedSpec.Favorites
    var folders by remember { mutableStateOf<List<FavoriteFolder>>(emptyList()) }
    var selectedFolder by remember { mutableStateOf<FavoriteFolder?>(null) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var lastReloadTick by remember { mutableIntStateOf(0) }

    var items by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    // 递增令牌：快速切换收藏夹或手动刷新时丢弃旧请求的过期响应，避免串夹
    var loadToken by remember { mutableIntStateOf(0) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    // 历史 / 收藏夹接口不返回点赞与评论数，按 bvid 从公开 view 接口补全并缓存，
    // 补全过程中的覆盖不改变官方顺序；记录进行中的 id 避免重复请求
    var countCache by remember { mutableStateOf<Map<String, Pair<Int, Int>>>(emptyMap()) }
    val enriching = remember { mutableSetOf<String>() }
    val scope = rememberCoroutineScope()

    val activeSpec: CustomFeedSpec = if (isFavorites) (selectedFolder?.toSpec() ?: spec) else spec

    fun applyCounts(list: List<VideoItem>): List<VideoItem> = list.map { video ->
        countCache[video.id]?.let { (like, comment) ->
            video.copy(likeCount = like, commentCount = comment)
        } ?: video
    }

    /** 对缺少计数的条目（点赞与评论都为 0）按 2 路并发补全真实计数，到达一批刷新一批。 */
    fun enrichCounts(candidates: List<VideoItem>) {
        val targets = candidates.filter { video ->
            video.bvid.isNotEmpty() && video.likeCount == 0 && video.commentCount == 0 &&
                video.id !in countCache && enriching.add(video.id)
        }
        if (targets.isEmpty()) return
        scope.launch {
            targets.chunked(2).forEach { chunk ->
                val results = chunk.map { video ->
                    async {
                        video.id to try {
                            repository.videoStat(video)
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll()
                val updates = results.mapNotNull { (id, stat) ->
                    stat?.let { id to (it.like to it.reply) }
                }.toMap()
                chunk.forEach { enriching.remove(it.id) }
                if (updates.isNotEmpty()) {
                    countCache = countCache + updates
                    items = applyCounts(items)
                }
            }
        }
    }

    suspend fun load(targetSpec: CustomFeedSpec, reset: Boolean) {
        val token = if (reset) {
            loadToken += 1
            loadToken
        } else {
            loadToken
        }
        val targetPage = if (reset) 1 else page + 1
        if (reset) {
            items = emptyList()
            page = 1
            loading = true
            loadingMore = false
            hasMore = true
            message = null
        } else {
            if (loading || loadingMore) return
            loadingMore = true
        }
        try {
            val list = repository.feedCustom(targetSpec, targetPage, 20)
            if (token != loadToken) return
            val before = if (reset) 0 else items.size
            val merged = if (reset) list else {
                val seen = items.mapTo(HashSet()) { it.id }
                items + list.filter { it.id !in seen }
            }
            items = applyCounts(merged)
            page = targetPage
            // 官方接口一次返回不足一页，或本页没有新增条目时认为已到底
            hasMore = list.size >= 20 && merged.size > before && targetPage < 20
            enrichCounts(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (token != loadToken) return
            message = e.message ?: "加载失败，请稍后重试"
            if (reset) hasMore = false
        } finally {
            if (token == loadToken) {
                loading = false
                loadingMore = false
            }
        }
    }

    fun selectFolder(folder: FavoriteFolder) {
        val current = selectedFolder
        if (current != null && current.id == folder.id && current.isSeason == folder.isSeason) {
            showFolderPicker = false
            return
        }
        selectedFolder = folder
        showFolderPicker = false
        activeJob?.cancel()
        activeJob = scope.launch { load(folder.toSpec(), reset = true) }
    }

    // 每次进入本页或点刷新时从官方实时拉取，不做任何本地缓存
    LaunchedEffect(visible, spec, repository, reloadTick) {
        activeJob?.cancel()
        activeJob = null
        if (!visible) {
            showFolderPicker = false
            return@LaunchedEffect
        }
        val manualReload = reloadTick != lastReloadTick
        lastReloadTick = reloadTick
        if (spec !is CustomFeedSpec.Favorites) {
            folders = emptyList()
            selectedFolder = null
            showFolderPicker = false
            load(spec, reset = true)
            return@LaunchedEffect
        }
        val preferred = if (manualReload && selectedFolder != null) {
            selectedFolder!!.id to selectedFolder!!.isSeason
        } else {
            spec.mediaId to spec.isSeason
        }
        loadToken += 1
        val token = loadToken
        items = emptyList()
        page = 1
        loading = true
        loadingMore = false
        hasMore = true
        message = null
        val fetched = try {
            repository.favoriteFolders()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (token == loadToken) {
                folders = emptyList()
                selectedFolder = null
                loading = false
                hasMore = false
                message = e.message ?: "加载失败，请稍后重试"
            }
            return@LaunchedEffect
        }
        if (token != loadToken) return@LaunchedEffect
        folders = fetched
        val chosen = resolveSelectedFavoriteFolder(fetched, preferred.first, preferred.second)
        selectedFolder = chosen
        if (chosen == null) {
            loading = false
            hasMore = false
            message = "暂无收藏夹"
            return@LaunchedEffect
        }
        load(chosen.toSpec(), reset = true)
    }

    val createdFolders = remember(folders) { folders.filter { it.isCreated } }
    val collectedFolders = remember(folders) { folders.filterNot { it.isCreated } }
    val folderRowState = rememberLazyListState()
    LaunchedEffect(folders, selectedFolder) {
        val current = selectedFolder ?: return@LaunchedEffect
        val createdIndex = createdFolders.indexOfFirst { it.id == current.id && it.isSeason == current.isSeason }
        val targetItemIndex = when {
            createdIndex >= 0 -> createdIndex
            else -> {
                val collectedIndex = collectedFolders.indexOfFirst {
                    it.id == current.id && it.isSeason == current.isSeason
                }
                if (collectedIndex >= 0) {
                    val dividerOffset = if (createdFolders.isNotEmpty()) 1 else 0
                    createdFolders.size + dividerOffset + collectedIndex
                } else {
                    -1
                }
            }
        }
        if (targetItemIndex >= 0) {
            folderRowState.animateScrollToItem(targetItemIndex)
        }
    }

    val smoothMode = LocalSmoothMode.current
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = IosMotion.pushEnter(smoothMode),
        exit = IosMotion.pushExit(smoothMode),
        modifier = Modifier
            .fillMaxSize()
            // 层级高于侧边栏抽屉（3f）：与官方 B 站一致，历史 / 稍后再看 / 收藏夹
            // 从「我的」右侧推入覆盖抽屉，返回时向右滑出重新露出抽屉
            .zIndex(4f)
    ) {
        // 背景放在 AnimatedVisibility 内容内部：退场时整页连同背景一起向右滑出，
        // 立即露出下方的抽屉，不出现「内容先消失、纯色背景仍盖住抽屉」的空屏
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BiliFlowTokens.Background)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = BiliFlowTokens.TextPrimary,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onDismiss() }
                        .padding(10.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = isFavorites && folders.size > 1
                        ) { showFolderPicker = true }
                ) {
                    Text(
                        text = activeSpec.label,
                        color = BiliFlowTokens.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFavorites && folders.size > 1) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "切换收藏夹",
                            tint = BiliFlowTokens.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "刷新",
                    tint = BiliFlowTokens.TextPrimary,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = !loading && !loadingMore
                        ) { reloadTick += 1 }
                        .padding(10.dp)
                )
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 收藏夹多夹切换栏：创建的收藏夹在前，订阅的收藏夹 / 合集在后，支持一键切换
            if (isFavorites && folders.isNotEmpty()) {
                LazyRow(
                    state = folderRowState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(
                        items = createdFolders,
                        key = { "created_${it.id}" }
                    ) { folder ->
                        val selected = selectedFolder?.id == folder.id &&
                            selectedFolder?.isSeason == folder.isSeason
                        FavoriteFolderChip(folder = folder, selected = selected) {
                            selectFolder(folder)
                        }
                    }
                    if (createdFolders.isNotEmpty() && collectedFolders.isNotEmpty()) {
                        item(key = "fav_collected_divider") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(14.dp)
                                        .background(Color.White.copy(alpha = 0.16f))
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "订阅",
                                    color = BiliFlowTokens.TextMuted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                    items(
                        items = collectedFolders,
                        key = { "collected_${it.isSeason}_${it.id}" }
                    ) { folder ->
                        val selected = selectedFolder?.id == folder.id &&
                            selectedFolder?.isSeason == folder.isSeason
                        FavoriteFolderChip(folder = folder, selected = selected) {
                            selectFolder(folder)
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isFavorites && folders.size > 1) {
                    "共 ${folders.size} 个收藏夹 · 与官方账号实时同步 · 点击任意视频进入刷流"
                } else {
                    "与官方账号实时同步 · 按官方顺序排列 · 点击任意视频进入刷流"
                },
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Box(modifier = Modifier.fillMaxSize().weight(1f)) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(items, key = { _, video -> video.id }) { _, video ->
                        VideoCardRow(video) { onOpenVideo(activeSpec, items, video.id, page) }
                    }
                    item {
                        when {
                            loading || loadingMore -> Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(22.dp),
                                    strokeWidth = 2.dp,
                                    color = BiliFlowTokens.BiliPink
                                )
                            }
                            items.isEmpty() -> Text(
                                text = message ?: "${activeSpec.label}：暂无内容",
                                color = BiliFlowTokens.TextMuted,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                textAlign = TextAlign.Center
                            )
                            hasMore -> {
                                // 列表触底后自动按官方顺序续拉下一页；绑定 activeSpec 与 loadToken 避免切夹后失效
                                LaunchedEffect(activeSpec, page, loadToken) {
                                    load(activeSpec, reset = false)
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            else -> Text(
                                text = if (message != null) "加载更多失败：$message" else "已加载全部内容",
                                color = BiliFlowTokens.TextMuted,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }

    if (visible && isFavorites && showFolderPicker && folders.isNotEmpty()) {
        FavoriteFolderPickerSheet(
            createdFolders = createdFolders,
            collectedFolders = collectedFolders,
            selected = selectedFolder,
            onSelect = { selectFolder(it) },
            onDismiss = { showFolderPicker = false }
        )
    }
}

@Composable
private fun FavoriteFolderChip(
    folder: FavoriteFolder,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) BiliFlowTokens.BiliPink.copy(alpha = 0.28f)
                else Color.White.copy(alpha = 0.07f)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (folder.isPrivate) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "私密收藏夹",
                tint = if (selected) BiliFlowTokens.TextPrimary else BiliFlowTokens.TextMuted,
                modifier = Modifier.size(12.dp)
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = folder.title,
            color = if (selected) BiliFlowTokens.TextPrimary else BiliFlowTokens.TextMuted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = folder.mediaCount.toString(),
            color = if (selected) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted.copy(alpha = 0.75f),
            fontSize = 11.sp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoriteFolderPickerSheet(
    createdFolders: List<FavoriteFolder>,
    collectedFolders: List<FavoriteFolder>,
    selected: FavoriteFolder?,
    onSelect: (FavoriteFolder) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = IosSheetShape,
        containerColor = BiliFlowTokens.Surface,
        scrimColor = IosSheetScrim,
        dragHandle = { IosSheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "选择收藏夹（${createdFolders.size + collectedFolders.size}）",
                color = BiliFlowTokens.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (createdFolders.isNotEmpty()) {
                    item(key = "header_created") {
                        Text(
                            text = "我创建的（${createdFolders.size}）",
                            color = BiliFlowTokens.TextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(createdFolders, key = { "sheet_created_${it.id}" }) { folder ->
                        FavoriteFolderPickerRow(
                            folder = folder,
                            selected = selected?.id == folder.id && selected?.isSeason == folder.isSeason,
                            onClick = { onSelect(folder) }
                        )
                    }
                }
                if (collectedFolders.isNotEmpty()) {
                    item(key = "header_collected") {
                        Text(
                            text = "收藏与订阅（${collectedFolders.size}）",
                            color = BiliFlowTokens.TextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                        )
                    }
                    items(collectedFolders, key = { "sheet_collected_${it.isSeason}_${it.id}" }) { folder ->
                        FavoriteFolderPickerRow(
                            folder = folder,
                            selected = selected?.id == folder.id && selected?.isSeason == folder.isSeason,
                            onClick = { onSelect(folder) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteFolderPickerRow(
    folder: FavoriteFolder,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) BiliFlowTokens.BiliPink.copy(alpha = 0.18f)
                else Color.White.copy(alpha = 0.04f)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = if (folder.isPrivate) Icons.Filled.Lock else Icons.Filled.Folder,
            contentDescription = null,
            tint = if (selected) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.title,
                color = BiliFlowTokens.TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildList {
                add("${folder.mediaCount} 个内容")
                if (folder.isPrivate) add("私密")
                if (folder.isSeason) add("合集")
                if (folder.author.isNotBlank()) add("UP：${folder.author}")
            }.joinToString(" · ")
            Text(
                text = meta,
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "当前选中",
                tint = BiliFlowTokens.BiliPink,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
