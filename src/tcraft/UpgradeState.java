package tcraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

// Upgrade marker: from/to written before the jar swap, read and deleted on first start
public final class UpgradeState {

    public static final class Notice {
        public final String from;
        public final String to;
        public final int versions;
        public final String changelog;

        Notice(String from, String to, int versions, String changelog) {
            this.from = from;
            this.to = to;
            this.versions = versions;
            this.changelog = changelog;
        }
    }

    private UpgradeState() {
    }

    private static Path file() {
        return Resources.home().resolve("update").resolve("last-upgrade.properties");
    }

    // Written after the download is verified, before the running jar is replaced
    public static void pending(String from, String to, int versions, String changelog) {
        write(from, to, versions, changelog, "true");
    }

    // Called once the new jar is in place
    public static void applied() {
        Properties p = read();
        if (p == null) return;
        p.setProperty("pending", "false");
        write(p);
    }

    // Read once then deleted; a failed delete leaves the file marked consumed so the notice never repeats
    public static Notice readAndClear() {
        Properties p = read();
        if (p == null) return null;
        Notice notice = null;
        boolean installed = !"true".equalsIgnoreCase(p.getProperty("pending", "false"));
        boolean consumed = "true".equalsIgnoreCase(p.getProperty("consumed", "false"));
        if (installed && !consumed) {
            String from = p.getProperty("from", "").trim();
            String to = p.getProperty("to", "").trim();
            if (!from.isEmpty() && !to.isEmpty()) {
                int versions;
                try {
                    versions = Math.max(1, Integer.parseInt(p.getProperty("versions", "1").trim()));
                } catch (Exception e) {
                    versions = 1;
                }
                notice = new Notice(from, to, versions, p.getProperty("changelog", ""));
            }
        }
        consume();
        return notice;
    }

    private static void consume() {
        try {
            Files.deleteIfExists(file());
        } catch (IOException e) {
            Properties p = new Properties();
            p.setProperty("consumed", "true");
            write(p);
        }
    }

    private static Properties read() {
        Path f = file();
        if (!Files.isRegularFile(f)) return null;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            p.load(r);
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    private static void write(String from, String to, int versions, String changelog, String pending) {
        Properties p = new Properties();
        p.setProperty("pending", pending);
        p.setProperty("from", from == null ? "" : from);
        p.setProperty("to", to == null ? "" : to);
        p.setProperty("versions", String.valueOf(Math.max(1, versions)));
        p.setProperty("changelog", changelog == null ? "" : changelog);
        write(p);
    }

    private static void write(Properties p) {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                p.store(w, "TCraft Launcher self-update");
            }
        } catch (IOException ignored) {
        }
    }
}
