<div align="center">

<img src="website/assets/icon.png" width="96" alt="TCraft Launcher">

# TCraft Launcher

**开源、绿色、单文件。**

开源的 Minecraft Java 版启动器。绿色单文件，无捆绑、不上报数据；支持微软登录、EasyTier 联机、整合包与 Mod 下载，兼容 Windows / macOS / Linux；安卓版在同一仓库的 `android` 分支维护。

> 个人开发者：**Damian2012** · 联系邮箱：orange38665@qq.com

[![Release](https://img.shields.io/github/v/release/Damianjiang/TCraft-Launcher?style=flat-square&color=f2b632)](https://github.com/Damianjiang/TCraft-Launcher/releases)
[![Downloads](https://img.shields.io/github/downloads/Damianjiang/TCraft-Launcher/total?style=flat-square&color=5eead4)](https://github.com/Damianjiang/TCraft-Launcher/releases)
[![License](https://img.shields.io/github/license/Damianjiang/TCraft-Launcher?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Android-blue?style=flat-square)](https://github.com/Damianjiang/TCraft-Launcher/releases)
[![Java](https://img.shields.io/badge/Java-17%2B-orange?style=flat-square)](https://learn.microsoft.com/java/openjdk/download#openjdk-17)

[下载最新版](https://github.com/Damianjiang/TCraft-Launcher/releases/latest) · [安卓测试版](https://github.com/Damianjiang/TCraft-Launcher/releases/tag/v1.0.0-android) · [官网](https://tcraft.pages.dev) · [反馈问题](https://github.com/Damianjiang/TCraft-Launcher/issues) · [邮箱](mailto:orange38665@qq.com) · [QQ 群](https://qm.qq.com/q/UONlv4VgwE)（1131373915）

<img src="website/assets/screenshots/01-home.jpg" width="820" alt="TCraft Launcher 主页">

</div>

## 界面

<table>
  <tr>
    <td width="50%"><img src="website/assets/screenshots/02-instance.jpg" alt="实例管理"></td>
    <td width="50%"><img src="website/assets/screenshots/05-download.jpg" alt="游戏下载"></td>
  </tr>
  <tr>
    <td width="50%"><img src="website/assets/screenshots/03-instancesetup.jpg" alt="版本设置"></td>
    <td width="50%"><img src="website/assets/screenshots/06-link.jpg" alt="联机房间"></td>
  </tr>
</table>

> 更多截图见[官网](https://tcraft.pages.dev)和[插件开发文档站](https://damianjiang.github.io/TCraft-Launcher/wiki/)。

## 功能

| 模块 | 能力 |
| --- | --- |
| 启动 | 多文件夹实例、收藏、内存分配、自动进服 |
| 账户 | 微软 / 离线 / 外置 Authlib |
| 实例 | 版本隔离；Mod、存档、资源包、光影、服务器管理 |
| 下载 | 原版与 Forge / NeoForge / Fabric / OptiFine；Mod、整合包、资源包、光影、世界 |
| Java / 联机 | Java 8/17/21/25；EasyTier 用户态组网 |
| 个性 / 其他 | 壁纸、主题、字体、音乐、皮肤；搜索、限速、三语、更新、错误导出 |
| 插件 | 页面、命令、网络、文件、系统、进程、桌面、调度、JSON、启动器、事件 |

## 插件

从 1.3.49 起支持第三方插件，入口为 `更多 → 插件`。1.3.50 起支持 `icon` / `thumbnail` 与统一分页。
插件管理页内置“插件开发”卡片，可生成空白、系统助手、AI 助手三种项目模板；完整 API、网络/系统/桌面
能力手册和可运行示例见文档站。

- [插件开发文档站](https://damianjiang.github.io/TCraft-Launcher/wiki/)
- [文档源码](plugin-docs)

插件与启动器同进程，拥有完整权限；只安装可信来源的插件。

## 安卓版（测试）

安卓版位于 `android` 分支，使用 Kotlin 与 Jetpack Compose 编写，支持 Android 8.0 及以上 arm64 设备。当前为 1.0.0 测试版，启动、版本安装、实例管理、资源下载等主流程已经可用，部分界面细节和功能仍在补齐。

- 源码与构建说明：[`android` 分支的 Android/README.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/README.md)
- 安卓分支：`android`，桌面版继续在 `main` 维护
- 测试版标签以 `vX.Y.Z-android` 命名，Release 中标记为预发布
- 首个测试版：[`v1.0.0-android`](https://github.com/Damianjiang/TCraft-Launcher/releases/tag/v1.0.0-android)

## 下载

到 [Releases](https://github.com/Damianjiang/TCraft-Launcher/releases/latest) 下载，每个文件附 `.sha256`：

| 平台 | 文件 | 运行 |
| --- | --- | --- |
| Windows | `TCraftLauncher-<版本>-win.exe` | 双击 |
| macOS | `TCraftLauncher-<版本>.jar` | 双击或 `java -jar TCraftLauncher-<版本>.jar`；需要 Java 17+ |
| Linux | `TCraftLauncher-<版本>-linux.sh` | `chmod +x` 后执行；也可直接 `sh TCraftLauncher-<版本>-linux.sh` |
| Android | `TCraft-Launcher-Android-<版本>.apk` | 直接安装；需要 Android 8.0+、arm64 |

安卓测试版不进入 `latest`，请到 [`v1.0.0-android`](https://github.com/Damianjiang/TCraft-Launcher/releases/tag/v1.0.0-android) 下载 APK 与校验文件。

需要 Java 17+；首次启动按平台下载 JavaFX 与 WebP 解码库到 `.tcl`。配置、日志和数据都在启动器同目录的 `.tcl` 内，不写注册表、不装服务。旧版本留在 `~/.tcraft-launcher-javafx` 的数据会在首次启动时自动搬进 `.tcl`；只有程序目录确实不可写（如装在 `/Applications`、`Program Files`）时才退回用户目录下的 `.tcl`。

macOS 首次双击 jar 若被 Gatekeeper 拦截，右键选择打开；也可在终端执行 `java -jar TCraftLauncher-<版本>.jar`。不要用 `sudo` 运行，否则配置会落到 root 家目录并留下无权限修改的文件。

启动器只支持 64 位：JavaFX 17 的官方原生包覆盖 Windows x64、Linux x64、macOS x64/arm64；32 位 Windows/Linux 和 Windows ARM64 没有官方原生包，会直接提示不支持。Linux arm64 有 OpenJFX 构建，但官方未列入正式支持平台；Linux 还需要系统提供 GTK 运行库。

## 编译

需要 JDK 17+，`lib/` 提供 JavaFX 编译 jar：

```bash
javac --release 17 --module-path lib --add-modules javafx.controls,javafx.media \
      -cp 'lib/*:tools/webp-0.2.0.jar' \
      -encoding UTF-8 -d out src/tcraft/*.java src/tcraft/api/*.java
```

> `--release 17` 必须保留；Windows 下 `-cp` 分隔符改用 `;`。

打包：class 与 `res/` 打成一个 jar（`Main-Class: tcraft.Boot`）。Windows 单文件 exe：编译 `tools/launcher.c` → `python tools/add-icon.py` 注入图标 → 追加 jar。

插件文档站：

```bash
cd plugin-docs
npm ci
npm run docs:build
```

产物生成到 `website/wiki/`，该目录已加入 `.gitignore`，由 GitHub Actions 部署时重新构建，不提交到仓库。

安卓版需要 JDK 17+ 与 Android SDK 35，在 `android` 分支的 `Android/` 下执行：

```bash
cd Android
./gradlew :app:assembleRelease
```

产物位于 `app/build/outputs/apk/release/app-release.apk`，只包含 arm64。详细说明见 [`Android/README.md`](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/README.md)。

## 项目结构

```
├── src/tcraft/     启动器源码（JavaFX）
├── res/            图标、语言表、样式、壁纸
├── lib/            JavaFX 编译依赖
├── tools/          Windows 单文件外壳与 WebP 解码库
├── plugin-docs/    插件文档源码（VitePress + Teek）
├── website/        官网源文件；wiki/ 由文档构建生成，不提交
```

安卓版源码不在 `main`，位于 `android` 分支的 `Android/` 目录。

## 贡献

- 桌面版改动向 `main` 提交，安卓版改动向 `android` 提交，功能分支合并前先自测。
- 不提交构建产物、日志、截图、本机配置和签名文件。
- 提交信息、代码注释、文案和发版规则见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 致谢

- 交互参考社区启动器的通用做法；代码独立编写，与其他启动器无关联
- 图标来自 Lucide（ISC）；联机来自 EasyTier；WebP 解码使用 jwebp（Apache-2.0）
- Minecraft 是 Mojang / Microsoft 的商标，本启动器与其无关

## 许可

桌面版、文档站与官网使用 [MIT License](LICENSE)。

安卓版位于 `android` 分支，整体按 [GNU GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE) 发布，第三方组件与来源见 [Android/NOTICE.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。

## 法律

- [用户协议](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html)
- [隐私政策](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)
