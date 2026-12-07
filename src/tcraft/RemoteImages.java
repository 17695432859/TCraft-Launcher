package tcraft;

import javafx.application.Platform;
import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Stream;

public final class RemoteImages {

    private RemoteImages() {
    }

    private static final Map<String, Image> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Long> ACCESSED = new ConcurrentHashMap<>();
    private static final Map<String, Long> FAILED = new ConcurrentHashMap<>();
    private static final Map<String, List<Consumer<Image>>> WAITERS = new ConcurrentHashMap<>();
    private static final Map<String, Path> FILE_CACHE = new ConcurrentHashMap<>();

    // Thumbnail IO runs on its own pool instead of competing with download traffic
    private static final java.util.concurrent.ExecutorService IMAGE_POOL =
            java.util.concurrent.Executors.newFixedThreadPool(4, r -> {
                Thread t = new Thread(r, "TCL-Image");
                t.setDaemon(true);
                return t;
            });

    private static volatile Path diskDir;
    private static volatile boolean diskChecked;

    public static void resetCacheDir() {
        diskDir = null;
        diskChecked = false;
        FILE_CACHE.clear();
    }

    private static final long RETRY_AFTER_MS = 8_000;
    private static final int MEMORY_LIMIT = 96;
    private static final long CACHE_BUDGET_BYTES = 3L * 1024 * 1024;
    private static final long CACHE_TARGET_BYTES = 2L * 1024 * 1024;
    private static final int IDLE_LIMIT = 48;
    private static final long IDLE_BUDGET_BYTES = 1536L * 1024;
    private static final int MAX_DECODE_PX = 96;
    private static long cacheBytes;

    public static Image cached(String url, double size) {
        if (url == null) return null;
        String k = key(url, size);
        Image img = CACHE.get(k);
        if (img != null) ACCESSED.put(k, System.currentTimeMillis());
        return img;
    }

    // A fixed-size icon box that swaps in a remote thumbnail when it arrives.
    public static javafx.scene.Node imageNode(String url, double size, double radius) {
        String u = url == null ? "" : url.trim();
        javafx.scene.layout.StackPane box = new javafx.scene.layout.StackPane();
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setBackground(Ui.fill(Theme.halfWhite, radius));
        if (!u.startsWith("http")) {
            box.getChildren().add(Ui.image(u.isEmpty() ? "NoIcon.png" : u, size, size, true));
            return box;
        }
        Image cached = cached(u, size);
        if (cached != null) {
            box.getChildren().add(view(cached, size));
            return box;
        }
        box.getChildren().add(Ui.image("NoIcon.png", size, size, true));
        load(u, size, img -> {
            if (img != null) box.getChildren().setAll(view(img, size));
        });
        return box;
    }

    private static javafx.scene.image.ImageView view(Image img, double size) {
        javafx.scene.image.ImageView iv = new javafx.scene.image.ImageView(img);
        iv.setFitWidth(size);
        iv.setFitHeight(size);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        return iv;
    }

    // 切源后清失败记录
    public static void clearFailures() {
        FAILED.clear();
    }

    public static boolean failed(String url) {
        if (url == null) return false;
        Long value = FAILED.get(url);
        if (value == null) return false;
        long until = value;
        if (until == Long.MAX_VALUE) return true;
        if (System.currentTimeMillis() >= until) {
            FAILED.remove(url);
            return false;
        }
        return true;
    }

    public static void load(String url, double decodeSize, Consumer<Image> callback) {
        if (url == null || url.isEmpty()) {
            fire(callback, null);
            return;
        }
        String k = key(url, decodeSize);
        Image cached = CACHE.get(k);
        if (cached != null) {
            ACCESSED.put(k, System.currentTimeMillis());
            fire(callback, cached);
            return;
        }
        // page rebuild may retry, but permanent failures (404) do not
        Long failedUntil = FAILED.get(url);
        if (failedUntil != null && failedUntil != Long.MAX_VALUE) FAILED.remove(url);
        // compute 保证原子
        List<Consumer<Image>> waiters = WAITERS.compute(k, (kk, list) -> {
            if (list == null) list = new CopyOnWriteArrayList<>();
            list.add(callback);
            return list;
        });
        if (waiters.size() > 1) return;

        final int px = decodePx(decodeSize);
        attemptLoad(url, k, px, 0);
    }

    private static final int MAX_RETRY = 3;

    private static CompletableFuture<byte[]> fetchCandidates(String url) {
        return fetchCandidate(url, 0);
    }

    private static CompletableFuture<byte[]> fetchCandidate(String url, int index) {
        List<String> list = Mirrors.images(url);
        if (list.isEmpty()) {
            return CompletableFuture.failedFuture(new java.io.IOException("没有可用地址"));
        }
        if (index >= list.size()) {
            return CompletableFuture.failedFuture(new java.io.IOException("全部地址都失败"));
        }
        String candidate = list.get(index);
        return Http.getBytesOnce(candidate, candidate.equals(url) ? 3 : 8)
                .exceptionallyCompose(e -> {
                    return fetchCandidate(url, index + 1);
                });
    }

