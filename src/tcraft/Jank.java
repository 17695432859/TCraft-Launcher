package tcraft;

import javafx.animation.AnimationTimer;

// Samples frame intervals only after the first screen settles and after page swaps.
// Three bad windows in a row turn off page transitions and scroll-time shadows.
// Static styling, colors and shadows stay untouched.
final class Jank {

    // first screen, intro animation and first layout are always slow
    private static final long WARMUP_MS = 2600;
    // 60 Hz is about 16.7 ms per frame, so 34 ms means a dropped frame
    private static final long SLOW_FRAME_MS = 34;
    // one slow frame must not degrade anything
    private static final int WINDOW_FRAMES = 24;
    private static final double SLOW_RATIO = 0.34;
    private static final int BAD_WINDOWS = 3;
    // stop sampling when nothing goes wrong, so the timer does not run forever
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

    // last sampling result, written to the log when tcl.time is set
    static String report() {
        return report;
    }

    static synchronized void install() {
        if (installed) return;
        installed = true;
        warmUntil = System.currentTimeMillis() + WARMUP_MS;
        watch(WATCH_MS);
    }

    // restart or extend a sampling window; page swaps drop frames most often
    static synchronized void watch(long millis) {
        // no sampling before install, the first layout would always look bad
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
            // re-align the baseline during the intro, the first frame is not a drop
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
            // let an isolated bad window fade instead of latching on one hiccup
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
