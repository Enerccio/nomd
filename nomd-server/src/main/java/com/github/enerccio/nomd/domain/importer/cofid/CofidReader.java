package com.github.enerccio.nomd.domain.importer.cofid;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;
import com.github.enerccio.nomd.domain.importer.XlsxSheets;
import com.github.enerccio.nomd.domain.model.Portion;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads McCance and Widdowson's Composition of Foods Integrated Dataset (CoFID, Public Health England, now the Office
 * for Health Improvement and Disparities; the 2021 workbook from gov.uk): a sheet per table ("1.3 Proximates",
 * "1.4 Inorganics", "1.5 Vitamins", ...), each with the same foods in the same order. A sheet has three header rows:
 * the column titles with the unit in the last parentheses ("Water (g)"), the component codes ({@code WATER},
 * {@code PROT}, ...) and their long names; then a food per row: food code, name, description, group, previous code,
 * references, footnote, the components. The foods are joined across the sheets by code and name. Values are per 100 g,
 * except alcoholic beverages (group Q), which are per 100 ml: the dataset has no densities, so they are taken as per
 * 100 g (1 ml counted as 1 g, close for beer and wine, about 5 % too much for spirits) and get a "100 ml" portion.
 * <p>
 * Read: proximates, inorganics, vitamins, vitamin fractions, polyunsaturated fatty acids per 100 g food and
 * phytosterols; the other sheets (per 100 g fatty acids, saturated and monounsaturated fatty acids one by one, organic
 * acids) have nothing the catalog keeps. Values: "N" (present, no reliable figure) or empty is unknown; "Tr" (trace) is
 * 0.
 */
public class CofidReader implements FoodDatabaseReader {

    /** The name of the proximates sheet, in {@code xl/workbook.xml}: how the workbook is told. */
    public static final String PROXIMATES_SHEET = "1.3 Proximates";

    private static final Pattern UNIT = Pattern.compile("\\((kJ|kcal|g|mg|µg|μg)\\)\\s*$");
    private static final Pattern NUMBER = Pattern.compile("^-?\\d+(?:\\.\\d+)?(?:[eE][-+]?\\d+)?$");
    private static final Pattern SHEET_NUMBER = Pattern.compile("^\\d+\\.\\d+\\s+");

    /** The rows before the foods: titles, codes, long names. */
    private static final int FIRST_FOOD_ROW = 3;
    private static final int CODE = 0;
    private static final int NAME = 1;
    private static final int GROUP = 3;

    /** The group of alcoholic beverages, whose values are per 100 ml (taken as per 100 g). */
    private static final String ALCOHOLIC_GROUP = "Q";

    /** The sheets read, by their name without the number; the others are skipped. */
    private static final Set<String> SHEETS = Set.of("proximates", "inorganics", "vitamins", "vitamin fractions",
            "(pufa per 100gfood)", "phytosterols");
    /** In this sheet only the mapped components are taken; the rest are single fatty acids nomd does not keep. */
    private static final String FATTY_ACIDS_SHEET = "(pufa per 100gfood)";

    /** The main food groups, by the first letter of the group code. */
    static final Map<Character, String> GROUPS = Map.ofEntries(
            Map.entry('A', "Cereals and cereal products"),
            Map.entry('B', "Milk and milk products"),
            Map.entry('C', "Eggs and egg dishes"),
            Map.entry('D', "Vegetables"),
            Map.entry('F', "Fruit"),
            Map.entry('G', "Nuts and seeds"),
            Map.entry('H', "Herbs and spices"),
            Map.entry('J', "Fish and fish products"),
            Map.entry('M', "Meat and meat products"),
            Map.entry('O', "Fats and oils"),
            Map.entry('P', "Beverages"),
            Map.entry('Q', "Alcoholic beverages"),
            Map.entry('S', "Sugars, preserves and snacks"),
            Map.entry('W', "Soups, sauces and miscellaneous foods"));