    private static void attemptLoad(String url, String key, int px, int attempt) {
        CompletableFuture
                .supplyAsync(() -> readDisk(url), IMAGE_POOL)
                .thenCompose(disk -> {
                    if (disk != null && disk.length > 0) {
                        return CompletableFuture.completedFuture(Map.entry(disk, Boolean.TRUE));
                    }
                    return fetchCandidates(url).thenApply(downloaded -> {
                        writeDisk(url, downloaded);
                        return Map.entry(downloaded, Boolean.FALSE);
                    });
                })
                .whenComplete((entry, err) -> {
                    byte[] bytes = entry == null ? null : entry.getKey();
                    boolean fromDisk = entry != null && entry.getValue();
                    Image img = null;
                    if (err == null && bytes != null && bytes.length > 0) {
                        img = decode(bytes, px);
                    }
                    if (img == null) {
                        if (fromDisk) {
                            // 坏图留在缓存不会恢复
                            try {
                                Files.deleteIfExists(fileOf(url));
                            } catch (Exception ignored) {
                            }
                        }
                        // 缺库直接占位
                        boolean noDecoder = bytes != null && isWebp(bytes) && webpUnavailable;
                        boolean permanent = Http.isPermanentFailure(err)
                                || (bytes == null && err == null);
                        if (noDecoder) {
                            FAILED.put(url, System.currentTimeMillis() + RETRY_AFTER_MS);
                        } else if (!permanent && attempt < MAX_RETRY) {
                            // 网络抖动先自动重试
                            long delay = 600L * (attempt + 1) * (attempt + 1);
                            CompletableFuture.delayedExecutor(delay, java.util.concurrent.TimeUnit.MILLISECONDS)
                                    .execute(() -> attemptLoad(url, key, px, attempt + 1));
                            return;
                        }
                        // 4xx 永久失败 其余冷却 30s
                        FAILED.put(url, permanent ? Long.MAX_VALUE
                                : System.currentTimeMillis() + RETRY_AFTER_MS);
                    } else {
                        FAILED.remove(url);
                        synchronized (CACHE) {
                            Image old = CACHE.put(key, img);
                            if (old != null) cacheBytes -= imageBytes(old);
                            cacheBytes += imageBytes(img);
                            trimCacheLocked();
                        }
                        ACCESSED.put(key, System.currentTimeMillis());
                    }
                    if (FAILED.size() > 2000) trimFailed();
                    final Image result = img;
                    List<Consumer<Image>> pending = WAITERS.remove(key);
                    if (pending == null) return;
                    Platform.runLater(() -> {
                        for (Consumer<Image> cb : pending) cb.accept(result);
                    });
                });
    }

    private static Path dir() {
        Path d = diskDir;
        if (d != null) return d;
        try {
            d = Data.get().cacheDir().resolve("images");
            Files.createDirectories(d);
        } catch (Exception e) {
            d = null;
        }
        diskDir = d;
        if (!diskChecked) {
            diskChecked = true;
            prune(d);
        }
        return d;
    }

