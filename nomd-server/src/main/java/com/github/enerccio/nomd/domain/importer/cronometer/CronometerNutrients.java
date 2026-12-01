package com.github.enerccio.nomd.domain.importer.cronometer;

import com.github.enerccio.nomd.domain.collections.Nutrient;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cronometer's nutrient labels ("Energy (kcal)", "B1 (Thiamine) (mg)") and nomd's catalog.
 */
public final class CronometerNutrients {

    /** A label and its unit: "Vitamin D (IU)" is "Vitamin D" in "IU". */
    private static final Pattern LABEL = Pattern.compile("^(.*\\S)\\s*\\(([^()]+)\\)$");

    /** Labels Cronometer computes from others: nomd computes them too. */
    private static final Set<String> DERIVED = Set.of("Net Carbs", "Kilojoules");

    private static final Map<String, Nutrient> NAMES = new HashMap<>();

    static {
        put("Energy", Nutrient.ENERGY);
        put("Water", Nutrient.WATER);
        put("Caffeine", Nutrient.CAFFEINE);
        put("Alcohol", Nutrient.ALCOHOL);
        put("Oxalate", Nutrient.OXALATE);
        put("Phytate", Nutrient.PHYTATE);
        put("Ash", Nutrient.ASH);
        put("Beta-Hydroxybutyrate", Nutrient.BETA_HYDROXYBUTYRATE);
        put("Carbs", Nutrient.CARBS);
        put("Total Carbs", Nutrient.CARBS);
        put("Fiber", Nutrient.FIBER);
        put("Soluble Fiber", Nutrient.FIBER_SOLUBLE);
        put("Insoluble Fiber", Nutrient.FIBER_INSOLUBLE);
        put("Starch", Nutrient.STARCH);
        put("Sugars", Nutrient.SUGARS);
        put("Added Sugars", Nutrient.ADDED_SUGARS);
        put("Sucrose", Nutrient.SUCROSE);
        put("Glucose", Nutrient.GLUCOSE);
        put("Fructose", Nutrient.FRUCTOSE);
        put("Lactose", Nutrient.LACTOSE);
        put("Maltose", Nutrient.MALTOSE);
        put("Galactose", Nutrient.GALACTOSE);
        put("Sugar Alcohol", Nutrient.SUGAR_ALCOHOL);
        put("Allulose", Nutrient.ALLULOSE);
        put("Fat", Nutrient.FAT);
        put("Cholesterol", Nutrient.CHOLESTEROL);
        put("Saturated", Nutrient.SATURATED);
        put("Monounsaturated", Nutrient.MONOUNSATURATED);
        put("Polyunsaturated", Nutrient.POLYUNSATURATED);
        put("Omega-3", Nutrient.OMEGA_3);
        put("ALA", Nutrient.ALA);
        put("EPA", Nutrient.EPA);
        put("DHA", Nutrient.DHA);
        put("Omega-6", Nutrient.OMEGA_6);
        put("LA", Nutrient.LA);
        put("AA", Nutrient.AA);
        put("Trans-Fats", Nutrient.TRANS);
        put("Phytosterol", Nutrient.PHYTOSTEROL);
        put("Protein", Nutrient.PROTEIN);
        put("Cystine", Nutrient.CYSTINE);
        put("Histidine", Nutrient.HISTIDINE);
        put("Isoleucine", Nutrient.ISOLEUCINE);
        put("Leucine", Nutrient.LEUCINE);
        put("Lysine", Nutrient.LYSINE);
        put("Methionine", Nutrient.METHIONINE);
        put("Phenylalanine", Nutrient.PHENYLALANINE);
        put("Threonine", Nutrient.THREONINE);
        put("Tryptophan", Nutrient.TRYPTOPHAN);
        put("Tyrosine", Nutrient.TYROSINE);
        put("Valine", Nutrient.VALINE);
        put("Alanine", Nutrient.ALANINE);
        put("Arginine", Nutrient.ARGININE);
        put("Aspartic acid", Nutrient.ASPARTIC_ACID);
        put("Glutamic acid", Nutrient.GLUTAMIC_ACID);
        put("Glycine", Nutrient.GLYCINE);
        put("Proline", Nutrient.PROLINE);
        put("Serine", Nutrient.SERINE);
        put("Hydroxyproline", Nutrient.HYDROXYPROLINE);
        put("B1 (Thiamine)", Nutrient.VITAMIN_B1);
        put("B2 (Riboflavin)", Nutrient.VITAMIN_B2);
        put("B3 (Niacin)", Nutrient.VITAMIN_B3);
        put("B5 (Pantothenic Acid)", Nutrient.VITAMIN_B5);
        put("B6 (Pyridoxine)", Nutrient.VITAMIN_B6);
        put("B12 (Cobalamin)", Nutrient.VITAMIN_B12);
        put("Folate", Nutrient.FOLATE);
        put("Vitamin A", Nutrient.VITAMIN_A);
        put("Retinol", Nutrient.RETINOL);
        put("Alpha-carotene", Nutrient.ALPHA_CAROTENE);
        put("Beta-carotene", Nutrient.BETA_CAROTENE);
        put("Beta-cryptoxanthin", Nutrient.BETA_CRYPTOXANTHIN);
        put("Lutein+Zeaxanthin", Nutrient.LUTEIN_ZEAXANTHIN);
        put("Lycopene", Nutrient.LYCOPENE);
        put("Vitamin C", Nutrient.VITAMIN_C);
        put("Vitamin D", Nutrient.VITAMIN_D);
        put("Vitamin E", Nutrient.VITAMIN_E);
        put("Beta Tocopherol", Nutrient.TOCOPHEROL_BETA);
        put("Gamma Tocopherol", Nutrient.TOCOPHEROL_GAMMA);
        put("Delta Tocopherol", Nutrient.TOCOPHEROL_DELTA);
        put("Vitamin K", Nutrient.VITAMIN_K);
        put("Choline", Nutrient.CHOLINE);
        put("Biotin", Nutrient.BIOTIN);
        put("Calcium", Nutrient.CALCIUM);
        put("Copper", Nutrient.COPPER);
        put("Iron", Nutrient.IRON);
        put("Magnesium", Nutrient.MAGNESIUM);
        put("Manganese", Nutrient.MANGANESE);
        put("Phosphorus", Nutrient.PHOSPHORUS);
        put("Potassium", Nutrient.POTASSIUM);
        put("Selenium", Nutrient.SELENIUM);
        put("Sodium", Nutrient.SODIUM);
        put("Zinc", Nutrient.ZINC);
        put("Iodine", Nutrient.IODINE);
        put("Chromium", Nutrient.CHROMIUM);
        put("Molybdenum", Nutrient.MOLYBDENUM);
        put("Fluoride", Nutrient.FLUORIDE);
    }

