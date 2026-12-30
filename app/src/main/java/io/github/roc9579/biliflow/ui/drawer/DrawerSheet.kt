package io.github.roc9579.biliflow.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import io.github.roc9579.biliflow.data.SettingsStore
import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.remote.AccountProfile
import io.github.roc9579.biliflow.player.formatCacheSize
import io.github.roc9579.biliflow.ui.components.LocalSmoothMode
import io.github.roc9579.biliflow.ui.feed.GestureBehavior
import io.github.roc9579.biliflow.ui.feed.GestureSlot
import io.github.roc9579.biliflow.ui.feed.TapZone
import io.github.roc9579.biliflow.ui.theme.BiliFlowTokens
import io.github.roc9579.biliflow.ui.theme.IosMotion
import io.github.roc9579.biliflow.ui.theme.IosSheetDragHandle
import io.github.roc9579.biliflow.ui.theme.IosSheetScrim
import io.github.roc9579.biliflow.ui.theme.IosSheetShape

private enum class DrawerPage { Menu, Settings, Gestures, About }

/**
 * 左侧抽屉：账号卡 + 官方历史与个人内容入口 + 设置 + 关于。
 * 与抖音 / B 站侧边栏一致：点遮罩收起，抽屉内可继续进入设置与关于子页。
 * 关注流只在顶栏「关注」切换；观看记录只保留与官方同步的「历史记录」。
 */