    /** The components taken as they are, by their code. */
    static final Map<String, Nutrient> DIRECT = Map.ofEntries(
            Map.entry("WATER", Nutrient.WATER),
            Map.entry("PROT", Nutrient.PROTEIN),
            Map.entry("FAT", Nutrient.FAT),
            Map.entry("KCALS", Nutrient.ENERGY),
            Map.entry("STAR", Nutrient.STARCH),
            Map.entry("TOTSUG", Nutrient.SUGARS),
            Map.entry("GLUC", Nutrient.GLUCOSE),
            Map.entry("GALACT", Nutrient.GALACTOSE),
            Map.entry("FRUCT", Nutrient.FRUCTOSE),
            Map.entry("SUCR", Nutrient.SUCROSE),
            Map.entry("MALT", Nutrient.MALTOSE),
            Map.entry("LACT", Nutrient.LACTOSE),
            Map.entry("ALCO", Nutrient.ALCOHOL),
            Map.entry("AOACFIB", Nutrient.FIBER),
            Map.entry("SATFOD", Nutrient.SATURATED),
            Map.entry("MONOFOD", Nutrient.MONOUNSATURATED),
            Map.entry("POLYFOD", Nutrient.POLYUNSATURATED),
            Map.entry("TOTn3PFOD", Nutrient.OMEGA_3),
            Map.entry("TOTn6PFOD", Nutrient.OMEGA_6),
            Map.entry("FODTRANS", Nutrient.TRANS),
            Map.entry("CHOL", Nutrient.CHOLESTEROL),
            Map.entry("NA", Nutrient.SODIUM),
            Map.entry("K", Nutrient.POTASSIUM),
            Map.entry("CA", Nutrient.CALCIUM),
            Map.entry("MG", Nutrient.MAGNESIUM),
            Map.entry("P", Nutrient.PHOSPHORUS),
            Map.entry("FE", Nutrient.IRON),
            Map.entry("CU", Nutrient.COPPER),
            Map.entry("ZN", Nutrient.ZINC),
            Map.entry("MN", Nutrient.MANGANESE),
            Map.entry("SE", Nutrient.SELENIUM),
            Map.entry("I", Nutrient.IODINE),
            Map.entry("RET", Nutrient.RETINOL),
            Map.entry("VITD", Nutrient.VITAMIN_D),
            Map.entry("VITK1", Nutrient.VITAMIN_K),
            Map.entry("THIA", Nutrient.VITAMIN_B1),
            Map.entry("RIBO", Nutrient.VITAMIN_B2),
            Map.entry("NIAC", Nutrient.VITAMIN_B3),
            Map.entry("VITB6", Nutrient.VITAMIN_B6),
            Map.entry("VITB12", Nutrient.VITAMIN_B12),
            Map.entry("FOLT", Nutrient.FOLATE),
            Map.entry("PANTO", Nutrient.VITAMIN_B5),
            Map.entry("BIOT", Nutrient.BIOTIN),
            Map.entry("VITC", Nutrient.VITAMIN_C),
            Map.entry("ACAR", Nutrient.ALPHA_CAROTENE),
            Map.entry("BCAR", Nutrient.BETA_CAROTENE),
            Map.entry("CRYPT", Nutrient.BETA_CRYPTOXANTHIN),
            Map.entry("LYCO", Nutrient.LYCOPENE),
            Map.entry("ATOPH", Nutrient.VITAMIN_E),
            Map.entry("BTOPH", Nutrient.TOCOPHEROL_BETA),
            Map.entry("GTOPH", Nutrient.TOCOPHEROL_GAMMA),
            Map.entry("DTOPH", Nutrient.TOCOPHEROL_DELTA),
            Map.entry("FOD18:2cn6", Nutrient.LA),
            Map.entry("FOD18:3cn3", Nutrient.ALA),
            Map.entry("FOD20:4cn6", Nutrient.AA),
            Map.entry("FOD20:5cn3", Nutrient.EPA),
            Map.entry("FOD22:6cn3", Nutrient.DHA),
            Map.entry("Total PHYTO", Nutrient.PHYTOSTEROL));

    static final String ENERGY_KJ = "KJ";
    static final String AVAILABLE_CARBS = "CHO";
    static final String FIBER_NSP = "ENGFIB";
    static final String VITAMIN_E_EQUIVALENTS = "VITE";
    static final String CAROTENE_EQUIVALENTS = "CAREQU";

