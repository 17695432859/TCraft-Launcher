#!/bin/sh
cat >&2 <<'MSG'
TCraft Launcher 的 macOS command 版本已停止更新。

请改用 jar：到 https://tcraft.pages.dev 或
https://github.com/Damianjiang/TCraft-Launcher/releases/latest
下载 TCraftLauncher-<版本>.jar，双击或执行 java -jar 运行。

数据会保存在 jar 同目录的 .tcl 里，旧数据首次启动自动迁移。
MSG
exit 1
