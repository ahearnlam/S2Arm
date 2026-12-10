package org.s2arm.android;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 第三方 Vulkan 驱动（Turnip 等）的玩家入口：驱动目录放进 <filesDir>/gpu_drivers/<名字>，
 * 选择写进 <externalFilesDir>/gpu_drivers/selected.txt（原生 android/native/direct_session.c 读它；
 * 裸名字解析成 <filesDir>/gpu_drivers/<名字>）。目录里要有 meta.json 的 libraryName 和那个库文件。
 * 上限与原生同口径（S2A_GPU_DRIVER_MAX_FILES / S2A_GPU_DRIVER_MAX_BYTES）。
 */
final class GpuDriverImport {
    static final String DIR = "gpu_drivers";
    static final int MAX_FILES = 256;
    static final long MAX_BYTES = 512L << 20;

    enum Reason { OK, NOT_ARCHIVE, TOO_MANY_FILES, TOO_LARGE, NO_META, NO_LIBRARY, NO_EXTERNAL, IO }

    static final class Result {
        final Reason reason;
        final String name;
        final String detail;
        Result(Reason reason, String name, String detail) { this.reason = reason; this.name = name; this.detail = detail; }
    }

    private static final Pattern LIBRARY = Pattern.compile("\"libraryName\"\\s*:\\s*\"([^\"\\\\/]+)\"");

    private GpuDriverImport() { }

    static File privateRoot(Context context) { return new File(context.getFilesDir(), DIR); }

    static File externalRoot(Context context) {
        File external = context.getExternalFilesDir(null);
        return external == null ? null : new File(external, DIR);
    }

    /** 当前选中的驱动名；没有 / 读不到 = null（走系统驱动）。 */
    static String current(Context context) {
        File root = externalRoot(context);
        if (root == null) return null;
        File file = new File(root, "selected.txt");
        if (!file.isFile()) return null;
        try {
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            int end = 0;
            while (end < text.length() && text.charAt(end) != '\n' && text.charAt(end) != '\r') end++;
            String name = text.substring(0, end).trim();
            return name.isEmpty() ? null : name;
        } catch (IOException unreadable) {
            return null;
        }
    }

    /** 恢复系统驱动：只删选择文件，驱动文件留着（换回来不用再导一遍）。 */
    static boolean clear(Context context) {
        File root = externalRoot(context);
        if (root == null) return false;
        File file = new File(root, "selected.txt");
        return !file.exists() || file.delete();
    }

    static Result importZip(Context context, Uri uri) {
        ContentResolver resolver = context.getContentResolver();
        String shown = displayName(resolver, uri);
        File work = null;
        try {
            work = workDir(context);
            File unpacked = new File(work, "z");
            try (android.os.ParcelFileDescriptor fd = resolver.openFileDescriptor(uri, "r")) {
                if (fd == null) return new Result(Reason.IO, null, "cannot open the picked file");
                File zip = new File("/proc/self/fd/" + fd.getFd());
                if (fd.getStatSize() < 0) {
                    zip = new File(work, "picked.zip");
                    try (InputStream in = resolver.openInputStream(uri)) {
                        if (in == null) return new Result(Reason.IO, null, "cannot open the picked file");
                        Files.copy(in, zip.toPath());
                    }
                }
                try {
                    GameMods.unpackZip(zip, shown, unpacked, MAX_FILES, MAX_BYTES);
                } catch (GameMods.Failure failure) {
                    return new Result(reasonOf(failure), null, shown);
                }
            }
            return finish(context, unpacked, baseName(shown));
        } catch (IOException error) {
            return new Result(Reason.IO, null, String.valueOf(error.getMessage()));
        } finally {
            deleteQuietly(work);
        }
    }

