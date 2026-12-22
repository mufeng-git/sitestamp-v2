# SiteStamp 2.0 验收清单

> 重建目标：放弃旧工程代码，按标准 Android 流程从零实现，旧工程 `D:\repos\sitestamp` 原样保留。

## 产物

- 新工程：`D:\repos\sitestamp-v2`
- 包名：`com.cscec.sitestamp.v2`（与旧版并存，便于对照）
- 模拟器：`emulator-5554`，已安装运行

## 自动化验证

| 项 | 命令 | 结果 |
|---|---|---|
| 单元测试 | `gradlew.bat :app:testDebugUnitTest` | 11 tests / 0 failures / 4 suites |
| 构建 | `gradlew.bat :app:assembleDebug` | BUILD SUCCESSFUL |
| 模拟器冒烟 | adb 操作（见下） | 无 FATAL |

测试套件：`ContractFieldsTest`（3）、`LogoProcessorTest`（3）、`RepositoryTest`（4）、`WatermarkRenderTest`（1，Robolectric NATIVE 出 3 张样张到 `app/build/reports/watermark/`）。

## 功能清单（已在模拟器实测）

- 首启自动建「默认项目」+ 5 个默认模板（日常巡查 / 隐患整改 / 施工进度 / 专项检查 / 通用模板），每模板 2 个固定字段（检查类型 select / 施工内容 text），幂等不重复
- 拍摄页：CameraX 4:3 预览、闪光灯、切换镜头、三分构图线、实时水印叠层（时间每秒刷新）
- 水印 3 款：三段式 / 极简时间 / 白卡；底色 6 色 + 透明度、主色 5 色、文字颜色 3 档、显示项 4 个开关
- Logo：相册导入 → 去白底 + 裁透明边 → PNG；大小 0.5–1.5×、位置左/中/右、反白；水印内无白底托
- 字段：检查类型 6 个快捷值 + 自定义；施工内容 5 个快捷词 + 自定义；DataStore 记忆（sticky + 最近 6 个）
- 拍照：原图分辨率水印合成 → MediaStore 写入 `Pictures/SiteStamp/IMG_*_wm.jpg` → `photo_records` 落库 → 相册 sheet 显示
- 项目 / 模板 sheet：切换、新建、删除（级联清理；删空项目后自动重建默认项目）
- 定位：单监听器、5s 日志节流、重复坐标去重；天气：Open-Meteo 静默失败

## 验收步骤（模拟器）

1. `adb -s emulator-5554 shell am start -n com.cscec.sitestamp.v2/com.cscec.sitestamp.MainActivity`
2. 主界面：顶栏项目胶囊 + 闪光 / 镜头；底部一行胶囊（模板 + 检查类型 + 施工内容）+ [缩略图 | 快门 | 设置]
3. 点「检查类型」→ 选「安全巡检」；点「施工内容」→ 选快捷词或输入自定义值
4. 点右下设置 → 样式切「极简时间」→ 关闭；点快门 → 提示「已保存到相册」
5. `adb shell ls -lt /sdcard/Pictures/SiteStamp` 出现新的 `IMG_*_wm.jpg`
6. 点左下缩略图 → 照片记录 sheet 显示该条
7. 点顶栏项目胶囊 / 模板胶囊 → 可切换、新建、删除

## 未完成 / 已知限制

- 签名 Release 与 keystore 未做（发版前补）
- 未接 Compose UI 自动化测试（仅 Robolectric 单测 + adb 冒烟）
- 仅深色主题（现场户外使用）
- 项目重命名未提供（新建 / 删除 / 切换可用）
- logo 选图端到端未在模拟器走系统相册（LogoProcessor 单测覆盖去白底 / 裁剪 / 反白）
- 旧工程未提交的 T-003~T-005a 改动仍在 `D:\repos\sitestamp` 工作区
