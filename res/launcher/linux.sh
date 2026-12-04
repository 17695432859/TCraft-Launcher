#!/bin/sh
# 以 root 运行会把配置写进 /root 并留下无权限修改的文件
if [ "$(id -u)" -eq 0 ]; then
    echo "请不要用 sudo 运行本启动器，直接执行或用 sh 执行即可。" >&2
    exit 1
fi
# 浏览器下载会丢掉可执行位 下次运行前补回
if [ ! -x "$0" ]; then chmod +x "$0" 2>/dev/null || true; fi
D="$(cd "$(dirname "$0")" && pwd)/.tcl"
if ! mkdir -p "$D" 2>/dev/null; then
    echo "启动器所在目录不可写，请移动到有写权限的目录后再运行。" >&2
    exit 1
fi
if [ ! -w "$D" ]; then
    echo "数据目录不可写：$D" >&2
    echo "多为曾用 sudo 运行导致，可执行：sudo chown -R $(id -u):$(id -g) \"$D\"" >&2
    exit 1
fi
java_major() {
    "$1" -version 2>&1 | awk -F'"' '/version/ { print $2; exit }' |
        awk -F. '{ if ($1 == "1") { gsub(/[^0-9].*/, "", $2); print $2 } else { gsub(/[^0-9].*/, "", $1); print $1 } }'
}
java_ok() {
    [ -n "$1" ] || return 1
    if [ ! -x "$1" ] && ! command -v "$1" >/dev/null 2>&1; then return 1; fi
    M="$(java_major "$1" 2>/dev/null)"
    case "$M" in ''|*[!0-9]*) return 1 ;; esac
    [ "$M" -ge 17 ]
}
J=""
if [ -n "${JAVA_HOME:-}" ] && java_ok "$JAVA_HOME/bin/java"; then
    J="$JAVA_HOME/bin/java"
fi
if [ -z "$J" ] && java_ok java; then J="java"; fi
if [ -z "$J" ]; then
    for C in "$HOME/.sdkman/candidates/java/current/bin/java" \
             "$HOME/.jdks"/*/bin/java /usr/lib/jvm/*/bin/java \
             /usr/local/openjdk*/bin/java /usr/java/*/bin/java /opt/java/*/bin/java; do
        if java_ok "$C"; then J="$C"; break; fi
    done
fi
if [ -z "$J" ]; then
    echo "未找到 Java 17 或更高版本，请安装 64 位 Java 17 后重新运行。" >&2
    exit 1
fi
W="$D/dependencies/libs/webp-0.2.0.jar"
JVM="-Xms16m -Xmx96m -Xss512k -XX:MaxMetaspaceSize=40m -XX:ReservedCodeCacheSize=10m -XX:MaxDirectMemorySize=16m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:CICompilerCount=2 -XX:ActiveProcessorCount=2 -XX:MaxHeapFreeRatio=10 -XX:MinHeapFreeRatio=5 -XX:-UsePerfData -Dtcl.jvmTuned=true"
if [ -f "$W" ]; then
    exec "$J" $JVM "-Dfile.encoding=UTF-8" "-Dtcraft.dir=$D" "-Dtcraft.exe=$0" -cp "$0:$W" tcraft.Boot "$@"
    echo "启动失败：无法执行 Java。" >&2
    exit 1
fi
exec "$J" $JVM "-Dfile.encoding=UTF-8" "-Dtcraft.dir=$D" "-Dtcraft.exe=$0" -jar "$0" "$@"
echo "启动失败：无法执行 Java。" >&2
exit 1
