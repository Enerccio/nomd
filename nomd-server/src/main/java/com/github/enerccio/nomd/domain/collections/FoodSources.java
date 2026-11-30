package com.github.enerccio.nomd.domain.collections;

/**
 * The source codes of the foods nomd itself creates. A food provider (an extension) uses its own code, so the source
 * of a food is a string, not an enum.
 */
public final class FoodSources {

    /** A food the user entered (from a label, an email, an estimate). */
    public static final String CUSTOM = "custom";

    /** A recipe or a batch of the user. */
    public static final String RECIPE = "recipe";

    /** A food read from a Cronometer export or its web app. */
    public static final String CRONOMETER = "cronometer";

    private FoodSources() {
    }
}
