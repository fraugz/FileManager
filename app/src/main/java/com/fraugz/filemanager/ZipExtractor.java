package com.fraugz.filemanager;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** Reads ZIP files: lists what they hold and unpacks them. */
final class ZipExtractor {

    /** An item inside a ZIP. {@code path} is relative, uses '/' and is safe to create under a folder. */
    static final class Entry {
        final String path;
        final String name;
        final boolean directory;
        final long size;
        final long time;

        Entry(String path, boolean directory, long size, long time) {
            this.path = path;
            this.name = path.substring(path.lastIndexOf('/') + 1);
            this.directory = directory;
            this.size = size;
            this.time = time;
        }

        String parent() {
            int slash = path.lastIndexOf('/');
            return slash < 0 ? "" : path.substring(0, slash);
        }
    }

    interface Progress {
        void onFileDone();
    }

    /** The ZIP is protected with a password, which is not supported. */
    static final class EncryptedZipException extends IOException {
        EncryptedZipException() {
            super("encrypted ZIP");
        }
    }

    /** The ZIP has an entry that points outside the folder it is unpacked into. */
    static final class UnsafeZipException extends IOException {
        UnsafeZipException(String name) {
            super("unsafe ZIP entry: " + name);
        }
    }

    private ZipExtractor() {}

    static List<Entry> list(File zip) throws IOException {
        try (ZipFile file = open(zip)) {
            List<Entry> entries = new ArrayList<>();
            for (Enumeration<? extends ZipEntry> all = file.entries(); all.hasMoreElements(); ) {
                ZipEntry entry = all.nextElement();
                String path = safePath(entry.getName());
                if (path.isEmpty()) continue;
                entries.add(new Entry(path, isDirectory(entry), entry.getSize(), entry.getTime()));
            }
            return entries;
        }
    }

    /** The entries inside a folder of the ZIP; all of them for "". */
    static List<Entry> under(String folder, List<Entry> entries) {
        if (folder.isEmpty()) return entries;
        List<Entry> inside = new ArrayList<>();
        for (Entry entry : entries) {
            if (!pathUnder(folder, entry.path).isEmpty()) inside.add(entry);
        }
        return inside;
    }

    /** The path as seen from inside {@code folder}, or "" when it is not in it. */
    private static String pathUnder(String folder, String path) {
        if (folder.isEmpty()) return path;
        return path.startsWith(folder + "/") ? path.substring(folder.length() + 1) : "";
    }

    /** Bytes the entries take once unpacked, as far as the ZIP declares them. */
    static long totalSize(List<Entry> entries) {
        long total = 0;
        for (Entry entry : entries) {
            if (!entry.directory && entry.size > 0) total += entry.size;
        }
        return total;
    }

