<p align="center">
  <img src="website/assets/icon.png" width="96" height="96" alt="TCraft Launcher">
</p>

<h1 align="center">TCraft Launcher</h1>

<p align="center">Minecraft Java 版启动器，支持 Windows、macOS、Linux 和 Android。</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest"><img src="https://img.shields.io/github/v/release/Damianjiang/TCraft-Launcher?style=flat-square&label=release&labelColor=3d443a&color=1e6b6b" alt="最新版本"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases"><img src="https://img.shields.io/github/downloads/Damianjiang/TCraft-Launcher/total?style=flat-square&label=downloads&labelColor=3d443a&color=1e6b6b" alt="总下载量"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/stargazers"><img src="https://img.shields.io/github/stars/Damianjiang/TCraft-Launcher?style=flat-square&label=stars&labelColor=3d443a&color=1e6b6b" alt="Stars"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/forks"><img src="https://img.shields.io/github/forks/Damianjiang/TCraft-Launcher?style=flat-square&label=forks&labelColor=3d443a&color=1e6b6b" alt="Forks"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues"><img src="https://img.shields.io/github/issues/Damianjiang/TCraft-Launcher?style=flat-square&label=issues&labelColor=3d443a&color=1e6b6b" alt="Issues"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/commits/main"><img src="https://img.shields.io/github/last-commit/Damianjiang/TCraft-Launcher?style=flat-square&label=last%20commit&labelColor=3d443a&color=1e6b6b" alt="最近提交"></a>
</p>

<p align="center">
  <a href="https://tcraft.pages.dev"><img src="https://img.shields.io/badge/website-tcraft.pages.dev-1e6b6b?style=flat-square&labelColor=3d443a" alt="官网"></a>
  <a href="#许可"><img src="https://img.shields.io/badge/license-MIT%20%2F%20GPLv3-1e6b6b?style=flat-square&labelColor=3d443a" alt="许可"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Android-1e6b6b?style=flat-square&labelColor=3d443a" alt="支持平台">
  <img src="https://img.shields.io/badge/Java-17%2B-1e6b6b?style=flat-square&labelColor=3d443a" alt="Java 17+">
  <a href="https://github.com/Damianjiang/TCraft-Launcher"><img src="https://img.shields.io/badge/GitHub-Damianjiang%2FTCraft--Launcher-24251f?style=flat-square&logo=github&logoColor=white" alt="GitHub"></a>
</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest">下载最新版</a> ·
  <a href="https://tcraft.pages.dev">官网</a> ·
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues">问题反馈</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/wiki/">插件文档</a>
</p>

![TCraft Launcher 主界面](website/assets/screenshots/01-home.jpg)

## 功能

- 实例隔离：每个版本单独保存 Mod、存档、资源包和光影。
- 账户：微软登录、离线登录、外置 Authlib。
- Java：Java 8、17、21、25。
- 下载：原版、Forge、NeoForge、Fabric、OptiFine，以及 Mod、整合包、资源包、光影和世界。
- 联机：EasyTier 用户态组网，输入联机码加入。
- 插件：页面、命令、网络、文件、系统、进程、桌面和调度。
- 界面：壁纸、主题、字体、音乐、皮肤，简中、繁中、English。

## 插件

支持第三方插件，入口在“更多 → 插件”。插件与启动器同进程，拥有完整权限，只安装可信来源的插件。

开发文档见[插件文档站](https://damianjiang.github.io/TCraft-Launcher/wiki/)，源码和示例在 [`plugin-docs`](plugin-docs)。

## 安卓版

安卓版在 `android` 分支，使用 Kotlin 与 Jetpack Compose，支持 Android 8.0 及以上 arm64 设备。当前为测试版，启动、版本安装、实例管理和资源下载等主流程可用，界面细节仍在补齐。

源码与构建说明：[Android/README.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/README.md)

## 下载

到 [Releases](https://github.com/Damianjiang/TCraft-Launcher/releases/latest) 下载，每个文件附 `.sha256`。

- Windows：`TCraftLauncher-<版本>-win.exe`
- macOS：`TCraftLauncher-<版本>.jar`，需要 Java 17+
- Linux：`TCraftLauncher-<版本>-linux.sh`
- Android：`TCraft-Launcher-Android-<版本>.apk`

启动器需要 Java 17+；首次启动会把 JavaFX 和 WebP 解码库下载到程序目录的 `.tcl`。配置、日志和数据也在 `.tcl`，不写注册表、不装服务。旧版本数据会在首次启动时自动迁移；程序目录不可写时改用用户目录下的 `.tcl`。

macOS 首次打开 jar 若被 Gatekeeper 拦截，右键选择打开。不要用 `sudo` 运行。

只支持 64 位。Windows ARM64、32 位 Windows/Linux 没有官方 JavaFX 原生包；Linux 还需要 GTK 运行库。

## 编译

需要 JDK 17+，`lib/` 提供 JavaFX 编译 jar。

```bash
javac --release 17 --module-path lib --add-modules javafx.controls,javafx.media \
      -cp 'lib/*:tools/webp-0.2.0.jar' \
      -encoding UTF-8 -d out src/tcraft/*.java src/tcraft/api/*.java
```

`--release 17` 必须保留；Windows 下 `-cp` 分隔符改成 `;`。

打包时把 class 和 `res/` 打成一个 jar，`Main-Class` 为 `tcraft.Boot`。Windows exe 需要编译 `tools/launcher.c`，用 `python tools/add-icon.py` 注入图标，再追加 jar。

插件文档：

```bash
cd plugin-docs
npm ci
npm run docs:build
```

产物在 `website/wiki/`，已加入 `.gitignore`，由 GitHub Actions 构建。

安卓版：

```bash
cd Android
./gradlew :app:assembleRelease
```

## 目录

```
src/tcraft/     JavaFX 源码
res/            图标、语言表、样式、壁纸
lib/            JavaFX 编译依赖
tools/          Windows exe 外壳、WebP 解码
plugin-docs/    插件文档源码
website/        官网源文件；wiki/ 为构建产物
Android/        安卓版源码（android 分支）
```

## 参与

- 桌面版向 `main` 提交，安卓版向 `android` 提交。
- 不提交构建产物、日志、截图、本机配置和签名文件。
- 提交信息和注释规则见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 致谢

- 界面和代码为独立实现。
- 图标来自 Lucide（ISC），联机来自 EasyTier，WebP 解码使用 jwebp（Apache-2.0）。
- Minecraft 是 Mojang / Microsoft 的商标，本项目与其无关。

## 许可

桌面版、文档站与官网使用 [MIT License](LICENSE)。

安卓版在 `android` 分支，整体按 [GNU GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE) 发布，第三方组件与来源见 [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。

## 法律

- [用户协议](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html)
- [隐私政策](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)

## 联系

个人开发者：Damian2012 · orange38665@qq.com · QQ 群 1131373915
