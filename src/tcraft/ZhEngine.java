package tcraft;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.zip.GZIPInputStream;

public final class ZhEngine {

    private ZhEngine() {
    }

    static final String DATA_FILE = "zh-engine.tsv.gz";
    static final String META_FILE = "meta.txt";

    static final class Project {
        final String type;
        final String slug;
        final String zh;
        final String en;
        final String key;
        final boolean direct;

        Project(String type, String slug, String zh, String en, boolean direct) {
            this.type = type;
            this.slug = slug;
            this.zh = zh;
            this.en = en;
            this.key = normKey(zh);
            this.direct = direct;
        }
    }

    public static final class Plan {
        public final String englishQuery;
        public final String chineseQuery;
        public final List<Project> direct;
        private final Map<String, Integer> boost;

        Plan(String englishQuery, String chineseQuery, List<Project> direct, Map<String, Integer> boost) {
            this.englishQuery = englishQuery;
            this.chineseQuery = chineseQuery;
            this.direct = direct;
            this.boost = boost;
        }

        public int score(String slug, String title) {
            int best = 0;
            Integer bySlug = boost.get(normKey(slug));
            if (bySlug != null) best = bySlug;
            Integer byTitle = boost.get(normKey(title));
            if (byTitle == null) byTitle = boost.get(normTitle(title));
            if (byTitle != null && byTitle > best) best = byTitle;
            return best;
        }

        public String displayName(String slug, String title) {
            return zhName(slug, title);
        }
    }

    private static final Map<String, String> TERMS = new HashMap<>(16384);
    private static final Map<String, Project> NAMES = new HashMap<>(16384);
    private static final Map<String, Project> SLUGS = new HashMap<>(16384);
    private static final Map<String, Project> EN = new HashMap<>(16384);
    private static final List<Project> PROJECTS = new ArrayList<>(12000);
    private static final Map<Character, List<Project>> BY_CHAR = new HashMap<>(1024);
    private static final Map<Character, Character> T2S = new HashMap<>(512);
    private static final Object LOCK = new Object();

    private static volatile boolean loaded;
    private static volatile boolean warming;
    private static volatile int maxKey = 1;
    private static volatile int version;

    public static Path dir() {
        return Resources.home().resolve("engine");
    }

    public static Path dataFile() {
        return dir().resolve(DATA_FILE);
    }

    public static Path metaFile() {
        return dir().resolve(META_FILE);
    }

    public static boolean chineseUi() {
        return Lang.mode == 0 || Lang.mode == 2;
    }

    public static boolean installed() {
        // 旧版本更新时可能只留下词库或 version.txt，meta 缺失不应让整份中文失效。
        return Files.isRegularFile(dataFile())
                && (Files.isRegularFile(metaFile()) || Files.isRegularFile(dir().resolve("version.txt")));
    }

