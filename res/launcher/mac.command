#!/bin/sh
D="$(cd "$(dirname "$0")" && pwd)/.tcl"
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
if [ -z "$J" ] && [ -x /usr/libexec/java_home ]; then
    H="$(/usr/libexec/java_home -v 17 2>/dev/null || true)"
    if [ -n "$H" ] && java_ok "$H/bin/java"; then J="$H/bin/java"; fi
fi
if [ -z "$J" ] && [ -x /usr/libexec/java_home ]; then
    H="$(/usr/libexec/java_home 2>/dev/null || true)"
    if [ -n "$H" ] && java_ok "$H/bin/java"; then J="$H/bin/java"; fi
fi
if [ -z "$J" ] && java_ok java; then J="java"; fi
if [ -z "$J" ]; then
    for C in /opt/homebrew/opt/openjdk/bin/java /usr/local/opt/openjdk/bin/java \
             "$HOME/.sdkman/candidates/java/current/bin/java" \
             "$HOME/.jdks"/*/bin/java \
             /Library/Java/JavaVirtualMachines/*/Contents/Home/bin/java \
             /opt/homebrew/Cellar/openjdk*/*/bin/java \
             /usr/local/Cellar/openjdk*/*/bin/java; do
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
    exec "$J" $JVM "-Xdock:name=TCraft Launcher" "-Dfile.encoding=UTF-8" "-Dtcraft.dir=$D" "-Dtcraft.exe=$0" -cp "$0:$W" tcraft.Boot "$@"
    echo "启动失败：无法执行 Java。" >&2
    exit 1
fi
exec "$J" $JVM "-Xdock:name=TCraft Launcher" "-Dfile.encoding=UTF-8" "-Dtcraft.dir=$D" "-Dtcraft.exe=$0" -jar "$0" "$@"
echo "启动失败：无法执行 Java。" >&2
exit 1
