# 安卓版

TCraft Launcher 安卓版使用 Kotlin 与 Jetpack Compose 编写，面向 Android 8.0 及以上、arm64 设备。源码位于仓库的 `android` 分支。

## 当前状态

当前版本为 **1.0.0 测试版**。启动、版本安装、实例管理、资源下载、账户与设置等主流程已经可用，部分界面细节和功能仍在补齐。

| 模块 | 状态 |
| --- | --- |
| 版本安装 | 原版、Forge、NeoForge、Fabric、Quilt |
| 启动链 | 内置 JRE 8 / 17 / 21，自动识别运行时布局 |
| 实例 | 多实例、版本隔离、内存与 JVM 参数、渲染器选择 |
| 下载 | 原版游戏、Mod、整合包、资源包、光影、世界 |
| 账户 | 微软登录、离线账户、外置登录 |
| 其他 | 壁纸与主题、下载任务、日志查看、崩溃分析 |

测试版可能存在问题，反馈时请附版本号、设备型号、Android 版本和日志。

## 分支

| 分支 | 用途 |
| --- | --- |
| `main` | 桌面版（Windows / macOS / Linux） |
| `android` | 安卓版 |
| `android/<主题>` | 安卓功能分支，向 `android` 发起 PR |

安卓代码不合并到 `main`，桌面代码也不合并到 `android`。

## 构建

需要 JDK 17 及以上与 Android SDK 35，在 `android` 分支的 `Android/` 目录执行：

```bash
./gradlew :app:assembleRelease
```

Windows 使用 `gradlew.bat`。产物位于 `app/build/outputs/apk/release/app-release.apk`。

- 只打包 `arm64-v8a`，x86 模拟器无法安装
- `app/src/main/assets` 内含 JRE 与渲染运行库，体积较大，属于运行必需资源
- 测试版使用调试签名，正式签名在发布正式版时单独配置
- 本机 SDK 路径写在 `local.properties`，该文件不入库

## 版本与发布

- 安卓版使用独立版本号，测试版标签为 `vX.Y.Z-android`，在 Release 中标记为预发布
- Release 资产为 APK 与对应 `.sha256`
- 首个测试版为 [`v1.0.0-android`](https://github.com/Damianjiang/TCraft-Launcher/releases/tag/v1.0.0-android)，桌面版的 `v1.0.0` 标签不受影响

## 许可证

安卓客户端整体按 GNU GPLv3 发布，完整文本见 [`Android/LICENSE`](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE)，第三方组件与来源见 [`Android/NOTICE.md`](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。

仓库根目录的桌面版、文档站与官网仍按 MIT 许可证发布。

## 参与开发

- 提交信息使用 `模块：中文短句`，例如 `安卓：补齐实例名称输入`
- 不提交构建产物、日志、截图、`local.properties`、签名文件和 APK
- 新增或修改的注释使用精简英文 `//` 单行
- 完整规则见 [贡献指南](https://github.com/Damianjiang/TCraft-Launcher/blob/android/CONTRIBUTING.md)，下载见 [Releases](https://github.com/Damianjiang/TCraft-Launcher/releases)
