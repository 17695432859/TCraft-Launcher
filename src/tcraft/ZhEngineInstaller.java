package tcraft;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ZhEngineInstaller {

    private ZhEngineInstaller() {
    }

    private static final String CDN =
            "https://cdn.jsdelivr.net/gh/Damianjiang/TCraft-Launcher@main/engine/";
    private static final String RAW =
            "https://raw.githubusercontent.com/Damianjiang/TCraft-Launcher/main/engine/";
    private static final String GHFAST =
            "https://ghfast.top/https://raw.githubusercontent.com/Damianjiang/TCraft-Launcher/main/engine/";
    private static final String GHPROXY =
            "https://gh-proxy.com/https://raw.githubusercontent.com/Damianjiang/TCraft-Launcher/main/engine/";

    private static final long MAX_ENGINE_BYTES = 4L * 1024 * 1024;
    private static final String[] SOURCE_KEYS = {"auto", "cdn", "raw", "ghfast", "ghproxy"};
    private static volatile boolean busy;
    private static volatile boolean sessionPrompted;
    private static volatile long lastAutoCheck;
    private static volatile int lastAutoNotifiedVersion;
    private static final long AUTO_CHECK_INTERVAL = 10 * 60 * 1000L;

    public static final class Manifest {
        public final int version;
        public final String file;
        public final long size;
        public final String sha256;
        public final String updated;
        public final String notes;
        public final String base;
        public final long latencyMs;

        Manifest(int version, String file, long size, String sha256,
                 String updated, String notes, String base, long latencyMs) {
            this.version = version;
            this.file = file;
            this.size = size;
            this.sha256 = sha256;
            this.updated = updated;
            this.notes = notes;
            this.base = base;
            this.latencyMs = latencyMs;
        }
    }

    public static String[] sourceNames() {
        return new String[]{
                Lang.t("自动（最快）"),
                "jsDelivr CDN",
                "GitHub Raw",
                "ghfast.top",
                "gh-proxy.com"
        };
    }

    public static int sourceIndex() {
        String key = Data.get().get("SystemEngineSource", "auto");
        for (int i = 0; i < SOURCE_KEYS.length; i++) {
            if (SOURCE_KEYS[i].equals(key)) return i;
        }
        return 0;
    }

    public static void selectSource(int index) {
        int i = Math.max(0, Math.min(SOURCE_KEYS.length - 1, index));
        Data.get().set("SystemEngineSource", SOURCE_KEYS[i]);
        Data.get().save();
    }

    private static String sourceBase(int index) {
        return switch (index) {
            case 1 -> CDN;
            case 2 -> RAW;
            case 3 -> GHFAST;
            case 4 -> GHPROXY;
            default -> null;
        };
    }

    private static List<String> bases() {
        String override = System.getProperty("tcl.engine.base", "");
        if (!override.isBlank()) {
            String one = override.trim();
            if (!one.endsWith("/")) one += "/";
            return List.of(one);
        }
        String one = sourceBase(sourceIndex());
        if (one != null) return List.of(one);
        return List.of(CDN, RAW, GHFAST, GHPROXY);
    }

    public static Manifest fetchManifest() throws IOException {
        List<String> list = bases();
        if (list.size() == 1) return fetchOne(list.get(0));
        java.util.concurrent.atomic.AtomicReference<Manifest> found =
                new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<IOException> last =
                new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.CountDownLatch latch =
                new java.util.concurrent.CountDownLatch(list.size());
        for (String base : list) {
            Http.pool().execute(() -> {
                try {
                    Manifest m = fetchOne(base);
                    // 不是“谁先返回”，而是把全部镜像测一遍，选响应最快的那个。
                    found.updateAndGet(old -> old == null || m.latencyMs < old.latencyMs ? m : old);
                } catch (IOException e) {
                    last.compareAndSet(null, e);
                } finally {
                    latch.countDown();
                }
            });
        }
        try {
            latch.await(6, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        Manifest m = found.get();
        if (m != null) return m;
        IOException e = last.get();
        throw e != null ? e : new IOException(Lang.t("无法获取引擎信息"));
    }

    private static Manifest fetchOne(String base) throws IOException {
        long started = System.nanoTime();
        String text = Http.getOnce(base + "version.txt?t=" + System.currentTimeMillis(),
                Map.of("Cache-Control", "no-cache"), 5);
        long elapsed = (System.nanoTime() - started) / 1_000_000L;
        Manifest m = parse(text, base, elapsed);
        if (m == null) throw new IOException(Lang.t("无法获取引擎信息"));
        return m;
    }

    private static Manifest parse(String text, String base, long latencyMs) {
        if (text == null || text.length() > 64 * 1024) return null;
        Properties p = new Properties();
        try {
            p.load(new java.io.StringReader(text));
        } catch (IOException e) {
            return null;
        }
        int version;
        long size;
        try {
            version = Integer.parseInt(p.getProperty("version", "0").trim());
            size = Long.parseLong(p.getProperty("size", "0").trim());
        } catch (NumberFormatException e) {
            return null;
        }
        String file = p.getProperty("file", "").trim();
        String sha = p.getProperty("sha256", "").trim().toLowerCase(Locale.ROOT);
        if (version < 1 || size < 1 || size > MAX_ENGINE_BYTES) return null;
        if (!file.matches("[A-Za-z0-9._-]{1,64}\\.gz")) return null;
        if (!sha.matches("[0-9a-f]{64}")) return null;
        return new Manifest(version, file, size, sha,
                p.getProperty("updated", "").trim(), p.getProperty("notes", "").trim(), base, latencyMs);
    }

    public static void promptIfMissing(MainWindow win) {
        if (!ZhEngine.chineseUi() || ZhEngine.installed() || sessionPrompted || busy) return;
        sessionPrompted = true;
        if (win.hasOpenModal()) {
            sessionPrompted = false;
            return;
        }
        AtomicBoolean cancelled = new AtomicBoolean();
        showLoading(win, cancelled);
        Thread thread = new Thread(() -> {
            Manifest m = null;
            String error = null;
            try {
                m = fetchManifest();
            } catch (Exception e) {
                error = message(e);
            }
            final Manifest found = m;
            final String err = error;
            Platform.runLater(() -> {
                if (cancelled.get()) return;
                win.setModalCloseHook(null);
                win.closeModal();
                showCard(win, found, err, false, null);
            });
        }, "TCL-ZhEngine-Prompt");
        thread.setDaemon(true);
        thread.start();
    }

    public static void check(MainWindow win, boolean manual) {
        check(win, manual, null, false);
    }

    public static void check(MainWindow win, boolean manual, Runnable onInstalled) {
        check(win, manual, onInstalled, false);
    }

    public static void checkSilently(MainWindow win) {
        if (win == null || !ZhEngine.chineseUi() || !ZhEngine.installed() || busy) return;
        if (win.hasOpenModal()) return;
        long now = System.currentTimeMillis();
        if (now - lastAutoCheck < AUTO_CHECK_INTERVAL) return;
        lastAutoCheck = now;
        check(win, false, null, true);
    }

    public static void resetPrompt() {
        sessionPrompted = false;
        lastAutoCheck = 0;
        lastAutoNotifiedVersion = 0;
    }

    private static void check(MainWindow win, boolean manual, Runnable onInstalled, boolean silent) {
        if (busy) {
            if (manual) win.toast(Lang.t("正在下载引擎"), "", 0);
            return;
        }
        if (manual) win.toast(Lang.t("正在检查引擎更新"), Lang.t("正在读取引擎信息…"), 0);
        Thread thread = new Thread(() -> {
            Manifest m = null;
            String error = null;
            try {
                m = fetchManifest();
            } catch (Exception e) {
                error = message(e);
            }
            final Manifest found = m;
            final String err = error;
            Platform.runLater(() -> {
                if (found == null) {
                    if (manual) {
                        win.toast(Lang.t("无法获取引擎信息"),
                                err == null ? Lang.t("网络错误") : err, 2);
                    } else if (silent) {
                        Data.get().log("自动检查中文引擎失败：" + (err == null ? "network" : err));
                    } else {
                        showCard(win, null, err, false, onInstalled);
                    }
                    return;
                }
                int local = ZhEngine.version();
                if (!ZhEngine.installed() || found.version > local) {
                    if (!manual) {
                        if (win.hasOpenModal()) return;
                        if (found.version <= lastAutoNotifiedVersion) return;
                        lastAutoNotifiedVersion = found.version;
                    }
                    showCard(win, found, null, true, onInstalled);
                } else if (manual) {
                    win.toast(Lang.t("中文引擎已是最新版本"),
                            "v" + local + " · " + kb(found.size), 1);
                }
            });
        }, "TCL-ZhEngine-Check");
        thread.setDaemon(true);
        thread.start();
    }

    private static void showLoading(MainWindow win, AtomicBoolean cancelled) {
        VBox card = new VBox(0);
        card.setPadding(new Insets(22, 22, 23, 22));
        card.setPrefWidth(430);
        card.setMinWidth(410);
        card.setBackground(Ui.fill(Theme.dialogBg, 7));
        card.setEffect(Theme.shadow(22, 4, 0.32, Theme.text));

        Label title = Ui.semi(!ZhEngine.installed() ? Lang.t("您使用的是中文") : Lang.t("下载中文搜索引擎"),
                23, Theme.accentDark);
        title.setPadding(new Insets(0, 70, 9, 7));
        Region line = Ui.line(Theme.accentDark, 2);
        line.setMaxWidth(Double.MAX_VALUE);

        Label body = Ui.label(Lang.t("正在读取引擎信息…"), 14, Theme.text);
        body.setPadding(new Insets(13, 10, 12, 7));
        ProgressBar bar = new ProgressBar(-1);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setPrefHeight(6);

        HBox actions = new HBox(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        StackPane cancel = Ui.button(Lang.t("以后再说"), Ui.BTN_NORMAL, () -> {
            cancelled.set(true);
            win.setModalCloseHook(null);
            win.closeModal();
        });
        actions.getChildren().add(cancel);

        card.getChildren().addAll(title, line, body, bar, actions);
        win.showModal(card, false);
        win.setModalCloseHook(() -> cancelled.set(true));
    }

    private static void showCard(MainWindow win, Manifest m, String error, boolean update,
                                 Runnable onInstalled) {
        if (busy) return;
        VBox card = new VBox(0);
        card.setPadding(new Insets(22, 22, 23, 22));
        card.setPrefWidth(430);
        card.setMinWidth(410);
        card.setBackground(Ui.fill(Theme.dialogBg, 7));
        card.setEffect(Theme.shadow(22, 4, 0.32, Theme.text));

        boolean missing = !ZhEngine.installed();
        String title = error != null ? Lang.t("中文搜索引擎")
                : missing ? Lang.t("您使用的是中文")
                : update ? Lang.t("更新中文引擎") : Lang.t("下载中文搜索引擎");
        Label t = Ui.semi(title, 23, error != null ? Theme.red : Theme.accentDark);
        t.setPadding(new Insets(0, 70, 9, 7));
        t.setWrapText(true);
        Region line = Ui.line(error != null ? Theme.red : Theme.accentDark, 2);
        line.setMaxWidth(Double.MAX_VALUE);

        String intro;
        if (error != null) {
            intro = Lang.t("无法获取引擎信息，请检查网络后重试。") + "\n" + error;
        } else if (missing) {
            intro = Lang.t("是否下载可用的中文引擎包？") + "\n"
                    + Lang.t("下载页支持中文搜索 Mod、整合包与资源包。") + "\n"
                    + Lang.t("引擎只保存在本地，不会写入游戏目录。") + "（" + kb(m.size) + "）";
        } else {
            intro = Lang.t("下载页支持中文搜索 Mod、整合包与资源包。") + "\n"
                    + Lang.t("引擎只保存在本地，不会写入游戏目录。") + "（" + kb(m.size) + "）";
            if (update) {
                intro = Lang.t("发现新版本") + " v" + m.version + "，"
                        + Lang.t("当前版本") + " v" + ZhEngine.version() + "。\n" + intro;
            }
        }
        Label body = Ui.label(intro, 14, Theme.text);
        body.setWrapText(true);
        body.setMaxWidth(385);
        body.setPadding(new Insets(0, 10, 0, 7));
        VBox.setMargin(body, new Insets(13, 0, 14, 0));

        ProgressBar bar = new ProgressBar(0);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setPrefHeight(6);
        bar.setVisible(false);
        bar.setManaged(false);

        Label status = Ui.label("", 12, Theme.gray2);
        status.setWrapText(true);
        status.setMaxWidth(385);
        status.setPadding(new Insets(7, 10, 0, 7));

        HBox actions = new HBox(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        StackPane cancel = Ui.button(Lang.t("以后再说"), Ui.BTN_NORMAL, () -> {
            win.setModalCloseHook(null);
            win.closeModal();
        });
        StackPane primary = error != null
                ? Ui.button(Lang.t("重试"), Ui.BTN_HIGHLIGHT, () -> {
                    win.setModalCloseHook(null);
                    win.closeModal();
                    check(win, true, onInstalled);
                })
                : Ui.button(missing ? Lang.t("下载引擎") : update ? Lang.t("更新") : Lang.t("开始下载"),
                        Ui.BTN_HIGHLIGHT, () -> {
                });
        actions.getChildren().addAll(primary, cancel);

        card.getChildren().addAll(t, line, body, bar, status, actions);
        win.showModal(card, false);

        if (error == null) {
            AtomicBoolean cancelled = new AtomicBoolean();
            win.setModalCloseHook(() -> cancelled.set(true));
            primary.setOnMouseClicked(e -> {
                e.consume();
                if (busy) return;
                primary.setDisable(true);
                setText(cancel, Lang.t("取消"));
                bar.setVisible(true);
                bar.setManaged(true);
                bar.setProgress(0);
                status.setText(Lang.t("正在下载引擎…"));
                start(win, m, bar, status, primary, cancel, cancelled, onInstalled);
            });
        }
    }

    private static void start(MainWindow win, Manifest m, ProgressBar bar, Label status,
                              StackPane primary, StackPane cancel, AtomicBoolean cancelled,
                              Runnable onInstalled) {
        busy = true;
        Thread thread = new Thread(() -> {
            Path part = ZhEngine.dir().resolve(m.file + ".part");
            IOException last = null;
            try {
                Files.createDirectories(ZhEngine.dir());
                Platform.runLater(() -> status.setText(Lang.t("正在测速引擎源…")));
                String fastest = fastestFileBase(m);
                List<String> urls = new ArrayList<>();
                urls.add(fastest + m.file + "?v=" + m.version);
                for (String base : bases()) {
                    String url = base + m.file + "?v=" + m.version;
                    if (!urls.contains(url)) urls.add(url);
                }
                for (String url : urls) {
                    if (cancelled.get()) throw new IOException(Lang.t("已取消"));
                    try {
                        downloadOne(url, part, m, bar, status, cancelled);
                        verify(part, m);
                        moveData(part);
                        writeMeta(m);
                        PageDownload.clearAllResourceCache();
                        last = null;
                        break;
                    } catch (IOException e) {
                        last = e;
                        Files.deleteIfExists(part);
                    }
                }
                if (last != null) throw last;
                // 先关弹窗，词库索引放到后台建，避免“已就绪”提示后整窗卡住
                Platform.runLater(() -> {
                    busy = false;
                    win.setModalCloseHook(null);
                    win.closeModal();
                    win.toast(Lang.t("中文引擎已就绪"),
                            Lang.t("正在后台建立词库索引…"), 1);
                });
                ZhEngine.reloadAsync(() -> Platform.runLater(() -> {
                    win.toast(Lang.t("中文引擎已加载"),
                            "v" + m.version + " · " + Lang.tf("%d 个词条 · %d 个项目",
                                    ZhEngine.termCount(), ZhEngine.projectCount()), 1);
                    if (onInstalled != null) onInstalled.run();
                }));
            } catch (Exception e) {
                try {
                    Files.deleteIfExists(part);
                } catch (IOException ignored) {
                }
                final String msg = cancelled.get() ? Lang.t("已取消") : message(e);
                Platform.runLater(() -> {
                    busy = false;
                    bar.setVisible(false);
                    bar.setManaged(false);
                    status.setText(msg);
                    status.setTextFill(Theme.red);
                    primary.setDisable(false);
                    setText(primary, Lang.t("重试"));
                    setText(cancel, Lang.t("关闭"));
                    win.setModalCloseHook(null);
                });
            }
        }, "TCL-ZhEngine-Download");
        thread.setDaemon(true);
        thread.start();
    }

    private static void setText(StackPane pane, String text) {
        for (javafx.scene.Node n : pane.getChildrenUnmodifiable()) {
            if (n instanceof Label label) {
                label.setText(text);
                return;
            }
        }
    }

    private static void moveData(Path part) throws IOException {
        try {
            Files.move(part, ZhEngine.dataFile(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(part, ZhEngine.dataFile(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String fastestFileBase(Manifest m) {
        List<String> list = bases();
        if (list.size() <= 1) return m.base;
        java.util.concurrent.atomic.AtomicReference<String> best =
                new java.util.concurrent.atomic.AtomicReference<>(m.base);
        java.util.concurrent.atomic.AtomicLong bestMs =
                new java.util.concurrent.atomic.AtomicLong(Long.MAX_VALUE);
        java.util.concurrent.CountDownLatch latch =
                new java.util.concurrent.CountDownLatch(list.size());
        for (String base : list) {
            Http.pool().execute(() -> {
                String url = base + m.file + "?v=" + m.version;
                long started = System.nanoTime();
                try (Http.Body body = Http.openOnce(url, Duration.ofSeconds(6), 0, 16383)) {
                    byte[] buf = new byte[8192];
                    int read = 0;
                    while (read < 16384) {
                        int n = body.in.read(buf, 0, Math.min(buf.length, 16384 - read));
                        if (n < 0) break;
                        read += n;
                    }
                    long ms = (System.nanoTime() - started) / 1_000_000L;
                    if (read > 0 && ms < bestMs.get()) {
                        bestMs.set(ms);
                        best.set(base);
                    }
                } catch (IOException ignored) {
                    // 单个源测速失败不阻断，继续等其他源
                } finally {
                    latch.countDown();
                }
            });
        }
        try {
            latch.await(7, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return best.get();
    }

    private static void downloadOne(String url, Path part, Manifest m, ProgressBar bar,
                                    Label status, AtomicBoolean cancelled) throws IOException {
        Http.Body body = Http.openOnce(url, Duration.ofSeconds(30));
        try (InputStream in = body.in; OutputStream out = Files.newOutputStream(part)) {
            byte[] buf = new byte[16384];
            long read = 0;
            long total = m.size > 0 ? m.size : body.length;
            long lastUi = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cancelled.get()) throw new IOException(Lang.t("已取消"));
                out.write(buf, 0, n);
                read += n;
                if (read > MAX_ENGINE_BYTES) throw new IOException(Lang.t("引擎文件过大"));
                if (read - lastUi >= 32768 || read == total) {
                    lastUi = read;
                    final double progress = total > 0 ? Math.min(1.0, (double) read / total) : -1;
                    final String text = total > 0
                            ? (read / 1024) + " / " + (total / 1024) + " KB"
                            : (read / 1024) + " KB";
                    Platform.runLater(() -> {
                        bar.setProgress(progress);
                        status.setText(text);
                    });
                }
            }
            if (total > 0 && read != total) throw new IOException(Lang.t("下载不完整"));
        }
    }

    private static void verify(Path file, Manifest m) throws IOException {
        long size = Files.size(file);
        if (size != m.size) throw new IOException(Lang.t("文件大小不符"));
        String hash = sha256(file);
        if (!hash.equals(m.sha256)) throw new IOException(Lang.t("文件校验失败"));
    }

    private static void writeMeta(Manifest m) throws IOException {
        String text = "version=" + m.version + "\n"
                + "file=" + m.file + "\n"
                + "size=" + m.size + "\n"
                + "sha256=" + m.sha256 + "\n"
                + "updated=" + m.updated + "\n"
                + "notes=" + m.notes.replace("\n", " ") + "\n";
        Path tmp = ZhEngine.dir().resolve("meta.txt.part");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, ZhEngine.metaFile(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, ZhEngine.metaFile(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String sha256(Path file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 unavailable", e);
        }
    }

    private static String kb(long bytes) {
        return ((bytes + 1023) / 1024) + " KB";
    }

    private static String message(Throwable t) {
        String m = t == null ? null : t.getMessage();
        if (m == null || m.isBlank()) {
            if (t instanceof HttpTimeoutException) return Lang.t("连接超时");
            return Lang.t("网络错误");
        }
        return m;
    }
}
