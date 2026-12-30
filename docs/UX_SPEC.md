# B 站第三方安卓客户端 · UX 与交互规范（UX_SPEC）

> 用途：每次让 AI（Workbuddy 等）修改播放页、手势、动效、生命周期前，**先让它读本文件**，再下具体需求。  
> 项目目标：像刷抖音一样上下滑刷 B 站视频。

---

## 1. 技术栈定稿

| 层           | 选型                                                   |
| ----------- | ---------------------------------------------------- |
| UI          | Kotlin + Jetpack Compose                             |
| 播放器         | Media3 (ExoPlayer)，不自研内核、不接火山引擎 SDK                  |
| 网络/图片/缓存/DI | Ktor 或 OkHttp / Coil / Room / Koin 或 Hilt            |
| 后端（可选）      | Rust + axum + reqwest + tokio，双模式：公开数据直连、登录态/反代走 BFF |
| 明确不用        | Flutter / RN、Rust 写 UI、多 Player 实例                   |

视觉基调：暗色深灰蓝底 + B 站粉点缀，20–28dp 圆角、胶囊底栏、磨砂层（Haze）、Material Symbols Rounded / Phosphor Duotone 图标。

---

## 2. 架构硬约束（最高优先级，违反即不验收）

1. **全屏只允许 1 个 `ExoPlayer` 实例和 1 个 `PlayerView`**，放在 `MediaSessionService` 中；Activity 通过 `MediaController` 绑定 UI。禁止在 Composable 内创建 Player、发网络请求、用局部 `remember` 存播放状态。
2. 切页**只调用 `player.setMediaItem(...)`**，不重建 Player、不新建 PlayerView、不重复 `prepare` 整个实例。
3. `playUrl` 在 ViewModel 内用 `Map<bvid_cid_qn, PlayStreams>` 缓存（key 含 bvid / cid / 清晰度），回滑同一视频不得再次请求；`prefetchPlayUrls()` 预取下一页地址。
4. 所有交互状态外置到 `FeedViewModel`，用显式状态机 `Idle / Loading / Playing / Paused / Error`；Composable 只读状态、只发事件（`onTap` / `onDoubleTap` / `onLike` / `onPageChanged`）。
5. 手势阈值与状态迁移写成**不依赖 Compose 的纯 Kotlin 类**，便于单测。
6. `VerticalPager` 设置 `beyondBoundsPageCount = 1`，并预取下一页 `playUrl`。
7. `onDestroy` 是 Player 与 MediaSession 的唯一释放点，避免解码器泄漏。

> **落地说明（v0.19.0）**：实际实现中唯一 `ExoPlayer` 由 App 级单例 `PlayerController` 持有，并与前台 `PlaybackService`（`MediaSessionService`）共用同一实例，`FeedViewModel` 通过它换源而不重建 Player；这比「Activity 通过 `MediaController` 绑定」生命周期更长，可避免旋转 / 切后台产生第二个 Player。另有 2 路无 Surface 的静音预加载播放器只负责把后续视频开头写入共享磁盘缓存，不属于全屏可见 Player。

---

## 3. 播放策略（对齐抖音同款，Android 用 Media3 实现）

目标：首帧压到 100–300ms，上下滑不白屏、不重缓冲。

| 抖音策略 | 含义                                                 | 本项目实现                                                                                                                                                   |
| ---- | -------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 预加载  | 播当前时提前下后续 3–5 条，单条约 800KB；缓冲 ≥15s 启动、<5s 停止，不抢当前带宽 | `DefaultPreloadManager` + `TargetPreloadStatusControl`：**下一条预载 5s、上一条 3s、隔两条只选轨、隔四条只 prepare**；动态流必须用 PreloadManager，不用只线性预载下一个的 `PreloadConfiguration` |
| 预渲染  | 提前解码渲染下一视频，首帧当封面                                   | 安卓侧用模糊封面 + 首帧交叉淡入逼近，不预建第二个解码器                                                                                                                           |
| 播放提前 | 手指抬起、下页将要露出时就起播，不等滑动停止 | 手指拖动跨过半页（`currentPage` 变化）即触发 `onPageChanged`，不等 `settledPage`；惯性阶段只认最终落定页，页面底图 / 占位仍以稳定页为准 |
| 异步调用 | 切页播放器操作不阻塞主线程                                      | `setMediaItem` / `prepare` 由 Player 线程处理，不在 Composable 主线程同步执行                                                                                          |
| 封面图  | 非黑首帧当封面，杜绝黑白屏                                      | B 站封面 Coil 加载 + 模糊背景层，首帧出后淡入                                                                                                                            |

