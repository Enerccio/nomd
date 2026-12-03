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

    /** USDA FoodData Central, Foundation Foods (shared, imported in bulk). */
    public static final String USDA_FOUNDATION = "usda-foundation";

    /** USDA FoodData Central, SR Legacy (shared, imported in bulk). */
    public static final String USDA_SR_LEGACY = "usda-sr-legacy";

    /** USDA FoodData Central, FNDDS: dishes as eaten (shared, imported in bulk). */
    public static final String USDA_FNDDS = "usda-fndds";

    /** Bundeslebensmittelschlüssel, the German national database (shared, imported in bulk). */
    public static final String BLS = "bls";

    /** NutriDatabáze.cz, the Czech food composition database of ÚZEI (shared, imported in bulk). */
    public static final String NUTRIDATABAZE = "nutridatabaze";

    private FoodSources() {
    }
}
