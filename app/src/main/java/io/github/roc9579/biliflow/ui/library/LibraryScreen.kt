package io.github.roc9579.biliflow.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.ui.components.VideoCardRow
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosMotion
import kotlinx.coroutines.launch

/**
 * 个人内容列表页（历史记录 / 稍后再看 / 收藏夹）：
 * 每次进入都实时请求官方接口，按官方返回顺序以视频卡片纵向排列；
 * 点击某条卡片时把整份有序列表带入沉浸式视频流并定位到被点条目，
 * 返回时按 FeedScreen 的返回栈回到进入前的现场。
 */
@Composable
fun LibraryScreen(
    visible: Boolean,
    spec: CustomFeedSpec,
    repository: FeedRepository,
    onDismiss: () -> Unit,
    onOpenVideo: (items: List<VideoItem>, clickedId: String, loadedPage: Int) -> Unit
) {
    var items by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load(reset: Boolean) {
        val targetPage = if (reset) 1 else page + 1
        if (reset) {
            loading = true
            hasMore = true
            message = null
        } else {
            loadingMore = true
        }
        try {
            val list = repository.feedCustom(spec, targetPage, 20)
            val before = if (reset) 0 else items.size
            val merged = if (reset) list else {
                val seen = items.mapTo(HashSet()) { it.id }
                items + list.filter { it.id !in seen }
            }
            items = merged
            page = targetPage
            // 官方接口一次返回不足一页，或本页没有新增条目时认为已到底
            hasMore = list.size >= 20 && merged.size > before && targetPage < 20
        } catch (e: Exception) {
            message = e.message ?: "加载失败，请稍后重试"
            if (reset) hasMore = false
        } finally {
            loading = false
            loadingMore = false
        }
    }

    // 每次进入本页都从 page=1 实时拉取，不做任何本地缓存
    LaunchedEffect(visible, spec, repository) { if (visible) load(reset = true) }

    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = IosMotion.pushEnter(),
        exit = IosMotion.pushExit(),
        modifier = Modifier
            .fillMaxSize()
            .background(BiliFlowTokens.Background)
            .zIndex(2.5f)
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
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
                Text(
                    text = spec.label,
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "刷新",
                    tint = BiliFlowTokens.TextPrimary,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = !loading && !loadingMore
                        ) { scope.launch { load(reset = true) } }
                        .padding(10.dp)
                )
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Spacer(Modifier.height(4.dp))
            Text(
                text = "与官方账号实时同步 · 按官方顺序排列 · 点击任意视频进入刷流",
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Box(modifier = Modifier.fillMaxSize().weight(1f)) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(items, key = { _, video -> video.id }) { _, video ->
                        VideoCardRow(video) { onOpenVideo(items, video.id, page) }
                    }
                    item {
                        when {
                            loading || loadingMore -> Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(22.dp),
                                    strokeWidth = 2.dp,
                                    color = BiliFlowTokens.BiliPink
                                )
                            }
                            items.isEmpty() -> Text(
                                text = message ?: "${spec.label}：暂无内容",
                                color = BiliFlowTokens.TextMuted,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            hasMore -> {
                                // 列表触底后自动按官方顺序续拉下一页
                                LaunchedEffect(page) { scope.launch { load(reset = false) } }
                                Spacer(Modifier.height(8.dp))
                            }
                            else -> Text(
                                text = if (message != null) "加载更多失败：$message" else "已加载全部内容",
                                color = BiliFlowTokens.TextMuted,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
