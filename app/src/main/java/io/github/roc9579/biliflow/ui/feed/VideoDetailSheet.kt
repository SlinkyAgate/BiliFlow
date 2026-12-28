package io.github.roc9579.biliflow.ui.feed

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.PagePart
import io.github.roc9579.biliflow.data.model.VideoDetail
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosSheetDragHandle
import io.github.roc9579.biliflow.ui.theme.IosSheetScrim
import io.github.roc9579.biliflow.ui.theme.IosSheetShape
import kotlinx.coroutines.launch

/**
 * 点击左下文案或「更多」面板中的「视频详情」打开的半屏页。
 *
 * 对齐 B 站视频详情：播放 / 弹幕 / 三连统计、完整简介、分 P 选集、发弹幕与官方相关推荐；
 * 点相关推荐里的任意一条直接把整组推荐接入刷流并定位到该条。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoDetailSheet(
    video: VideoItem,
    repository: FeedRepository,
    loggedIn: Boolean,
    currentPositionMs: Long,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit,
    onOpenRelatedFeed: (CustomFeedSpec, String) -> Unit,
    onPlayPart: (PagePart) -> Unit,
    onOpenLogin: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var descExpanded by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    val detail by produceState<VideoDetail?>(initialValue = null, video.bvid) {
        value = try { repository.videoDetail(video) } catch (e: Exception) { null }
    }
    val related by produceState(initialValue = emptyList<VideoItem>(), video.bvid) {
        value = try { repository.related(video) } catch (e: Exception) { emptyList() }
    }
    val parts by produceState(initialValue = emptyList<PagePart>(), video.bvid, detail) {
        value = detail?.pages.orEmpty().ifEmpty {
            try { repository.pageList(video) } catch (e: Exception) { emptyList() }
        }
    }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = detail?.title?.ifEmpty { video.title } ?: video.title,
                color = BiliFlowTokens.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = listOfNotNull(
                    "@${video.author}".takeIf { video.author.isNotEmpty() },
                    detail?.tname?.takeIf { it.isNotEmpty() },
                    video.bvid.takeIf { it.isNotEmpty() },
                    detail?.pubdate?.takeIf { it > 0 }?.let { pubDateText(it) }
                ).joinToString(" · "),
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(12.dp))

            // 统计行：播放 / 弹幕 / 点赞 / 投币 / 收藏 / 分享
            val stat = detail?.stat
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(
                    "播放" to (stat?.view ?: 0),
                    "弹幕" to (stat?.danmaku ?: 0),
                    "点赞" to (stat?.like ?: video.likeCount),
                    "投币" to (stat?.coin ?: 0),
                    "收藏" to (stat?.favorite ?: 0),
                    "分享" to (stat?.share ?: 0)
                ).forEach { (label, count) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(detailCount(count), color = BiliFlowTokens.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(label, color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = 0.08f))

            val desc = detail?.desc.orEmpty()
            if (desc.isNotEmpty()) {
                Text(
                    text = desc,
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    maxLines = if (descExpanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .animateContentSize(tween(260))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { descExpanded = !descExpanded }
                )
                Text(
                    text = if (descExpanded) "收起简介" else "展开简介",
                    color = BiliFlowTokens.BiliPink,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { descExpanded = !descExpanded }
                )
                Spacer(Modifier.height(12.dp))
            }

            // 分 P / 选集
            if (parts.size > 1) {
                Text("选集 · ${parts.size}P", color = BiliFlowTokens.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                parts.take(30).forEach { part ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(BiliFlowTokens.SurfaceElevated)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onPlayPart(part) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("P${part.page}", color = BiliFlowTokens.BiliPink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            part.part.ifEmpty { "第 ${part.page} 集" },
                            color = BiliFlowTokens.TextPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (part.durationSec > 0) {
                            Text(detailDuration(part.durationSec), color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.height(12.dp))
            }

            // 发弹幕：对齐 B 站播放器，未登录时引导登录而不是静默失败
            Text("发弹幕", color = BiliFlowTokens.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 100) draft = it },
                    placeholder = { Text("发个友善的弹幕见证当下", color = BiliFlowTokens.TextMuted, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = BiliFlowTokens.TextPrimary,
                        unfocusedTextColor = BiliFlowTokens.TextPrimary,
                        focusedContainerColor = BiliFlowTokens.SurfaceElevated,
                        unfocusedContainerColor = BiliFlowTokens.SurfaceElevated
                    )
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(BiliFlowTokens.BiliPink)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!loggedIn) { onOpenLogin(); return@clickable }
                            if (draft.isBlank() || sending) return@clickable
                            sending = true
                            scope.launch {
                                try {
                                    val ok = repository.sendDanmaku(video, draft, currentPositionMs)
                                    onNotice(if (ok) "弹幕已发送" else "弹幕发送失败")
                                    if (ok) draft = ""
                                } catch (e: Exception) {
                                    onNotice(e.message ?: "弹幕发送失败")
                                } finally { sending = false }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送弹幕", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(14.dp))

            // 官方相关推荐：点任意一条把整组结果接入刷流
            if (related.isNotEmpty()) {
                Text("相关推荐", color = BiliFlowTokens.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                related.take(12).forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onOpenRelatedFeed(
                                    CustomFeedSpec.Related(video.bvid, video.title.take(12)),
                                    item.id
                                )
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = item.coverUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 92.dp, height = 56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(BiliFlowTokens.SurfaceElevated)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = BiliFlowTokens.TextPrimary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "@${item.author}",
                                color = BiliFlowTokens.TextMuted,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                Text("暂无相关推荐", color = BiliFlowTokens.TextMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun detailCount(count: Int): String = when {
    count >= 10000 -> "%.1f万".format(count / 10000.0)
    else -> count.toString()
}

private fun detailDuration(sec: Int): String = "%02d:%02d".format(sec / 60, sec % 60)

private fun pubDateText(sec: Long): String =
    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date(sec * 1000L))
