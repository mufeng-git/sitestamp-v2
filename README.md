# SiteStamp 2.0（从零重建）

> 施工现场巡查 / 安全检查 / 隐患整改 / 进度记录的 Android 水印相机。
> 本工程为 2.0 全新重建：不沿用旧工程代码，只保留已验证的产品口径（水印样式、字段、logo 规则）。

## 技术栈

| 层 | 选型 |
|---|---|
| 语言 / UI | Kotlin 2.0.20 · Jetpack Compose · Material 3 |
| 构建 | Gradle 8.9（Kotlin DSL）· AGP 8.5.2 · 版本目录 `gradle/libs.versions.toml` |
| 相机 | CameraX 1.4.1 |
| 数据 | Room 2.6.1（KSP，schema 入库）· DataStore Preferences |
| 导航 | Navigation Compose 2.8.3 |
| 图片 | Coil 2.7.0 · Bitmap + Canvas（水印）· ExifInterface |
| 测试 | JUnit4 · Robolectric 4.14.1 · coroutines-test |

- `compileSdk/targetSdk 35`，`minSdk 26`，JDK 17。
- 当前 `applicationId = com.cscec.sitestamp.v2`（与旧版并存，便于模拟器对照）；正式发版前改回 `com.cscec.sitestamp` 并处理 versionCode / 卸载旧版。

## 架构（单 app 模块 + 清晰分层）

```
com.cscec.sitestamp
├── SitestampApp.kt            Application + AppContainer（手动 DI）
├── MainActivity.kt            单 Activity + Compose
├── di/AppContainer.kt         数据库 / Repository / 服务装配
├── core/
│   ├── designsystem/          Theme（颜色 / 字阶 / 间距 / 圆角）+ 通用组件
│   ├── model/                 纯 Kotlin 领域模型（不依赖 Android）
│   ├── data/                  Room 实体 / DAO / 数据库 / Repository、DataStore
│   ├── watermark/             水印渲染引擎 + LogoProcessor
│   ├── location/              单监听器定位（已修监听累积）
│   └── weather/               Open-Meteo 天气（失败静默）
├── feature/
│   ├── capture/               拍摄页 + CaptureViewModel + UiState
│   ├── templates/             模板管理
│   ├── settings/              水印设置（样式 / logo / 字段）
│   └── gallery/               照片记录
└── navigation/                NavHost 路由
```

约定：
- UI 只依赖 ViewModel 暴露的不可变 `UiState`（StateFlow）；一次性事件用 `Channel`。
- Repository 暴露 `Flow` 读、`suspend` 写；领域模型不带 Android 类型。
- Room schema 每次版本升级必须提交 `app/schemas/`，并配迁移测试。
- 每个阶段交付前跑 `gradlew.bat :app:testDebugUnitTest` + `:app:assembleDebug`，并在模拟器验证。

## 重建阶段（按顺序）

| 阶段 | 内容 | 状态 |
|---|---|---|
| P0 | 工程骨架：Gradle / 版本目录 / 主题 / AppShell / 模拟器跑通 | ✅ |
| P1 | 数据与领域：Room 实体/DAO/数据库、Repository、DataStore、固定字段注册表、AppContainer | ✅ |
| P2 | 水印引擎：3 套样式 + LogoProcessor + 单元测试 | ✅ |
| P3 | 拍摄功能：CameraX 预览/拍照、水印合成、保存与记录、拍摄页 UiState | ✅ |
| P4 | 模板 / 水印设置 / 相册：模板管理、样式与 logo 控件、字段记忆 | ✅ |
| P5 | 质量与发布：单测、CI、README/SPEC；签名 Release 待发版前补 | ◐ |

## 构建

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