**关键**：`DefaultPreloadManager` 必须与 ExoPlayer 使用**同一个 Builder** 构建，才能共享底层组件。

> **落地说明（v0.19.0）**：本项目未接入 `DefaultPreloadManager`，而是用 2 路独立无声 ExoPlayer + `SimpleCache`（LRU 256MB，按 `bvid_cid_qn` 稳定 key）把后续两条开头约 12s 写入共享磁盘缓存，主播放器换源时直接命中缓存起播；竖向滑动相邻页展示已预取的清晰封面 / 冻结帧（来源切换才用虚化占位），避免闪清晰大图。

横屏中长视频：模糊封面/当前帧铺底 + 中间完整 16:9 画面（沉浸模式开关），不硬裁切；竖屏短视频直接填满。弹幕用 Compose `Canvas` 自绘时间轴引擎，不引老旧重库。

---

## 4. 手势与交互规范（Compose 官方）

- `VerticalPager` 管上下滑；自定义 `pointerInput` 只在透明手势层判单击 / 双击 / 长按，**识别后必须调用 `PointerInputChange.consume()`**，防止与 Pager、右侧互动栏按钮抢事件。
- 双击窗口 **250ms**：命中即发 `onLike` 并**取消待执行的单击**；超时才算单击 → 切换播放/暂停并短暂显示控件。
- 右侧互动栏（头像+关注、点赞、投币、收藏、评论、分享）按钮自行消费事件，不冒泡到手势层。
- 事件表（v0.19.0 起双击中央恢复为打开评论区，与详情面板 / 画质面板互斥、不暂停播放）：
  - 单击 → 播放/暂停 + 短暂显控件
  - 双击中央 2/4 → 打开评论区（不触发单击、不暂停）；双击左 / 右 1/4 → 快退 / 快进 10s
  - 上下滑 → Pager 切页并提前起播（跨过半页即换源）
  - 右侧点击 → 对应互动动作
  - 双击 / 长按等手势结果配轻触感反馈（`HapticFeedback`）
- 快速连滑不得串页播错视频。

---

## 5. 动效规范（Material 3 官方数值）

| 场景     | 时长        | 缓动                         |
| ------ | --------- | -------------------------- |
| 元素进入   | 225–250ms | decelerate                 |
| 元素退出   | 195–200ms | accelerate                 |
| 页内状态切换 | 300ms     | standard / `FastOutSlowIn` |
| 全屏转场   | 375–500ms | emphasized                 |

- **退出比进入快**；微动效（心形、投币）可用 spring，但**单个动效不超过 400ms**，不得长时间盖住视频主体。
- 超过 400ms 会明显发黏；禁止 AI 自行拍脑袋定随机数值。

---

## 6. 参考骨架（注释含每步与恢复操作）

