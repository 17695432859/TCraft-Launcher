package tcraft;

public final class Memory {

    private Memory() {
    }

    // Called after bulk imports. Below 70% of the max heap a full collection
    // freezes the window for very little memory back.
    public static void trim() {
        Runtime runtime = Runtime.getRuntime();
        long max = runtime.maxMemory();
        if (max <= 0) return;
        long used = runtime.totalMemory() - runtime.freeMemory();
        if (used < max / 10 * 7) return;
        System.gc();
    }
}
