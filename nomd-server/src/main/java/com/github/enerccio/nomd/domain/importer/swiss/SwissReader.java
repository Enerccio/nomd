package com.github.enerccio.nomd.domain.importer.swiss;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;
import com.github.enerccio.nomd.domain.importer.XlsxSheets;
import com.github.enerccio.nomd.domain.model.Portion;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Swiss Food Composition Database of the FSVO ({@code Swiss_food_composition_database.xlsx} from
 * naehrwertdaten.ch, version 7): the sheets "Generic Foods" and "Branded foods" (a few alcoholic drinks and mineral
 * waters), each with a title, then a header row starting with "ID", then one row per food: the ID, older ids, the name,
 * synonyms, the category, the density, then three columns per component (value, derivation, source). A value column is
 * headed with the component's English name and its unit in parentheses, "Protein (g)". Values are per 100 g edible
 * portion.
 * <p>
 * Values: "n.d." (not determined) or empty is unknown; "tr." (trace) and "&lt;x" (below the limit x) are 0.
 */
public class SwissReader implements FoodDatabaseReader {

    /** The name of the sheet that tells the workbook, in {@code xl/workbook.xml}. */
    public static final String GENERIC_SHEET = "Generic Foods";

    /** "Vitamin B1 (thiamine) (mg)": the name and the unit, the last parentheses. */
    private static final Pattern VALUE_HEADER = Pattern.compile("^(.*\\S)\\s*\\((kJ|kcal|g|mg|µg|μg)\\)$");
    private static final Pattern NUMBER = Pattern.compile("^\\d+(?:[.,]\\d+)?(?:[eE][-+]?\\d+)?$");

    /** The components taken as they are, by their English name (lower case). */
    static final Map<String, Nutrient> DIRECT = Map.ofEntries(
            Map.entry("energy, kilocalories", Nutrient.ENERGY),
            Map.entry("fat, total", Nutrient.FAT),
            Map.entry("fatty acids, saturated", Nutrient.SATURATED),
            Map.entry("fatty acids, monounsaturated", Nutrient.MONOUNSATURATED),
            Map.entry("fatty acids, polyunsaturated", Nutrient.POLYUNSATURATED),
            Map.entry("linoleic acid", Nutrient.LA),
            Map.entry("alpha-linolenic acid", Nutrient.ALA),
            Map.entry("eicosapentaenoic acid epa", Nutrient.EPA),
            Map.entry("docosahexaenoic acid (dha)", Nutrient.DHA),
            Map.entry("cholesterol", Nutrient.CHOLESTEROL),
            Map.entry("sugars", Nutrient.SUGARS),
            Map.entry("starch", Nutrient.STARCH),
            Map.entry("dietary fibres", Nutrient.FIBER),
            Map.entry("protein", Nutrient.PROTEIN),
            Map.entry("alcohol", Nutrient.ALCOHOL),
            Map.entry("water", Nutrient.WATER),
            Map.entry("vitamin a activity, rae", Nutrient.VITAMIN_A),
            Map.entry("retinol", Nutrient.RETINOL),
            Map.entry("beta-carotene", Nutrient.BETA_CAROTENE),
            Map.entry("vitamin b1 (thiamine)", Nutrient.VITAMIN_B1),
            Map.entry("vitamin b2 (riboflavin)", Nutrient.VITAMIN_B2),
            Map.entry("vitamin b6 (pyridoxine)", Nutrient.VITAMIN_B6),
            Map.entry("vitamin b12 (cobalamin)", Nutrient.VITAMIN_B12),
            Map.entry("niacin", Nutrient.VITAMIN_B3),
            Map.entry("folate", Nutrient.FOLATE),
            Map.entry("pantothenic acid", Nutrient.VITAMIN_B5),
            Map.entry("vitamin c (ascorbic acid)", Nutrient.VITAMIN_C),
            Map.entry("vitamin d (calciferol)", Nutrient.VITAMIN_D),
            Map.entry("vitamin e (α-tocopherol)", Nutrient.VITAMIN_E),
            Map.entry("potassium (k)", Nutrient.POTASSIUM),
            Map.entry("sodium (na)", Nutrient.SODIUM),
            Map.entry("calcium (ca)", Nutrient.CALCIUM),
            Map.entry("magnesium (mg)", Nutrient.MAGNESIUM),
            Map.entry("phosphorus (p)", Nutrient.PHOSPHORUS),
            Map.entry("iron (fe)", Nutrient.IRON),
            Map.entry("iodide (i)", Nutrient.IODINE),
            Map.entry("zinc (zn)", Nutrient.ZINC),
            Map.entry("selenium (se)", Nutrient.SELENIUM));