    /**
     * Groups the entries by the folder they are in ("" is the top of the ZIP), folders first and
     * then by name. Folders that the ZIP only implies through the path of a file are included.
     */
    static Map<String, List<Entry>> childrenByFolder(List<Entry> entries) {
        Map<String, List<Entry>> children = new HashMap<>();
        Set<String> known = new HashSet<>();
        children.put("", new ArrayList<>());
        for (Entry entry : entries) {
            if (entry.directory) addFolder(entry, children, known);
        }
        for (Entry entry : entries) {
            if (entry.directory) continue;
            ensureFolders(entry.parent(), children, known);
            if (known.add(entry.path.toLowerCase(Locale.ROOT))) children.get(entry.parent()).add(entry);
        }
        for (List<Entry> list : children.values()) {
            Collections.sort(list, (a, b) -> a.directory != b.directory
                    ? (a.directory ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
        }
        return children;
    }

    private static void ensureFolders(String path, Map<String, List<Entry>> children, Set<String> known) {
        if (path.isEmpty() || children.containsKey(path)) return;
        addFolder(new Entry(path, true, 0, 0), children, known);
    }

    private static void addFolder(Entry folder, Map<String, List<Entry>> children, Set<String> known) {
        if (children.containsKey(folder.path)) return;
        children.put(folder.path, new ArrayList<>());
        ensureFolders(folder.parent(), children, known);
        if (known.add(folder.path.toLowerCase(Locale.ROOT))) children.get(folder.parent()).add(folder);
    }

    /**
     * Unpacks the ZIP into {@code destDir}, or into a new folder called {@code folderName} inside
     * it when a name is given. With a {@code subfolder} of the ZIP ("" for all of it), only what
     * that folder holds is unpacked, without the folders above it. Nothing that already exists is
     * replaced: an item whose name is taken is written under a numbered name.
     *
     * @return the items created at the top of the destination, or null when cancelled. On cancel
     *         or failure everything written is removed.
     */
    static List<File> extract(File zip, String subfolder, File destDir, String folderName,
                              AtomicBoolean cancelled, Progress progress) throws IOException {
        List<File> created = new ArrayList<>();
        boolean finished = false;
        try (ZipFile file = open(zip)) {
            File root = destDir;
            if (folderName != null) {
                root = unique(destDir, folderName);
                if (!root.mkdirs()) throw new IOException("Cannot create " + root);
                created.add(root);
            }
            String rootPath = root.getCanonicalPath() + File.separator;
            Map<String, File> topLevel = new HashMap<>();
            byte[] buffer = new byte[64 * 1024];

            for (Enumeration<? extends ZipEntry> all = file.entries(); all.hasMoreElements(); ) {
                if (isCancelled(cancelled)) return null;
                ZipEntry entry = all.nextElement();
                String path = pathUnder(subfolder, safePath(entry.getName()));
                if (path.isEmpty()) continue;

                String[] parts = path.split("/");
                String topKey = parts[0].toLowerCase(Locale.ROOT);
                File target = topLevel.get(topKey);
                if (target == null) {
                    // Inside a new folder nothing can clash; next to existing items it can.
                    target = folderName != null ? new File(root, parts[0]) : unique(root, parts[0]);
                    topLevel.put(topKey, target);
                    if (folderName == null) created.add(target);
                }
                for (int i = 1; i < parts.length; i++) target = new File(target, parts[i]);
                if (!(target.getCanonicalPath() + File.separator).startsWith(rootPath)) {
                    throw new UnsafeZipException(entry.getName());
                }

                if (isDirectory(entry)) {
                    if (!target.isDirectory() && !target.mkdirs()) throw new IOException("Cannot create " + target);
                    continue;
                }
                File parent = target.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Cannot create " + parent);
                }
                if (target.exists()) target = unique(parent, target.getName());
                if (!write(file, entry, target, buffer, cancelled)) return null;
                if (entry.getTime() > 0) {
                    //noinspection ResultOfMethodCallIgnored
                    target.setLastModified(entry.getTime());
                }
                if (progress != null) progress.onFileDone();
            }
            finished = true;
            return created;
        } finally {
            if (!finished) {
                for (File item : created) FileOperations.delete(item);
            }
        }
    }

    /**
     * Unpacks the one file listed as {@code path} into {@code target}, replacing it.
     *
     * @return false when cancelled. Nothing is left at {@code target} then, nor on failure.
     */
    static boolean extractEntry(File zip, String path, File target, AtomicBoolean cancelled) throws IOException {
        // Written under another name first, so that a half-written file is never taken for the real one.
        File part = new File(target.getPath() + ".part");
        boolean finished = false;
        try (ZipFile file = open(zip)) {
            for (Enumeration<? extends ZipEntry> all = file.entries(); all.hasMoreElements(); ) {
                ZipEntry entry = all.nextElement();
                if (isDirectory(entry) || !path.equals(safePath(entry.getName()))) continue;
                File parent = target.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Cannot create " + parent);
                }
                if (!write(file, entry, part, new byte[64 * 1024], cancelled)) return false;
                if (!part.renameTo(target)) throw new IOException("Cannot create " + target);
                if (entry.getTime() > 0) {
                    //noinspection ResultOfMethodCallIgnored
                    target.setLastModified(entry.getTime());
                }
                finished = true;
                return true;
            }
            throw new FileNotFoundException(path);
        } finally {
            if (!finished) {
                //noinspection ResultOfMethodCallIgnored
                part.delete();
            }
        }
    }

