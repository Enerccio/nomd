package com.github.enerccio.nomd.domain.importer.japan;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;
import com.github.enerccio.nomd.domain.importer.XlsxSheets;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the main table of the Standard Tables of Food Composition in Japan (日本食品標準成分表（八訂）増補2023年, MEXT;
 * the Excel "第2章（データ）" from mext.go.jp): the sheet 表全体 (the whole table; the other sheets are its food groups,
 * read only for the groups' names), header rows in Japanese, a row of units (a unit spans the columns up to the next),
 * a row of INFOODS component identifiers (成分識別子: {@code ENERC_KCAL}, {@code PROT-}, {@code VITA_RAE}, ...), then a
 * food per row: group, food number, index number, name, refuse, the components. Values are per 100 g edible portion.
 * <p>
 * Values: "-", "*" or empty is unknown; "Tr" and "(Tr)" (trace) are 0; "(x)" (estimated) is x; a trailing "†" (a
 * footnote) is dropped.
 */
public class JapanReader implements FoodDatabaseReader {

    /** The name of the whole table's sheet, in {@code xl/workbook.xml}: how the workbook is told. */
    public static final String TABLE_SHEET = "表全体";

    private static final String FOOD_URL = "https://fooddb.mext.go.jp/details/details.pl?ITEM_NO=%d_%s_7";
    private static final Pattern UNIT = Pattern.compile("(kJ|kcal|mg|μg|µg|g|%)");
    private static final Pattern NUMBER = Pattern.compile("^\\d+(?:\\.\\d+)?(?:[eE][-+]?\\d+)?$");
    private static final Pattern GROUP_SHEET = Pattern.compile("^(\\d+)\\s*(.+)$");

    /** The components taken as they are, by their identifier. */
    static final Map<String, Nutrient> DIRECT = Map.ofEntries(
            Map.entry("ENERC_KCAL", Nutrient.ENERGY),
            Map.entry("WATER", Nutrient.WATER),
            Map.entry("PROT-", Nutrient.PROTEIN),
            Map.entry("FAT-", Nutrient.FAT),
            Map.entry("CHOLE", Nutrient.CHOLESTEROL),
            // total carbohydrates by difference, fiber included, as the catalog's
            Map.entry("CHOCDF-", Nutrient.CARBS),
            Map.entry("FIB-", Nutrient.FIBER),
            Map.entry("POLYL", Nutrient.SUGAR_ALCOHOL),
            Map.entry("ASH", Nutrient.ASH),
            Map.entry("NA", Nutrient.SODIUM),
            Map.entry("K", Nutrient.POTASSIUM),
            Map.entry("CA", Nutrient.CALCIUM),
            Map.entry("MG", Nutrient.MAGNESIUM),
            Map.entry("P", Nutrient.PHOSPHORUS),
            Map.entry("FE", Nutrient.IRON),
            Map.entry("ZN", Nutrient.ZINC),
            Map.entry("CU", Nutrient.COPPER),
            Map.entry("MN", Nutrient.MANGANESE),
            Map.entry("ID", Nutrient.IODINE),
            Map.entry("SE", Nutrient.SELENIUM),
            Map.entry("CR", Nutrient.CHROMIUM),
            Map.entry("MO", Nutrient.MOLYBDENUM),
            Map.entry("RETOL", Nutrient.RETINOL),
            Map.entry("CARTA", Nutrient.ALPHA_CAROTENE),
            Map.entry("CARTB", Nutrient.BETA_CAROTENE),
            Map.entry("CRYPXB", Nutrient.BETA_CRYPTOXANTHIN),
            Map.entry("VITA_RAE", Nutrient.VITAMIN_A),
            Map.entry("VITD", Nutrient.VITAMIN_D),
            Map.entry("TOCPHA", Nutrient.VITAMIN_E),
            Map.entry("TOCPHB", Nutrient.TOCOPHEROL_BETA),
            Map.entry("TOCPHG", Nutrient.TOCOPHEROL_GAMMA),
            Map.entry("TOCPHD", Nutrient.TOCOPHEROL_DELTA),
            Map.entry("VITK", Nutrient.VITAMIN_K),
            Map.entry("THIA", Nutrient.VITAMIN_B1),
            Map.entry("RIBF", Nutrient.VITAMIN_B2),
            Map.entry("NIA", Nutrient.VITAMIN_B3),
            Map.entry("VITB6A", Nutrient.VITAMIN_B6),
            Map.entry("VITB12", Nutrient.VITAMIN_B12),
            Map.entry("FOL", Nutrient.FOLATE),
            Map.entry("PANTAC", Nutrient.VITAMIN_B5),
            Map.entry("BIOT", Nutrient.BIOTIN),
            Map.entry("VITC", Nutrient.VITAMIN_C),
            Map.entry("ALC", Nutrient.ALCOHOL));

    static final String ENERGY_KJ = "ENERC";
    static final String SALT = "NACL_EQ";

    /**
     * Used otherwise (kJ, salt), other expressions of mapped values (protein from amino acids, fat as triacylglycerols,
     * available carbohydrates three ways, beta-carotene and niacin equivalents) and the refuse share: not reported as
     * missing.
     */
    static final Set<String> HANDLED = Set.of(ENERGY_KJ, SALT, "REFUSE", "PROTCAA", "FATNLEA", "CHOAVLM", "CHOAVL",
            "CHOAVLDF-", "CARTBEQ", "NE");

    private record Column(String tag, String unit) {
    }

    /** A food read from the table, sent once the groups' names are known. */
    private record Row(String number, String group, String name, Map<Nutrient, Double> values) {
    }

    @Override
    public void read(Path file, Sink sink) throws Exception {
        Table table = new Table(sink);
        XlsxSheets.read(file, table);
        if (table.columns == null) {
            throw new IllegalArgumentException("not the main table of the Standard Tables of Food Composition in Japan: "
                    + "no row of component identifiers (成分識別子) in the sheet " + TABLE_SHEET);
        }
        for (Row row : table.foods) {
            String category = table.groups.get(row.group());
            sink.food(new ImportedFood(FoodSources.MEXT, row.number(), row.name(), List.of(), category,
                    FOOD_URL.formatted(Integer.parseInt(row.group()), row.number()), List.of(), row.values()));
        }
    }

    private static final class Table implements XlsxSheets.RowHandler {
        final Sink sink;
        final Map<String, String> groups = new HashMap<>();
        final List<Row> foods = new ArrayList<>();
        final TreeMap<Integer, String> units = new TreeMap<>();
        Map<Integer, Column> columns;
        int groupColumn = 0;
        int numberColumn = 1;
        int nameColumn = 3;
        int tableSheet = -1;

        Table(Sink sink) {
            this.sink = sink;
        }

        @Override
        public void sheet(int sheet, String sheetName) {
            if (tableSheet < 0 && TABLE_SHEET.equals(sheetName.trim())) {
                tableSheet = sheet;
                return;
            }
            // a group's sheet: "1穀類" names group 01
            Matcher m = GROUP_SHEET.matcher(sheetName.trim());
            if (m.matches()) {
                groups.putIfAbsent("%02d".formatted(Integer.parseInt(m.group(1))), m.group(2).trim());
            }
        }

        @Override
        public void row(int sheet, String sheetName, int row, Map<Integer, String> cells) throws Exception {
            if (sheet != tableSheet) {
                return;
            }
            if (columns == null) {
                header(cells);
            } else {
                food(row, cells);
            }
        }

        /** The title rows: the columns of the number and the name, the units, then the identifiers. */
        private void header(Map<Integer, String> cells) {
            boolean identifiers = false;
            for (Map.Entry<Integer, String> cell : cells.entrySet()) {
                String text = compact(cell.getValue());
                if (text.startsWith("食品群")) {
                    groupColumn = cell.getKey();
                } else if (text.startsWith("食品番号")) {
                    numberColumn = cell.getKey();
                } else if (text.startsWith("食品名")) {
                    nameColumn = cell.getKey();
                } else if (text.startsWith("成分識別子")) {
                    identifiers = true;
                }
            }
            String first = new TreeMap<>(cells).values().stream().map(Table::compact).filter(t -> !t.isEmpty())
                    .findFirst().orElse("");
            if (first.startsWith("単位")) {
                for (Map.Entry<Integer, String> cell : cells.entrySet()) {
                    Matcher m = UNIT.matcher(cell.getValue());
                    if (!compact(cell.getValue()).startsWith("単位") && m.find()) {
                        units.put(cell.getKey(), m.group(1));
                    }
                }
            }
            if (identifiers) {
                Map<Integer, Column> found = new HashMap<>();
                for (Map.Entry<Integer, String> cell : cells.entrySet()) {
                    String tag = cell.getValue().trim();
                    Map.Entry<Integer, String> unit = units.floorEntry(cell.getKey());
                    if (!tag.isEmpty() && !compact(tag).startsWith("成分識別子") && unit != null) {
                        found.put(cell.getKey(), new Column(tag, unit.getValue()));
                    }
                }
                if (found.size() >= 10) {
                    columns = found;
                }
            }
        }

        private void food(int row, Map<Integer, String> cells) {
            String number = text(cells, numberColumn);
            String group = text(cells, groupColumn);
            String name = text(cells, nameColumn);
            if (number == null && name == null) {
                return;
            }
            if (number == null || name == null || group == null || !group.matches("\\d+")) {
                sink.warn("Row " + (row + 1) + ": a food without a number, group or name was left out");
                sink.skipped();
                return;
            }
            Map<String, Double> byTag = new HashMap<>();
            Map<String, Column> columnOf = new HashMap<>();
            for (Map.Entry<Integer, Column> column : columns.entrySet()) {
                Double value = value(cells.get(column.getKey()));
                if (value != null) {
                    byTag.putIfAbsent(column.getValue().tag(), value);
                    columnOf.putIfAbsent(column.getValue().tag(), column.getValue());
                }
            }
            String foodName = name.replace('　', ' ').replaceAll("\\s+", " ").trim();
            Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
            for (Map.Entry<String, Double> value : byTag.entrySet()) {
                Column column = columnOf.get(value.getKey());
                Nutrient nutrient = DIRECT.get(value.getKey());
                if (nutrient == null) {
                    if (!HANDLED.contains(value.getKey())) {
                        sink.unmapped(value.getKey() + " (" + column.unit() + ")");
                    }
                    continue;
                }
                put(values, nutrient, value.getValue(), column, foodName, number);
            }
            if (!values.containsKey(Nutrient.ENERGY) && byTag.containsKey(ENERGY_KJ)) {
                put(values, Nutrient.ENERGY, byTag.get(ENERGY_KJ), columnOf.get(ENERGY_KJ), foodName, number);
            }
            // salt equivalent stands in for sodium (salt / 2.5) only where sodium is missing
            Double salt = byTag.get(SALT);
            if (!values.containsKey(Nutrient.SODIUM) && salt != null) {
                Double sodium = NutrientUnits.convert(salt / 2.5, columnOf.get(SALT).unit(), Nutrient.SODIUM);
                if (sodium != null) {
                    values.put(Nutrient.SODIUM, sodium);
                }
            }
            foods.add(new Row(number, "%02d".formatted(Integer.parseInt(group)), foodName, values));
        }

        private void put(Map<Nutrient, Double> values, Nutrient nutrient, double amount, Column column, String name,
                         String number) {
            Double converted = NutrientUnits.convert(amount, column.unit(), nutrient);
            if (converted == null) {
                sink.warn("\"" + name + "\" (" + number + "): " + column.tag() + ": unit \"" + column.unit() + "\" is not "
                        + nutrient.getUnit().getSymbol());
            } else {
                values.put(nutrient, converted);
            }
        }

        /** The text without spaces (ideographic ones too) and line breaks: the headers are spaced out. */
        private static String compact(String text) {
            return text == null ? "" : text.replaceAll("[\\s　]", "");
        }
    }

    private static String text(Map<Integer, String> cells, int column) {
        String value = cells.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** A value: a number, an estimate in parentheses, 0 for a trace; {@code null} for "-", "*", empty or else. */
    static Double value(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim().replace("†", "");
        if (t.startsWith("(") && t.endsWith(")")) {
            t = t.substring(1, t.length() - 1).trim();
        }
        if (t.equalsIgnoreCase("Tr")) {
            return 0.0;
        }
        if (!NUMBER.matcher(t).matches()) {
            return null;
        }
        double value = Double.parseDouble(t);
        return Double.isNaN(value) || Double.isInfinite(value) ? null : value;
    }
}
