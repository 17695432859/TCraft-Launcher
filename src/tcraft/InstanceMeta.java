package tcraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class InstanceMeta {

    private InstanceMeta() {
    }

    public static final String[][] COLOR_TAGS = {
            {"红色", "#e74c3c"},
            {"橙色", "#e67e22"},
            {"黄色", "#f1c40f"},
            {"绿色", "#2ecc71"},
            {"青色", "#1abc9c"},
            {"蓝色", "#3498db"},
            {"紫色", "#9b59b6"},
            {"灰色", "#95a5a6"}
    };

    private static final String INVALID_NAME_CHARS = ":|\r\n";

    public static Path versionDir(Data.Instance ins) {
        String folder = ins.folder != null && !ins.folder.isEmpty() ? ins.folder : Data.get().gameDir;
        Path base = Paths.get(folder).toAbsolutePath().normalize();
        Path versions = base.resolve("versions").normalize();
        String version = ins.version == null ? "" : ins.version.trim();
        Path dir = versions.resolve(version).normalize();
        if (version.isEmpty() || dir.equals(versions) || !dir.startsWith(versions)) {
            return versions.resolve("__invalid__");
        }
        return dir;
    }

    public static Path setupIni(Data.Instance ins) {
        return versionDir(ins).resolve("TCL").resolve("Setup.ini");
    }

    // 按修改时间缓存
    private static final java.util.concurrent.ConcurrentHashMap<String, CachedIni> INI_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static final class CachedIni {
        final long modified;
        final java.util.Map<String, String> values;

        CachedIni(long modified, java.util.Map<String, String> values) {
            this.modified = modified;
            this.values = values;
        }
    }

    private static List<String> readSetupLines(Path file) throws Exception {
        List<String> lines = new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
        if (!lines.isEmpty() && lines.get(0).startsWith("\uFEFF")) lines.set(0, lines.get(0).substring(1));
        return lines;
    }

    private static java.util.Map<String, String> loadIni(Path file) throws Exception {
        if (Files.size(file) > 1024L * 1024) throw new java.io.IOException("Setup.ini 过大");
        long modified = Files.getLastModifiedTime(file).toMillis();
        String key = file.toAbsolutePath().toString();
        CachedIni cached = INI_CACHE.get(key);
        if (cached != null && cached.modified == modified) return cached.values;
        List<String> lines = readSetupLines(file);
        java.util.Map<String, String> values = new java.util.HashMap<>();
        for (String line : lines) {
            String trimmed = line.trim();
            int eq = trimmed.indexOf('=');
            if (eq <= 0) continue;
            values.put(trimmed.substring(0, eq).trim().toLowerCase(java.util.Locale.ROOT),
                    trimmed.substring(eq + 1).trim());
        }
        if (INI_CACHE.size() >= 512) INI_CACHE.clear();
        INI_CACHE.put(key, new CachedIni(modified, values));
        return values;
    }

    public static String read(Data.Instance ins, String key) {
        try {
            Path file = setupIni(ins);
            if (!Files.isRegularFile(file)) return "";
            String value = loadIni(file).get(key.toLowerCase(java.util.Locale.ROOT));
            return value == null ? "" : value;
        } catch (Exception e) {
            Errors.error("读取实例设置失败：" + ins.name + " / " + key, e, Errors.Behavior.NONE);
        }
        return "";
    }

    public static void write(Data.Instance ins, String key, String value) {
        try {
            Path file = setupIni(ins);
            if (Files.isRegularFile(file) && Files.size(file) > 1024L * 1024) {
                throw new java.io.IOException("Setup.ini 过大");
            }
            // one-line only: a CR/LF inside a value would inject extra ini entries
            String k = oneLine(key);
            String v = value == null ? "" : oneLine(value);
            List<String> lines = Files.isRegularFile(file)
                    ? readSetupLines(file)
                    : new ArrayList<>();
            List<String> out = new ArrayList<>();
            boolean replaced = false;
            for (String line : lines) {
                String trimmed = line.trim();
                int eq = trimmed.indexOf('=');
                if (eq > 0 && trimmed.substring(0, eq).trim().equalsIgnoreCase(k)) {
                    if (!replaced && !v.isEmpty()) {
                        out.add(k + "=" + v);
                        replaced = true;
                    }
                    continue;
                }
                out.add(line);
            }
            if (!replaced && !v.isEmpty()) out.add(k + "=" + v);
            Files.createDirectories(file.getParent());
            writeAtomic(file, out);
            INI_CACHE.remove(file.toAbsolutePath().toString());
        } catch (Exception e) {
            // brief 可能被再次查表
            Errors.error(Lang.t("保存实例设置失败：") + ins.name + " / " + key, e);
        }
    }

    private static String oneLine(String raw) {
        return raw == null ? "" : raw.replace('\r', ' ').replace('\n', ' ').trim();
    }

    // Temp file + rename so a crash mid-write cannot destroy the existing Setup.ini
    private static void writeAtomic(Path file, List<String> lines) throws Exception {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.write(tmp, lines, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (Exception ignored) {
            }
        }
    }

    public static String colorTag(Data.Instance ins) {
        String raw = read(ins, "ColorTag");
        if (raw.isEmpty()) return "";
        return raw.startsWith("#") ? raw : "#" + raw;
    }

    public static void setColorTag(Data.Instance ins, String hex) {
        write(ins, "ColorTag", hex == null ? "" : hex.trim());
    }

    private static final int MAX_VERSION_JSON = 16 * 1024 * 1024;

    private static final class VersionMeta {
        final String loader;
        final String loaderVersion;
        final String mcVersion;
        final String kind;

        VersionMeta(String loader, String loaderVersion, String mcVersion, String kind) {
            this.loader = loader == null ? "" : loader;
            this.loaderVersion = loaderVersion == null ? "" : loaderVersion;
            this.mcVersion = mcVersion == null ? "" : mcVersion;
            this.kind = kind == null ? "" : kind;
        }
    }

    private static final class CachedVersionMeta {
        final long modified;
        final long size;
        final VersionMeta meta;

        CachedVersionMeta(long modified, long size, VersionMeta meta) {
            this.modified = modified;
            this.size = size;
            this.meta = meta;
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, CachedVersionMeta> VERSION_META =
            new java.util.concurrent.ConcurrentHashMap<>();

    // 实例名可能被改 以版本 JSON 为准
    public static String loader(Data.Instance ins) {
        VersionMeta meta = versionMeta(versionDir(ins));
        if (!meta.loader.isEmpty()) return meta.loader;
        String saved = normalizeLoader(ins.loader);
        if (!saved.isEmpty() && !"原版".equals(saved)) return saved;
        return loaderFromText((ins.name == null ? "" : ins.name) + " " + (ins.version == null ? "" : ins.version));
    }

    // Loader version from --fml.* arguments or the library coordinate
    public static String loaderVersion(Path versionDir) {
        return versionMeta(versionDir).loaderVersion;
    }

    // Vanilla version the instance runs on
    public static String mcVersion(Path versionDir) {
        return versionMeta(versionDir).mcVersion;
    }

    // Card subtitle, e.g. NeoForge 21.1.265 · 1.21.1
    public static String loaderSummary(String loader, String loaderVersion, String mcVersion) {
        if (loader == null || loader.isEmpty()) return "已导入的版本";
        StringBuilder sb = new StringBuilder(loader);
        if (loaderVersion != null && !loaderVersion.isEmpty()) sb.append(' ').append(loaderVersion);
        if (mcVersion != null && !mcVersion.isEmpty()) sb.append(" · ").append(mcVersion);
        return sb.toString();
    }

    // Only rewrites fields the auto import filled in, user descriptions and icons stay
    public static boolean applyLoaderInfo(Data.Instance ins, String loader, String loaderVersion, String mcVersion) {
        if (ins == null || loader == null || loader.isEmpty() || "原版".equals(loader)) return false;
        String oldLoader = ins.loader == null ? "" : ins.loader;
        String oldVersion = ins.loaderVersion == null ? "" : ins.loaderVersion;
        boolean wrong = oldLoader.isEmpty() || "原版".equals(oldLoader);
        boolean incomplete = oldLoader.equals(loader) && loaderVersion != null && !loaderVersion.isEmpty()
                && !loaderVersion.equals(oldVersion);
        if (!wrong && !incomplete) return false;
        ins.loader = loader;
        if (loaderVersion != null && !loaderVersion.isEmpty()) ins.loaderVersion = loaderVersion;
        String desc = ins.description == null ? "" : ins.description;
        if (desc.isEmpty() || desc.equals("已导入的版本")) ins.description = loaderSummary(loader, loaderVersion, mcVersion);
        if (ins.icon == null || ins.icon.isEmpty() || "Grass.png".equals(ins.icon)) ins.icon = icon(ins);
        return true;
    }

    // Old data can record NeoForge/Forge as vanilla, check every instance against its version JSON
    public static boolean reconcileLoaders(Data data) {
        if (data == null || data.instances == null) return false;
        boolean changed = false;
        for (Data.Instance ins : data.instances) {
            Path dir = versionDir(ins);
            if (dir == null) continue;
            if (applyLoaderInfo(ins, detectLoader(dir), loaderVersion(dir), mcVersion(dir))) changed = true;
        }
        return changed;
    }

    public static String icon(Data.Instance ins) {
        String custom = customIcon(ins.icon);
        if (!custom.isEmpty()) return custom;
        String logo = localLogo(ins);
        if (!logo.isEmpty()) return logo;
        String loader = loader(ins);
        String icon = iconForLoader(loader);
        if (!icon.isEmpty()) return icon;
        return iconForKind(kind(ins));
    }

    // 整合包会在版本目录里放图标
    private static String localLogo(Data.Instance ins) {
        Path dir = versionDir(ins);
        if (dir == null || !Files.isDirectory(dir)) return "";
        String[] names = {"TCL/Logo.png", "TCL/logo.png",
                "icon.png", "pack.png", "logo.png"};
        for (String name : names) {
            Path file = dir.resolve(name).normalize();
            if (!file.startsWith(dir) || !Files.isRegularFile(file)) continue;
            try {
                long size = Files.size(file);
                if (size > 0 && size <= 8L * 1024 * 1024) return file.toAbsolutePath().toString();
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    public static String detectLoader(Path versionDir) {
        VersionMeta meta = versionMeta(versionDir);
        if (!meta.loader.isEmpty()) return meta.loader;
        return loaderFromText(versionDir == null ? "" : versionDir.getFileName().toString());
    }

    private static String kind(Data.Instance ins) {
        VersionMeta meta = versionMeta(versionDir(ins));
        if (!meta.kind.isEmpty()) return meta.kind;
        return kindFromId((ins.version == null ? "" : ins.version) + " " + (ins.name == null ? "" : ins.name));
    }

    private static String customIcon(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty()) return "";
        try {
            if (name.startsWith("Icons/")) {
                Path base = Theme.iconDir().toAbsolutePath().normalize();
                Path file = base.resolve(name.substring(6)).normalize();
                return file.startsWith(base) && Files.isRegularFile(file) ? name : "";
            }
            if (name.startsWith("Skins/")) {
                Path base = Theme.skinDir().toAbsolutePath().normalize();
                Path file = base.resolve(name.substring(6)).normalize();
                return file.startsWith(base) && Files.isRegularFile(file) ? name : "";
            }
            if (!name.startsWith("\\\\") && !name.startsWith("//")) {
                Path file = Paths.get(name);
                if (file.isAbsolute() && Files.isRegularFile(file)) return name;
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private static String iconForLoader(String loader) {
        if (loader == null) return "";
        return switch (loader) {
            case "Fabric", "LegacyFabric", "Quilt" -> "Fabric.png";
            case "Forge", "Cleanroom" -> "Anvil.png";
            case "NeoForge" -> "NeoForge.png";
            case "OptiFine" -> "GrassPath.png";
            case "LiteLoader" -> "Egg.png";
            default -> "";
        };
    }

    private static String iconForKind(String kind) {
        return switch (kind) {
            case "snapshot" -> "CommandBlock.png";
            case "old" -> "CobbleStone.png";
            case "special" -> "GoldBlock.png";
            default -> "Grass.png";
        };
    }

    private static String normalizeLoader(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) return "";
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("neoforge") || lower.contains("neo-forge")) return "NeoForge";
        if (lower.contains("cleanroom")) return "Cleanroom";
        if (lower.contains("legacyfabric") || lower.contains("legacy-fabric")) return "LegacyFabric";
        if (lower.contains("fabric")) return "Fabric";
        if (lower.contains("quilt")) return "Quilt";
        if (lower.contains("forge")) return "Forge";
        if (lower.contains("optifine")) return "OptiFine";
        if (lower.contains("liteloader")) return "LiteLoader";
        if ("原版".equals(text) || "vanilla".equals(lower)) return "原版";
        return text;
    }

    private static String loaderFromText(String raw) {
        String lower = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
        if (lower.contains("neoforge") || lower.contains("neo-forge")) return "NeoForge";
        if (lower.contains("fabric")) return "Fabric";
        if (lower.contains("forge")) return "Forge";
        if (lower.contains("quilt")) return "Quilt";
        if (lower.contains("optifine")) return "OptiFine";
        if (lower.contains("liteloader")) return "LiteLoader";
        return "";
    }

    private static String kindFromId(String raw) {
        String id = raw == null ? "" : raw.trim();
        String lower = id.toLowerCase(Locale.ROOT);
        if (lower.contains("∞") || lower.contains("shareware") || lower.contains("oneblockatatime")
                || lower.contains("potato") || lower.contains("craftmine") || lower.contains("23w13a_or_b")
                || lower.contains("15w14a") || lower.contains("20w14infinite") || lower.contains("love and hugs")) {
            return "special";
        }
        if (lower.startsWith("a1.") || lower.startsWith("b1.") || lower.startsWith("c0.")
                || lower.startsWith("inf-") || lower.startsWith("in-") || lower.startsWith("rd-")) {
            return "old";
        }
        if (lower.matches("^\\d{2}w\\d{2}[a-z].*") || lower.contains("snapshot")) return "snapshot";
        return "release";
    }

    private static VersionMeta versionMeta(Path dir) {
        if (dir == null) return new VersionMeta("", "", "", "");
        String name = dir.getFileName() == null ? "" : dir.getFileName().toString();
        Path json = dir.resolve(name + ".json");
        return readVersionMeta(json, 0, new java.util.HashSet<>());
    }

    private static VersionMeta readVersionMeta(Path file, int depth, java.util.Set<String> seen) {
        if (depth > 4 || file == null || !Files.isRegularFile(file)) return new VersionMeta("", "", "", "");
        try {
            String key = file.toAbsolutePath().normalize().toString();
            if (!seen.add(key)) return new VersionMeta("", "", "", "");
            long modified = Files.getLastModifiedTime(file).toMillis();
            long size = Files.size(file);
            if (size <= 0 || size > MAX_VERSION_JSON) return new VersionMeta("", "", "", "");
            CachedVersionMeta cached = VERSION_META.get(key);
            if (cached != null && cached.modified == modified && cached.size == size) return cached.meta;

            String text;
            try (java.io.InputStream in = Files.newInputStream(file)) {
                text = new String(Io.read(in, MAX_VERSION_JSON), StandardCharsets.UTF_8);
            }
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            java.util.Map<String, Object> root = Json.obj(Json.parse(text));
            String ownLoader = detectLoader(root);
            String ownLoaderVersion = detectLoaderVersion(root);
            String ownMcVersion = detectMcVersion(root);
            String type = Json.str(root, "type", "").trim().toLowerCase(Locale.ROOT);
            String ownKind = "";
            if (!type.isEmpty()) {
                if (type.startsWith("old_")) ownKind = "old";
                else if ("snapshot".equals(type)) ownKind = "snapshot";
                else if ("release".equals(type)) ownKind = "release";
                else ownKind = "release";
            }
            // 愚人节版本在清单里也是 snapshot 图标要用金块
            if ("special".equals(kindFromId(Json.str(root, "id", "")))) ownKind = "special";

            String inherit = Json.str(root, "inheritsFrom", "").trim();
            VersionMeta base = new VersionMeta("", "", "", "");
            if (!inherit.isEmpty() && depth < 4) {
                Path rootDir = file.getParent() == null ? null : file.getParent().getParent();
                if (rootDir != null) {
                    String safe = Paths.get(inherit).getFileName() == null ? "" : Paths.get(inherit).getFileName().toString();
                    Path baseDir = rootDir.resolve(safe).normalize();
                    if (baseDir.startsWith(rootDir) && !safe.isEmpty()) {
                        base = readVersionMeta(baseDir.resolve(safe + ".json"), depth + 1, seen);
                    }
                }
            }

            String loader = ownLoader;
            if (loader.isEmpty()) loader = base.loader;
            if (loader.isEmpty()) loader = loaderFromText(Json.str(root, "id", ""));
            String loaderVersion = ownLoaderVersion;
            if (loaderVersion.isEmpty()) loaderVersion = base.loaderVersion;
            String mcVersion = ownMcVersion;
            if (mcVersion.isEmpty()) mcVersion = base.mcVersion;
            String kind = base.kind;
            if (kind.isEmpty()) kind = ownKind;
            if (kind.isEmpty()) kind = kindFromId(Json.str(root, "id", ""));
            VersionMeta meta = new VersionMeta(loader, loaderVersion, mcVersion, kind);
            if (VERSION_META.size() >= 512) VERSION_META.clear();
            VERSION_META.put(key, new CachedVersionMeta(modified, size, meta));
            return meta;
        } catch (Exception e) {
            return new VersionMeta("", "", "", "");
        }
    }

    // Newer Forge / NeoForge may drop the forge artifact from libraries but keep --fml.* arguments
    private static String detectLoader(java.util.Map<String, Object> root) {
        boolean neo = !fmlArg(root, "--fml.neoForgeVersion").isEmpty();
        boolean forge = !fmlArg(root, "--fml.forgeVersion").isEmpty();
        boolean fabric = false;
        boolean quilt = false;
        boolean optifine = false;
        boolean lite = false;
        for (Object value : Json.arr(root.get("libraries"))) {
            String name = Json.str(Json.obj(value), "name", "").toLowerCase(Locale.ROOT);
            if (name.startsWith("net.neoforged:") || name.startsWith("net.neoforged.")) neo = true;
            else if (name.startsWith("net.minecraftforge:")) forge = true;
            else if (name.startsWith("net.fabricmc:fabric-loader")) fabric = true;
            else if (name.startsWith("org.quiltmc:quilt-loader")) quilt = true;
            else if (name.startsWith("optifine:optifine")) optifine = true;
            else if (name.startsWith("com.mumfrey:liteloader")) lite = true;
        }
        if (!neo && !forge && !fabric && !quilt && !optifine && !lite) {
            String mainClass = Json.str(root, "mainClass", "").toLowerCase(Locale.ROOT);
            if (mainClass.contains("net.fabricmc.loader")) fabric = true;
            else if (mainClass.contains("net.neoforged")) neo = true;
            else if (mainClass.contains("net.minecraft.launchwrapper")) forge = true;
        }
        if (neo) return "NeoForge";
        if (forge) return "Forge";
        if (fabric) return "Fabric";
        if (quilt) return "Quilt";
        if (optifine) return "OptiFine";
        if (lite) return "LiteLoader";
        return "";
    }

    // The item right after a --fml.xxx argument holds its value
    private static String fmlArg(java.util.Map<String, Object> root, String key) {
        Object raw = root.get("arguments");
        if (!(raw instanceof java.util.Map)) return "";
        java.util.Map<String, Object> arguments = Json.obj(raw);
        for (String group : new String[]{"game", "jvm"}) {
            java.util.List<Object> list = Json.arr(arguments.get(group));
            for (int i = 0; i + 1 < list.size(); i++) {
                Object item = list.get(i);
                String text = item instanceof String ? ((String) item).trim() : "";
                if (!key.equals(text)) continue;
                Object next = list.get(i + 1);
                String value = next instanceof String ? ((String) next).trim() : "";
                if (!value.isEmpty()) return value;
            }
        }
        return "";
    }

    private static String detectLoaderVersion(java.util.Map<String, Object> root) {
        String neo = fmlArg(root, "--fml.neoForgeVersion");
        if (!neo.isEmpty()) return neo;
        String forge = fmlArg(root, "--fml.forgeVersion");
        if (!forge.isEmpty()) return forge;
        for (Object value : Json.arr(root.get("libraries"))) {
            String name = Json.str(Json.obj(value), "name", "");
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith("net.neoforged:neoforge:") || lower.startsWith("net.neoforged:forge:")
                    || lower.startsWith("net.fabricmc:fabric-loader:")
                    || lower.startsWith("org.quiltmc:quilt-loader:")
                    || lower.startsWith("net.minecraftforge:forge:")) {
                String version = artifactVersion(name);
                if (!version.isEmpty()) return version;
            }
        }
        return "";
    }

    private static String detectMcVersion(java.util.Map<String, Object> root) {
        String mc = fmlArg(root, "--fml.mcVersion");
        if (!mc.isEmpty()) return mc;
        String client = Json.str(root, "clientVersion", "").trim();
        if (!client.isEmpty()) return client;
        return "";
    }

    // group:artifact:version[:classifier]
    private static String artifactVersion(String name) {
        String[] parts = name == null ? new String[0] : name.split(":");
        if (parts.length < 3) return "";
        return parts[2].trim();
    }

    public static List<String> collections(Data.Instance ins) {
        List<String> result = new ArrayList<>();
        String raw = read(ins, "Collections");
        if (raw.isEmpty()) return result;
        for (String part : raw.split("\\|")) {
            String one = part.trim();
            if (!one.isEmpty() && !result.contains(one)) result.add(one);
        }
        return result;
    }

    public static void setCollections(Data.Instance ins, List<String> items) {
        List<String> clean = new ArrayList<>();
        if (items != null) {
            for (String one : items) {
                String trimmed = one == null ? "" : one.trim();
                if (!trimmed.isEmpty() && !clean.contains(trimmed)) clean.add(trimmed);
            }
        }
        write(ins, "Collections", String.join("|", clean));
    }

    public static void addTo(Data.Instance ins, String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) return;
        CollectionsStore.ensure(trimmed);
        List<String> owned = collections(ins);
        if (owned.contains(trimmed)) return;
        owned.add(trimmed);
        setCollections(ins, owned);
    }

    public static void removeFrom(Data.Instance ins, String name) {
        List<String> owned = collections(ins);
        if (!owned.remove(name)) return;
        setCollections(ins, owned);
    }

    public static final class CollectionsStore {

        private CollectionsStore() {
        }

        public static Path storePath() {
            return Data.get().baseDir().resolve("Collections.json");
        }

        public static List<String> listAll() {
            List<String> out = new ArrayList<>();
            try {
                Path file = storePath();
                if (!Files.isRegularFile(file)) return out;
                String text;
                try (java.io.InputStream in = Files.newInputStream(file)) {
                    text = new String(Io.read(in, 1024L * 1024), StandardCharsets.UTF_8);
                }
                if (text.startsWith("\uFEFF")) text = text.substring(1);
                Object root = Json.parse(text);
                for (Object one : Json.arr(root, "Collections")) {
                    String name = one == null ? "" : String.valueOf(one).trim();
                    if (!name.isEmpty() && !out.contains(name)) out.add(name);
                }
            } catch (Exception e) {
                Errors.error("读取实例合集失败", e, Errors.Behavior.NONE);
            }
            return out;
        }

        public static void saveAll(List<String> items) {
            try {
                List<String> clean = new ArrayList<>();
                if (items != null) {
                    for (String one : items) {
                        String trimmed = one == null ? "" : one.trim();
                        if (!trimmed.isEmpty() && !clean.contains(trimmed)) clean.add(trimmed);
                    }
                }
                StringBuilder sb = new StringBuilder("{\n  \"Version\": 1,\n  \"Collections\": [");
                for (int i = 0; i < clean.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(Json.quote(clean.get(i)));
                }
                sb.append("]\n}\n");
                Path file = storePath();
                Files.createDirectories(file.getParent());
                Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                Errors.error("保存实例合集失败", e);
            }
        }

        public static boolean ensure(String name) {
            String trimmed = name == null ? "" : name.trim();
            if (trimmed.isEmpty()) return false;
            List<String> items = listAll();
            if (items.contains(trimmed)) return false;
            items.add(trimmed);
            saveAll(items);
            return true;
        }

        public static String validateName(String name, String ignore) {
            String trimmed = name == null ? "" : name.trim();
            if (trimmed.isEmpty()) return "合集名不能为空。";
            if (trimmed.length() > 32) return "合集名不能超过 32 个字符。";
            for (char c : INVALID_NAME_CHARS.toCharArray()) {
                if (trimmed.indexOf(c) >= 0) return "合集名不能包含 : 或 | 。";
            }
            if (!trimmed.equals(ignore) && listAll().contains(trimmed)) return "已存在同名合集。";
            return "";
        }

        public static void rename(String oldName, String newName) {
            String trimmed = newName == null ? "" : newName.trim();
            if (oldName == null || oldName.isEmpty() || trimmed.isEmpty()) return;
            List<String> items = listAll();
            int index = items.indexOf(oldName);
            if (index < 0) return;
            items.set(index, trimmed);
            saveAll(items);
            for (Data.Instance ins : new ArrayList<>(Data.get().instances)) {
                List<String> owned = collections(ins);
                if (owned.remove(oldName)) {
                    if (!owned.contains(trimmed)) owned.add(trimmed);
                    setCollections(ins, owned);
                }
            }
        }

        public static void delete(String name) {
            if (name == null || name.isEmpty()) return;
            List<String> items = listAll();
            if (!items.remove(name)) return;
            saveAll(items);
            for (Data.Instance ins : new ArrayList<>(Data.get().instances)) {
                List<String> owned = collections(ins);
                if (owned.remove(name)) setCollections(ins, owned);
            }
        }
    }
}
