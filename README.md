# BiliFlow

Android 第三方哔哩哔哩客户端，像刷抖音一样刷B站。

*用 kotlin + jetpack compose 编写*

## 项目简介

B 站默认的观看流程是「在首页挑一个视频 → 进入播放页 → 看完返回再挑」。BiliFlow 把这套「先选后看」的流程改造成「打开就播、上下滑动切换下一条」的沉浸式短视频流：沿用官方 Web 端接口返回的推荐 / 关注 / 热门顺序，不自建推荐算法、不排序、不加权；交互上参考抖音的整页滑动、双击 / 长按手势与贴合式评论面板，视觉上采用暖粉调深色底与液体玻璃控件。

当前版本：**v0.19.0（M20，双击中央改回打开评论区、按 UX_SPEC 与 Apple 流体规范补全交互细节、GitHub Secrets 正式签名发版）**。本轮按项目 `docs/UX_SPEC.md` 与 Apple 流体界面规范逐项核对后做了聚焦修正：双击画面中央 2/4 恢复为打开评论区（不触发单击暂停、不暂停播放，与详情面板 / 画质面板互斥），双击窗口对齐规范 250ms；播放提前到「手指拖动跨过半页」即切换 `onPageChanged` 起播，不等 `settledPage`，惯性阶段只认最终落定页避免 fling 经过中间页误加载，页面底图与占位仍以稳定页为准不跳变；侧边栏抽屉改为 1:1 跟手 + 两侧橡胶边界 + 动量投射 / 释放速度判定关闭，拖到一半松手从当前位置连续滑出；双击 / 快进快退 / 长按补轻触感反馈，辅助信息字号提到 11sp；`playUrl` 不再吞掉协程取消。发布工作流改从仓库 Secrets 读取正式签名密钥（未配置时回退一次性 CI 密钥）。v0.18.0 的唯一 Player / ViewModel 归属、常驻 PlayerView 与官方抽屉过渡全部保留。

> **非官方声明**：BiliFlow 是独立的非官方项目，与哔哩哔哩及其运营方无任何关联、授权或背书，不使用官方 Logo 与品牌视觉素材。内容版权归对应权利方所有，使用者需自行评估并承担第三方客户端的平台条款与账号风险。

---

## 核心特色功能

### 1. 沉浸式刷流与手势

