package tcraft;

public final class Memory {

    private Memory() {
    }

    // 大批导入后调用。阈值抬到七成：界面交互时碰不到 System.gc，
    // 免得为省一点内存换来一次整窗冻结（这正是"用着用着卡一下"的常见来源）。
    public static void trim() {
        Runtime runtime = Runtime.getRuntime();
        long max = runtime.maxMemory();
        if (max <= 0) return;
        long used = runtime.totalMemory() - runtime.freeMemory();
        if (used < max / 10 * 7) return;
        System.gc();
    }
}
