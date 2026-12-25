package com.fraugz.filemanager;

import android.Manifest;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbManager;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.text.TextUtils;
import android.database.Cursor;
import android.graphics.drawable.Drawable;
import android.content.pm.ResolveInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.provider.DocumentsContract;
import android.content.ContentUris;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.io.File;
import java.io.BufferedWriter;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Stack;
import java.util.concurrent.atomic.AtomicBoolean;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;


public class MainActivity extends AppCompatActivity implements FileAdapter.Listener {

    private static class AppChoice {
        final String packageName;
        final String label;
        final Drawable icon;

        AppChoice(String packageName, String label, Drawable icon) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
        }
    }

    private static class IncomingSharedItem {
        final Uri uri;
        final String displayName;

        IncomingSharedItem(Uri uri, String displayName) {
            this.uri = uri;
            this.displayName = displayName;
        }
    }

    private static class IncomingSharedText {
        final String text;
        final String displayName;

        IncomingSharedText(String text, String displayName) {
            this.text = text;
            this.displayName = displayName;
        }
    }

    private static final String TAG = "MainActivity";
    private static final int REQ_PERMISSION = 100;
    private static final int REQ_MANAGE_FILES = 101;
    private static final int REQ_SYSTEM_TRASH = 102;
    private static final int REQ_ZIP_PREVIEW = 103;
    private static final int SORT_NAME = 0, SORT_DATE = 1, SORT_SIZE = 2;
    /** @deprecated Auto-discovery disabled — adds noise without reliable intent signal. */
    @Deprecated private static final long AUTO_RECENT_SCAN_INTERVAL_MS = 60_000L;
    /** @deprecated Auto-discovery disabled. */
    @Deprecated private static final long AUTO_RECENT_LOOKBACK_MS = 14L * 24L * 60L * 60L * 1000L;
    /** @deprecated Auto-discovery disabled. */
    @Deprecated private static final int AUTO_RECENT_MAX_CANDIDATES = 120;
    /** @deprecated Auto-discovery disabled. */
    @Deprecated private static final int AUTO_RECENT_MAX_SCAN_DEPTH = 4;
    /** @deprecated Auto-discovery disabled. */
    @Deprecated private static final int AUTO_RECENT_MAX_VISITED_DIRS = 300;
    private int sortMode = SORT_NAME;
    private boolean isDark;
    private float uiScale = ThemeManager.UI_SCALE_DEFAULT;

    // Current tab
    private static final int TAB_STORAGE = 0, TAB_RECENT = 1;
    private int currentTab = TAB_STORAGE;

    // Views
    private View mainRoot, viewStorage, viewRecent, topActionBar, searchBar;
    private RecyclerView recycler, recyclerRecent;
    private View emptyView, emptyRecentView;
    private View selectionActionsBar;
    private HorizontalScrollView breadcrumbScroll;
    private LinearLayout breadcrumbContainer;
    private EditText searchInput;
    private LinearLayout pasteBar;
    private TextView pasteLabel, pageTitle, recentTitle, searchStatus, cancelSearchBtn, loadingStatusLabel, searchRegexToggle;
    private TextView actionSendLabel, actionOpenWithLabel, actionPlayLabel, actionSelectAllLabel, actionMoveLabel, actionCopyLabel, actionDeleteLabel, actionRenameLabel, actionInfoLabel;
    private ImageView actionSendIcon, actionOpenWithIcon, actionPlayIcon, actionSelectAllIcon, actionMoveIcon, actionCopyIcon, actionDeleteIcon, actionRenameIcon, actionInfoIcon;
    private ProgressBar searchProgress;
    private SwipeRefreshLayout swipeRefresh;
    private SwipeRefreshLayout swipeRefreshRecent;
    private ImageButton btnClearRecent;
    private ImageButton btnSelectAllRecent;
    private ImageButton btnSelectDayRecent;
    private ImageButton btnSelectAllInline;
    private ImageButton btnHomeInline;
    private TextView selectionCountLabel;

    // Custom bottom nav
    private LinearLayout bottomNav, tabRecent, tabStorage;
    private ImageView tabRecentIcon, tabStorageIcon;
    private TextView tabRecentLabel, tabStorageLabel;

    // Adapters
    private FileAdapter adapter;
    private FileAdapter recentListAdapter;
    private RecentAdapter recentGroupAdapter; // burst groups from MediaStore
    private RecyclerView recyclerRecentGroups;
    private final List<FileItem> fileItems = new ArrayList<>();
    private final List<FileItem> recentFileItems = new ArrayList<>();
    private final List<File> recentFilesCache = new ArrayList<>();
    private final Map<String, Long> recentAccessByPath = new HashMap<>();
    private final Map<String, Boolean> recentPinnedByPath = new HashMap<>();
    private volatile boolean mediaStoreScanRunning = false;

    // State
    private File currentDir;
    private final Stack<BackEntry> backStack = new Stack<>();
    // Where the folder list goes back to once the load in progress has finished.
    private int restorePosition = RecyclerView.NO_POSITION;
    private int restoreOffset = 0;
    private boolean directoryLoadInProgress = false;
    private boolean searchResultsShown = false;
    private Boolean hiddenShownApplied;
    private static final long EXIT_CONFIRM_WINDOW_MS = 2000;
    private long lastBackPressAtMs = 0;
    private int[] scrollBeforeSearch = {RecyclerView.NO_POSITION, 0};
    private final List<File> clipboardFiles = new ArrayList<>();
    private final List<IncomingSharedItem> incomingSharedItems = new ArrayList<>();
    private final List<IncomingSharedText> incomingSharedTexts = new ArrayList<>();
    private final List<String> pendingSharedTextPayloads = new ArrayList<>();
    private boolean pendingSharedTextConfig = false;
    private boolean clipboardIsCopy = false;
    private boolean regexSearch = false;
    private static final String VIEW_PREFS = "view";
    private static final String KEY_GRID_VIEW = "grid";
    private boolean gridView = false;
    private DividerItemDecoration listDivider;
    private String submittedQuery = "";
    private File sharedZipToReview;
    private File sharedZipKeepDir;
    // A ZIP received from another app: being previewed, then waiting for a folder to be extracted into.
    private File previewedExternalZip;
    private File pendingZip;
    private String pendingZipName;
    /** The folder of the pending ZIP to extract; "" for all of it. */
    private String pendingZipFolder = "";
    // USB drives and SD cards connected right now.
    private List<StorageVolumes.Volume> volumes = new ArrayList<>();
    private LinearLayout volumeRows;
    private StorageManager.StorageVolumeCallback volumeCallback;
    private BroadcastReceiver usbDetachedReceiver;
    private View searchHistoryScroll;
    private LinearLayout searchHistoryRows;
    private volatile boolean recursiveSearchCancelled = false;
    private Thread recursiveSearchThread;
    private int searchRequestId = 0;
    private volatile boolean directoryLoadCancelled = false;
    private Thread directoryLoadThread;
    private int directoryLoadRequestId = 0;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean tabTransitionRunning = false;
    private boolean tabSwipeTracking = false;
    private boolean tabSwipeActive = false;
    private int tabSwipeFromTab = TAB_STORAGE;
    private int tabSwipeToTab = -1;
    private float tabSwipeStartX = 0f;
    private float tabSwipeStartY = 0f;
    private float tabSwipeLastDx = 0f;
    private long tabSwipeStartTimeMs = 0L;
    private long suppressItemInteractionUntilMs = 0L;
    private String pendingLocateFilePath = null;
    private volatile boolean autoRecentScanRunning = false;
    private long lastAutoRecentScanAtMs = 0L;
    private Thread autoRecentScanThread;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Log.d(TAG, "onCreate start");
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        isDark = ThemeManager.getTheme(this) == ThemeManager.THEME_DARK;
        uiScale = ThemeManager.getUiScale(this);
        regexSearch = getSharedPreferences(SEARCH_PREFS, MODE_PRIVATE).getBoolean(KEY_REGEX_SEARCH, false);
        Log.d(TAG, "isDark=" + isDark);

        bindViews();
        applyThemeColors();
        setupRecyclerViews();
        setupListeners();
        watchVolumes();
        cleanupSharedZips();
        selectTab(TAB_STORAGE);
        handleIncomingShareIntent(getIntent());
        handleIncomingViewIntent();
        handleShortcutStartPath(getIntent());
        requestPermissions();
        UpdateChecker.checkOnce(this);
        Log.d(TAG, "onCreate complete");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingShareIntent(intent);
        handleShortcutStartPath(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean showHidden = HiddenFiles.isShown(this);
        if (hiddenShownApplied != null && hiddenShownApplied != showHidden
                && currentDir != null && !searchResultsShown && !directoryLoadInProgress) {
            loadDirectory(currentDir);
        }
        hiddenShownApplied = showHidden;
        refreshVolumes();
        handleIncomingViewIntent();
        if (sharedZipToReview != null) askWhatToDoWithSharedZip();
        if (currentTab == TAB_RECENT) {
            // Skip reload if we're in selection mode (e.g. returning from share chooser)
            boolean inSelection = recentListAdapter != null && recentListAdapter.isSelectionMode();
            if (!inSelection) loadRecentFiles();
        }
    }

    // ─────────────────────── BIND ────────────────────────────────────

    private void bindViews() {
        mainRoot            = findViewById(R.id.main_root);
        viewStorage         = findViewById(R.id.view_storage);
        viewRecent          = findViewById(R.id.view_recent);
        topActionBar        = findViewById(R.id.top_action_bar);
        recycler            = findViewById(R.id.recycler);
        recyclerRecent      = findViewById(R.id.recycler_recent);
        emptyView           = findViewById(R.id.empty_view);
        emptyRecentView     = findViewById(R.id.empty_recent_view);
        selectionActionsBar = findViewById(R.id.selection_actions_bar);
        breadcrumbScroll    = findViewById(R.id.breadcrumb_scroll);
        breadcrumbContainer = findViewById(R.id.breadcrumb_container);
        searchBar           = findViewById(R.id.search_bar);
        searchInput         = findViewById(R.id.search_input);
        searchHistoryScroll = findViewById(R.id.search_history_scroll);
        searchHistoryRows   = findViewById(R.id.search_history);
        volumeRows          = findViewById(R.id.volume_rows);
        pasteBar            = findViewById(R.id.paste_bar);
        pasteLabel          = findViewById(R.id.paste_label);
        pageTitle           = findViewById(R.id.page_title);
        recentTitle         = findViewById(R.id.recent_title);
        btnClearRecent      = findViewById(R.id.btn_clear_recent);
        btnSelectAllRecent  = findViewById(R.id.btn_select_all_recent);
        btnSelectDayRecent  = findViewById(R.id.btn_select_day_recent);
        btnSelectAllInline  = findViewById(R.id.btn_select_all_inline);
        btnHomeInline       = findViewById(R.id.btn_home_inline);
        selectionCountLabel = findViewById(R.id.tv_selection_count);
        searchProgress      = findViewById(R.id.search_progress);
        searchStatus        = findViewById(R.id.search_status);
        cancelSearchBtn     = findViewById(R.id.btn_cancel_search);
        searchRegexToggle   = findViewById(R.id.btn_search_regex);
        loadingStatusLabel  = findViewById(R.id.loading_status_label);
        actionSendLabel     = findViewById(R.id.action_send_label);
        actionOpenWithLabel = findViewById(R.id.action_open_with_label);
        actionPlayLabel     = findViewById(R.id.action_play_label);
        actionSelectAllLabel = findViewById(R.id.action_select_all_label);
        actionMoveLabel     = findViewById(R.id.action_move_label);
        actionCopyLabel     = findViewById(R.id.action_copy_label);
        actionDeleteLabel   = findViewById(R.id.action_delete_label);
        actionRenameLabel   = findViewById(R.id.action_rename_label);
        actionInfoLabel     = findViewById(R.id.action_info_label);
        actionSendIcon      = findViewById(R.id.action_send_icon);
        actionOpenWithIcon  = findViewById(R.id.action_open_with_icon);
        actionPlayIcon      = findViewById(R.id.action_play_icon);
        actionSelectAllIcon = findViewById(R.id.action_select_all_icon);
        actionMoveIcon      = findViewById(R.id.action_move_icon);
        actionCopyIcon      = findViewById(R.id.action_copy_icon);
        actionDeleteIcon    = findViewById(R.id.action_delete_icon);
        actionRenameIcon    = findViewById(R.id.action_rename_icon);
        actionInfoIcon      = findViewById(R.id.action_info_icon);
        swipeRefresh        = findViewById(R.id.swipe_refresh);
        swipeRefreshRecent  = findViewById(R.id.swipe_refresh_recent);
        bottomNav           = findViewById(R.id.bottom_nav);
        tabRecent           = findViewById(R.id.tab_recent);
        tabStorage          = findViewById(R.id.tab_storage);
        tabRecentIcon       = findViewById(R.id.tab_recent_icon);
        tabStorageIcon      = findViewById(R.id.tab_storage_icon);
        tabRecentLabel      = findViewById(R.id.tab_recent_label);
        tabStorageLabel     = findViewById(R.id.tab_storage_label);

        // Validate critical views
        for (int[] pair : new int[][]{{R.id.recycler},{R.id.view_storage},{R.id.bottom_nav}}) {
            if (findViewById(pair[0]) == null)
                Log.e(TAG, "MISSING VIEW: " + getResources().getResourceEntryName(pair[0]));
        }
    }

    // ─────────────────────── THEME ───────────────────────────────────

    private void applyThemeColors() {
        int bgMain      = isDark ? 0xFF000000 : 0xFFF2F2F7;
        int bgCard      = isDark ? 0xFF1C1C1E : 0xFFFFFFFF;
        int textPrimary = isDark ? 0xFFFFFFFF : 0xFF1C1C1E;
        int textSec     = isDark ? 0xFF888888 : 0xFF6B6B6B;
        int accent      = isDark ? 0xFF1E88E5 : 0xFF1565C0;
        int navBg       = isDark ? 0xFF111111 : 0xFFFFFFFF;
        int iconTint    = isDark ? 0xFFFFFFFF : 0xFF1C1C1E;
        int searchBg    = isDark ? 0xFF2C2C2E : 0xFFE5E5EA;
        int pasteBg     = isDark ? 0xFF1A2744 : 0xFFDCEBFF;
        int pasteText   = isDark ? 0xFFD6E0FF : 0xFF1F3A5B;

        safeSetBg(mainRoot, bgMain);
        safeSetBg(viewStorage, bgMain);
        safeSetBg(viewRecent, bgMain);
        safeSetBg(topActionBar, bgMain);
        safeSetBg(bottomNav, navBg);
        safeSetBg(selectionActionsBar, navBg);
        if (selectionCountLabel != null) selectionCountLabel.setBackgroundColor(navBg);
        safeSetBg(pasteBar, pasteBg);
        if (recycler != null) recycler.setBackgroundColor(bgMain);
        if (recyclerRecent != null) recyclerRecent.setBackgroundColor(bgMain);

        if (pageTitle != null) pageTitle.setTextColor(textPrimary);
        if (recentTitle != null) recentTitle.setTextColor(textPrimary);
        if (btnClearRecent != null) btnClearRecent.setColorFilter(iconTint);

        safeSetBg(searchBar, bgCard);
        safeSetBg(searchHistoryScroll, bgCard);
        if (searchInput != null) {
            searchInput.setTextColor(textPrimary);
            searchInput.setHintTextColor(textSec);
            searchInput.setBackgroundColor(searchBg);
        }
        if (searchStatus != null) searchStatus.setTextColor(textSec);
        if (loadingStatusLabel != null) loadingStatusLabel.setTextColor(textSec);
        if (cancelSearchBtn != null) ButtonStyles.text(cancelSearchBtn, isDark, uiScale);
        updateRegexToggle();
        if (pasteLabel != null) pasteLabel.setTextColor(pasteText);
        TextView pasteButton = findViewById(R.id.btn_paste);
        if (pasteButton != null) ButtonStyles.filled(pasteButton, isDark, uiScale);
        ImageButton pasteDismiss = findViewById(R.id.btn_paste_dismiss);
        if (pasteDismiss != null) pasteDismiss.setColorFilter(pasteText);
        if (actionSendLabel != null) actionSendLabel.setTextColor(iconTint);
        if (actionOpenWithLabel != null) actionOpenWithLabel.setTextColor(iconTint);
        if (actionPlayLabel != null) actionPlayLabel.setTextColor(iconTint);
        if (actionSelectAllLabel != null) actionSelectAllLabel.setTextColor(iconTint);
        if (actionMoveLabel != null) actionMoveLabel.setTextColor(iconTint);
        if (actionCopyLabel != null) actionCopyLabel.setTextColor(iconTint);
        if (actionDeleteLabel != null) actionDeleteLabel.setTextColor(iconTint);
        if (actionRenameLabel != null) actionRenameLabel.setTextColor(iconTint);
        if (actionInfoLabel != null) actionInfoLabel.setTextColor(iconTint);
        if (actionSendIcon != null) actionSendIcon.setColorFilter(iconTint);
        if (actionOpenWithIcon != null) actionOpenWithIcon.setColorFilter(iconTint);
        if (actionPlayIcon != null) actionPlayIcon.setColorFilter(iconTint);
        if (actionSelectAllIcon != null) actionSelectAllIcon.setColorFilter(iconTint);
        if (actionMoveIcon != null) actionMoveIcon.setColorFilter(iconTint);
        if (actionCopyIcon != null) actionCopyIcon.setColorFilter(iconTint);
        if (actionDeleteIcon != null) actionDeleteIcon.setColorFilter(iconTint);
        if (actionRenameIcon != null) actionRenameIcon.setColorFilter(iconTint);
        if (actionInfoIcon != null) actionInfoIcon.setColorFilter(iconTint);

        int[] iconBtns = {R.id.btn_search, R.id.btn_view_mode, R.id.btn_search_run, R.id.btn_search_help, R.id.btn_filter, R.id.btn_trash, R.id.btn_overflow, R.id.btn_back_inline, R.id.btn_select_all_inline, R.id.btn_new_folder_inline, R.id.btn_home_inline, R.id.btn_clear_recent, R.id.btn_select_all_recent, R.id.btn_select_day_recent};
        for (int id : iconBtns) {
            View v = findViewById(id);
            if (v instanceof ImageButton) ((ImageButton) v).setColorFilter(iconTint);
        }

        tintEmptyState(emptyView, textSec);
        tintEmptyState(emptyRecentView, textSec);

        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeColors(accent);
            swipeRefresh.setProgressBackgroundColorSchemeColor(bgCard);
        }
        if (swipeRefreshRecent != null) {
            swipeRefreshRecent.setColorSchemeColors(accent);
            swipeRefreshRecent.setProgressBackgroundColorSchemeColor(bgCard);
        }

        applyUiScale();

        // Keep status bar readable in light mode with enough contrast.
        int statusBarColor = isDark ? 0xFF000000 : 0xFFDCE3EC;
        getWindow().setStatusBarColor(statusBarColor);
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(!isDark);
        }
    }

    private void safeSetBg(View v, int color) {
        if (v != null) v.setBackgroundColor(color);
    }

    private void applyUiScale() {
        if (pageTitle != null) pageTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * uiScale);
        if (recentTitle != null) recentTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * uiScale);
        if (searchInput != null) searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * uiScale);
        if (pasteLabel != null) pasteLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * uiScale);
        if (tabRecentLabel != null) tabRecentLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * uiScale);
        if (tabStorageLabel != null) tabStorageLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * uiScale);
        if (searchStatus != null) searchStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * uiScale);
        if (loadingStatusLabel != null) loadingStatusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * uiScale);
        if (searchRegexToggle != null) searchRegexToggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * uiScale);
        if (actionSendLabel != null) actionSendLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);
        if (actionOpenWithLabel != null) actionOpenWithLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);
        if (actionPlayLabel != null) actionPlayLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);
        if (actionSelectAllLabel != null) actionSelectAllLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);
        if (actionMoveLabel != null) actionMoveLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);
        if (actionCopyLabel != null) actionCopyLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);
        if (actionDeleteLabel != null) actionDeleteLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);
        if (actionRenameLabel != null) actionRenameLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);
        if (actionInfoLabel != null) actionInfoLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * uiScale);

        // The buttons inside the search and paste bars stay at 48 dp: those bars do not grow.
        int iconButton = ButtonStyles.iconButtonSize(this, uiScale);
        int[] scaledIconButtons = {R.id.btn_search, R.id.btn_view_mode, R.id.btn_filter, R.id.btn_trash, R.id.btn_overflow,
                R.id.btn_new_folder_inline, R.id.btn_back_inline, R.id.btn_select_all_inline, R.id.btn_home_inline,
                R.id.btn_select_day_recent, R.id.btn_select_all_recent, R.id.btn_clear_recent};
        for (int id : scaledIconButtons) {
            setSquareSize(findViewById(id), iconButton);
        }
        setSquareSize(actionSendIcon, dp(24f * uiScale));
        setSquareSize(actionOpenWithIcon, dp(24f * uiScale));
        setSquareSize(actionPlayIcon, dp(24f * uiScale));
        setSquareSize(actionSelectAllIcon, dp(24f * uiScale));
        setSquareSize(actionMoveIcon, dp(24f * uiScale));
        setSquareSize(actionCopyIcon, dp(24f * uiScale));
        setSquareSize(actionDeleteIcon, dp(24f * uiScale));
        setSquareSize(actionRenameIcon, dp(24f * uiScale));
        setSquareSize(actionInfoIcon, dp(24f * uiScale));

        if (adapter != null) adapter.setUiScale(uiScale);
        if (recentListAdapter != null) recentListAdapter.setUiScale(uiScale);
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()));
    }

    private void setSquareSize(View v, int sizePx) {
        if (v == null) return;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null) return;
        if (lp.width != sizePx || lp.height != sizePx) {
            lp.width = sizePx;
            lp.height = sizePx;
            v.setLayoutParams(lp);
        }
    }

    private void tintEmptyState(View parent, int color) {
        if (!(parent instanceof LinearLayout)) return;
        for (int i = 0; i < ((LinearLayout) parent).getChildCount(); i++) {
            View c = ((LinearLayout) parent).getChildAt(i);
            if (c instanceof TextView) ((TextView) c).setTextColor(color);
        }
    }

    // ─────────────────────── CUSTOM BOTTOM NAV ───────────────────────

    private void selectTab(int tab) {
        currentTab = tab;
        updateTabVisualState(tab);

        if (tab == TAB_STORAGE) showStorageView();
        else                    showRecentView();
    }

    private void updateTabVisualState(int tab) {
        int accent   = isDark ? 0xFF1E88E5 : 0xFF1565C0;
        int inactive = isDark ? 0xFF666666 : 0xFF999999;
        int navBg    = isDark ? 0xFF111111 : 0xFFFFFFFF;

        safeSetBg(bottomNav, navBg);

        boolean storageActive = (tab == TAB_STORAGE);

        if (tabStorageIcon != null) tabStorageIcon.setColorFilter(storageActive ? accent : inactive);
        if (tabStorageLabel != null) tabStorageLabel.setTextColor(storageActive ? accent : inactive);
        if (tabRecentIcon != null)   tabRecentIcon.setColorFilter(storageActive ? inactive : accent);
        if (tabRecentLabel != null)  tabRecentLabel.setTextColor(storageActive ? inactive : accent);

        if (!storageActive && adapter != null && adapter.isSelectionMode()) {
            exitSelectionMode();
        }
        if (storageActive && recentListAdapter != null && recentListAdapter.isSelectionMode()) {
            exitSelectionMode();
        }
    }

    private void animateToTabBySwipe(int tab, boolean swipeLeft) {
        if (tabTransitionRunning || tab == currentTab) {
            selectTab(tab);
            return;
        }

        int fromTab = currentTab;
        View fromView = fromTab == TAB_STORAGE ? viewStorage : viewRecent;
        View toView = tab == TAB_STORAGE ? viewStorage : viewRecent;
        if (fromView == null || toView == null) {
            selectTab(tab);
            return;
        }

        currentTab = tab;
        updateTabVisualState(tab);

        View sortBtn = findViewById(R.id.btn_filter);
        if (sortBtn != null) sortBtn.setVisibility(tab == TAB_STORAGE ? View.VISIBLE : View.GONE);
        View viewModeBtn = findViewById(R.id.btn_view_mode);
        if (viewModeBtn != null) viewModeBtn.setVisibility(tab == TAB_STORAGE ? View.VISIBLE : View.GONE);
        View trashBtn = findViewById(R.id.btn_trash);
        if (trashBtn != null) trashBtn.setVisibility(View.VISIBLE);
        if (tab == TAB_RECENT) loadRecentFiles();

        float width = mainRoot != null ? mainRoot.getWidth() : 0f;
        if (width <= 0f) width = fromView.getWidth();
        if (width <= 0f) width = getResources().getDisplayMetrics().widthPixels;
        float offset = swipeLeft ? -width : width;

        tabTransitionRunning = true;
        toView.setVisibility(View.VISIBLE);
        toView.setTranslationX(-offset);
        toView.setAlpha(0.92f);

        fromView.animate()
                .translationX(offset)
                .alpha(0.70f)
                .setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        toView.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    fromView.setVisibility(View.GONE);
                    fromView.setTranslationX(0f);
                    fromView.setAlpha(1f);
                    toView.setTranslationX(0f);
                    toView.setAlpha(1f);
                    tabTransitionRunning = false;
                })
                .start();
    }

    // ─────────────────────── SETUP ───────────────────────────────────

    private void toggleViewMode() {
        gridView = !gridView;
        getSharedPreferences(VIEW_PREFS, MODE_PRIVATE).edit().putBoolean(KEY_GRID_VIEW, gridView).apply();
        applyViewMode();
    }

    /** Switches Storage (folders and search results) between list rows and a mosaic of thumbnails. */
    private void applyViewMode() {
        if (recycler == null || adapter == null) return;
        int firstVisible = 0;
        if (recycler.getLayoutManager() instanceof LinearLayoutManager) {
            firstVisible = ((LinearLayoutManager) recycler.getLayoutManager()).findFirstVisibleItemPosition();
        }
        if (gridView) {
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            int spans = Math.max(3, screenWidth / dp(110f * uiScale));
            int cellPx = screenWidth / spans - dp(12f);
            recycler.removeItemDecoration(listDivider);
            recycler.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, spans));
            adapter.setGridMode(true, cellPx);
        } else {
            recycler.setLayoutManager(new LinearLayoutManager(this));
            if (recycler.getItemDecorationCount() == 0) recycler.addItemDecoration(listDivider);
            adapter.setGridMode(false, 0);
        }
        if (firstVisible > 0) recycler.scrollToPosition(firstVisible);
        ImageButton button = findViewById(R.id.btn_view_mode);
        if (button != null) {
            button.setImageResource(gridView ? R.drawable.ic_view_list : R.drawable.ic_view_grid);
            button.setContentDescription(getString(gridView ? R.string.view_list : R.string.view_grid));
        }
    }

    private void setupRecyclerViews() {
        if (recycler != null) {
            recycler.setLayoutManager(new LinearLayoutManager(this));
            listDivider = new DividerItemDecoration(this, DividerItemDecoration.VERTICAL);
            recycler.addItemDecoration(listDivider);
            adapter = new FileAdapter(fileItems, this);
            adapter.setDarkTheme(isDark);
            adapter.setUiScale(uiScale);
            recycler.setAdapter(adapter);
            gridView = getSharedPreferences(VIEW_PREFS, MODE_PRIVATE).getBoolean(KEY_GRID_VIEW, false);
            applyViewMode();
        }

        if (recyclerRecent != null) {
            recyclerRecent.setLayoutManager(new LinearLayoutManager(this));
            recyclerRecent.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
            recentListAdapter = new FileAdapter(recentFileItems, new FileAdapter.Listener() {
                @Override
                public void onItemClick(FileItem item) {
                    MainActivity.this.onItemClick(item);
                }

                @Override
                public void onItemLongClick(FileItem item) {
                    MainActivity.this.onItemLongClick(item);
                }

                @Override
                public void onMoreClick(FileItem item, View anchor) {
                    MainActivity.this.onMoreClick(item, anchor);
                }
            });
            recentListAdapter.setDarkTheme(isDark);
            recentListAdapter.setUiScale(uiScale);
            recentListAdapter.setRecentMode(true);
            recyclerRecent.setAdapter(recentListAdapter);
        }

        // Burst-groups horizontal strip
        recyclerRecentGroups = findViewById(R.id.recycler_recent_groups);
        if (recyclerRecentGroups != null) {
            recyclerRecentGroups.setLayoutManager(
                    new androidx.recyclerview.widget.LinearLayoutManager(
                            this, androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, false));
            recentGroupAdapter = new RecentAdapter(this, new ArrayList<>(), new RecentAdapter.OnFileClick() {
                @Override
                public void onClick(File file) {
                    try {
                        RecentManager.add(MainActivity.this, file.getAbsolutePath());
                        openFile(file);
                    } catch (Exception e) { Log.e(TAG, "group file click", e); }
                }
                @Override
                public void onLongPress(File file, View anchor) {
                    // Long-press on individual files inside a group dialog — no-op for now
                }
            });
            recyclerRecentGroups.setAdapter(recentGroupAdapter);
        }
    }

    private void setupListeners() {
        if (swipeRefresh != null) {
            swipeRefresh.setOnRefreshListener(() -> {
                try { if (currentDir != null) loadDirectory(currentDir); }
                catch (Exception e) { Log.e(TAG, "refresh error", e); }
                finally { swipeRefresh.setRefreshing(false); }
            });
        }
        if (swipeRefreshRecent != null) {
            swipeRefreshRecent.setOnRefreshListener(() -> {
                loadRecentFiles();
                triggerMediaStoreRecentDiscovery(true); // force scan, bypass throttle
                // Spinner is hidden by loadRecentFiles completion; hide here as fallback
                mainHandler.postDelayed(() -> {
                    if (swipeRefreshRecent != null) swipeRefreshRecent.setRefreshing(false);
                }, 3000);
            });
        }

        setClickSafe(R.id.btn_search,            v -> toggleSearch());
        setClickSafe(R.id.btn_view_mode,         v -> toggleViewMode());
        setClickSafe(R.id.btn_filter,            v -> showSortMenu(v));
        setClickSafe(R.id.btn_trash,             v -> startActivity(new Intent(this, TrashActivity.class)));
        setClickSafe(R.id.btn_overflow,          v -> startActivity(new Intent(this, SettingsActivity.class)));
        setClickSafe(R.id.btn_clear_recent,      v -> confirmClearRecents());
        setClickSafe(R.id.btn_select_all_recent, v -> selectAllRecentFiles());
        setClickSafe(R.id.btn_select_day_recent, v -> showSelectByDayDialog());
        setClickSafe(R.id.btn_select_all_inline, v -> toggleSelectAllInline());
        setClickSafe(R.id.btn_new_folder_inline, v -> showNewFolderDialog());
        setClickSafe(R.id.btn_home_inline, v -> navigateToStorageRoot());
        setClickSafe(R.id.btn_back_inline, v -> onBackPressed());
        setClickSafe(R.id.btn_paste,             v -> pasteClipboard());
        setClickSafe(R.id.btn_paste_dismiss,     v -> {
            clipboardFiles.clear();
            incomingSharedItems.clear();
            incomingSharedTexts.clear();
            pendingSharedTextPayloads.clear();
            pendingSharedTextConfig = false;
            discardPendingZip();
        });
        setClickSafe(R.id.action_send,           v -> handlePrimaryAction());
        setClickSafe(R.id.action_open_with,      v -> handleOpenAction());
        setClickSafe(R.id.action_play,           v -> handleSecondaryAction());
        setClickSafe(R.id.action_move,           v -> markSelectionForMove());
        setClickSafe(R.id.action_copy,           v -> copySelection());
        setClickSafe(R.id.action_delete,         v -> handleDeleteAction());
        setClickSafe(R.id.action_rename,         v -> renameSelection());
        setClickSafe(R.id.action_info,           v -> { if (currentTab == TAB_RECENT) togglePinForSelectedRecent(); else showInfoForSelection(); });

        setupSwipeNavigation();

        if (cancelSearchBtn != null) {
            cancelSearchBtn.setOnClickListener(v -> cancelRecursiveSearch(true));
        }
        if (searchRegexToggle != null) {
            searchRegexToggle.setOnClickListener(v -> toggleRegexSearch());
        }
        setClickSafe(R.id.btn_search_run,  v -> runSearch());
        setClickSafe(R.id.btn_search_help, v -> showSearchHelp());

        if (tabStorage != null) tabStorage.setOnClickListener(v -> selectTab(TAB_STORAGE));
        if (tabRecent != null)  tabRecent.setOnClickListener(v -> selectTab(TAB_RECENT));

        if (searchInput != null) {
            searchInput.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    try { onSearchTextChanged(s.toString()); } catch (Exception e) { Log.e(TAG, "filter", e); }
                }
                public void afterTextChanged(Editable s) {}
            });
            searchInput.setOnEditorActionListener((v, actionId, event) -> {
                boolean enterPressed = event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                        && event.getAction() == android.view.KeyEvent.ACTION_DOWN;
                if (actionId != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH && !enterPressed) return false;
                runSearch();
                return true;
            });
        }
    }

    private void setupSwipeNavigation() {
        // Swipe gesture is handled in dispatchTouchEvent with finger-following animation.
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        // Touching the screen while a folder loads means the user has taken over the list.
        if (ev != null && ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            restorePosition = RecyclerView.NO_POSITION;
        }
        handleInteractiveTabSwipe(ev);
        return super.dispatchTouchEvent(ev);
    }

    private void handleInteractiveTabSwipe(MotionEvent ev) {
        if (ev == null || tabTransitionRunning) return;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                RecyclerView activeList = currentTab == TAB_STORAGE ? recycler : recyclerRecent;
                if (activeList instanceof FastScrollRecyclerView) {
                    int[] location = new int[2];
                    activeList.getLocationOnScreen(location);
                    if (((FastScrollRecyclerView) activeList).hitsFastScrollThumb(
                            ev.getRawX() - location[0], ev.getRawY() - location[1])) {
                        tabSwipeTracking = false;
                        break;
                    }
                }
                tabSwipeTracking = true;
                tabSwipeActive = false;
                tabSwipeToTab = -1;
                tabSwipeFromTab = currentTab;
                tabSwipeStartX = ev.getX();
                tabSwipeStartY = ev.getY();
                tabSwipeLastDx = 0f;
                tabSwipeStartTimeMs = System.currentTimeMillis();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!tabSwipeTracking) break;
                float dx = ev.getX() - tabSwipeStartX;
                float dy = ev.getY() - tabSwipeStartY;
                if (!tabSwipeActive) {
                    if (Math.abs(dx) < dp(12)) break;
                    if (Math.abs(dx) <= Math.abs(dy)) {
                        tabSwipeTracking = false;
                        break;
                    }
                    if (tabSwipeFromTab == TAB_STORAGE && dx > 0) {
                        tabSwipeToTab = TAB_RECENT;
                    } else if (tabSwipeFromTab == TAB_RECENT && dx < 0) {
                        tabSwipeToTab = TAB_STORAGE;
                    } else {
                        tabSwipeTracking = false;
                        break;
                    }
                    prepareInteractiveTabSwipe();
                    tabSwipeActive = true;
                    suppressItemInteractionUntilMs = System.currentTimeMillis() + 250L;
                }
                if (tabSwipeActive) {
                    applyInteractiveTabSwipe(dx);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (tabSwipeActive) {
                    finishInteractiveTabSwipe();
                    suppressItemInteractionUntilMs = System.currentTimeMillis() + 250L;
                }
                tabSwipeTracking = false;
                break;
        }
    }

    private boolean shouldBlockItemInteraction() {
        if (tabTransitionRunning || tabSwipeActive) return true;
        return System.currentTimeMillis() < suppressItemInteractionUntilMs;
    }

    private void prepareInteractiveTabSwipe() {
        View toView = tabSwipeToTab == TAB_STORAGE ? viewStorage : viewRecent;
        if (toView == null) return;
        toView.setVisibility(View.VISIBLE);
        toView.setAlpha(0.92f);
        tabSwipeLastDx = 0f;
    }

    private void applyInteractiveTabSwipe(float rawDx) {
        View fromView = tabSwipeFromTab == TAB_STORAGE ? viewStorage : viewRecent;
        View toView = tabSwipeToTab == TAB_STORAGE ? viewStorage : viewRecent;
        if (fromView == null || toView == null) return;

        float width = mainRoot != null ? mainRoot.getWidth() : 0f;
        if (width <= 0f) width = getResources().getDisplayMetrics().widthPixels;

        float dx = rawDx;
        if (tabSwipeFromTab == TAB_STORAGE && tabSwipeToTab == TAB_RECENT) {
            dx = Math.max(0f, Math.min(width, dx));
            fromView.setTranslationX(dx);
            toView.setTranslationX(dx - width);
        } else if (tabSwipeFromTab == TAB_RECENT && tabSwipeToTab == TAB_STORAGE) {
            dx = Math.min(0f, Math.max(-width, dx));
            fromView.setTranslationX(dx);
            toView.setTranslationX(dx + width);
        }

        float progress = Math.min(1f, Math.abs(dx) / Math.max(1f, width));
        fromView.setAlpha(1f - (0.25f * progress));
        toView.setAlpha(0.92f + (0.08f * progress));
        tabSwipeLastDx = dx;
    }

    private void finishInteractiveTabSwipe() {
        View fromView = tabSwipeFromTab == TAB_STORAGE ? viewStorage : viewRecent;
        View toView = tabSwipeToTab == TAB_STORAGE ? viewStorage : viewRecent;
        if (fromView == null || toView == null) {
            tabSwipeActive = false;
            return;
        }

        float width = mainRoot != null ? mainRoot.getWidth() : 0f;
        if (width <= 0f) width = getResources().getDisplayMetrics().widthPixels;
        float progress = Math.min(1f, Math.abs(tabSwipeLastDx) / Math.max(1f, width));

        long elapsed = Math.max(1L, System.currentTimeMillis() - tabSwipeStartTimeMs);
        float velocity = (tabSwipeLastDx / elapsed) * 1000f;
        boolean commit = progress >= 0.35f || Math.abs(velocity) >= 900f;

        tabTransitionRunning = true;

        if (commit) {
            float finalFromX = tabSwipeFromTab == TAB_STORAGE ? width : -width;
            fromView.animate()
                    .translationX(finalFromX)
                    .alpha(0.72f)
                    .setDuration(160)
                    .withEndAction(() -> {
                        fromView.setVisibility(View.GONE);
                        fromView.setTranslationX(0f);
                        fromView.setAlpha(1f);
                    })
                    .start();

            toView.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(160)
                    .withEndAction(() -> {
                        currentTab = tabSwipeToTab;
                        updateTabVisualState(currentTab);
                        if (currentTab == TAB_RECENT) {
                            showRecentView();
                        } else {
                            showStorageView();
                        }
                        tabTransitionRunning = false;
                        tabSwipeActive = false;
                    })
                    .start();
        } else {
            fromView.animate().translationX(0f).alpha(1f).setDuration(160).start();
            toView.animate()
                    .translationX(tabSwipeFromTab == TAB_STORAGE ? -width : width)
                    .alpha(0.92f)
                    .setDuration(160)
                    .withEndAction(() -> {
                        toView.setVisibility(View.GONE);
                        toView.setTranslationX(0f);
                        toView.setAlpha(1f);
                        tabTransitionRunning = false;
                        tabSwipeActive = false;
                    })
                    .start();
        }
    }

    private void setClickSafe(int id, View.OnClickListener l) {
        View v = findViewById(id);
        if (v != null) v.setOnClickListener(v2 -> {
            try { l.onClick(v2); } catch (Exception e) {
                Log.e(TAG, "click error " + getResources().getResourceEntryName(id), e);
                toast(getString(R.string.error_with_reason, e.getMessage()));
            }
        });
    }

    // ─────────────────────── VIEWS ───────────────────────────────────

    private void showStorageView() {
        if (currentTab == TAB_RECENT || (viewRecent != null && viewRecent.getVisibility() == View.VISIBLE)) {
            recentTabLeftAtMs = System.currentTimeMillis();
        }
        if (viewStorage != null) viewStorage.setVisibility(View.VISIBLE);
        if (viewRecent != null)  viewRecent.setVisibility(View.GONE);
        View sortBtn = findViewById(R.id.btn_filter);
        if (sortBtn != null) sortBtn.setVisibility(View.VISIBLE);
        View viewModeBtn = findViewById(R.id.btn_view_mode);
        if (viewModeBtn != null) viewModeBtn.setVisibility(View.VISIBLE);
        View trashBtn = findViewById(R.id.btn_trash);
        if (trashBtn != null) trashBtn.setVisibility(View.VISIBLE);
    }

    private void showRecentView() {
        if (viewStorage != null) viewStorage.setVisibility(View.GONE);
        if (viewRecent != null)  viewRecent.setVisibility(View.VISIBLE);
        View sortBtn = findViewById(R.id.btn_filter);
        if (sortBtn != null) sortBtn.setVisibility(View.GONE);
        View viewModeBtn = findViewById(R.id.btn_view_mode);
        if (viewModeBtn != null) viewModeBtn.setVisibility(View.GONE);
        View trashBtn = findViewById(R.id.btn_trash);
        if (trashBtn != null) trashBtn.setVisibility(View.VISIBLE);
        // Force a fresh MediaStore scan if the user was away from Recents for more than 30s
        boolean forceDiscovery = recentTabLeftAtMs > 0L
                && (System.currentTimeMillis() - recentTabLeftAtMs) > RECENT_TAB_REENTRY_FORCE_MS;
        loadRecentFiles();
        if (forceDiscovery) triggerMediaStoreRecentDiscovery(true);
    }

    private void loadRecentFiles() {
        try {
            List<RecentManager.RecentEntry> entries = RecentManager.getEntries(this);
            List<File> files = new ArrayList<>();
            recentAccessByPath.clear();
            recentPinnedByPath.clear();
            for (RecentManager.RecentEntry entry : entries) {
                File f = new File(entry.path);
                if (!f.exists()) continue;
                if (f.isDirectory() && !entry.isPinned) continue; // only pinned folders in Recientes
                if (f.isFile() || f.isDirectory()) {
                    files.add(f);
                    recentAccessByPath.put(f.getAbsolutePath(), entry.accessedAt);
                    recentPinnedByPath.put(f.getAbsolutePath(), entry.isPinned);
                }
            }

            // The entries already come ordered: pinned first, then most recent first.
            recentFilesCache.clear();
            recentFilesCache.addAll(files);

            // Only a search the user has launched is re-applied when the list reloads.
            String q = searchBar != null && searchBar.getVisibility() == View.VISIBLE ? submittedQuery : "";
            if (!q.isEmpty()) {
                applyRecentFilter(q);
                return;
            }
            if (recentTitle != null) recentTitle.setText(R.string.recent);

            syncRecentItemsWithFiles(files);
            if (recentListAdapter != null) {
                recentListAdapter.setRecentMetadata(recentAccessByPath, recentPinnedByPath);
            }

            boolean empty = files.isEmpty();
            if (recyclerRecent != null)  recyclerRecent.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (emptyRecentView != null) emptyRecentView.setVisibility(empty ? View.VISIBLE : View.GONE);
            updateClearRecentsButtonState(!files.isEmpty());
            if (!empty && recentListAdapter != null) recentListAdapter.notifyDataSetChanged();
        } catch (Exception e) { Log.e(TAG, "loadRecentFiles", e); }

        // Discover files created/downloaded by other apps via MediaStore (persists across restarts).
        // Called outside the try-catch so it always runs, even when the list is empty.
        triggerMediaStoreRecentDiscovery();
    }

    // ─── MediaStore exclusion helpers ────────────────────────────────────────

    private static final String MS_PREFS          = "mediastore_exclusions";
    private static final String SEARCH_PREFS      = "search";
    private static final String KEY_REGEX_SEARCH  = "regex";
    private static final long SHARED_ZIP_KEEP_MS  = 60L * 60L * 1000L;
    private static final long INCOMING_ZIP_KEEP_MS = 24L * 60L * 60L * 1000L;
    private static final String MS_KEY_CLEAR_MS   = "last_clear_ms";
    private static final String MS_KEY_EXCLUDED   = "excluded_paths";

    private void msExcludeAdd(String path) {
        if (path == null) return;
        android.content.SharedPreferences p = getSharedPreferences(MS_PREFS, MODE_PRIVATE);
        java.util.Set<String> set = new java.util.HashSet<>(p.getStringSet(MS_KEY_EXCLUDED, new java.util.HashSet<>()));
        set.add(path);
        p.edit().putStringSet(MS_KEY_EXCLUDED, set).apply();
    }

    private void msExcludeSetClearTimestamp() {
        getSharedPreferences(MS_PREFS, MODE_PRIVATE)
                .edit().putLong(MS_KEY_CLEAR_MS, System.currentTimeMillis()).apply();
    }

    /** Returns true if a file should be skipped by the MediaStore scan. */
    private boolean msIsExcluded(String path, long fileTimestampMs) {
        android.content.SharedPreferences p = getSharedPreferences(MS_PREFS, MODE_PRIVATE);
        long lastClear = p.getLong(MS_KEY_CLEAR_MS, 0L);
        if (lastClear > 0L && fileTimestampMs <= lastClear) return true;
        java.util.Set<String> excluded = p.getStringSet(MS_KEY_EXCLUDED, java.util.Collections.emptySet());
        return excluded.contains(path);
    }

    // ─── MediaStore scan (deprecated — to restore, call triggerMediaStoreScan() at end of loadRecentFiles()) ───

    /** @deprecated MediaStore scan deprecated. Kept for potential restore. */
    @Deprecated
    private void triggerMediaStoreScan() {
        if (!hasStorageReadAccess()) return;
        if (mediaStoreScanRunning) return;
        mediaStoreScanRunning = true;
        new Thread(() -> {
            try {
                List<RecentItem> scanned = MediaStoreScanner.scan(MainActivity.this);

                // Snapshot of paths already in the main list
                java.util.Set<String> manualPaths = new java.util.HashSet<>();
                for (File f : recentFilesCache) manualPaths.add(f.getAbsolutePath());

                // Flatten groups and individuals into a single deduplicated list
                List<File> newFiles = new ArrayList<>();
                Map<String, Long> newTimestamps = new HashMap<>();

                for (RecentItem ri : scanned) {
                    List<File> candidates = ri.isGroup ? ri.groupFiles
                            : (ri.singleFile != null ? Collections.singletonList(ri.singleFile) : new ArrayList<>());
                    for (File f : candidates) {
                        if (f == null) continue;
                        String path = f.getAbsolutePath();
                        if (manualPaths.contains(path) || newTimestamps.containsKey(path)) continue;
                        if (msIsExcluded(path, ri.timestamp)) continue;
                        newFiles.add(f);
                        newTimestamps.put(path, ri.timestamp);
                    }
                }

                if (newFiles.isEmpty()) return;

                mainHandler.post(() -> {
                    try {
                        for (File f : newFiles) {
                            recentFilesCache.add(f);
                            recentAccessByPath.put(f.getAbsolutePath(),
                                    newTimestamps.get(f.getAbsolutePath()));
                            recentPinnedByPath.put(f.getAbsolutePath(), false);
                        }
                        Collections.sort(recentFilesCache, (a, b) -> {
                            Long ta = recentAccessByPath.get(a.getAbsolutePath());
                            Long tb = recentAccessByPath.get(b.getAbsolutePath());
                            long va = ta != null ? ta : a.lastModified();
                            long vb = tb != null ? tb : b.lastModified();
                            return Long.compare(vb, va);
                        });
                        syncRecentItemsWithFiles(recentFilesCache);
                        if (recentListAdapter != null) {
                            recentListAdapter.setRecentMetadata(recentAccessByPath, recentPinnedByPath);
                            recentListAdapter.notifyDataSetChanged();
                        }
                        if (recyclerRecent != null) recyclerRecent.setVisibility(View.VISIBLE);
                        if (emptyRecentView != null) emptyRecentView.setVisibility(View.GONE);
                        if (recyclerRecentGroups != null) recyclerRecentGroups.setVisibility(View.GONE);
                        updateClearRecentsButtonState(true);
                    } catch (Exception e) { Log.e(TAG, "triggerMediaStoreScan post", e); }
                });
            } catch (Exception e) {
                Log.e(TAG, "triggerMediaStoreScan", e);
            } finally {
                mediaStoreScanRunning = false;
            }
        }, "mediastore-scan").start();
    }

    /** @deprecated Auto-discovery removed. Kept for potential restore. */
    @Deprecated
    private void triggerAutoRecentDiscovery(boolean force) {
        if (!hasStorageReadAccess()) return;
        if (autoRecentScanRunning) return;

        long now = System.currentTimeMillis();
        if (!force && (now - lastAutoRecentScanAtMs) < AUTO_RECENT_SCAN_INTERVAL_MS) {
            return;
        }

        autoRecentScanRunning = true;
        lastAutoRecentScanAtMs = now;

        autoRecentScanThread = new Thread(() -> {
            try {
                List<File> roots = getAutoRecentScanRoots();
                if (roots.isEmpty()) return;

                List<File> candidates = new ArrayList<>();
                int[] visitedDirs = new int[]{0};
                long since = System.currentTimeMillis() - AUTO_RECENT_LOOKBACK_MS;
                for (File root : roots) {
                    collectAutoRecentCandidates(root, 0, since, visitedDirs, candidates);
                    if (candidates.size() >= AUTO_RECENT_MAX_CANDIDATES) break;
                    if (visitedDirs[0] >= AUTO_RECENT_MAX_VISITED_DIRS) break;
                }

                if (candidates.isEmpty()) return;

                Collections.sort(candidates, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                if (candidates.size() > AUTO_RECENT_MAX_CANDIDATES) {
                    candidates = new ArrayList<>(candidates.subList(0, AUTO_RECENT_MAX_CANDIDATES));
                }

                boolean changed = RecentManager.mergeAutoDiscovered(MainActivity.this, candidates);
                if (changed) {
                    mainHandler.post(() -> {
                        if (currentTab == TAB_RECENT) {
                            loadRecentFiles();
                        }
                    });
                }
            } catch (Exception e) {
                Log.w(TAG, "auto recent discovery failed", e);
            } finally {
                autoRecentScanRunning = false;
                autoRecentScanThread = null;
            }
        }, "auto-recent-scan");
        autoRecentScanThread.start();
    }

    /** @deprecated Auto-discovery removed. Kept for potential restore. */
    @Deprecated
    private List<File> getAutoRecentScanRoots() {
        List<File> roots = new ArrayList<>();
        addScanRoot(roots, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS));
        addScanRoot(roots, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS));

        File storageRoot = Environment.getExternalStorageDirectory();
        if (storageRoot != null) {
            addScanRoot(roots, new File(storageRoot, "Download/WhatsApp Documents"));
            addScanRoot(roots, new File(storageRoot, "WhatsApp/Media/WhatsApp Documents"));
            addScanRoot(roots, new File(storageRoot, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents"));
        }
        return roots;
    }

    /** @deprecated Auto-discovery removed. Kept for potential restore. */
    @Deprecated
    private void addScanRoot(List<File> roots, File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        String abs = dir.getAbsolutePath();
        for (File current : roots) {
            if (abs.equals(current.getAbsolutePath())) return;
        }
        roots.add(dir);
    }

    /** @deprecated Auto-discovery removed. Kept for potential restore. */
    @Deprecated
    private void collectAutoRecentCandidates(File dir,
                                             int depth,
                                             long since,
                                             int[] visitedDirs,
                                             List<File> out) {
        if (dir == null || out == null || visitedDirs == null) return;
        if (depth > AUTO_RECENT_MAX_SCAN_DEPTH) return;
        if (visitedDirs[0] >= AUTO_RECENT_MAX_VISITED_DIRS) return;
        if (out.size() >= AUTO_RECENT_MAX_CANDIDATES) return;
        if (!dir.exists() || !dir.isDirectory() || !dir.canRead()) return;

        visitedDirs[0]++;
        File[] children = dir.listFiles();
        if (children == null || children.length == 0) return;

        for (File child : children) {
            if (child == null) continue;
            String name = child.getName();
            if (name == null || name.startsWith(".")) continue;

            if (child.isFile()) {
                if (child.lastModified() >= since) {
                    out.add(child);
                    if (out.size() >= AUTO_RECENT_MAX_CANDIDATES) return;
                }
                continue;
            }

            if (child.isDirectory()) {
                collectAutoRecentCandidates(child, depth + 1, since, visitedDirs, out);
                if (out.size() >= AUTO_RECENT_MAX_CANDIDATES) return;
                if (visitedDirs[0] >= AUTO_RECENT_MAX_VISITED_DIRS) return;
            }
        }
    }

    // ─── MediaStore recent discovery (unified, no hardcoded paths) ───────────

    private volatile boolean mediaStoreDiscoveryRunning = false;
    /** Epoch-ms of the last completed MediaStore discovery scan (in-process only, resets on restart). */
    private long lastMediaStoreDiscoveryAtMs = 0L;
    private static final long MEDIA_STORE_DISCOVERY_INTERVAL_MS = 5 * 60_000L; // 5 minutes
    /** Epoch-ms when the user last left the Recents tab. Used to bypass the throttle on re-entry. */
    private long recentTabLeftAtMs = 0L;
    private static final long RECENT_TAB_REENTRY_FORCE_MS = 30_000L; // force scan if away >30s

    /**
     * Queries {@link MediaStoreScanner#queryRecentFiles} in a background thread and merges
     * results into {@link RecentManager} via {@link RecentManager#mergeAutoDiscovered}.
     * Results survive app restarts (unlike the deprecated {@link #triggerMediaStoreScan()}).
     *
     * <p>Only one scan runs at a time. Safe to call from the main thread.
     */
    private void triggerMediaStoreRecentDiscovery() {
        triggerMediaStoreRecentDiscovery(false);
    }

    private void triggerMediaStoreRecentDiscovery(boolean force) {
        if (!hasStorageReadAccess()) return;
        if (mediaStoreDiscoveryRunning) return;
        long now = System.currentTimeMillis();
        if (!force && now - lastMediaStoreDiscoveryAtMs < MEDIA_STORE_DISCOVERY_INTERVAL_MS) return;
        mediaStoreDiscoveryRunning = true;

        new Thread(() -> {
            try {
                long since = System.currentTimeMillis() - MediaStoreScanner.getQueryLookbackMs();
                List<MediaStoreScanner.Entry> discovered = MediaStoreScanner.queryRecentFiles(MainActivity.this, since);
                boolean changed = RecentManager.mergeMediaStoreDiscovered(MainActivity.this, discovered);
                lastMediaStoreDiscoveryAtMs = System.currentTimeMillis();
                if (changed) {
                    mainHandler.post(() -> {
                        if (swipeRefreshRecent != null) swipeRefreshRecent.setRefreshing(false);
                        if (currentTab == TAB_RECENT) loadRecentFiles();
                    });
                } else {
                    mainHandler.post(() -> {
                        if (swipeRefreshRecent != null) swipeRefreshRecent.setRefreshing(false);
                    });
                }
            } catch (Exception e) {
                Log.e(TAG, "triggerMediaStoreRecentDiscovery", e);
            } finally {
                mediaStoreDiscoveryRunning = false;
            }
        }, "ms-recent-discovery").start();
    }

    private boolean hasStorageReadAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    // ─────────────────────── PERMISSIONS ─────────────────────────────

    private void requestPermissions() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (Environment.isExternalStorageManager()) {
                    loadRootDirectory();
                } else {
                    new AlertDialog.Builder(this)
                        .setTitle(R.string.required_permission)
                        .setMessage(R.string.full_storage_permission_message)
                        .setPositiveButton(R.string.allow, (d, w) -> {
                            try {
                                startActivityForResult(new Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + getPackageName())), REQ_MANAGE_FILES);
                            } catch (Exception e) { loadRootDirectory(); }
                        })
                        .setNegativeButton(R.string.read_only, (d, w) -> loadRootDirectory())
                        .show();
                }
            } else {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this, new String[]{
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERMISSION);
                } else {
                    loadRootDirectory();
                }
            }
        } catch (Exception e) { Log.e(TAG, "requestPermissions", e); loadRootDirectory(); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_ZIP_PREVIEW) handleZipPreviewResult(res, data);
        if (req == REQ_MANAGE_FILES) loadRootDirectory();
        if (req == REQ_SYSTEM_TRASH) {
            if (res == RESULT_OK) {
                loadDirectory(currentDir);
                loadRecentFiles();
                toast(getString(R.string.moved_to_trash_done));
            }
            exitSelectionMode();
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, @NonNull String[] p, @NonNull int[] g) {
        super.onRequestPermissionsResult(req, p, g);
        if (req == REQ_PERMISSION) loadRootDirectory();
    }

    // ─────────────────────── FILE LOADING ────────────────────────────

    private void loadRootDirectory() {
        try {
            File root = Environment.getExternalStorageDirectory();
            Log.d(TAG, "root=" + root + " exists=" + root.exists() + " canRead=" + root.canRead());
            loadDirectory(root);
        } catch (Exception e) {
            Log.e(TAG, "loadRootDirectory", e);
            toast(getString(R.string.error_loading_storage, e.getMessage()));
        }
    }

    /**
     * Opens a folder at the top. Reloading the folder already on screen (after a delete, a rename,
     * a paste...) keeps the list where it was instead.
     */
    private void loadDirectory(File dir) {
        int position = RecyclerView.NO_POSITION;
        int offset = 0;
        if (dir != null && dir.equals(currentDir) && pendingLocateFilePath == null) {
            int[] scroll = directoryLoadInProgress ? new int[]{restorePosition, restoreOffset}
                    : searchResultsShown ? scrollBeforeSearch
                    : currentScroll();
            position = scroll[0];
            offset = scroll[1];
        }
        loadDirectory(dir, position, offset);
    }

    private void loadDirectory(File dir, int scrollPosition, int scrollOffset) {
        try {
            cancelRecursiveSearch(false);
            cancelDirectoryLoad();
            Log.d(TAG, "loadDirectory: " + dir.getAbsolutePath());
            currentDir = dir;
            restorePosition = scrollPosition;
            restoreOffset = scrollOffset;
            directoryLoadInProgress = true;
            setSearchResultsShown(false);

            fileItems.clear();
            if (adapter != null) adapter.notifyDataSetChanged();

            // Open immediately and stream files progressively.
            if (swipeRefresh != null) {
                swipeRefresh.setVisibility(View.VISIBLE);
                swipeRefresh.setRefreshing(true);
            }
            if (emptyView != null) emptyView.setVisibility(View.GONE);
            showLoadingStatus(getString(R.string.loading));

            updateBreadcrumb();
            updatePasteBar();
            updateSelectionActionsBar();

            final int requestId = ++directoryLoadRequestId;
            directoryLoadCancelled = false;
            directoryLoadThread = new Thread(() -> loadDirectoryIncrementally(dir, requestId), "directory-loader");
            directoryLoadThread.start();
        } catch (Exception e) {
            Log.e(TAG, "loadDirectory error", e);
            toast(getString(R.string.error_with_reason, e.getMessage()));
        }
    }

    private void loadDirectoryIncrementally(File dir, int requestId) {
        try {
            File[] files = dir.listFiles();
            final boolean showHidden = HiddenFiles.isShown(this);
            Log.d(TAG, "files=" + (files == null ? "null" : files.length));
            if (directoryLoadCancelled || requestId != directoryLoadRequestId) return;

            List<FileItem> loaded = new ArrayList<>();
            final int batchSize = 80;
            List<FileItem> pendingBatch = new ArrayList<>(batchSize);

            if (files != null) {
                for (File f : files) {
                    if (directoryLoadCancelled || requestId != directoryLoadRequestId) return;
                    if (HiddenFiles.shouldSkip(f.getName(), showHidden)) continue;

                    FileItem item = new FileItem(f);
                    loaded.add(item);
                    pendingBatch.add(item);

                    if (pendingBatch.size() >= batchSize) {
                        List<FileItem> toPublish = new ArrayList<>(pendingBatch);
                        pendingBatch.clear();
                        publishDirectoryBatch(toPublish, requestId);
                    }
                }
            }

            if (!pendingBatch.isEmpty()) {
                publishDirectoryBatch(new ArrayList<>(pendingBatch), requestId);
            }

            if (directoryLoadCancelled || requestId != directoryLoadRequestId) return;

            // Keep user-selected sorting once full load has arrived.
            List<FileItem> sorted = new ArrayList<>(loaded);
            Comparator<File> comp = getComparator();
            Collections.sort(sorted, (a, b) -> comp.compare(a.getFile(), b.getFile()));

            mainHandler.post(() -> {
                if (directoryLoadCancelled || requestId != directoryLoadRequestId) return;
                fileItems.clear();
                fileItems.addAll(sorted);
                applyPendingLocateSelection();
                if (adapter != null) adapter.notifyDataSetChanged();
                restoreScroll();
                finishDirectoryLoading();
            });
        } catch (Exception e) {
            Log.e(TAG, "loadDirectoryIncrementally", e);
            mainHandler.post(() -> {
                if (requestId == directoryLoadRequestId) {
                    finishDirectoryLoading();
                    toast(getString(R.string.error_loading_folder, e.getMessage()));
                }
            });
        }
    }

    private void publishDirectoryBatch(List<FileItem> batch, int requestId) {
        mainHandler.post(() -> {
            if (directoryLoadCancelled || requestId != directoryLoadRequestId) return;
            int start = fileItems.size();
            fileItems.addAll(batch);
            if (adapter != null) adapter.notifyItemRangeInserted(start, batch.size());
            if (emptyView != null) emptyView.setVisibility(View.GONE);
            if (swipeRefresh != null) swipeRefresh.setVisibility(View.VISIBLE);
            showLoadingStatus(getString(R.string.loading) + " " + fileItems.size());
        });
    }

    private void finishDirectoryLoading() {
        directoryLoadInProgress = false;
        boolean empty = fileItems.isEmpty();
        if (swipeRefresh != null) {
            swipeRefresh.setRefreshing(false);
            swipeRefresh.setVisibility(View.VISIBLE); // always visible so pull-to-refresh works on empty folders
        }
        if (emptyView != null) emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        hideLoadingStatus();
    }

    private void cancelDirectoryLoad() {
        directoryLoadCancelled = true;
        directoryLoadInProgress = false;
        directoryLoadRequestId++;
        if (directoryLoadThread != null) {
            directoryLoadThread.interrupt();
            directoryLoadThread = null;
        }
        hideLoadingStatus();
    }

    /** First visible row of the folder list and how far it is scrolled, or NO_POSITION when empty. */
    private int[] currentScroll() {
        if (recycler != null && recycler.getLayoutManager() instanceof LinearLayoutManager) {
            LinearLayoutManager lm = (LinearLayoutManager) recycler.getLayoutManager();
            int position = lm.findFirstVisibleItemPosition();
            View row = position == RecyclerView.NO_POSITION ? null : lm.findViewByPosition(position);
            if (row != null) {
                return new int[]{position, lm.getDecoratedTop(row) - recycler.getPaddingTop()};
            }
        }
        return new int[]{RecyclerView.NO_POSITION, 0};
    }

    private void restoreScroll() {
        int position = restorePosition;
        restorePosition = RecyclerView.NO_POSITION;
        if (position < 0 || fileItems.isEmpty() || recycler == null) return;
        if (recycler.getLayoutManager() instanceof LinearLayoutManager) {
            ((LinearLayoutManager) recycler.getLayoutManager())
                    .scrollToPositionWithOffset(Math.min(position, fileItems.size() - 1), restoreOffset);
        }
    }

    private void showLoadingStatus(String text) {
        if (loadingStatusLabel == null) return;
        loadingStatusLabel.setText(text);
        loadingStatusLabel.setVisibility(View.VISIBLE);
    }

    private void hideLoadingStatus() {
        if (loadingStatusLabel == null) return;
        loadingStatusLabel.setVisibility(View.GONE);
    }

    private Comparator<File> getComparator() {
        return (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
            switch (sortMode) {
                case SORT_DATE: return Long.compare(b.lastModified(), a.lastModified());
                case SORT_SIZE: return Long.compare(a.isFile() ? b.length() : 0, b.isFile() ? a.length() : 0);
                default:        return a.getName().compareToIgnoreCase(b.getName());
            }
        };
    }

    /** Typing never searches: only the search button or the keyboard's search key do. */
    private void onSearchTextChanged(String text) {
        boolean searching = cancelSearchBtn != null && cancelSearchBtn.getVisibility() == View.VISIBLE;
        if (searchStatus != null && !searching) searchStatus.setVisibility(View.GONE);
        if (text.trim().isEmpty() && !submittedQuery.isEmpty()) {
            submittedQuery = "";
            showUnfilteredList();
        }
        updateSearchHistory();
    }

    /** The last searches, offered while the search field is open and empty. Tapping one runs it. */
    private void updateSearchHistory() {
        if (searchHistoryScroll == null || searchHistoryRows == null) return;
        boolean open = searchBar != null && searchBar.getVisibility() == View.VISIBLE;
        boolean empty = searchInput == null || searchInput.getText() == null
                || searchInput.getText().toString().trim().isEmpty();
        List<String> history = open && empty ? SearchHistory.get(this) : new ArrayList<>();
        searchHistoryRows.removeAllViews();
        if (history.isEmpty()) {
            searchHistoryScroll.setVisibility(View.GONE);
            return;
        }
        int textPrimary = isDark ? 0xFFFFFFFF : 0xFF1C1C1E;
        int textSec = isDark ? 0xFF888888 : 0xFF6B6B6B;
        int rowHeight = ButtonStyles.iconButtonSize(this, uiScale);
        for (final String query : history) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(20), 0, dp(8), 0);
            row.setBackgroundResource(resolveSelectableBackground());
            row.setOnClickListener(v -> {
                if (searchInput == null) return;
                searchInput.setText(query);
                searchInput.setSelection(query.length());
                runSearch();
            });

            ImageView icon = new ImageView(this);
            icon.setImageResource(R.drawable.ic_recent);
            icon.setColorFilter(textSec);
            row.addView(icon, new LinearLayout.LayoutParams(dp(18), dp(18)));

            TextView text = new TextView(this);
            text.setText(query);
            text.setTextColor(textPrimary);
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * uiScale);
            text.setSingleLine(true);
            text.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            textParams.setMarginStart(dp(14));
            row.addView(text, textParams);

            ImageButton remove = new ImageButton(this);
            remove.setImageResource(R.drawable.ic_close);
            remove.setColorFilter(textSec);
            remove.setBackgroundResource(resolveSelectableBackground());
            remove.setContentDescription(getString(R.string.search_history_remove));
            remove.setOnClickListener(v -> {
                SearchHistory.remove(this, query);
                updateSearchHistory();
            });
            row.addView(remove, new LinearLayout.LayoutParams(rowHeight, rowHeight));

            searchHistoryRows.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, rowHeight));
        }
        // The keyboard is open below: the list scrolls rather than push the rest off the screen.
        int tallest = getResources().getDisplayMetrics().heightPixels / 3;
        ViewGroup.LayoutParams params = searchHistoryScroll.getLayoutParams();
        params.height = history.size() * rowHeight > tallest ? tallest : ViewGroup.LayoutParams.WRAP_CONTENT;
        searchHistoryScroll.setLayoutParams(params);
        searchHistoryScroll.setVisibility(View.VISIBLE);
    }

    private void runSearch() {
        if (searchInput == null) return;
        hideSearchKeyboard();
        String query = searchInput.getText() == null ? "" : searchInput.getText().toString().trim();
        if (query.isEmpty()) {
            if (!submittedQuery.isEmpty()) {
                submittedQuery = "";
                showUnfilteredList();
            }
            return;
        }
        submittedQuery = query;
        SearchHistory.add(this, query);
        if (currentTab == TAB_RECENT) {
            cancelRecursiveSearch(false);
            applyRecentFilter(query);
        } else if (currentDir != null) {
            startRecursiveSearch(query);
        }
    }

    private void showUnfilteredList() {
        cancelRecursiveSearch(false);
        if (currentTab == TAB_RECENT) {
            loadRecentFiles();
        } else if (currentDir != null) {
            loadDirectory(currentDir);
        }
    }

    /** Closes the search bar without touching the list on screen. */
    private void hideSearchBar() {
        if (searchBar != null) searchBar.setVisibility(View.GONE);
        // Cleared first: emptying the text of a launched search reloads the list.
        submittedQuery = "";
        if (searchInput != null) searchInput.setText("");
        hideSearchKeyboard();
        updateSearchHistory();
    }

    private void hideSearchKeyboard() {
        if (searchInput == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
    }

    private void showSearchHelp() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.search_help_title)
                .setMessage(R.string.search_help_text)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void applyRecentFilter(String query) {
        if (recentListAdapter == null) return;
        if (!regexSearch) {
            SearchMatcher matcher = SearchMatcher.create(query, false);
            List<File> filtered = new ArrayList<>();
            for (File f : recentFilesCache) {
                if (matcher.matches(f.getName())) filtered.add(f);
            }
            showRecentFilterResult(filtered);
            return;
        }

        final int requestId = ++searchRequestId;
        recursiveSearchCancelled = false;
        final List<File> candidates = new ArrayList<>(recentFilesCache);
        recursiveSearchThread = new Thread(() -> {
            SearchMatcher matcher = compileSearchMatcher(query, true, requestId);
            if (matcher == null) return;
            List<File> filtered = new ArrayList<>();
            for (File f : candidates) {
                if (recursiveSearchCancelled || requestId != searchRequestId) return;
                if (matcher.matches(f.getName())) filtered.add(f);
            }
            mainHandler.post(() -> {
                if (recursiveSearchCancelled || requestId != searchRequestId) return;
                showRecentFilterResult(filtered);
            });
        }, "recent-search");
        recursiveSearchThread.start();
    }

    private void showRecentFilterResult(List<File> filtered) {
        if (recentListAdapter == null) return;
        if (recentTitle != null) recentTitle.setText(R.string.search_results);
        syncRecentItemsWithFiles(filtered);
        recentListAdapter.setRecentMetadata(recentAccessByPath, recentPinnedByPath);

        boolean empty = filtered.isEmpty();
        if (recyclerRecent != null) recyclerRecent.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (emptyRecentView != null) emptyRecentView.setVisibility(empty ? View.VISIBLE : View.GONE);
        updateClearRecentsButtonState(!recentFilesCache.isEmpty());
        if (!empty) recentListAdapter.notifyDataSetChanged();
    }

    private void updateClearRecentsButtonState(boolean hasItems) {
        if (btnClearRecent == null) return;
        btnClearRecent.setEnabled(hasItems);
        btnClearRecent.setAlpha(hasItems ? 1f : 0.35f);
    }

    private void confirmClearRecents() {
        if (recentFilesCache.isEmpty()) {
            updateClearRecentsButtonState(false);
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_clear_title)
                .setMessage(R.string.confirm_clear_recent_message)
                .setPositiveButton(R.string.clear_all, (d, w) -> {
                    msExcludeSetClearTimestamp();
                    RecentManager.clearUnpinned(this);
                    loadRecentFiles();
                    toast(getString(R.string.recents_cleared));
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void startRecursiveSearch(String query) {
        cancelRecursiveSearch(false);
        if (!searchResultsShown) {
            scrollBeforeSearch = directoryLoadInProgress ? new int[]{restorePosition, restoreOffset} : currentScroll();
        }
        cancelDirectoryLoad();
        final int requestId = ++searchRequestId;
        recursiveSearchCancelled = false;
        showSearchProgress(true, getString(R.string.searching));

        final boolean regex = regexSearch;
        final boolean showHiddenFiles = HiddenFiles.isShown(this);
        final File rootDir = currentDir;
        recursiveSearchThread = new Thread(() -> {
            SearchMatcher matcher = compileSearchMatcher(query, regex, requestId);
            if (matcher == null) return;
            SearchCollector collector = new SearchCollector(showHiddenFiles);
            recursiveCollect(rootDir, matcher, collector, requestId);
            if (recursiveSearchCancelled || requestId != searchRequestId) return;

            // Matches were shown as they came, in the order the folders were read; now sort them.
            List<FileItem> sorted = sortSearchResults(collector.all);
            mainHandler.post(() -> {
                if (recursiveSearchCancelled || requestId != searchRequestId) return;
                fileItems.clear();
                fileItems.addAll(sorted);
                setSearchResultsShown(true);
                if (adapter != null) adapter.notifyDataSetChanged();
                if (!collector.published && recycler != null) recycler.scrollToPosition(0);
                boolean empty = fileItems.isEmpty();
                if (swipeRefresh != null) swipeRefresh.setVisibility(View.VISIBLE);
                if (emptyView != null)    emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
                showSearchProgress(false, "");
            });
        }, "recursive-search");
        recursiveSearchThread.start();
    }

    /** Matches found so far by the search thread, and the ones not yet handed to the list. */
    private static final class SearchCollector {
        static final long FLUSH_INTERVAL_MS = 300;
        final List<FileItem> all = new ArrayList<>();
        final List<FileItem> pending = new ArrayList<>();
        final boolean showHidden;
        int scanned;
        long lastFlushMs = System.currentTimeMillis();
        boolean published;

        SearchCollector(boolean showHidden) {
            this.showHidden = showHidden;
        }
    }

    private void recursiveCollect(File dir, SearchMatcher matcher, SearchCollector c, int requestId) {
        if (dir == null || recursiveSearchCancelled || requestId != searchRequestId) return;
        File[] files = dir.listFiles();
        if (files == null) return;

        for (File f : files) {
            if (recursiveSearchCancelled || requestId != searchRequestId) return;
            if (HiddenFiles.shouldSkip(f.getName(), c.showHidden)) continue;

            c.scanned++;
            if (matcher.matches(f.getName())) {
                FileItem item = new FileItem(f);
                c.all.add(item);
                c.pending.add(item);
            }

            if (c.scanned % 120 == 0) {
                long now = System.currentTimeMillis();
                if (!c.pending.isEmpty() && now - c.lastFlushMs >= SearchCollector.FLUSH_INTERVAL_MS) {
                    publishSearchBatch(new ArrayList<>(c.pending), !c.published, requestId);
                    c.pending.clear();
                    c.published = true;
                    c.lastFlushMs = now;
                }
                int currentScanned = c.scanned;
                int found = c.all.size();
                mainHandler.post(() -> {
                    if (!recursiveSearchCancelled && requestId == searchRequestId) {
                        showSearchProgress(true, getString(R.string.searching) + " " + currentScanned
                                + (found > 0 ? " · " + found : ""));
                    }
                });
            }

            if (f.isDirectory()) {
                recursiveCollect(f, matcher, c, requestId);
            }
        }
    }

    private void publishSearchBatch(List<FileItem> batch, boolean first, int requestId) {
        mainHandler.post(() -> {
            if (recursiveSearchCancelled || requestId != searchRequestId) return;
            if (first) {
                fileItems.clear();
                setSearchResultsShown(true);
                fileItems.addAll(batch);
                if (adapter != null) adapter.notifyDataSetChanged();
                if (recycler != null) recycler.scrollToPosition(0);
            } else {
                int start = fileItems.size();
                fileItems.addAll(batch);
                if (adapter != null) adapter.notifyItemRangeInserted(start, batch.size());
            }
            if (swipeRefresh != null) swipeRefresh.setVisibility(View.VISIBLE);
            if (emptyView != null) emptyView.setVisibility(View.GONE);
        });
    }

    /** Sorts like the folder list does, but reads each file's date or size once, not on every comparison. */
    private List<FileItem> sortSearchResults(List<FileItem> items) {
        final int mode = sortMode;
        final int n = items.size();
        final boolean[] dir = new boolean[n];
        final long[] key = new long[n];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            File f = items.get(i).getFile();
            dir[i] = f.isDirectory();
            if (mode == SORT_DATE) key[i] = f.lastModified();
            else if (mode == SORT_SIZE) key[i] = dir[i] ? 0 : f.length();
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> {
            if (dir[a] != dir[b]) return dir[a] ? -1 : 1;
            if (mode == SORT_DATE || mode == SORT_SIZE) return Long.compare(key[b], key[a]);
            return items.get(a).getName().compareToIgnoreCase(items.get(b).getName());
        });
        List<FileItem> sorted = new ArrayList<>(n);
        for (Integer i : order) sorted.add(items.get(i));
        return sorted;
    }

    /**
     * Called from a search thread, because a large expression can take seconds to compile.
     * Returns null, and says so in the search bar, when the text is not a valid expression.
     */
    private SearchMatcher compileSearchMatcher(String query, boolean regex, int requestId) {
        try {
            return SearchMatcher.create(query, regex);
        } catch (IllegalArgumentException e) {
            mainHandler.post(() -> {
                if (requestId != searchRequestId) return;
                showSearchProgress(false, "");
                if (searchStatus != null) {
                    searchStatus.setText(R.string.search_regex_invalid);
                    searchStatus.setTextColor(0xFFFF453A);
                    searchStatus.setVisibility(View.VISIBLE);
                }
            });
            return null;
        }
    }

    private void toggleRegexSearch() {
        regexSearch = !regexSearch;
        getSharedPreferences(SEARCH_PREFS, MODE_PRIVATE).edit().putBoolean(KEY_REGEX_SEARCH, regexSearch).apply();
        updateRegexToggle();
        toast(getString(regexSearch ? R.string.search_regex_on : R.string.search_regex_off));
    }

    private void updateRegexToggle() {
        if (searchRegexToggle != null) {
            int accent = isDark ? 0xFF1E88E5 : 0xFF1565C0;
            int inactive = isDark ? 0xFF888888 : 0xFF6B6B6B;
            // Filled when on, outlined when off, so the state shows at a glance.
            android.graphics.drawable.GradientDrawable chip = new android.graphics.drawable.GradientDrawable();
            chip.setCornerRadius(dp(8));
            if (regexSearch) chip.setColor(accent);
            else chip.setStroke(dp(1), inactive);
            // The drawn chip stays small inside a 48 dp touch target.
            searchRegexToggle.setBackground(
                    new android.graphics.drawable.InsetDrawable(chip, dp(6), dp(9), dp(6), dp(9)));
            searchRegexToggle.setTextColor(regexSearch ? 0xFFFFFFFF : inactive);
            searchRegexToggle.setSelected(regexSearch);
        }
        if (searchInput != null) {
            searchInput.setHint(regexSearch ? R.string.search_regex_hint : R.string.search_files);
        }
    }

    private void showSearchProgress(boolean searching, String status) {
        // The buttons give way to the progress text, which would not fit next to them.
        int buttons = searching ? View.GONE : View.VISIBLE;
        if (searchRegexToggle != null) searchRegexToggle.setVisibility(buttons);
        for (int id : new int[]{R.id.btn_search_run, R.id.btn_search_help}) {
            View button = findViewById(id);
            if (button != null) button.setVisibility(buttons);
        }
        if (searchProgress != null) searchProgress.setVisibility(searching ? View.VISIBLE : View.GONE);
        if (searchStatus != null) {
            searchStatus.setTextColor(isDark ? 0xFF888888 : 0xFF6B6B6B);
            searchStatus.setVisibility(searching ? View.VISIBLE : View.GONE);
            if (searching) searchStatus.setText(status);
        }
        if (cancelSearchBtn != null) cancelSearchBtn.setVisibility(searching ? View.VISIBLE : View.GONE);
    }

    private void cancelRecursiveSearch(boolean notifyUser) {
        recursiveSearchCancelled = true;
        searchRequestId++;

        if (recursiveSearchThread != null) {
            recursiveSearchThread.interrupt();
            recursiveSearchThread = null;
        }

        showSearchProgress(false, "");
        if (notifyUser) toast(getString(R.string.search_cancelled));
    }

    // ─────────────────────── BREADCRUMB ──────────────────────────────

    private void updateBreadcrumb() {
        if (currentDir == null || breadcrumbScroll == null) return;
        try {
            updateVolumeRows();
            final StorageVolumes.Volume volume = StorageVolumes.containing(volumes, currentDir);
            File root = volume != null ? volume.dir : Environment.getExternalStorageDirectory();
            // The internal storage needs no path at its top; a drive says there which one it is.
            boolean isRoot = currentDir.equals(root) && volume == null;
            breadcrumbScroll.setVisibility(isRoot ? View.GONE : View.VISIBLE);
            if (isRoot || breadcrumbContainer == null) return;

            breadcrumbContainer.removeAllViews();
            List<File> parts = new ArrayList<>();
            File f = currentDir;
            while (f != null && !f.equals(root.getParentFile())) {
                parts.add(0, f);
                if (f.equals(root)) break;
                f = f.getParentFile();
            }

            breadcrumbContainer.setOrientation(LinearLayout.VERTICAL);

            final int maxLineChars = 46;
            int currentLineChars = 0;
            LinearLayout currentRow = new LinearLayout(this);
            currentRow.setOrientation(LinearLayout.HORIZONTAL);
            currentRow.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            breadcrumbContainer.addView(currentRow);

            int accent = isDark ? 0xFF8EB3D8 : 0xFF2A5B87;
            int muted = isDark ? 0xFFB7C2CF : 0xFF526478;

            for (int i = 0; i < parts.size(); i++) {
                final File part = parts.get(i);
                boolean isLast = (i == parts.size() - 1);
                String label = !part.equals(root) ? part.getName()
                        : volume != null ? volume.label : getString(R.string.internal_short);
                String segmentText = isLast ? label : (label + "  ›  ");

                int segmentChars = segmentText.length();
                if (currentLineChars > 0 && currentLineChars + segmentChars > maxLineChars) {
                    currentRow = new LinearLayout(this);
                    currentRow.setOrientation(LinearLayout.HORIZONTAL);
                    currentRow.setLayoutParams(new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
                    breadcrumbContainer.addView(currentRow);
                    currentLineChars = 0;
                }

                TextView tv = new TextView(this);
                tv.setText(segmentText);
                tv.setTextSize(13f);
                tv.setTextColor(isLast ? muted : accent);
                tv.setSingleLine(true);
                if (!isLast) {
                    tv.setOnClickListener(v -> navigateTo(part));
                }
                currentRow.addView(tv);
                currentLineChars += segmentChars;
            }
        } catch (Exception e) { Log.e(TAG, "breadcrumb", e); }
    }

    // ─────────────────────── USB DRIVES AND SD CARDS ─────────────────

    /** Keeps the list of connected drives current while this screen exists. */
    private void watchVolumes() {
        refreshVolumes();
        StorageManager manager = getSystemService(StorageManager.class);
        if (manager != null) {
            volumeCallback = new StorageManager.StorageVolumeCallback() {
                @Override
                public void onStateChanged(StorageVolume volume) {
                    refreshVolumes();
                }
            };
            manager.registerStorageVolumeCallback(getMainExecutor(), volumeCallback);
        }
        // A drive pulled out without being ejected is not reported as a change of state.
        usbDetachedReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                refreshVolumes();
                // The system takes a moment to drop the volume.
                mainHandler.postDelayed(MainActivity.this::refreshVolumes, 1500);
            }
        };
        ContextCompat.registerReceiver(this, usbDetachedReceiver,
                new IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED), ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    private void stopWatchingVolumes() {
        StorageManager manager = getSystemService(StorageManager.class);
        if (manager != null && volumeCallback != null) manager.unregisterStorageVolumeCallback(volumeCallback);
        volumeCallback = null;
        if (usbDetachedReceiver != null) unregisterReceiver(usbDetachedReceiver);
        usbDetachedReceiver = null;
    }

    private void refreshVolumes() {
        if (isFinishing() || isDestroyed()) return;
        try {
            StorageVolumes.Volume shown = StorageVolumes.containing(volumes, currentDir);
            volumes = StorageVolumes.removable(this);
            if (shown != null && StorageVolumes.containing(volumes, currentDir) == null) {
                leaveRemovedVolume(shown);
            } else {
                dropBackEntriesThatNoLongerExist();
                updateVolumeRows();
            }
        } catch (Exception e) {
            Log.e(TAG, "refreshVolumes", e);
        }
    }

    /** The drive on screen was ejected or pulled out: nothing of it can be shown any more. */
    private void leaveRemovedVolume(StorageVolumes.Volume volume) {
        cancelRecursiveSearch(false);
        if (searchBar != null && searchBar.getVisibility() == View.VISIBLE) hideSearchBar();
        navigateToStorageRoot();
        toast(getString(R.string.volume_removed, volume.label));
    }

    private void dropBackEntriesThatNoLongerExist() {
        // Only folders outside the internal storage are checked: a drive goes away as a whole.
        String internal = Environment.getExternalStorageDirectory().getAbsolutePath();
        backStack.removeIf(entry -> !entry.dir.getAbsolutePath().startsWith(internal) && !entry.dir.isDirectory());
    }

    /** A row for each connected drive, at the top of the internal storage. */
    private void updateVolumeRows() {
        if (volumeRows == null) return;
        boolean atInternalRoot = currentDir != null && currentDir.equals(Environment.getExternalStorageDirectory())
                && !searchResultsShown;
        volumeRows.removeAllViews();
        if (!atInternalRoot || volumes.isEmpty()) {
            volumeRows.setVisibility(View.GONE);
            return;
        }
        int textPrimary = isDark ? 0xFFFFFFFF : 0xFF1C1C1E;
        int textSec = isDark ? 0xFF888888 : 0xFF6B6B6B;
        int accent = isDark ? 0xFF1E88E5 : 0xFF1565C0;
        for (final StorageVolumes.Volume volume : volumes) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(60));
            row.setPadding(dp(20), dp(6), dp(12), dp(6));
            row.setBackgroundResource(resolveSelectableBackground());
            row.setOnClickListener(v -> openVolume(volume.dir));

            ImageView icon = new ImageView(this);
            icon.setImageResource(R.drawable.ic_usb);
            icon.setColorFilter(accent);
            row.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this);
            name.setText(volume.label);
            name.setTextColor(textPrimary);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * uiScale);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(name);
            long total = volume.dir.getTotalSpace();
            if (total > 0) {
                TextView space = new TextView(this);
                space.setText(getString(R.string.volume_free_space,
                        TrashManager.formatSize(volume.dir.getUsableSpace()), TrashManager.formatSize(total)));
                space.setTextColor(textSec);
                space.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * uiScale);
                texts.addView(space);
            }
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            textParams.setMarginStart(dp(16));
            row.addView(texts, textParams);

            ImageView chevron = new ImageView(this);
            chevron.setImageResource(R.drawable.ic_chevron_right);
            chevron.setColorFilter(textSec);
            row.addView(chevron, new LinearLayout.LayoutParams(dp(20), dp(20)));

            volumeRows.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        volumeRows.setVisibility(View.VISIBLE);
    }

    private int resolveSelectableBackground() {
        TypedValue value = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        return value.resourceId;
    }

    /** Goes to the top of a drive. Back returns to where the user was. */
    private void openVolume(File dir) {
        if (dir.equals(currentDir) && !searchResultsShown) return;
        if (currentDir != null) backStack.push(new BackEntry(currentDir, currentScroll()));
        if (searchBar != null && searchBar.getVisibility() == View.VISIBLE) hideSearchBar();
        loadDirectory(dir, RecyclerView.NO_POSITION, 0);
        exitSelectionMode();
    }

    /** The system asked to have a storage shown: the "Explore" action of its notification. */
    private void openStorageRoot(Uri root) {
        final File dir = StorageVolumes.directoryOfRoot(this, root);
        if (dir == null || !dir.isDirectory()) {
            toast(getString(R.string.volume_open_error));
            return;
        }
        // Posted: on a fresh start the first folder is loaded after this, and would replace it.
        mainHandler.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            selectTab(TAB_STORAGE);
            refreshVolumes();
            openVolume(dir);
        });
    }

    private boolean isOnRemovableVolume(List<File> files) {
        List<StorageVolumes.Volume> current = StorageVolumes.removable(this);
        for (File file : files) {
            if (StorageVolumes.containing(current, file) != null) return true;
        }
        return false;
    }

    // ─────────────────────── NAVIGATION ──────────────────────────────

    /**
     * A place to go back to: a folder with the position of its list, or, when {@code query} is set,
     * the results of a search made from that folder.
     */
    private static final class BackEntry {
        final File dir;
        final int position;
        final int offset;
        final String query;
        final boolean regex;
        final List<FileItem> results;
        final int[] folderScroll;

        BackEntry(File dir, int[] scroll) {
            this(dir, scroll, null, false, null, null);
        }

        BackEntry(File dir, int[] scroll, String query, boolean regex, List<FileItem> results, int[] folderScroll) {
            this.dir = dir;
            this.position = scroll[0];
            this.offset = scroll[1];
            this.query = query;
            this.regex = regex;
            this.results = results;
            this.folderScroll = folderScroll;
        }
    }

    private void navigateTo(File dir) {
        if (searchResultsShown) {
            backStack.push(new BackEntry(currentDir, currentScroll(), submittedQuery, regexSearch,
                    new ArrayList<>(fileItems), scrollBeforeSearch));
            hideSearchBar();
        } else {
            backStack.push(new BackEntry(currentDir, currentScroll()));
        }
        RecentManager.add(this, dir.getAbsolutePath());
        loadDirectory(dir, RecyclerView.NO_POSITION, 0);
        exitSelectionMode();
    }

    /** Back to the results of a search, as they were left, without searching again. */
    private void showSearchResults(BackEntry entry) {
        cancelRecursiveSearch(false);
        cancelDirectoryLoad();
        exitSelectionMode();
        currentDir = entry.dir;
        restorePosition = RecyclerView.NO_POSITION;
        scrollBeforeSearch = entry.folderScroll;
        submittedQuery = entry.query;
        if (regexSearch != entry.regex) {
            regexSearch = entry.regex;
            getSharedPreferences(SEARCH_PREFS, MODE_PRIVATE).edit().putBoolean(KEY_REGEX_SEARCH, regexSearch).apply();
        }
        updateRegexToggle();
        if (searchBar != null) searchBar.setVisibility(View.VISIBLE);
        if (searchInput != null) {
            searchInput.setText(entry.query);
            searchInput.setSelection(entry.query.length());
        }
        updateSearchHistory();

        fileItems.clear();
        fileItems.addAll(entry.results);
        setSearchResultsShown(true);
        if (adapter != null) adapter.notifyDataSetChanged();
        if (entry.position >= 0 && !fileItems.isEmpty() && recycler != null
                && recycler.getLayoutManager() instanceof LinearLayoutManager) {
            ((LinearLayoutManager) recycler.getLayoutManager())
                    .scrollToPositionWithOffset(Math.min(entry.position, fileItems.size() - 1), entry.offset);
        }
        if (swipeRefresh != null) {
            swipeRefresh.setRefreshing(false);
            swipeRefresh.setVisibility(View.VISIBLE);
        }
        if (emptyView != null) emptyView.setVisibility(fileItems.isEmpty() ? View.VISIBLE : View.GONE);
        updateBreadcrumb();
        updatePasteBar();
        dropResultsThatNoLongerExist();
    }

    private void dropResultsThatNoLongerExist() {
        final int requestId = ++searchRequestId;
        final List<FileItem> shown = new ArrayList<>(fileItems);
        new Thread(() -> {
            List<FileItem> existing = new ArrayList<>();
            for (FileItem item : shown) {
                if (requestId != searchRequestId) return;
                if (item.getFile().exists()) existing.add(item);
            }
            if (existing.size() == shown.size()) return;
            mainHandler.post(() -> {
                if (requestId != searchRequestId || !searchResultsShown) return;
                fileItems.clear();
                fileItems.addAll(existing);
                if (adapter != null) adapter.notifyDataSetChanged();
                if (emptyView != null) emptyView.setVisibility(fileItems.isEmpty() ? View.VISIBLE : View.GONE);
            });
        }, "results-check").start();
    }

    private void setSearchResultsShown(boolean shown) {
        searchResultsShown = shown;
        updateVolumeRows();
        if (pageTitle != null) {
            pageTitle.setText(shown ? R.string.search_results
                    : isPickerMode ? R.string.select_file : R.string.storage);
        }
    }

    private void navigateToStorageRoot() {
        try {
            backStack.clear();
            File root = Environment.getExternalStorageDirectory();
            if (root != null && root.exists() && root.isDirectory()) {
                loadDirectory(root);
                exitSelectionMode();
            }
        } catch (Exception e) {
            Log.e(TAG, "navigateToStorageRoot", e);
        }
    }

    private void createFolderShortcut(File folder) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            toast(getString(R.string.shortcut_not_supported));
            return;
        }
        String id = "shortcut_" + folder.getAbsolutePath().replace("/", "_");
        Intent launchIntent = new Intent(this, MainActivity.class);
        launchIntent.setAction(Intent.ACTION_MAIN);
        launchIntent.putExtra("EXTRA_START_PATH", folder.getAbsolutePath());
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        ShortcutInfoCompat shortcut = new ShortcutInfoCompat.Builder(this, id)
                .setShortLabel(folder.getName())
                .setLongLabel(folder.getAbsolutePath())
                .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(launchIntent)
                .build();
        ShortcutManagerCompat.requestPinShortcut(this, shortcut, null);
    }

    @Override
    public void onBackPressed() {
        FileAdapter activeAdapter = getActiveAdapter();
        if (activeAdapter != null && activeAdapter.isSelectionMode()) { exitSelectionMode(); return; }
        if (searchBar != null && searchBar.getVisibility() == View.VISIBLE) { toggleSearch(); return; }
        if (!backStack.isEmpty()) {
            BackEntry entry = backStack.pop();
            if (entry.query != null) showSearchResults(entry);
            else loadDirectory(entry.dir, entry.position, entry.offset);
            return;
        }
        // At the root, with nothing left to undo: require a second tap within the window to exit.
        long now = System.currentTimeMillis();
        if (now - lastBackPressAtMs < EXIT_CONFIRM_WINDOW_MS) {
            super.onBackPressed();
            return;
        }
        lastBackPressAtMs = now;
        toast(getString(R.string.press_back_again_to_exit));
    }

    // ─────────────────────── ADAPTER CALLBACKS ───────────────────────

    @Override
    public void onItemClick(FileItem item) {
        try {
            if (shouldBlockItemInteraction()) {
                return;
            }

            // Picker mode (ACTION_GET_CONTENT): return selected file to caller
            if (isPickerMode && !item.isDirectory()) {
                try {
                    File file = item.getFile();
                    Uri uri = androidx.core.content.FileProvider.getUriForFile(
                            this, getPackageName() + ".provider", file);
                    Intent result = new Intent();
                    result.setData(uri);
                    result.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    setResult(RESULT_OK, result);
                } catch (Exception ex) {
                    // Fallback to file URI
                    Intent result = new Intent();
                    result.setData(android.net.Uri.fromFile(item.getFile()));
                    setResult(RESULT_OK, result);
                }
                finish();
                return;
            }
            FileAdapter activeAdapter = getActiveAdapter();
            List<FileItem> activeItems = getActiveItems();
            if (activeAdapter != null && activeAdapter.isSelectionMode()) {
                item.setSelected(!item.isSelected());
                activeAdapter.notifyDataSetChanged();
                boolean hasSelected = false;
                for (FileItem fi : activeItems) {
                    if (fi.isSelected()) {
                        hasSelected = true;
                        break;
                    }
                }
                if (!hasSelected) exitSelectionMode();
                else updateSelectionActionsBar();
                return;
            }
            if (item.isDirectory()) {
                if (currentTab == TAB_RECENT) {
                    // Folder in Recents: touch in-place (no position change), switch to Storage
                    RecentManager.touch(this, item.getFile().getAbsolutePath());
                    exitSelectionMode();
                    selectTab(TAB_STORAGE);
                    loadDirectory(item.getFile());
                } else {
                    navigateTo(item.getFile());
                }
            } else {
                if (currentTab == TAB_RECENT) {
                    // Re-opening from Recents: update timestamp but keep position
                    RecentManager.touch(this, item.getFile().getAbsolutePath());
                } else {
                    // Opening from Storage: add to top (first access or promotes it)
                    RecentManager.add(this, item.getFile().getAbsolutePath());
                }
                openFile(item.getFile());
            }
        } catch (Exception e) { Log.e(TAG, "onItemClick", e); toast(getString(R.string.error_with_reason, e.getMessage())); }
    }

    @Override
    public void onItemLongClick(FileItem item) {
        try {
            if (shouldBlockItemInteraction()) {
                return;
            }
            FileAdapter activeAdapter = getActiveAdapter();
            if (activeAdapter != null && !activeAdapter.isSelectionMode()) activeAdapter.setSelectionMode(true);
            item.setSelected(true);
            if (activeAdapter != null) activeAdapter.notifyDataSetChanged();
            updateSelectionActionsBar();
        } catch (Exception e) { Log.e(TAG, "onItemLongClick", e); }
    }

    @Override
    public void onMoreClick(FileItem item, View anchor) {
        // Per-item overflow actions are disabled; use selection mode menu from top overflow.
    }

    // ─────────────────────── SELECTION ───────────────────────────────

    private void exitSelectionMode() {
        clearSelectionState(adapter, fileItems);
        clearSelectionState(recentListAdapter, recentFileItems);
        updateSelectionActionsBar();
    }

    private List<File> getSelectedFiles() {
        List<File> sel = new ArrayList<>();
        for (FileItem fi : getActiveItems()) if (fi.isSelected()) sel.add(fi.getFile());
        return sel;
    }

    private void updateSelectionActionsBar() {
        FileAdapter activeAdapter = getActiveAdapter();
        List<File> sel = getSelectedFiles();
        boolean selectionMode = activeAdapter != null && activeAdapter.isSelectionMode() && !sel.isEmpty();
        boolean isRecentTab = currentTab == TAB_RECENT;
        boolean hasSingleItem = sel.size() == 1;
        boolean hasSingleFile = hasSingleItem && sel.get(0).isFile();
        boolean showPlay = sel.size() > 1 && areAllPlayableFiles(sel);
        boolean allDirs = isAllDirectories(sel);

        if (selectionActionsBar != null) {
            selectionActionsBar.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        }
        if (selectionCountLabel != null) {
            if (selectionMode) {
                selectionCountLabel.setText(getString(R.string.selected_count, sel.size()));
                selectionCountLabel.setVisibility(View.VISIBLE);
            } else {
                selectionCountLabel.setVisibility(View.GONE);
            }
        }

        if (isRecentTab) {
            // RECENTES: Enviar | Abrir/Reproducir | Localizar | Mover | Copiar | Renombrar | Eliminar/Quitar | Fijar/Desfijar
            setVis(R.id.action_send,       selectionMode);
            setVis(R.id.action_open_with,  selectionMode && showPlay); // Reproducir: multi-playable only
            setVis(R.id.action_play,       selectionMode && hasSingleItem); // Localizar: single item only
            setVis(R.id.action_select_all, false);
            setVis(R.id.action_move,       selectionMode);
            setVis(R.id.action_copy,       selectionMode);
            setVis(R.id.action_delete,     selectionMode);
            setVis(R.id.action_rename,     selectionMode && hasSingleItem);
            setVis(R.id.action_info,       selectionMode); // Fijar/Desfijar

            if (actionSendLabel != null)     actionSendLabel.setText(R.string.send);
            if (actionSendIcon != null)      actionSendIcon.setImageResource(R.drawable.ic_action_send);

            if (actionOpenWithLabel != null) actionOpenWithLabel.setText(showPlay ? R.string.play : R.string.open);
            if (actionOpenWithIcon != null)  actionOpenWithIcon.setImageResource(showPlay ? R.drawable.ic_action_play : R.drawable.ic_action_open_with);

            if (actionPlayLabel != null)     actionPlayLabel.setText(R.string.locate);
            if (actionPlayIcon != null)      actionPlayIcon.setImageResource(R.drawable.ic_storage);

            if (actionDeleteLabel != null)   actionDeleteLabel.setText(R.string.delete);

            // Fijar/Desfijar: check pin state of all selected
            boolean allPinned = !sel.isEmpty() && isAllPinned(sel);
            if (actionInfoLabel != null)     actionInfoLabel.setText(allPinned ? R.string.unpin_from_recent : R.string.pin_to_recent);
            if (actionInfoIcon != null)      actionInfoIcon.setImageResource(R.drawable.ic_pin);

        } else {
            // STORAGE: existing behavior + pin for folder selections
            boolean showInfo   = true;
            boolean showRename = hasSingleItem;
            boolean showPinFolder = allDirs;

            setVis(R.id.action_send,       selectionMode);
            setVis(R.id.action_open_with,  selectionMode && hasSingleFile);
            setVis(R.id.action_play,       selectionMode && (showPlay || showPinFolder));
            setVis(R.id.action_select_all, false);
            setVis(R.id.action_move,       selectionMode);
            setVis(R.id.action_copy,       selectionMode);
            setVis(R.id.action_delete,     selectionMode);
            setVis(R.id.action_rename,     selectionMode && showRename);
            setVis(R.id.action_info,       selectionMode && showInfo);

            if (actionSendLabel != null)     actionSendLabel.setText(R.string.send);
            if (actionSendIcon != null)      actionSendIcon.setImageResource(R.drawable.ic_action_send);
            if (actionOpenWithLabel != null) actionOpenWithLabel.setText(R.string.open);
            if (actionOpenWithIcon != null)  actionOpenWithIcon.setImageResource(R.drawable.ic_action_open_with);

            if (showPinFolder) {
                boolean allPinned = isAllPinned(sel);
                if (actionPlayLabel != null) actionPlayLabel.setText(allPinned ? R.string.unpin_from_recent : R.string.pin_to_recent);
                if (actionPlayIcon != null)  actionPlayIcon.setImageResource(R.drawable.ic_pin);
            } else {
                if (actionPlayLabel != null) actionPlayLabel.setText(R.string.play);
                if (actionPlayIcon != null)  actionPlayIcon.setImageResource(R.drawable.ic_action_play);
            }

            if (actionInfoLabel != null)     actionInfoLabel.setText(R.string.info);
            if (actionInfoIcon != null)      actionInfoIcon.setImageResource(android.R.drawable.ic_menu_info_details);
            if (actionDeleteLabel != null)   actionDeleteLabel.setText(R.string.delete);
        }

        updateInlineSelectAllVisual();
    }

    private boolean isAllPinned(List<File> files) {
        for (File f : files) {
            if (!RecentManager.isPinned(this, f.getAbsolutePath())) return false;
        }
        return true;
    }

    private void handleDeleteAction() {
        if (currentTab == TAB_RECENT) {
            showDeleteOrRemoveMenu();
            return;
        }
        deleteSelectionToTrash();
    }

    private void showDeleteOrRemoveMenu() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete)
                .setItems(new String[]{
                        getString(R.string.remove_from_recent),
                        getString(R.string.delete)
                }, (d, which) -> {
                    if (which == 0) removeSelectedFromRecent();
                    else deleteSelectionToTrash();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void removeSelectedFromRecent() {
        List<File> sel = getSelectedFiles();
        if (sel.isEmpty()) {
            toast(getString(R.string.no_items_selected));
            return;
        }

        int removed = 0;
        for (File file : sel) {
            if (file == null) continue;
            String path = file.getAbsolutePath();
            if (path == null || path.trim().isEmpty()) continue;
            RecentManager.remove(this, path);
            msExcludeAdd(path);
            removed++;
        }

        if (removed == 1) {
            toast(getString(R.string.removed_from_recent));
        } else if (removed > 1) {
            toast(getString(R.string.removed_from_recent_count, removed));
        }

        loadRecentFiles();
        exitSelectionMode();
    }

    private void showInfoForSelection() {
        List<File> sel = getSelectedFiles();
        if (sel.isEmpty()) {
            toast(getString(R.string.no_items_selected));
            return;
        }
        if (sel.size() > 1) {
            showTotalSizeForSelection(sel);
            return;
        }
        showDetails(new FileItem(sel.get(0)));
    }

    private void setDefaultAppFromSelection() {
        List<File> sel = getSelectedFiles();
        if (sel.size() != 1 || !sel.get(0).isFile()) {
            toast(getString(R.string.select_single_file_for_default_app));
            return;
        }
        showSetDefaultAppDialog(sel.get(0), true);
    }

    private void markSelectionForMove() {
        List<File> sel = getSelectedFiles();
        if (sel.isEmpty()) {
            toast(getString(R.string.no_items_selected));
            return;
        }
        clipboardFiles.clear();
        clipboardFiles.addAll(sel);
        clipboardIsCopy = false;
        updatePasteBar();
        toast(getString(R.string.move_prepared, sel.size()));
        exitSelectionMode();
        if (currentTab == TAB_RECENT) selectTab(TAB_STORAGE);
    }

    private void copySelection() {
        List<File> sel = getSelectedFiles();
        if (sel.isEmpty()) {
            toast(getString(R.string.no_items_selected));
            return;
        }
        clipboardFiles.clear();
        clipboardFiles.addAll(sel);
        clipboardIsCopy = true;
        updatePasteBar();
        toast(getString(R.string.copied_count, sel.size()));
        exitSelectionMode();
        if (currentTab == TAB_RECENT) selectTab(TAB_STORAGE);
    }

    private void renameSelection() {
        List<File> sel = getSelectedFiles();
        if (sel.size() != 1) {
            toast(getString(R.string.select_single_for_rename));
            return;
        }
        showRenameDialog(sel.get(0), true);
    }

    private void deleteSelectionToTrash() {
        List<File> sel = getSelectedFiles();
        if (sel.isEmpty()) {
            toast(getString(R.string.no_items_selected));
            return;
        }
        // The trash is in the phone: a drive's items would be copied into it.
        if (isOnRemovableVolume(sel)) {
            showDeleteForeverWarningForSelection(sel);
            return;
        }

        showDeleteChoiceDialog(getString(R.string.confirm_delete_selected_message, sel.size()),
                () -> runDeleteSelectionWithProgress(sel, false),
                () -> showDeleteForeverWarningForSelection(sel));
    }

    /** Three stacked choices, each with an icon: cancel, move to trash (blue), delete permanently (red). */
    private void showDeleteChoiceDialog(String message, Runnable moveToTrash, Runnable deleteForever) {
        int blue = isDark ? 0xFF64B5F6 : 0xFF1565C0;
        int red = 0xFFD32F2F;
        showChoiceDialog(getString(R.string.confirm_delete_title), message,
                new int[]{R.drawable.ic_arrow_back, R.drawable.ic_trash, R.drawable.ic_close},
                new int[]{R.string.cancel, R.string.move_to_trash, R.string.delete_forever},
                new int[]{blue, blue, red},
                new Runnable[]{null, moveToTrash, deleteForever});
    }

    /** Vertical list of icon + label choices; a null action just closes the dialog. */
    private void showChoiceDialog(String title, String message, int[] icons, int[] labels,
                                  int[] colors, Runnable[] actions) {
        final AlertDialog[] holder = new AlertDialog[1];

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));

        TextView msg = new TextView(this);
        msg.setText(message);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        msg.setTextColor(isDark ? 0xFFDDDDDD : 0xFF333333);
        msg.setPadding(dp(8), 0, dp(8), dp(12));
        box.addView(msg);

        for (int i = 0; i < labels.length; i++) {
            final Runnable action = actions[i];
            TextView row = new TextView(this);
            row.setText(labels[i]);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            row.setTextColor(colors[i]);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(dp(48));
            row.setPadding(dp(8), 0, dp(8), 0);
            row.setCompoundDrawablePadding(dp(16));
            android.graphics.drawable.Drawable icon = getResources().getDrawable(icons[i], getTheme()).mutate();
            icon.setBounds(0, 0, dp(24), dp(24));
            icon.setTint(colors[i]);
            row.setCompoundDrawables(icon, null, null, null);
            row.setBackgroundResource(resolveSelectableBackground());
            row.setOnClickListener(v -> {
                holder[0].dismiss();
                if (action != null) action.run();
            });
            box.addView(row);
        }

        holder[0] = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .create();
        holder[0].show();
    }

    private void showDeleteForeverWarningForSelection(List<File> sel) {
        if (sel == null || sel.isEmpty()) return;
        new AlertDialog.Builder(this)
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setTitle(R.string.warning_title)
                .setMessage(getString(R.string.warning_delete_forever_selected_message, sel.size()))
                .setPositiveButton(R.string.delete_forever, (d, w) -> runDeleteSelectionWithProgress(sel, true))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void runDeleteSelectionWithProgress(List<File> sel, boolean deleteForever) {
        if (sel == null || sel.isEmpty()) return;

        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialogHolder holder = showProgressDialog(R.string.deleting_files, Math.max(1, sel.size()), cancelled);

        new Thread(() -> {
            int moved = 0;
            String firstError = null;
            int[] processedUnits = new int[]{0};

            int totalUnits = Math.max(1, countWorkUnits(sel));
            mainHandler.post(() -> updateProgressDialogTotal(holder, totalUnits));

            for (File f : sel) {
                if (cancelled.get()) break;
                boolean ok;
                if (deleteForever) {
                    ok = deleteWithProgress(f, cancelled, holder, processedUnits);
                } else {
                    ok = TrashManager.moveToTrash(this, f, cancelled, () -> addProgressUnits(1, holder, processedUnits));
                }
                if (ok) {
                    moved++;
                } else if (firstError == null) {
                    firstError = deleteForever ? getString(R.string.delete_failed) : TrashManager.getLastError();
                }
                if (cancelled.get()) break;
            }

            final int movedFinal = moved;
            final int processedFinal = processedUnits[0];
            final String errorFinal = firstError;
            mainHandler.post(() -> {
                dismissProgressDialog(holder);
                if (cancelled.get()) {
                    toast(getString(R.string.operation_cancelled));
                } else if (movedFinal == sel.size()) {
                    if (sel.size() == 1) {
                        toast(getString(deleteForever ? R.string.deleted_done : R.string.moved_to_trash_done));
                    } else {
                        toast(getString(deleteForever ? R.string.deleted_count : R.string.moved_to_trash_count, movedFinal));
                    }
                } else {
                    String reason = (errorFinal == null || errorFinal.trim().isEmpty())
                            ? getString(R.string.unknown_reason)
                            : errorFinal;
                    toast(getString(deleteForever ? R.string.deleted_partial_error : R.string.moved_partial_error, movedFinal, sel.size(), reason));
                }
                if (processedFinal > 0) {
                    exitSelectionMode();
                    if (currentTab == TAB_RECENT) {
                        loadRecentFiles();
                    } else {
                        loadDirectory(currentDir);
                    }
                }
            });
        }, "delete-selection").start();
    }

    private boolean deleteWithProgress(File file,
                                       AtomicBoolean cancelled,
                                       ProgressDialogHolder holder,
                                       int[] processedUnits) {
        if (file == null || !file.exists()) return false;
        if (cancelled.get()) return false;

        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (cancelled.get()) return false;
                    if (!deleteWithProgress(child, cancelled, holder, processedUnits)) {
                        return false;
                    }
                }
            }
            if (!file.delete()) return false;
            if ((children == null || children.length == 0)) {
                addProgressUnits(1, holder, processedUnits);
            }
            return true;
        }

        boolean ok = file.delete();
        if (ok) {
            addProgressUnits(1, holder, processedUnits);
        }
        return ok;
    }

    private void shareSelectedFiles() {
        List<File> sel = getSelectedFiles();
        if (sel.isEmpty()) {
            toast(getString(R.string.no_items_selected));
            return;
        }
        final List<File> items = new ArrayList<>();
        boolean hasFolder = false;
        for (File f : sel) {
            if (!f.exists()) continue;
            items.add(f);
            if (f.isDirectory()) hasFolder = true;
        }
        if (items.isEmpty()) {
            toast(getString(R.string.error_sharing_selection));
            return;
        }
        if (!hasFolder) {
            launchShare(items);
            return;
        }
        // Folders cannot travel through a share intent, so the selection is packed into one ZIP.
        showNameDialog(R.string.share_zip_name_title, R.string.send, defaultZipName(items), true, name -> {
            String zipName = name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name : name + ".zip";
            zipAndShare(items, zipName);
        });
    }

    private String defaultZipName(List<File> items) {
        if (items.size() == 1) return items.get(0).getName() + ".zip";
        File parent = items.get(0).getParentFile();
        for (File item : items) {
            if (parent == null || !parent.equals(item.getParentFile())) {
                parent = null;
                break;
            }
        }
        boolean named = parent != null && !parent.equals(Environment.getExternalStorageDirectory())
                && !parent.getName().isEmpty();
        return (named ? parent.getName() : getString(R.string.share_zip_default_name)) + ".zip";
    }

    private void zipAndShare(List<File> items, String zipName) {
        cleanupSharedZips();
        final File zipDir = new File(getSharedZipsDir(), String.valueOf(System.currentTimeMillis()));
        final File zip = new File(zipDir, zipName);
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialogHolder holder = showProgressDialog(R.string.compressing_folders, 1, cancelled);

        new Thread(() -> {
            String error = null;
            try {
                int totalUnits = Math.max(1, countWorkUnits(items));
                mainHandler.post(() -> updateProgressDialogTotal(holder, totalUnits));

                long needed = 0;
                for (File item : items) needed += FolderZipper.sizeOf(item);
                if (!zipDir.mkdirs() && !zipDir.isDirectory()) {
                    throw new IOException("Cannot create " + zipDir);
                }
                if (zipDir.getUsableSpace() < needed) {
                    error = getString(R.string.share_zip_no_space);
                } else {
                    int[] processedUnits = new int[]{0};
                    FolderZipper.zip(items, zip, cancelled, () -> addProgressUnits(1, holder, processedUnits));
                }
            } catch (Exception e) {
                Log.e(TAG, "zipAndShare", e);
                error = getString(R.string.share_zip_error);
            }

            final String errorFinal = error;
            mainHandler.post(() -> {
                dismissProgressDialog(holder);
                if (cancelled.get() || errorFinal != null) {
                    FileOperations.delete(zipDir);
                    toast(cancelled.get() ? getString(R.string.operation_cancelled) : errorFinal);
                    return;
                }
                if (isFinishing() || isDestroyed()) return;
                // Asked about in onResume, when the user comes back from the app it was sent to.
                sharedZipToReview = zip;
                sharedZipKeepDir = items.get(0).getParentFile();
                if (!launchShare(Collections.singletonList(zip))) {
                    sharedZipToReview = null;
                    FileOperations.delete(zipDir);
                }
            });
        }, "zip-share").start();
    }

    /** The app cannot know when the other app has finished reading the ZIP, so the user decides. */
    private void askWhatToDoWithSharedZip() {
        final File zip = sharedZipToReview;
        final File keepDir = sharedZipKeepDir != null ? sharedZipKeepDir
                : Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        sharedZipToReview = null;
        sharedZipKeepDir = null;
        if (zip == null || !zip.isFile()) return;

        new AlertDialog.Builder(this)
                .setTitle(zip.getName())
                .setMessage(getString(R.string.share_zip_after_message, folderLabel(keepDir)))
                .setPositiveButton(R.string.share_zip_keep, (d, w) -> keepSharedZip(zip, keepDir))
                .setNegativeButton(R.string.delete, (d, w) -> {
                    FileOperations.delete(zip.getParentFile());
                    toast(getString(R.string.share_zip_deleted));
                })
                .show();
    }

    private void keepSharedZip(File zip, File keepDir) {
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialogHolder holder = showProgressDialog(R.string.moving_files, 1, cancelled);

        new Thread(() -> {
            String error = null;
            try {
                moveSourceWithProgress(zip, keepDir, cancelled, holder, new int[]{0});
            } catch (Exception e) {
                Log.e(TAG, "keepSharedZip", e);
                error = e.getMessage() == null ? getString(R.string.unknown_reason) : e.getMessage();
            }

            final String errorFinal = error;
            mainHandler.post(() -> {
                dismissProgressDialog(holder);
                if (cancelled.get()) {
                    toast(getString(R.string.operation_cancelled));
                } else if (errorFinal != null) {
                    toast(getString(R.string.share_zip_keep_error, errorFinal));
                } else {
                    FileOperations.delete(zip.getParentFile());
                    toast(getString(R.string.share_zip_kept, folderLabel(keepDir)));
                    if (currentTab == TAB_STORAGE && keepDir.equals(currentDir)) {
                        exitSelectionMode();
                        loadDirectory(currentDir);
                    }
                }
            });
        }, "keep-zip").start();
    }

    private String folderLabel(File dir) {
        return dir.equals(Environment.getExternalStorageDirectory())
                ? getString(R.string.internal_storage) : dir.getName();
    }

    private File getSharedZipsDir() {
        File cache = getExternalCacheDir();
        return new File(cache != null ? cache : getCacheDir(), "shared_zips");
    }

    private void cleanupSharedZips() {
        try {
            long now = System.currentTimeMillis();
            FolderZipper.removeSharesOlderThan(getSharedZipsDir(), now - SHARED_ZIP_KEEP_MS);
            FolderZipper.removeSharesOlderThan(ZipActivity.incomingZipsDir(this), now - INCOMING_ZIP_KEEP_MS);
            FolderZipper.removeSharesOlderThan(ZipActivity.openedFilesDir(this), now - SHARED_ZIP_KEEP_MS);
        } catch (Exception e) {
            Log.w(TAG, "cleanupSharedZips", e);
        }
    }

    // ─────────────────────── ZIP: PREVIEW AND EXTRACT ────────────────

    private static boolean isZipName(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".zip");
    }

    private void openZipPreview(File zip, String displayName, boolean external) {
        cleanupSharedZips();
        Intent preview = new Intent(this, ZipActivity.class);
        preview.putExtra(ZipActivity.EXTRA_ZIP_PATH, zip.getAbsolutePath());
        preview.putExtra(ZipActivity.EXTRA_ZIP_NAME, displayName);
        preview.putExtra(ZipActivity.EXTRA_EXTERNAL, external);
        previewedExternalZip = external ? zip : null;
        startActivityForResult(preview, REQ_ZIP_PREVIEW);
    }

    private void handleZipPreviewResult(int resultCode, Intent data) {
        File external = previewedExternalZip;
        previewedExternalZip = null;
        String action = resultCode == RESULT_OK && data != null ? data.getStringExtra(ZipActivity.EXTRA_ACTION) : null;
        String path = data == null ? null : data.getStringExtra(ZipActivity.EXTRA_ZIP_PATH);
        if (action == null || path == null) {
            // Preview closed without choosing: a received ZIP has no further use.
            if (external != null) FileOperations.delete(external.getParentFile());
            return;
        }
        File zip = new File(path);
        // A ZIP found inside the previewed one was chosen instead: the received copy has no further use.
        if (external != null && !external.equals(zip)) FileOperations.delete(external.getParentFile());
        String name = data.getStringExtra(ZipActivity.EXTRA_ZIP_NAME);
        if (name == null) name = zip.getName();
        String folder = data.getStringExtra(ZipActivity.EXTRA_FOLDER);
        if (folder == null) folder = "";

        if (ZipActivity.ACTION_CHOOSE_DESTINATION.equals(action)) {
            discardPendingZip();
            pendingZip = zip;
            pendingZipName = name;
            pendingZipFolder = folder;
            selectTab(TAB_STORAGE);
            updatePasteBar();
            toast(getString(R.string.zip_choose_destination_hint));
            return;
        }
        File destDir = zip.getParentFile();
        if (destDir == null) return;
        extractZip(zip, name, folder, destDir, null);
    }

    /** The ZIP that waits in the bottom bar goes into a new folder in the folder on screen. */
    private void extractPendingZip() {
        if (pendingZip == null || currentDir == null) return;
        extractZip(pendingZip, pendingZipName, pendingZipFolder, currentDir, this::discardPendingZip);
    }

    /** The pending ZIP, with the folder of it that will be extracted when it is not all of it. */
    private String pendingZipTitle() {
        return pendingZipFolder.isEmpty() ? pendingZipName
                : pendingZipName + "  ›  " + pendingZipFolder.replace("/", "  ›  ");
    }

    private void discardPendingZip() {
        if (pendingZip != null) FileOperations.delete(pendingZip.getParentFile());
        pendingZip = null;
        pendingZipName = null;
        pendingZipFolder = "";
        updatePasteBar();
    }

    /**
     * Unpacks a folder of the ZIP ("" for all of it) into a new folder inside {@code destDir},
     * named after the folder of the ZIP, or after the ZIP when it is all of it.
     */
    private void extractZip(File zip, String zipName, String subfolder, File destDir, Runnable onSuccess) {
        final String folderName = ZipActivity.extractedFolderName(zipName, subfolder);
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialogHolder holder = showProgressDialog(R.string.zip_extracting, 1, cancelled);

        new Thread(() -> {
            int error = 0;
            List<File> created = null;
            try {
                List<ZipExtractor.Entry> entries = ZipExtractor.under(subfolder, ZipExtractor.list(zip));
                int files = 0;
                for (ZipExtractor.Entry entry : entries) {
                    if (!entry.directory) files++;
                }
                final int totalUnits = Math.max(1, files);
                mainHandler.post(() -> updateProgressDialogTotal(holder, totalUnits));

                if (destDir.getUsableSpace() < ZipExtractor.totalSize(entries)) {
                    error = R.string.zip_no_space;
                } else {
                    int[] processedUnits = new int[]{0};
                    created = ZipExtractor.extract(zip, subfolder, destDir, folderName, cancelled,
                            () -> addProgressUnits(1, holder, processedUnits));
                }
            } catch (ZipExtractor.EncryptedZipException e) {
                error = R.string.zip_encrypted;
            } catch (ZipExtractor.UnsafeZipException e) {
                error = R.string.zip_unsafe;
            } catch (Exception e) {
                Log.e(TAG, "extractZip", e);
                error = R.string.zip_extract_error;
            }

            final int errorFinal = error;
            final List<File> createdFinal = created;
            mainHandler.post(() -> {
                dismissProgressDialog(holder);
                if (errorFinal != 0) {
                    toast(getString(errorFinal));
                    return;
                }
                if (createdFinal == null) {
                    toast(getString(R.string.operation_cancelled));
                    return;
                }
                toast(getString(R.string.zip_extracted, createdFinal.get(0).getName()));
                if (onSuccess != null) onSuccess.run();
                if (currentTab == TAB_STORAGE && destDir.equals(currentDir)) {
                    exitSelectionMode();
                    loadDirectory(currentDir);
                }
            });
        }, "zip-extract").start();
    }

    /** A file another app asked to open: a ZIP is previewed, anything else is offered to be saved. */
    private void handleViewedUri(Uri uri, String intentType) {
        if (StorageVolumes.ROOT_MIME_TYPE.equals(intentType)) {
            openStorageRoot(uri);
            return;
        }
        File local = localFileOf(uri);
        if (local != null && (isZipName(local.getName()) || isUnnamedZip(local.getName(), uri))) {
            RecentManager.add(this, local.getAbsolutePath());
            File parent = local.getParentFile();
            // Posted: on a fresh start the first folder is loaded after this, and would replace it.
            mainHandler.post(() -> {
                selectTab(TAB_STORAGE);
                if (parent != null && parent.isDirectory()) loadDirectory(parent);
            });
            openZipPreview(local, local.getName(), false);
            return;
        }

        final String name = local != null ? local.getName() : resolveSharedDisplayName(uri);
        String type = intentType;
        if (type == null) {
            try {
                type = getContentResolver().getType(uri);
            } catch (Exception ignored) {
            }
        }
        final boolean declaredZip = isZipName(name)
                || "application/zip".equals(type) || "application/x-zip-compressed".equals(type);
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialogHolder holder = showProgressDialog(R.string.zip_opening, 1, cancelled);

        new Thread(() -> {
            final boolean zip = declaredZip || isUnnamedZip(name, uri);
            final File dir = new File(ZipActivity.incomingZipsDir(this), String.valueOf(System.currentTimeMillis()));
            final File target = new File(dir, zipNameFor(name));
            boolean failed = false;
            if (zip) {
                try {
                    if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("Cannot create " + dir);
                    copyUriToFile(uri, target, cancelled);
                } catch (Exception e) {
                    if (!cancelled.get()) Log.e(TAG, "handleViewedUri", e);
                    failed = true;
                }
            }

            final boolean failedFinal = failed;
            mainHandler.post(() -> {
                dismissProgressDialog(holder);
                if (isFinishing() || isDestroyed() || cancelled.get() || failedFinal) {
                    FileOperations.delete(dir);
                    if (failedFinal && !cancelled.get()) toast(getString(R.string.zip_open_error));
                    return;
                }
                if (zip) {
                    openZipPreview(target, target.getName(), true);
                } else {
                    incomingSharedItems.clear();
                    incomingSharedTexts.clear();
                    incomingSharedItems.add(new IncomingSharedItem(uri, name));
                    notifyIncomingSharedReady();
                }
            });
        }, "viewed-file").start();
    }

    /** The file behind a URI, when it is one this app can read directly. */
    private File localFileOf(Uri uri) {
        String path = null;
        if ("file".equals(uri.getScheme())) {
            path = uri.getPath();
        } else if ("content".equals(uri.getScheme())) {
            try (Cursor c = getContentResolver().query(
                    uri, new String[]{MediaStore.MediaColumns.DATA}, null, null, null)) {
                if (c != null && c.moveToFirst()) path = c.getString(0);
            } catch (Exception ignored) {
            }
        }
        if (path == null || path.trim().isEmpty()) return null;
        File file = new File(path);
        try {
            file = file.getCanonicalFile();
        } catch (IOException ignored) {
        }
        return file.isFile() && file.canRead() ? file : null;
    }

    /**
     * Some apps hand a ZIP over without a name or type that says so; its content tells. Files with
     * another extension are left alone: documents and APKs are ZIPs inside, but not to the user.
     */
    private boolean isUnnamedZip(String name, Uri uri) {
        boolean hasOwnExtension = name != null && name.matches(".*\\.[A-Za-z0-9]{1,5}") && !isGenericName(name);
        return !hasOwnExtension && startsLikeZip(uri);
    }

    /** ".bin" is the extension a generic file gets when it comes without one. */
    private static boolean isGenericName(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(".bin");
    }

    private static String zipNameFor(String name) {
        if (isZipName(name)) return name;
        String base = isGenericName(name) && name.length() > 4 ? name.substring(0, name.length() - 4) : name;
        return base + ".zip";
    }

    /** ZIP files begin with "PK". */
    private boolean startsLikeZip(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return false;
            byte[] head = new byte[4];
            int read = 0;
            while (read < head.length) {
                int n = in.read(head, read, head.length - read);
                if (n < 0) break;
                read += n;
            }
            return read == 4 && head[0] == 'P' && head[1] == 'K'
                    && ((head[2] == 3 && head[3] == 4) || (head[2] == 5 && head[3] == 6));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean launchShare(List<File> shareable) {
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            for (File f : shareable) {
                uris.add(FileProvider.getUriForFile(this, getPackageName() + ".provider", f));
            }
            if (uris.isEmpty()) {
                toast(getString(R.string.error_sharing_selection));
                return false;
            }

            Intent i;
            if (uris.size() == 1) {
                i = new Intent(Intent.ACTION_SEND);
                i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
                i.setType("*/*");
            } else {
                i = new Intent(Intent.ACTION_SEND_MULTIPLE);
                i.setType("*/*");
                i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            }
            if (!uris.isEmpty()) {
                ClipData clipData = new ClipData(
                        new ClipDescription("shared_items", new String[]{"*/*"}),
                        new ClipData.Item(uris.get(0))
                );
                for (int idx = 1; idx < uris.size(); idx++) {
                    clipData.addItem(new ClipData.Item(uris.get(idx)));
                }
                i.setClipData(clipData);
            }
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, getString(R.string.share_via)));
            return true;
        } catch (Exception e) {
            Log.e(TAG, "launchShare", e);
            toast(getString(R.string.error_sharing_selection));
            return false;
        }
    }

    private void playSelectedFiles() {
        List<File> sel = getSelectedFiles();
        if (sel.size() < 2 || !areAllPlayableFiles(sel)) {
            toast(getString(R.string.select_multiple_playable_files));
            return;
        }
        try {
            String preferredPkg = DefaultAppsManager.getPackageForExtension(this, getExtensionKey(sel.get(0)));
            String pkg = preferredPkg == null ? "" : preferredPkg.trim();

            File playlist = createOrReplaceTempPlaylist(sel, !shouldUsePlainPathsForPlaylist(pkg));
            Uri playlistUri = FileProvider.getUriForFile(this, getPackageName() + ".provider", playlist);
            ArrayList<Uri> playlistUris = new ArrayList<>();
            playlistUris.add(playlistUri);

            String[] playlistTypes = new String[]{
                    "audio/x-mpegurl",
                    "application/x-mpegURL",
                    "application/vnd.apple.mpegurl",
                    "audio/mpegurl"
            };

            for (String playlistType : playlistTypes) {
                if (tryStartPlayIntent(buildPlaylistViewIntent(playlistUri, playlistType), pkg, playlistUris)) return;
            }
            for (String playlistType : playlistTypes) {
                if (tryStartPlayIntent(buildPlaylistViewIntent(playlistUri, playlistType), "", playlistUris)) return;
            }

            // Fallback if the target player does not support M3U.
            ArrayList<Uri> uris = new ArrayList<>();
            boolean allAudio = true;
            boolean allVideo = true;

            for (File f : sel) {
                if (!f.isFile()) continue;
                uris.add(FileProvider.getUriForFile(this, getPackageName() + ".provider", f));
                String ext = getExtensionKey(f).toLowerCase();
                if (!isAudioExt(ext)) allAudio = false;
                if (!isVideoExt(ext)) allVideo = false;
            }

            if (uris.isEmpty()) {
                toast(getString(R.string.select_multiple_playable_files));
                return;
            }

            String type = allAudio ? "audio/*" : (allVideo ? "video/*" : "*/*");

            if (tryStartPlayIntent(buildPlaySendMultipleIntent(uris, type), pkg, uris)) return;
            if (tryStartPlayIntent(buildPlaySendMultipleIntent(uris, type), "", uris)) return;
            if (tryStartPlayIntent(buildPlayViewIntent(uris, type), pkg, uris)) return;
            if (tryStartPlayIntent(buildPlayViewIntent(uris, type), "", uris)) return;

            Intent singleFallback = new Intent(Intent.ACTION_VIEW);
            singleFallback.setDataAndType(uris.get(0), type);
            singleFallback.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (tryStartPlayIntent(singleFallback, pkg, uris)) return;
            if (tryStartPlayIntent(singleFallback, "", uris)) return;

            toast(getString(R.string.no_app_available));
        } catch (Exception e) {
            Log.e(TAG, "playSelectedFiles", e);
            toast(getString(R.string.error_with_reason, e.getMessage()));
        }
    }

    private File createOrReplaceTempPlaylist(List<File> files, boolean useFileScheme) throws IOException {
        File baseDir = new File(getExternalFilesDir(null), "temp_playlists");
        if (!baseDir.exists() && !baseDir.mkdirs()) {
            throw new IOException("Could not create temp playlist folder");
        }

        File[] existing = baseDir.listFiles();
        if (existing != null) {
            for (File f : existing) {
                if (f != null && f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".m3u")) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }

        File playlist = new File(baseDir, buildPlaylistFileName(files));
        if (playlist.exists() && !playlist.delete()) {
            throw new IOException("Could not replace previous playlist");
        }

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(playlist, false))) {
            writer.write("#EXTM3U");
            writer.newLine();
            for (File f : files) {
                if (f == null || !f.isFile()) continue;
                writer.write(useFileScheme ? Uri.fromFile(f).toString() : f.getAbsolutePath());
                writer.newLine();
            }
        }
        return playlist;
    }

    private String buildPlaylistFileName(List<File> files) {
        List<File> validFiles = new ArrayList<>();
        for (File f : files) {
            if (f != null && f.isFile()) validFiles.add(f);
        }

        String baseName = "playlist";
        if (!validFiles.isEmpty()) {
            String firstName = validFiles.get(0).getName();
            int dot = firstName.lastIndexOf('.');
            if (dot > 0) firstName = firstName.substring(0, dot);
            if (validFiles.size() > 1) {
                baseName = firstName + "_and_" + (validFiles.size() - 1) + "_more";
            } else {
                baseName = firstName;
            }
        }

        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        return sanitizeFilename(baseName) + "_" + timestamp + ".m3u";
    }

    /** For names the app generates: also capped at 80 characters. */
    private String sanitizeFilename(String input) {
        String cleaned = replaceIllegalFilenameChars(input);
        if (cleaned.length() > 80) cleaned = cleaned.substring(0, 80);
        return cleaned;
    }

    /** For names the user confirms: keeps the full length so long names keep their extension. */
    private String replaceIllegalFilenameChars(String input) {
        if (input == null) return "file";
        String cleaned = input.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return cleaned.isEmpty() ? "file" : cleaned;
    }

    private boolean shouldUsePlainPathsForPlaylist(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        String p = pkg.toLowerCase();
        return p.contains("ghisler") || p.contains("totalcmd") || p.contains("totalcommander");
    }

    private void cleanupTempPlaylist() {
        try {
            File baseDir = new File(getExternalFilesDir(null), "temp_playlists");
            File[] files = baseDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f != null && f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".m3u")) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }

            File[] leftovers = baseDir.listFiles();
            if (leftovers == null || leftovers.length == 0) {
                //noinspection ResultOfMethodCallIgnored
                baseDir.delete();
            }
        } catch (Exception ignored) {
        }
    }

    private Intent buildPlaylistViewIntent(Uri playlistUri, String type) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(playlistUri, type);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(new ClipData(
                new ClipDescription("playlist", new String[]{type}),
                new ClipData.Item(playlistUri)
        ));
        return i;
    }

    private Intent buildPlayViewIntent(ArrayList<Uri> uris, String type) {
        Intent viewIntent = new Intent(Intent.ACTION_VIEW);
        viewIntent.setDataAndType(uris.get(0), type);
        viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        viewIntent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);

        viewIntent.setClipData(buildMediaClipData(uris, type));
        return viewIntent;
    }

    private Intent buildPlaySendMultipleIntent(ArrayList<Uri> uris, String type) {
        Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE);
        i.setType(type);
        i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return i;
    }

    private ClipData buildMediaClipData(ArrayList<Uri> uris, String type) {
        ClipData clipData = new ClipData(
                new ClipDescription("selected-media", new String[]{type}),
                new ClipData.Item(uris.get(0))
        );
        for (int i = 1; i < uris.size(); i++) {
            clipData.addItem(new ClipData.Item(uris.get(i)));
        }
        return clipData;
    }

    private boolean tryStartPlayIntent(Intent intent, String pkg, ArrayList<Uri> uris) {
        try {
            if (pkg != null && !pkg.isEmpty()) {
                intent.setPackage(pkg);
            }
            grantUriReadPermissionForIntent(intent, uris);
            if (intent.resolveActivity(getPackageManager()) == null) {
                return false;
            }
            startActivity(intent);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void grantUriReadPermissionForIntent(Intent intent, ArrayList<Uri> uris) {
        if (uris == null || uris.isEmpty()) return;

        try {
            String explicitPkg = intent.getPackage();
            if (explicitPkg != null && !explicitPkg.isEmpty()) {
                for (Uri uri : uris) {
                    grantUriPermission(explicitPkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
                return;
            }

            PackageManager pm = getPackageManager();
            List<ResolveInfo> handlers = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (handlers == null || handlers.isEmpty()) {
                handlers = pm.queryIntentActivities(intent, 0);
            }

            if (handlers == null) return;
            for (ResolveInfo info : handlers) {
                if (info == null || info.activityInfo == null) continue;
                String packageName = info.activityInfo.packageName;
                if (packageName == null || packageName.isEmpty()) continue;
                for (Uri uri : uris) {
                    grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private boolean areAllPlayableFiles(List<File> files) {
        if (files == null || files.isEmpty()) return false;
        for (File f : files) {
            if (f == null || !f.isFile()) return false;
            String ext = getExtensionKey(f).toLowerCase();
            if (!isAudioExt(ext) && !isVideoExt(ext)) {
                return false;
            }
        }
        return true;
    }

    private boolean isAudioExt(String extWithDot) {
        return ".mp3".equals(extWithDot) || ".wav".equals(extWithDot) || ".flac".equals(extWithDot)
                || ".aac".equals(extWithDot) || ".ogg".equals(extWithDot) || ".m4a".equals(extWithDot);
    }

    private boolean isVideoExt(String extWithDot) {
        return ".mp4".equals(extWithDot) || ".avi".equals(extWithDot) || ".mov".equals(extWithDot)
                || ".mkv".equals(extWithDot) || ".3gp".equals(extWithDot) || ".webm".equals(extWithDot);
    }

    private void selectAllCurrentFiles() {
        FileAdapter activeAdapter = getActiveAdapter();
        List<FileItem> activeItems = getActiveItems();
        if (activeAdapter == null) return;
        activeAdapter.setSelectionMode(true);
        for (FileItem fi : activeItems) fi.setSelected(true);
        activeAdapter.notifyDataSetChanged();
        updateSelectionActionsBar();
    }

    private void toggleSelectAllInline() {
        if (currentTab != TAB_STORAGE) return;
        if (fileItems.isEmpty() || adapter == null) return;
        if (isAllCurrentSelected()) {
            exitSelectionMode();
        } else {
            selectAllCurrentFiles();
        }
    }

    private void selectAllRecentFiles() {
        if (recentFileItems.isEmpty() || recentListAdapter == null) return;
        boolean allSelected = isAllCurrentSelected() && recentListAdapter.isSelectionMode();
        if (allSelected) {
            exitSelectionMode();
        } else {
            recentListAdapter.setSelectionMode(true);
            for (FileItem fi : recentFileItems) fi.setSelected(true);
            recentListAdapter.notifyDataSetChanged();
            updateSelectionActionsBar();
        }
    }

    private void showSelectByDayDialog() {
        if (recentFileItems.isEmpty()) return;

        SimpleDateFormat sdf    = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
        SimpleDateFormat dayFmt = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        String todayStr = dayFmt.format(new Date());

        // Build ordered map: label -> list of FileItem
        Map<String, List<FileItem>> groups = new LinkedHashMap<>();
        for (FileItem fi : recentFileItems) {
            long ts = recentAccessByPath.getOrDefault(fi.getFile().getAbsolutePath(), fi.getFile().lastModified());
            String d = dayFmt.format(new Date(ts));
            String label = d.equals(todayStr) ? getString(R.string.today) : sdf.format(new Date(ts));
            if (!groups.containsKey(label)) groups.put(label, new ArrayList<>());
            groups.get(label).add(fi);
        }

        if (groups.isEmpty()) return;

        String[] labels = groups.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.select_day_title))
                .setItems(labels, (d, which) -> {
                    String chosen = labels[which];
                    List<FileItem> dayItems = groups.get(chosen);
                    if (dayItems == null || dayItems.isEmpty()) return;
                    recentListAdapter.setSelectionMode(true);
                    for (FileItem fi : recentFileItems) fi.setSelected(false);
                    for (FileItem fi : dayItems) fi.setSelected(true);
                    recentListAdapter.notifyDataSetChanged();
                    updateSelectionActionsBar();
                })
                .show();
    }

    private boolean isAllCurrentSelected() {
        List<FileItem> activeItems = getActiveItems();
        if (activeItems.isEmpty()) return false;
        for (FileItem fi : activeItems) {
            if (!fi.isSelected()) return false;
        }
        return true;
    }

    private void updateInlineSelectAllVisual() {
        FileAdapter activeAdapter = getActiveAdapter();
        boolean allSelected = isAllCurrentSelected() && activeAdapter != null && activeAdapter.isSelectionMode();

        if (btnSelectAllInline != null) {
            btnSelectAllInline.setImageResource(allSelected ? R.drawable.ic_action_select_all_checked : R.drawable.ic_action_select_all);
            btnSelectAllInline.setAlpha(1.0f);
            // setImageResource can clear filters on some devices; keep same tone as new-folder button.
            ImageButton newFolderButton = findViewById(R.id.btn_new_folder_inline);
            if (newFolderButton != null) {
                if (newFolderButton.getColorFilter() != null) {
                    btnSelectAllInline.setColorFilter(newFolderButton.getColorFilter());
                } else if (newFolderButton.getImageTintList() != null) {
                    btnSelectAllInline.setImageTintList(newFolderButton.getImageTintList());
                }
            }
        }

        if (btnSelectAllRecent != null) {
            btnSelectAllRecent.setImageResource(allSelected ? R.drawable.ic_action_select_all_checked : R.drawable.ic_action_select_all);
            btnSelectAllRecent.setAlpha(1.0f);
        }
    }

    private void handlePrimaryAction() {
        shareSelectedFiles();
    }

    private void handleOpenAction() {
        if (currentTab == TAB_RECENT) {
            List<File> sel = getSelectedFiles();
            if (sel.size() == 1) {
                File f = sel.get(0);
                if (f.isDirectory()) {
                    exitSelectionMode();
                    selectTab(TAB_STORAGE);
                    loadDirectory(f);
                } else {
                    openSelectedRecentFile();
                }
            } else {
                playSelectedFiles();
            }
            return;
        }
        setDefaultAppFromSelection();
    }

    private void handleSecondaryAction() {
        if (currentTab == TAB_RECENT) {
            locateSelectedRecentFile(); // action_play is now Localizar in Recentes
            return;
        }
        // Storage: play for playable files, or pin/unpin when all selected are folders
        List<File> sel = getSelectedFiles();
        if (isAllDirectories(sel)) {
            togglePinForStorageFolders(sel);
        } else {
            playSelectedFiles();
        }
    }

    private void openSelectedRecentFile() {
        List<File> sel = getSelectedFiles();
        if (sel.size() != 1 || !sel.get(0).isFile()) {
            toast(getString(R.string.select_single_file_for_open_with));
            return;
        }
        openFile(sel.get(0));
        exitSelectionMode();
    }

    private void locateSelectedRecentFile() {
        List<File> sel = getSelectedFiles();
        if (sel.size() != 1) {
            toast(getString(R.string.select_single_file_to_locate));
            return;
        }

        File target = sel.get(0);
        if (target.isDirectory()) {
            // Locate a pinned folder: navigate to its parent and highlight it
            File parent = target.getParentFile();
            if (parent == null || !parent.exists() || !parent.isDirectory()) {
                toast(getString(R.string.could_not_locate_file));
                return;
            }
            pendingLocateFilePath = target.getAbsolutePath();
            exitSelectionMode();
            selectTab(TAB_STORAGE);
            loadDirectory(parent);
        } else {
            File parent = target.getParentFile();
            if (parent == null || !parent.exists() || !parent.isDirectory()) {
                toast(getString(R.string.could_not_locate_file));
                return;
            }
            pendingLocateFilePath = target.getAbsolutePath();
            exitSelectionMode();
            selectTab(TAB_STORAGE);
            loadDirectory(parent);
        }
    }

    private void togglePinForSelectedRecent() {
        List<File> sel = getSelectedFiles();
        if (sel.isEmpty()) return;

        boolean allPinned = isAllPinned(sel);
        if (allPinned) {
            for (File file : sel) RecentManager.unpin(this, file.getAbsolutePath());
            toast(getString(R.string.unpinned_from_recent));
        } else {
            for (File file : sel) RecentManager.pin(this, file.getAbsolutePath());
            toast(getString(R.string.pinned_to_recent));
        }
        loadRecentFiles();
        exitSelectionMode();
    }

    private void togglePinForStorageFolders(List<File> folders) {
        if (folders.isEmpty()) return;
        boolean allPinned = isAllPinned(folders);
        for (File folder : folders) {
            String path = folder.getAbsolutePath();
            if (allPinned) {
                RecentManager.unpin(this, path);
            } else {
                // Add to recents so the folder appears in the list, then pin it
                RecentManager.add(this, path);
                RecentManager.pin(this, path);
            }
        }
        toast(getString(allPinned ? R.string.unpinned_from_recent : R.string.pinned_to_recent));
        exitSelectionMode();
    }

    private void applyPendingLocateSelection() {
        if (pendingLocateFilePath == null || pendingLocateFilePath.trim().isEmpty()) return;
        if (currentTab != TAB_STORAGE) return;

        int targetIndex = -1;
        for (int i = 0; i < fileItems.size(); i++) {
            FileItem item = fileItems.get(i);
            if (item != null && item.getFile() != null
                    && pendingLocateFilePath.equals(item.getFile().getAbsolutePath())) {
                targetIndex = i;
                item.setSelected(true);
                break;
            }
        }

        if (targetIndex >= 0) {
            if (adapter != null) {
                adapter.setSelectionMode(true);
            }
            if (recycler != null) {
                recycler.scrollToPosition(targetIndex);
            }
            updateSelectionActionsBar();
        } else {
            toast(getString(R.string.could_not_locate_file));
        }

        pendingLocateFilePath = null;
    }

    private void syncRecentItemsWithFiles(List<File> files) {
        recentFileItems.clear();
        for (File file : files) {
            recentFileItems.add(new FileItem(file));
        }
    }

    private List<FileItem> getActiveItems() {
        return currentTab == TAB_RECENT ? recentFileItems : fileItems;
    }

    private FileAdapter getActiveAdapter() {
        return currentTab == TAB_RECENT ? recentListAdapter : adapter;
    }

    private void clearSelectionState(FileAdapter targetAdapter, List<FileItem> items) {
        if (targetAdapter == null) return;
        targetAdapter.setSelectionMode(false);
        for (FileItem fi : items) {
            fi.setSelected(false);
        }
        targetAdapter.notifyDataSetChanged();
    }

    // ─────────────────────── MENUS ───────────────────────────────────

    private void showFileMenu(FileItem item, View anchor) {
        PopupMenu p = new PopupMenu(this, anchor);
        if (item.isDirectory()) {
            p.getMenu().add(0, 1, 0, getString(R.string.open));
            p.getMenu().add(0, 3, 0, getString(R.string.move));
            p.getMenu().add(0, 2, 0, getString(R.string.copy));
            p.getMenu().add(0, 5, 0, getString(R.string.rename));
            p.getMenu().add(0, 6, 0, getString(R.string.delete));
            p.getMenu().add(0, 9, 0, getString(R.string.add_shortcut_to_desktop));
        } else {
            p.getMenu().add(0, 7, 0, getString(R.string.send));
            p.getMenu().add(0, 8, 0, getString(R.string.set_default_app));
            p.getMenu().add(0, 3, 0, getString(R.string.move));
            p.getMenu().add(0, 2, 0, getString(R.string.copy));
            p.getMenu().add(0, 5, 0, getString(R.string.rename));
            p.getMenu().add(0, 6, 0, getString(R.string.delete));
        }

        p.setOnMenuItemClickListener(mi -> {
            try {
                switch (mi.getItemId()) {
                    case 1:
                        if (item.isDirectory()) navigateTo(item.getFile());
                        else openFile(item.getFile());
                        break;
                    case 2:
                        clipboardFiles.clear();
                        clipboardFiles.add(item.getFile());
                        clipboardIsCopy = true;
                        updatePasteBar();
                        toast(getString(R.string.copied_simple));
                        break;
                    case 3:
                        clipboardFiles.clear();
                        clipboardFiles.add(item.getFile());
                        clipboardIsCopy = false;
                        updatePasteBar();
                        toast(getString(R.string.move_prepared, 1));
                        break;
                    case 5:
                        showRenameDialog(item.getFile(), false);
                        break;
                    case 6:
                        moveToTrash(item.getFile());
                        break;
                    case 7:
                        shareFile(item.getFile());
                        break;
                    case 8:
                        showSetDefaultAppDialog(item.getFile(), true);
                        break;
                    case 9:
                        createFolderShortcut(item.getFile());
                        break;
                }
            } catch (Exception e) { Log.e(TAG, "fileMenu", e); toast(getString(R.string.error_with_reason, e.getMessage())); }
            return true;
        });
        p.show();
    }

    private void showSelectionMenu(View anchor) {
        List<File> sel = getSelectedFiles();
        if (sel.isEmpty()) {
            toast(getString(R.string.no_items_selected));
            return;
        }

        boolean single = sel.size() == 1;
        boolean singleFile = single && sel.get(0).isFile();
        boolean multiPlayable = sel.size() > 1 && areAllPlayableFiles(sel);

        PopupMenu p = new PopupMenu(this, anchor);
        p.getMenu().add(0, 1, 0, getString(R.string.send));
        if (singleFile) p.getMenu().add(0, 2, 0, getString(R.string.set_default_app));
        if (multiPlayable) p.getMenu().add(0, 7, 0, getString(R.string.play));
        p.getMenu().add(0, 3, 0, getString(R.string.move));
        p.getMenu().add(0, 4, 0, getString(R.string.copy));
        if (single) p.getMenu().add(0, 5, 0, getString(R.string.rename));
        p.getMenu().add(0, 8, 0, getString(R.string.select_all));
        p.getMenu().add(0, 6, 0, getString(R.string.delete));

        p.setOnMenuItemClickListener(mi -> {
            try {
                switch (mi.getItemId()) {
                    case 1:
                        shareSelectedFiles();
                        break;
                    case 2:
                        if (singleFile) showSetDefaultAppDialog(sel.get(0), true);
                        break;
                    case 7:
                        playSelectedFiles();
                        break;
                    case 3:
                        markSelectionForMove();
                        break;
                    case 4:
                        copySelection();
                        break;
                    case 5:
                        renameSelection();
                        break;
                    case 8:
                        selectAllCurrentFiles();
                        break;
                    case 6:
                        deleteSelectionToTrash();
                        break;
                }
            } catch (Exception e) { Log.e(TAG, "selMenu", e); }
            return true;
        });
        p.show();
    }

    private void showSortMenu(View anchor) {
        PopupMenu p = new PopupMenu(this, anchor);
        String[] labels = {getString(R.string.name), getString(R.string.date), getString(R.string.size)};
        for (int i = 0; i < labels.length; i++)
            p.getMenu().add(0, i, i, (sortMode == i ? "✓ " : "") + labels[i]);
        p.setOnMenuItemClickListener(mi -> {
            sortMode = mi.getItemId();
            if (adapter != null) {
                adapter.setFastScrollLabelMode(sortMode == SORT_DATE ? FileAdapter.LABEL_DATE
                        : sortMode == SORT_SIZE ? FileAdapter.LABEL_SIZE : FileAdapter.LABEL_INITIAL);
            }
            // A new order puts other rows in the same place, so the list starts from the top.
            if (currentDir != null) loadDirectory(currentDir, RecyclerView.NO_POSITION, 0);
            return true;
        });
        p.show();
    }

    private void showOverflowMenu(View anchor) {
        PopupMenu p = new PopupMenu(this, anchor);
        p.getMenu().add(0, 1, 0, getString(R.string.select_all));
        p.getMenu().add(0, 2, 0, getString(R.string.settings));
        p.setOnMenuItemClickListener(mi -> {
            if (mi.getItemId() == 1 && adapter != null) {
                selectAllCurrentFiles();
            } else if (mi.getItemId() == 2) {
                startActivity(new Intent(this, SettingsActivity.class));
            }
            return true;
        });
        p.show();
    }

    // ─────────────────────── PASTE ───────────────────────────────────

    private void updatePasteBar() {
        if (pasteBar == null) return;
        TextView pasteBtn = findViewById(R.id.btn_paste);
        if (!clipboardFiles.isEmpty()) {
            pasteBar.setVisibility(View.VISIBLE);
            if (pasteBtn != null) {
                pasteBtn.setText(clipboardIsCopy ? R.string.paste : R.string.move);
            }
            if (pasteLabel != null) {
                if (clipboardFiles.size() == 1) {
                    pasteLabel.setText((clipboardIsCopy ? getString(R.string.copy) + ": " : getString(R.string.move) + ": ") + clipboardFiles.get(0).getName());
                } else {
                    pasteLabel.setText((clipboardIsCopy ? getString(R.string.copy) + ": " : getString(R.string.move) + ": ") + getString(R.string.items_count, clipboardFiles.size()));
                }
            }
        } else if (!incomingSharedItems.isEmpty()) {
            pasteBar.setVisibility(View.VISIBLE);
            if (pasteBtn != null) {
                pasteBtn.setText(R.string.save_here);
            }
            if (pasteLabel != null) {
                if (incomingSharedItems.size() == 1) {
                    pasteLabel.setText(getString(R.string.shared_file_ready, incomingSharedItems.get(0).displayName));
                } else {
                    pasteLabel.setText(getString(R.string.shared_files_ready, incomingSharedItems.size()));
                }
            }
        } else if (!incomingSharedTexts.isEmpty()) {
            pasteBar.setVisibility(View.VISIBLE);
            if (pasteBtn != null) {
                pasteBtn.setText(R.string.save_here);
            }
            if (pasteLabel != null) {
                if (incomingSharedTexts.size() == 1) {
                    pasteLabel.setText(getString(R.string.shared_text_ready, incomingSharedTexts.get(0).displayName));
                } else {
                    pasteLabel.setText(getString(R.string.shared_texts_ready, incomingSharedTexts.size()));
                }
            }
        } else if (pendingZip != null) {
            pasteBar.setVisibility(View.VISIBLE);
            if (pasteBtn != null) pasteBtn.setText(R.string.zip_extract);
            if (pasteLabel != null) pasteLabel.setText(getString(R.string.zip_pending_label, pendingZipTitle()));
        } else {
            pasteBar.setVisibility(View.GONE);
            if (pasteBtn != null) {
                pasteBtn.setText(R.string.paste);
            }
        }
    }

    private void pasteClipboard() {
        if (!incomingSharedItems.isEmpty()) {
            importSharedItemsToCurrentDirectory();
            return;
        }
        if (!incomingSharedTexts.isEmpty()) {
            importSharedTextsToCurrentDirectory();
            return;
        }
        if (clipboardFiles.isEmpty() && pendingZip != null) {
            extractPendingZip();
            return;
        }

        if (clipboardFiles.isEmpty() || currentDir == null) {
            toast(getString(R.string.clipboard_empty));
            return;
        }

        // Guard: prevent copying/moving a folder into itself or one of its subdirectories
        String dstPath = currentDir.getAbsolutePath();
        for (File src : clipboardFiles) {
            if (src.isDirectory()) {
                String srcPath = src.getAbsolutePath();
                if (dstPath.equals(srcPath) || dstPath.startsWith(srcPath + java.io.File.separator)) {
                    toast(getString(R.string.cannot_paste_into_self));
                    return;
                }
            }
        }

        final List<File> sources = new ArrayList<>(clipboardFiles);
        final boolean isCopy = clipboardIsCopy;

        // Single file: let user confirm / edit the destination name before pasting
        if (sources.size() == 1 && sources.get(0).isFile()) {
            String currentName = sources.get(0).getName();
            showRenameBeforeSaveDialog(currentName, newName ->
                    startClipboardPaste(sources, isCopy, newName));
            return;
        }
        startClipboardPaste(sources, isCopy, null);
    }

    private void startClipboardPaste(List<File> sources, boolean isCopy, String singleFileOverrideName) {
        // Paste is single-use, but only once it really starts: cancelling the name dialog keeps the clipboard.
        if (clipboardFiles.isEmpty()) return;
        clipboardFiles.clear();
        updatePasteBar();
        doClipboardPaste(sources, isCopy, singleFileOverrideName);
    }

    private void doClipboardPaste(List<File> sources, boolean isCopy, String singleFileOverrideName) {
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialogHolder holder = showProgressDialog(
                isCopy ? R.string.copying_files : R.string.moving_files,
                Math.max(1, sources.size()),
                cancelled
        );

        new Thread(() -> {
            int ok = 0;
            String firstError = null;
            int[] processedUnits = new int[]{0};

            int totalUnits = Math.max(1, countWorkUnits(sources));
            mainHandler.post(() -> updateProgressDialogTotal(holder, totalUnits));

            for (File source : sources) {
                if (cancelled.get()) break;
                try {
                    if (singleFileOverrideName != null && sources.size() == 1 && source.isFile()) {
                        File dest = buildUniqueDestination(currentDir, singleFileOverrideName);
                        if (isCopy) {
                            copyToNewDestination(source, dest, cancelled, holder, processedUnits);
                        } else {
                            String sourcePath = source.getAbsolutePath();
                            if (!source.renameTo(dest)) {
                                copyToNewDestination(source, dest, cancelled, holder, processedUnits);
                                if (!FileOperations.delete(source)) {
                                    throw new Exception("Unable to delete source after move: " + source.getName());
                                }
                            } else {
                                addProgressUnits(1, holder, processedUnits);
                            }
                            RecentManager.remove(MainActivity.this, sourcePath);
                        }
                    } else {
                        if (isCopy) {
                            copySourceWithProgress(source, currentDir, cancelled, holder, processedUnits);
                        } else {
                            moveSourceWithProgress(source, currentDir, cancelled, holder, processedUnits);
                        }
                    }
                    ok++;
                } catch (Exception e) {
                    if (firstError == null) firstError = e.getMessage();
                }
            }

            int copiedCount = ok;
            String error = firstError;
            mainHandler.post(() -> {
                dismissProgressDialog(holder);
                if (cancelled.get()) {
                    toast(getString(R.string.operation_cancelled));
                } else {
                    if (copiedCount > 0) {
                        toast(getString(isCopy ? R.string.copied_result : R.string.moved_result, copiedCount));
                    }
                    if (error != null) {
                        toast(getString(R.string.paste_partial_error, error));
                    }
                }
                if (copiedCount > 0) {
                    loadDirectory(currentDir);
                }
            });
        }).start();
    }

    // ─────────────────────── ACTION_VIEW / ACTION_GET_CONTENT ────────

    /** True when the app was launched by another app to pick a file (ACTION_GET_CONTENT). */
    private boolean isPickerMode = false;

    /**
     * Called on onCreate and onResume. Handles:
     *  - ACTION_VIEW: a ZIP is previewed; any other file is offered to be saved.
     *  - ACTION_GET_CONTENT: enter picker mode so tapping a file returns it to the caller.
     */
    private void handleIncomingViewIntent() {
        try {
            Intent intent = getIntent();
            if (intent == null) return;
            String action = intent.getAction();

            if (Intent.ACTION_GET_CONTENT.equals(action)) {
                if (!isPickerMode) {
                    isPickerMode = true;
                    applyPickerModeUi();
                }
                return;
            }

            if (Intent.ACTION_VIEW.equals(action)) {
                Uri data = intent.getData();
                String type = intent.getType();
                // Consumed first: onResume calls this again and must not handle the file twice.
                setIntent(new Intent(this, MainActivity.class));
                if (data != null) handleViewedUri(data, type);
            }
        } catch (Exception e) { Log.e(TAG, "handleIncomingViewIntent", e); }
    }

    private void handleShortcutStartPath(Intent intent) {
        if (intent == null) return;
        String startPath = intent.getStringExtra("EXTRA_START_PATH");
        if (startPath == null || startPath.isEmpty()) return;
        File requested = new File(startPath);
        try {
            // /sdcard/... and /storage/emulated/0/... are the same folder; browse it under one path.
            requested = requested.getCanonicalFile();
        } catch (IOException ignored) {
        }
        final File dir = requested;
        if (dir.exists() && dir.isDirectory()) {
            mainHandler.post(() -> {
                selectTab(TAB_STORAGE);
                loadDirectory(dir);
            });
        }
    }

    /** Adjusts the UI for picker mode (ACTION_GET_CONTENT). */
    private void applyPickerModeUi() {
        try {
            // Show storage tab, hide recent tab, show title hint
            selectTab(TAB_STORAGE);
            if (tabRecent != null) tabRecent.setVisibility(View.GONE);
            if (pageTitle != null) pageTitle.setText(R.string.select_file);
        } catch (Exception e) { Log.e(TAG, "applyPickerModeUi", e); }
    }

    private void handleIncomingShareIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action) && !Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            return;
        }

        List<Uri> uris = extractSharedUris(intent);
        List<String> textPayloads = extractSharedTextPayloads(intent);

        incomingSharedItems.clear();
        incomingSharedTexts.clear();
        pendingSharedTextPayloads.clear();
        pendingSharedTextConfig = false;

        if (!uris.isEmpty()) {
            for (Uri uri : uris) {
                if (uri == null) continue;
                incomingSharedItems.add(new IncomingSharedItem(uri, resolveSharedDisplayName(uri)));
            }
        }

        if (incomingSharedItems.isEmpty() && !textPayloads.isEmpty()) {
            pendingSharedTextPayloads.addAll(textPayloads);
            pendingSharedTextConfig = true;
            for (int i = 0; i < textPayloads.size(); i++) {
                String text = textPayloads.get(i);
                if (text == null || text.trim().isEmpty()) continue;
                String name = buildSharedTextFilename(i + 1);
                incomingSharedTexts.add(new IncomingSharedText(text, name));
            }
        }

        if (incomingSharedItems.isEmpty() && incomingSharedTexts.isEmpty()) {
            return;
        }

        notifyIncomingSharedReady();
    }

    private void notifyIncomingSharedReady() {
        updatePasteBar();
        selectTab(TAB_STORAGE);
        int totalReceived = incomingSharedItems.size() + incomingSharedTexts.size();
        toast(getString(R.string.shared_files_received, totalReceived));
    }

    private List<String> extractSharedTextPayloads(Intent intent) {
        List<String> out = new ArrayList<>();
        if (intent == null) return out;

        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null && !text.trim().isEmpty()) out.add(text);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<CharSequence> textList = intent.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT);
            if (textList != null) {
                for (CharSequence cs : textList) {
                    if (cs != null) {
                        String text = cs.toString();
                        if (!text.trim().isEmpty()) out.add(text);
                    }
                }
            }
        }

        ClipData clipData = intent.getClipData();
        if (clipData != null) {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                CharSequence cs = clipData.getItemAt(i).getText();
                if (cs != null) {
                    String text = cs.toString();
                    if (!text.trim().isEmpty()) out.add(text);
                }
            }
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String text : out) {
            if (text == null) continue;
            String trimmed = text.trim();
            if (trimmed.isEmpty()) continue;
            unique.add(trimmed);
        }
        return new ArrayList<>(unique);
    }

    private void showRenameBeforeSaveDialog(String currentName, java.util.function.Consumer<String> onConfirmed) {
        showNameDialog(R.string.rename_before_save_title, R.string.save_here, currentName, true, onConfirmed);
    }

    /**
     * Asks for a file name in two fields, name and extension, and hands back the two joined.
     * With splitExtension false (a folder) there is only the name field.
     */
    private void showNameDialog(int titleRes, int confirmRes, String currentName, boolean splitExtension,
                                java.util.function.Consumer<String> onConfirmed) {
        int dot = currentName.lastIndexOf('.');
        boolean hasExt = splitExtension && dot > 0 && dot < currentName.length() - 1;
        String baseName = hasExt ? currentName.substring(0, dot) : currentName;
        String extension = hasExt ? currentName.substring(dot + 1) : "";

        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), dp(8), dp(20), dp(4));

        TextView nameLabel = new TextView(this);
        nameLabel.setText(R.string.shared_text_name_label);
        fields.addView(nameLabel);

        EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setText(baseName);

        fields.addView(nameInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        EditText extInput = null;
        if (splitExtension) {
            TextView extLabel = new TextView(this);
            extLabel.setText(R.string.shared_text_type_label);
            extLabel.setPadding(0, dp(10), 0, 0);
            fields.addView(extLabel);

            extInput = new EditText(this);
            extInput.setSingleLine(true);
            extInput.setText(extension);
            fields.addView(extInput, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        final EditText extField = extInput;

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(titleRes)
                .setView(fields)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(confirmRes, null)
                .create();

        dialog.setOnShowListener(d -> {
            nameInput.requestFocus();
            nameInput.selectAll();
            nameInput.postDelayed(() -> {
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(nameInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }, 100);

            Button btn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btn.setOnClickListener(v -> {
                String typedName = nameInput.getText() == null ? "" : nameInput.getText().toString().trim();
                if (typedName.isEmpty()) {
                    toast(getString(R.string.shared_text_invalid_name));
                    return;
                }
                String name = replaceIllegalFilenameChars(typedName);
                if (extField != null && extField.getText() != null) {
                    String typedExt = extField.getText().toString().trim();
                    while (typedExt.startsWith(".")) typedExt = typedExt.substring(1);
                    if (!typedExt.isEmpty()) name += "." + replaceIllegalFilenameChars(typedExt);
                }
                dialog.dismiss();
                onConfirmed.accept(name);
            });
        });
        dialog.show();
    }

    private void showSharedTextSaveDialog(List<String> textPayloads, Runnable onConfigured) {
        if (textPayloads == null || textPayloads.isEmpty()) return;

        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(4));

        TextView nameLabel = new TextView(this);
        nameLabel.setText(getString(R.string.shared_text_name_label));
        root.addView(nameLabel);

        EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setHint(getString(R.string.shared_text_name_hint));
        nameInput.setText("shared_text_" + ts);
        root.addView(nameInput);

        TextView typeLabel = new TextView(this);
        typeLabel.setText(getString(R.string.shared_text_type_label));
        typeLabel.setPadding(0, dp(10), 0, 0);
        root.addView(typeLabel);

        EditText typeInput = new EditText(this);
        typeInput.setSingleLine(true);
        typeInput.setHint(getString(R.string.shared_text_type_hint));
        typeInput.setText("txt");
        root.addView(typeInput);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.shared_text_save_options_title)
                .setView(root)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save_here, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button saveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            saveBtn.setOnClickListener(v -> {
                String baseName = sanitizeFilename(nameInput.getText() == null ? "" : nameInput.getText().toString());
                if (baseName.trim().isEmpty()) {
                    toast(getString(R.string.shared_text_invalid_name));
                    return;
                }

                String ext = sanitizeSharedTextExtension(typeInput.getText() == null ? "" : typeInput.getText().toString());
                if (ext.isEmpty()) {
                    toast(getString(R.string.shared_text_invalid_type));
                    return;
                }

                incomingSharedTexts.clear();
                for (int i = 0; i < textPayloads.size(); i++) {
                    String text = textPayloads.get(i);
                    if (text == null || text.trim().isEmpty()) continue;
                    String suffix = textPayloads.size() > 1 ? "_" + (i + 1) : "";
                    String name = sanitizeFilename(baseName + suffix) + "." + ext;
                    incomingSharedTexts.add(new IncomingSharedText(text, name));
                }

                dialog.dismiss();
                if (!incomingSharedTexts.isEmpty()) {
                    pendingSharedTextConfig = false;
                    if (onConfigured != null) {
                        onConfigured.run();
                    } else {
                        notifyIncomingSharedReady();
                    }
                }
            });
        });

        dialog.show();
    }

    private String sanitizeSharedTextExtension(String raw) {
        if (raw == null) return "";
        String ext = raw.trim().toLowerCase(Locale.US);
        if (ext.startsWith(".")) ext = ext.substring(1);
        ext = ext.replaceAll("[^a-z0-9]", "");
        if (ext.length() > 10) ext = ext.substring(0, 10);
        return ext;
    }

    private String buildSharedTextFilename(int index) {
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        if (index <= 1) {
            return "shared_text_" + ts + ".txt";
        }
        return "shared_text_" + ts + "_" + index + ".txt";
    }

    private List<Uri> extractSharedUris(Intent intent) {
        List<Uri> uris = new ArrayList<>();
        if (intent == null) return uris;

        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri single = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            addUriIfValid(uris, single);

            // Some providers attach the stream in clipData instead of EXTRA_STREAM.
            ClipData clipData = intent.getClipData();
            if (clipData != null && clipData.getItemCount() > 0) {
                addUriIfValid(uris, clipData.getItemAt(0).getUri());
            }

            // Fallback for apps that populate data URI.
            addUriIfValid(uris, intent.getData());

            // Some apps only send text containing a local path/content URI.
            addUrisFromExtraText(uris, intent.getStringExtra(Intent.EXTRA_TEXT));
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> many = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (many != null) {
                for (Uri uri : many) addUriIfValid(uris, uri);
            }

            ClipData clipData = intent.getClipData();
            if (clipData != null) {
                for (int i = 0; i < clipData.getItemCount(); i++) {
                    addUriIfValid(uris, clipData.getItemAt(i).getUri());
                }
            }

            ArrayList<CharSequence> textList = intent.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT);
            if (textList != null) {
                for (CharSequence cs : textList) {
                    if (cs != null) {
                        addUrisFromExtraText(uris, cs.toString());
                    }
                }
            }
        }
        return uris;
    }

    private void addUrisFromExtraText(List<Uri> uris, String text) {
        if (uris == null || text == null) return;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return;

        String[] parts = trimmed.split("\\s+");
        for (String part : parts) {
            if (part == null) continue;
            String token = part.trim();
            if (token.isEmpty()) continue;

            if (token.startsWith("content://") || token.startsWith("file://")) {
                addUriIfValid(uris, Uri.parse(token));
                continue;
            }

            // Absolute filesystem path fallback.
            if (token.startsWith("/") || token.matches("^[A-Za-z]:[/\\\\].*")) {
                File f = new File(token);
                if (f.exists() && f.isFile()) {
                    addUriIfValid(uris, Uri.fromFile(f));
                }
            }
        }
    }

    private void addUriIfValid(List<Uri> uris, Uri candidate) {
        if (candidate == null || uris == null) return;
        String value = candidate.toString();
        if (value == null || value.trim().isEmpty()) return;

        for (Uri existing : uris) {
            if (existing != null && value.equals(existing.toString())) {
                return;
            }
        }
        uris.add(candidate);
    }

    private String resolveSharedDisplayName(Uri uri) {
        String fallback = uri.getLastPathSegment();
        if (fallback == null || fallback.trim().isEmpty()) {
            fallback = "shared_file";
        }

        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.trim().isEmpty()) {
                        return normalizeSharedFilename(uri, sanitizeFilename(name));
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return normalizeSharedFilename(uri, sanitizeFilename(fallback));
    }

    private String normalizeSharedFilename(Uri uri, String candidateName) {
        String safeName = sanitizeFilename(candidateName);
        String mime = null;
        try {
            mime = getContentResolver().getType(uri);
        } catch (Exception ignored) {
        }
        if (mime == null || mime.trim().isEmpty()) return safeName;

        String expectedExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime.toLowerCase(Locale.US));
        if (expectedExt == null || expectedExt.trim().isEmpty()) return safeName;

        int dot = safeName.lastIndexOf('.');
        if (dot <= 0 || dot >= safeName.length() - 1) {
            return safeName + "." + expectedExt;
        }

        String currentExt = safeName.substring(dot + 1).toLowerCase(Locale.US);
        if ("txt".equals(currentExt) && !"text/plain".equalsIgnoreCase(mime)) {
            return safeName.substring(0, dot + 1) + expectedExt;
        }
        return safeName;
    }

    private void copySourceWithProgress(File source,
                                        File destDir,
                                        AtomicBoolean cancelled,
                                        ProgressDialogHolder holder,
                                        int[] processedUnits) throws Exception {
        if (source == null || destDir == null) return;
        if (cancelled.get()) throw new Exception("cancelled");

        File dest = buildUniqueDestination(destDir, source.getName());
        copyToNewDestination(source, dest, cancelled, holder, processedUnits);
    }

    /**
     * Copies into a destination that did not exist before the call. A cancelled or failed copy
     * removes what it wrote, so no truncated file is left under the final name. Callers delete
     * the source of a move only after this returns.
     */
    private void copyToNewDestination(File source,
                                      File dest,
                                      AtomicBoolean cancelled,
                                      ProgressDialogHolder holder,
                                      int[] processedUnits) throws Exception {
        try {
            if (source.isDirectory()) {
                copyDirectoryWithProgress(source, dest, cancelled, holder, processedUnits);
            } else {
                copyFileWithProgress(source, dest, cancelled, holder, processedUnits);
            }
        } catch (Exception e) {
            FileOperations.delete(dest);
            throw e;
        }
    }

    private void moveSourceWithProgress(File source,
                                        File destDir,
                                        AtomicBoolean cancelled,
                                        ProgressDialogHolder holder,
                                        int[] processedUnits) throws Exception {
        if (source == null || destDir == null) return;
        if (cancelled.get()) throw new Exception("cancelled");
        boolean sourceWasFile = source.isFile();
        String sourcePath = source.getAbsolutePath();

        File dest = buildUniqueDestination(destDir, source.getName());
        if (source.isFile() && source.renameTo(dest)) {
            int units = Math.max(1, countWorkUnits(dest));
            addProgressUnits(units, holder, processedUnits);
            if (sourceWasFile) {
                RecentManager.remove(this, sourcePath);
            }
            return;
        }

        copyToNewDestination(source, dest, cancelled, holder, processedUnits);

        if (!FileOperations.delete(source)) {
            throw new Exception("Unable to delete source after move: " + source.getName());
        }
        if (sourceWasFile) {
            RecentManager.remove(this, sourcePath);
        }
    }

    private void importSharedItemsToCurrentDirectory() {
        if (currentDir == null) {
            toast(getString(R.string.open_folder_to_save_shared));
            return;
        }
        if (incomingSharedItems.isEmpty()) {
            toast(getString(R.string.no_shared_files_pending));
            return;
        }

        // Single file: let user confirm / edit the destination name before saving
        if (incomingSharedItems.size() == 1) {
            IncomingSharedItem single = incomingSharedItems.get(0);
            showRenameBeforeSaveDialog(single.displayName, newName -> {
                incomingSharedItems.set(0, new IncomingSharedItem(single.uri, newName));
                doImportSharedItems();
            });
            return;
        }
        doImportSharedItems();
    }

    private void doImportSharedItems() {
        final List<IncomingSharedItem> items = new ArrayList<>(incomingSharedItems);
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialogHolder holder = showProgressDialog(
                R.string.importing_shared_files,
                Math.max(1, items.size()),
                cancelled
        );

        new Thread(() -> {
            int imported = 0;
            String firstError = null;

            for (IncomingSharedItem item : items) {
                if (cancelled.get()) break;
                try {
                    File target = buildUniqueDestination(currentDir, item.displayName);
                    try {
                        copyUriToFile(item.uri, target, cancelled);
                    } catch (Exception e) {
                        target.delete();
                        throw e;
                    }
                    imported++;
                    int progress = imported;
                    mainHandler.post(() -> updateProgressDialog(holder, progress));
                } catch (Exception e) {
                    if (firstError == null) firstError = e.getMessage();
                }
            }

            int importedCount = imported;
            String error = firstError;
            mainHandler.post(() -> {
                dismissProgressDialog(holder);
                if (cancelled.get()) {
                    toast(getString(R.string.operation_cancelled));
                    return;
                }

                if (importedCount > 0) {
                    if (importedCount == items.size() && error == null) {
                        toast(getString(R.string.imported_shared_result, importedCount));
                    } else {
                        toast(getString(R.string.import_shared_partial_error, importedCount, items.size(), error == null ? "unknown" : error));
                    }
                } else {
                    toast(getString(R.string.import_shared_failed));
                }

                if (importedCount > 0) {
                    incomingSharedItems.clear();
                    updatePasteBar();
                    loadDirectory(currentDir);
                }
            });
        }).start();
    }

    private void importSharedTextsToCurrentDirectory() {
        if (currentDir == null) {
            toast(getString(R.string.open_folder_to_save_shared));
            return;
        }
        if (incomingSharedTexts.isEmpty()) {
            toast(getString(R.string.no_shared_files_pending));
            return;
        }

        if (pendingSharedTextConfig) {
            showSharedTextSaveDialog(new ArrayList<>(pendingSharedTextPayloads), this::importSharedTextsToCurrentDirectory);
            return;
        }

        final List<IncomingSharedText> items = new ArrayList<>(incomingSharedTexts);
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ProgressDialogHolder holder = showProgressDialog(
                R.string.importing_shared_files,
                Math.max(1, items.size()),
                cancelled
        );

        new Thread(() -> {
            int imported = 0;
            String firstError = null;

            for (IncomingSharedText item : items) {
                if (cancelled.get()) break;
                try {
                    File target = buildUniqueDestination(currentDir, sanitizeFilename(item.displayName));
                    writeTextToFile(item.text, target, cancelled);
                    imported++;
                    int progress = imported;
                    mainHandler.post(() -> updateProgressDialog(holder, progress));
                } catch (Exception e) {
                    if (firstError == null) firstError = e.getMessage();
                }
            }

            int importedCount = imported;
            String error = firstError;
            mainHandler.post(() -> {
                dismissProgressDialog(holder);
                if (cancelled.get()) {
                    toast(getString(R.string.operation_cancelled));
                    return;
                }

                if (importedCount > 0) {
                    if (importedCount == items.size() && error == null) {
                        toast(getString(R.string.imported_shared_result, importedCount));
                    } else {
                        toast(getString(R.string.import_shared_partial_error, importedCount, items.size(), error == null ? "unknown" : error));
                    }
                } else {
                    toast(getString(R.string.import_shared_failed));
                }

                if (importedCount > 0) {
                    incomingSharedTexts.clear();
                    pendingSharedTextPayloads.clear();
                    pendingSharedTextConfig = false;
                    updatePasteBar();
                    loadDirectory(currentDir);
                }
            });
        }).start();
    }

    private void writeTextToFile(String text, File target, AtomicBoolean cancelled) throws Exception {
        if (cancelled.get()) throw new Exception("cancelled");
        try (FileOutputStream out = new FileOutputStream(target)) {
            String safeText = text == null ? "" : text;
            byte[] bytes = safeText.getBytes();
            out.write(bytes);
            out.flush();
        }
    }

    private void copyUriToFile(Uri uri, File target, AtomicBoolean cancelled) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(target)) {
            if (in == null) {
                throw new IOException("Unable to read shared item");
            }

            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (cancelled.get()) throw new Exception("cancelled");
                out.write(buffer, 0, read);
            }
            out.flush();
        }
    }

    private void copyDirectoryWithProgress(File src,
                                           File dst,
                                           AtomicBoolean cancelled,
                                           ProgressDialogHolder holder,
                                           int[] processedUnits) throws Exception {
        if (cancelled.get()) throw new Exception("cancelled");
        if (!dst.exists() && !dst.mkdirs()) {
            throw new Exception("Cannot create destination directory: " + dst.getAbsolutePath());
        }

        File[] children = src.listFiles();
        if (children == null || children.length == 0) {
            addProgressUnits(1, holder, processedUnits);
            return;
        }

        for (File child : children) {
            if (cancelled.get()) throw new Exception("cancelled");
            File target = new File(dst, child.getName());
            if (child.isDirectory()) {
                copyDirectoryWithProgress(child, target, cancelled, holder, processedUnits);
            } else {
                copyFileWithProgress(child, target, cancelled, holder, processedUnits);
            }
        }
    }

    private void copyFileWithProgress(File src,
                                      File dst,
                                      AtomicBoolean cancelled,
                                      ProgressDialogHolder holder,
                                      int[] processedUnits) throws Exception {
        if (cancelled.get()) throw new Exception("cancelled");
        try (FileChannel in = new FileInputStream(src).getChannel();
             FileChannel out = new FileOutputStream(dst).getChannel()) {
            long size = in.size();
            long position = 0;
            while (position < size) {
                if (cancelled.get()) throw new Exception("cancelled");
                long transferred = out.transferFrom(in, position, Math.min(8L * 1024L * 1024L, size - position));
                if (transferred <= 0) break;
                position += transferred;
            }
        }
        addProgressUnits(1, holder, processedUnits);
    }

    private void addProgressUnits(int units, ProgressDialogHolder holder, int[] processedUnits) {
        int safeUnits = Math.max(0, units);
        processedUnits[0] += safeUnits;
        int done = processedUnits[0];
        mainHandler.post(() -> updateProgressDialog(holder, done));
    }

    private File buildUniqueDestination(File destDir, String sourceName) {
        File dest = new File(destDir, sourceName);
        if (!dest.exists()) return dest;

        String base = sourceName;
        String ext = "";
        int dot = sourceName.lastIndexOf('.');
        if (dot > 0 && dot < sourceName.length() - 1) {
            base = sourceName.substring(0, dot);
            ext = sourceName.substring(dot);
        }

        int index = 1;
        while (dest.exists()) {
            dest = new File(destDir, base + " (" + index + ")" + ext);
            index++;
        }
        return dest;
    }

    private static class ProgressDialogHolder {
        final AlertDialog dialog;
        final TextView status;
        final ProgressBar progress;
        int total;

        ProgressDialogHolder(AlertDialog dialog, TextView status, ProgressBar progress, int total) {
            this.dialog = dialog;
            this.status = status;
            this.progress = progress;
            this.total = total;
        }
    }

    private ProgressDialogHolder showProgressDialog(int titleRes, int total, AtomicBoolean cancelled) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        root.setPadding(p, dp(12), p, dp(4));

        TextView status = new TextView(this);
        status.setText(getString(R.string.operation_progress, 0, Math.max(1, total)));
        root.addView(status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(false);
        bar.setMax(Math.max(1, total));
        bar.setProgress(0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        root.addView(bar, lp);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(titleRes)
                .setView(root)
                .setCancelable(false)
                .setNegativeButton(R.string.cancel, (d, w) -> {
                    cancelled.set(true);
                    status.setText(getString(R.string.cancelling));
                })
                .create();
        dialog.show();
        return new ProgressDialogHolder(dialog, status, bar, Math.max(1, total));
    }

    private void updateProgressDialog(ProgressDialogHolder holder, int done) {
        if (holder == null) return;
        int clamped = Math.max(0, Math.min(done, holder.total));
        holder.progress.setProgress(clamped);
        holder.status.setText(getString(R.string.operation_progress, clamped, holder.total));
    }

    private void updateProgressDialogTotal(ProgressDialogHolder holder, int total) {
        if (holder == null) return;
        int safeTotal = Math.max(1, total);
        holder.total = safeTotal;
        holder.progress.setMax(safeTotal);
        int current = holder.progress.getProgress();
        int clamped = Math.max(0, Math.min(current, safeTotal));
        holder.progress.setProgress(clamped);
        holder.status.setText(getString(R.string.operation_progress, clamped, safeTotal));
    }

    private void dismissProgressDialog(ProgressDialogHolder holder) {
        if (holder == null || holder.dialog == null) return;
        if (holder.dialog.isShowing()) holder.dialog.dismiss();
    }

    private int countWorkUnits(List<File> files) {
        if (files == null || files.isEmpty()) return 0;
        int total = 0;
        for (File f : files) {
            total += countWorkUnits(f);
        }
        return total;
    }

    private int countWorkUnits(File file) {
        if (file == null || !file.exists()) return 0;
        if (file.isFile()) return 1;

        File[] children = file.listFiles();
        if (children == null || children.length == 0) return 1;

        int total = 0;
        for (File child : children) {
            total += countWorkUnits(child);
        }
        return Math.max(1, total);
    }

    // ─────────────────────── FILE OPS ────────────────────────────────

    private boolean isPublicStorageFile(File file) {
        if (file == null) return false;
        String extRoot = android.os.Environment.getExternalStorageDirectory().getAbsolutePath();
        String path = file.getAbsolutePath();
        if (!path.startsWith(extRoot)) return false;
        java.io.File appDir = getExternalFilesDir(null);
        if (appDir != null && path.startsWith(appDir.getAbsolutePath())) return false;
        return true;
    }

    private boolean isAllDirectories(List<File> files) {
        if (files == null || files.isEmpty()) return false;
        for (File f : files) if (!f.isDirectory()) return false;
        return true;
    }

    private void setVis(int id, boolean show) {
        View v = findViewById(id);
        if (v != null) v.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void moveToTrash(File file) {
        if (isOnRemovableVolume(Collections.singletonList(file))) {
            showDeleteForeverWarningForSingle(file);
            return;
        }
        // Same background path as a selection: big folders must not block the UI thread.
        showDeleteChoiceDialog(getString(R.string.confirm_delete_single_message, file.getName()),
                () -> runDeleteSelectionWithProgress(Collections.singletonList(file), false),
                () -> showDeleteForeverWarningForSingle(file));
    }

    private void showDeleteForeverWarningForSingle(File file) {
        if (file == null) return;
        new AlertDialog.Builder(this)
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setTitle(R.string.warning_title)
                .setMessage(getString(R.string.warning_delete_forever_single_message, file.getName()))
                .setPositiveButton(R.string.delete_forever, (d, w) ->
                        runDeleteSelectionWithProgress(Collections.singletonList(file), true))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openFile(File file) {
        try {
            if (".apk".equals(getExtensionKey(file))) {
                confirmAndInstallApk(file);
                return;
            }
            if (isZipName(file.getName())) {
                openZipPreview(file, file.getName(), false);
                return;
            }

            String mime = getMimeType(file);
            String ext = getExtensionKey(file);

            // For images, prefer a MediaStore URI so apps like Google Photos can
            // navigate to adjacent images in the same album/folder.
            Uri mediaStoreUri = mime.startsWith("image/") ? getMediaStoreUri(file) : null;
            Uri uri = mediaStoreUri != null
                    ? mediaStoreUri
                    : FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            int grantFlags = mediaStoreUri != null ? 0 : Intent.FLAG_GRANT_READ_URI_PERMISSION;

            String preferredPackage = DefaultAppsManager.getPackageForExtension(this, ext);
            if (preferredPackage != null && !preferredPackage.trim().isEmpty()) {
                Intent preferred = new Intent(Intent.ACTION_VIEW);
                preferred.setDataAndType(uri, mime);
                preferred.setPackage(preferredPackage);
                if (grantFlags != 0) preferred.addFlags(grantFlags);
                if (mediaStoreUri == null) {
                    Uri providerUri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
                    attachSiblingImagesIfNeeded(preferred, file, providerUri, mime);
                }
                try {
                    startActivity(preferred);
                    return;
                } catch (Exception ignored) {
                    // Fallback to normal resolver when the preferred app is not available/compatible.
                }
            }

            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            if (grantFlags != 0) i.addFlags(grantFlags);
            if (mediaStoreUri == null) {
                Uri providerUri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
                attachSiblingImagesIfNeeded(i, file, providerUri, mime);
            }

            captureDefaultHandler(i, file);
            startActivity(i);
        } catch (Exception e) { Log.e(TAG, "openFile", e); toast(getString(R.string.cannot_open_file, file.getName())); }
    }

    /**
     * Looks up the MediaStore URI for an image file by its absolute path.
     * Returns null if the file is not indexed in MediaStore yet.
     */
    private Uri getMediaStoreUri(File file) {
        String[] projection = {MediaStore.Images.Media._ID};
        String selection = MediaStore.Images.Media.DATA + "=?";
        String[] selectionArgs = {file.getAbsolutePath()};
        try (Cursor cursor = getContentResolver().query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection, selection, selectionArgs, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                long id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID));
                return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
            }
        } catch (Exception e) {
            Log.w(TAG, "getMediaStoreUri", e);
        }
        return null;
    }

    /**
     * When opening an image file, attaches all sibling images from the same directory
     * as ClipData extras. Gallery apps that support this pattern (Simple Gallery, etc.)
     * use it to enable swiping between images. Apps that don't support it open only the
     * primary URI, so there is no regression for other apps.
     */
    private void attachSiblingImagesIfNeeded(Intent intent, File file, Uri primaryUri, String mime) {
        if (mime == null || !mime.startsWith("image/")) return;
        File dir = file.getParentFile();
        if (dir == null) return;

        File[] siblings = dir.listFiles(f -> {
            if (!f.isFile()) return false;
            String m = getMimeType(f);
            return m.startsWith("image/");
        });
        if (siblings == null || siblings.length <= 1) return;

        java.util.Arrays.sort(siblings, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));

        ClipData clip = new ClipData(new ClipDescription("images", new String[]{"image/*"}),
                new ClipData.Item(primaryUri));
        for (File sibling : siblings) {
            if (sibling.getName().equals(file.getName())) continue;
            try {
                Uri sibUri = FileProvider.getUriForFile(this, getPackageName() + ".provider", sibling);
                clip.addItem(new ClipData.Item(sibUri));
            } catch (Exception ignored) {}
        }
        intent.setClipData(clip);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    private void confirmAndInstallApk(File file) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.apk_install_warning_title)
                .setMessage(R.string.apk_install_warning_message)
                .setPositiveButton(R.string.continue_action, (d, w) -> openApkInstaller(file))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openApkInstaller(File file) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
                toast(getString(R.string.allow_install_unknown_apps));
                Intent settingsIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()));
                startActivity(settingsIntent);
                return;
            }

            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent installIntent = new Intent(Intent.ACTION_VIEW);
            installIntent.setDataAndType(uri, "application/vnd.android.package-archive");
            installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(installIntent);
        } catch (Exception e) {
            Log.e(TAG, "openApkInstaller", e);
            toast(getString(R.string.cannot_open_file, file.getName()));
        }
    }

    private void openFileWithSystemResolver(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, getMimeType(file));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) {
            Log.e(TAG, "openFileWithSystemResolver", e);
            toast(getString(R.string.cannot_open_file, file.getName()));
        }
    }

    private void showSetDefaultAppDialog(File file, boolean openAfterSelection) {
        List<AppChoice> candidates = getAppsForFileDefaultPicker(file);
        List<AppChoice> moreUserApps = getAllAppsForDefaultPicker(true);
        if (candidates.isEmpty()) {
            toast(getString(R.string.no_apps_found));
            return;
        }
        String ext = getExtensionKey(file);
        String currentPackage = DefaultAppsManager.getPackageForExtension(this, ext);
        showAppChoiceDialog(
                getString(R.string.open),
                candidates,
                moreUserApps,
                currentPackage,
                selected -> {
                    DefaultAppsManager.add(this, ext, selected.packageName, selected.label);
                    toast(getString(R.string.default_app_set_for_extension, ext));
                    if (openAfterSelection) {
                        openFileWithSelectedPackage(file, selected.packageName);
                    }
                    if (adapter != null && adapter.isSelectionMode()) {
                        exitSelectionMode();
                    }
                }
        );
    }

    private List<AppChoice> getAppsForFileDefaultPicker(File file) {
        Map<String, AppChoice> dedup = new LinkedHashMap<>();
        try {
            PackageManager pm = getPackageManager();
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
            viewIntent.setDataAndType(uri, getMimeType(file));
            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            List<ResolveInfo> apps = pm.queryIntentActivities(viewIntent, 0);
            for (ResolveInfo info : apps) {
                if (info == null || info.activityInfo == null || info.activityInfo.applicationInfo == null) continue;
                String pkg = info.activityInfo.packageName;
                if (pkg == null || pkg.trim().isEmpty()) continue;
                if (pkg.equals(getPackageName())) continue;

                int flags = info.activityInfo.applicationInfo.flags;
                boolean isSystem = (flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                        || (flags & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                if (isSystem) continue;

                CharSequence rawLabel = info.loadLabel(pm);
                String label = rawLabel == null ? pkg : rawLabel.toString().trim();
                if (label.isEmpty()) label = pkg;
                Drawable icon;
                try {
                    icon = info.loadIcon(pm);
                } catch (Exception ignored) {
                    icon = null;
                }
                if (!dedup.containsKey(pkg)) {
                    dedup.put(pkg, new AppChoice(pkg, label, icon));
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getAppsForFileDefaultPicker", e);
        }

        List<AppChoice> out = new ArrayList<>(dedup.values());
        out.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    private List<AppChoice> getAllAppsForDefaultPicker(boolean includeSystemApps) {
        Map<String, AppChoice> dedup = new LinkedHashMap<>();
        try {
            PackageManager pm = getPackageManager();
            Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
            launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(launcherIntent, 0);

            for (ResolveInfo info : apps) {
                if (info == null || info.activityInfo == null || info.activityInfo.applicationInfo == null) continue;
                String pkg = info.activityInfo.packageName;
                if (pkg == null || pkg.trim().isEmpty()) continue;
                if (pkg.equals(getPackageName())) continue;

                int flags = info.activityInfo.applicationInfo.flags;
                boolean isSystem = (flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    || (flags & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                if (!includeSystemApps && isSystem) continue;

                CharSequence rawLabel = info.loadLabel(pm);
                String label = rawLabel == null ? pkg : rawLabel.toString().trim();
                if (label.isEmpty()) label = pkg;

                Drawable icon;
                try {
                    icon = info.loadIcon(pm);
                } catch (Exception ignored) {
                    icon = null;
                }

                if (!dedup.containsKey(pkg)) {
                    dedup.put(pkg, new AppChoice(pkg, label, icon));
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "getAllAppsForDefaultPicker", e);
        }

        List<AppChoice> out = new ArrayList<>(dedup.values());
        out.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    private void openFileWithSelectedPackage(File file, String packageName) {
        if (file == null || packageName == null || packageName.trim().isEmpty()) return;
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, getMimeType(file));
            i.setPackage(packageName);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) {
            Log.e(TAG, "openFileWithSelectedPackage", e);
            toast(getString(R.string.cannot_open_file, file.getName()));
        }
    }

    private void showAppChoiceDialog(String title,
                                     List<AppChoice> candidates,
                                     List<AppChoice> moreCandidates,
                                     String selectedPackage,
                                     java.util.function.Consumer<AppChoice> onSelected) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int hp = dp(16);
        root.setPadding(hp, dp(10), hp, 0);

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint(getString(R.string.search_apps_hint));
        root.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        ListView listView = new ListView(this);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(420));
        listParams.topMargin = dp(8);
        root.addView(listView, listParams);

        AppChoiceAdapter adapter = new AppChoiceAdapter(candidates, selectedPackage);
        listView.setAdapter(adapter);

        final boolean canShowMore = moreCandidates != null && !moreCandidates.isEmpty()
            && moreCandidates.size() > candidates.size();

        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(this)
            .setTitle(title)
            .setView(root)
            .setNegativeButton(R.string.cancel, null);
        if (canShowMore) {
            dialogBuilder.setNeutralButton(R.string.show_more_apps, null);
        }
        AlertDialog dialog = dialogBuilder.create();

        listView.setOnItemClickListener((parent, view, position, id) -> {
            AppChoice selected = adapter.getItem(position);
            if (selected != null) {
                dialog.dismiss();
                onSelected.accept(selected);
            }
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        dialog.show();

        if (canShowMore) {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                dialog.dismiss();
                showExpandedAppChoiceDialog(
                        title,
                        moreCandidates,
                        selectedPackage,
                        onSelected
                );
            });
        }
    }

    private void showExpandedAppChoiceDialog(String title,
                                             List<AppChoice> expandedCandidates,
                                             String selectedPackage,
                                             java.util.function.Consumer<AppChoice> onSelected) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int hp = dp(16);
        root.setPadding(hp, dp(10), hp, 0);

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint(getString(R.string.search_apps_hint));
        root.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        ListView listView = new ListView(this);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(420));
        listParams.topMargin = dp(8);
        root.addView(listView, listParams);

        AppChoiceAdapter adapter = new AppChoiceAdapter(expandedCandidates, selectedPackage);
        listView.setAdapter(adapter);

        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(root)
                .setPositiveButton(R.string.cancel, null);
        AlertDialog dialog = dialogBuilder.create();

        listView.setOnItemClickListener((parent, view, position, id) -> {
            AppChoice selected = adapter.getItem(position);
            if (selected != null) {
                dialog.dismiss();
                onSelected.accept(selected);
            }
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        dialog.show();
    }

    private void alignDialogButtonStart(AlertDialog dialog, int whichButton) {
        if (dialog == null) return;
        Button button = dialog.getButton(whichButton);
        if (button == null) return;
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
    }

    private class AppChoiceAdapter extends BaseAdapter {
        private final List<AppChoice> all;
        private final List<AppChoice> filtered;
        private final String selectedPackage;

        AppChoiceAdapter(List<AppChoice> initial, String selectedPackage) {
            this.all = new ArrayList<>(initial);
            this.filtered = new ArrayList<>(initial);
            this.selectedPackage = selectedPackage;
        }

        void filter(String query) {
            String q = query == null ? "" : query.trim().toLowerCase();
            filtered.clear();
            if (q.isEmpty()) {
                filtered.addAll(all);
            } else {
                for (AppChoice c : all) {
                    String label = c.label == null ? "" : c.label.toLowerCase();
                    String pkg = c.packageName == null ? "" : c.packageName.toLowerCase();
                    if (label.contains(q) || pkg.contains(q)) {
                        filtered.add(c);
                    }
                }
            }
            notifyDataSetChanged();
        }

        void replaceAll(List<AppChoice> replacement) {
            all.clear();
            if (replacement != null) {
                all.addAll(replacement);
            }
            filter("");
        }

        @Override
        public int getCount() {
            return filtered.size();
        }

        @Override
        public AppChoice getItem(int position) {
            return (position >= 0 && position < filtered.size()) ? filtered.get(position) : null;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_app_choice, parent, false);
            }

            AppChoice item = getItem(position);
            if (item == null) return v;

            ImageView icon = v.findViewById(R.id.app_icon);
            TextView label = v.findViewById(R.id.app_label);
            TextView pkg = v.findViewById(R.id.app_package);

            if (item.icon != null) icon.setImageDrawable(item.icon);
            else icon.setImageDrawable(null);

            boolean selected = selectedPackage != null && selectedPackage.equals(item.packageName);
            label.setText(selected ? ("✓ " + item.label) : item.label);
            pkg.setText(item.packageName);

            return v;
        }
    }

    private void captureDefaultHandler(Intent viewIntent, File sourceFile) {
        PackageManager pm = getPackageManager();

        ResolveInfo resolvedDefault = pm.resolveActivity(viewIntent, PackageManager.MATCH_DEFAULT_ONLY);
        if (isUsableExternalHandler(resolvedDefault)) {
            saveResolvedHandler(pm, resolvedDefault, sourceFile);
            return;
        }

        // Some preferred handlers may resolve without MATCH_DEFAULT_ONLY.
        ResolveInfo resolvedPreferred = pm.resolveActivity(viewIntent, 0);
        if (isUsableExternalHandler(resolvedPreferred)) {
            saveResolvedHandler(pm, resolvedPreferred, sourceFile);
            return;
        }

        // Fallback: if there is only one real handler, treat it as effective default.
        List<ResolveInfo> handlers = pm.queryIntentActivities(viewIntent, 0);
        ResolveInfo singleUsable = null;
        for (ResolveInfo info : handlers) {
            if (!isUsableExternalHandler(info)) continue;
            if (singleUsable != null) {
                // More than one candidate and no explicit default => unknown selection.
                return;
            }
            singleUsable = info;
        }
        if (singleUsable != null) {
            saveResolvedHandler(pm, singleUsable, sourceFile);
        }
    }

    private boolean isUsableExternalHandler(ResolveInfo info) {
        if (info == null || info.activityInfo == null) return false;
        String pkg = info.activityInfo.packageName;
        if (pkg == null || pkg.trim().isEmpty()) return false;
        if (pkg.equals(getPackageName())) return false;

        String className = info.activityInfo.name == null ? "" : info.activityInfo.name;
        String lowerClass = className.toLowerCase();
        String lowerPkg = pkg.toLowerCase();

        // Ignore system choosers/resolvers.
        if ("android".equals(lowerPkg)) return false;
        if (lowerClass.contains("resolveractivity") || lowerClass.contains("chooseractivity")) return false;
        return true;
    }

    private void saveResolvedHandler(PackageManager pm, ResolveInfo info, File sourceFile) {
        String pkg = info.activityInfo.packageName;
        CharSequence label = info.loadLabel(pm);
        DefaultAppsManager.add(this, getExtensionKey(sourceFile), pkg, label != null ? label.toString() : pkg);
    }

    static String getExtensionKey(File file) {
        if (file == null) return "*";
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot >= name.length() - 1) return "*";
        return ("." + name.substring(dot + 1)).toLowerCase();
    }

    private void shareFile(File file) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(getMimeType(file));
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, getString(R.string.share_via)));
        } catch (Exception e) { Log.e(TAG, "shareFile", e); toast(getString(R.string.error_sharing)); }
    }

    static String getMimeType(File file) {
        String ext = file.getName().contains(".")
                ? file.getName().substring(file.getName().lastIndexOf('.') + 1) : "";
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase());
        return m != null ? m : "*/*";
    }

    private void showRenameDialog(File file) {
        showRenameDialog(file, false);
    }

    private void showRenameDialog(File file, boolean clearSelectionOnSuccess) {
        showNameDialog(R.string.rename_title, R.string.accept, file.getName(), !file.isDirectory(), n -> {
            if (n.equals(file.getName())) return;
            String oldExt = getExtensionPart(file.getName());
            String newExt = getExtensionPart(n);
            if (!oldExt.isEmpty() && !oldExt.equalsIgnoreCase(newExt)) {
                String oldShown = "." + oldExt;
                String newShown = newExt.isEmpty() ? getString(R.string.no_extension) : "." + newExt;
                boolean onlyExtensionChanged = getBasePart(file.getName()).equals(getBasePart(n));
                int blue = isDark ? 0xFF64B5F6 : 0xFF1565C0;
                Runnable full = () -> applyRename(file, n, clearSelectionOnSuccess);
                if (onlyExtensionChanged) {
                    showChoiceDialog(getString(R.string.extension_only_title),
                            getString(R.string.extension_only_message, oldShown, newShown),
                            new int[]{R.drawable.ic_arrow_back, R.drawable.ic_action_rename},
                            new int[]{R.string.cancel, R.string.rename_change_extension},
                            new int[]{blue, blue},
                            new Runnable[]{null, full});
                } else {
                    String onlyName = replaceNameKeepingOriginalExtension(n, oldExt);
                    showChoiceDialog(getString(R.string.extension_changed_title),
                            getString(R.string.extension_changed_message, oldShown, newShown),
                            new int[]{R.drawable.ic_arrow_back, R.drawable.ic_action_rename, R.drawable.ic_file},
                            new int[]{R.string.cancel, R.string.rename_only_name, R.string.rename_name_and_extension},
                            new int[]{blue, blue, blue},
                            new Runnable[]{null, () -> applyRename(file, onlyName, clearSelectionOnSuccess), full});
                }
            } else {
                applyRename(file, n, clearSelectionOnSuccess);
            }
        });
    }

    private void applyRename(File source, String newName, boolean clearSelectionOnSuccess) {
        String oldPath = source.getAbsolutePath();
        if (FileOperations.rename(source, newName)) {
            String newPath = new File(source.getParentFile(), newName).getAbsolutePath();
            RecentManager.renamePath(this, oldPath, newPath);
            if (clearSelectionOnSuccess) {
                exitSelectionMode();
            }
            if (!updateRenamedItemInCurrentList(source, newName) && currentDir != null) {
                loadDirectory(currentDir);
            }
            if (currentTab == TAB_RECENT) loadRecentFiles();
            toast(getString(R.string.renamed));
        } else {
            File target = new File(source.getParentFile(), newName);
            toast(getString(FileOperations.isTaken(target, source)
                    ? R.string.name_already_exists : R.string.rename_error));
        }
    }

    private boolean updateRenamedItemInCurrentList(File source, String newName) {
        if (source == null || newName == null || currentDir == null) return false;
        File parent = source.getParentFile();
        if (parent == null || !parent.equals(currentDir)) return false;

        String oldPath = source.getAbsolutePath();
        int oldIndex = -1;
        boolean wasSelected = false;
        for (int i = 0; i < fileItems.size(); i++) {
            FileItem item = fileItems.get(i);
            if (item != null && item.getFile() != null && oldPath.equals(item.getFile().getAbsolutePath())) {
                oldIndex = i;
                wasSelected = item.isSelected();
                break;
            }
        }
        if (oldIndex < 0) return false;

        File renamedFile = new File(parent, newName);
        FileItem replacement = new FileItem(renamedFile);
        replacement.setSelected(wasSelected);

        fileItems.remove(oldIndex);

        Comparator<File> comp = getComparator();
        int insertIndex = fileItems.size();
        for (int i = 0; i < fileItems.size(); i++) {
            FileItem candidate = fileItems.get(i);
            if (candidate == null || candidate.getFile() == null) continue;
            if (comp.compare(renamedFile, candidate.getFile()) < 0) {
                insertIndex = i;
                break;
            }
        }

        fileItems.add(insertIndex, replacement);
        if (adapter != null) adapter.notifyDataSetChanged();
        return true;
    }

    private String getExtensionPart(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1) : "";
    }

    private String getBasePart(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length() - 1 ? name.substring(0, dot) : name;
    }

    private String replaceNameKeepingOriginalExtension(String typedName, String originalExt) {
        int dot = typedName.lastIndexOf('.');
        String base = dot > 0 ? typedName.substring(0, dot) : typedName;
        if (originalExt == null || originalExt.isEmpty()) return base;
        return base + "." + originalExt;
    }

    private void showDetails(FileItem item) {
        File f = item.getFile();
        String type = getDetailsTypeText(f);
        String createdAt = getFileCreatedAt(f);
        String modifiedAt = item.getFormattedDate();
        String baseSize = item.getFormattedSize(this);
        java.util.function.Function<String, String> message = size -> getString(R.string.details_message,
                f.getName(), type, size, createdAt, modifiedAt, f.getAbsolutePath());
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.details_title)
            .setMessage(message.apply(f.isDirectory()
                    ? baseSize + " · " + getString(R.string.calculating_size) : baseSize))
            .setPositiveButton(R.string.close, null)
            .setOnDismissListener(d -> cancelled.set(true))
            .show();
        if (!f.isDirectory()) return;
        new Thread(() -> {
            long total = computeTotalSize(Collections.singletonList(f), cancelled);
            if (cancelled.get()) return;
            mainHandler.post(() -> {
                if (dialog.isShowing()) {
                    dialog.setMessage(message.apply(baseSize + " · " + TrashManager.formatSize(total)));
                }
            });
        }, "folder-size").start();
    }

    private void showTotalSizeForSelection(List<File> sel) {
        if (sel.isEmpty()) return;
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        String header = getString(R.string.selected_count, sel.size());
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.details_title)
            .setMessage(header + "\n" + getString(R.string.total_size_label, getString(R.string.calculating_size)))
            .setPositiveButton(R.string.close, null)
            .setOnDismissListener(d -> cancelled.set(true))
            .show();
        List<File> copy = new ArrayList<>(sel);
        new Thread(() -> {
            long total = computeTotalSize(copy, cancelled);
            if (cancelled.get()) return;
            mainHandler.post(() -> {
                if (dialog.isShowing()) {
                    dialog.setMessage(header + "\n" + getString(R.string.total_size_label, TrashManager.formatSize(total)));
                }
            });
        }, "selection-size").start();
    }

    private static long computeTotalSize(List<File> roots, AtomicBoolean cancelled) {
        long total = 0;
        java.util.ArrayDeque<File> stack = new java.util.ArrayDeque<>();
        for (File root : roots) {
            if (root == null) continue;
            if (root.isDirectory()) stack.push(root); else total += root.length();
        }
        while (!stack.isEmpty() && !cancelled.get()) {
            File dir = stack.pop();
            File[] children = dir.listFiles();
            if (children == null) continue;
            for (File child : children) {
                if (child.isDirectory()) {
                    try {
                        // Skip symlinked folders to avoid loops and double counting.
                        if (!child.getCanonicalPath().equals(child.getAbsolutePath())) continue;
                    } catch (java.io.IOException e) {
                        continue;
                    }
                    stack.push(child);
                } else {
                    total += child.length();
                }
            }
        }
        return total;
    }

    private String getDetailsTypeText(File file) {
        if (file == null) return getString(R.string.file);
        if (file.isDirectory()) return getString(R.string.folder);

        String ext = getExtensionKey(file);
        String extPart = "";
        if (ext != null && !"*".equals(ext)) {
            extPart = ext;
        }

        String mime = getMimeType(file);
        boolean hasMime = mime != null && !mime.trim().isEmpty() && !"*/*".equals(mime);

        if (hasMime && !extPart.isEmpty()) {
            return mime + " (" + extPart + ")";
        }
        if (hasMime) {
            return mime;
        }
        if (!extPart.isEmpty()) {
            return extPart;
        }
        return getString(R.string.file);
    }

    private String getFileCreatedAt(File file) {
        if (file == null) return "-";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                BasicFileAttributes attrs = Files.readAttributes(file.toPath(), BasicFileAttributes.class);
                long created = attrs.creationTime().toMillis();
                if (created > 0) {
                    return formatTimestamp(created);
                }
            }
        } catch (Exception ignored) {
        }
        return formatTimestamp(file.lastModified());
    }

    private String formatTimestamp(long timeMillis) {
        return new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                .format(new Date(timeMillis));
    }

    private void showNewFolderDialog() {
        EditText et = new EditText(this);
        et.setHint(R.string.folder_name_hint);
        new AlertDialog.Builder(this).setTitle(R.string.new_folder).setView(et)
            .setPositiveButton(R.string.create, (d, w) -> {
                String n = et.getText().toString().trim();
                if (!n.isEmpty()) {
                    if (FileOperations.createDirectory(currentDir, n)) { loadDirectory(currentDir); toast(getString(R.string.folder_created)); }
                    else toast(getString(R.string.folder_create_error));
                }
            }).setNegativeButton(R.string.cancel, null).show();
    }

    private void toggleSearch() {
        if (searchBar == null) return;
        if (searchBar.getVisibility() == View.VISIBLE) {
            cancelRecursiveSearch(false);
            hideSearchBar();
            if (currentTab == TAB_RECENT) {
                loadRecentFiles();
            } else if (currentDir != null) {
                loadDirectory(currentDir);
            }
        } else {
            searchBar.setVisibility(View.VISIBLE);
            updateSearchHistory();
            if (searchInput != null) {
                searchInput.requestFocus();
                // Show keyboard automatically
                searchInput.postDelayed(() -> {
                    InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
                }, 100);
            }
        }
    }

    @Override
    protected void onDestroy() {
        stopWatchingVolumes();
        cancelRecursiveSearch(false);
        cancelDirectoryLoad();
        if (autoRecentScanThread != null) {
            autoRecentScanThread.interrupt();
            autoRecentScanThread = null;
        }
        if (isFinishing()) {
            cleanupTempPlaylist();
        }
        super.onDestroy();
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }
}

