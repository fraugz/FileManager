package com.fraugz.filemanager;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Checks GitHub Releases for a newer version once per day.
 * Shows an AlertDialog when an update is available.
 */
public class UpdateChecker {

    private static final String PREFS_NAME           = "update_checker";
    private static final String KEY_LAST_CHECK       = "last_check_ms";
    private static final String KEY_DISMISSED_VERSION = "dismissed_version";
    private static final String KEY_PENDING_DOWNLOAD_ID = "pending_download_id";
    private static final String KEY_PENDING_VERSION  = "pending_download_version";
    static final int PENDING_WAIT = 0;
    static final int PENDING_INSTALL = 1;
    static final int PENDING_FORGET = 2;
    /** The download this run of the app is already waiting for, or -1. */
    private static long watchedDownloadId = -1;
    private static final long   CHECK_INTERVAL       = 24L * 60L * 60L * 1000L; // 24 h
    private static final String RELEASES_API_URL =
            "https://api.github.com/repos/fraugz/FileManager/releases/latest";
    private static final String RELEASES_PAGE_URL =
            "https://github.com/fraugz/FileManager/releases/latest";
    private static final String APK_DIRECT_URL_TEMPLATE =
            "https://github.com/fraugz/FileManager/releases/download/v%s/app-release.apk";

    /** Call once from Activity.onCreate — runs off the main thread, safe to ignore errors. */
    public static void checkOnce(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long lastCheck = prefs.getLong(KEY_LAST_CHECK, 0L);
        if (System.currentTimeMillis() - lastCheck < CHECK_INTERVAL) return;
        runCheck(ctx, prefs);
    }

    /**
     * Forces an immediate update check regardless of the 24h interval.
     * Shows a "no updates available" toast when the app is already up to date.
     */
    public static void checkNow(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        runCheck(ctx, prefs, true);
    }

    // ── internal ──────────────────────────────────────────────────────────────

    private static void runCheck(Context ctx, SharedPreferences prefs) {
        runCheck(ctx, prefs, false);
    }

    private static void runCheck(Context ctx, SharedPreferences prefs, boolean showUpToDate) {
        ExecutorService exec = Executors.newSingleThreadExecutor();
        Handler main = new Handler(Looper.getMainLooper());
        exec.execute(() -> {
            try {
                String latestTag = fetchLatestTag();
                prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply();

                String current = ctx.getPackageManager()
                        .getPackageInfo(ctx.getPackageName(), 0).versionName;

                if (shouldOffer(latestTag, current,
                        prefs.getString(KEY_DISMISSED_VERSION, ""), showUpToDate)) {
                    main.post(() -> showUpdateDialog(ctx, latestTag, prefs));
                } else if (showUpToDate) {
                    main.post(() -> android.widget.Toast.makeText(ctx,
                            ctx.getString(R.string.update_up_to_date),
                            android.widget.Toast.LENGTH_SHORT).show());
                }
            } catch (Exception e) {
                // Automatic checks stay silent; a manual check must not pass a failure off as "up to date".
                if (showUpToDate) {
                    main.post(() -> android.widget.Toast.makeText(ctx,
                            ctx.getString(R.string.update_check_failed),
                            android.widget.Toast.LENGTH_SHORT).show());
                }
            } finally {
                exec.shutdown();
            }
        });
    }

    // -------------------------------------------------------------------------

