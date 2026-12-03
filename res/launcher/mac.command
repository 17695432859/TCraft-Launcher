#!/bin/sh
D="$(cd "$(dirname "$0")" && pwd)/.tcl"
J="${JAVA_HOME:+$JAVA_HOME/bin/}java"
W="$D/dependencies/libs/webp-0.2.0.jar"
JVM="-Xms8m -Xmx36m -Xss384k -XX:MaxMetaspaceSize=48m -XX:ReservedCodeCacheSize=12m -XX:MaxDirectMemorySize=16m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:CICompilerCount=2 -XX:ActiveProcessorCount=2 -XX:MaxHeapFreeRatio=10 -XX:MinHeapFreeRatio=5 -XX:-UsePerfData -Dtcl.jvmTuned=true"
if ! command -v "$J" >/dev/null 2>&1; then
    echo "未找到 Java，请安装 Java 17 或更高版本。" >&2
    exit 1
fi
if [ -f "$W" ]; then
    exec "$J" $JVM "-Xdock:name=TCraft Launcher" "-Dfile.encoding=UTF-8" "-Dtcraft.dir=$D" -cp "$0:$W" tcraft.Boot "$@"
    echo "启动失败：无法执行 Java。" >&2
    exit 1
fi
exec "$J" $JVM "-Xdock:name=TCraft Launcher" "-Dfile.encoding=UTF-8" "-Dtcraft.dir=$D" -jar "$0" "$@"
echo "启动失败：无法执行 Java。" >&2
exit 1
