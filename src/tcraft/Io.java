package tcraft;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

// 有界读取 防压缩包单条目撑爆内存或磁盘
final class Io {

    private Io() {
    }

    static byte[] read(InputStream in, long max) throws IOException {
        if (max <= 0 || max >= Integer.MAX_VALUE - 8) throw new IOException("读取上限无效");
        byte[] data = in.readNBytes((int) max + 1);
        if (data.length > max) throw new IOException("内容超过读取上限 " + max + " 字节");
        return data;
    }

    static long copy(InputStream in, OutputStream out, long max) throws IOException {
        byte[] buffer = new byte[65536];
        long total = 0;
        int n;
        while ((n = in.read(buffer)) >= 0) {
            if (n == 0) continue;
            if (total > max - n) throw new IOException("内容超过写入上限 " + max + " 字节");
            out.write(buffer, 0, n);
            total += n;
        }
        return total;
    }

    // Best-effort recursive delete, never throws.
    static void deleteTree(Path dir) {
        deleteTreeChecked(dir);
    }

    // Recursive delete, returns the first failure instead of throwing.
    static Exception deleteTreeChecked(Path dir) {
        if (dir == null || !Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) return null;
        if (Files.isSymbolicLink(dir)) {
            try {
                Files.deleteIfExists(dir);
                return null;
            } catch (Exception e) {
                return e;
            }
        }
        try {
            Exception[] first = new Exception[1];
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    try {
                        Files.deleteIfExists(file);
                    } catch (Exception e) {
                        if (first[0] == null) first[0] = e;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    if (first[0] == null) first[0] = exc;
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path folder, IOException exc) {
                    if (exc != null && first[0] == null) first[0] = exc;
                    try {
                        Files.deleteIfExists(folder);
                    } catch (Exception e) {
                        if (first[0] == null) first[0] = e;
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
            return first[0];
        } catch (Exception e) {
            return e;
        }
    }

    // Recursive delete for callers that must surface failure.
    static void deleteTreeOrThrow(Path dir) throws IOException {
        Exception e = deleteTreeChecked(dir);
        if (e instanceof IOException io) throw io;
        if (e != null) throw new IOException(e);
    }

    // Deletes regular files directly inside dir and returns how many were removed.
    static int clearFiles(Path dir) throws IOException {
        int removed = 0;
        if (!Files.isDirectory(dir) || Files.isSymbolicLink(dir)) return 0;
        try (var stream = Files.list(dir)) {
            var it = stream.filter(Files::isRegularFile).iterator();
            while (it.hasNext()) {
                try {
                    Files.delete(it.next());
                    removed++;
                } catch (Exception ignored) {
                }
            }
        }
        return removed;
    }

    static String sha256Hex(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) >= 0) {
                    digest.update(buf, 0, n);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 不可用", e);
        }
    }

    static String sha256Hex(byte[] data) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 不可用", e);
        }
    }

    // Replace a file atomically when the filesystem supports it, with a plain move fallback.
    static void moveAtomic(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // Copy a directory tree without following symlinks; returns copied file count.
    static int copyDirectory(Path src, Path dest) throws IOException {
        if (!Files.isDirectory(src)) throw new IOException("目录不存在：" + src);
        int[] count = new int[1];
        try (var walk = Files.walk(src)) {
            walk.forEach(p -> {
                if (Files.isSymbolicLink(p)) return;
                try {
                    Path target = dest.resolve(src.relativize(p).toString());
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(p, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        count[0]++;
                    }
                } catch (Exception e) {
                    throw new java.io.UncheckedIOException(new IOException(p.toString(), e));
                }
            });
        } catch (java.io.UncheckedIOException e) {
            throw e.getCause();
        }
        return count[0];
    }

    // One write path for small metadata files: unique temp, flush, atomic replace, cleanup.
    static void writeBytesAtomic(Path file, byte[] data) throws IOException {
        Path parent = parentOf(file);
        Files.createDirectories(parent);
        Path tmp = Files.createTempFile(parent, ".tcl-", ".tmp");
        try {
            Files.write(tmp, data);
            moveAtomic(tmp, file);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    static void writeStringAtomic(Path file, String text) throws IOException {
        Path parent = parentOf(file);
        Files.createDirectories(parent);
        Path tmp = Files.createTempFile(parent, ".tcl-", ".tmp");
        try {
            Files.writeString(tmp, text, java.nio.charset.StandardCharsets.UTF_8);
            moveAtomic(tmp, file);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    static void writeLinesAtomic(Path file, Iterable<? extends CharSequence> lines) throws IOException {
        Path parent = parentOf(file);
        Files.createDirectories(parent);
        Path tmp = Files.createTempFile(parent, ".tcl-", ".tmp");
        try {
            Files.write(tmp, lines, java.nio.charset.StandardCharsets.UTF_8);
            moveAtomic(tmp, file);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static Path parentOf(Path file) throws IOException {
        Path parent = file.getParent();
        if (parent == null) throw new IOException("目标路径没有父目录：" + file);
        return parent;
    }
}