    static final String ENERGY_KJ = "energy, kilojoules";
    static final String AVAILABLE_CARBS = "carbohydrates, available";
    static final String SALT = "salt (nacl)";

    /**
     * Used otherwise (kJ, available carbohydrates, salt) or another expression of a mapped value (vitamin A as RE,
     * beta-carotene equivalents, niacin equivalents): not reported as missing.
     */
    static final Set<String> HANDLED = Set.of(ENERGY_KJ, AVAILABLE_CARBS, SALT, "vitamin a activity, re",
            "beta- carotene activity", "beta-carotene activity", "niacin equivalent");

    private record Column(String name, String unit) {
    }

    @Override
    public void read(Path file, Sink sink) throws Exception {
        Sheets sheets = new Sheets(sink);
        XlsxSheets.read(file, sheets);
        if (!sheets.headerFound) {
            throw new IllegalArgumentException("not the Swiss food composition database: no header row starting with \"ID\" "
                    + "and nutrient columns like \"Protein (g)\"");
        }
    }

    /** The rows of every sheet that has the database's header. */
    private static final class Sheets implements XlsxSheets.RowHandler {
        final Sink sink;
        int sheet = -1;
        Map<Integer, Column> columns;
        Map<String, Integer> fields;
        boolean headerFound;

        Sheets(Sink sink) {
            this.sink = sink;
        }

        @Override
        public void row(int sheet, String sheetName, int row, Map<Integer, String> cells) throws Exception {
            if (sheet != this.sheet) {
                this.sheet = sheet;
                columns = null;
                fields = null;
            }
            if (columns == null) {
                header(cells);
            } else {
                food(sheetName, row, cells);
            }
        }

        /** The header row: "ID" in the first column and at least ten value columns; rows before it are titles. */
        private void header(Map<Integer, String> cells) {
            if (!"ID".equalsIgnoreCase(text(cells, 0))) {
                return;
            }
            Map<Integer, Column> found = new HashMap<>();
            Map<String, Integer> named = new HashMap<>();
            for (Map.Entry<Integer, String> cell : cells.entrySet()) {
                String header = cell.getValue().trim();
                Matcher m = VALUE_HEADER.matcher(header);
                if (m.matches()) {
                    found.put(cell.getKey(), new Column(m.group(1).trim().toLowerCase(Locale.ROOT), m.group(2)));
                } else {
                    named.putIfAbsent(header.toLowerCase(Locale.ROOT), cell.getKey());
                }
            }
            if (found.size() >= 10 && named.containsKey("name")) {
                columns = found;
                fields = named;
                headerFound = true;
            }
        }

