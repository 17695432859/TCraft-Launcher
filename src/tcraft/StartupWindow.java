package tcraft;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

// Shown on first launch and whenever runtime libraries must be fetched.
public final class StartupWindow {

    private static final int W = 460;
    private static final int H = 170;
    // 60 fps keeps the bar and the shimmer smooth without burning CPU.
    private static final int FRAME_MS = 16;
    private static final int SHIMMER_MS = 1400;
    private static final Color CARD = new Color(0xfb, 0xfb, 0xfb);
    private static final Color EDGE = new Color(0xe3, 0xe6, 0xea);
    private static final Color ACCENT = new Color(0x13, 0x70, 0xf3);
    private static final Color SHIMMER = new Color(0x6a, 0xa6, 0xf8);
    private static final Color TEXT = new Color(0x34, 0x3d, 0x4a);
    private static final Color GRAY = new Color(0x73, 0x73, 0x73);
    private static final Color FAINT = new Color(0x8c, 0x8c, 0x8c);
    private static final Color TRACK = new Color(0xe6, 0xe8, 0xeb);
    private static final String UI_FONT = uiFontFamily();
    private static final Font FONT_LOGO = new Font(UI_FONT, Font.BOLD, 20);
    private static final Font FONT_TITLE = new Font(UI_FONT, Font.BOLD, 17);
    private static final Font FONT_STATUS = new Font(UI_FONT, Font.PLAIN, 12);
    private static final Font FONT_PCT = new Font(UI_FONT, Font.PLAIN, 11);

