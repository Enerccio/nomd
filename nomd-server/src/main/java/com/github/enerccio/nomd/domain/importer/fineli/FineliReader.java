package com.github.enerccio.nomd.domain.importer.fineli;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;
import com.github.enerccio.nomd.domain.model.Portion;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads the open data package of Fineli, the Finnish food composition database of THL ({@code Fineli_Rel20.zip}, the
 * package with all components): semicolon-separated tables in ISO-8859-1 without quoting, decimal commas.
 * {@code food.csv} (id, Finnish name, type, process, food use class...), {@code foodname_EN/FI/SV.csv} (the names),
 * {@code component.csv} (the 55 components by EuroFIR code with their unit), {@code component_value.csv} (a value per
 * food and component), {@code foodaddunit.csv} (household measures in grams) and the code lists ({@code fuclass_EN},
 * {@code foodunit_EN}). Values are per 100 g edible portion; an empty value is unknown.
 */
public class FineliReader implements FoodDatabaseReader {

    /** The table of values, which tells the package. */
    public static final String COMPONENT_VALUES = "component_value.csv";

    private static final String FOOD_URL = "https://fineli.fi/fineli/en/elintarvikkeet/%s";
    private static final Pattern NUMBER = Pattern.compile("^\\d+(?:[.,]\\d+)?$");

    /** The components taken as they are, by their EuroFIR code. */
    static final Map<String, Nutrient> DIRECT = Map.ofEntries(
            Map.entry("ENERC", Nutrient.ENERGY),
            Map.entry("FAT", Nutrient.FAT),
            Map.entry("PROT", Nutrient.PROTEIN),
            Map.entry("ALC", Nutrient.ALCOHOL),
            Map.entry("SUGOH", Nutrient.SUGAR_ALCOHOL),
            Map.entry("SUGAR", Nutrient.SUGARS),
            Map.entry("FRUS", Nutrient.FRUCTOSE),
            Map.entry("GALS", Nutrient.GALACTOSE),
            Map.entry("GLUS", Nutrient.GLUCOSE),
            Map.entry("LACS", Nutrient.LACTOSE),
            Map.entry("MALS", Nutrient.MALTOSE),
            Map.entry("SUCS", Nutrient.SUCROSE),
            Map.entry("STARCH", Nutrient.STARCH),
            Map.entry("FIBC", Nutrient.FIBER),
            Map.entry("FIBINS", Nutrient.FIBER_INSOLUBLE),
            Map.entry("FOL", Nutrient.FOLATE),
            Map.entry("NIA", Nutrient.VITAMIN_B3),
            Map.entry("VITPYRID", Nutrient.VITAMIN_B6),
            Map.entry("RIBF", Nutrient.VITAMIN_B2),
            Map.entry("THIA", Nutrient.VITAMIN_B1),
            Map.entry("VITA", Nutrient.VITAMIN_A),
            Map.entry("VITB12", Nutrient.VITAMIN_B12),
            Map.entry("VITC", Nutrient.VITAMIN_C),
            Map.entry("VITD", Nutrient.VITAMIN_D),
            Map.entry("VITE", Nutrient.VITAMIN_E),
            Map.entry("VITK", Nutrient.VITAMIN_K),
            Map.entry("CA", Nutrient.CALCIUM),
            Map.entry("FE", Nutrient.IRON),
            Map.entry("ID", Nutrient.IODINE),
            Map.entry("K", Nutrient.POTASSIUM),
            Map.entry("MG", Nutrient.MAGNESIUM),
            Map.entry("NA", Nutrient.SODIUM),
            Map.entry("P", Nutrient.PHOSPHORUS),
            Map.entry("SE", Nutrient.SELENIUM),
            Map.entry("ZN", Nutrient.ZINC),
            Map.entry("FAPU", Nutrient.POLYUNSATURATED),
            Map.entry("FAMCIS", Nutrient.MONOUNSATURATED),
            Map.entry("FASAT", Nutrient.SATURATED),
            Map.entry("FATRN", Nutrient.TRANS),
            Map.entry("FAPUN3", Nutrient.OMEGA_3),
            Map.entry("FAPUN6", Nutrient.OMEGA_6),
            Map.entry("F18D2CN6", Nutrient.LA),
            Map.entry("F18D3N3", Nutrient.ALA),
            Map.entry("F20D5N3", Nutrient.EPA),
            Map.entry("F22D6N3", Nutrient.DHA),
            Map.entry("CHOLE", Nutrient.CHOLESTEROL),
            Map.entry("TRP", Nutrient.TRYPTOPHAN));

