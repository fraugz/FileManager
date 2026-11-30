package com.fraugz.filemanager;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** The removable storage connected to the device: USB drives and SD cards. */
final class StorageVolumes {

    /** What the system sends to have a storage shown: the "Explore" action of its notification. */
    static final String ROOT_MIME_TYPE = "vnd.android.document/root";

    private static final String DOCUMENTS_AUTHORITY = "com.android.externalstorage.documents";
    private static final String SEPARATOR = " › ";

    static final class Volume {
        final File dir;
        final String label;
        final String uuid;

        Volume(File dir, String label, String uuid) {
            this.dir = dir;
            this.label = label;
            this.uuid = uuid;
        }
    }

    private StorageVolumes() {}

    /**
     * The removable volumes that can be browsed right now. Looking at folders does not find them:
     * a USB drive is mounted where its parent folder cannot be listed.
     */
    static List<Volume> removable(Context ctx) {
        List<Volume> volumes = new ArrayList<>();
        StorageManager manager = ctx.getSystemService(StorageManager.class);
        if (manager == null) return volumes;
        for (StorageVolume volume : manager.getStorageVolumes()) {
            if (volume.isPrimary()) continue;
            String state = volume.getState();
            if (!Environment.MEDIA_MOUNTED.equals(state) && !Environment.MEDIA_MOUNTED_READ_ONLY.equals(state)) continue;
            File dir = volume.getDirectory();
            if (dir == null) continue;
            String label = volume.getDescription(ctx);
            volumes.add(new Volume(dir, label == null || label.trim().isEmpty() ? dir.getName() : label,
                    volume.getUuid()));
        }
        return volumes;
    }

    /** The volume the file is in, or null when it is in none of them. */
    static Volume containing(List<Volume> volumes, File file) {
        if (file == null) return null;
        String path = file.getAbsolutePath();
        for (Volume volume : volumes) {
            String root = volume.dir.getAbsolutePath();
            if (path.equals(root) || path.startsWith(root + "/")) return volume;
        }
        return null;
    }

    /** The folder of a storage as the system names it in {@link #ROOT_MIME_TYPE} requests, or null. */
    static File directoryOfRoot(Context ctx, Uri root) {
        if (root == null || !DOCUMENTS_AUTHORITY.equals(root.getAuthority())) return null;
        List<String> segments = root.getPathSegments();
        if (segments.size() < 2 || !"root".equals(segments.get(0))) return null;
        String id = segments.get(1);
        if ("primary".equals(id)) return Environment.getExternalStorageDirectory();
        for (Volume volume : removable(ctx)) {
            if (id.equalsIgnoreCase(volume.uuid)) return volume.dir;
        }
        return null;
    }

    /**
     * A folder written the way the breadcrumb writes it: "Internal › Download › Trips", or
     * starting with the name of the drive it is in.
     */
    static String displayPath(Context ctx, File dir) {
        if (dir == null) return "";
        String path = dir.getAbsolutePath();
        Volume volume = containing(removable(ctx), dir);
        String root = volume != null ? volume.dir.getAbsolutePath()
                : Environment.getExternalStorageDirectory().getAbsolutePath();
        if (!path.equals(root) && !path.startsWith(root + "/")) return path;
        String name = volume != null ? volume.label : ctx.getString(R.string.internal_short);
        return name + path.substring(root.length()).replace("/", SEPARATOR);
    }
}
