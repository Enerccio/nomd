package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The nutrient catalog: every nutrient nomd knows, in display order (the order of the constants). It covers every
 * nutrient a Cronometer food shows (the 59 of its daily summary and the rest of its detail view). Every source (USDA,
 * Open Food Facts, kaloricketabulky, a label) maps its values onto these codes; {@code FoodNutrient} stores the {@link #getCode() code}, so a code never changes
 * once released. The USDA number is FoodData Central's nutrient number where one fits, {@code 0} where USDA has none.
 * <p>
 * Labels give salt, not sodium: salt is stored as {@link #SODIUM} ({@code sodium = salt / 2.5}) and shown back as salt
 * where the user wants it.
 */
public enum Nutrient {

    // --- general ---
    ENERGY("energy", NutrientUnit.KCAL, null, 208, NM_L.ENUM_NUTRIENT_ENERGY),
    WATER("water", NutrientUnit.G, null, 255, NM_L.ENUM_NUTRIENT_WATER),
    CAFFEINE("caffeine", NutrientUnit.MG, null, 262, NM_L.ENUM_NUTRIENT_CAFFEINE),
    ALCOHOL("alcohol", NutrientUnit.G, null, 221, NM_L.ENUM_NUTRIENT_ALCOHOL),
    OXALATE("oxalate", NutrientUnit.MG, null, 0, NM_L.ENUM_NUTRIENT_OXALATE),
    PHYTATE("phytate", NutrientUnit.MG, null, 0, NM_L.ENUM_NUTRIENT_PHYTATE),
    ASH("ash", NutrientUnit.G, null, 207, NM_L.ENUM_NUTRIENT_ASH),
    BETA_HYDROXYBUTYRATE("beta_hydroxybutyrate", NutrientUnit.G, null, 0, NM_L.ENUM_NUTRIENT_BETA_HYDROXYBUTYRATE),

    // --- carbohydrates ---
    CARBS("carbs", NutrientUnit.G, null, 205, NM_L.ENUM_NUTRIENT_CARBS),
    FIBER("fiber", NutrientUnit.G, CARBS, 291, NM_L.ENUM_NUTRIENT_FIBER),
    FIBER_SOLUBLE("fiber_soluble", NutrientUnit.G, FIBER, 295, NM_L.ENUM_NUTRIENT_FIBER_SOLUBLE),
    FIBER_INSOLUBLE("fiber_insoluble", NutrientUnit.G, FIBER, 297, NM_L.ENUM_NUTRIENT_FIBER_INSOLUBLE),
    STARCH("starch", NutrientUnit.G, CARBS, 209, NM_L.ENUM_NUTRIENT_STARCH),
    SUGARS("sugars", NutrientUnit.G, CARBS, 269, NM_L.ENUM_NUTRIENT_SUGARS),
    ADDED_SUGARS("added_sugars", NutrientUnit.G, SUGARS, 539, NM_L.ENUM_NUTRIENT_ADDED_SUGARS),
    SUCROSE("sucrose", NutrientUnit.G, SUGARS, 210, NM_L.ENUM_NUTRIENT_SUCROSE),
    GLUCOSE("glucose", NutrientUnit.G, SUGARS, 211, NM_L.ENUM_NUTRIENT_GLUCOSE),
    FRUCTOSE("fructose", NutrientUnit.G, SUGARS, 212, NM_L.ENUM_NUTRIENT_FRUCTOSE),
    LACTOSE("lactose", NutrientUnit.G, SUGARS, 213, NM_L.ENUM_NUTRIENT_LACTOSE),
    MALTOSE("maltose", NutrientUnit.G, SUGARS, 214, NM_L.ENUM_NUTRIENT_MALTOSE),
    GALACTOSE("galactose", NutrientUnit.G, SUGARS, 287, NM_L.ENUM_NUTRIENT_GALACTOSE),
    SUGAR_ALCOHOL("sugar_alcohol", NutrientUnit.G, CARBS, 0, NM_L.ENUM_NUTRIENT_SUGAR_ALCOHOL),
    ALLULOSE("allulose", NutrientUnit.G, CARBS, 0, NM_L.ENUM_NUTRIENT_ALLULOSE),

    // --- fats ---
    FAT("fat", NutrientUnit.G, null, 204, NM_L.ENUM_NUTRIENT_FAT),
    CHOLESTEROL("cholesterol", NutrientUnit.MG, FAT, 601, NM_L.ENUM_NUTRIENT_CHOLESTEROL),
    SATURATED("saturated", NutrientUnit.G, FAT, 606, NM_L.ENUM_NUTRIENT_SATURATED),
    MONOUNSATURATED("monounsaturated", NutrientUnit.G, FAT, 645, NM_L.ENUM_NUTRIENT_MONOUNSATURATED),
    POLYUNSATURATED("polyunsaturated", NutrientUnit.G, FAT, 646, NM_L.ENUM_NUTRIENT_POLYUNSATURATED),
    OMEGA_3("omega_3", NutrientUnit.G, POLYUNSATURATED, 0, NM_L.ENUM_NUTRIENT_OMEGA_3),
    ALA("ala", NutrientUnit.G, OMEGA_3, 851, NM_L.ENUM_NUTRIENT_ALA),
    EPA("epa", NutrientUnit.G, OMEGA_3, 629, NM_L.ENUM_NUTRIENT_EPA),
    DHA("dha", NutrientUnit.G, OMEGA_3, 621, NM_L.ENUM_NUTRIENT_DHA),
    OMEGA_6("omega_6", NutrientUnit.G, POLYUNSATURATED, 0, NM_L.ENUM_NUTRIENT_OMEGA_6),
    LA("la", NutrientUnit.G, OMEGA_6, 675, NM_L.ENUM_NUTRIENT_LA),
    AA("aa", NutrientUnit.G, OMEGA_6, 620, NM_L.ENUM_NUTRIENT_AA),
    TRANS("trans", NutrientUnit.G, FAT, 605, NM_L.ENUM_NUTRIENT_TRANS),
    PHYTOSTEROL("phytosterol", NutrientUnit.MG, FAT, 636, NM_L.ENUM_NUTRIENT_PHYTOSTEROL),

    // --- protein and amino acids ---
    PROTEIN("protein", NutrientUnit.G, null, 203, NM_L.ENUM_NUTRIENT_PROTEIN),
    CYSTINE("cystine", NutrientUnit.G, PROTEIN, 507, NM_L.ENUM_NUTRIENT_CYSTINE),
    HISTIDINE("histidine", NutrientUnit.G, PROTEIN, 512, NM_L.ENUM_NUTRIENT_HISTIDINE),
    ISOLEUCINE("isoleucine", NutrientUnit.G, PROTEIN, 503, NM_L.ENUM_NUTRIENT_ISOLEUCINE),
    LEUCINE("leucine", NutrientUnit.G, PROTEIN, 504, NM_L.ENUM_NUTRIENT_LEUCINE),
    LYSINE("lysine", NutrientUnit.G, PROTEIN, 505, NM_L.ENUM_NUTRIENT_LYSINE),
    METHIONINE("methionine", NutrientUnit.G, PROTEIN, 506, NM_L.ENUM_NUTRIENT_METHIONINE),
    PHENYLALANINE("phenylalanine", NutrientUnit.G, PROTEIN, 508, NM_L.ENUM_NUTRIENT_PHENYLALANINE),
    THREONINE("threonine", NutrientUnit.G, PROTEIN, 502, NM_L.ENUM_NUTRIENT_THREONINE),
    TRYPTOPHAN("tryptophan", NutrientUnit.G, PROTEIN, 501, NM_L.ENUM_NUTRIENT_TRYPTOPHAN),
    TYROSINE("tyrosine", NutrientUnit.G, PROTEIN, 509, NM_L.ENUM_NUTRIENT_TYROSINE),
    VALINE("valine", NutrientUnit.G, PROTEIN, 510, NM_L.ENUM_NUTRIENT_VALINE),
    ALANINE("alanine", NutrientUnit.G, PROTEIN, 513, NM_L.ENUM_NUTRIENT_ALANINE),
    ARGININE("arginine", NutrientUnit.G, PROTEIN, 511, NM_L.ENUM_NUTRIENT_ARGININE),
    ASPARTIC_ACID("aspartic_acid", NutrientUnit.G, PROTEIN, 514, NM_L.ENUM_NUTRIENT_ASPARTIC_ACID),
    GLUTAMIC_ACID("glutamic_acid", NutrientUnit.G, PROTEIN, 515, NM_L.ENUM_NUTRIENT_GLUTAMIC_ACID),
    GLYCINE("glycine", NutrientUnit.G, PROTEIN, 516, NM_L.ENUM_NUTRIENT_GLYCINE),
    PROLINE("proline", NutrientUnit.G, PROTEIN, 517, NM_L.ENUM_NUTRIENT_PROLINE),
    SERINE("serine", NutrientUnit.G, PROTEIN, 518, NM_L.ENUM_NUTRIENT_SERINE),
    HYDROXYPROLINE("hydroxyproline", NutrientUnit.G, PROTEIN, 521, NM_L.ENUM_NUTRIENT_HYDROXYPROLINE),

    // --- vitamins ---
    VITAMIN_B1("vitamin_b1", NutrientUnit.MG, null, 404, NM_L.ENUM_NUTRIENT_VITAMIN_B1),
    VITAMIN_B2("vitamin_b2", NutrientUnit.MG, null, 405, NM_L.ENUM_NUTRIENT_VITAMIN_B2),
    VITAMIN_B3("vitamin_b3", NutrientUnit.MG, null, 406, NM_L.ENUM_NUTRIENT_VITAMIN_B3),
    VITAMIN_B5("vitamin_b5", NutrientUnit.MG, null, 410, NM_L.ENUM_NUTRIENT_VITAMIN_B5),
    VITAMIN_B6("vitamin_b6", NutrientUnit.MG, null, 415, NM_L.ENUM_NUTRIENT_VITAMIN_B6),
    VITAMIN_B12("vitamin_b12", NutrientUnit.UG, null, 418, NM_L.ENUM_NUTRIENT_VITAMIN_B12),
    FOLATE("folate", NutrientUnit.UG, null, 435, NM_L.ENUM_NUTRIENT_FOLATE),
    VITAMIN_A("vitamin_a", NutrientUnit.UG, null, 320, NM_L.ENUM_NUTRIENT_VITAMIN_A),
    RETINOL("retinol", NutrientUnit.UG, VITAMIN_A, 319, NM_L.ENUM_NUTRIENT_RETINOL),
    ALPHA_CAROTENE("alpha_carotene", NutrientUnit.UG, null, 322, NM_L.ENUM_NUTRIENT_ALPHA_CAROTENE),
    BETA_CAROTENE("beta_carotene", NutrientUnit.UG, null, 321, NM_L.ENUM_NUTRIENT_BETA_CAROTENE),
    BETA_CRYPTOXANTHIN("beta_cryptoxanthin", NutrientUnit.UG, null, 334, NM_L.ENUM_NUTRIENT_BETA_CRYPTOXANTHIN),
    LUTEIN_ZEAXANTHIN("lutein_zeaxanthin", NutrientUnit.UG, null, 338, NM_L.ENUM_NUTRIENT_LUTEIN_ZEAXANTHIN),
    LYCOPENE("lycopene", NutrientUnit.UG, null, 337, NM_L.ENUM_NUTRIENT_LYCOPENE),
    VITAMIN_C("vitamin_c", NutrientUnit.MG, null, 401, NM_L.ENUM_NUTRIENT_VITAMIN_C),
    VITAMIN_D("vitamin_d", NutrientUnit.IU, null, 324, NM_L.ENUM_NUTRIENT_VITAMIN_D),
    VITAMIN_E("vitamin_e", NutrientUnit.MG, null, 323, NM_L.ENUM_NUTRIENT_VITAMIN_E),
    TOCOPHEROL_BETA("tocopherol_beta", NutrientUnit.MG, null, 341, NM_L.ENUM_NUTRIENT_TOCOPHEROL_BETA),
    TOCOPHEROL_GAMMA("tocopherol_gamma", NutrientUnit.MG, null, 342, NM_L.ENUM_NUTRIENT_TOCOPHEROL_GAMMA),
    TOCOPHEROL_DELTA("tocopherol_delta", NutrientUnit.MG, null, 343, NM_L.ENUM_NUTRIENT_TOCOPHEROL_DELTA),
    VITAMIN_K("vitamin_k", NutrientUnit.UG, null, 430, NM_L.ENUM_NUTRIENT_VITAMIN_K),
    CHOLINE("choline", NutrientUnit.MG, null, 421, NM_L.ENUM_NUTRIENT_CHOLINE),
    BIOTIN("biotin", NutrientUnit.UG, null, 416, NM_L.ENUM_NUTRIENT_BIOTIN),

    // --- minerals ---
    CALCIUM("calcium", NutrientUnit.MG, null, 301, NM_L.ENUM_NUTRIENT_CALCIUM),
    COPPER("copper", NutrientUnit.MG, null, 312, NM_L.ENUM_NUTRIENT_COPPER),
    IRON("iron", NutrientUnit.MG, null, 303, NM_L.ENUM_NUTRIENT_IRON),
    MAGNESIUM("magnesium", NutrientUnit.MG, null, 304, NM_L.ENUM_NUTRIENT_MAGNESIUM),
    MANGANESE("manganese", NutrientUnit.MG, null, 315, NM_L.ENUM_NUTRIENT_MANGANESE),
    PHOSPHORUS("phosphorus", NutrientUnit.MG, null, 305, NM_L.ENUM_NUTRIENT_PHOSPHORUS),
    POTASSIUM("potassium", NutrientUnit.MG, null, 306, NM_L.ENUM_NUTRIENT_POTASSIUM),
    SELENIUM("selenium", NutrientUnit.UG, null, 317, NM_L.ENUM_NUTRIENT_SELENIUM),
    SODIUM("sodium", NutrientUnit.MG, null, 307, NM_L.ENUM_NUTRIENT_SODIUM),
    ZINC("zinc", NutrientUnit.MG, null, 309, NM_L.ENUM_NUTRIENT_ZINC),
    IODINE("iodine", NutrientUnit.UG, null, 314, NM_L.ENUM_NUTRIENT_IODINE),
    CHROMIUM("chromium", NutrientUnit.UG, null, 0, NM_L.ENUM_NUTRIENT_CHROMIUM),
    MOLYBDENUM("molybdenum", NutrientUnit.UG, null, 316, NM_L.ENUM_NUTRIENT_MOLYBDENUM),
    FLUORIDE("fluoride", NutrientUnit.UG, null, 313, NM_L.ENUM_NUTRIENT_FLUORIDE),
    ;

    private final String code;
    private final NutrientUnit unit;
    private final Nutrient parent;
    private final int usdaNumber;
    private final NM_L label;

    Nutrient(String code, NutrientUnit unit, Nutrient parent, int usdaNumber, NM_L label) {
        this.code = code;
        this.unit = unit;
        this.parent = parent;
        this.usdaNumber = usdaNumber;
        this.label = label;
    }

    /** The stable code stored in the database and used by the API ({@code Nutrient.schema.json}). */
    public String getCode() {
        return code;
    }

    public NutrientUnit getUnit() {
        return unit;
    }

    /** The nutrient this one is part of (soluble fiber of fiber), {@code null} for a top-level one. */
    public Nutrient getParent() {
        return parent;
    }

    /** FoodData Central's nutrient number, {@code 0} when USDA has none. */
    public int getUsdaNumber() {
        return usdaNumber;
    }

    public NM_L getLabel() {
        return label;
    }

    /** The nutrients directly under this one, in display order. */
    public List<Nutrient> getChildren() {
        List<Nutrient> children = new ArrayList<>();
        for (Nutrient n : values()) {
            if (n.parent == this) {
                children.add(n);
            }
        }
        return Collections.unmodifiableList(children);
    }

    /** The nutrient of the code, {@code null} for an unknown one (a code of a newer version, or a typo). */
    public static Nutrient ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (Nutrient n : values()) {
            if (n.code.equals(code)) {
                return n;
            }
        }
        return null;
    }

    /** The nutrient of FoodData Central's number, {@code null} when nomd has none for it. */
    public static Nutrient ofUsdaNumber(int number) {
        if (number <= 0) {
            return null;
        }
        for (Nutrient n : values()) {
            if (n.usdaNumber == number) {
                return n;
            }
        }
        return null;
    }
}