    static final String AVAILABLE_CARBS = "CHOAVL";
    static final String SALT = "NACL";

    /** Used otherwise (available carbohydrates, salt) or another expression of a mapped value: not reported. */
    static final Set<String> HANDLED = Set.of(AVAILABLE_CARBS, SALT, "NIAEQ", "FAFRE");

    /** Household measures left out: a kilogram, and the table's own portions (100 g, 1000 kJ). */
    private static final Set<String> SKIPPED_UNITS = Set.of("KG", "PORTTBL", "PORT1000KJ");

    @Override
    public void read(Path file, Sink sink) throws Exception {
        try (ZipFile zip = open(file)) {
            List<String[]> foods = table(zip, "food.csv", true);
            List<String[]> values = table(zip, COMPONENT_VALUES, true);
            Map<String, String> units = new HashMap<>();
            for (String[] row : table(zip, "component.csv", true)) {
                units.put(row[0], row[1]);
            }
            Map<String, String> english = names(table(zip, "foodname_EN.csv", false));
            Map<String, String> finnish = names(table(zip, "foodname_FI.csv", false));
            Map<String, String> swedish = names(table(zip, "foodname_SV.csv", false));
            Map<String, String> useClasses = names(table(zip, "fuclass_EN.csv", false));
            Map<String, String> unitNames = names(table(zip, "foodunit_EN.csv", false));

            Map<String, Map<String, Double>> valuesOf = new HashMap<>();
            for (String[] row : values) {
                Double value = number(row.length > 2 ? row[2] : null);
                if (value != null) {
                    valuesOf.computeIfAbsent(row[0], k -> new LinkedHashMap<>()).put(row[1], value);
                }
            }
            Map<String, List<Portion>> portions = new HashMap<>();
            for (String[] row : table(zip, "foodaddunit.csv", false)) {
                Double grams = row.length > 2 ? number(row[2]) : null;
                if (grams == null || grams <= 0 || SKIPPED_UNITS.contains(row[1])) {
                    continue;
                }
                String name = unitNames.getOrDefault(row[1], row[1].toLowerCase(Locale.ROOT));
                portions.computeIfAbsent(row[0], k -> new ArrayList<>())
                        .add(new Portion("u" + row[1].toLowerCase(Locale.ROOT), "1 " + name, grams));
            }

            for (String[] row : foods) {
                String id = row[0].trim();
                String name = sentence(english.getOrDefault(id, row.length > 1 ? row[1] : null));
                if (id.isEmpty() || name == null) {
                    sink.warn("a food without an id or a name was left out: " + String.join(";", row));
                    sink.skipped();
                    continue;
                }
                List<String> aliases = new ArrayList<>();
                for (String alias : new String[]{sentence(finnish.get(id)), sentence(swedish.get(id))}) {
                    if (alias != null && !alias.equals(name) && !aliases.contains(alias)) {
                        aliases.add(alias);
                    }
                }
                String category = row.length > 7 ? useClasses.get(row[7]) : null;
                sink.food(new ImportedFood(FoodSources.FINELI, id, name, aliases, category, FOOD_URL.formatted(id),
                        portions.getOrDefault(id, List.of()),
                        values(valuesOf.getOrDefault(id, Map.of()), units, name, id, sink)));
            }
        }
    }

