package com.fraugz.filemanager;

import android.content.Context;

public final class HiddenFiles {

    private static final String PREFS = "app_prefs";
    private static final String KEY_SHOW_HIDDEN = "show_hidden_files";
    private static final String SYSTEM_TRASH_PREFIX = ".trashed-";

    private HiddenFiles() {}

    public static boolean isShown(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_HIDDEN, false);
    }

    public static void setShown(Context ctx, boolean shown) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOW_HIDDEN, shown).apply();
    }

    /** Dot files are hidden unless the user opted in; system-trash leftovers stay hidden (they live in Trash). */
    public static boolean shouldSkip(String name, boolean showHidden) {
        if (name == null || !name.startsWith(".")) return false;
        return !showHidden || name.startsWith(SYSTEM_TRASH_PREFIX);
    }
}
