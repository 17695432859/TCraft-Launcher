# TCraft Launcher 贡献指南

> 面向通过 Issue、Pull Request 或 fork 参与本项目的开发者。
> 维护者：Damian2012 · 仓库：`Damianjiang/TCraft-Launcher`

---

## 1. 参与方式

- 缺陷与建议走 Issue，写清版本号、平台、复现步骤和相关日志。
- 代码改动走 Pull Request：fork 仓库，在自己的分支上修改，再向目标分支发起 PR。
- 桌面版改动向 `main` 提交，安卓版改动向 `android` 提交。
- 一个 PR 只做一件事。修缺陷、加功能、改文档混在一起会明显增加审核成本。
- PR 描述写清三部分：改了什么、为什么改、怎么验证的。附截图前先处理隐私信息。
- 不要直接向 `main` 或 `android` 推送，也不要对已有提交做 force push。

---

## 2. 分支模型

| 分支 | 用途 |
| --- | --- |
| `main` | 桌面版（Windows / macOS / Linux），保持可发布状态 |
| `android` | 安卓版，安卓功能与修复都合入这里 |
| `android/<主题>` | 安卓功能分支，从 `android` 切出，完成后向 `android` 发起 PR |
| `<主题>` | 桌面功能分支，从 `main` 切出，完成后向 `main` 发起 PR |

- 安卓代码不要合入 `main`，桌面代码也不要合入 `android`，两边按需单独同步通用改动。
- 功能分支合并后可以删除，长期分支只保留 `main` 与 `android`。
- 安卓测试版从 `android` 分支打包，标签使用 `vX.Y.Z-android`，在 Release 中标记为预发布。

---

## 3. 目录与提交范围

桌面版：

```
src/tcraft/     启动器源码（JavaFX）
res/            图标、语言表、样式、壁纸
lib/            JavaFX 编译依赖
tools/          Windows 单文件外壳、WebP 解码库
plugin-docs/    插件文档源码（VitePress）
website/        官网源码
```

安卓版（位于 `android` 分支）：

```
Android/app/src/main/java/      Kotlin 源码
Android/app/src/main/res/       图标、布局与字符串
Android/app/src/main/assets/    JRE、LWJGL 与游戏运行库（运行必需，需要提交）
Android/app/src/main/jniLibs/   native 预编译库
Android/gradle/                 Gradle Wrapper
```

以上目录都在提交范围内。文档站和官网是源码，不是构建产物，不能因为“只是文档”就跳过。

以下内容不提交：

- 构建产物与缓存：`out/`、`build/`、`dist/`、`*.class`、`*.o`、`*.obj`、`*.pyc`、`__pycache__/`、`.cache/`
- 安卓构建目录：`Android/app/build/`、`Android/.gradle/`、`Android/.kotlin/`
- 安卓本机配置与签名：`local.properties`、`*.jks`、`*.keystore`
- 安卓安装包：`*.apk`、`*.aab`
- 运行数据：`.tcl/`、`config.properties`、`launcher.lock`、`hs_err_pid*`、`*.log`
- 编辑器与系统文件：`.idea/`、`.vscode/`、`*.iml`、`.DS_Store`、`Thumbs.db`
- 依赖目录：`plugin-docs/node_modules/`
- 文档站产物：`website/wiki/`，该目录由 GitHub Actions 重新构建
- 本地脚本、测试截图、调试包、临时目录、发布包

编译输出、下载缓存、截图和日志一律放在仓库外。产品代码不要往仓库目录写运行期文件，缓存写用户目录或系统临时目录。

---

## 4. 编译

桌面版需要 JDK 17 及以上，`lib/` 已提供 JavaFX 编译 jar：

```bash
javac --release 17 --module-path lib --add-modules javafx.controls,javafx.media \
      -cp 'lib/*:tools/webp-0.2.0.jar' \
      -encoding UTF-8 -d out src/tcraft/*.java src/tcraft/api/*.java
```

- Windows 下 `-cp` 的分隔符改成 `;`。
- `--release 17` 必须保留，不要用 JDK 8 或 11 的语法习惯绕过。
- 要求 0 error、0 warning。warning 需要修掉，不要用 `-nowarn` 压掉。
- 编译产物 `out/` 不要提交。

打包成 jar 时把 class 与 `res/` 一起打进去，入口为 `Main-Class: tcraft.Boot`。改动平台相关代码时，同时考虑 Windows、Linux、macOS 的路径分隔符、文件权限和默认目录。