    /**
     * 新版内置一份引擎；首次运行或更新覆盖后自动铺到用户目录。
     * 老版本目录里已有词库时不覆盖，保留用户手动更新的版本。
     */
    public static void ensureBundled() {
        try {
            Path dir = dir();
            Files.createDirectories(dir);
            Path data = dataFile();
            if (!Files.isRegularFile(data)) {
                try (InputStream in = ZhEngine.class.getResourceAsStream("/engine/" + DATA_FILE)) {
                    if (in != null) Files.copy(in, data, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            Path versionFile = dir.resolve("version.txt");
            if (!Files.isRegularFile(versionFile)) {
                try (InputStream in = ZhEngine.class.getResourceAsStream("/engine/version.txt")) {
                    if (in != null) Files.copy(in, versionFile, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            if (Files.isRegularFile(data) && !Files.isRegularFile(metaFile())) {
                if (Files.isRegularFile(versionFile)) {
                    Files.copy(versionFile, metaFile(), StandardCopyOption.REPLACE_EXISTING);
                } else {
                    try (InputStream in = ZhEngine.class.getResourceAsStream("/engine/version.txt")) {
                        if (in != null) Files.copy(in, metaFile(), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        } catch (Exception ignored) {
            // 引擎是增强功能，失败时仍可正常使用启动器
        }
    }

    public static int version() {
        if (version > 0) return version;
        Properties p = readMeta();
        try {
            version = Integer.parseInt(p.getProperty("version", "0").trim());
        } catch (NumberFormatException e) {
            version = 0;
        }
        return version;
    }

    public static Properties readMeta() {
        Properties p = new Properties();
        Path meta = metaFile();
        if (!Files.isRegularFile(meta)) {
            Path fallback = dir().resolve("version.txt");
            if (Files.isRegularFile(fallback)) meta = fallback;
        }
        try (BufferedReader r = Files.newBufferedReader(meta, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (Exception ignored) {
        }
        if (p.isEmpty()) {
            try (InputStream in = ZhEngine.class.getResourceAsStream("/engine/version.txt")) {
                if (in != null) p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (Exception ignored) {
            }
        }
        return p;
    }

    public static int termCount() {
        loadIfNeeded();
        return TERMS.size();
    }

    public static int projectCount() {
        loadIfNeeded();
        return PROJECTS.size();
    }

    public static void reload() {
        synchronized (LOCK) {
            loaded = false;
            version = 0;
            TERMS.clear();
            NAMES.clear();
            SLUGS.clear();
            EN.clear();
            PROJECTS.clear();
            BY_CHAR.clear();
            T2S.clear();
            maxKey = 1;
        }
        loadIfNeeded();
    }

    // 引擎文件解压/建索引会占用一段时间，绝不能放在 JavaFX 线程上做
    public static void reloadAsync(Runnable done) {
        Thread t = new Thread(() -> {
            reload();
            if (done != null) {
                javafx.application.Platform.runLater(done);
            }
        }, "TCL-ZhEngine-Reload");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    public static void warmUp() {
        if (!chineseUi() || !installed() || loaded || warming) return;
        warming = true;
        Thread t = new Thread(() -> {
            try {
                loadIfNeeded();
            } finally {
                warming = false;
            }
        }, "TCL-ZhEngine-Warmup");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void loadIfNeeded() {
        if (loaded || !installed()) return;
        synchronized (LOCK) {
            if (loaded) return;
            TERMS.clear();
            NAMES.clear();
            SLUGS.clear();
            EN.clear();
            PROJECTS.clear();
            BY_CHAR.clear();
            T2S.clear();
            maxKey = 1;
            Path file = dataFile();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    new GZIPInputStream(Files.newInputStream(file)), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.isEmpty() || line.charAt(0) == '#') continue;
                    String[] c = splitTabs(line);
                    if (c.length < 2) continue;
                    switch (c[0]) {
                        case "T" -> addTerm(c);
                        case "P" -> addProject(c);
                        case "S" -> addPair(c);
                        default -> {
                        }
                    }
                }
                loaded = true;
            } catch (Exception e) {
                loaded = false;
                log("中文引擎加载失败：" + Log.describe(e));
            }
        }
    }

    private static String[] splitTabs(String line) {
        int count = 1;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '\t') count++;
        }
        String[] out = new String[count];
        int start = 0;
        int index = 0;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '\t') {
                out[index++] = line.substring(start, i);
                start = i + 1;
            }
        }
        out[index] = line.substring(start);
        return out;
    }

    private static void addTerm(String[] c) {
        if (c.length < 3) return;
        String key = normKey(c[1]);
        String en = c[2].trim();
        if (key.isEmpty() || en.isEmpty()) return;
        TERMS.putIfAbsent(key, en);
        if (key.length() > maxKey) maxKey = key.length();
    }

    private static void addProject(String[] c) {
        if (c.length < 5) return;
        String type = c[1].trim().toLowerCase(Locale.ROOT);
        String slug = c[2].trim();
        String zh = c[3].trim();
        String en = c[4].trim();
        String aliases = c.length > 5 ? c[5].trim() : "";
        boolean direct = c.length < 7 || !"0".equals(c[6].trim());
        if (type.isEmpty() || slug.isEmpty() || zh.isEmpty() || en.isEmpty()) return;
        Project p = new Project(type, slug, zh, en, direct);
        if (p.key.isEmpty()) return;
        NAMES.putIfAbsent(p.key, p);
        if (!aliases.isEmpty()) {
            int start = 0;
            while (start <= aliases.length()) {
                int end = aliases.indexOf('|', start);
                if (end < 0) end = aliases.length();
                String ak = normKey(aliases.substring(start, end));
                if (!ak.isEmpty()) NAMES.putIfAbsent(ak, p);
                if (end == aliases.length()) break;
                start = end + 1;
            }
        }
        SLUGS.putIfAbsent(normKey(slug), p);
        EN.putIfAbsent(normKey(en), p);
        PROJECTS.add(p);
        if (p.key.length() >= 2) {
            for (int i = 0; i < p.key.length(); i++) {
                char ch = p.key.charAt(i);
                if (p.key.indexOf(ch) == i) {
                    BY_CHAR.computeIfAbsent(ch, k -> new ArrayList<>()).add(p);
                }
            }
        }
        if (p.key.length() > maxKey) maxKey = p.key.length();
    }

    private static void addPair(String[] c) {
        if (c.length < 3 || c[1].isEmpty() || c[2].isEmpty()) return;
        T2S.put(c[1].charAt(0), c[2].charAt(0));
    }

    public static String toSimplified(String s) {
        if (s == null || s.isEmpty() || T2S.isEmpty()) return s;
        StringBuilder b = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            Character v = T2S.get(c);
            if (v != null) {
                if (b == null) b = new StringBuilder(s);
                b.setCharAt(i, v);
            }
        }
        return b == null ? s : b.toString();
    }

    static String normKey(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\uFF01' && c <= '\uFF5E') c = (char) (c - 0xFEE0);
            if (c >= 'A' && c <= 'Z') c = (char) (c + 32);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || isHan(c)) b.append(c);
        }
        return b.toString();
    }

    static String normTitle(String s) {
        String key = normKey(s);
        if (key.startsWith("the") && key.length() > 3) return key.substring(3);
        return key;
    }

    static boolean isHan(char c) {
        if (c >= '\u4E00' && c <= '\u9FFF') return true;
        return Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN;
    }

    public static boolean hasHan(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (isHan(s.charAt(i))) return true;
        }
        return false;
    }

    private static boolean typeOk(Project p, String type) {
        return type == null || type.isEmpty() || p.type.equals(type);
    }

    private static final class Match {
        final Project project;
        final String term;
        final int len;

        Match(Project project, String term, int len) {
            this.project = project;
            this.term = term;
            this.len = len;
        }
    }

    private static Match longest(String s, int from, String type) {
        int max = Math.min(maxKey, s.length() - from);
        for (int len = max; len >= 1; len--) {
            String sub = s.substring(from, from + len);
            Project p = NAMES.get(sub);
            if (p != null && typeOk(p, type)) return new Match(p, null, len);
            String term = TERMS.get(sub);
            if (term != null) return new Match(null, term, len);
        }
        return null;
    }

    public static Plan plan(String raw, String type) {
        if (raw == null) return null;
        if (!chineseUi()) return null;
        String query = raw.trim();
        if (query.isEmpty() || !hasHan(query) || !installed()) return null;
        loadIfNeeded();
        if (!loaded) return null;
        String simp = toSimplified(query);
        String key = normKey(simp);
        if (key.isEmpty()) return null;

        Map<String, Integer> boost = new HashMap<>();
        List<Project> direct = new ArrayList<>(2);
        List<String> parts = new ArrayList<>(6);
        Project exact = NAMES.get(key);
        if (exact != null && typeOk(exact, type)) {
            if (exact.direct) direct.add(exact);
            boost.put(normKey(exact.slug), 1000);
            boost.put(normKey(exact.en), 1000);
        }
        Project best = exact != null && typeOk(exact, type) ? exact : null;
        int bestScore = best == null ? 0 : 2000;
        List<Project> candidates = new ArrayList<>(16);
        if (key.length() >= 2) {
            int limit = Math.min(maxKey, key.length());
            for (int from = 0; from < key.length() - 1; from++) {
                int maxLen = Math.min(limit, key.length() - from);
                for (int len = 2; len <= maxLen; len++) {
                    String sub = key.substring(from, from + len);
                    Project p = NAMES.get(sub);
                    if (p != null && p != exact && p.key.equals(sub) && typeOk(p, type)) {
                        addCandidate(candidates, p);
                    }
                }
            }
            List<Project> bucket = BY_CHAR.get(key.charAt(0));
            if (bucket != null) {
                for (Project p : bucket) {
                    if (p != exact && typeOk(p, type) && p.key.contains(key)) {
                        addCandidate(candidates, p);
                    }
                }
            }
        }
        for (Project p : candidates) {
            int score = 500 + Math.min(p.key.length(), key.length()) * 10;
            if (p.key.length() > key.length()) {
                score -= Math.min(8, p.key.length() - key.length());
            }
            Integer old = boost.get(normKey(p.slug));
            if (old == null || old < score) boost.put(normKey(p.slug), score);
            Integer oldEn = boost.get(normKey(p.en));
            if (oldEn == null || oldEn < score) boost.put(normKey(p.en), score);
            if (score > bestScore) {
                best = p;
                bestScore = score;
            }
        }
        if (best != null && best != exact) {
            boost.put(normKey(best.slug), Math.max(bestScore, 900));
            boost.put(normKey(best.en), Math.max(bestScore, 900));
        }

        boolean wholeProject = best != null && best.key.contains(key);
        if (wholeProject) {
            addPart(parts, best.en);
        } else {
            StringBuilder leftover = new StringBuilder();
            for (int i = 0; i < key.length();) {
                Match m = longest(key, i, type);
                if (m == null) {
                    leftover.append(key.charAt(i));
                    i++;
                    continue;
                }
                if (m.project != null) {
                    addPart(parts, m.project.en);
                    if (m.project.key.equals(key) && m.project.direct && !direct.contains(m.project)) direct.add(m.project);
                } else {
                    addPart(parts, m.term);
                }
                i += m.len;
            }
            if (leftover.length() > 0) addPart(parts, leftover.toString());
        }
        if (parts.isEmpty()) addPart(parts, query);
        String english = String.join(" ", parts);
        if (english.length() > 120) english = english.substring(0, 120);
        return new Plan(english, query, direct, boost);
    }

    private static void addCandidate(List<Project> out, Project p) {
        if (!out.contains(p)) out.add(p);
    }

    private static void addPart(List<String> parts, String value) {
        if (parts.size() >= 6) return;
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) return;
        for (String old : parts) {
            if (old.equalsIgnoreCase(v)) return;
        }
        if (v.length() > 40) v = v.substring(0, 40);
        parts.add(v);
    }

    public static String zhName(String slug, String title) {
        if (!installed()) return "";
        loadIfNeeded();
        Project p = SLUGS.get(normKey(slug));
        if (p == null) p = EN.get(normKey(title));
        if (p == null) p = EN.get(normTitle(title));
        return p == null ? "" : p.zh;
    }

    public static void uninstall() {
        try {
            Files.deleteIfExists(dataFile());
            Files.deleteIfExists(metaFile());
        } catch (IOException e) {
            log("中文引擎删除失败：" + Log.describe(e));
        }
        reload();
    }

    private static void log(String message) {
        try {
            Data.get().log(message);
        } catch (Throwable ignored) {
        }
    }
}
