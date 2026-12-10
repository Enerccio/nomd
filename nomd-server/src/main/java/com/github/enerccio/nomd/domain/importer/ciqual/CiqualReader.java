package com.github.enerccio.nomd.domain.importer.ciqual;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads the Ciqual table of ANSES (the French food composition table) in its XML package as downloaded
 * ({@code XML_2020_07_07.zip}): {@code alim_*.xml} (foods: code, French and English name, group codes),
 * {@code alim_grp_*.xml} (the groups' names), {@code const_*.xml} (the constituents) and {@code compo_*.xml} (a value per
 * food and constituent), in Windows-1252. Values are per 100 g edible portion.
 * <p>
 * The files are read line by line, a record's fields one per line, since they hold now and then an unescaped "&amp;"
 * that an XML parser refuses. Values: "-" or missing is unknown; "traces" and "&lt; x" (below a limit) are 0; decimal
 * commas.
 */
public class CiqualReader implements FoodDatabaseReader {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    private static final Pattern FIELD = Pattern.compile("^\\s*<(\\w+)>(.*)</\\1>\\s*$");
    private static final Pattern START = Pattern.compile("^\\s*<(ALIM|ALIM_GRP|CONST|COMPO)>\\s*$");
    private static final Pattern NUMBER = Pattern.compile("^\\d+(?:[.,]\\d+)?$");

    /** The constituents taken as they are, by their code. */
    static final Map<String, Nutrient> DIRECT = Map.ofEntries(
            Map.entry("328", Nutrient.ENERGY),
            Map.entry("400", Nutrient.WATER),
            Map.entry("10000", Nutrient.ASH),
            Map.entry("10110", Nutrient.SODIUM),
            Map.entry("10120", Nutrient.MAGNESIUM),
            Map.entry("10150", Nutrient.PHOSPHORUS),
            Map.entry("10190", Nutrient.POTASSIUM),
            Map.entry("10200", Nutrient.CALCIUM),
            Map.entry("10251", Nutrient.MANGANESE),
            Map.entry("10260", Nutrient.IRON),
            Map.entry("10290", Nutrient.COPPER),
            Map.entry("10300", Nutrient.ZINC),
            Map.entry("10340", Nutrient.SELENIUM),
            Map.entry("10530", Nutrient.IODINE),
            Map.entry("25000", Nutrient.PROTEIN),
            Map.entry("32000", Nutrient.SUGARS),
            Map.entry("32210", Nutrient.FRUCTOSE),
            Map.entry("32220", Nutrient.GALACTOSE),
            Map.entry("32250", Nutrient.GLUCOSE),
            Map.entry("32410", Nutrient.LACTOSE),
            Map.entry("32430", Nutrient.MALTOSE),
            Map.entry("32480", Nutrient.SUCROSE),
            Map.entry("33110", Nutrient.STARCH),
            Map.entry("34000", Nutrient.SUGAR_ALCOHOL),
            Map.entry("34100", Nutrient.FIBER),
            Map.entry("40000", Nutrient.FAT),
            Map.entry("40302", Nutrient.SATURATED),
            Map.entry("40303", Nutrient.MONOUNSATURATED),
            Map.entry("40304", Nutrient.POLYUNSATURATED),
            Map.entry("41826", Nutrient.LA),
            Map.entry("41833", Nutrient.ALA),
            Map.entry("42046", Nutrient.AA),
            Map.entry("42053", Nutrient.EPA),
            Map.entry("42263", Nutrient.DHA),
            Map.entry("51200", Nutrient.RETINOL),
            Map.entry("51330", Nutrient.BETA_CAROTENE),
            Map.entry("52100", Nutrient.VITAMIN_D),
            Map.entry("53100", Nutrient.VITAMIN_E),
            Map.entry("54101", Nutrient.VITAMIN_K),
            Map.entry("55100", Nutrient.VITAMIN_C),
            Map.entry("56100", Nutrient.VITAMIN_B1),
            Map.entry("56200", Nutrient.VITAMIN_B2),
            Map.entry("56310", Nutrient.VITAMIN_B3),
            Map.entry("56400", Nutrient.VITAMIN_B5),
            Map.entry("56500", Nutrient.VITAMIN_B6),
            Map.entry("56600", Nutrient.VITAMIN_B12),
            Map.entry("56700", Nutrient.FOLATE),
            Map.entry("60000", Nutrient.ALCOHOL),
            Map.entry("75100", Nutrient.CHOLESTEROL));

