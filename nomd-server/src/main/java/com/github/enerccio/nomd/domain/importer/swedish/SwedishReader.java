package com.github.enerccio.nomd.domain.importer.swedish;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;
import com.github.enerccio.nomd.domain.importer.XlsxSheets;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the whole-database export of the Swedish Food Agency's food database (Livsmedelsverkets livsmedelsdatabas,
 * {@code LivsmedelsDB.xlsx} from the search tool soknaringsinnehall.livsmedelsverket.se, in English or Swedish as the
 * tool is set): one sheet, two title rows, a header row ("Food Name", "Food Number", "Filter group", then about 58
 * components headed "Protein (g)"), then one row per food. Values are per 100 g; an empty cell is unknown.
 */
public class SwedishReader implements FoodDatabaseReader {

    /** The start of the title row of either edition, in {@code xl/sharedStrings.xml}: how the workbook is told. */
    public static final List<String> TITLES = List.of("The Swedish Food Agency food database", "Livsmedelsverkets livsmedelsdatabas");

    /** "Vitamin B-6 (mg)", "Retinol equivalents (RE/µg)": the name and the unit, the last parentheses. */
    private static final Pattern VALUE_HEADER = Pattern.compile("^(.*\\S)\\s*\\((?:[^)/]*/)?(kJ|kcal|g|mg|µg|μg|%)\\)$");
    private static final Pattern NUMBER = Pattern.compile("^\\d+(?:[.,]\\d+)?(?:[eE][-+]?\\d+)?$");

    private static final Set<String> NAME = Set.of("food name", "livsmedelsnamn");
    private static final Set<String> NUMBER_FIELD = Set.of("food number", "livsmedelsnummer");
    private static final Set<String> GROUP = Set.of("filter group", "gruppering");

    /** The components taken as they are, by their English and Swedish name (lower case). */
    static final Map<String, Nutrient> DIRECT = Map.ofEntries(
            Map.entry("energy", Nutrient.ENERGY),
            Map.entry("energi", Nutrient.ENERGY),
            Map.entry("fat, total", Nutrient.FAT),
            Map.entry("fett, totalt", Nutrient.FAT),
            Map.entry("protein", Nutrient.PROTEIN),
            Map.entry("fibre", Nutrient.FIBER),
            Map.entry("fiber", Nutrient.FIBER),
            Map.entry("water", Nutrient.WATER),
            Map.entry("vatten", Nutrient.WATER),
            Map.entry("alcohol", Nutrient.ALCOHOL),
            Map.entry("alkohol", Nutrient.ALCOHOL),
            Map.entry("ash", Nutrient.ASH),
            Map.entry("aska", Nutrient.ASH),
            Map.entry("sugar total", Nutrient.SUGARS),
            Map.entry("sockerarter, totalt", Nutrient.SUGARS),
            Map.entry("added sugar", Nutrient.ADDED_SUGARS),
            Map.entry("tillsatt socker", Nutrient.ADDED_SUGARS),
            Map.entry("fatty acids, total saturated", Nutrient.SATURATED),
            Map.entry("summa mättade fettsyror", Nutrient.SATURATED),
            Map.entry("fatty acids, total monounsaturated", Nutrient.MONOUNSATURATED),
            Map.entry("summa enkelomättade fettsyror", Nutrient.MONOUNSATURATED),
            Map.entry("fatty acids, total polyunsaturated", Nutrient.POLYUNSATURATED),
            Map.entry("summa fleromättade fettsyror", Nutrient.POLYUNSATURATED),
            Map.entry("fatty acids 18:2", Nutrient.LA),
            Map.entry("linolsyra c18:2", Nutrient.LA),
            Map.entry("fatty acid 18:3", Nutrient.ALA),
            Map.entry("linolensyra c18:3", Nutrient.ALA),
            Map.entry("fatty acid 20:4", Nutrient.AA),
            Map.entry("arakidonsyra c20:4", Nutrient.AA),
            Map.entry("epa (fatty acid 20:5)", Nutrient.EPA),
            Map.entry("epa (c20:5)", Nutrient.EPA),
            Map.entry("dha (fatty acid 22:6)", Nutrient.DHA),
            Map.entry("dha (c22:6)", Nutrient.DHA),
            Map.entry("cholesterol", Nutrient.CHOLESTEROL),
            Map.entry("kolesterol", Nutrient.CHOLESTEROL),
            Map.entry("retinol", Nutrient.RETINOL),
            Map.entry("beta-carotene", Nutrient.BETA_CAROTENE),
            Map.entry("betakaroten/β-karoten", Nutrient.BETA_CAROTENE),
            Map.entry("vitamin d", Nutrient.VITAMIN_D),
            Map.entry("vitamin e", Nutrient.VITAMIN_E),
            Map.entry("vitamin k", Nutrient.VITAMIN_K),
            Map.entry("thiamin", Nutrient.VITAMIN_B1),
            Map.entry("tiamin", Nutrient.VITAMIN_B1),
            Map.entry("riboflavin", Nutrient.VITAMIN_B2),
            Map.entry("niacin", Nutrient.VITAMIN_B3),
            Map.entry("vitamin b-6", Nutrient.VITAMIN_B6),
            Map.entry("vitamin b6", Nutrient.VITAMIN_B6),
            Map.entry("folate, total", Nutrient.FOLATE),
            Map.entry("folat, totalt", Nutrient.FOLATE),
            Map.entry("vitamin b-12", Nutrient.VITAMIN_B12),
            Map.entry("vitamin b12", Nutrient.VITAMIN_B12),
            Map.entry("vitamin c", Nutrient.VITAMIN_C),
            Map.entry("phosphorus, p", Nutrient.PHOSPHORUS),
            Map.entry("fosfor, p", Nutrient.PHOSPHORUS),
            Map.entry("iodide, i", Nutrient.IODINE),
            Map.entry("jod, i", Nutrient.IODINE),
            Map.entry("iron, fe", Nutrient.IRON),
            Map.entry("järn, fe", Nutrient.IRON),
            Map.entry("calcium, ca", Nutrient.CALCIUM),
            Map.entry("kalcium, ca", Nutrient.CALCIUM),
            Map.entry("potassium, k", Nutrient.POTASSIUM),
            Map.entry("kalium, k", Nutrient.POTASSIUM),
            Map.entry("magnesium, mg", Nutrient.MAGNESIUM),
            Map.entry("sodium, na", Nutrient.SODIUM),
            Map.entry("natrium, na", Nutrient.SODIUM),
            Map.entry("selenium, se", Nutrient.SELENIUM),
            Map.entry("selen, se", Nutrient.SELENIUM),
            Map.entry("zinc, zn", Nutrient.ZINC),
            Map.entry("zink, zn", Nutrient.ZINC));

