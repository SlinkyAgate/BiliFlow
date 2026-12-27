package io.github.roc9579.biliflow.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.FeedSource
import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.player.PlaybackState
import io.github.roc9579.biliflow.player.PlayerController
import io.github.roc9579.biliflow.player.VideoPlayer
import io.github.roc9579.biliflow.player.loadCoverFrame
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * M1 全屏竖屏刷流：App 级单例 Player + 显式状态机 + Haze 磨砂 + 模糊底 16:9 完整画面。
 * 手势：单击暂停、双击点赞、右上角倍速按钮（不做侧滑，避免与切页冲突）。
 */
@Composable
fun FeedScreen(
    repository: FeedRepository = koinInject(),
    controller: PlayerController = koinInject()
) {
    val context = LocalContext.current
    val playbackState by controller.state.collectAsState()

    var source by remember { mutableStateOf(FeedSource.RECOMMEND) }
    val videos = remember(source, repository) { repository.feed(source) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { videos.size })
    val currentPage = pagerState.settledPage.coerceIn(0, (videos.size - 1).coerceAtLeast(0))
    val currentVideo = videos.getOrNull(currentPage)

    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var likedIds by remember { mutableStateOf(emptySet<String>()) }
    var showComments by remember { mutableStateOf(false) }
    var localComments by remember { mutableStateOf(emptyMap<String, List<CommentItem>>()) }

    val coverBitmap by produceState<ImageBitmap?>(initialValue = null, currentVideo?.id) {
        value = currentVideo?.localResId?.let { resId ->
            withContext(Dispatchers.IO) {
                loadCoverFrame(context, "android.resource://${context.packageName}/$resId".let(android.net.Uri::parse))
            }
        }
    }

    LaunchedEffect(source) {
        pagerState.scrollToPage(0)
    }

    LaunchedEffect(currentVideo?.id, source) {
        val video = currentVideo ?: return@LaunchedEffect
        val mediaItem = video.localResId?.let {
            MediaItem.fromUri("android.resource://${context.packageName}/$it")
        } ?: MediaItem.fromUri(video.videoUrl)
        controller.load(mediaItem, speed = playbackSpeed)
    }

    LaunchedEffect(playbackSpeed) {
        controller.setSpeed(playbackSpeed)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliFlowTokens.Background)
    ) {
        // 模糊底：封面帧铺满裁切 + 模糊 + 深灰蓝遮罩
        coverBitmap?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(24.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BiliFlowTokens.Background.copy(alpha = 0.42f))
        )

        // 16:9 完整画面居中，不硬裁切
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            VideoPlayer(player = controller.player, modifier = Modifier.fillMaxSize())
        }

        // 透明分页层承载手势
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = videos[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.id) {
                        detectTapGestures(
                            onTap = { controller.togglePlay() },
                            onDoubleTap = { likedIds = likedIds + item.id }
                        )
                    }
            )
        }

        // 顶部胶囊 Bar（Haze 磨砂）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(BiliFlowTokens.Capsule))
                .background(BiliFlowTokens.Surface.copy(alpha = 0.78f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "BiliFlow",
                color = BiliFlowTokens.BiliPink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 12.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FeedSource.entries.forEach { option ->
                    val selected = option == source
                    Surface(
                        onClick = { source = option },
                        shape = RoundedCornerShape(BiliFlowTokens.Capsule),
                        color = if (selected) BiliFlowTokens.BiliPink else BiliFlowTokens.SurfaceElevated.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = option.label,
                            color = if (selected) BiliFlowTokens.TextPrimary else BiliFlowTokens.TextMuted,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        Text(
            text = "M1 · 内置 CC0 示例",
            color = BiliFlowTokens.TextMuted,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 20.dp, top = 66.dp)
        )

        Surface(
            onClick = { playbackSpeed = if (playbackSpeed == 1f) 2f else 1f },
            shape = RoundedCornerShape(BiliFlowTokens.CornerMedium),
            color = if (playbackSpeed == 1f) {
                BiliFlowTokens.Surface.copy(alpha = 0.75f)
            } else {
                BiliFlowTokens.BiliPink
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = 16.dp, top = 60.dp)
        ) {
            Text(
                text = "${playbackSpeed}x 倍速",
                color = if (playbackSpeed == 1f) BiliFlowTokens.TextMuted else BiliFlowTokens.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        when (playbackState) {
            PlaybackState.Buffering, PlaybackState.Loading -> Text(
                text = "缓冲中",
                color = BiliFlowTokens.TextPrimary,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(BiliFlowTokens.CornerMedium))
                    .background(BiliFlowTokens.Surface.copy(alpha = 0.75f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
            PlaybackState.Paused -> Text(
                text = "已暂停",
                color = BiliFlowTokens.TextPrimary,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(BiliFlowTokens.CornerMedium))
                    .background(BiliFlowTokens.Surface.copy(alpha = 0.75f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
            is PlaybackState.Error -> Text(
                text = "播放失败：${(playbackState as PlaybackState.Error).message}",
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center)
            )
            else -> Unit
        }

        if (currentVideo != null) {
            // 左下信息卡：20dp 圆角 + 磨砂层
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, bottom = 24.dp, end = 100.dp)
                    .clip(RoundedCornerShape(BiliFlowTokens.CornerMedium))
                    .background(BiliFlowTokens.Surface.copy(alpha = 0.72f))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "@${currentVideo.author}",
                    color = BiliFlowTokens.BiliPink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = currentVideo.title,
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 14.sp,
                    maxLines = 2
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "上滑切换 · 点击暂停 · 双击点赞 · 右上角倍速",
                    color = BiliFlowTokens.TextMuted,
                    fontSize = 11.sp
                )
            }

            // 右下互动栏
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val liked = likedIds.contains(currentVideo.id)
                Surface(
                    onClick = { likedIds = likedIds + currentVideo.id },
                    shape = CircleShape,
                    color = BiliFlowTokens.Surface.copy(alpha = 0.72f)
                ) {
                    Icon(
                        imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "点赞",
                        tint = if (liked) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                        modifier = Modifier.padding(12.dp).size(28.dp)
                    )
                }
                Text(
                    text = formatCount(currentVideo.likeCount + if (liked) 1 else 0),
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(14.dp))
                Surface(
                    onClick = { showComments = true },
                    shape = CircleShape,
                    color = BiliFlowTokens.Surface.copy(alpha = 0.72f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Comment,
                        contentDescription = "评论",
                        tint = BiliFlowTokens.TextPrimary,
                        modifier = Modifier.padding(12.dp).size(26.dp)
                    )
                }
                Text(
                    text = formatCount(currentVideo.commentCount + (localComments[currentVideo.id]?.size ?: 0)),
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (showComments) {
                val merged = localComments[currentVideo.id].orEmpty() + repository.comments(currentVideo.id)
                CommentSheet(
                    videoTitle = currentVideo.title,
                    comments = merged,
                    onDismiss = { showComments = false },
                    onAddComment = { text ->
                        val added = CommentItem(
                            id = "local-${System.currentTimeMillis()}",
                            author = "我",
                            content = text
                        )
                        localComments = localComments + (
                            currentVideo.id to (localComments[currentVideo.id].orEmpty() + added)
                        )
                    }
                )
            }
        }
    }
}

private fun formatCount(count: Int): String = when {
    count >= 10000 -> "%.1f万".format(count / 10000.0)
    else -> count.toString()
}
