package com.fraugz.filemanager;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shows what a ZIP holds, folder by folder, opens the files in it, and returns what the user
 * wants done with the ZIP. Extracting it is done by the screen that opened this one.
 */
public class ZipActivity extends AppCompatActivity {

    static final String EXTRA_ZIP_PATH = "zip_path";
    static final String EXTRA_ZIP_NAME = "zip_name";
    /** True for a ZIP received from another app: it has no folder of its own to be extracted into. */
    static final String EXTRA_EXTERNAL = "zip_external";
    static final String EXTRA_ACTION = "zip_action";
    /** In the result: the folder of the ZIP that was on screen, "" for the top. Only that is extracted. */
    static final String EXTRA_FOLDER = "zip_folder";
    /** Extract into a new folder next to the ZIP. */
    static final String ACTION_EXTRACT = "extract";
    /** Extract into a new folder in a place chosen afterwards. */
    static final String ACTION_CHOOSE_DESTINATION = "choose";

    private static final String TAG = "ZipActivity";
    private static final int REQ_NESTED_ZIP = 1;
    /** A file that opens faster than this shows no progress window. */
    private static final long PROGRESS_DELAY_MS = 400;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<ZipExtractor.Entry> shown = new ArrayList<>();
    private Map<String, List<ZipExtractor.Entry>> tree;
    private File zip;
    private String zipName;
    /** Where the files opened from this preview are unpacked. */
    private File openedDir;
    private File nestedZip;
    private AtomicBoolean openCancelled;
    private AlertDialog openProgress;
    private String currentFolder = "";
    private String summary = "";
    private boolean isDark;
    private float uiScale;
    private TextView pathLabel;
    private TextView emptyLabel;
    private RecyclerView recycler;
    private EntryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_zip);

        isDark = ThemeManager.getTheme(this) == ThemeManager.THEME_DARK;
        uiScale = ThemeManager.getUiScale(this);

        String path = getIntent().getStringExtra(EXTRA_ZIP_PATH);
        String name = getIntent().getStringExtra(EXTRA_ZIP_NAME);
        if (path == null) {
            finish();
            return;
        }
        zip = new File(path);
        zipName = name != null ? name : zip.getName();
        openedDir = new File(openedFilesDir(this), String.valueOf(System.currentTimeMillis()));

        pathLabel = findViewById(R.id.zip_path);
        emptyLabel = findViewById(R.id.zip_empty);
        recycler = findViewById(R.id.recycler_zip);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new EntryAdapter();
        recycler.setAdapter(adapter);
        ((TextView) findViewById(R.id.zip_title)).setText(zipName);
        pathLabel.setText(R.string.loading);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        setUpActions();
        applyThemeColors();
        load();
    }

    /** Copies of the ZIPs received from other apps, kept while they wait to be extracted. */
    static File incomingZipsDir(Context ctx) {
        return new File(cacheRoot(ctx), "incoming_zips");
    }

    /** Files unpacked on their own to be opened from a preview. */
    static File openedFilesDir(Context ctx) {
        return new File(cacheRoot(ctx), "zip_opened");
    }

    private static File cacheRoot(Context ctx) {
        File cache = ctx.getExternalCacheDir();
        return cache != null ? cache : ctx.getCacheDir();
    }

    private void setUpActions() {
        TextView extract = findViewById(R.id.btn_extract);
        String folder = extractedFolderName(zipName, currentFolder);
        if (getIntent().getBooleanExtra(EXTRA_EXTERNAL, false)) {
            extract.setText(getString(R.string.zip_extract_folder_to, folder));
            extract.setOnClickListener(v -> finishWith(ACTION_CHOOSE_DESTINATION));
        } else {
            extract.setText(getString(R.string.zip_extract_to, displayPath(this, zip.getParentFile(), folder)));
            extract.setOnClickListener(v -> finishWith(ACTION_EXTRACT));
        }
    }

    /**
     * Where extracting to {@code newFolder} inside {@code dir} ends up, written as the breadcrumb
     * writes folders ("Internal › Download › Trips"). The new folder is numbered when its name is taken.
     */
    static String displayPath(Context ctx, File dir, String newFolder) {
        return StorageVolumes.displayPath(ctx, dir) + " › " + ZipExtractor.unique(dir, newFolder).getName();
    }

    /**
     * The folder that extracting creates: named after the ZIP, or after the folder of the ZIP
     * being extracted ("" stands for the whole ZIP).
     */
    static String extractedFolderName(String zipName, String folder) {
        if (!folder.isEmpty()) return folder.substring(folder.lastIndexOf('/') + 1);
        String name = zipName.toLowerCase(Locale.ROOT).endsWith(".zip")
                ? zipName.substring(0, zipName.length() - 4) : zipName;
        return name.trim().isEmpty() ? zipName : name.trim();
    }

    /** What is extracted is the folder on screen. */
    private void finishWith(String action) {
        Intent result = new Intent();
        result.putExtra(EXTRA_ACTION, action);
        result.putExtra(EXTRA_ZIP_PATH, getIntent().getStringExtra(EXTRA_ZIP_PATH));
        result.putExtra(EXTRA_ZIP_NAME, zipName);
        result.putExtra(EXTRA_FOLDER, currentFolder);
        setResult(RESULT_OK, result);
        finish();
    }

    private void load() {
        final File zip = this.zip;
        new Thread(() -> {
            try {
                List<ZipExtractor.Entry> entries = ZipExtractor.list(zip);
                Map<String, List<ZipExtractor.Entry>> loaded = ZipExtractor.childrenByFolder(entries);
                int files = 0;
                for (ZipExtractor.Entry entry : entries) {
                    if (!entry.directory) files++;
                }
                String text = getString(R.string.zip_summary, files,
                        TrashManager.formatSize(ZipExtractor.totalSize(entries)));
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    tree = loaded;
                    summary = text;
                    findViewById(R.id.zip_actions).setVisibility(View.VISIBLE);
                    showFolder("");
                });
            } catch (Exception e) {
                Log.e(TAG, "load", e);
                int message = e instanceof ZipExtractor.EncryptedZipException ? R.string.zip_encrypted
                        : e instanceof ZipExtractor.UnsafeZipException ? R.string.zip_unsafe
                        : R.string.zip_open_error;
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        }, "zip-list").start();
    }

    private void showFolder(String folder) {
        currentFolder = folder;
        shown.clear();
        List<ZipExtractor.Entry> children = tree.get(folder);
        if (children != null) shown.addAll(children);
        adapter.notifyDataSetChanged();
        recycler.scrollToPosition(0);
        pathLabel.setText(folder.isEmpty() ? summary : folder.replace("/", "  ›  "));
        setUpActions();
        boolean empty = shown.isEmpty();
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyLabel.setVisibility(empty ? View.VISIBLE : View.GONE);
        emptyLabel.setText(folder.isEmpty() ? R.string.zip_empty : R.string.empty_folder);
    }

    @Override
    public void onBackPressed() {
        if (tree != null && !currentFolder.isEmpty()) {
            int slash = currentFolder.lastIndexOf('/');
            showFolder(slash < 0 ? "" : currentFolder.substring(0, slash));
            return;
        }
        super.onBackPressed();
    }

    // ── Opening a file from inside the ZIP ───────────────────────────────────

    /** Unpacks the one file into the cache and opens it as a file in a folder would be. */
    private void openEntry(ZipExtractor.Entry entry) {
        if (openCancelled != null) return; // another file is being unpacked
        final boolean isZip = entry.name.toLowerCase(Locale.ROOT).endsWith(".zip");
        // A ZIP goes where received ZIPs are kept: it may end up waiting to be extracted.
        final File target = isZip
                ? new File(new File(incomingZipsDir(this), String.valueOf(System.currentTimeMillis())), entry.name)
                : new File(openedDir, entry.path);
        if (target.isFile()) {
            openUnpacked(target);
            return;
        }
        File parent = target.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            toast(getString(R.string.cannot_open_file, entry.name));
            return;
        }
        if (entry.size > parent.getUsableSpace()) {
            toast(getString(R.string.zip_no_space));
            return;
        }

        final AtomicBoolean cancelled = new AtomicBoolean(false);
        openCancelled = cancelled;
        openProgress = new AlertDialog.Builder(this)
                .setTitle(R.string.zip_opening)
                .setMessage(entry.name)
                .setCancelable(false)
                .setNegativeButton(R.string.cancel, (d, w) -> cancelled.set(true))
                .create();
        final Runnable showProgress = () -> {
            if (openProgress != null && !isFinishing() && !isDestroyed()) openProgress.show();
        };
        mainHandler.postDelayed(showProgress, PROGRESS_DELAY_MS);

        new Thread(() -> {
            boolean unpacked = false;
            try {
                unpacked = ZipExtractor.extractEntry(zip, entry.path, target, cancelled);
            } catch (Exception e) {
                Log.e(TAG, "openEntry", e);
            }
            final boolean ok = unpacked;
            mainHandler.post(() -> {
                mainHandler.removeCallbacks(showProgress);
                // The folder made for a ZIP holds nothing else.
                if (isZip && !ok) FileOperations.delete(parent);
                if (openCancelled != cancelled) return; // the screen was closed meanwhile
                closeOpenProgress();
                if (cancelled.get()) return;
                if (ok) openUnpacked(target);
                else toast(getString(R.string.cannot_open_file, entry.name));
            });
        }, "zip-open").start();
    }

    private void closeOpenProgress() {
        if (openProgress != null && openProgress.isShowing()) openProgress.dismiss();
        openProgress = null;
        openCancelled = null;
    }

    private void openUnpacked(File file) {
        if (file.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            Intent preview = new Intent(this, ZipActivity.class);
            preview.putExtra(EXTRA_ZIP_PATH, file.getAbsolutePath());
            preview.putExtra(EXTRA_ZIP_NAME, file.getName());
            // It has no folder of its own to be extracted into, like a ZIP received from another app.
            preview.putExtra(EXTRA_EXTERNAL, true);
            nestedZip = file;
            startActivityForResult(preview, REQ_NESTED_ZIP);
            return;
        }
        if (".apk".equals(MainActivity.getExtensionKey(file))) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.apk_install_warning_title)
                    .setMessage(R.string.apk_install_warning_message)
                    .setPositiveButton(R.string.continue_action, (d, w) -> view(file))
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }
        view(file);
    }

    private void view(File file) {
        try {
            Intent view = new Intent(Intent.ACTION_VIEW);
            view.setDataAndType(FileProvider.getUriForFile(this, getPackageName() + ".provider", file),
                    MainActivity.getMimeType(file));
            // Read only: what another app changes in the copy would not reach the ZIP.
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            String preferred = DefaultAppsManager.getPackageForExtension(this, MainActivity.getExtensionKey(file));
            if (preferred != null && !preferred.trim().isEmpty()) {
                try {
                    startActivity(new Intent(view).setPackage(preferred));
                    return;
                } catch (Exception ignored) {
                    // The app chosen for this type is gone or cannot open it: let the system offer others.
                }
            }
            startActivity(view);
        } catch (Exception e) {
            Log.e(TAG, "view", e);
            toast(getString(R.string.cannot_open_file, file.getName()));
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_NESTED_ZIP) return;
        File nested = nestedZip;
        nestedZip = null;
        boolean chosen = resultCode == RESULT_OK && data != null;
        // Kept only when it is the ZIP that was chosen to be extracted.
        if (nested != null && !(chosen && nested.getAbsolutePath().equals(data.getStringExtra(EXTRA_ZIP_PATH)))) {
            FileOperations.delete(nested.getParentFile());
        }
        if (chosen) {
            setResult(RESULT_OK, data);
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        if (openCancelled != null) openCancelled.set(true);
        closeOpenProgress();
        super.onDestroy();
    }

    private void applyThemeColors() {
        int bgMain = isDark ? 0xFF000000 : 0xFFF2F2F7;
        int textPrimary = isDark ? 0xFFFFFFFF : 0xFF1C1C1E;
        int textSecondary = isDark ? 0xFF888888 : 0xFF6B6B6B;
        for (int id : new int[]{R.id.zip_root, R.id.zip_top_bar, R.id.recycler_zip, R.id.zip_actions}) {
            findViewById(id).setBackgroundColor(bgMain);
        }
        ((TextView) findViewById(R.id.zip_title)).setTextColor(textPrimary);
        ((ImageButton) findViewById(R.id.btn_back)).setColorFilter(textPrimary);
        pathLabel.setTextColor(textSecondary);
        emptyLabel.setTextColor(textSecondary);

        // The extract button takes the colours of the screen itself, with a thin outline.
        TextView extract = findViewById(R.id.btn_extract);
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(bgMain);
        shape.setCornerRadius(12 * density);
        shape.setStroke(Math.max(1, Math.round(density)), textPrimary);
        extract.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33808080), shape, null));
        extract.setTextColor(textPrimary);
        extract.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * uiScale);
        extract.setCompoundDrawableTintList(ColorStateList.valueOf(textPrimary));
    }

    private static int iconFor(ZipExtractor.Entry entry) {
        if (entry.directory) return R.drawable.ic_folder;
        int dot = entry.name.lastIndexOf('.');
        String ext = dot < 0 ? "" : entry.name.substring(dot + 1).toLowerCase(Locale.ROOT);
        switch (ext) {
            case "jpg": case "jpeg": case "png": case "gif": case "webp": case "bmp":
                return R.drawable.ic_image;
            case "mp4": case "avi": case "mov": case "mkv": case "3gp":
                return R.drawable.ic_video;
            case "mp3": case "wav": case "flac": case "aac": case "ogg":
                return R.drawable.ic_audio;
            case "pdf":
                return R.drawable.ic_pdf;
            case "apk":
                return R.drawable.ic_apk;
            case "zip": case "rar": case "tar": case "gz": case "7z":
                return R.drawable.ic_zip;
            default:
                return R.drawable.ic_file;
        }
    }

    private String describe(ZipExtractor.Entry entry) {
        if (entry.directory) {
            List<ZipExtractor.Entry> children = tree.get(entry.path);
            return getString(R.string.items_count, children == null ? 0 : children.size());
        }
        String size = TrashManager.formatSize(Math.max(0, entry.size));
        if (entry.time <= 0) return size;
        return size + "  ·  " + new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date(entry.time));
    }

    private final class EntryAdapter extends RecyclerView.Adapter<EntryAdapter.Holder> {

        final class Holder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView name;
            final TextView meta;

            Holder(View view) {
                super(view);
                icon = view.findViewById(R.id.icon);
                name = view.findViewById(R.id.name);
                meta = view.findViewById(R.id.meta);
                view.findViewById(R.id.btn_more).setVisibility(View.GONE);
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Holder holder = new Holder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_file, parent, false));
            holder.name.setTextColor(isDark ? 0xFFFFFFFF : 0xFF1C1C1E);
            holder.meta.setTextColor(isDark ? 0xFF888888 : 0xFF6B6B6B);
            holder.name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * uiScale);
            holder.meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * uiScale);
            // The layout's icon background is the dark theme's; match the current one.
            GradientDrawable iconBackground = new GradientDrawable();
            iconBackground.setCornerRadius(12 * getResources().getDisplayMetrics().density);
            iconBackground.setColor(isDark ? 0xFF2C2C2E : 0xFFE5E5EA);
            holder.icon.setBackground(iconBackground);
            return holder;
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ZipExtractor.Entry entry = shown.get(position);
            holder.icon.setImageResource(iconFor(entry));
            holder.name.setText(entry.name);
            holder.meta.setText(describe(entry));
            holder.itemView.setOnClickListener(v -> {
                if (entry.directory) showFolder(entry.path);
                else openEntry(entry);
            });
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }
    }
}