    static final String ENERGY_KJ = "327";
    /** Ciqual's carbohydrates are the available ones, without fiber. */
    static final String AVAILABLE_CARBS = "31000";
    static final String SALT = "10004";

    /** Used otherwise (kJ, carbohydrates, salt) or other expressions of mapped values (energy and protein by Jones' factors). */
    static final Set<String> HANDLED = Set.of(ENERGY_KJ, AVAILABLE_CARBS, SALT, "332", "333", "25003");

    /** A constituent: its English name and unit, from "Water (g/100g)". */
    private record Constituent(String name, String unit) {
    }

    /** Whether the ZIP entry is Ciqual's values table: how the package is told. */
    public static boolean isCiqual(ZipEntry entry) {
        String name = baseName(entry.getName()).toLowerCase(Locale.ROOT);
        return name.startsWith("compo_") && name.endsWith(".xml");
    }

    @Override
    public void read(Path file, Sink sink) throws Exception {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry alim = entry(zip, "alim_", true);
            ZipEntry groups = entry(zip, "alim_grp_", false);
            ZipEntry constituents = entry(zip, "const_", true);
            ZipEntry compo = entry(zip, "compo_", true);

            Map<String, String> groupNames = new HashMap<>();
            if (groups != null) {
                records(zip, groups, r -> {
                    String group = english(r, "alim_grp_nom_eng", "alim_grp_nom_fr");
                    String subgroup = english(r, "alim_ssgrp_nom_eng", "alim_ssgrp_nom_fr");
                    if (r.get("alim_grp_code") != null && group != null) {
                        groupNames.putIfAbsent(r.get("alim_grp_code"), group);
                        if (r.get("alim_ssgrp_code") != null && subgroup != null) {
                            groupNames.putIfAbsent(r.get("alim_ssgrp_code"), group + "/" + subgroup);
                        }
                    }
                });
            }
            Map<String, Constituent> constituentOf = new HashMap<>();
            Pattern header = Pattern.compile("^(.*?)\\s*\\(([^/()]+)/\\s*100\\s*g\\)\\s*$");
            records(zip, constituents, r -> {
                String name = english(r, "const_nom_eng", "const_nom_fr");
                if (r.get("const_code") != null && name != null) {
                    Matcher m = header.matcher(name);
                    constituentOf.put(r.get("const_code"), m.matches()
                            ? new Constituent(m.group(1), m.group(2).trim()) : new Constituent(name, ""));
                }
            });
            Map<String, Map<String, Double>> valuesOf = new HashMap<>();
            records(zip, compo, r -> {
                Double value = value(r.get("teneur"));
                if (r.get("alim_code") != null && r.get("const_code") != null && value != null) {
                    valuesOf.computeIfAbsent(r.get("alim_code"), f -> new HashMap<>()).put(r.get("const_code"), value);
                }
            });
            List<Map<String, String>> foods = new ArrayList<>();
            records(zip, alim, foods::add);
            for (Map<String, String> food : foods) {
                food(sink, food, groupNames, constituentOf, valuesOf.getOrDefault(food.get("alim_code"), Map.of()));
            }
        }
    }

    private static void food(Sink sink, Map<String, String> food, Map<String, String> groupNames,
                             Map<String, Constituent> constituentOf, Map<String, Double> byCode) throws Exception {
        String code = food.get("alim_code");
        String french = food.get("alim_nom_fr");
        String name = english(food, "alim_nom_eng", "alim_nom_fr");
        if (code == null || name == null) {
            sink.warn("A food without a code or a name was left out");
            sink.skipped();
            return;
        }
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        for (Map.Entry<String, Double> value : byCode.entrySet()) {
            Constituent constituent = constituentOf.getOrDefault(value.getKey(), new Constituent(value.getKey(), ""));
            Nutrient nutrient = DIRECT.get(value.getKey());
            if (nutrient == null) {
                if (!HANDLED.contains(value.getKey())) {
                    sink.unmapped(value.getKey() + " " + constituent.name() + " (" + constituent.unit() + ")");
                }
                continue;
            }
            put(sink, values, nutrient, value.getValue(), constituent, name, code);
        }
        if (!values.containsKey(Nutrient.ENERGY) && byCode.containsKey(ENERGY_KJ)) {
            values.put(Nutrient.ENERGY, byCode.get(ENERGY_KJ) / NutrientUnits.KJ_PER_KCAL);
        }
        // vitamin A as RAE from retinol and beta-carotene (the database has no RAE; alpha-carotene and beta-cryptoxanthin
        // are not in it, so a food rich in them, carrot or squash, comes out a little low)
        NutrientUnits.addVitaminA(values, null);
        // available carbohydrates; the catalog's are the total, fiber included (net carbs are computed)
        Double available = byCode.get(AVAILABLE_CARBS);
        if (available != null && values.containsKey(Nutrient.FIBER)) {
            values.put(Nutrient.CARBS, available + values.get(Nutrient.FIBER));
        }
        // salt is stored as sodium (salt / 2.5, g to mg), only where sodium itself is missing
        Double salt = byCode.get(SALT);
        if (!values.containsKey(Nutrient.SODIUM) && salt != null) {
            values.put(Nutrient.SODIUM, salt / 2.5 * 1000);
        }
        List<String> aliases = french != null && !french.equals(name) ? List.of(french) : List.of();
        String category = groupNames.get(food.get("alim_ssgrp_code"));
        if (category == null) {
            category = groupNames.get(food.get("alim_grp_code"));
        }
        sink.food(new ImportedFood(FoodSources.CIQUAL, code, name, aliases, category, null, List.of(), values));
    }

    private static void put(Sink sink, Map<Nutrient, Double> values, Nutrient nutrient, double amount,
                            Constituent constituent, String name, String code) {
        Double converted = NutrientUnits.convert(amount, constituent.unit(), nutrient);
        if (converted == null) {
            sink.warn("\"" + name + "\" (" + code + "): " + constituent.name() + ": unit \"" + constituent.unit()
                    + "\" is not " + nutrient.getUnit().getSymbol());
        } else {
            values.put(nutrient, converted);
        }
    }

    /** The English text of a record, the French one where it is missing; "-" is none. */
    private static String english(Map<String, String> record, String english, String french) {
        String value = record.get(english);
        if (value == null || value.equals("-")) {
            value = record.get(french);
        }
        return value == null || value.equals("-") ? null : value;
    }

    /** The table whose file name starts with the prefix (and no longer prefix of another table matches it). */
    private static ZipEntry entry(ZipFile zip, String prefix, boolean required) {
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = baseName(entry.getName()).toLowerCase(Locale.ROOT);
            boolean otherTable = prefix.equals("alim_") && name.startsWith("alim_grp_");
            if (!entry.isDirectory() && name.startsWith(prefix) && name.endsWith(".xml") && !otherTable) {
                return entry;
            }
        }
        if (required) {
            throw new IllegalArgumentException("not a Ciqual XML package: " + prefix + "*.xml is missing");
        }
        return null;
    }

    /** The records of a table, each a map of its fields (trimmed, entities resolved; empty ones left out). */
    private static void records(ZipFile zip, ZipEntry entry, Consumer<Map<String, String>> consumer) throws IOException {
        try (InputStream in = zip.getInputStream(entry);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, WINDOWS_1252))) {
            Map<String, String> record = null;
            String line;
            while ((line = reader.readLine()) != null) {
                if (START.matcher(line).matches()) {
                    record = new LinkedHashMap<>();
                    continue;
                }
                if (record == null) {
                    continue;
                }
                if (line.trim().startsWith("</") && !FIELD.matcher(line).matches()) {
                    consumer.accept(record);
                    record = null;
                    continue;
                }
                Matcher m = FIELD.matcher(line);
                if (m.matches()) {
                    String value = unescape(m.group(2).trim());
                    if (!value.isEmpty()) {
                        record.put(m.group(1).toLowerCase(Locale.ROOT), value);
                    }
                }
            }
        }
    }

    private static String unescape(String text) {
        return text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&amp;", "&");
    }

    private static String baseName(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    /** A value: a number with a decimal comma or point, 0 for traces or below a limit, {@code null} for "-". */
    static Double value(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.equals("traces") || t.startsWith("<")) {
            return 0.0;
        }
        if (!NUMBER.matcher(t).matches()) {
            return null;
        }
        return Double.parseDouble(t.replace(',', '.'));
    }
}
