package com.fraugz.filemanager;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** The last things searched for, most recent first. Only the text is kept. */
final class SearchHistory {

    static final int MAX_ENTRIES = 10;

    private static final String PREFS = "search";
    private static final String KEY = "history";
    // The search field is a single line, so a line break can never be part of an entry.
    private static final String SEPARATOR = "\n";

    private SearchHistory() {}

    static List<String> get(Context ctx) {
        List<String> entries = new ArrayList<>();
        for (String entry : prefs(ctx).getString(KEY, "").split(SEPARATOR)) {
            if (!entry.trim().isEmpty()) entries.add(entry);
        }
        return entries;
    }

    static void add(Context ctx, String query) {
        save(ctx, withAdded(get(ctx), query));
    }

    static void remove(Context ctx, String query) {
        List<String> entries = get(ctx);
        entries.removeIf(entry -> entry.equalsIgnoreCase(query));
        save(ctx, entries);
    }

    /** The list with {@code query} first. Searching again for something moves it up instead of repeating it. */
    static List<String> withAdded(List<String> entries, String query) {
        List<String> result = new ArrayList<>();
        String text = query == null ? "" : query.replace(SEPARATOR, " ").trim();
        if (!text.isEmpty()) result.add(text);
        for (String entry : entries) {
            if (result.size() >= MAX_ENTRIES) break;
            if (!entry.equalsIgnoreCase(text)) result.add(entry);
        }
        return result;
    }

    private static void save(Context ctx, List<String> entries) {
        prefs(ctx).edit().putString(KEY, String.join(SEPARATOR, entries)).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