- **三源整页水平切换**：顶栏「推荐 / 关注 / 热门」采用等宽标签 + 收窄的透亮玻璃胶囊（与其他圆形按钮同一套材质，不用发白高亮），单一 `pillLeft` 弹簧驱动位移（全部标签统一加粗，避免选中态重测量导致胶囊错位）。切换瞬间抓取当前 `TextureView` 的半分辨率视频帧作为旧页冻结底图（与旧页最后一帧连续，不走网络封面、不黑屏、不闪清晰大图；抓帧若为全黑位图会判定失败并回退到已预取的虚化封面），新页先就位屏外再与胶囊在同一帧以 `TabSpring` 整页滑入，旧帧做反向视差与渐暗退场并在动画稳定后再撤下；首帧占位以 `onRenderedFirstFrame` 真实渲染回调为准，新页地址解析 / 新 TextureView 未出画面期间始终有占位垫底；后台空闲预取另外两个来源首屏与封面（按 `Size.ORIGINAL` 预取，与占位同一内存缓存 key），首次点其它标签也能立即出画面，已访问来源有内存缓存。每个来源记住上次停留的页索引，视频记住播放地址 / 画质 / 精确进度，切回来源时回到原视频原位置续播（`m17` 验证：推荐 00:50 → 热门 00:31 → 推荐 00:53 同一视频；热门再回 00:34）。
- **上下滑切页与秒播**：`VerticalPager` 承载每页视频与每页 UI（右侧互动栏、左下文案与胶囊、进度条、弹幕区、画质面板随页面一起滑走），顶栏与系统级覆盖层留在屏幕层。后面两条视频的播放地址提前解析，并由 2 路独立无声预加载播放器池把开头约 12s 真正写入共享磁盘媒体缓存（LRU 256MB，按 `bvid_cid_qn` 稳定 key 存储，不受官方 URL 时效签名变化影响），滑到任意一条时主播放器直接命中缓存快速起播；`VerticalPager` 预组合前后相邻页，封面按与占位一致的 `Size.ORIGINAL` 预取到内存，手指拖动过程中滑入的那一页直接显示冻结帧或已就绪封面，不再是一整页黑底；**播放提前**：手指拖动跨过半页（`currentPage` 变化）即触发 `onPageChanged` 换源起播，不等 `settledPage`，惯性阶段只认最终落定页，页面底图与占位仍以稳定页为准，拖动过程画面连续不跳变；播放中实时记录每条视频的精确进度与离开时的画面帧，滑回上一条时先用该帧占位并从原进度续播，不重新请求、不重新缓冲（`m21_mid_*`、`m23_mid_*`、`m28_sw_*`、`m29_back_*` 验证）。
- **播放归属与手势状态机**（`ui/feed/FeedViewModel.kt`、`GestureStateMachine.kt`、`PlayerGestures.kt`）：Activity 作用域共享 ViewModel 持有全屏唯一 `ExoPlayer` 与 `PlayState` 显式状态机，Composable 只读状态、只发事件；`playUrl` 以 `Map<bvid_cid_qn, PlayStreams>` 缓存在 ViewModel 内并预取下一页，回滑与切 Tab 直接命中缓存、只换 `mediaItem` / `MediaSource` 不重建 Player 或 `PlayerView`（另有 2 路无 Surface 的静音预加载播放器仅用于把开头写入共享磁盘缓存）。全屏唯一 `PlayerView` 常驻在 `VerticalPager` 之外的共享层，竖向拖动时随页跟手位移并淡出、由相邻页封面 / 冻结帧接管。手势阈值与状态迁移为纯 Kotlin 类（带单元测试，双击窗口 250ms）：单击暂停只在双击窗口超时后输出，双击左 / 右 1/4 快退 / 快进、**双击中央 2/4 打开评论区且绝不触发暂停**（与详情面板、画质面板互斥）；拖动 / 捏合 / 长按一律取消待判定点击；双指捏合缩放；长按左 / 右 1/3 临时倍速并下滑锁定，长按中间 1/3 弹出「更多」网格面板；双击 / 快进快退 / 长按配轻触感反馈。
- **侧边栏手势**：从左侧滑出，支持点击遮罩、系统返回与**向左拖动面板关闭回到视频页**（1:1 跟手、向右越界与拖过面板宽度都走橡胶阻力、松手按动量投射与释放速度判定关闭或弹簧回弹，拖到一半松手关闭时从当前位置连续滑出，不跳回原位），抽屉内设置 / 关于子页由 `AnimatedContent` 弹簧推入推出。

### 2. 官方数据、账号与个人内容

- **只消费公开接口**：`BiliFeedRepository` 走 B 站 Web 端公开路径，统一处理 UA / Referer / Origin / Cookie、WBI 签名（`WbiSigner`）与设备指纹（`BuvidProvider`）；接口不可用或风控拦截时自动降级到内置 MDN CC0 示例视频（`SampleFeedRepository`），保证交互链路可用。
- **登录**：扫码登录（官方二维码 URL 由 ZXing 本地编码）或 Cookie 导入（先校验有效性，再加密落盘）；凭据用 Android Keystore AES-256/GCM 加密，仅保存在本机、不上传、不写日志，支持一键退出。已登录状态定期用 `nav` 校验，过期清除凭据并引导重新登录。账号面板直接沿用抽屉已读取的资料，网络抖动时保留上次已知账号，**不会闪出原始扫码登录页**；只有主动点「切换账号 / 重新登录」或「退出登录」才进入登录流程。
- **历史 / 稍后再看 / 收藏夹有序卡片页**（`ui/library/LibraryScreen.kt`）：三者每次进入都直接请求官方接口、不写入本地缓存，严格按官方返回顺序以与搜索结果一致的视频卡片（封面 + 时长 + 标题 + UP 主 + 点赞 / 评论）纵向排列，触底自动续拉下一页并可手动刷新；历史记录按官方 `cursor` 的 `max / view_at / business` 三元组分页并解析嵌套 `history` 字段；历史与收藏夹接口本身不返回点赞 / 评论数，卡片会按 `bvid` 以 2 路并发从公开 `view` 接口补齐并在内存缓存，避免显示误导性的 0。点击任意卡片把整份有序列表带入沉浸式视频流并定位到被点条目；返回层级为视频流 → 入口卡片页（历史 / 稍后再看 / 收藏夹）→ 侧边栏菜单（与设置 / 关于一致，从哪里来就回哪里去），再返回才回到主刷流并恢复原来源与原视频进度；播放进度每 10s 上报官方历史，本机 `watch_progress` 仅用于同一 BV 的跨会话续播。
- **「从哪里来就回哪里去」**：`FeedScreen` 用导航栈保存每次进入临时刷流前的来源、列表、已加载页数与滚动位置。从推荐 / 关注 / 热门进入历史、稍后再看、收藏夹、搜索结果、UP 主投稿或相关推荐后，返回按栈逐层恢复现场，不再一律闪回首页推荐流或重新请求。

