package io.github.roc9579.biliflow.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.FeedSource
import io.github.roc9579.biliflow.data.model.CommentItem
import io.github.roc9579.biliflow.player.VideoPlayer

/**
 * M1 全屏竖屏刷流：上下滑动切换视频、来源切换、点击暂停、双击点赞、倍速切换、评论抽屉。
 * 使用单个共享 ExoPlayer，避免多页面同时持有播放器造成资源压力。
 */
@Composable
fun FeedScreen(repository: FeedRepository) {
    var source by remember { mutableStateOf(FeedSource.RECOMMEND) }
    val videos = remember(source, repository) { repository.feed(source) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { videos.size })
    val currentPage = pagerState.settledPage.coerceIn(0, (videos.size - 1).coerceAtLeast(0))
    val currentVideo = videos.getOrNull(currentPage)

    val context = LocalContext.current
    val player = remember(context) { ExoPlayer.Builder(context).build() }
    var isPlaying by remember { mutableStateOf(true) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var likedIds by remember { mutableStateOf(emptySet<String>()) }
    var showComments by remember { mutableStateOf(false) }
    var localComments by remember { mutableStateOf(emptyMap<String, List<CommentItem>>()) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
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
        player.setMediaItem(mediaItem)
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.prepare()
        player.playWhenReady = true
        player.play()
    }

    LaunchedEffect(playbackSpeed) {
        player.playbackParameters = PlaybackParameters(playbackSpeed)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        VideoPlayer(player = player, modifier = Modifier.fillMaxSize())

        // 透明分页层：仅承载手势与每页状态，视频画面由底层共享播放器渲染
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
                            onTap = {
                                if (player.isPlaying) player.pause() else player.play()
                            },
                            onDoubleTap = {
                                likedIds = likedIds + item.id
                            }
                        )
                    }
            )
        }

        // 顶部：来源切换 + M1 示例数据标识
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FeedSource.entries.forEach { option ->
                val selected = option == source
                Surface(
                    onClick = { source = option },
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Black.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = option.label,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Text(
            text = "M1 · 示例数据",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = 58.dp)
        )

        Surface(
            onClick = { playbackSpeed = if (playbackSpeed == 1f) 2f else 1f },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = 16.dp, top = 54.dp)
        ) {
            Text(
                text = "${playbackSpeed}x 倍速",
                color = if (playbackSpeed == 1f) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        if (!isPlaying) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.5f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = "已暂停",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // 左下：标题与作者
        if (currentVideo != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, bottom = 24.dp, end = 88.dp)
            ) {
                Text(
                    text = "@${currentVideo.author}",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = currentVideo.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 2
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "上滑切换 · 点击暂停 · 双击点赞 · 右上角倍速",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp
                )
            }

            // 右下：互动栏（首版仅点赞与评论）
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val liked = likedIds.contains(currentVideo.id)
                IconButton(onClick = { likedIds = likedIds + currentVideo.id }) {
                    Icon(
                        imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "点赞",
                        tint = if (liked) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = formatCount(currentVideo.likeCount + if (liked) 1 else 0),
                    color = Color.White,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(16.dp))
                IconButton(onClick = { showComments = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Comment,
                        contentDescription = "评论",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = formatCount(currentVideo.commentCount + (localComments[currentVideo.id]?.size ?: 0)),
                    color = Color.White,
                    fontSize = 12.sp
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
