package tcraft;

import javafx.animation.AnimationTimer;

// Runtime jank guard. Samples frame intervals only after the first screen settles and after
// page switches, then drops page transitions and scroll-time shadows on sustained misses.
// Layout, colors, fonts and resting shadows are left alone.
final class Jank {

    // First frame, intro animation and first layout are always slow, do not sample them
    private static final long WARMUP_MS = 2600;
    // A frame longer than this counts as missed (16.7ms at 60Hz)
    private static final long SLOW_FRAME_MS = 34;
    // Settle every 24 frames so a single stray frame cannot degrade anything
    private static final int WINDOW_FRAMES = 24;
    private static final double SLOW_RATIO = 0.34;
    private static final int BAD_WINDOWS = 3;
    // Stop the timer after this long when nothing goes wrong, an idle pulse costs frames
    private static final long WATCH_MS = 6000;

    private static volatile boolean degraded;
    private static AnimationTimer timer;
    private static boolean installed;
    private static long warmUntil;
    private static long watchUntil;
    private static long prevFrame;
    private static long frames;
    private static long slowFrames;
    private static int badWindows;
    private static String report = "";

    private Jank() {
    }

    static boolean degraded() {
        return degraded;
    }

    static synchronized void install() {
        if (installed) return;
        installed = true;
        warmUntil = System.currentTimeMillis() + WARMUP_MS;
        watch(WATCH_MS);
    }

    // Start or extend an observation window; page switches open a short one because they miss most
    static synchronized void watch(long millis) {
        // Nothing is sampled before install(), the first screen would always look like jank
        if (!installed || degraded) return;
        watchUntil = Math.max(watchUntil, System.currentTimeMillis() + Math.max(800, millis));
        if (timer != null) return;
        prevFrame = 0;
        frames = 0;
        slowFrames = 0;
        badWindows = 0;
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                sample(now);
            }
        };
        timer.start();
    }

    private static void sample(long now) {
        long wall = System.currentTimeMillis();
        if (wall > watchUntil) {
            stopTimer();
            return;
        }
        if (wall < warmUntil) {
            // Rebase on every frame during the intro so the first one is not counted as missed
            prevFrame = now;
            return;
        }
        if (prevFrame != 0) {
            long dt = (now - prevFrame) / 1_000_000L;
            if (dt > 0) {
                frames++;
                if (dt >= SLOW_FRAME_MS) slowFrames++;
                if (frames >= WINDOW_FRAMES) settle();
            }
        }
        prevFrame = now;
    }

    private static void settle() {
        double ratio = frames <= 0 ? 0 : (double) slowFrames / frames;
        if (ratio >= SLOW_RATIO) {
            badWindows++;
        } else if (badWindows > 0) {
            // Fade a stored bad window out so one hiccup cannot latch the guard on
            badWindows--;
        }
        report = String.format(java.util.Locale.ROOT, "%.0f%% 帧超时（%d/%d）",
                ratio * 100, slowFrames, frames);
        frames = 0;
        slowFrames = 0;
        if (badWindows >= BAD_WINDOWS) degrade();
    }

    private static void degrade() {
        degraded = true;
        stopTimer();
        try {
            Data.get().log("卡顿优化：连续掉帧（" + report
                    + "），已关闭页面过渡动画与滚动期阴影。可在 config.properties 里"
                    + "设置 SystemJankGuard=false 关闭该优化。");
        } catch (Throwable ignored) {
        }
    }

    private static void stopTimer() {
        if (timer == null) return;
        timer.stop();
        timer = null;
        prevFrame = 0;
        frames = 0;
        slowFrames = 0;
        badWindows = 0;
    }
}
