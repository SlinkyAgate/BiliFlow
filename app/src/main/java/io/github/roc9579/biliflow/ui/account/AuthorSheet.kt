package io.github.roc9579.biliflow.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.roc9579.biliflow.data.model.AuthorProfile
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosSheetDragHandle
import io.github.roc9579.biliflow.ui.theme.IosSheetScrim
import io.github.roc9579.biliflow.ui.theme.IosSheetShape
import kotlinx.coroutines.launch

/**
 * 作者半屏页：头像 / 昵称 / 粉丝 / 简介、关注/取消关注、TA 的投稿列表。
 * 点投稿可直接进入该 UP 主的刷流并定位到该视频。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthorSheet(
    mid: Long,
    fallbackName: String,
    fallbackAvatar: String,
    repository: FeedRepository,
    onDismiss: () -> Unit,
    onOpenAuthorFeed: (CustomFeedSpec.Author, String?) -> Unit,
    onNotice: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val profile by produceState<AuthorProfile?>(initialValue = null, mid) {
        value = if (mid > 0L) try { repository.authorProfile(mid) } catch (_: Exception) { null } else null
    }
    var following by remember(mid, profile) { mutableStateOf(profile?.following == true) }
    var busy by remember { mutableStateOf(false) }
    var page by remember(mid) { mutableIntStateOf(1) }
    var videos by remember(mid) { mutableStateOf(emptyList<VideoItem>()) }
    var endReached by remember(mid) { mutableStateOf(false) }
    val name = profile?.name ?: fallbackName.ifEmpty { "UP 主" }
    val face = profile?.face ?: fallbackAvatar

    LaunchedEffect(mid, page) {
        if (mid <= 0L) return@LaunchedEffect
        busy = true
        try {
            val list = repository.feedCustom(CustomFeedSpec.Author(mid, name), page)
            videos = if (page == 1) list.distinctBy { it.id } else (videos + list).distinctBy { it.id }
            endReached = list.size < 20
        } catch (_: Exception) {
            endReached = true
        } finally {
            busy = false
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
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(BiliFlowTokens.BiliPinkSoft),
                    contentAlignment = Alignment.Center
                ) {
                    if (face.isNotBlank()) {
                        AsyncImage(model = face, contentDescription = "作者头像", modifier = Modifier.fillMaxSize())
                    } else {
                        Text(name.take(1), color = BiliFlowTokens.BiliPink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, color = BiliFlowTokens.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "粉丝 ${profile?.fans ?: 0} · 投稿 ${profile?.videoCount ?: videos.size}",
                        color = BiliFlowTokens.TextMuted,
                        fontSize = 11.sp
                    )
                    profile?.sign?.takeIf { it.isNotBlank() }?.let { sign ->
                        Text(sign, color = BiliFlowTokens.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (mid > 0L) {
                    val scope = rememberCoroutineScope()
                    val toggleFollow: () -> Unit = {
                        if (!repository.isLoggedIn) {
                            onNotice("关注需要登录后才能使用")
                        } else {
                            val next = !following
                            following = next
                            onNotice(if (next) "已关注 $name" else "已取消关注")
                            scope.launch {
                                try {
                                    repository.follow(mid, next)
                                } catch (e: Exception) {
                                    following = !next
                                    onNotice(e.message ?: "关注操作失败")
                                }
                            }
                        }
                    }
                    if (following) {
                        OutlinedButton(onClick = toggleFollow) { Text("已关注") }
                    } else {
                        Button(onClick = toggleFollow) { Text("关注") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("TA 的视频", color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(videos, key = { it.id }) { video ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onDismiss()
                                onOpenAuthorFeed(CustomFeedSpec.Author(mid, name), video.id)
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(108.dp)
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
                            Text("评论 ${video.commentCount}", color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
                        }
                    }
                }
                item {
                    Text(
                        text = when {
                            busy -> "加载中…"
                            endReached && videos.isNotEmpty() -> "已加载全部"
                            !endReached -> "点击加载更多"
                            else -> "暂无投稿"
                        },
                        color = BiliFlowTokens.TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = !busy && !endReached
                            ) { page += 1 }
                            .padding(vertical = 12.dp)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