```kotlin
// 步骤1：显式播放状态机，UI 按状态渲染，不用一堆布尔值组合
// 恢复操作：播放失败转 Error，只换 mediaItem 重试，不重建 Player
sealed interface PlayState {
    data object Idle : PlayState
    data object Loading : PlayState
    data object Playing : PlayState
    data object Paused : PlayState
    data class Error(val msg: String) : PlayState
}

class FeedViewModel(app: Application) : AndroidViewModel(app) {
    // 步骤2：单例 Player 挂在 ViewModel，切页/切 Tab 都不重建
    // 恢复操作：onCleared 统一 release；黑屏或系统回收后重新 setMediaItem 当前页，勿新建实例
    val player = ExoPlayer.Builder(app).build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
    }

    // 步骤3：playurl 缓存，回滑不再重新请求
    private val urlCache = mutableMapOf<String, String>()
    suspend fun playUrl(bvid: String): String =
        urlCache[bvid] ?: repo.fetchPlayUrl(bvid).also { urlCache[bvid] = it }

    // 步骤4：显式状态 + 唯一事件入口，UI 只调这里
    private val _state = MutableStateFlow<PlayState>(PlayState.Idle)
    val state: StateFlow<PlayState> = _state

    fun onPageChanged(bvid: String) {
        viewModelScope.launch {
            _state.value = PlayState.Loading
            player.setMediaItem(MediaItem.fromUri(playUrl(bvid)))
            player.prepare(); player.play()
            _state.value = PlayState.Playing
        }
    }

    override fun onCleared() {
        player.release() // 唯一释放点，避免解码器泄漏
        super.onCleared()
    }
}

@Composable
fun FeedScreen(vm: FeedViewModel) {
    val pager = rememberPagerState { vm.items.size }

    // 步骤5：只发事件，不在 Composable 里创建 Player / 发请求
    LaunchedEffect(pager.currentPage) {
        vm.onPageChanged(vm.items[pager.currentPage].bvid)
    }

    Box(Modifier.fillMaxSize()) {
        // 步骤6：全屏仅一个 PlayerView，Pager 翻页只换源不换视图
        // 恢复操作：若 attach 异常，先 detach 旧父布局再重新 attach，勿 new PlayerView
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { useController = false; player = vm.player } },
            modifier = Modifier.fillMaxSize()
        )

        // 步骤7：Pager 层只放透明手势区 + 右侧互动栏 + 信息，绝不放 PlayerView
        VerticalPager(
            state = pager,
            beyondBoundsPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page -> VideoOverlay(vm.items[page], vm) }
    }
}
```

> 实际落地时以 `MediaSessionService` 托管 Player + Activity 用 `MediaController` 绑定为准，上述骨架用于说明状态归属与唯一实例原则。

---

## 7. 验收清单（逐条通过才算完成）

- [ ] 连续滑 10 条视频：内存不持续上涨，不报 `MediaCodec` 泄漏
- [ ] 回滑第 3 条：**不重新请求** `playUrl`，直接命中缓存起播
- [ ] 切 Tab 再回播放页：Player 实例不变、不重新 `prepare`
- [ ] 双击**不触发**单击暂停；快速连滑不串页播错视频
- [ ] 弱网下先出模糊封面再出首帧，不长时间白屏
- [ ] 手指抬起即切页起播，不等滑动完全停止
- [ ] 所有手势处理均调用 `consume()`，右侧按钮点击不触发播放暂停

---

## 8. 给 AI 的协作约定

- 每个步骤写清注释并控制篇幅，**恢复操作方法必须写进注释**。
- 先自查是否真的只有 1 个 Player 实例、是否还有 Composable 内建 Player / 发请求，再交付**完整文件**，不要只给 diff 片段。
- 编译或运行报错时，贴出**完整报错日志**，不要猜着改。
- 本轮只改指定文件，不「顺便美化 UI」、不重写整个 App。

---

## 9. 官方参考文档

- Media3 预加载（DefaultPreloadManager）：<https://developer.android.google.cn/blog/posts/elevating-media-playback-introducing-preloading-with-media3-part-1>
- Compose 手势（consume 规范）：<https://developer.android.com/compose/ui/gestures>
- Compose Pager：<https://developer.android.com/compose/ui/layout/pager>
- MediaSessionService 后台播放：<https://developer.android.com/media/media3/session/background-playback>
- Media3 ExoPlayer 基础：<https://developer.android.com/media/media3/exoplayer>
- Material 3 动效时长与缓动：<https://m3.material.io/styles/motion/easing-and-duration>
- 火山引擎「抖音同款短视频最佳实践」：<https://docs.volcengine.com/docs/video-on-demand/ios-player-short-video-best-practices>
