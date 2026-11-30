package com.fraugz.filemanager;

import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;

/**
 * Decides whether a file name matches the search text, read as plain text or as a regular expression.
 *
 * Expressions run on RE2/J, which takes time proportional to the name's length whatever the
 * expression is, and rejects expressions too large to compile. The platform engine can spend
 * minutes on a single name with expressions such as {@code (a+)+$}.
 */
final class SearchMatcher {

    private final String needle;
    private final Pattern pattern;

    private SearchMatcher(String needle, Pattern pattern) {
        this.needle = needle;
        this.pattern = pattern;
    }

    /**
     * @throws IllegalArgumentException when {@code regex} is set and the query is not a valid expression
     */
    static SearchMatcher create(String query, boolean regex) {
        String text = query == null ? "" : query;
        if (!regex) return new SearchMatcher(text.toLowerCase(), null);
        try {
            return new SearchMatcher(null, Pattern.compile(text, Pattern.CASE_INSENSITIVE));
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    /** Plain text matches anywhere in the name; an expression matches when it is found anywhere in the name. */
    boolean matches(String name) {
        if (name == null) return false;
        if (pattern != null) return pattern.matcher(name).find();
        return name.toLowerCase().contains(needle);
    }
}