@Composable
fun DrawerSheet(
    visible: Boolean,
    profile: AccountProfile?,
    loggedIn: Boolean,
    settings: SettingsStore,
    cleanMode: Boolean = false,
    onToggleCleanMode: (Boolean) -> Unit = {},
    onReadCacheSizeBytes: suspend () -> Long = { 0L },
    onCacheLimitChanged: (Int) -> Unit = {},
    onClearCache: suspend () -> Long = { 0L },
    onDismiss: () -> Unit,
    onOpenAccount: () -> Unit,
    onSelectCustomFeed: (CustomFeedSpec) -> Unit,
    onSettingsChanged: () -> Unit
) {
    var page by remember { mutableStateOf(DrawerPage.Menu) }
    val smoothMode = LocalSmoothMode.current
    // 抽屉开合进度：0 收起、1 完全展开；驱动左侧面板滑入与遮罩淡入
    val panelProgress = remember { Animatable(0f) }
    val showContent by remember { derivedStateOf { visible || panelProgress.value > 0.001f } }
    // 向左滑动关闭抽屉（Apple 流体手势）：1:1 跟手、两侧越界走橡胶阻力、
    // 松手按动量投射 + 释放速度决定关闭或弹簧回弹，可中途反向打断
    val dismiss by rememberUpdatedState(onDismiss)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val drawerWidthPx = with(density) { 310.dp.toPx() }
    val dismissThresholdPx = drawerWidthPx * 0.20f
    var dragRaw by remember { mutableFloatStateOf(0f) }
    var dragPx by remember { mutableFloatStateOf(0f) }
    val settleDrag = remember { Animatable(0f) }

    fun applyDrag(raw: Float) {
        dragRaw = raw
        dragPx = when {
            // 向右拖过关闭位置：橡胶阻力，越拉越沉
            raw > 0f -> IosMotion.rubberBand(raw, drawerWidthPx)
            // 向左拖过面板宽度：同样按橡胶边界衰减，不硬截断
            raw < -drawerWidthPx -> -drawerWidthPx - IosMotion.rubberBand(-raw - drawerWidthPx, drawerWidthPx)
            else -> raw
        }
    }

    fun settleBack(velocity: Float = 0f) {
        if (dragRaw == 0f && dragPx == 0f) return
        scope.launch {
            settleDrag.snapTo(dragPx)
            if (smoothMode) {
                settleDrag.animateTo(0f, IosMotion.BasicFloatTween) { dragPx = value }
            } else {
                settleDrag.animateTo(0f, IosMotion.TabSpring, initialVelocity = velocity) { dragPx = value }
            }
            dragRaw = 0f
        }
    }

    LaunchedEffect(visible) {
        val spec = if (smoothMode) IosMotion.BasicFloatTween else IosMotion.PageSpring
        // 与底层视差共用同一条弹簧曲线；收起后弹簧会继续从当前位置响应，可中途反向打断
        if (visible) {
            applyDrag(0f)
            panelProgress.animateTo(1f, spec)
        } else {
            // 保留当前拖拽位移一起滑出：拖到一半松手关闭时面板从当前位置继续向左收，
            // 不会先跳回原位再滑走；动画结束后再归零
            panelProgress.animateTo(0f, spec)
            if (!visible) {
                applyDrag(0f)
                page = DrawerPage.Menu
            }
        }
    }

    val drawerDragState = rememberDraggableState { delta ->
        applyDrag(dragRaw + delta)
    }

    // 抽屉内子页优先消费系统返回：手势页回到设置，设置/关于回到菜单，再次返回才关闭抽屉
    BackHandler(enabled = visible && page != DrawerPage.Menu) {
        page = if (page == DrawerPage.Gestures) DrawerPage.Settings else DrawerPage.Menu
    }

    if (showContent) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(3f)
        ) {
            // 遮罩：随抽屉进度与跟手拖动淡入淡出，消费点击避免穿透到播放器手势层
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val scrimFade = (1f + dragPx / drawerWidthPx).coerceIn(0f, 1f)
                        drawRect(Color.Black.copy(alpha = 0.58f * panelProgress.value * scrimFade))
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = visible
                    ) { dismiss() }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(310.dp)
                    .graphicsLayer { translationX = -(1f - panelProgress.value) * size.width + dragPx }
                    .draggable(
                        state = drawerDragState,
                        orientation = Orientation.Horizontal,
                        enabled = visible,
                        onDragStarted = {
                            scope.launch { settleDrag.stop() }
                            dragRaw = dragPx
                        },
                        onDragStopped = { velocity ->
                            // velocity > 0 为向右；向左为负，换算成「关闭方向为正」交给动量投射
                            val dismissByMomentum = IosMotion.shouldDismiss(
                                currentOffset = -dragRaw,
                                releaseVelocity = -velocity,
                                threshold = dismissThresholdPx
                            )
                            if (dismissByMomentum) {
                                dismiss()
                            } else {
                                settleBack(velocity)
                            }
                        }
                    )
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xFF281E2B),
                            1f to Color(0xFF161019)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // 菜单 / 设置 / 关于：iOS 式横向推入推出，按层级方向区分前进与返回
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        IosMotion.subPageTransform(
                            forward = targetState.ordinal > initialState.ordinal,
                            smooth = smoothMode
                        )
                    },
                    label = "drawerPage",
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) { current ->
                    when (current) {
                        DrawerPage.Menu -> Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        ) {
                            MenuPage(
                                profile = profile,
                                loggedIn = loggedIn,
                                onDismiss = onDismiss,
                                onOpenAccount = onOpenAccount,
                                onSelectCustomFeed = onSelectCustomFeed,
                                onOpenSettings = { page = DrawerPage.Settings },
                                onOpenAbout = { page = DrawerPage.About }
                            )
                        }
                        DrawerPage.Settings -> Box(modifier = Modifier.fillMaxSize()) {
                            SettingsPage(
                                settings = settings,
                                cleanMode = cleanMode,
                                onToggleCleanMode = { enabled ->
                                    onToggleCleanMode(enabled)
                                    if (enabled) onDismiss()
                                },
                                onReadCacheSizeBytes = onReadCacheSizeBytes,
                                onCacheLimitChanged = onCacheLimitChanged,
                                onClearCache = onClearCache,
                                onOpenGestures = { page = DrawerPage.Gestures },
                                onBack = { page = DrawerPage.Menu },
                                onChanged = onSettingsChanged
                            )
                        }
                        DrawerPage.Gestures -> Box(modifier = Modifier.fillMaxSize()) {
                            GesturesPage(
                                settings = settings,
                                onBack = { page = DrawerPage.Settings },
                                onChanged = onSettingsChanged
                            )
                        }
                        DrawerPage.About -> Box(modifier = Modifier.fillMaxSize()) {
                            AboutPage(onBack = { page = DrawerPage.Menu })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuPage(
    profile: AccountProfile?,
    loggedIn: Boolean,
    onDismiss: () -> Unit,
    onOpenAccount: () -> Unit,
    onSelectCustomFeed: (CustomFeedSpec) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit
) {
    // 顶部账号卡
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onOpenAccount() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(BiliFlowTokens.BiliPinkSoft),
            contentAlignment = Alignment.Center
        ) {
            if (!profile?.faceUrl.isNullOrBlank()) {
                AsyncImage(
                    model = profile.faceUrl,
                    contentDescription = "账号头像",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = profile?.name?.take(1) ?: "登",
                    color = BiliFlowTokens.BiliPink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profile?.name ?: "未登录",
                color = BiliFlowTokens.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (loggedIn) "点击管理账号 / 扫码登录" else "点击扫码或导入 Cookie 登录",
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = BiliFlowTokens.TextMuted
        )
    }

    Spacer(Modifier.height(16.dp))
    Text("内容", color = BiliFlowTokens.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(6.dp))
    DrawerItem(
        icon = Icons.Filled.History,
        title = "历史记录",
        subtitle = "官方观看历史实时同步，卡片列表（需登录）"
    ) {
        onDismiss()
        onSelectCustomFeed(CustomFeedSpec.History)
    }
    DrawerItem(
        icon = Icons.Filled.WatchLater,
        title = "稍后再看",
        subtitle = "官方稍后再看实时同步，卡片列表（需登录）"
    ) {
        onDismiss()
        onSelectCustomFeed(CustomFeedSpec.WatchLater)
    }
    DrawerItem(
        icon = Icons.Filled.Star,
        title = "收藏夹",
        subtitle = "官方全部收藏夹实时同步，卡片列表（需登录）"
    ) {
        onDismiss()
        onSelectCustomFeed(CustomFeedSpec.Favorites())
    }

    Spacer(Modifier.height(12.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
    Spacer(Modifier.height(12.dp))

    DrawerItem(icon = Icons.Filled.Settings, title = "设置", subtitle = "自动连播、清晰度与弹幕") {
        onOpenSettings()
    }
    DrawerItem(icon = Icons.Filled.Info, title = "关于", subtitle = "开源协议、隐私与非官方声明") {
        onOpenAbout()
    }
}

@Composable
private fun DrawerItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BiliFlowTokens.TextPrimary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = BiliFlowTokens.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = BiliFlowTokens.TextMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun SubPageHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = BiliFlowTokens.TextPrimary)
        }
        Text(title, color = BiliFlowTokens.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
    Spacer(Modifier.height(12.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsPage(
    settings: SettingsStore,
    cleanMode: Boolean,
    onToggleCleanMode: (Boolean) -> Unit,
    onReadCacheSizeBytes: suspend () -> Long,
    onCacheLimitChanged: (Int) -> Unit,
    onClearCache: suspend () -> Long,
    onOpenGestures: () -> Unit,
    onBack: () -> Unit,
    onChanged: () -> Unit
) {
    // 订阅设置变更版本号：普通 SharedPreferences 属性变化无法被 Compose 观察，
    // 读取 revision 后每次写入偏好都会触发本页重组，Switch / Slider 即时刷新
    @Suppress("UNUSED_VARIABLE")
    val revision = settings.revision
    val scope = rememberCoroutineScope()
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var clearingCache by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        cacheBytes = runCatching { onReadCacheSizeBytes() }.getOrDefault(0L)
    }
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        SubPageHeader("设置", onBack)

        SettingSwitchRow(
            title = "流畅模式",
            subtitle = "默认开启，关闭液态玻璃折射与复杂视差，只保留最基本动画",
            checked = settings.smoothMode
        ) {
            settings.smoothMode = it
            onChanged()
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchRow(
            title = "清爽模式",
            subtitle = "完全隐藏所有 UI（可在自定义手势中绑定开关，返回键也可退出）",
            checked = cleanMode
        ) {
            onToggleCleanMode(it)
        }
        Spacer(Modifier.height(6.dp))
        DrawerItem(
            icon = Icons.Filled.TouchApp,
            title = "自定义手势",
            subtitle = "为左 / 中 / 右区域的单击、双击与长按绑定行为"
        ) {
            onOpenGestures()
        }
        Spacer(Modifier.height(6.dp))
        SettingSwitchRow(
            title = "自动连播",
            subtitle = "当前视频播完后自动切到下一条 / 下一 P",
            checked = settings.autoPlayNext
        ) {
            settings.autoPlayNext = it
            onChanged()
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchRow(
            title = "后台播放",
            subtitle = "切到后台后继续播放（默认关闭，离开应用即暂停）",
            checked = settings.backgroundPlayEnabled
        ) {
            settings.backgroundPlayEnabled = it
            onChanged()
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchRow(
            title = "画中画小窗",
            subtitle = "离开应用时自动进入小窗继续播放（默认关闭）",
            checked = settings.pipEnabled
        ) {
            settings.pipEnabled = it
            onChanged()
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchRow(
            title = "提前预载视频",
            subtitle = "后台提前缓存后续视频开头，快速下滑更流畅",
            checked = settings.preloadEnabled
        ) {
            settings.preloadEnabled = it
            onChanged()
        }
        if (settings.preloadEnabled) {
            Spacer(Modifier.height(8.dp))
            Text(
                "预载视频数量：${settings.preloadCount} 条",
                color = BiliFlowTokens.TextPrimary,
                fontSize = 13.sp
            )
            Text(
                "数量越多快滑越少卡顿，同时会多消耗部分缓存流量（1–8 条）",
                color = BiliFlowTokens.TextMuted,
                fontSize = 10.sp
            )
            Slider(
                value = settings.preloadCount.toFloat(),
                onValueChange = {
                    val next = it.toInt().coerceIn(
                        SettingsStore.MIN_PRELOAD_COUNT,
                        SettingsStore.MAX_PRELOAD_COUNT
                    )
                    if (next != settings.preloadCount) {
                        settings.preloadCount = next
                        onChanged()
                    }
                },
                valueRange = SettingsStore.MIN_PRELOAD_COUNT.toFloat()..SettingsStore.MAX_PRELOAD_COUNT.toFloat(),
                steps = SettingsStore.MAX_PRELOAD_COUNT - SettingsStore.MIN_PRELOAD_COUNT - 1
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("媒体缓存上限", color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    "当前已用 ${formatCacheSize(cacheBytes)} · 依托系统页缓存加速，最大 10GB",
                    color = BiliFlowTokens.TextMuted,
                    fontSize = 10.sp
                )
            }
            Text(
                text = if (clearingCache) "清理中…" else "清理缓存",
                color = BiliFlowTokens.BiliPink,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(BiliFlowTokens.BiliPink.copy(alpha = 0.16f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = !clearingCache
                    ) {
                        clearingCache = true
                        scope.launch {
                            cacheBytes = runCatching { onClearCache() }.getOrDefault(0L)
                            clearingCache = false
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                256 to "256 MB",
                512 to "512 MB",
                1024 to "1 GB",
                2048 to "2 GB",
                5120 to "5 GB",
                SettingsStore.MAX_CACHE_MB to "10 GB"
            ).forEach { (mb, label) ->
                SettingChip(label, settings.mediaCacheMaxMb == mb) {
                    settings.mediaCacheMaxMb = mb
                    onCacheLimitChanged(mb)
                    onChanged()
                    scope.launch {
                        kotlinx.coroutines.delay(150L)
                        cacheBytes = runCatching { onReadCacheSizeBytes() }.getOrDefault(cacheBytes)
                    }
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))
        Text("默认清晰度", color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(
            "「最高画质」优先选用平台本次实际下发的最高可用清晰度",
            color = BiliFlowTokens.TextMuted,
            fontSize = 10.sp
        )
        Spacer(Modifier.height(8.dp))
        val qualityChoices = listOf(
            0 to "自动",
            SettingsStore.QUALITY_HIGHEST to "最高画质",
            80 to "1080P",
            64 to "720P",
            32 to "480P",
            16 to "360P"
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            qualityChoices.forEach { (qn, label) ->
                val selected = settings.defaultQuality == qn
                Text(
                    text = label,
                    color = if (selected) BiliFlowTokens.TextPrimary else BiliFlowTokens.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) BiliFlowTokens.BiliPink.copy(alpha = 0.30f)
                            else Color.White.copy(alpha = 0.06f)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            settings.defaultQuality = qn
                            onChanged()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))
        SettingSwitchRow(
            title = "显示弹幕",
            subtitle = "在画面上方黑边显示 4 行公开弹幕",
            checked = settings.danmakuEnabled
        ) {
            settings.danmakuEnabled = it
            onChanged()
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "弹幕行数：${settings.danmakuLines} 行",
            color = BiliFlowTokens.TextPrimary,
            fontSize = 13.sp
        )
        Slider(
            value = settings.danmakuLines.toFloat(),
            onValueChange = {
                settings.danmakuLines = it.toInt()
                onChanged()
            },
            valueRange = 2f..6f,
            steps = 3
        )
        Text(
            "弹幕不透明度：${"%.0f".format(settings.danmakuOpacity * 100)}%",
            color = BiliFlowTokens.TextPrimary,
            fontSize = 13.sp
        )
        Slider(
            value = settings.danmakuOpacity,
            onValueChange = {
                settings.danmakuOpacity = it
                onChanged()
            },
            valueRange = 0.4f..1f
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))
        Text("默认启动来源", color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("下次打开应用时进入的刷流来源", color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("RECOMMEND" to "推荐", "TRENDING" to "热门", "FOLLOWING" to "关注").forEach { (value, label) ->
                SettingChip(label, settings.defaultSource == value) { settings.defaultSource = value; onChanged() }
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingSwitchRow(
            title = "记忆播放",
            subtitle = "记住视频观看进度并在下次或回滑时继续播放（关闭后每次从头播放）",
            checked = settings.rememberProgress
        ) {
            settings.rememberProgress = it
            onChanged()
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchRow(
            title = "记住倍速",
            subtitle = "下次启动恢复上次使用的播放倍速",
            checked = settings.rememberSpeed
        ) {
            settings.rememberSpeed = it
            onChanged()
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchRow(
            title = "仅 WiFi 预加载",
            subtitle = "移动网络下不提前解析下一条播放地址",
            checked = settings.wifiOnlyPreload
        ) {
            settings.wifiOnlyPreload = it
            onChanged()
        }

        Spacer(Modifier.height(14.dp))
        Text("定时关闭", color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("到点后自动暂停播放", color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "关闭", 15 to "15分钟", 30 to "30分钟", 60 to "60分钟").forEach { (value, label) ->
                SettingChip(label, settings.sleepTimerMinutes == value) {
                    settings.sleepTimerMinutes = value
                    onChanged()
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("弹幕屏蔽", color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("屏蔽等级按弹幕类型 / 颜色过滤，屏蔽词支持逗号分隔", color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "不屏蔽", 1 to "屏蔽固定", 2 to "屏蔽彩色").forEach { (value, label) ->
                SettingChip(label, settings.danmakuBlockLevel == value) {
                    settings.danmakuBlockLevel = value
                    onChanged()
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = settings.danmakuBlockWords,
            onValueChange = { settings.danmakuBlockWords = it; onChanged() },
            placeholder = { Text("屏蔽词，用逗号分隔", color = BiliFlowTokens.TextMuted, fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedTextColor = BiliFlowTokens.TextPrimary,
                unfocusedTextColor = BiliFlowTokens.TextPrimary
            )
        )

        Spacer(Modifier.height(12.dp))
        Text(
            "偏好设置仅保存在本机，不包含账号凭据。",
            color = BiliFlowTokens.TextMuted,
            fontSize = 10.sp
        )
    }
}

/** 设置页通用小胶囊：用于默认来源 / 定时关闭 / 弹幕屏蔽等级等离散选项。 */
@Composable
private fun SettingChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) BiliFlowTokens.TextPrimary else BiliFlowTokens.TextMuted,
        fontSize = 11.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) BiliFlowTokens.BiliPink.copy(alpha = 0.30f)
                else Color.White.copy(alpha = 0.06f)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = BiliFlowTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = BiliFlowTokens.TextMuted, fontSize = 10.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GesturesPage(
    settings: SettingsStore,
    onBack: () -> Unit,
    onChanged: () -> Unit
) {
    @Suppress("UNUSED_VARIABLE")
    val revision = settings.revision
    var editingSlot by remember { mutableStateOf<GestureSlot?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = BiliFlowTokens.TextPrimary)
            }
            Text(
                text = "自定义手势",
                color = BiliFlowTokens.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "恢复默认",
                color = BiliFlowTokens.BiliPink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        settings.resetGestures()
                        onChanged()
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        Spacer(Modifier.height(10.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                text = "可按屏幕左 / 中 / 右区域分别自定义单击、双击与长按行为；将任意手势绑定为「开关清爽模式」即可随时一键隐藏或恢复全部 UI。",
                color = BiliFlowTokens.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(12.dp))
            TapZone.entries.forEach { zone ->
                val slots = GestureSlot.entries.filter { it.zone == zone }
                Text(
                    text = "${zone.label}区域",
                    color = BiliFlowTokens.BiliPink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    slots.forEachIndexed { idx, slot ->
                        val current = settings.gestureBehavior(slot)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { editingSlot = slot }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = slot.kindLabel,
                                color = BiliFlowTokens.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = current.label,
                                color = if (current == GestureBehavior.NONE) BiliFlowTokens.TextMuted else BiliFlowTokens.BiliPink,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = BiliFlowTokens.TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (idx < slots.lastIndex) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    editingSlot?.let { slot ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val options = remember(slot) { GestureBehavior.optionsFor(slot) }
        val selected = settings.gestureBehavior(slot)
        ModalBottomSheet(
            onDismissRequest = { editingSlot = null },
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
                    text = "设置「${slot.label}」行为",
                    color = BiliFlowTokens.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(options, key = { it.name }) { behavior ->
                        val isSelected = behavior == selected
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) BiliFlowTokens.BiliPink.copy(alpha = 0.18f)
                                    else Color.White.copy(alpha = 0.04f)
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    settings.setGestureBehavior(slot, behavior)
                                    onChanged()
                                    editingSlot = null
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp)
                        ) {
                            Text(
                                text = behavior.label,
                                color = if (isSelected) BiliFlowTokens.BiliPink else BiliFlowTokens.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "已选中",
                                    tint = BiliFlowTokens.BiliPink,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutPage(onBack: () -> Unit) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        SubPageHeader("关于 BiliFlow", onBack)
        Text("版本 0.19.0 · 开源协议 GPL-3.0", color = BiliFlowTokens.TextPrimary, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        AboutBlock(
            "非官方声明",
            "BiliFlow 是独立的非官方项目，与哔哩哔哩及其运营方无任何关联、授权或背书；不使用官方 Logo 与品牌视觉素材，内容版权归对应权利方所有。"
        )
        AboutBlock(
            "内容与隐私",
            "内容按 Web 端公开接口的返回顺序消费，不自建推荐算法、不做签名逆向或风控绕过。登录凭据仅由用户主动授权后经 Android Keystore 加密保存在本机，不上传、不写入日志。"
        )
        AboutBlock(
            "使用提示",
            "第三方客户端可能涉及平台条款与账号风险，请自行评估后使用。GitHub：roc9579/BiliFlow。"
        )
    }
}

@Composable
private fun AboutBlock(title: String, body: String) {
    Column(modifier = Modifier.padding(bottom = 14.dp)) {
        Text(title, color = BiliFlowTokens.BiliPink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(body, color = BiliFlowTokens.TextMuted, fontSize = 11.sp, lineHeight = 18.sp)
    }
}
