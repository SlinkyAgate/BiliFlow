package io.github.roc9579.biliflow.ui.discover

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.DiscoverCategory
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosMotion

/**
 * 发现页：对齐 B 站「分区 / 排行榜 / 每周必看」的内容广度，同时保留抖音式「点卡片即进刷流」。
 *
 * 所有列表按官方接口返回顺序展示，点任意卡片把整组结果作为临时刷流来源并定位到该条。
 */
private enum class DiscoverTab(val label: String, val kind: String) {
    Ranking("排行榜", "ranking"),
    Region("分区最新", "region"),
    Weekly("每周必看", "weekly")
}

private val Regions = listOf(
    DiscoverCategory(0, "全站"),
    DiscoverCategory(1, "动画"),
    DiscoverCategory(3, "音乐"),
    DiscoverCategory(4, "游戏"),
    DiscoverCategory(5, "娱乐"),
    DiscoverCategory(36, "科技"),
    DiscoverCategory(129, "舞蹈"),
    DiscoverCategory(160, "生活"),
    DiscoverCategory(181, "影视"),
    DiscoverCategory(188, "数码"),
    DiscoverCategory(217, "动物圈"),
    DiscoverCategory(223, "汽车"),
    DiscoverCategory(234, "运动"),
    DiscoverCategory(249, "知识"),
    DiscoverCategory(300, "美食"),
    DiscoverCategory(331, "时尚"),
    DiscoverCategory(333, "鬼畜")
)

private val RankTypes = listOf("all" to "全部", "rookie" to "新人", "origin" to "原创")

private data class DiscoverResult(val items: List<VideoItem> = emptyList(), val loading: Boolean = true)

@Composable
fun DiscoverScreen(
    repository: FeedRepository,
    onDismiss: () -> Unit,
    onOpenFeed: (CustomFeedSpec, String) -> Unit,
    onNotice: (String) -> Unit
) {
    var tab by remember { mutableStateOf(DiscoverTab.Ranking) }
    var rid by remember { mutableStateOf(0) }
    var rankType by remember { mutableStateOf("all") }

    val result by produceState(
        initialValue = DiscoverResult(),
        tab, rid, rankType
    ) {
        value = DiscoverResult(emptyList(), true)
        value = try {
            val list = when (tab) {
                DiscoverTab.Ranking -> repository.ranking(rid, rankType)
                DiscoverTab.Region -> repository.region(if (rid == 0) 1 else rid, 1, 20)
                DiscoverTab.Weekly -> repository.weekly()
            }
            DiscoverResult(list, false)
        } catch (e: Exception) {
            onNotice(e.message ?: "发现页内容加载失败")
            DiscoverResult(emptyList(), false)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliFlowTokens.Background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BiliFlowTokens.SurfaceElevated)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = BiliFlowTokens.TextPrimary)
            }
            Spacer(Modifier.width(12.dp))
            Text("发现", color = BiliFlowTokens.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(
                text = when (tab) {
                    DiscoverTab.Ranking -> "分区排行榜"
                    DiscoverTab.Region -> "分区最新投稿"
                    DiscoverTab.Weekly -> "官方每周必看"
                },
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp
            )
        }

        // 三个来源 Tab
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            DiscoverTab.entries.forEach { option ->
                val selected = option == tab
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clip(RoundedCornerShape(BiliFlowTokens.Capsule))
                        .background(if (selected) BiliFlowTokens.BiliPink else BiliFlowTokens.Surface)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { tab = option; rid = 0 }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        option.label,
                        color = if (selected) BiliFlowTokens.TextPrimary else BiliFlowTokens.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // 分区 / 榜单类型筛选
        if (tab != DiscoverTab.Weekly) {
            if (tab == DiscoverTab.Ranking) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(RankTypes) { (value, label) ->
                        FilterChip(label, rankType == value) { rankType = value }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(Regions) { category ->
                    FilterChip(category.name, rid == category.id) { rid = category.id }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Tab 切换：iOS 式横向推入推出，列表 / 空态 / 加载态共享同一容器
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                val slideSpec = IosMotion.slideOffsetSpec()
                (slideInHorizontally(animationSpec = slideSpec) { if (forward) it / 4 else -it / 4 } +
                    fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(animationSpec = slideSpec) { if (forward) -it / 4 else it / 4 } +
                        fadeOut(tween(140)))
            },
            label = "discoverTab",
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) { currentTab ->
            when {
                result.loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("加载中…", color = BiliFlowTokens.TextMuted, fontSize = 13.sp)
                }
                result.items.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无内容", color = BiliFlowTokens.TextMuted, fontSize = 13.sp)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(result.items, key = { it.id }) { video ->
                        DiscoverCard(video) {
                            val label = when (currentTab) {
                                DiscoverTab.Ranking -> "排行榜 · ${RankTypes.find { it.first == rankType }?.second ?: "全部"}"
                                DiscoverTab.Region -> "分区 · ${Regions.find { it.id == rid }?.name ?: "动画"}"
                                DiscoverTab.Weekly -> "每周必看"
                            }
                            val targetRid = if (currentTab == DiscoverTab.Region && rid == 0) 1 else rid
                            onOpenFeed(
                                CustomFeedSpec.Discover(currentTab.kind, targetRid, label),
                                video.id
                            )
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(BiliFlowTokens.Capsule))
            .background(if (selected) BiliFlowTokens.BiliPinkSoft else BiliFlowTokens.Surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun DiscoverCard(video: VideoItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BiliFlowTokens.Surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
    ) {
        AsyncImage(
            model = video.coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(BiliFlowTokens.SurfaceElevated)
        )
        Column(modifier = Modifier.padding(8.dp)) {
            Text(
                video.title,
                color = BiliFlowTokens.TextPrimary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "@${video.author}" + if (video.durationSec > 0) " · ${discoverDuration(video.durationSec)}" else "",
                color = BiliFlowTokens.TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun discoverDuration(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)