    private static String uiFontFamily() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("mac") || os.contains("darwin")) return "PingFang SC";
        if (os.contains("windows")) return "Microsoft YaHei UI";
        return "Noto Sans CJK SC";
    }

    private final Window window;
    private final Panel panel;
    // Whole card is composed off screen, painting only blits it.
    private final BufferedImage frame;
    private final Image logo;
    private final FontMetrics fmStatus;
    private final FontMetrics fmPct;
    private final long openedAt = System.currentTimeMillis();
    private Timer timer;

    // AWT 文案创建时取语言
    private volatile String status = Lang.t("准备 TCL 启动器中…");
    private volatile String detail = "";
    private volatile int target = -1;
    private volatile boolean creep;
    private volatile boolean closed;

    // Animation state, only touched on the EDT.
    private double goal;
    private double shown;
    private int applied = -1;
    private boolean idle;
    private long clock;

    private long downloadStartMs;
    private long downloadLastMs;
    private volatile double speedMb;

    private StartupWindow() {
        frame = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D scratch = frame.createGraphics();
        scratch.setFont(FONT_STATUS);
        fmStatus = scratch.getFontMetrics();
        scratch.setFont(FONT_PCT);
        fmPct = scratch.getFontMetrics();
        scratch.dispose();
        logo = scaledLogo();
        panel = new Panel();
        window = new Window((java.awt.Frame) null);
        window.setBackground(CARD);
        window.add(panel);
        window.setSize(W, H);
        window.setLocationRelativeTo(null);
        window.setAlwaysOnTop(true);
        window.setFocusableWindowState(false);
        try {
            window.setShape(new RoundRectangle2D.Float(0, 0, W, H, 26, 26));
        } catch (Exception ignored) {
            // square window when shaping is unavailable
        }
        render();
        window.setVisible(true);
        timer = new Timer(FRAME_MS, e -> tick());
        timer.setCoalesce(true);
        timer.start();
    }

    public static StartupWindow open() {
        try {
            if (Shell.mac()) return new StartupWindow(true); // macOS 不起 AWT 窗 防双 toolkit 抢 NSApplication
            if (java.awt.GraphicsEnvironment.isHeadless()) return new StartupWindow(true);
            StartupWindow[] box = new StartupWindow[1];
            javax.swing.SwingUtilities.invokeAndWait(() -> box[0] = new StartupWindow());
            return box[0] != null ? box[0] : new StartupWindow(true);
        } catch (Throwable t) {
            Log.error("[" + java.time.LocalDateTime.now().toLocalTime().withNano(0) + "] 加载窗不可用：" + t);
            return new StartupWindow(true);
        }
    }

    private StartupWindow(boolean headless) {
        window = null;
        panel = null;
        frame = null;
        logo = null;
        fmStatus = null;
        fmPct = null;
    }

    public static StartupWindow none() {
        return new StartupWindow(true);
    }

    public boolean isShowing() {
        return window != null && window.isShowing();
    }

    public void setIndeterminate(String text) {
        status = Lang.t(text == null ? "" : text);
        detail = "";
        creep = false;
        target = -1;
        repaint();
    }

    public void setStatus(String text, int value) {
        status = Lang.t(text == null ? "" : text);
        detail = "";
        creep = false;
        target = Math.max(0, Math.min(100, value));
        repaint();
    }

    // Keeps the bar moving while another JVM finishes the handoff.
    public void setCreep(String text) {
        status = Lang.t(text == null ? "" : text);
        detail = "";
        if (target < 88) target = 88;
        creep = true;
        repaint();
    }

    public void setDownload(long done, long total, String text) {
        applyDownload(text, done, total, total > 0 ? (int) Math.min(99, done * 100 / total) : -1);
    }

    // percent 是总进度
    public void setDownload(String text, long done, long total, int overallPercent) {
        applyDownload(text, done, total, overallPercent);
    }

    private void applyDownload(String text, long done, long total, int overallPercent) {
        long now = System.currentTimeMillis();
        if (downloadStartMs == 0) downloadStartMs = now;
        if (now - downloadLastMs >= 200) {
            double secs = Math.max(0.001, (now - downloadStartMs) / 1000.0);
            double avg = done / secs / 1048576.0;
            speedMb = speedMb <= 0 ? avg : speedMb * 0.7 + avg * 0.3;
            downloadLastMs = now;
        }
        StringBuilder d = new StringBuilder();
        if (total > 0) {
            d.append(String.format(java.util.Locale.ROOT, "%.1f / %.1f MB", done / 1048576.0, total / 1048576.0));
            d.append("  ").append(done * 100 / Math.max(1, total)).append('%');
        } else {
            d.append(String.format(java.util.Locale.ROOT, Lang.t("已下载 %.1f MB"), done / 1048576.0));
        }
        if (speedMb > 0) d.append(String.format(java.util.Locale.ROOT, "  %.1f MB/s", speedMb));
        detail = d.toString();
        status = Lang.t(text == null ? "" : text);
        creep = false;
        target = overallPercent < 0 ? -1 : Math.max(0, Math.min(100, overallPercent));
        repaint();
    }

    public void close() {
        if (closed) return;
        closed = true;
        Timer anim = timer;
        if (anim != null) {
            if (SwingUtilities.isEventDispatchThread()) anim.stop();
            else SwingUtilities.invokeLater(anim::stop);
        }
        if (window == null) return;
        long wait = 300 - (System.currentTimeMillis() - openedAt);
        Runnable dispose = () -> java.awt.EventQueue.invokeLater(() -> {
            // AWT operations must run on EDT
            try {
                window.setAlwaysOnTop(false);
                window.setVisible(false);
                window.dispose();
            } catch (Exception ignored) {
            }
        });
        if (wait <= 0) {
            dispose.run();
        } else {
            Thread t = new Thread(() -> {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException ignored) {
                }
                dispose.run();
            }, "TCL-StartupClose");
            t.setDaemon(true);
            t.start();
        }
    }

    private void repaint() {
        Panel p = panel;
        if (p != null && !closed) p.repaint();
    }

    // Runs on the EDT; only the frames that change anything are painted.
    private void tick() {
        if (closed || panel == null) return;
        clock = System.currentTimeMillis();
        int want = target;
        if (want < 0) {
            applied = -1;
            panel.repaint();
            return;
        }
        if (want != applied) {
            applied = want;
            goal = want;
            idle = false;
        }
        if (creep) goal = Math.min(99, goal + Math.max(0.06, (99 - goal) * 0.02));
        double delta = goal - shown;
        if (Math.abs(delta) < 0.1) {
            shown = goal;
            if (!idle) {
                idle = true;
                panel.repaint();
            }
            return;
        }
        idle = false;
        shown += delta * 0.25;
        panel.repaint();
    }

    private void render() {
        if (frame == null) return;
        Graphics2D g2 = frame.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setColor(CARD);
        g2.fillRect(0, 0, W, H);
        g2.setColor(EDGE);
        g2.draw(new RoundRectangle2D.Float(0, 0, W - 1, H - 1, 26, 26));

        if (logo != null) {
            g2.drawImage(logo, 26, 49, 72, 72, null);
        } else {
            g2.setColor(ACCENT);
            g2.fillRoundRect(26, 49, 72, 72, 16, 16);
            g2.setColor(Color.WHITE);
            g2.setFont(FONT_LOGO);
            g2.drawString("TCL", 42, 92);
        }

        g2.setColor(TEXT);
        g2.setFont(FONT_TITLE);
        g2.drawString("TCraft Launcher", 116, 46);

        int value = target < 0 ? -1 : (int) Math.round(shown);
        g2.setColor(GRAY);
        g2.setFont(FONT_STATUS);
        g2.drawString(clip(status, 250, fmStatus), 116, 75);
        if (value >= 0) {
            g2.setFont(FONT_PCT);
            String p = value + "%";
            g2.drawString(p, 116 + 318 - fmPct.stringWidth(p), 75);
        }
        if (detail != null && !detail.isEmpty()) {
            g2.setColor(FAINT);
            g2.setFont(FONT_PCT);
            g2.drawString(clip(detail, 330, fmPct), 116, 91);
        }

        int x = 116, y = 101, w = 318, h = 8;
        g2.setColor(TRACK);
        g2.fill(new RoundRectangle2D.Double(x, y, w, h, h, h));
        if (value >= 0) {
            double fill = Math.min(w, w * shown / 100.0);
            if (fill > 0.6) {
                g2.setColor(ACCENT);
                g2.fill(new RoundRectangle2D.Double(x, y, fill, h, h, h));
            }
        } else {
            // Sub pixel sweep: the block glides instead of stepping a pixel per frame.
            double span = 96;
            double phase = (clock % SHIMMER_MS) / (double) SHIMMER_MS;
            double bx = x - span + (w + span) * phase;
            double left = Math.max(x, bx);
            double right = Math.min(x + w, bx + span);
            if (right > left) {
                g2.setColor(SHIMMER);
                g2.fill(new RoundRectangle2D.Double(left, y, right - left, h, h, h));
            }
        }
        g2.dispose();
    }

    private Image scaledLogo() {
        try (InputStream in = StartupWindow.class.getResourceAsStream("/res/images/Splash.png")) {
            if (in == null) return null;
            BufferedImage src = ImageIO.read(in);
            if (src == null) return null;
            // 2x source stays sharp on scaled displays.
            BufferedImage out = new BufferedImage(144, 144, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = out.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.drawImage(src, 0, 0, 144, 144, null);
            g2.dispose();
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static String clip(String text, int width, FontMetrics fm) {
        if (text == null || fm == null) return "";
        if (fm.stringWidth(text) <= width) return text;
        int avg = Math.max(1, fm.stringWidth(text) / text.length());
        int keep = Math.max(1, (width - fm.stringWidth("…")) / avg);
        if (keep >= text.length()) keep = text.length() - 1;
        return text.substring(0, keep) + "…";
    }

    private final class Panel extends java.awt.Panel {
        private static final long serialVersionUID = 1L;

        // No background clear: the card covers the whole window.
        @Override
        public void update(Graphics g) {
            paint(g);
        }

        @Override
        public void paint(Graphics g) {
            if (frame == null) return;
            render();
            g.drawImage(frame, 0, 0, null);
        }
    }
}