    static final Set<String> AVAILABLE_CARBS = Set.of("carbohydrates, available", "kolhydrater, tillgängliga");
    static final Set<String> SALT = Set.of("salt, nacl");

    /**
     * Used otherwise (kJ, available carbohydrates, salt) or other expressions of mapped values (retinol equivalents,
     * which are not the catalog's RAE; vitamin D with 25-OH-D3; niacin equivalents), and the waste share: not reported
     * as missing.
     */
    static final Set<String> HANDLED = Set.of("kolhydrater, tillgängliga", "carbohydrates, available", "salt, nacl",
            "retinol equivalents", "vitamin a", "vitamin d incl 25-oh-d3", "vitamin d inkl 25-oh-d3", "niacin equivalents", "niacinekvivalenter",
            "waste (e.g. peel)", "avfall (skal etc.)");

    private record Column(String name, String unit) {
    }

    @Override
    public void read(Path file, Sink sink) throws Exception {
        Rows rows = new Rows(sink);
        XlsxSheets.read(file, rows);
        if (rows.columns == null) {
            throw new IllegalArgumentException("not the Swedish food database export: no header row with \"Food Name\", "
                    + "\"Food Number\" and nutrient columns like \"Protein (g)\"");
        }
    }

    private static final class Rows implements XlsxSheets.RowHandler {
        final Sink sink;
        Map<Integer, Column> columns;
        int name = -1;
        int number = -1;
        int group = -1;

        Rows(Sink sink) {
            this.sink = sink;
        }

        @Override
        public void row(int sheet, String sheetName, int row, Map<Integer, String> cells) throws Exception {
            if (sheet > 0) {
                return;
            }
            if (columns == null) {
                header(cells);
            } else {
                food(row, cells);
            }
        }

