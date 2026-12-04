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

    /** A food that came from Cronometer (a nomd foods file converted from its data). */
    public static final String CRONOMETER = "cronometer";

    /** USDA FoodData Central, Foundation Foods (shared, imported in bulk). */
    public static final String USDA_FOUNDATION = "usda-foundation";

    /** USDA FoodData Central, SR Legacy (shared, imported in bulk). */
    public static final String USDA_SR_LEGACY = "usda-sr-legacy";

    /** USDA FoodData Central, FNDDS: dishes as eaten (shared, imported in bulk). */
    public static final String USDA_FNDDS = "usda-fndds";

    /** USDA FoodData Central Branded Foods: US products from their labels (shared, imported in bulk). */
    public static final String USDA_BRANDED = "usda-branded";

    /** Open Food Facts: products from their labels, worldwide (shared, imported in bulk); the barcode. */
    public static final String OPEN_FOOD_FACTS = "off";

    /** Bundeslebensmittelschlüssel, the German national database (shared, imported in bulk). */
    public static final String BLS = "bls";

    /** NutriDatabáze.cz, the Czech food composition database of ÚZEI (shared, imported in bulk). */
    public static final String NUTRIDATABAZE = "nutridatabaze";
    /** The Canadian Nutrient File 2015 of Health Canada; the source id is its FoodID. */
    public static final String CNF = "cnf";
    /** The Swiss Food Composition Database of the FSVO; the source id is its ID. */
    public static final String SWISS = "swiss";
    /** The food database of the Swedish Food Agency (Livsmedelsverket); the source id is its food number. */
    public static final String SWEDISH = "swedish";
    /** The Standard Tables of Food Composition in Japan (MEXT); the source id is the food number. */
    public static final String MEXT = "mext";
    /** The Ciqual table of ANSES (France); the source id is its alim_code. */
    public static final String CIQUAL = "ciqual";
    /**
     * McCance and Widdowson's Composition of Foods Integrated Dataset (UK); the source id is its food code (with the
     * name where two foods share a code).
     */
    public static final String COFID = "cofid";
    /** Fineli, the Finnish food composition database of THL; the source id is its FOODID. */
    public static final String FINELI = "fineli";

    private FoodSources() {
    }
}
