package com.fraugz.filemanager;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Packs folders and files into a ZIP file so they can be shared as a single item. */
final class FolderZipper {

    interface Progress {
        void onFileDone();
    }

    private FolderZipper() {}

    /**
     * Writes the items, folders with everything inside them, to {@code zipFile}. Each item sits at
     * the top of the ZIP under its own name, so unpacking a single folder recreates that folder.
     * Items that share a name get a numbered one.
     *
     * @return false when cancelled; the partial ZIP is removed on cancel or failure
     */
    static boolean zip(List<File> items, File zipFile, AtomicBoolean cancelled, Progress progress) throws IOException {
        boolean finished = false;
        try (ZipOutputStream out = new ZipOutputStream(
                new BufferedOutputStream(new FileOutputStream(zipFile)))) {
            File target = zipFile.getCanonicalFile();
            byte[] buffer = new byte[64 * 1024];
            Set<String> usedNames = new HashSet<>();
            for (File item : items) {
                add(item, uniqueName(item.getName(), usedNames), out, target, cancelled, progress, buffer);
            }
            finished = !isCancelled(cancelled);
        } finally {
            if (!finished) {
                //noinspection ResultOfMethodCallIgnored
                zipFile.delete();
            }
        }
        return finished;
    }

    private static String uniqueName(String name, Set<String> usedNames) {
        String candidate = name;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        for (int index = 1; !usedNames.add(candidate.toLowerCase(Locale.ROOT)); index++) {
            candidate = base + " (" + index + ")" + extension;
        }
        return candidate;
    }

    /** Bytes the folder holds; an upper bound for the size of its ZIP. */
    static long sizeOf(File file) {
        if (file == null) return 0;
        if (file.isFile()) return file.length();
        File[] children = file.listFiles();
        if (children == null) return 0;
        long total = 0;
        for (File child : children) total += sizeOf(child);
        return total;
    }

    /**
     * Removes the shares last written before {@code limitMillis}. Newer ones are kept because the
     * app they were sent to may not have finished reading them.
     */
    static void removeSharesOlderThan(File sharesDir, long limitMillis) {
        File[] shares = sharesDir.listFiles();
        if (shares == null) return;
        for (File share : shares) {
            if (share.lastModified() < limitMillis) FileOperations.delete(share);
        }
    }

    private static void add(File file, String entryName, ZipOutputStream out, File zipFile,
                            AtomicBoolean cancelled, Progress progress, byte[] buffer) throws IOException {
        if (isCancelled(cancelled)) return;

        if (file.isDirectory()) {
            ZipEntry entry = new ZipEntry(entryName + "/");
            entry.setTime(file.lastModified());
            out.putNextEntry(entry);
            out.closeEntry();
            File[] children = file.listFiles();
            if (children == null) return;
            for (File child : children) {
                add(child, entryName + "/" + child.getName(), out, zipFile, cancelled, progress, buffer);
            }
            return;
        }

        // The ZIP being written can sit inside the folder being packed.
        if (file.getCanonicalFile().equals(zipFile)) return;

        ZipEntry entry = new ZipEntry(entryName);
        entry.setTime(file.lastModified());
        out.putNextEntry(entry);
        try (InputStream in = new FileInputStream(file)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (isCancelled(cancelled)) return;
                out.write(buffer, 0, read);
            }
        }
        out.closeEntry();
        if (progress != null) progress.onFileDone();
    }

    private static boolean isCancelled(AtomicBoolean cancelled) {
        return cancelled != null && cancelled.get();
    }
}
