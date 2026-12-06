package com.example.jobTracker.entities;

import java.util.Locale;

/**
 * Where an application stands, set per column so Insights can tell replies and
 * interviews apart even though columns can be named anything.
 */
public enum Stage {
    /** Saved for later, not applied for yet. Not counted as an application. */
    SAVED,
    APPLIED,
    INTERVIEW,
    OFFER,
    /** A no. Counts as a reply; how far the application got is kept separately. */
    REJECTED;

    /**
     * The progress this stage stands for: a rejection still means the job was
     * applied for, so it counts as APPLIED. Never returns REJECTED.
     */
    public Stage progress() {
        return this == REJECTED ? APPLIED : this;
    }

    /** The further of two progress stages; null counts as nothing reached. */
    public static Stage furthest(Stage a, Stage b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.ordinal() >= b.ordinal() ? a : b;
    }

    /**
     * A sensible stage for a column name, in English or Swedish, used for new
     * columns and for columns made before stages existed. APPLIED if nothing matches.
     */
    public static Stage guess(String columnName) {
        String name = columnName == null ? "" : columnName.toLowerCase(Locale.ROOT);
        if (containsAny(name, "reject", "declin", "turned down", "no thanks", "avslag", "avböj", "nekad", "inte gått vidare")) return REJECTED;
        if (containsAny(name, "offer", "erbjud", "hired", "anställd")) return OFFER;
        if (containsAny(name, "interview", "intervju", "screen", "assessment", "case", "test")) return INTERVIEW;
        if (containsAny(name, "wish", "saved", "to apply", "bookmark", "interested", "later", "önskelista", "sparade", "att söka")) return SAVED;
        return APPLIED;
    }

    private static boolean containsAny(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) return true;
        }
        return false;
    }
}