### 3. 互动与评论

- **文案区与视频详情面板**：左下依次展示作者、标题、`发布时间 · xx 人正在看`（`/x/player/online/total` 实时在线人数，每 30 秒刷新）、默认折叠 2 行的详细简介与「展开」、BGM 与弹幕 / 画质胶囊；简介为 `-` 等纯占位符时自动隐藏。点标题 / 简介 /「展开」/「选集」唤出 `VideoDetailSheet`（与评论区同款 `IosMotion.SheetSpring` 与下拉关闭手势）：视频被平滑挤到上方，弹幕与画质胶囊、右侧栏、顶栏、进度条同步淡出；面板内按 B 站习惯展示完整标题、发布时间、实时在看人数、播放量、详细简介、分 P 选集（直接切 cid）与官方相关推荐（点击把整组推荐接入刷流）。简介、发布时间、播放量与分 P 由官方 `/x/web-interface/view` 一次补全，相关推荐按需加载。
- **右侧栏互动与官方图标**：点赞（B 站朝上大拇指，实心 / 线性两态）、评论、倍速与作者头像；单击点赞即点赞 / 取消，长按点赞约 0.7s 进入一键三连蓄力动画（点赞 / 投币 / 收藏依次点亮 + 圆环进度），走满提交官方三连并提示「已一键三连」；投币（圆形「币」字硬币）、收藏（五角星）、不喜欢（朝下大拇指）均采用与 B 站一致的图标语义。登录态下从 `archive/has/like`、`archive/coined` 与默认收藏夹回读真实状态，写操作乐观更新、失败回滚，评论数 / 点赞数由 `/x/web-interface/view` 的 `stat` 实时回填。
- **「更多」网格面板**：长按中间 1/3 呼出，精简为 3×3 共 9 项：投币、收藏、稍后再看、分享、复制 BV、复制链接、发弹幕、不喜欢、换一批；点赞与一键三连归右侧栏，关闭弹幕与倍速保留在左下胶囊 / 右侧栏，视频详情与相关推荐归底部视频详情面板，不再重复。发弹幕走独立输入弹层，关闭即回到播放页；写操作均走 Web 端公开接口并携带本机 csrf。作为半屏轻操作面板，弹出时视频继续播放、不暂停。
- **贴合式评论面板**：高度按视频宽高比在 52%–70% 自适应，顶边与视频底边贴合；「最热 / 最新」切换、主楼与楼中楼分页、精确回复、长按复制、删除自己的评论、表情面板与底部固定输入条齐备。列表滚到顶后可下拉关闭，跟手、越界橡胶阻尼、按动量投射；嵌套滚动只消费手指输入，快速上滑后惯性下滑到顶不会再误把面板推出屏幕。评论区展开时视频不暂停（与抖音一致）。

### 4. 播放质量、弹幕与视觉彩蛋