    private static String fetchLatestTag() throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(RELEASES_API_URL).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8_000);
            conn.setReadTimeout(8_000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");

            int code = conn.getResponseCode();
            StringBuilder sb = new StringBuilder();
            if (code == 200) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                }
            }
            return parseLatestTag(code, sb.toString());
        } finally {
            conn.disconnect();
        }
    }

    /** A failed or unreadable response is an error: only a parsed tag may lead to "up to date". */
    static String parseLatestTag(int httpCode, String json) throws IOException {
        if (httpCode != 200) throw new IOException("HTTP " + httpCode);

        // Minimal JSON parse: find "tag_name":"v1.2.3"
        int idx = json.indexOf("\"tag_name\"");
        int colon = idx < 0 ? -1 : json.indexOf(':', idx);
        int open = colon < 0 ? -1 : json.indexOf('"', colon + 1);
        int close = open < 0 ? -1 : json.indexOf('"', open + 1);
        if (close < 0) throw new IOException("tag_name not found");
        return json.substring(open + 1, close).replace("v", "").trim();
    }

    /**
     * Returns true if {@code remote} is strictly greater than {@code local}.
     * Compares semantic version segments numerically (1.10.0 > 1.9.0).
     */
    static boolean isNewer(String remote, String local) {
        int[] r = parseVersion(remote);
        int[] l = parseVersion(local);
        for (int i = 0; i < Math.max(r.length, l.length); i++) {
            int rv = i < r.length ? r[i] : 0;
            int lv = i < l.length ? l[i] : 0;
            if (rv != lv) return rv > lv;
        }
        return false;
    }

    private static int[] parseVersion(String v) {
        String[] parts = v.split("\\.");
        int[] nums = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try { nums[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", "")); }
            catch (NumberFormatException e) { nums[i] = 0; }
        }
        return nums;
    }

    /** A dismissed version stays quiet on automatic checks; an explicit check still offers it. */
    static boolean shouldOffer(String latest, String current, String dismissed, boolean manual) {
        return isNewer(latest, current) && (manual || !latest.equals(dismissed));
    }

    private static void showUpdateDialog(Context ctx, String latestVersion, SharedPreferences prefs) {
        if (ctx == null) return;
        // The check runs in the background: the screen that asked may be gone by now.
        if (ctx instanceof Activity
                && (((Activity) ctx).isFinishing() || ((Activity) ctx).isDestroyed())) return;
        String apkUrl = String.format(APK_DIRECT_URL_TEMPLATE, latestVersion);
        new AlertDialog.Builder(ctx)
                .setTitle(ctx.getString(R.string.update_available_title))
                .setMessage(ctx.getString(R.string.update_available_message, latestVersion))
        .setPositiveButton(R.string.update_download, (d, w) -> {
                    // Application context: the download can outlive the screen that started it.
                    Context app = ctx.getApplicationContext();
                    DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
                    DownloadManager.Request request = new DownloadManager.Request(Uri.parse(apkUrl))
                            .setTitle(ctx.getString(R.string.app_name))
                            .setDescription(latestVersion)
                            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            .setMimeType("application/vnd.android.package-archive")
                            .setDestinationInExternalPublicDir(
                                    Environment.DIRECTORY_DOWNLOADS,
                                    "filemanager-" + latestVersion + ".apk");
                    long downloadId = dm.enqueue(request);
                    // Remembered so that the job can be finished later (see resumePendingDownload).
                    prefs.edit().putLong(KEY_PENDING_DOWNLOAD_ID, downloadId)
                            .putString(KEY_PENDING_VERSION, latestVersion).apply();
                    watchDownload(app, dm, downloadId, prefs);
                })
                .setNeutralButton(R.string.update_later, null)
                .setNegativeButton(R.string.update_dismiss, (d, w) ->
                        prefs.edit().putString(KEY_DISMISSED_VERSION, latestVersion).apply())
                .show();
    }

    /** Opens the installer when the download ends, if the app is on screen to do so. */
    private static void watchDownload(Context app, DownloadManager dm, long downloadId, SharedPreferences prefs) {
        if (watchedDownloadId == downloadId) return;
        watchedDownloadId = downloadId;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (id != downloadId) return;
                app.unregisterReceiver(this);
                watchedDownloadId = -1;
                // Android does not let an app in the background open a screen. The download stays
                // pending and the installer opens when the app is next brought to the screen.
                ActivityManager.RunningAppProcessInfo state = new ActivityManager.RunningAppProcessInfo();
                ActivityManager.getMyMemoryState(state);
                if (state.importance != ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return;
                forgetPendingDownload(prefs);
                openInstaller(app, dm, downloadId);
            }
        };
        // The completion broadcast comes from the system download service, a different
        // app, so it only reaches an exported receiver.
        ContextCompat.registerReceiver(app, receiver,
                new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_EXPORTED);
    }

    /**
     * Call from Activity.onResume. Finishes an update download whose installer could not be opened
     * when it ended: the app was in the background, or Android had closed it and the receiver
     * that opens the installer went with it.
     */
    public static void resumePendingDownload(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long downloadId = prefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1);
        if (downloadId == -1 || downloadId == watchedDownloadId) return;
        Context app = ctx.getApplicationContext();
        ExecutorService exec = Executors.newSingleThreadExecutor();
        Handler main = new Handler(Looper.getMainLooper());
        exec.execute(() -> {
            try {
                DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
                String current = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
                int action = pendingAction(downloadStatus(dm, downloadId),
                        prefs.getString(KEY_PENDING_VERSION, ""), current);
                main.post(() -> {
                    // Another resume may have dealt with it while this one was asking.
                    if (prefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1) != downloadId) return;
                    if (action == PENDING_WAIT) {
                        watchDownload(app, dm, downloadId, prefs);
                        return;
                    }
                    boolean gone = ctx instanceof Activity
                            && (((Activity) ctx).isFinishing() || ((Activity) ctx).isDestroyed());
                    if (action == PENDING_INSTALL && gone) return;
                    forgetPendingDownload(prefs);
                    if (action == PENDING_INSTALL) openInstaller(ctx, dm, downloadId);
                });
            } catch (Exception e) {
                // Left pending: the next time the app is brought to the screen tries again.
                android.util.Log.w("UpdateChecker", "resumePendingDownload", e);
            } finally {
                exec.shutdown();
            }
        });
    }

    /** What to do with an update download left over from an earlier run of the app. */
    static int pendingAction(int downloadStatus, String pendingVersion, String currentVersion) {
        if (!isNewer(pendingVersion, currentVersion)) return PENDING_FORGET; // already installed
        switch (downloadStatus) {
            case DownloadManager.STATUS_SUCCESSFUL:
                return PENDING_INSTALL;
            case DownloadManager.STATUS_PENDING:
            case DownloadManager.STATUS_RUNNING:
            case DownloadManager.STATUS_PAUSED:
                return PENDING_WAIT;
            default:
                return PENDING_FORGET; // failed, or removed from the download list
        }
    }

    private static int downloadStatus(DownloadManager dm, long downloadId) {
        try (Cursor cursor = dm.query(new DownloadManager.Query().setFilterById(downloadId))) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            }
        }
        return -1;
    }

    private static void forgetPendingDownload(SharedPreferences prefs) {
        prefs.edit().remove(KEY_PENDING_DOWNLOAD_ID).remove(KEY_PENDING_VERSION).apply();
    }

    private static void openInstaller(Context ctx, DownloadManager dm, long downloadId) {
        Uri apkUri = dm.getUriForDownloadedFile(downloadId);
        if (apkUri == null) return;
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(apkUri, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ctx.startActivity(install);
    }
}
