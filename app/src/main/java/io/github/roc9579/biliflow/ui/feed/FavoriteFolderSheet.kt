package io.github.roc9579.biliflow.ui.feed

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.roc9579.biliflow.data.FeedRepository
import io.github.roc9579.biliflow.data.model.FavoriteFolder
import io.github.roc9579.biliflow.data.model.VideoItem
import io.github.roc9579.biliflow.data.model.computeFavoriteFolderDiff
import io.github.roc9579.biliflow.ui.components.LoadingDots
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosSheetDragHandle
import io.github.roc9579.biliflow.ui.theme.IosSheetScrim
import io.github.roc9579.biliflow.ui.theme.IosSheetShape
import kotlinx.coroutines.launch

/**
 * 长按首页收藏按钮弹出的多选收藏夹面板：
 * - 拉取当前账号创建的全部收藏夹，并回显该视频当前已所在的收藏夹（fav_state）；
 * - 支持同时勾选 / 取消勾选一个或多个文件夹，点击底部按钮一次提交到官方 `/x/v3/fav/resource/deal`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoriteFolderSheet(
    video: VideoItem,
    repository: FeedRepository,
    initialFolders: List<FavoriteFolder>? = null,
    onDismiss: () -> Unit,
    onCompleted: (favedAfter: Boolean, message: String) -> Unit,
    onError: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var folders by remember(video.id) { mutableStateOf(initialFolders.orEmpty()) }
    var initialSelectedIds by remember(video.id) {
        mutableStateOf(
            initialFolders.orEmpty().filter { it.containsVideo }.map { it.id }.toSet()
        )
    }
    var selectedIds by remember(video.id) { mutableStateOf(initialSelectedIds) }
    var loading by remember(video.id) { mutableStateOf(initialFolders == null) }
    var loadError by remember(video.id) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(video.id) { mutableIntStateOf(0) }
    var submitting by remember(video.id) { mutableStateOf(false) }

    LaunchedEffect(video.id, reloadNonce) {
        if (initialFolders != null && reloadNonce == 0) return@LaunchedEffect
        loading = true
        loadError = null
        try {
            val loaded = repository.favoriteFoldersForVideo(video)
            folders = loaded
            val contained = loaded.filter { it.containsVideo }.map { it.id }.toSet()
            initialSelectedIds = contained
            selectedIds = contained
        } catch (e: Exception) {
            loadError = e.message ?: "无法加载收藏夹列表"
        } finally {
            loading = false
        }
    }

    val diff = remember(initialSelectedIds, selectedIds, folders) {
        computeFavoriteFolderDiff(
            initialIds = initialSelectedIds,
            selectedIds = selectedIds,
            orderedFolderIds = folders.map { it.id }
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!submitting) onDismiss() },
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "选择收藏夹（可多选）",
                        color = BiliFlowTokens.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (video.title.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = video.title,
                            color = BiliFlowTokens.TextMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!loading && folders.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "已选 ${selectedIds.size} 个",
                        color = if (selectedIds.isNotEmpty()) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = Color.White.copy(alpha = 0.08f)
            )

            when {
                loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LoadingDots(dotSize = 7.dp)
                    }
                }

                loadError != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = loadError ?: "加载失败",
                            color = BiliFlowTokens.TextMuted,
                            fontSize = 13.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(BiliFlowTokens.Capsule))
                                .background(BiliFlowTokens.BiliPink.copy(alpha = 0.22f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { reloadNonce++ }
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "重新加载",
                                color = BiliFlowTokens.BiliPink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                folders.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无可用的自建收藏夹",
                            color = BiliFlowTokens.TextMuted,
                            fontSize = 13.sp
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(folders, key = { it.id }) { folder ->
                            val checked = folder.id in selectedIds
                            FavoriteFolderCheckRow(
                                folder = folder,
                                checked = checked,
                                enabled = !submitting,
                                onToggle = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedIds = if (checked) {
                                        selectedIds - folder.id
                                    } else {
                                        selectedIds + folder.id
                                    }
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    val singleSelectedTitle = if (selectedIds.size == 1) {
                        folders.firstOrNull { it.id == selectedIds.first() }?.title.orEmpty()
                    } else {
                        ""
                    }
                    val canSubmit = !submitting && (diff.hasChanges || initialSelectedIds.isNotEmpty())
                    val isActionPrimary = !submitting && diff.hasChanges
                    val buttonText = when {
                        submitting -> "保存中..."
                        !diff.hasChanges && initialSelectedIds.isEmpty() -> "请选择收藏夹"
                        !diff.hasChanges -> "完成（已在 ${selectedIds.size} 个收藏夹）"
                        selectedIds.isEmpty() -> "取消全部收藏"
                        diff.removeIds.isEmpty() && singleSelectedTitle.isNotEmpty() ->
                            "收藏到「$singleSelectedTitle」"
                        diff.removeIds.isEmpty() -> "收藏到 ${selectedIds.size} 个收藏夹"
                        else -> "保存更改（已选 ${selectedIds.size} 个）"
                    }
                    val buttonBackground = when {
                        isActionPrimary -> BiliFlowTokens.BiliPink
                        canSubmit -> Color.White.copy(alpha = 0.12f)
                        else -> Color.White.copy(alpha = 0.06f)
                    }
                    val buttonTextColor = when {
                        isActionPrimary -> Color.White
                        canSubmit -> BiliFlowTokens.TextPrimary
                        else -> BiliFlowTokens.TextMuted
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(BiliFlowTokens.Capsule))
                            .background(buttonBackground)
                            .clickable(
                                enabled = canSubmit,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!diff.hasChanges) {
                                    onDismiss()
                                    return@clickable
                                }
                                submitting = true
                                scope.launch {
                                    try {
                                        repository.updateFavoriteFolders(
                                            video = video,
                                            addFolderIds = diff.addIds,
                                            removeFolderIds = diff.removeIds
                                        )
                                        val favedAfter = selectedIds.isNotEmpty()
                                        val message = when {
                                            !favedAfter -> "已取消收藏"
                                            singleSelectedTitle.isNotEmpty() -> "已收藏到「$singleSelectedTitle」"
                                            else -> "已收藏到 ${selectedIds.size} 个收藏夹"
                                        }
                                        onCompleted(favedAfter, message)
                                        onDismiss()
                                    } catch (e: Exception) {
                                        onError(e.message ?: "收藏更新失败")
                                    } finally {
                                        submitting = false
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = buttonText,
                            color = buttonTextColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteFolderCheckRow(
    folder: FavoriteFolder,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (checked) BiliFlowTokens.BiliPink.copy(alpha = 0.16f)
                else Color.White.copy(alpha = 0.04f)
            )
            .then(
                if (checked) {
                    Modifier.border(
                        BorderStroke(1.dp, BiliFlowTokens.BiliPink.copy(alpha = 0.45f)),
                        shape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onToggle() }
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        Icon(
            imageVector = if (folder.isPrivate) Icons.Filled.Lock else Icons.Filled.Folder,
            contentDescription = null,
            tint = if (checked) BiliFlowTokens.BiliPink else BiliFlowTokens.TextMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = folder.title,
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (folder.isDefault) {
                    Text(
                        text = "默认",
                        color = BiliFlowTokens.BiliPink,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(BiliFlowTokens.BiliPink.copy(alpha = 0.18f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            val meta = buildList {
                add("${folder.mediaCount} 个内容")
                add(if (folder.isPrivate) "私密" else "公开")
                if (folder.containsVideo) add("已收藏")
            }.joinToString(" · ")
            Text(
                text = meta,
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        val checkShape = RoundedCornerShape(6.dp)
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(checkShape)
                .background(if (checked) BiliFlowTokens.BiliPink else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (checked) BiliFlowTokens.BiliPink else Color.White.copy(alpha = 0.35f),
                    shape = checkShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "已选中",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