    private static Path fileOf(String url) {
        Path known = FILE_CACHE.get(url);
        if (known != null) return known;
        Path d = dir();
        if (d == null) return null;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] hash = md.digest(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Path f = d.resolve(java.util.HexFormat.of().formatHex(hash));
            if (FILE_CACHE.size() > 4096) FILE_CACHE.clear();
            FILE_CACHE.put(url, f);
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private static long imageBytes(Image img) {
        if (img == null) return 0;
        double w = img.getWidth();
        double h = img.getHeight();
        return w > 0 && h > 0 ? (long) (w * h * 4) : 0;
    }

    private static void trimCacheLocked() {
        if (CACHE.size() <= MEMORY_LIMIT && cacheBytes <= CACHE_BUDGET_BYTES) return;
        trimCacheToLocked(MEMORY_LIMIT * 3 / 4, CACHE_TARGET_BYTES);
    }

    private static void trimCacheToLocked(int maxCount, long maxBytes) {
        if (CACHE.size() <= maxCount && cacheBytes <= maxBytes) return;
        List<String> keys = new java.util.ArrayList<>(CACHE.keySet());
        keys.sort(java.util.Comparator.comparingLong(k -> ACCESSED.getOrDefault(k, 0L)));
        for (String k : keys) {
            if (CACHE.size() <= maxCount && cacheBytes <= maxBytes) break;
            Image old = CACHE.remove(k);
            if (old != null) cacheBytes -= imageBytes(old);
            ACCESSED.remove(k);
        }
    }

    public static void trimMemory() {
        synchronized (CACHE) {
            trimCacheToLocked(IDLE_LIMIT, IDLE_BUDGET_BYTES);
        }
    }

    private static void trimFailed() {
        long now = System.currentTimeMillis();
        FAILED.entrySet().removeIf(e -> e.getValue() != Long.MAX_VALUE && e.getValue() <= now);
        if (FAILED.size() > 4000) FAILED.clear();
    }

    private static byte[] readDisk(String url) {
        Path f = fileOf(url);
        if (f == null) return null;
        try {
            java.nio.file.attribute.BasicFileAttributes attrs = Files.readAttributes(f,
                    java.nio.file.attribute.BasicFileAttributes.class);
            if (!attrs.isRegularFile() || attrs.size() == 0 || attrs.size() > 2L * 1024 * 1024) return null;
            try (java.io.InputStream in = Files.newInputStream(f)) {
                return Io.read(in, 2L * 1024 * 1024);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static void writeDisk(String url, byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > 2 * 1024 * 1024) return;
        Path f = fileOf(url);
        if (f == null) return;
        Path tmp = null;
        try {
            // Unique temp file: concurrent retries for one URL must not truncate each other
            tmp = Files.createTempFile(f.getParent(), "img-", ".tmp");
            Files.write(tmp, bytes);
            Io.moveAtomic(tmp, f);
        } catch (Exception ignored) {
            // 缓存写失败不影响显示
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static final java.util.regex.Pattern SHA1_NAME = java.util.regex.Pattern.compile("[0-9a-f]{40}");

    private static void prune(Path d) {
        if (d == null) return;
        try {
            IMAGE_POOL.execute(() -> {
                try {
                    // 无标记目录拒绝删除
                    if (!Data.hasCacheMarker(d.getParent())) return;
                    try (Stream<Path> s = Files.list(d)) {
                        List<Path> files = s.filter(Files::isRegularFile)
                                .filter(p -> p.getFileName() != null
                                        && SHA1_NAME.matcher(p.getFileName().toString()).matches())
                                .limit(10000)
                                .sorted((a, b) -> {
                                    try {
                                        return Long.compare(Files.getLastModifiedTime(a).toMillis(),
                                                Files.getLastModifiedTime(b).toMillis());
                                    } catch (Exception e) {
                                        return 0;
                                    }
                                })
                                .toList();
                        int over = files.size() - 3000;
                        for (int i = 0; i < over; i++) {
                            try {
                                Files.deleteIfExists(files.get(i));
                            } catch (Exception ignored) {
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    private static String key(String url, double size) {
        return url + "#" + decodePx(size);
    }

    private static int decodePx(double size) {
        return (int) Math.max(8, Math.min(MAX_DECODE_PX, Math.round(size * 2)));
    }

    private static Image decode(byte[] bytes, int px) {
        try {
            if (ImageSafety.tooLarge(bytes)) return null;
            // 缺 WebP 库时静默降级
            if (isWebp(bytes)) return decodeWebp(bytes, px);
            Image img = new Image(new ByteArrayInputStream(bytes), px, px, true, true);
            return img.isError() ? null : img;
        } catch (Throwable e) {
            return null;
        }
    }

    // 本地字节流复用 PNG/WebP 解码
    public static Image decodeBytes(byte[] bytes, double size) {
        if (bytes == null || bytes.length == 0) return null;
        return decode(bytes, decodePx(size));
    }

    private static volatile java.lang.reflect.Method webpRead;
    private static java.lang.reflect.Constructor<?> webpOptions;
    private static java.lang.reflect.Constructor<?> webpImage;
    private static boolean webpUnavailable;

    private static boolean webpReady() {
        if (webpRead != null) return true;
        if (webpUnavailable) return false;
        synchronized (RemoteImages.class) {
            if (webpRead != null) return true;
            if (webpUnavailable) return false;
            try {
                Class<?> optionsClass = Class.forName("org.glavo.webp.WebPImageLoadOptions");
                webpOptions = optionsClass.getConstructor(double.class, double.class, boolean.class, boolean.class);
                Class<?> imageClass = Class.forName("org.glavo.webp.WebPImage");
                webpRead = imageClass.getMethod("read", java.io.InputStream.class, optionsClass);
                webpImage = Class.forName("org.glavo.webp.javafx.WebPFXImage")
                        .getConstructor(imageClass);
                return true;
            } catch (Throwable t) {
                // 仅解码器加载失败才全局降级 单张坏图不影响后续 WebP
                webpUnavailable = true;
                return false;
            }
        }
    }

    private static Image decodeWebp(byte[] bytes, int px) {
        if (!webpReady()) return null;
        try {
            Object options = webpOptions.newInstance((double) px, (double) px, true, true);
            Object decoded = webpRead.invoke(null, new ByteArrayInputStream(bytes), options);
            return (Image) webpImage.newInstance(decoded);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isWebp(byte[] b) {
        return b != null && b.length > 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private static void fire(Consumer<Image> cb, Image img) {
        if (Platform.isFxApplicationThread()) cb.accept(img);
        else Platform.runLater(() -> cb.accept(img));
    }
}
