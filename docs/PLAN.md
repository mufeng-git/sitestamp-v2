# SiteStamp 2.0 重建计划

## 原则

1. 旧工程 `D:\repos\sitestamp` 保留只读参考，不删不改；新工程 `D:\repos\sitestamp-v2` 从零开始。
2. 先架构与测试、后功能；每个阶段可独立构建、运行、验收。
3. 产品口径沿用旧工程已验证部分：3 套水印样式（三段式 / 极简时间 / 白卡）、logo 去白底 + 裁透明边 + 大小/位置/反白、固定 7 字段契约、定位单监听器。
4. 每阶段：实现 → 单元测试/构建 → 模拟器验证 → 独立验收 agent 复核 → 记录。

## P0 工程骨架（已完成）

- Gradle Kotlin DSL + `gradle/libs.versions.toml` 版本目录 + wrapper 8.9
- Compose + Material 3 主题（颜色 / 字阶 / 间距 / 圆角 / 组件）
- `SitestampApp`、`MainActivity`、`AppShell` 占位页
- `compileSdk/targetSdk 35`、`minSdk 26`、JDK 17
- 模拟器 `emulator-5554` 安装启动通过（`com.cscec.sitestamp.v2`）

## P1 数据与领域（已完成）

- Room：`ProjectEntity` / `TemplateEntity` / `FieldEntity` / `PhotoRecordEntity` + DAO + `AppDatabase`（version 1，schema 入库）
- Repository：`ProjectRepository` / `TemplateRepository` / `PhotoRepository`
- `SettingsStore`（DataStore）：sticky 字段（f_logo / f_company / f_project / f_matter）
- `ContractFields`：固定 7 字段定义（f_logo / f_company / f_project / f_matter / f_content / f_location / f_weather_time）
- `AppContainer` 手动 DI
- 单测：DAO/迁移/固定字段回填幂等

## P2 水印引擎（已完成）

- `WatermarkRenderer`：三段式（无白底托）、极简时间、浅色白卡
- `LogoProcessor`：去白底 / 裁透明边 / 反白
- 单测 + Robolectric 渲染样张（3 款）

## P3 拍摄功能（已完成）

- `CaptureViewModel` + `CaptureUiState`（StateFlow）
- CameraX 预览 / 拍照（4:3）、权限、闪光灯、镜头切换
- 拍照 → 水印合成 → 保存相册 → PhotoRecord
- 拍摄页 UI：顶栏项目胶囊、字段胶囊、相册缩略图 / 快门 / 水印设置

## P4 模板 / 设置 / 相册（已完成）

- 模板管理（新建 / 切换 / 删除）
- 水印设置（3 款样式 / logo 选择+大小+位置+反白 / 显示项）
- 字段快捷选择（枚举胶囊 + 自定义值）、sticky 记忆
- 相册记录列表

## P5 质量与发布（单测 / CI / 文档已完成；签名 Release 待发版）

- 单元测试覆盖 + Compose UI 测试
- lint / 构建检查
- GitHub Actions CI（test + debug + release）
- 文档与发布说明、签名 Release
