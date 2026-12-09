package tcraft;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public final class Resources {

    private static final String MODULES = "javafx.controls,javafx.graphics,javafx.base,javafx.media";
    private static final String JFX_VERSION = "17.0.21";
    private static final String[] JFX_MODULES = {"base", "graphics", "controls", "media"};

    private Resources() {
    }

    private static Path homeDir;
    private static volatile boolean logsMigrated;

    public static synchronized Path home() {
        if (homeDir != null) return homeDir;
        Path dir = resolveHome();
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        homeDir = dir;
        return dir;
    }

    public static Path logDir() {
        Path dir = home().resolve("log");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        if (!logsMigrated) migrateOldLogs(dir);
        return dir;
    }

    public static Path errorLogFile() {
        return logDir().resolve("errors.log");
    }

    // 只清旧临时输出 日志保留
    public static void cleanupNoiseLogs() {
        try {
            Path dir = logDir();
            for (String name : new String[]{"stub.log", "java-error.log", "java-version.txt"}) {
                Files.deleteIfExists(dir.resolve(name));
            }
        } catch (Exception ignored) {
        }
    }

    private static void migrateOldLogs(Path logDir) {
        logsMigrated = true;
        Path home = home();
        for (String name : new String[]{"launcher.log", "launcher.log.1", "launch.log",
                "errors.log", "crash.txt", "stub.log", "java-error.log", "java-version.txt"}) {
            Path src = home.resolve(name);
            Path dst = logDir.resolve(name);
            if (!Files.isRegularFile(src)) continue;
            try {
                // 新日志已开写时删旧
                if (Files.exists(dst)) {
                    Files.deleteIfExists(src);
                    continue;
                }
                Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception ignored) {
                // stub 占用时下次再搬
            }
        }
    }

    private static Path resolveHome() {
        Path legacy = Paths.get(System.getProperty("user.home"), ".tcraft-launcher-javafx");
        String explicit = System.getProperty("tcraft.dir");
        if (explicit == null || explicit.trim().isEmpty()) explicit = System.getenv("TCRAFT_HOME");
        if (explicit != null && !explicit.trim().isEmpty()) {
            Path dir = Paths.get(explicit.trim()).toAbsolutePath().normalize();
            if (usableHome(dir)) {
                migrateLegacy(legacy, dir);
                return dir;
            }
        }
        // 单 jar 与带壳版都优先使用启动器旁的 .tcl；程序目录只读时才用用户目录
        Path portable = portableHome();
        if (portable != null) {
            migrateLegacy(legacy, portable);
            return portable;
        }
        // 不再退回旧目录；用户目录下也只使用同名的 .tcl
        Path fallback = Paths.get(System.getProperty("user.home"), ".tcl").toAbsolutePath().normalize();
        if (usableHome(fallback)) {
            migrateLegacy(legacy, fallback);
            return fallback;
        }
        throw new IllegalStateException("无法创建数据目录：" + fallback);
    }

    private static boolean usableHome(Path dir) {
        try {
            Files.createDirectories(dir);
            return Files.isDirectory(dir) && Files.isWritable(dir);
        } catch (Exception e) {
            return false;
        }
    }

    private static Path portableHome() {
        try {
            if (jar() == null) return null;
            Path dir = appDir().resolve(".tcl");
            Files.createDirectories(dir);
            if (Files.isWritable(dir)) return dir;
            System.err.println("[TCL] 启动器目录不可写：" + dir);
            return null;
        } catch (Exception e) {
            System.err.println("[TCL] 无法使用启动器目录：" + e);
            return null;
        }
    }

    private static void migrateLegacy(Path legacy, Path target) {
        if (legacy.equals(target) || !Files.isDirectory(legacy)) return;
        Path done = target.resolve(".tcl-ready");
        try {
            Files.createDirectories(target);
            // 已完整迁移过 不再读取旧目录
            if (Files.isRegularFile(done)) return;
            boolean complete = true;
            try (java.nio.file.DirectoryStream<Path> list = Files.newDirectoryStream(legacy)) {
                for (Path src : list) {
                    String name = src.getFileName().toString();
                    if ("log".equals(name) || "launcher.lock".equals(name) || ".migrated".equals(name)
                            || "TCraftLauncher.jar".equals(name) || "update".equals(name)) continue;
                    Path dst = target.resolve(name);
                    if (Files.isDirectory(src)) {
                        copyDir(src, dst);
                        complete &= Files.isDirectory(dst);
                    } else if (Files.isRegularFile(src)) {
                        // 新目录已有配置时 旧配置不得覆盖
                        if ("config.properties".equals(name) && Files.exists(dst)) {
                            complete &= Files.isRegularFile(dst);
                            continue;
                        }
                        Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING,
                                StandardCopyOption.COPY_ATTRIBUTES);
                        complete &= Files.isRegularFile(dst);
                    }
                }
            }
            if (complete) Files.writeString(done, "1");
        } catch (Exception ignored) {
        }
    }

    private static void copyDir(Path src, Path dst) {
        if (!Files.isDirectory(src)) return;
        Path base = dst.toAbsolutePath().normalize();
        try (java.util.stream.Stream<Path> walk = Files.walk(src)) {
            walk.forEach(p -> {
                try {
                    // 不跟符号链接 防把用户目录外的文件复制进数据目录
                    if (Files.isSymbolicLink(p)) return;
                    Path out = base.resolve(src.relativize(p).toString()).normalize();
                    if (!out.startsWith(base)) return;
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(out);
                    } else if (!Files.exists(out, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                        Path parent = out.getParent();
                        if (parent != null) Files.createDirectories(parent);
                        Files.copy(p, out, StandardCopyOption.COPY_ATTRIBUTES);
                    }
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    public static String platform() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(java.util.Locale.ROOT);
        boolean arm64 = arch.contains("aarch64") || arch.contains("arm64");
        boolean arm32 = arch.contains("arm") && !arm64;
        boolean x86 = arch.equals("x86") || arch.equals("i386") || arch.equals("i686") || arch.equals("ia32");
        boolean x86_64 = arch.equals("amd64") || arch.equals("x86_64") || arch.equals("x64");
        if (os.contains("windows")) {
            if (arm64) return "win-arm64";
            if (arm32) return "win-arm";
            if (x86) return "win-x86";
            return x86_64 ? "win" : "unsupported";
        }
        if (os.contains("mac") || os.contains("darwin")) {
            if (arm64) return "mac-aarch64";
            return x86 || x86_64 ? "mac" : "unsupported";
        }
        if (!os.contains("linux")) return "unsupported";
        if (arm32) return "linux-arm";
        if (arm64) return "linux-aarch64";
        if (x86) return "linux-x86";
        return x86_64 ? "linux" : "unsupported";
    }

    public static Path jar() {
        try {
            Path p = Paths.get(Resources.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isRegularFile(p) ? p : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static Path appDir() {
        Path jar = jar();
        if (jar != null) {
            Path parent = jar.getParent();
            if (parent == null) return Paths.get("").toAbsolutePath();
            Path up = parent.getParent();
            if (up != null && (Files.isRegularFile(up.resolve("TCraftLauncher.exe"))
                    || Files.isRegularFile(up.resolve("TCraftLauncher.sh"))
                    || Files.isRegularFile(up.resolve("TCraftLauncher.command"))
                    || Files.isRegularFile(up.resolve("TCraftLauncher.bat")))) {
                return up;
            }
            return parent;
        }
        try {
            Path p = Paths.get(Resources.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path cur = p;
            for (int i = 0; i < 4 && cur != null; i++) {
                if (Files.isDirectory(cur.resolve("res"))) return cur;
                cur = cur.getParent();
            }
            Path parent = p.getParent();
            return parent == null ? Paths.get("").toAbsolutePath() : parent;
        } catch (Exception e) {
            return Paths.get("").toAbsolutePath();
        }
    }

    private static final String WEBP_JAR = "webp-0.2.0.jar";
    // 下载后先校验哈希 防镜像投毒
    private static final String WEBP_SHA256 = "3f644c53bec98c7129e3461b947ca918525ea888f151bd226785fb98db75c8d9";

    public static Path webpJar() {
        return home().resolve("dependencies").resolve("libs").resolve(WEBP_JAR);
    }

    private static boolean webpOnClasspath() {
        return Resources.class.getClassLoader().getResource("org/glavo/webp/WebPImage.class") != null;
    }

    // 首启补 WebP 库 失败不拦启动
    private static boolean ensureWebp(StartupWindow ui) {
        Path target = webpJar();
        Path tmp = null;
        try {
            if (Files.isRegularFile(target) && Files.size(target) > 100_000
                    && WEBP_SHA256.equals(Io.sha256Hex(target))) return false;
            try {
                Files.deleteIfExists(target);
            } catch (Exception ignored) {
            }
            Files.createDirectories(target.getParent());
            // Unique temp so two launcher processes cannot write the same file
            tmp = Files.createTempFile(target.getParent(), "webp-", ".part");
            ui.setStatus(Lang.t("正在下载 WebP 解码库…"), 94);
            String[] urls = {
                    "https://mirrors.cloud.tencent.com/nexus/repository/maven-public/org/glavo/webp/0.2.0/webp-0.2.0.jar",
                    "https://repo1.maven.org/maven2/org/glavo/webp/0.2.0/webp-0.2.0.jar"
            };
            Exception last = null;
            for (String url : urls) {
                try {
                    byte[] data = Http.getBytes(url);
                    if (data == null || data.length < 100_000 || data[0] != 'P' || data[1] != 'K') {
                        throw new IOException(Lang.t("下载内容不是 jar"));
                    }
                    if (!WEBP_SHA256.equals(Io.sha256Hex(data))) {
                        throw new IOException(Lang.t("WebP 解码库校验值不匹配"));
                    }
                    Files.write(tmp, data);
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                    return true;
                } catch (Exception e) {
                    last = e;
                }
            }
            if (last != null) throw last;
            return false;
        } catch (Exception e) {
            Log.error("[" + java.time.LocalDateTime.now().toLocalTime().withNano(0) + "] WebP 解码库下载失败：" + e);
            return false;
        } finally {
            try {
                if (tmp != null) Files.deleteIfExists(tmp);
            } catch (Exception ignored) {
            }
        }
    }

    public static void bootstrap(String[] args, StartupWindow ui) throws Exception {
        if (jar() == null) return; // 开发模式由 IDE 提供 JavaFX
        ui.setStatus(Lang.t("检查运行环境…"), 10);
        Path deps = home().resolve("dependencies").resolve(platform()).resolve("openjfx");
        boolean deployedReady = false;
        boolean fxReady = fxPresent();
        if (fxReady) {
            // classpath 已有 JavaFX 原生库可能被误删 缺了就重新解压
            try {
                if (Files.isDirectory(deps) && nativesPresent(deps, platform(), JFX_VERSION)) {
                    boolean jars = true;
                    for (String module : JFX_MODULES) {
                        if (!Files.isRegularFile(deps.resolve(jarName(module, platform(), JFX_VERSION)))) {
                            jars = false;
                            break;
                        }
                    }
                    deployedReady = jars && Files.isRegularFile(deps.resolve(".ready"));
                }
                if (Files.isDirectory(deps) && !nativesPresent(deps, platform(), JFX_VERSION)) fxReady = false;
            } catch (Exception e) {
                fxReady = false;
            }
        }
        if (!fxReady) {
            // 只有内置 JavaFX 缺失时才需要下载运行库
            Path rt = ensureJavaFx(ui);
            // WebP 只是可选解码库 失败不能拦 JavaFX 重启
            ensureWebp(ui);
            ui.setCreep(Lang.t("正在启动主界面…"));
            relaunch(jar(), rt, platform(), args);
        } else {
            // 已有 JavaFX 直接起 WebP 不在 classpath 或运行库不全时重拉
            boolean webpReady = ensureWebp(ui);
            if (deployedReady && (webpReady || (!webpOnClasspath()
                    && !Boolean.getBoolean("tcl.webpRetry")
                    && Files.isRegularFile(webpJar())))) {
                ui.setCreep(Lang.t("正在启动主界面…"));
                relaunchBuiltin(jar(), args);
            }
        }
        ui.setCreep(Lang.t("正在启动主界面…"));
    }

    public static Path iconFile(String name) {
        Path dir = home().resolve("res").resolve("images");
        Path out = dir.resolve(name);
        if (Files.isRegularFile(out)) return out;
        try (InputStream in = Resources.class.getResourceAsStream("/res/images/" + name)) {
            if (in == null) return null;
            Files.createDirectories(dir);
            Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
            return out;
        } catch (Exception e) {
            return Files.isRegularFile(out) ? out : null;
        }
    }

    public static Path launchTarget() {
        Path dir = appDir();
        boolean win = Shell.windows();
        boolean mac = Shell.mac();
        String[] fixed = win
                ? new String[]{"TCraftLauncher.exe", "TCraftLauncher.bat"}
                : mac
                ? new String[]{"TCraftLauncher.command", "TCraftLauncher.sh"}
                : new String[]{"TCraftLauncher.sh"};
        for (String n : fixed) {
            Path p = dir.resolve(n);
            if (Files.isRegularFile(p)) return p;
        }
        // 发布包文件名带版本号；短名不存在时按平台找最新的带版本外壳
        try (java.nio.file.DirectoryStream<Path> stream =
                     Files.newDirectoryStream(dir, "TCraftLauncher*")) {
            java.util.List<Path> candidates = new ArrayList<>();
            for (Path p : stream) {
                if (!Files.isRegularFile(p)) continue;
                if (launcherName(p.getFileName().toString(), win, mac)) candidates.add(p);
            }
            candidates.sort((a, b) -> {
                long ta = lastModified(a);
                long tb = lastModified(b);
                if (ta != tb) return Long.compare(tb, ta);
                return b.getFileName().toString().compareToIgnoreCase(a.getFileName().toString());
            });
            if (!candidates.isEmpty()) return candidates.get(0);
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean launcherName(String name, boolean win, boolean mac) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (!lower.startsWith("tcraftlauncher")) return false;
        if (lower.endsWith(".jar") || lower.endsWith(".sha256")) return false;
        if (win) return lower.endsWith(".exe") || lower.endsWith(".bat");
        if (mac) return lower.endsWith(".command") || lower.endsWith(".sh");
        return lower.endsWith(".sh");
    }

    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (Exception ignored) {
            return 0L;
        }
    }

    private static boolean fxPresent() {
        try {
            // Background video needs media; checking only Application lets startup die halfway
            Class.forName("javafx.application.Application", false, Resources.class.getClassLoader());
            Class.forName("javafx.scene.media.MediaPlayer", false, Resources.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // launcher JVM: rendering headroom first, game args are unaffected
    private static final String[] LAUNCHER_JVM_OPTIONS = {
            "-XX:CICompilerCount=2",
            "-XX:ActiveProcessorCount=2",
            "-XX:-UsePerfData",
            "-Djava.net.preferIPv4Stack=true",
            "-Dtcl.jvmTuned=true"
    };

    // low-memory mode caps the pools that G1 and C2 would otherwise grow
    private static final String[] LOW_MEMORY_JVM_OPTIONS = {
            "-XX:MaxMetaspaceSize=40m",
            "-XX:ReservedCodeCacheSize=48m",
            "-XX:MaxDirectMemorySize=32m",
            "-XX:MaxHeapFreeRatio=15",
            "-XX:MinHeapFreeRatio=5"
    };

    private static final String[] SOFTWARE_RENDER_JVM_OPTIONS = {
            "-Dprism.order=sw",
            "-Dprism.forceGPU=false",
            "-Dprism.vsync=false"
    };

    public static boolean lowMemory() {
        return Boolean.getBoolean("tcl.lowMemory");
    }

    private static void addLauncherJvmOptions(List<String> cmd) {
        boolean low = lowMemory();
        boolean softwareRender = Boolean.getBoolean("tcl.disableHardwareAcceleration");
        cmd.addAll(java.util.Arrays.asList(LAUNCHER_JVM_OPTIONS));
        // the old 96m cap left the render thread cycling through young-gen collections
        cmd.add(low ? "-Xms16m" : "-Xms48m");
        cmd.add("-Xmx" + launcherHeapMb() + "m");
        if (low) {
            cmd.addAll(java.util.Arrays.asList(LOW_MEMORY_JVM_OPTIONS));
        } else {
            cmd.add("-XX:MaxMetaspaceSize=96m");
            // C2 needs code cache; 10m fills up and stops compiling, the UI slows down over time
            cmd.add("-XX:ReservedCodeCacheSize=64m");
            // JavaFX textures and video use direct memory
            cmd.add("-XX:MaxDirectMemorySize=64m");
        }
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        // C2 inlines more code per frame; keep enough stack for deep layouts
        cmd.add(os.contains("windows") ? "-Xss512k" : "-Xss640k");
        if (low || softwareRender) {
            // Serial keeps the footprint lowest on low-memory and software-render machines
            cmd.add("-XX:+UseSerialGC");
        } else {
            // G1 splits long full collections into short pauses
            cmd.add("-XX:+UseG1GC");
            cmd.add("-XX:MaxGCPauseMillis=20");
            // Memory.trim's System.gc becomes a concurrent cycle instead of a full freeze
            cmd.add("-XX:+ExplicitGCInvokesConcurrent");
        }
        if (softwareRender) {
            cmd.addAll(java.util.Arrays.asList(SOFTWARE_RENDER_JVM_OPTIONS));
        }
    }

    // heap cap: enough for the scene graph and page caches, without a fixed 384m for everyone
    private static int launcherHeapMb() {
        if (lowMemory()) return 160;
        long ram = totalRamMb();
        if (ram >= 8L * 1024) return 384;
        if (ram >= 4L * 1024) return 256;
        return 192;
    }

    private static long totalRamMb() {
        try {
            Object bean = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean os) {
                return os.getTotalMemorySize() / (1024L * 1024L);
            }
        } catch (Throwable ignored) {
            // unknown RAM falls back to the middle tier
        }
        return 0;
    }

    static List<String> directLaunchCommand(Path app, String... appArgs) throws IOException {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String exe = os.contains("windows") ? "javaw.exe" : "java";
        List<String> cmd = new ArrayList<>();
        cmd.add(Paths.get(System.getProperty("java.home"), "bin", exe).toString());
        addLauncherJvmOptions(cmd);
        cmd.add("-Dfile.encoding=UTF-8");
        cmd.add("-Dtcraft.dir=" + home());
        String self = System.getProperty("tcraft.exe", "");
        if (!self.isEmpty()) cmd.add("-Dtcraft.exe=" + self);
        if (os.contains("mac") || os.contains("darwin")) cmd.add("-Xdock:name=TCraft Launcher");
        String plat = platform();
        Path deps = home().resolve("dependencies").resolve(plat).resolve("openjfx");
        boolean builtinFx = fxPresent()
                && ModuleLayer.boot().findModule("javafx.controls").isPresent();
        // .ready 不可信 缺 jar 或原生库时走 bootstrap
        boolean depsReady = Files.isRegularFile(deps.resolve(".ready"));
        if (depsReady) {
            for (String module : JFX_MODULES) {
                if (!Files.isRegularFile(deps.resolve(jarName(module, plat, JFX_VERSION)))) {
                    depsReady = false;
                    break;
                }
            }
        }
        if (depsReady) {
            try {
                if (!nativesPresent(deps, plat, JFX_VERSION)) depsReady = false;
            } catch (Exception ignored) {
                depsReady = false;
            }
        }
        String cp = Files.isRegularFile(webpJar())
                ? app + File.pathSeparator + webpJar()
                : app.toString();
        if (depsReady) {
            // 用 .tcl 内运行库 当前 JVM 从外部 module-path 启动也不能省
            cmd.add("-Djava.library.path=" + deps);
            cmd.add("--module-path=" + modulePath(deps, plat));
            cmd.add("--add-modules=" + MODULES);
            cmd.add("--add-exports=javafx.graphics/com.sun.prism=ALL-UNNAMED");
            cmd.add("-cp");
            cmd.add(cp);
            cmd.add("tcraft.Boot");
        } else if (builtinFx) {
            // JavaFX may come from the current JVM --module-path (direct jar launch).
            // The child JVM does not inherit that module path, so pass it explicitly.
            String currentModules = System.getProperty("jdk.module.path", "");
            if (!currentModules.isBlank()) {
                List<String> absolute = new ArrayList<>();
                for (String entry : currentModules.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
                    if (!entry.isBlank()) {
                        absolute.add(Paths.get(entry).toAbsolutePath().normalize().toString());
                    }
                }
                if (!absolute.isEmpty()) {
                    cmd.add("--module-path=" + String.join(File.pathSeparator, absolute));
                }
            }
            cmd.add("--add-modules=" + MODULES);
            cmd.add("--add-exports=javafx.graphics/com.sun.prism=ALL-UNNAMED");
            cmd.add("-cp");
            // Also support IDE/custom scripts that put JavaFX on -cp; the child does not inherit classpath
            String parentCp = System.getProperty("java.class.path", "");
            if (parentCp.isBlank()) {
                cmd.add(cp);
            } else {
                java.util.LinkedHashSet<String> entries = new java.util.LinkedHashSet<>();
                for (String entry : (cp + File.pathSeparator + parentCp)
                        .split(java.util.regex.Pattern.quote(File.pathSeparator))) {
                    if (!entry.isBlank()) entries.add(entry);
                }
                cmd.add(String.join(File.pathSeparator, entries));
            }
            cmd.add("tcraft.Boot");
        } else {
            // 运行库未就绪 交给 bootstrap 引导
            cmd.add("-jar");
            cmd.add(app.toAbsolutePath().toString());
        }
        for (String a : appArgs) cmd.add(a);
        return cmd;
    }

    private static Path ensureJavaFx(StartupWindow ui) throws Exception {
        ui.setStatus(Lang.t("检查 JavaFX 运行库…"), 15);
        String plat = platform();
        String classifier = switch (plat) {
            case "win" -> "win";
            case "mac" -> "mac";
            case "mac-aarch64" -> "mac-aarch64";
            case "linux" -> "linux";
            case "win-arm64" -> throw new IOException(
                    Lang.t("OpenJFX 17 没有 Windows ARM64 原生包。请使用 x64 版 Java 运行启动器（Windows 会自动模拟），")
                            + Lang.t("或把 JavaFX 17 放到 ") + home().resolve("dependencies").resolve("win-arm64").resolve("openjfx"));
            case "win-x86" -> throw new IOException(
                    Lang.t("OpenJFX 17 没有 32 位 Windows 原生包。请安装 64 位 Java 后重新启动启动器。"));
            case "linux-x86" -> throw new IOException(
                    Lang.t("OpenJFX 17 没有 32 位 Linux 原生包。请安装 64 位 Java 后重新启动启动器。"));
            case "linux-aarch64" -> "linux-aarch64";
            default -> throw new IOException(Lang.t("暂不支持当前系统：") + System.getProperty("os.name")
                    + " / " + System.getProperty("os.arch"));
        };
        String version = JFX_VERSION;
        Path dir = home().resolve("dependencies").resolve(plat).resolve("openjfx");
        Files.createDirectories(dir);
        String marker = version + "-" + classifier;
        Path ready = dir.resolve(".ready");
        // 同名模块多版本会让启动失败
        removeStaleJfxJars(dir, classifier, version);
        // 按 javafx.properties 校验
        boolean jarsPresent = true;
        for (String module : JFX_MODULES) {
            if (!Files.isRegularFile(dir.resolve(jarName(module, classifier, version)))) {
                jarsPresent = false;
                break;
            }
        }
        if (jarsPresent && jarVersionMatches(dir.resolve(jarName("base", classifier, version)), version)) {
            extractAllNatives(dir, classifier, version);
            String readyText = "";
            if (Files.isRegularFile(ready)) {
                if (Files.size(ready) <= 64L * 1024) readyText = Files.readString(ready).trim();
                else Files.deleteIfExists(ready);
            }
            if (!marker.equals(readyText)) {
                Files.writeString(ready, marker);
            }
            ui.setStatus(Lang.t("运行库检查完成"), 70);
            return dir;
        }
        // 17 和 21 混用起不来
        for (String module : JFX_MODULES) {
            Files.deleteIfExists(dir.resolve(jarName(module, classifier, version)));
        }

        List<String> missing = new ArrayList<>();
        for (String module : JFX_MODULES) {
            Path target = dir.resolve(jarName(module, classifier, version));
            if (!Files.isRegularFile(target) || Files.size(target) == 0) missing.add(module);
        }
        if (!missing.isEmpty()) downloadModules(dir, missing, classifier, version, ui);
        ui.setStatus(Lang.t("正在解压运行库…"), 92);
        extractAllNatives(dir, classifier, version);
        Files.writeString(ready, marker);
        return dir;
    }

    private static String jarName(String module, String classifier, String version) {
        return "javafx-" + module + "-" + version + "-" + classifier + ".jar";
    }

    private static void removeStaleJfxJars(Path dir, String classifier, String version) {
        java.util.Set<String> keep = new java.util.HashSet<>();
        for (String module : JFX_MODULES) keep.add(jarName(module, classifier, version));
        try (java.nio.file.DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                if (name.endsWith(".part")) {
                    // Keep the partial file of this version so a retry resumes.
                    String base = name.substring(0, name.length() - ".part".length());
                    if (!keep.contains(base)) Files.deleteIfExists(p);
                } else if (name.startsWith("javafx-") && name.endsWith(".jar")
                        && !keep.contains(name)) {
                    Files.deleteIfExists(p);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void extractAllNatives(Path dir, String classifier, String version) throws IOException {
        String expected = version + "-" + classifier;
        if (readNativeManifest(dir, expected) != null && nativesPresent(dir, classifier, version)) {
            return;
        }
        Files.createDirectories(dir);
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        for (String module : JFX_MODULES) {
            names.addAll(extractNatives(dir.resolve(jarName(module, classifier, version)), dir));
        }
        if (names.isEmpty()) throw new IOException(Lang.t("JavaFX 包中没有找到原生库"));
        // marker 记文件名 后续只查存在性 不再扫 4 个 jar
        writeNativeManifest(dir.resolve(".natives"), expected, names);
    }

    // .natives 只证明解压过 缺文件会在启动后报 UnsatisfiedLinkError 启动前补
    private static boolean nativesPresent(Path dir, String classifier, String version) throws IOException {
        String expected = version + "-" + classifier;
        java.util.List<String> manifest = readNativeManifest(dir, expected);
        if (manifest != null) {
            for (String name : manifest) {
                if (!validNativeName(name) || !Files.isRegularFile(dir.resolve(name),
                        java.nio.file.LinkOption.NOFOLLOW_LINKS)) return false;
            }
            return true;
        }
        // 旧 marker 只有版本串或缺失 扫一次并补写名单
        java.util.List<String> names = nativeNamesFromJars(dir, classifier, version);
        for (String name : names) {
            if (!Files.isRegularFile(dir.resolve(name), java.nio.file.LinkOption.NOFOLLOW_LINKS)) return false;
        }
        if (!names.isEmpty()) {
            writeNativeManifest(dir.resolve(".natives"), expected, names);
        }
        return !names.isEmpty();
    }

    private static void writeNativeManifest(Path marker, String expected, java.util.Collection<String> names)
            throws IOException {
        // marker 可能是符号链接 先删再写 防落到缓存目录外
        Files.deleteIfExists(marker);
        Files.write(marker, java.util.List.of(expected, String.join("\n", names)),
                java.nio.charset.StandardCharsets.UTF_8);
    }

    // marker 首行是版本-平台 其余是原生库 无名单返回 null 走扫描
    private static java.util.List<String> readNativeManifest(Path dir, String expected) {
        try {
            Path marker = dir.resolve(".natives");
            if (!Files.isRegularFile(marker) || Files.size(marker) > 256L * 1024) return null;
            java.util.List<String> lines = Files.readAllLines(marker, java.nio.charset.StandardCharsets.UTF_8);
            if (lines.size() < 2 || !expected.equals(lines.get(0).trim())) return null;
            java.util.List<String> names = new java.util.ArrayList<>();
            for (int i = 1; i < lines.size(); i++) {
                String name = lines.get(i).trim();
                if (!name.isEmpty()) names.add(name);
            }
            return names.isEmpty() ? null : names;
        } catch (Exception e) {
            return null;
        }
    }

    private static java.util.List<String> nativeNamesFromJars(Path dir, String classifier, String version)
            throws IOException {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String module : JFX_MODULES) {
            Path jar = dir.resolve(jarName(module, classifier, version));
            if (!Files.isRegularFile(jar)) throw new IOException(Lang.t("缺少 JavaFX 包：") + jar.getFileName());
            try (JarFile jf = new JarFile(jar.toFile())) {
                var entries = jf.entries();
                while (entries.hasMoreElements()) {
                    JarEntry en = entries.nextElement();
                    String name = en.getName();
                    if (en.isDirectory() || !validNativeName(name)) continue;
                    names.add(name);
                }
            }
        }
        return names;
    }

    private static boolean validNativeName(String name) {
        if (name == null || name.isEmpty() || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0
                || name.contains("..")) return false;
        String low = name.toLowerCase(java.util.Locale.ROOT);
        return low.endsWith(".dll") || low.endsWith(".dylib") || low.endsWith(".so") || low.endsWith(".jnilib");
    }

    private static boolean jarVersionMatches(Path jar, String expected) {
        if (!Files.isRegularFile(jar)) return false;
        try (JarFile jf = new JarFile(jar.toFile())) {
            JarEntry en = jf.getJarEntry("javafx.properties");
            if (en == null) return false;
            try (InputStream in = jf.getInputStream(en)) {
                String text = new String(Io.read(in, 64L * 1024), java.nio.charset.StandardCharsets.UTF_8);
                for (String line : text.split("\\R")) {
                    if (!line.startsWith("javafx.version=")) continue;
                    return expected.equals(line.substring("javafx.version=".length()).trim());
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    // Four jars come from one host, so serial downloads just add up the wait.
    private static void downloadModules(Path dir, List<String> modules, String classifier, String version,
                                        StartupWindow ui) throws Exception {
        int count = modules.size();
        String label = Lang.t("正在下载 JavaFX 运行库…");
        ui.setStatus(label, 20);
        BatchProgress batch = new BatchProgress(ui, count, 20, 70, label);
        java.util.concurrent.atomic.AtomicReference<Exception> failure =
                new java.util.concurrent.atomic.AtomicReference<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            final int index = i;
            final String module = modules.get(i);
            Thread t = new Thread(() -> {
                try {
                    downloadArtifact(module, classifier, version,
                            dir.resolve(jarName(module, classifier, version)), batch, index);
                } catch (Exception e) {
                    failure.compareAndSet(null, e);
                }
            }, "TCL-JFX-" + module);
            t.setDaemon(true);
            threads.add(t);
            t.start();
        }
        for (Thread t : threads) t.join();
        Exception error = failure.get();
        if (error != null) throw error;
    }

    // Shared progress for parallel downloads; the bar shows summed bytes.
    private static final class BatchProgress {
        private final StartupWindow ui;
        private final long[] done;
        private final long[] total;
        private final int base;
        private final int span;
        private final String label;
        private long lastPublish;
        private int lastPercent;

        BatchProgress(StartupWindow ui, int count, int base, int span, String label) {
            this.ui = ui;
            this.done = new long[count];
            this.total = new long[count];
            this.base = base;
            this.span = span;
            this.label = label;
        }

        synchronized void bytes(int index, long doneBytes, long totalBytes) {
            if (index >= 0 && index < done.length) {
                done[index] = doneBytes;
                if (totalBytes > 0) total[index] = totalBytes;
            }
            long now = System.currentTimeMillis();
            if (now - lastPublish < 80) return;
            lastPublish = now;
            publish();
        }

        private void publish() {
            long sumDone = 0;
            long sumTotal = 0;
            for (int i = 0; i < done.length; i++) {
                sumDone += done[i];
                sumTotal += total[i];
            }
            if (sumTotal <= 0) return;
            int p = base + (int) Math.min(span, sumDone * span / sumTotal);
            // Later Content-Length makes the ratio dip; keep the bar from going back.
            if (p < lastPercent) p = lastPercent;
            lastPercent = p;
            ui.setDownload(label, sumDone, sumTotal, p);
        }
    }

    private static final String[] REPOS = {
            "https://mirrors.cloud.tencent.com/nexus/repository/maven-public",
            "https://maven.aliyun.com/repository/public",
            "https://repo1.maven.org/maven2"
    };
    // A repo that timed out once is skipped for the rest of this run.
    private static final java.util.Set<String> DEAD_REPOS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void downloadArtifact(String module, String classifier, String version, Path target,
                                         BatchProgress batch, int index) throws Exception {
        List<String> repos = new ArrayList<>();
        for (String repo : REPOS) {
            if (!DEAD_REPOS.contains(repo)) repos.add(repo);
        }
        if (repos.isEmpty()) repos.addAll(Arrays.asList(REPOS));

        Exception last = null;
        for (String repo : repos) {
            String url = repo + "/org/openjfx/javafx-" + module + "/" + version + "/"
                    + jarName(module, classifier, version);
            try {
                download(url, target, batch, index);
                return;
            } catch (Exception e) {
                last = e;
                if (unusableRepo(e)) DEAD_REPOS.add(repo);
            }
        }
        throw new IOException(Lang.tf("%s 下载失败", "JavaFX " + module), last);
    }

    private static boolean unusableRepo(Exception e) {
        if (e instanceof java.net.ConnectException || e instanceof java.net.SocketTimeoutException) return true;
        String msg = e.getMessage();
        return msg != null && msg.startsWith("HTTP ");
    }

    private static void download(String url, Path target, BatchProgress batch, int index) throws Exception {
        Path tmp = target.resolveSibling(target.getFileName() + ".part");
        long have = 0;
        try {
            if (Files.isRegularFile(tmp)) have = Files.size(tmp);
        } catch (Exception ignored) {
            have = 0;
        }
        HttpURLConnection c = (HttpURLConnection) java.net.URI.create(url).toURL().openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "TCraftLauncher");
        // Resume the .part left by an interrupted download
        if (have > 0) c.setRequestProperty("Range", "bytes=" + have + "-");
        try {
            int code = c.getResponseCode();
            if (code == 416) {
                // A longer local .part is corrupt, drop it; not a mirror fault
                Files.deleteIfExists(tmp);
                throw new IOException("stale part");
            }
            boolean resume = code == 206 && have > 0;
            if (code != 200 && !resume) throw new IOException("HTTP " + code);
            long total = c.getContentLengthLong();
            if (total > 0 && resume) total += have;
            long done = resume ? have : 0;
            // Fetch the checksum in parallel so it does not add to the wait
            java.util.concurrent.CompletableFuture<String> sum = new java.util.concurrent.CompletableFuture<>();
            Thread sha = new Thread(() -> sum.complete(fetchText(url + ".sha1")), "TCL-JFX-Sum");
            sha.setDaemon(true);
            sha.start();
            long lastUi = 0;
            try (InputStream in = c.getInputStream();
                 OutputStream out = resume
                         ? Files.newOutputStream(tmp, java.nio.file.StandardOpenOption.APPEND)
                         : Files.newOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    if (done > 80L * 1024 * 1024) throw new IOException(Lang.t("文件过大"));
                    long now = System.currentTimeMillis();
                    if (now - lastUi > 80) {
                        lastUi = now;
                        batch.bytes(index, done, total);
                    }
                }
            }
            batch.bytes(index, done, total);
            String expected = sum.get(15, java.util.concurrent.TimeUnit.SECONDS);
            // 无 .sha1 视为坏源换仓 无校验不落盘
            if (expected == null) throw new IOException(Lang.t("拿不到 .sha1 校验值：") + url);
            String actual = sha1(tmp);
            if (!actual.equalsIgnoreCase(expected)) {
                Files.deleteIfExists(tmp);
                throw new IOException(Lang.t("SHA1 校验失败：") + url);
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            c.disconnect();
        }
    }

    private static String fetchText(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) java.net.URI.create(url).toURL().openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setRequestProperty("User-Agent", "TCraftLauncher");
            try (InputStream in = c.getInputStream()) {
                String text = new String(Io.read(in, 64L * 1024), java.nio.charset.StandardCharsets.UTF_8).trim();
                int space = text.indexOf(' ');
                if (space > 0) text = text.substring(0, space);
                text = text.trim();
                return text.matches("[0-9a-fA-F]{40}") ? text : null;
            } finally {
                c.disconnect();
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static String sha1(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return java.util.HexFormat.of().formatHex(md.digest());
    }

    private static java.util.List<String> extractNatives(Path jar, Path dir) throws IOException {
        if (!Files.isRegularFile(jar)) throw new IOException(Lang.t("缺少 JavaFX 包：") + jar.getFileName());
        java.util.List<String> written = new java.util.ArrayList<>();
        Path base = dir.toAbsolutePath().normalize();
        Files.createDirectories(base);
        try (JarFile jf = new JarFile(jar.toFile())) {
            var entries = jf.entries();
            while (entries.hasMoreElements()) {
                JarEntry en = entries.nextElement();
                String name = en.getName();
                // Windows 把 \ 当分隔符 只查 / 会让 ..\evil.dll 逃出缓存
                if (en.isDirectory() || !validNativeName(name)) continue;
                Path out = base.resolve(name).normalize();
                if (!base.equals(out.getParent())) continue;
                // 先删符号链接 防覆盖到缓存外的目标
                if (Files.isSymbolicLink(out)) Files.deleteIfExists(out);
                try (InputStream in = jf.getInputStream(en)) {
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                }
                written.add(name);
            }
        }
        return written;
    }

    private static String modulePath(Path rt, String plat) throws IOException {
        String classifier = switch (plat) {
            case "win" -> "win";
            case "mac" -> "mac";
            case "mac-aarch64" -> "mac-aarch64";
            case "win-arm64" -> "win-arm64";
            case "linux" -> "linux";
            case "linux-aarch64" -> "linux-aarch64";
            default -> throw new IOException(Lang.t("没有 JavaFX 17 运行库：") + plat);
        };
        List<String> paths = new ArrayList<>();
        for (String module : JFX_MODULES) {
            paths.add(rt.resolve(jarName(module, classifier, JFX_VERSION)).toString());
        }
        return String.join(File.pathSeparator, paths);
    }

    private static void relaunch(Path jar, Path rt, String plat, String[] args)
            throws IOException {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String exe = os.contains("windows") ? "javaw.exe" : "java";
        List<String> cmd = new ArrayList<>();
        cmd.add(Paths.get(System.getProperty("java.home"), "bin", exe).toString());
        addLauncherJvmOptions(cmd);
        cmd.add("-Dtcl.runtime=" + plat);
        cmd.add("-Dtcl.quietStart=true");
        cmd.add("-Dtcraft.dir=" + home());
        String self = System.getProperty("tcraft.exe", "");
        if (!self.isEmpty()) cmd.add("-Dtcraft.exe=" + self);
        if (os.contains("mac") || os.contains("darwin")) cmd.add("-Xdock:name=TCraft Launcher");
        cmd.add("-Dfile.encoding=UTF-8");
        cmd.add("-Djava.library.path=" + rt);
        cmd.add("--module-path=" + modulePath(rt, plat));
        cmd.add("--add-modules=" + MODULES);
        // 反射需开放 com.sun.prism
        cmd.add("--add-exports=javafx.graphics/com.sun.prism=ALL-UNNAMED");
        cmd.add("-cp");
        Path webp = webpJar();
        cmd.add(Files.isRegularFile(webp)
                ? jar + File.pathSeparator + webp
                : jar.toString());
        cmd.add("tcraft.Boot");
        if (args != null && args.length > 0) cmd.addAll(Arrays.asList(args));
        startBootProcess(cmd);
    }

    private static void relaunchBuiltin(Path jar, String[] args) throws IOException {
        List<String> cmd = directLaunchCommand(jar, args);
        cmd.add(1, "-Dtcl.webpRetry=true");
        startBootProcess(cmd);
    }

    private static void startBootProcess(List<String> cmd) throws IOException {
        Path log = logDir().resolve("launch.log");
        Path ready = logDir().resolve(".window-ready");
        Files.deleteIfExists(ready);
        // 新 JVM 取锁前须释放旧进程
        Boot.releaseInstanceLock();
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        pb.redirectInput(ProcessBuilder.Redirect.from(
                new File(System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("windows")
                        ? "NUL" : "/dev/null")));
        // 诊断输出追加
        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        pb.start();
        // 启动窗留到主界面出现
        long until = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < until) {
            if (Files.isRegularFile(ready)) break;
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        // don't leave bootstrap JVM after JavaFX owns window
        // System.exit can hang on hooks; flush log then halt
        try {
            Log.flushNow();
        } catch (Throwable ignored) {
        }
        Runtime.getRuntime().halt(0);
    }
}