    private static boolean write(ZipFile file, ZipEntry entry, File target, byte[] buffer,
                                 AtomicBoolean cancelled) throws IOException {
        CRC32 crc = new CRC32();
        long declared = entry.getSize();
        long written = 0;
        try (InputStream in = file.getInputStream(entry); OutputStream out = new FileOutputStream(target)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (isCancelled(cancelled)) return false;
                written += read;
                // A ZIP can declare a small size and unpack to far more.
                if (declared >= 0 && written > declared) {
                    throw new ZipException("entry larger than declared: " + entry.getName());
                }
                crc.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        }
        if (entry.getCrc() != -1 && entry.getCrc() != crc.getValue()) {
            throw new ZipException("damaged entry: " + entry.getName());
        }
        return true;
    }

    /**
     * Makes an entry name safe to create under a folder: relative, with '/' separators and without
     * characters that shared storage rejects. Returns "" for names that point at nothing.
     */
    static String safePath(String name) throws UnsafeZipException {
        StringBuilder path = new StringBuilder();
        for (String part : name.replace('\\', '/').split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) throw new UnsafeZipException(name);
            if (path.length() > 0) path.append('/');
            path.append(part.replaceAll("[:*?\"<>|\\p{Cntrl}]", "_"));
        }
        return path.toString();
    }

    private static boolean isDirectory(ZipEntry entry) {
        return entry.isDirectory() || entry.getName().endsWith("\\");
    }

    /**
     * Names are UTF-8 in current ZIPs; older ones made on Windows use the DOS code page.
     *
     * @throws EncryptedZipException when the ZIP is protected with a password
     */
    private static ZipFile open(File zip) throws IOException {
        ZipFile utf8 = null;
        try {
            rejectEncrypted(zip, StandardCharsets.UTF_8);
            utf8 = openAs(zip, StandardCharsets.UTF_8);
            if (!hasUndecodedNames(utf8)) return utf8;
        } catch (IllegalArgumentException | ZipException notUtf8) {
            // Some Android versions refuse names that are not UTF-8 instead of garbling them.
        }
        if (utf8 != null) utf8.close();
        Charset legacy = legacyCharset();
        rejectEncrypted(zip, legacy);
        return openAs(zip, legacy);
    }

    private static ZipFile openAs(File zip, Charset charset) throws IOException {
        try {
            return new ZipFile(zip, charset);
        } catch (ZipException e) {
            // Android 14 and later refuse such a ZIP themselves, before its entries can be read.
            String message = String.valueOf(e.getMessage());
            if (message.startsWith("Invalid zip entry path")) throw new UnsafeZipException(message);
            throw e;
        }
    }

    private static boolean hasUndecodedNames(ZipFile file) {
        for (Enumeration<? extends ZipEntry> all = file.entries(); all.hasMoreElements(); ) {
            if (all.nextElement().getName().indexOf('\uFFFD') >= 0) return true;
        }
        return false;
    }

    private static Charset legacyCharset() {
        for (String name : new String[]{"IBM850", "IBM437"}) {
            if (Charset.isSupported(name)) return Charset.forName(name);
        }
        return StandardCharsets.ISO_8859_1;
    }

    private static void rejectEncrypted(File zip, Charset charset) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)), charset)) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                // Folders are never encrypted, so the first file tells.
                if (!entry.isDirectory()) return;
            }
        } catch (ZipException e) {
            if (String.valueOf(e.getMessage()).contains("encrypted")) throw new EncryptedZipException();
            // Any other damage is reported when the entries themselves are read.
        }
    }

    /** The name is free in the folder: {@code name} itself, or numbered when it is taken. */
    static File unique(File dir, String name) {
        File candidate = new File(dir, name);
        int dot = name.lastIndexOf('.');
        boolean hasExtension = dot > 0 && dot < name.length() - 1;
        String base = hasExtension ? name.substring(0, dot) : name;
        String extension = hasExtension ? name.substring(dot) : "";
        for (int index = 1; candidate.exists(); index++) {
            candidate = new File(dir, base + " (" + index + ")" + extension);
        }
        return candidate;
    }

    private static boolean isCancelled(AtomicBoolean cancelled) {
        return cancelled != null && cancelled.get();
    }
}
