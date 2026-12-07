package tcraft;

/**
 * 运行期渲染能力判断。软件渲染下阴影、模糊和整页转场会成倍放大重绘量，
 * 这些装饰直接跳过。
 */
final class Performance {

    private static volatile boolean checked;
    private static volatile boolean lowEnd;

    private Performance() {
    }

    static boolean lowEnd() {
        if (checked) return lowEnd;
        synchronized (Performance.class) {
            if (checked) return lowEnd;
            lowEnd = detect();
            checked = true;
            return lowEnd;
        }
    }

    private static boolean detect() {
        if (Boolean.getBoolean("tcl.lowMemory")) return true;
        String order = System.getProperty("prism.order", "").toLowerCase(java.util.Locale.ROOT);
        if (order.contains("sw")) return true;
        try {
            Class<?> type = Class.forName("com.sun.prism.GraphicsPipeline");
            Object pipeline = type.getMethod("getPipeline").invoke(null);
            if (pipeline != null) {
                String name = pipeline.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
                return name.startsWith("sw");
            }
        } catch (Throwable ignored) {
            // 非 Windows 或裁剪运行库时退回配置判断
        }
        return false;
    }

    // Measured jank or a low-end machine. Only gates transitions and scroll-time shadows,
    // static look still follows lowEnd so the page renders the same.
    static boolean struggling() {
        return lowEnd() || Jank.degraded();
    }
}
