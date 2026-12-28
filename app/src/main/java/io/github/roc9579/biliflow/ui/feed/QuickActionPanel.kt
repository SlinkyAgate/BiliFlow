package io.github.roc9579.biliflow.ui.feed

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens

/**
 * 长按画面中间 1/3 弹出的抖音式功能面板：复制 BV 号 / 复制链接 / 系统分享
 * 以及弹幕、倍速等本地快捷项；不触发任何账号写操作。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickActionPanel(
    title: String,
    bvid: String,
    danmakuEnabled: Boolean,
    speed: Float,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit,
    onToggleDanmaku: () -> Unit,
    onCycleSpeed: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun copy(text: String, label: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        onNotice("已复制$label")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BiliFlowTokens.Surface
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                text = title.ifEmpty { "视频操作" },
                color = BiliFlowTokens.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (bvid.isNotBlank()) {
                Text(
                    text = bvid,
                    color = BiliFlowTokens.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = 0.08f))

            val actions = listOf(
                ActionItem(Icons.Filled.ContentCopy, "复制 BV 号") {
                    if (bvid.isNotBlank()) copy(bvid, "BV 号") else onNotice("该视频暂无 BV 号")
                },
                ActionItem(Icons.Filled.Link, "复制链接") {
                    if (bvid.isNotBlank()) {
                        copy("https://www.bilibili.com/video/$bvid", "视频链接")
                    } else onNotice("该视频暂无链接")
                },
                ActionItem(Icons.Filled.Share, "分享") {
                    if (bvid.isNotBlank()) {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "$title https://www.bilibili.com/video/$bvid")
                        }
                        try {
                            context.startActivity(Intent.createChooser(intent, "分享视频"))
                        } catch (e: Exception) {
                            onNotice("无法打开分享面板")
                        }
                    } else onNotice("该视频暂无分享内容")
                },
                ActionItem(Icons.Filled.Subtitles, if (danmakuEnabled) "关闭弹幕" else "开启弹幕") {
                    onToggleDanmaku()
                },
                ActionItem(Icons.Filled.Speed, "倍速 ${formatSpeed(speed)}x") {
                    onCycleSpeed()
                }
            )
            actions.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            item.onClick()
                            onDismiss()
                        }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = BiliFlowTokens.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(item.label, color = BiliFlowTokens.TextPrimary, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private data class ActionItem(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit
)

private fun formatSpeed(speed: Float): String =
    "%.2f".format(speed).trimEnd('0').trimEnd('.').ifEmpty { "1" }