        /** The header row: the name and number columns and at least ten value columns; rows before it are titles. */
        private void header(Map<Integer, String> cells) {
            Map<Integer, Column> found = new HashMap<>();
            int nameColumn = -1;
            int numberColumn = -1;
            int groupColumn = -1;
            for (Map.Entry<Integer, String> cell : cells.entrySet()) {
                String header = cell.getValue().trim();
                String lower = header.toLowerCase(Locale.ROOT);
                Matcher m = VALUE_HEADER.matcher(header);
                if (NAME.contains(lower)) {
                    nameColumn = cell.getKey();
                } else if (NUMBER_FIELD.contains(lower)) {
                    numberColumn = cell.getKey();
                } else if (GROUP.contains(lower)) {
                    groupColumn = cell.getKey();
                } else if (m.matches()) {
                    found.put(cell.getKey(), new Column(m.group(1).trim().toLowerCase(Locale.ROOT), m.group(2)));
                }
            }
            if (found.size() >= 10 && nameColumn >= 0 && numberColumn >= 0) {
                columns = found;
                name = nameColumn;
                number = numberColumn;
                group = groupColumn;
            }
        }

        private void food(int row, Map<Integer, String> cells) throws Exception {
            String id = text(cells, number);
            String foodName = text(cells, name);
            if (id == null && foodName == null) {
                return;
            }
            if (id == null || foodName == null) {
                sink.warn("Row " + (row + 1) + ": a food without a number or a name was left out");
                sink.skipped();
                return;
            }
            if (id.endsWith(".0")) {
                id = id.substring(0, id.length() - 2);
            }
            // energy comes in kcal and kJ under one name: keyed by name and unit
            Map<String, Double> byName = new HashMap<>();
            Map<String, Column> columnOf = new HashMap<>();
            for (Map.Entry<Integer, Column> column : columns.entrySet()) {
                Double value = value(cells.get(column.getKey()));
                if (value != null) {
                    String key = column.getValue().name() + " " + column.getValue().unit();
                    byName.putIfAbsent(key, value);
                    columnOf.putIfAbsent(key, column.getValue());
                }
            }
            Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
            Double kj = null;
            Double available = null;
            Double salt = null;
            for (Map.Entry<String, Double> value : byName.entrySet()) {
                Column column = columnOf.get(value.getKey());
                if (column.unit().equals("kJ")) {
                    kj = value.getValue();
                    continue;
                }
                if (AVAILABLE_CARBS.contains(column.name())) {
                    available = value.getValue();
                    continue;
                }
                if (SALT.contains(column.name())) {
                    salt = value.getValue();
                    continue;
                }
                Nutrient nutrient = DIRECT.get(column.name());
                if (nutrient == null) {
                    if (!HANDLED.contains(column.name())) {
                        sink.unmapped(column.name() + " (" + column.unit() + ")");
                    }
                    continue;
                }
                put(values, nutrient, value.getValue(), column, foodName, id);
            }
            if (!values.containsKey(Nutrient.ENERGY) && kj != null) {
                values.put(Nutrient.ENERGY, kj / NutrientUnits.KJ_PER_KCAL);
            }
            // vitamin A as RAE from retinol and beta-carotene (the database has no RAE; alpha-carotene and
            // beta-cryptoxanthin are not in it, so a food rich in them, carrot or squash, comes out a little low)
            NutrientUnits.addVitaminA(values, null);
            // available carbohydrates; the catalog's are the total, fiber included (net carbs are computed)
            if (available != null && values.containsKey(Nutrient.FIBER)) {
                values.put(Nutrient.CARBS, available + values.get(Nutrient.FIBER));
            }
            // salt is stored as sodium (salt / 2.5 in mg), only where sodium itself is missing
            if (!values.containsKey(Nutrient.SODIUM) && salt != null) {
                Double sodium = NutrientUnits.convert(salt / 2.5, "g", Nutrient.SODIUM);
                if (sodium != null) {
                    values.put(Nutrient.SODIUM, sodium);
                }
            }
            sink.food(new ImportedFood(FoodSources.SWEDISH, id, foodName, List.of(), group < 0 ? null : text(cells, group),
                    null, List.of(), values));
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
    }

    private static String text(Map<Integer, String> cells, int column) {
        String value = cells.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** A non-negative number, {@code null} for an empty cell or anything else. */
    static Double value(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (!NUMBER.matcher(t).matches()) {
            return null;
        }
        double value = Double.parseDouble(t.replace(',', '.'));
        return Double.isNaN(value) || Double.isInfinite(value) ? null : value;
    }
}