- **画质与预加载**：左下「画质」胶囊贴入口正上方弹出档位面板，档位只来自本次 `playurl` 的 `support_formats`，不做会员 / 付费清晰度破解；播放地址解析失败自动重试，错误态可点击重试；设置页可开关预加载与「仅 Wi-Fi 预加载」，预加载内容写入应用私有 `cache/media_cache`（LRU 上限 256MB，不占用用户可见存储）；手动切档后该视频的清晰度也会记入播放会话。`MediaSessionService` 暴露全局播放器，支持系统媒体按键。
- **弹幕**：只读 Web 播放器公开弹幕 XML（deflate），Compose Canvas 轨道引擎按进度驱动 4 行弹幕，固定显示在视频上方黑边内而不压住画面；支持开关、行数 / 不透明度、固定弹幕与彩色弹幕屏蔽等级、屏蔽词，登录态下可在「更多」面板「发弹幕」独立输入弹层发送；背景音乐曲名从 `tag_type = "bgm"` 标签提取显示。
- **倍速彩虹猫进度条**：非 1 倍速且未拖动时，细进度条已播放段绘制经典 Nyan Cat 6 色阶梯像素彩虹尾迹与白色像素「+」星星，向左流动；进度头部是 6 帧 34×21 原版精灵逐帧播放的彩虹猫（最近邻采样、10fps），尺寸与细轨道保持协调，拖动时暂回普通浅粉条。
- **液体玻璃与浅粉配色**：暖粉调深色底（`0xFF17121A` 背景、`0xFF231C27` 表面、`0xFF2E2533` 抬高面）+ 唯一强调色浅粉 `0xFFFB7299`；`LiquidGlassSurface` 提供透明玻璃、AGSL 折射边缘与柔和浅粉 rim 高光，顶栏来源胶囊与其他圆形按钮共用同一透亮材质并收窄。视频区域采用抖音式纯黑留边（letterbox），按真实宽高比居中 fit。

### 5. 播放状态与导航层级

- **后台播放默认关闭**：切到后台立即暂停（设置页可主动开启「后台播放」）；进入抽屉 / 设置 / 关于、搜索、历史 / 稍后再看 / 收藏夹卡片页、账号面板、发弹幕输入弹层或作者页等任何遮挡视频的大页面时自动暂停并保持暂停，返回后由用户主动点击播放；长按中间的「更多」功能面板与展开文案区不暂停。
- **画中画**：默认关闭，仅当用户在设置中开启后离开应用才以 16:9 小窗继续播放；进入小窗时收起全部覆盖层。
- **返回层级与官方过渡**：画质面板 → 评论面板 → 搜索页 / 个人内容卡片页 → 抽屉子页（先回菜单）→ 抽屉 → 临时刷流栈，只有回到主刷流页才退出应用；从搜索结果点作者保留搜索页在底层，关闭作者面板回到原搜索结果；从卡片页点视频进刷流后返回先回到入口卡片页（历史 / 稍后再看 / 收藏夹），卡片页再返回时抽屉先在下方展开、卡片页保持不透明向右滑出露出抽屉，抽屉再关闭才回主刷流并按栈还原进入前的来源与位置。推入 / 退出均以不透明整页弹簧滑动（不先淡出成空屏），底层刷流视差在交接时按抽屉姿态连续过渡，配合遮挡期真实帧冻结，不会重载、黑屏或出现纯色空屏。
- **搜索**：热搜榜、联想词、视频 / UP 主分类结果与排序 / 时长 / 分区筛选；搜索历史去重且**固定上限 8 条**，逐条删除改为「×」图标，支持一键清空。

---

## 安装

### 方式一：下载在线构建产物（推荐）

