# BiliFlow

安卓端第三方 B 站客户端探索项目：把 B 站「先选后看」的播放方式，改造成「打开就播、上下滑动换下一条」的沉浸式短视频流体验；内容分发沿用官方 App 的推荐结果，不自建推荐算法。

当前阶段：**M1 播放骨架已实现并通过编译**（示例数据，尚未接入真实数据源）。

## 本地构建

需要 JDK 17 与 Android SDK Platform 36；在 `local.properties` 中配置 `sdk.dir`（该文件已被 Git 忽略，不会上传）：

```bash
./gradlew assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。M1 内置 MDN 提供的两段 CC0 公共示例视频（`app/src/main/res/raw/`），离线即可验证刷流手感。

## 架构基线

- Kotlin + Jetpack Compose；OkHttp / Coil / Room / Koin；Media3 (ExoPlayer) 全局单例 + 显式播放状态机。
- 视觉：暗色深灰蓝底 + B 站粉点缀、20–28dp 圆角、液体玻璃胶囊 Bar 与悬浮按钮、模糊底 + 16:9 完整画面；抖音式排版与底部可拖动进度条，控件按屏幕宽高比例自适应。
- 手势：单击暂停/播放、双击打开评论区、双指捏合缩放画面、长按临时倍速翻倍、长按下滑锁定倍速；侧滑手势暂不实现。
- Rust 后端仅在登录服务确实需要自建时再引入。

## 文档

- [需求理解与初步方案](docs/需求方案.md) — 需求复述、产品与交互设计、开源协议与数据源路线、分期路线与风险提示

## 开源协议

本项目采用 [GNU GPL v3.0](LICENSE) 开源。

## 非官方声明

BiliFlow 是独立的非官方项目，与哔哩哔哩（Bilibili）及其运营方无任何关联、授权或背书。项目不使用官方 Logo、图标及品牌视觉素材；使用者需自行遵守所在平台的服务条款与账号安全规范。项目不收集账号密码，不提供任何绕过风控或代登录功能，登录凭据仅由用户主动授权后保存在本地。

## 隐私与提交安全

- 仓库只保存公开代码与文档，不保存任何账号凭据、Cookie、本地配置或签名密钥。
- 提交身份使用 GitHub noreply 邮箱；本机已启用 `.githooks/pre-commit`，提交前自动拦截疑似 Cookie / 密钥内容（在本机执行 `git config core.hooksPath .githooks` 启用）。
- 登录凭据仅由用户主动授权后加密保存在设备本地，不上传、不写入日志。

## 版本管理

- 主分支：`main`
- 远端：`git@github_roc9579:roc9579/BiliFlow.git`（SSH 别名 `github_roc9579`）