安卓版需要 JDK 17 及以上与 Android SDK 35，在 `Android/` 目录执行：

```bash
./gradlew :app:assembleRelease
```

Windows 使用 `gradlew.bat`。产物位于 `app/build/outputs/apk/release/app-release.apk`。只打包 `arm64-v8a`，x86 模拟器无法安装。提交前至少完成一次 `:app:compileReleaseKotlin` 或 `assembleRelease`，不要把“代码看起来没问题”当成编译通过。

---

## 5. 代码与注释

- 跟随文件现有的结构和命名，不为了统一风格重排整个文件，只改与本次改动相关的行。
- 注释只写实际行为、约束、副作用和原因，不复述方法名。
- 新增或改动的注释用英文、用 `//` 单行；需要两句就写两行 `//`，不要堆成长段。
- 不新增 `/* */`、`/** */`、`///` 这类多行块或文档块。
- 不写 `This method...`、`Here we...`、`Note that...`。
- 不写“用于”“统一”“确保”“本方法主要用于”这类填充话。
- 不保留被注释掉的旧代码、成排星号、装饰性分隔线、无意义的分节标题。
- 不写改动历史（谁改的、什么时候改的、修了什么），这些内容放提交信息。
- `TODO` 必须带 issue 编号或明确负责人，否则不要留。
- 新增第三方依赖前先确认许可证，并评估包体积，超预算的依赖需要先讨论。

---

## 6. 用户可见文案

- 新增或修改文案时保持与现有资源一致，安卓文案放在 `Android/app/src/main/res/values/`。
- 中文文案用中文标点。两句之间用“。”，并列短语用“；”，不要用英文句点连接中文句子；URL、版本号、文件名里的英文句点保留。
- 术语保持统一：实例、整合包、资源包、光影、启动器。
- 不写“本次更新”“感谢支持”“敬请期待”这类套话。

---

## 7. 素材与隐私

- 图标、字体、音频必须可商用或与项目许可兼容，来源写进 PR 描述。
- 不复制其他启动器的代码、注释、图标或界面素材；代码和文案里不出现其他启动器的名称。
- 不提交 token、私钥、`.env`、证书、账号密码、Cookie。
- 不提交含本机信息的截图：绝对路径、用户名、聊天窗口、测试账号都要遮挡，路径统一写成 `C:\Users\*****`。
- 不在 `gradle.properties`、源码或文档里写本机 SDK、JDK 绝对路径。
- 贴日志前删掉账号、UUID、服务器地址中的敏感部分。

---

## 8. 版本与发布

- 版本号、标签、Release 和 Pages 由维护者统一处理。
- 贡献者不要修改 `build.properties` 或安卓 `build.gradle.kts` 里的版本号，不要创建或移动标签，不要发 Release。
- 桌面版版本号、标签和发布规则按项目维护文档执行。
- 安卓版使用独立版本号，测试版标签为 `vX.Y.Z-android`，Release 资产为 APK 与对应 `.sha256`，并标记为预发布。
- 提交信息格式为 `模块：中文短句`，例如 `下载：修复 Forge 安装器路径识别`、`安卓：补齐实例名称输入`。
- 提交信息里不写调试过程、测试环境细节和与改动无关的历史。

---

## 9. 提交前自检

- [ ] 改动只涉及本次目标，没有顺手格式化整个文件
- [ ] 本地编译通过，0 error、0 warning
- [ ] 新增或修改的注释是精简的英文单行 `//`
- [ ] 文案与现有资源一致，中文里没有用 `.` 分隔短语
- [ ] 仓库里没有 `out/`、`build/`、`*.class`、`*.log`、`.tcl/`、`.apk`、临时脚本和测试截图
- [ ] 没有 `local.properties`、签名文件、本机绝对路径、用户名、token、私钥
- [ ] 没有其他启动器的名称、代码或素材
- [ ] `git diff` 逐行看过，没有误删和无关改动
- [ ] PR 描述写清了改动内容、原因和验证方式
- [ ] 没有 force push，没有改动标签和 Release

---

## 10. 许可

- 桌面版、文档站与官网按 [MIT License](LICENSE) 发布。
- 安卓版位于 `android` 分支，整体按 [GNU GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE) 发布，第三方组件与来源见 [Android/NOTICE.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。
- 向 `android` 提交即表示同意你的安卓端贡献以 GPLv3 发布；向 `main` 提交即表示同意以 MIT 发布。