本项目使用 **GitHub Actions 在线编译发版**：推送 `v*` 标签或在 Actions 页面手动触发 `Build and Release APK` 工作流，CI 会使用 runner 预装 Android SDK（`sdkmanager` 安装 platform / build-tools 36）、JDK 17、读取仓库 Secrets 中的正式签名密钥、执行 `assembleRelease` 与单元测试，并把签名后的 `BiliFlow-v<version>.apk` 发布到 [GitHub Releases](https://github.com/roc9579/BiliFlow/releases)。Releases 当前已发布：[v0.19.0](https://github.com/roc9579/BiliFlow/releases/tag/v0.19.0)（`BiliFlow-v0.19.0.apk`，20,325,152 字节，由仓库 Secrets 正式密钥签名，versionCode 21）；此前版本：[v0.13.0](https://github.com/roc9579/BiliFlow/releases/tag/v0.13.0)。下载 APK 到 Android 8.0+ 设备直接安装即可。

#### 发布签名密钥（GitHub Secrets）

签名密钥不入库。在仓库 **Settings → Secrets and variables → Actions → New repository secret** 添加以下 4 个机密后，工作流会优先使用你的正式密钥签名（后续版本可覆盖安装、签名保持一致）；**未配置 `BILIFLOW_KEYSTORE_BASE64` 时自动回退为一次性 CI 密钥**（仅保证产物可安装，不代表官方发布身份）：

| Secret 名称 | 填写内容 |
| --- | --- |
| `BILIFLOW_KEYSTORE_BASE64` | 签名 keystore 文件（`.jks`）的 Base64 单行文本 |
| `BILIFLOW_KEYSTORE_PASSWORD` | keystore 密码（`storepass`） |
| `BILIFLOW_KEY_ALIAS` | 密钥别名（如 `biliflow`） |
| `BILIFLOW_KEY_PASSWORD` | 密钥密码（`keypass`，一般与 keystore 密码相同） |

本地生成 keystore 并导出 Base64（在仓库外目录执行，切勿把 `.jks` 提交进 Git）：

```bash
keytool -genkeypair -v -keystore biliflow-release.jks -alias biliflow \
  -keyalg RSA -keysize 2048 -validity 10000
# Windows PowerShell：导出单行 Base64 到剪贴板，粘贴为 BILIFLOW_KEYSTORE_BASE64
[Convert]::ToBase64String([IO.File]::ReadAllBytes("biliflow-release.jks")) | Set-Clipboard
# macOS / Linux：base64 -w0 biliflow-release.jks（macOS 用 base64 -i biliflow-release.jks）
```

请自行妥善备份该 keystore 与密码；丢失后新版本将无法覆盖安装旧版本。

### 方式二：本地构建

#### 环境要求

- JDK 17
- Android SDK Platform 36（`compileSdk = 36`，`minSdk = 26`，`targetSdk = 36`）
- Android Studio 或命令行 Gradle（项目自带 Gradle Wrapper）

在 `local.properties` 中配置本机 SDK 路径（该文件已被 Git 忽略，不会上传）：

```properties
sdk.dir=/path/to/Android/Sdk
```

### 构建与安装

```bash
# 调试包
./gradlew assembleDebug

# 本地单元测试（Cookie 解析、WBI 签名等纯逻辑）
./gradlew testDebugUnitTest

# 安装到已连接的设备
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Windows 下可用 `.\gradlew.bat assembleDebug testDebugUnitTest --offline`（依赖已缓存时可离线构建）。

产物为 `app/build/outputs/apk/debug/app-debug.apk`（调试签名）或 `app/build/outputs/apk/release/app-release.apk`（设置 `BILIFLOW_KEYSTORE_PATH` 等环境变量时签名，与 CI 一致）。仓库**只公开源码与 CI 配置，不随附预编译 APK**；`app/src/main/res/raw/` 内置两段 MDN CC0 公共示例视频，用于真实接口不可用时的离线兜底。首次启动免登录即可刷推荐 / 热门、看评论与弹幕；扫码登录或导入 Cookie 后解锁关注流、完整互动与个人内容。

---

## 技术栈

| 层次    | 选型                                                                                                                               |
| ----- | -------------------------------------------------------------------------------------------------------------------------------- |
| 语言与构建 | Kotlin 2.x、Gradle Kotlin DSL、KSP、Android Gradle Plugin                                                                           |
| UI    | Jetpack Compose（Compose BOM 2025.12.01）、Material 3、Material Icons Extended、`VerticalPager`、Canvas 自定义绘制、AGSL `RenderEffect` 玻璃折射 |
| 播放    | Media3 ExoPlayer 1.11.1（共享单例 `PlayerController` + Activity 作用域 `FeedViewModel` 唯一归属）、`MediaSessionService`、DASH 音画合并、全屏唯一常驻 `PlayerView`、2 路无 Surface 缓存预加载 |
| 网络    | OkHttp 4.12.0、org.json；WBI 签名、buvid 设备指纹、统一请求头与业务错误码翻译                                                                           |
| 图片    | Coil 3.1.0（封面、头像、作者头像）                                                                                                           |
| 依赖注入  | Koin 4.1.1（`di/AppModule.kt`）                                                                                                    |
| 本地存储  | SharedPreferences（偏好 / 搜索历史 / 续播进度）、Android Keystore AES-256/GCM（凭据加密）、Room 2.8.5                                                |
| 其他    | ZXing Core 3.5.3（仅本地二维码编码）、Lottie Compose 6.6.10、Haze 1.6.4、JUnit 4                                                              |

### 代码结构

```
app/src/main/java/io/github/roc9579/biliflow/
├── MainActivity.kt              # 入口、PiP、后台播放暂停
├── BiliFlowApplication.kt       # Koin 初始化
├── di/AppModule.kt              # 单例装配
├── data/
│   ├── FeedRepository.kt        # 分页仓储接口
│   ├── BiliFeedRepository.kt    # 官方 Web 公开接口实现
│   ├── SampleFeedRepository.kt  # 离线示例兜底
│   ├── SettingsStore.kt         # 本地偏好与搜索历史
│   ├── model/                   # VideoItem / CommentPage / CustomFeedSpec 等
│   └── remote/                  # BiliApiClient / BiliEndpoints / WbiSigner / BuvidProvider /
│                                # CredentialStore / AccountSession / QrLoginClient / DanmakuXmlParser
├── player/                      # PlayerController / PlaybackState / PlaybackService / VideoPlayer
└── ui/
    ├── feed/                    # FeedScreen / FeedViewModel / GestureStateMachine / CommentSheet / PlayerGestures / QuickActionPanel / SendDanmakuSheet / VideoDetailSheet
    ├── drawer/                  # DrawerSheet（菜单 / 设置 / 关于）
    ├── search/                  # SearchScreen（热搜 / 联想 / 分类结果）
    ├── library/                 # LibraryScreen（历史 / 稍后再看 / 收藏夹有序卡片页）
    ├── account/                 # AccountSheet / AuthorSheet / QrCodeImage
    ├── components/              # VideoProgressBar / LiquidGlass / DanmakuLayer / PlayerFeedback /
    │                            # VideoCardRow / AppIcons
    └── theme/                   # DesignTokens / IosMotion / Theme
.github/workflows/release.yml    # GitHub Actions 在线编译、签名与发布 Releases
```

分层约定：UI 只依赖 `FeedRepository` 抽象与 `PlayerController`；所有认证、签名与请求头细节集中在 `data/remote/`；动效曲线统一在 `IosMotion`（弹簧物理 + iOS 缓动），配色统一在 `BiliFlowTokens`。

---

## 开发流程

1. **需求与方案**：先记录到 `docs/需求方案.md`（按里程碑展开需求复述、交互设计、接口路线、风险与验证记录）。
2. **实现**：按「数据层 → 播放器 → UI → 动效 / 视觉」分层改动，优先复用 `FeedRepository` 与 `IosMotion` / `BiliFlowTokens` 的既有约定；新增公开接口需登记在 `BiliEndpoints.kt`，新增偏好需登记在 `SettingsStore.kt`。
3. **验证**：
   - `./gradlew assembleDebug testDebugUnitTest --offline` 确认编译与单测通过；
   - `adb install -r` 安装到真机，用 `adb exec-out screencap -p`、`uiautomator dump`、`logcat` 验证页面、控件坐标与异常；
   - 检查 `logcat` 无 `FATAL EXCEPTION`，多页面与网络降级场景均可用。
4. **版本与文档**：更新 `app/build.gradle.kts` 的 `versionCode` / `versionName` 与「关于」页版本文本，同步 README、`docs/需求方案.md` 与 `.workbuddy/memory/` 项目日志，如实记录验证范围与局限。
5. **提交**：主分支 `main`，中文提交信息；本机 `.githooks/pre-commit` 会在提交前拦截疑似 Cookie / 密钥内容（通过 `git config core.hooksPath .githooks` 启用）。仓库只保存公开代码与文档，不保存账号凭据、Cookie、本地配置或签名密钥；提交身份使用 GitHub noreply 邮箱。
6. **在线发版**：`.github/workflows/release.yml` 在推送 `v*` 标签或手动触发时执行：安装 Android SDK 36 → 从仓库 Secrets 解码正式签名密钥（`BILIFLOW_KEYSTORE_BASE64` 等 4 项，未配置时回退一次性 CI 密钥；密钥经环境变量注入 `app/build.gradle.kts` 的 `signingConfigs`，不入库）→ `./gradlew assembleRelease testDebugUnitTest` → 将 `BiliFlow-v<version>.apk` 与自动生成的更新说明发布到 GitHub Releases（需仓库开启 Actions 写权限）。

### 版本线

`0.3.0-m3`（M4 功能扩展）→ `0.4.0`（M5 互动与视频详情）→ `0.5.0`（M6 内容广度与连续播放）→ `0.6.0`（M7 个性化与打磨）→ `0.7.0`（M8 页面转场与抖音式评论）→ `0.7.1`（M8.1 Apple 流体弹簧物理）→ `0.8.0`（M9 播放页交互与视觉打磨）→ `0.9.0`（M10 评论贴合、图标重绘与接口修正）→ `0.10.0`（M11 整页滑动、移除发现、彩虹猫、浅粉配色）→ `0.11.0`（M12 经典 Nyan Cat 精灵、收窄胶囊、加载时机）→ `0.12.0`（M13 交互一致性、实时同步与返回逻辑）→ `0.13.0`（M14 个人内容卡片列表、切换去大图卡顿、透亮胶囊与 GitHub Actions 在线发版）→ `0.14.0`（M15 抓帧冻结底图的丝滑切换、首屏预取、计数补全与列表去重）→ `0.15.0`（M16 共享媒体缓存预加载、播放会话记忆与个人内容返回入口页）→ `0.15.1`（M16.1 切页黑屏修复、两路预加载与封面预取、个人内容返回侧边栏）→ `0.16.0`（M17 可展开详细简介、发布时间与实时在看人数、B 站官方互动图标与长按点赞一键三连、功能面板精简）→ `0.17.0`（M18 评论区式视频详情底部面板、个人内容无感返回侧边栏与遮挡期真实帧冻结）→ `0.18.0`（M19 FeedViewModel 唯一播放归属与 playUrl 缓存、唯一常驻 PlayerView、纯 Kotlin 手势状态机与双击点赞、对齐官方 B 站抽屉 / 历史页过渡）→ `0.19.0`（M20 双击中央改回打开评论区、跨过半页即起播、抽屉橡胶边界与动量投射、手势触感反馈、GitHub Secrets 正式签名发版）。

---

## 致谢与开源引用

- **GNU GPL v3.0**：本项目以 [LICENSE](LICENSE) 开源，依赖与衍生作品需遵守对应许可。
- **bilibili-API-collect**（`SocialSisterYi/bilibili-API-collect`）：公开 Web 接口字段与参数的重要参考（WBI 签名、历史游标、稍后再看、评论与互动写操作等）。本项目仅调用浏览器正常访问会用到的公开接口，不实现私有签名逆向、风控绕过或会员清晰度破解。
- **Nyan Cat**：倍速进度条使用经典 Nyan Cat 6 帧 34×21 像素精灵（引自 `NoahClemmensen/spicetify-nyan-bar-synced` 的 `nyan_1..6.png`，源自 nyan.cat 经典动画帧），存放于 `app/src/main/res/drawable-nodpi/nyan_frame_1..6.png`；原画版权归 Nyan Cat 作者所有，本项目仅作非官方客户端的彩蛋展示。
- **MDN / CC0 示例视频**：`app/src/main/res/raw/` 内置的两段公共领域示例视频用于接口不可用时的离线兜底，感谢 MDN Web Docs 以 CC0 提供。
- **Apple Human Interface Guidelines / WWDC 流体交互**：弹簧物理、手势驱动转场、惯性投射与模态层级的参考来源（参见 `IosMotion.kt`）。
- **开源库**：AndroidX / Jetpack Compose & Material 3、Media3 ExoPlayer、OkHttp、Coil、Koin、Room、ZXing、Lottie、Haze、JUnit，以及 Gradle / Kotlin 工具链，感谢各自维护者与贡献者。
- 感谢所有提出反馈、参与真机测试与报告问题的使用者。
