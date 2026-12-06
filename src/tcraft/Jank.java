package tcraft;

import javafx.animation.AnimationTimer;

/**
 * 运行期卡顿守卫。
 *
 * <p>只在「首屏稳定后」和「切页之后」这两段真正容易掉帧的时间窗里采样帧间隔，
 * 连续掉帧才判定为卡顿，然后把页面过渡动画和滚动期的临时阴影关掉。
 * 布局、配色、字体、阴影这些静态外观一律不动。</p>
 */
final class Jank {

    // 首屏、入场动画、首次布局必然慢，这段时间不采样
    private static final long WARMUP_MS = 2600;
    // 单帧超过这个值按掉帧算（60Hz 下一帧约 16.7ms）
    private static final long SLOW_FRAME_MS = 34;
    // 每 24 帧结算一次，偶发一帧不降级
    private static final int WINDOW_FRAMES = 24;
    private static final double SLOW_RATIO = 0.34;
    private static final int BAD_WINDOWS = 3;
    // 没出问题时最长观察这么久就停表，避免常驻抢脉动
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

    /** 诊断用：最近一次采样结果，调试模式下写进日志 */
    static String report() {
        return report;
    }

    static synchronized void install() {
        if (installed) return;
        installed = true;
        warmUntil = System.currentTimeMillis() + WARMUP_MS;
        watch(WATCH_MS);
    }

    /**
     * 开始（或延长）一段观察窗口。切页后帧率是最容易掉的地方，页面切换时再开一小段。
     */
    static synchronized void watch(long millis) {
        // 首屏还没稳定（install 之前）不采样，否则必然误判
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
            // 入场动画期间重新对齐基准，别把首帧算进掉帧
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
            // 偶发窗口慢慢冲淡，别一次抖动就锁死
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