    /**
     * Used otherwise (kJ, available carbohydrates, NSP fiber, vitamin E equivalents) or another expression of a mapped
     * value (per 100 g fatty acids, cis only, without branched chains, retinol and vitamin D forms, equivalents,
     * 5-methyl folate, nitrogen): not reported as missing.
     */
    static final Set<String> HANDLED = Set.of(ENERGY_KJ, AVAILABLE_CARBS, FIBER_NSP, VITAMIN_E_EQUIVALENTS, "TOTNIT",
            "SATFAC", "TOTn6PFAC", "TOTn3PFAC", "MONOFACc", "MONOFODc", "MONOFAC", "POLYFACc", "POLYFODc", "POLYFAC",
            "SATFACx6", "SATFODx6", "TOTBRFAC", "FACTRANS", "RETEQU", CAROTENE_EQUIVALENTS, "TRYP60", "NIACEQU", "ALTRET",
            "13CISRET", "DEHYRET", "RETALD", "25OHD3", "VITD3", "5METHF", "PHYTO", "Other CHOL and PHYTO");

    /** A food of the workbook, gathered across the sheets. */
    private static final class Entry {
        final String code;
        final String name;
        final String group;
        final Map<String, Double> values = new HashMap<>();

        Entry(String code, String name, String group) {
            this.code = code;
            this.name = name;
            this.group = group;
        }
    }

    @Override
    public void read(Path file, Sink sink) throws Exception {
        Sheets sheets = new Sheets();
        XlsxSheets.read(file, sheets);
        if (!sheets.proximates) {
            throw new IllegalArgumentException("not the CoFID workbook: no sheet \"" + PROXIMATES_SHEET
                    + "\" with the component codes (WATER, PROT, FAT, ...) in its second row");
        }
        Map<String, Set<String>> namesOfCode = new HashMap<>();
        for (Entry entry : sheets.foods.values()) {
            namesOfCode.computeIfAbsent(entry.code, c -> new TreeSet<>()).add(entry.name);
        }
        for (Map.Entry<String, Set<String>> code : namesOfCode.entrySet()) {
            if (code.getValue().size() > 1) {
                sink.warn("the food code " + code.getKey() + " is used by " + code.getValue().size()
                        + " foods; their ids are the code and the name: " + String.join("; ", code.getValue()));
            }
        }
        for (Entry entry : sheets.foods.values()) {
            String id = namesOfCode.get(entry.code).size() > 1 ? entry.code + " " + entry.name : entry.code;
            // a drink's values per 100 ml stand for 100 g (no densities); its "100 ml" portion is 100 g
            List<Portion> portions = entry.group != null && entry.group.startsWith(ALCOHOLIC_GROUP)
                    ? List.of(new Portion("ml100", "100 ml", 100.0)) : List.of();
            sink.food(new ImportedFood(FoodSources.COFID, id, entry.name, List.of(), category(entry.group), null,
                    portions, values(entry, sheets.units, sink)));
        }
    }

    private static Map<Nutrient, Double> values(Entry entry, Map<String, String> units, Sink sink) {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        for (Map.Entry<String, Double> value : entry.values.entrySet()) {
            Nutrient nutrient = DIRECT.get(value.getKey());
            if (nutrient == null) {
                if (!HANDLED.contains(value.getKey())) {
                    sink.unmapped(value.getKey() + " (" + units.get(value.getKey()) + ")");
                }
                continue;
            }
            put(values, nutrient, value.getKey(), entry, units, sink);
        }
        if (!values.containsKey(Nutrient.ENERGY)) {
            put(values, Nutrient.ENERGY, ENERGY_KJ, entry, units, sink);
        }
        // AOAC fiber where there is one, else the older non-starch polysaccharides
        if (!values.containsKey(Nutrient.FIBER)) {
            put(values, Nutrient.FIBER, FIBER_NSP, entry, units, sink);
        }
        // alpha-tocopherol where there is one, else the vitamin E of the main table (alpha-tocopherol equivalents)
        if (!values.containsKey(Nutrient.VITAMIN_E)) {
            put(values, Nutrient.VITAMIN_E, VITAMIN_E_EQUIVALENTS, entry, units, sink);
        }
        // vitamin A as RAE: retinol and the carotene (beta-carotene equivalents) / 12; CoFID's own is retinol equivalents
        Double carotene = entry.values.get(CAROTENE_EQUIVALENTS);
        NutrientUnits.addVitaminA(values, carotene == null ? null
                : NutrientUnits.convert(carotene, units.get(CAROTENE_EQUIVALENTS), Nutrient.BETA_CAROTENE));
        // available carbohydrates; the catalog's are the total, fiber included (net carbs are computed)
        Double available = entry.values.get(AVAILABLE_CARBS);
        if (available != null && values.containsKey(Nutrient.FIBER)) {
            Double grams = NutrientUnits.convert(available, units.get(AVAILABLE_CARBS), Nutrient.CARBS);
            if (grams != null) {
                values.put(Nutrient.CARBS, grams + values.get(Nutrient.FIBER));
            }
        }
        return values;
    }