    static Result importTree(Context context, Uri tree) {
        ContentResolver resolver = context.getContentResolver();
        File work = null;
        try {
            work = workDir(context);
            Map<String, String> ids = new HashMap<>();
            Set<String> dirs = new HashSet<>();
            GameLibrary.walk(resolver, tree, ids, dirs);
            if (ids.size() > MAX_FILES) return new Result(Reason.TOO_MANY_FILES, null, String.valueOf(ids.size()));
            File root = new File(work, "z");
            Files.createDirectories(root.toPath());
            long total = 0;
            byte[] buffer = new byte[1 << 16];
            for (Map.Entry<String, String> entry : ids.entrySet()) {
                File target = GameMods.inside(root, entry.getKey());
                if (target == null) continue;
                if (dirs.contains(entry.getKey())) { Files.createDirectories(target.toPath()); continue; }
                Files.createDirectories(target.getParentFile().toPath());
                try (InputStream in = resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, entry.getValue()));
                     OutputStream out = new FileOutputStream(target)) {
                    if (in == null) return new Result(Reason.IO, null, entry.getKey());
                    for (int n; (n = in.read(buffer)) > 0; ) {
                        total += n;
                        if (total > MAX_BYTES) return new Result(Reason.TOO_LARGE, null, entry.getKey());
                        out.write(buffer, 0, n);
                    }
                }
            }
            String shown = displayName(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)));
            return finish(context, root, baseName(shown));
        } catch (IOException error) {
            return new Result(Reason.IO, null, String.valueOf(error.getMessage()));
        } finally {
            deleteQuietly(work);
        }
    }

    private static Reason reasonOf(GameMods.Failure failure) {
        switch (failure.message.kind) {
            case NOT_ARCHIVE: return Reason.NOT_ARCHIVE;
            case TOO_MANY_FILES: return Reason.TOO_MANY_FILES;
            case TOO_LARGE: return Reason.TOO_LARGE;
            default: return Reason.IO;
        }
    }

    /** 认出驱动目录（meta.json 在根或唯一一层子目录里）→ 校验 → 落到 <filesDir>/gpu_drivers/<名字> → 写选择。 */
    private static Result finish(Context context, File root, String fallbackName) throws IOException {
        File driver = driverRoot(root);
        if (driver == null) return new Result(Reason.NO_META, null, null);
        String library = libraryName(driver);
        if (library == null || !new File(driver, library).isFile()) return new Result(Reason.NO_LIBRARY, null, library);
        String name = safeName(driver == root ? fallbackName : driver.getName());
        if (name == null) name = safeName(fallbackName);
        if (name == null) return new Result(Reason.IO, null, "unusable name");
        File target = new File(privateRoot(context), name);
        if (target.exists()) GameMods.deleteTree(target.toPath());
        Files.createDirectories(target.getParentFile().toPath());
        if (!driver.renameTo(target)) {
            copyTree(driver, target);
            GameMods.deleteTree(driver.toPath());
        }
        File external = externalRoot(context);
        if (external == null) return new Result(Reason.NO_EXTERNAL, name, null);
        Files.createDirectories(external.toPath());
        Files.write(new File(external, "selected.txt").toPath(), (name + "\n").getBytes(StandardCharsets.UTF_8));
        return new Result(Reason.OK, name, null);
    }

    private static File driverRoot(File root) {
        if (new File(root, "meta.json").isFile()) return root;
        File[] children = root.listFiles();
        if (children == null) return null;
        for (File child : children) if (child.isDirectory() && new File(child, "meta.json").isFile()) return child;
        return null;
    }

    private static String libraryName(File driver) {
        File meta = new File(driver, "meta.json");
        try {
            byte[] raw = Files.readAllBytes(meta.toPath());
            if (raw.length > 1 << 16) return null;
            Matcher matcher = LIBRARY.matcher(new String(raw, StandardCharsets.UTF_8));
            return matcher.find() ? matcher.group(1) : null;
        } catch (IOException unreadable) {
            return null;
        }
    }

    private static File workDir(Context context) throws IOException {
        File work = new File(privateRoot(context), ".work-" + System.nanoTime());
        Files.createDirectories(work.toPath());
        return work;
    }

    private static void copyTree(File from, File to) throws IOException {
        if (from.isDirectory()) {
            Files.createDirectories(to.toPath());
            File[] children = from.listFiles();
            if (children != null) for (File child : children) copyTree(child, new File(to, child.getName()));
            return;
        }
        Files.createDirectories(to.getParentFile().toPath());
        Files.copy(from.toPath(), to.toPath());
    }

    private static void deleteQuietly(File path) {
        if (path == null) return;
        try { GameMods.deleteTree(path.toPath()); } catch (IOException ignored) { }
    }

    private static String baseName(String shown) {
        if (shown == null) return null;
        String name = new File(shown).getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** 目录名：只留 [A-Za-z0-9._-]，其余换 _，不以点开头，最长 64。 */
    private static String safeName(String raw) {
        if (raw == null) return null;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length() && out.length() < 64; i++) {
            char c = raw.charAt(i);
            boolean ok = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
            out.append(ok ? c : '_');
        }
        while (out.length() > 0 && out.charAt(0) == '.') out.deleteCharAt(0);
        return out.length() == 0 ? null : out.toString();
    }

    private static String displayName(ContentResolver resolver, Uri uri) {
        try (android.database.Cursor cursor = resolver.query(uri,
                new String[] {DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToNext() && cursor.getString(0) != null) return cursor.getString(0);
        } catch (RuntimeException ignored) { }
        return "driver";
    }
}