    private static Map<Nutrient, Double> values(Map<String, Double> raw, Map<String, String> units, String name,
                                                String id, Sink sink) {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        for (Map.Entry<String, Double> value : raw.entrySet()) {
            Nutrient nutrient = DIRECT.get(value.getKey());
            if (nutrient == null) {
                if (!HANDLED.contains(value.getKey())) {
                    sink.unmapped(value.getKey() + " (" + units.get(value.getKey()) + ")");
                }
                continue;
            }
            Double converted = NutrientUnits.convert(value.getValue(), units.get(value.getKey()), nutrient);
            if (converted == null) {
                sink.warn("\"" + name + "\" (" + id + "): " + value.getKey() + ": unit \"" + units.get(value.getKey())
                        + "\" is not " + nutrient.getUnit().getSymbol());
            } else {
                values.put(nutrient, converted);
            }
        }
        // available carbohydrates; the catalog's are the total, fiber included (net carbs are computed)
        Double available = raw.get(AVAILABLE_CARBS);
        if (available != null && values.containsKey(Nutrient.FIBER)) {
            Double grams = NutrientUnits.convert(available, units.get(AVAILABLE_CARBS), Nutrient.CARBS);
            if (grams != null) {
                values.put(Nutrient.CARBS, grams + values.get(Nutrient.FIBER));
            }
        }
        // salt is stored as sodium (salt / 2.5), only where sodium itself is missing
        Double salt = raw.get(SALT);
        if (salt != null && !values.containsKey(Nutrient.SODIUM)) {
            Double sodium = NutrientUnits.convert(salt / 2.5, units.get(SALT), Nutrient.SODIUM);
            if (sodium != null) {
                values.put(Nutrient.SODIUM, sodium);
            }
        }
        return values;
    }

    /** Whether an entry of a ZIP shows it to be the Fineli package. */
    public static boolean isFineli(ZipEntry entry) {
        String name = entry.getName();
        int slash = name.lastIndexOf('/');
        return (slash < 0 ? name : name.substring(slash + 1)).equalsIgnoreCase(COMPONENT_VALUES);
    }

    private static ZipFile open(Path file) throws IOException {
        try {
            return new ZipFile(file.toFile());
        } catch (java.util.zip.ZipException e) {
            throw new IllegalArgumentException("not a ZIP file: " + e.getMessage(), e);
        }
    }

    /** The rows of a table without its header; a missing optional table is empty. */
    private static List<String[]> table(ZipFile zip, String name, boolean required) throws IOException {
        ZipEntry entry = null;
        for (var entries = zip.entries(); entries.hasMoreElements(); ) {
            ZipEntry candidate = entries.nextElement();
            String path = candidate.getName();
            if (path.substring(path.lastIndexOf('/') + 1).equalsIgnoreCase(name)) {
                entry = candidate;
                break;
            }
        }
        if (entry == null) {
            if (required) {
                throw new IllegalArgumentException("not the Fineli package: " + name + " is missing");
            }
            return List.of();
        }
        String text;
        try (InputStream in = zip.getInputStream(entry)) {
            text = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
        List<String[]> rows = new ArrayList<>();
        boolean header = true;
        for (String line : text.split("\r?\n")) {
            if (header) {
                header = false;
                continue;
            }
            if (!line.isBlank()) {
                rows.add(line.split(";", -1));
            }
        }
        return rows;
    }

    /** A code list or a name table: the first column to the second. */
    private static Map<String, String> names(List<String[]> rows) {
        Map<String, String> names = new HashMap<>();
        for (String[] row : rows) {
            if (row.length > 1 && !row[1].isBlank()) {
                names.put(row[0].trim(), row[1].trim());
            }
        }
        return names;
    }

    /** "PORK CHOP, FRIED" as "Pork chop, fried": Fineli's names are in capitals. */
    static String sentence(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String lower = name.trim().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    static Double number(String text) {
        if (text == null || !NUMBER.matcher(text.trim()).matches()) {
            return null;
        }
        return Double.parseDouble(text.trim().replace(',', '.'));
    }
}