    private static void put(Map<Nutrient, Double> values, Nutrient nutrient, String code, Entry entry,
                            Map<String, String> units, Sink sink) {
        Double amount = entry.values.get(code);
        if (amount == null) {
            return;
        }
        String unit = units.get(code);
        Double converted = unit == null ? null : NutrientUnits.convert(amount, unit, nutrient);
        if (converted == null) {
            sink.warn("\"" + entry.name + "\" (" + entry.code + "): " + code + ": unit \"" + unit + "\" is not "
                    + nutrient.getUnit().getSymbol());
        } else {
            values.put(nutrient, converted);
        }
    }

    private static String category(String group) {
        return group == null ? null : GROUPS.get(group.charAt(0));
    }

    /** Gathers the foods of the sheets read. */
    private static final class Sheets implements XlsxSheets.RowHandler {
        final Map<String, Entry> foods = new LinkedHashMap<>();
        final Map<String, String> units = new HashMap<>();
        boolean proximates;
        String part;
        Map<Integer, String> titles;
        Map<Integer, String> codes;

        @Override
        public void sheet(int sheet, String name) {
            String bare = SHEET_NUMBER.matcher(name.trim()).replaceFirst("").toLowerCase(Locale.ROOT);
            part = SHEETS.contains(bare) ? bare : null;
            titles = null;
            codes = null;
        }

        @Override
        public void row(int sheet, String sheetName, int row, Map<Integer, String> cells) {
            if (part == null) {
                return;
            }
            if (row == 0) {
                titles = new HashMap<>(cells);
            } else if (row == 1) {
                codes = new HashMap<>();
                for (Map.Entry<Integer, String> cell : cells.entrySet()) {
                    if (cell.getKey() > GROUP && !cell.getValue().isBlank()) {
                        codes.put(cell.getKey(), cell.getValue().trim());
                    }
                }
                for (Map.Entry<Integer, String> code : codes.entrySet()) {
                    String title = titles == null ? null : titles.get(code.getKey());
                    Matcher unit = title == null ? null : UNIT.matcher(title.trim());
                    if (unit != null && unit.find()) {
                        units.putIfAbsent(code.getValue(), unit.group(1));
                    }
                }
                if (part.equals("proximates") && codes.containsValue("PROT") && codes.containsValue("FAT")) {
                    proximates = true;
                }
            } else if (row >= FIRST_FOOD_ROW && codes != null) {
                food(cells);
            }
        }

        private void food(Map<Integer, String> cells) {
            String code = text(cells, CODE);
            String name = text(cells, NAME);
            if (code == null || name == null) {
                return;
            }
            Entry entry = foods.computeIfAbsent(code + "\u0000" + name, k -> new Entry(code, name, text(cells, GROUP)));
            boolean onlyMapped = part.equals(FATTY_ACIDS_SHEET);
            for (Map.Entry<Integer, String> column : codes.entrySet()) {
                if (onlyMapped && !DIRECT.containsKey(column.getValue())) {
                    continue;
                }
                Double value = value(cells.get(column.getKey()));
                if (value != null) {
                    entry.values.putIfAbsent(column.getValue(), value);
                }
            }
        }
    }

    private static String text(Map<Integer, String> cells, int column) {
        String value = cells.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** The value of a cell: a number, 0 for a trace, {@code null} for "N" (no reliable figure), empty or unreadable. */
    static Double value(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.equalsIgnoreCase("tr")) {
            return 0.0;
        }
        if (!NUMBER.matcher(t).matches()) {
            return null;
        }
        double value = Double.parseDouble(t);
        return Double.isNaN(value) || Double.isInfinite(value) || value < 0 ? null : value;
    }
}