        private void food(String sheetName, int row, Map<Integer, String> cells) throws Exception {
            String id = text(cells, 0);
            String name = field(cells, "name");
            if (id == null && name == null) {
                return;
            }
            if (id == null || name == null) {
                sink.warn(sheetName + ", row " + (row + 1) + ": a food without an ID or a name was left out");
                sink.skipped();
                return;
            }
            if (id.endsWith(".0")) {
                id = id.substring(0, id.length() - 2);
            }
            Map<String, Double> byName = new HashMap<>();
            Map<String, Column> columnOf = new HashMap<>();
            for (Map.Entry<Integer, Column> column : columns.entrySet()) {
                Double value = value(cells.get(column.getKey()));
                if (value != null) {
                    byName.putIfAbsent(column.getValue().name(), value);
                    columnOf.putIfAbsent(column.getValue().name(), column.getValue());
                }
            }
            Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
            for (Map.Entry<String, Double> value : byName.entrySet()) {
                Column column = columnOf.get(value.getKey());
                Nutrient nutrient = DIRECT.get(value.getKey());
                if (nutrient == null) {
                    if (!HANDLED.contains(value.getKey())) {
                        sink.unmapped(value.getKey() + " (" + column.unit() + ")");
                    }
                    continue;
                }
                put(values, nutrient, value.getValue(), column, name, id);
            }
            if (!values.containsKey(Nutrient.ENERGY) && byName.containsKey(ENERGY_KJ)) {
                put(values, Nutrient.ENERGY, byName.get(ENERGY_KJ), columnOf.get(ENERGY_KJ), name, id);
            }
            // available carbohydrates; the catalog's are the total, fiber included (net carbs are computed)
            Double available = byName.get(AVAILABLE_CARBS);
            if (available != null && values.containsKey(Nutrient.FIBER)) {
                Double grams = NutrientUnits.convert(available, columnOf.get(AVAILABLE_CARBS).unit(), Nutrient.CARBS);
                if (grams != null) {
                    values.put(Nutrient.CARBS, grams + values.get(Nutrient.FIBER));
                }
            }
            // salt is stored as sodium (salt / 2.5), only where sodium itself is missing
            Double salt = byName.get(SALT);
            if (!values.containsKey(Nutrient.SODIUM) && salt != null) {
                Double sodium = NutrientUnits.convert(salt / 2.5, columnOf.get(SALT).unit(), Nutrient.SODIUM);
                if (sodium != null) {
                    values.put(Nutrient.SODIUM, sodium);
                }
            }
            List<String> aliases = new ArrayList<>();
            String synonyms = field(cells, "synonyms");
            if (synonyms != null) {
                for (String synonym : synonyms.split(";")) {
                    if (!synonym.isBlank() && !synonym.trim().equals(name)) {
                        aliases.add(synonym.trim());
                    }
                }
            }
            // the density gives liquids a 100 ml portion
            List<Portion> portions = new ArrayList<>();
            Double density = value(field(cells, "density"));
            if (density != null && density > 0) {
                portions.add(new Portion("ml100", "100 ml", density * 100));
            }
            sink.food(new ImportedFood(FoodSources.SWISS, id, name, aliases, field(cells, "category"), null, portions, values));
        }

        private void put(Map<Nutrient, Double> values, Nutrient nutrient, double amount, Column column, String name, String id) {
            Double converted = NutrientUnits.convert(amount, column.unit(), nutrient);
            if (converted == null) {
                sink.warn("\"" + name + "\" (" + id + "): " + column.name() + ": unit \"" + column.unit() + "\" is not "
                        + nutrient.getUnit().getSymbol());
            } else {
                values.put(nutrient, converted);
            }
        }

        private String field(Map<Integer, String> cells, String header) {
            Integer column = fields.get(header);
            return column == null ? null : text(cells, column);
        }
    }

    private static String text(Map<Integer, String> cells, int column) {
        String value = cells.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** The value of a cell: a number, 0 for trace or below a limit, {@code null} for not determined or unreadable. */
    static Double value(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty() || t.equals("n.d.") || t.equals("-")) {
            return null;
        }
        if (t.equals("tr.") || t.equals("tr") || t.startsWith("<")) {
            return 0.0;
        }
        if (!NUMBER.matcher(t).matches()) {
            return null;
        }
        double value = Double.parseDouble(t.replace(',', '.'));
        return Double.isNaN(value) || Double.isInfinite(value) ? null : value;
    }
}
