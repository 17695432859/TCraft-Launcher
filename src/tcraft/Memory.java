package tcraft;

public final class Memory {

    private Memory() {
    }

    // Called after bulk imports. A 70% threshold keeps System.gc out of normal interaction,
    // where saving a few MB costs a full window freeze.
    public static void trim() {
        Runtime runtime = Runtime.getRuntime();
        long max = runtime.maxMemory();
        if (max <= 0) return;
        long used = runtime.totalMemory() - runtime.freeMemory();
        if (used < max / 10 * 7) return;
        System.gc();
    }
}
