package io.github.roc9579.biliflow.ui.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.roc9579.biliflow.data.model.PagePart
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.ui.components.LocalSmoothMode
import io.github.roc9579.biliflow.ui.components.VideoCardRow
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosMotion
import io.github.roc9579.biliflow.ui.theme.IosSheetShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DetailSheetBackground = Color(0xFF18131B)
private val DetailSheetText = Color(0xFFF8F3F7)
private val DetailSheetMuted = Color(0xFFAD9DA9)

/**
 * 视频详情底部面板：与评论区面板共用同一套上滑 / 下拉物理和视频上挤排版。
 * 展开时视频被推到上方、右侧按钮与弹幕 / 画质胶囊淡出；面板内显示完整标题、
 * 发布时间与实时在看人数、详细简介、播放量、分 P 选集与官方相关推荐。
 * 支持点顶部手柄 / 关闭按钮以及列表滑到顶后继续下拉关闭。
 */
@Composable
fun VideoDetailSheet(
    video: VideoItem,
    visible: Boolean,
    desc: String,
    pubdate: Long,
    viewCount: Int,
    onlineText: String?,
    parts: List<PagePart>,
    activeCid: Long,
    related: List<VideoItem>,
    heightFraction: Float,
    onDismiss: () -> Unit,
    onSelectPart: (PagePart) -> Unit,
    onOpenRelated: (VideoItem) -> Unit
) {
    val scope = rememberCoroutineScope()
    val dragOffset = remember { androidx.compose.animation.core.Animatable(0f) }
    val dragRaw = remember { mutableFloatStateOf(0f) }
    val dragThresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    val sheetHeightPx = with(LocalDensity.current) {
        (LocalConfiguration.current.screenHeightDp * heightFraction).dp.toPx().coerceAtLeast(1f)
    }
    var settleSeq by remember { mutableIntStateOf(0) }

    val dragState = rememberDraggableState { delta ->
        scope.launch {
            val raw = (dragRaw.floatValue + delta).coerceAtMost(sheetHeightPx)
            dragRaw.floatValue = raw
            val next = if (raw >= 0f) raw else -IosMotion.rubberBand(-raw, sheetHeightPx)
            dragOffset.snapTo(next)
        }
    }

    fun settleSheetDrag(velocity: Float) {
        settleSeq++
        dragRaw.floatValue = 0f
        scope.launch {
            if (IosMotion.shouldDismiss(dragOffset.value, velocity, dragThresholdPx)) {
                dragOffset.animateTo(
                    targetValue = sheetHeightPx,
                    animationSpec = androidx.compose.animation.core.tween(
                        180,
                        easing = IosMotion.Accelerate
                    )
                )
                onDismiss()
            } else {
                dragOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = IosMotion.SheetSpring,
                    initialVelocity = velocity
                )
            }
        }
    }

    val sheetNestedScroll = remember(sheetHeightPx, dragThresholdPx, visible) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!visible || source != NestedScrollSource.UserInput) return Offset.Zero
                val raw = dragRaw.floatValue
                if (available.y < 0f && raw > 0f) {
                    val next = (raw + available.y).coerceAtLeast(0f)
                    dragRaw.floatValue = next
                    scope.launch { dragOffset.snapTo(next) }
                    return Offset(0f, next - raw)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!visible || source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f) {
                    val next = (dragRaw.floatValue + available.y).coerceAtMost(sheetHeightPx)
                    dragRaw.floatValue = next
                    scope.launch { dragOffset.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!visible) return Velocity.Zero
                if (dragRaw.floatValue > 0f) {
                    settleSheetDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (visible && dragRaw.floatValue > 0f) {
                    settleSheetDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val sheetReleaseWatcher = Modifier.pointerInput(visible) {
        if (!visible) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var pressed = true
            while (pressed) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                pressed = event.changes.any { it.pressed }
            }
            val before = settleSeq
            if (dragRaw.floatValue > 0f) {
                scope.launch {
                    delay(70)
                    if (settleSeq == before && dragRaw.floatValue > 0f) settleSheetDrag(0f)
                }
            }
        }
    }

    val handleDragModifier = Modifier.draggable(
        state = dragState,
        orientation = Orientation.Vertical,
        onDragStarted = {
            dragRaw.floatValue = dragOffset.value
            scope.launch { dragOffset.stop() }
        },
        onDragStopped = { velocity -> settleSheetDrag(velocity) }
    )

    Box(modifier = Modifier.fillMaxSize().zIndex(2.6f)) {
        // 轻遮罩：与评论面板一致，保留上方被挤上去的视频画面
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(androidx.compose.animation.core.tween(220)),
            exit = fadeOut(androidx.compose.animation.core.tween(220))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val progress = (dragOffset.value / sheetHeightPx).coerceIn(0f, 1f)
                        drawRect(Color.Black.copy(alpha = 0.30f * (1f - progress)))
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
            )
        }

        val smoothMode = LocalSmoothMode.current
        AnimatedVisibility(
            visible = visible,
            enter = IosMotion.sheetEnter(smoothMode),
            exit = IosMotion.sheetExit(smoothMode),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(heightFraction)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = dragOffset.value }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(IosSheetShape)
                        .background(DetailSheetBackground)
                        .nestedScroll(sheetNestedScroll)
                        .then(sheetReleaseWatcher)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .then(handleDragModifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.24f))
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .then(handleDragModifier)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "视频详情",
                            color = DetailSheetText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "关闭详情",
                            tint = DetailSheetMuted,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onDismiss() }
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                    LazyColumn(modifier = Modifier.fillMaxSize().weight(1f)) {
                        item(key = "info") {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(
                                    text = video.title,
                                    color = DetailSheetText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 22.sp
                                )
                                val meta = listOfNotNull(
                                    "@${video.author}",
                                    formatPublishDate(pubdate).takeIf { pubdate > 0L },
                                    onlineText?.let { "$it 人正在看" },
                                    viewCount.takeIf { it > 0 }?.let { "${formatCount(it)} 次播放" }
                                ).joinToString(" · ")
                                if (meta.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = meta,
                                        color = DetailSheetMuted,
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (desc.isNotEmpty()) {
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        text = desc,
                                        color = DetailSheetText,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                        if (parts.size > 1) {
                            item(key = "parts_title") {
                                Text(
                                    text = "选集 · ${parts.size}P",
                                    color = DetailSheetText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            itemsIndexed(parts.take(60), key = { _, part -> part.cid }) { _, part ->
                                val active = (if (activeCid > 0L) activeCid else parts.first().cid) == part.cid
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (active) BiliFlowTokens.BiliPink.copy(alpha = 0.18f)
                                            else Color.White.copy(alpha = 0.05f)
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { onSelectPart(part) }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "P${part.page}",
                                        color = if (active) BiliFlowTokens.BiliPink else DetailSheetMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        part.part.ifEmpty { "第 ${part.page} 集" },
                                        color = DetailSheetText,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                        if (related.isNotEmpty()) {
                            item(key = "related_title") {
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.07f),
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                                Text(
                                    text = "相关推荐",
                                    color = DetailSheetText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            }
                            items(related.take(20), key = { it.id }) { item ->
                                VideoCardRow(item) { onOpenRelated(item) }
                            }
                        }
                        item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }
}