    private CronometerNutrients() {
    }

    private static void put(String name, Nutrient nutrient) {
        NAMES.put(name, nutrient);
    }

    /** What a label means. */
    public sealed interface Match {
    }

    /** A nutrient of the catalog, in its unit. */
    public record Known(Nutrient nutrient) implements Match {
    }

    /** A value nomd computes itself (net carbs, kJ): not imported. */
    public record Derived() implements Match {
    }

    /** A label nomd does not know, or a known one in another unit. */
    public record Unknown(String reason) implements Match {
    }

    public static Match of(String label) {
        if (label == null) {
            return new Unknown("no label");
        }
        Matcher m = LABEL.matcher(label.trim());
        if (!m.matches()) {
            return new Unknown("no unit: " + label);
        }
        String name = m.group(1).trim();
        String unit = m.group(2).trim();
        if (DERIVED.contains(name)) {
            return new Derived();
        }
        Nutrient nutrient = NAMES.get(name);
        if (nutrient == null) {
            return new Unknown("unknown nutrient: " + label);
        }
        if (!nutrient.getUnit().getSymbol().equals(unit)) {
            return new Unknown("unexpected unit: " + label);
        }
        return new Known(nutrient);
    }

    /**
     * The number of a value: "123.45" or "1,234.5"; "<0.01" (below what Cronometer shows) is 0. {@code null} for
     * anything else.
     */
    public static Double value(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim().replace(",", "");
        if (t.startsWith("<")) {
            return 0.0;
        }
        try {
            double v = Double.parseDouble(t);
            return Double.isFinite(v) && v >= 0 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
