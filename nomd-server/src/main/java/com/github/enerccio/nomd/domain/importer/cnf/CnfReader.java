package com.github.enerccio.nomd.domain.importer.cnf;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.usda.UsdaFood;
import com.github.enerccio.nomd.domain.importer.usda.UsdaNutrients;
import com.github.enerccio.nomd.domain.model.Portion;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads the Canadian Nutrient File 2015 of Health Canada: the ZIP of CSV files as downloaded ({@code cnf-fcen-csv.zip}),
 * twelve tables in Windows-1252 (UTF-8 is accepted too), joined on their ids. Read are FOOD NAME (the English and
 * French name, the food group), FOOD GROUP, NUTRIENT NAME (whose {@code NutrientCode} is the USDA nutrient number),
 * NUTRIENT AMOUNT (values per 100 g edible portion) and CONVERSION FACTOR with MEASURE NAME (portions: the factor times
 * 100 g). The nutrients are matched as USDA's ({@link UsdaNutrients}), since CNF took over its numbers.
 */
public class CnfReader implements FoodDatabaseReader {

    /** The table that tells a CNF download, the file name inside the ZIP. */
    public static final String NUTRIENT_AMOUNT = "NUTRIENT AMOUNT.csv";

    private static final String FOOD_URL = "https://food-nutrition.canada.ca/cnf-fce/serving-portion?id=%d";
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    @Override
    public void read(Path file, Sink sink) throws Exception {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Table foods = table(zip, "FOOD NAME.csv");
            Table amounts = table(zip, NUTRIENT_AMOUNT);
            Table nutrients = table(zip, "NUTRIENT NAME.csv");
            Table groups = optionalTable(zip, "FOOD GROUP.csv");
            Table factors = optionalTable(zip, "CONVERSION FACTOR.csv");
            Table measures = optionalTable(zip, "MEASURE NAME.csv");

            Map<String, String> groupNames = new HashMap<>();
            if (groups != null) {
                groups.rows(r -> groupNames.put(r.get("FoodGroupID"), r.get("FoodGroupName")));
            }
            Map<String, UsdaFood.Nutrient> nutrientOf = new HashMap<>();
            nutrients.rows(r -> {
                String id = r.get("NutrientID", "NutrientNameID");
                String code = r.get("NutrientCode");
                if (id != null && code != null) {
                    nutrientOf.put(id, new UsdaFood.Nutrient(null, code, r.get("NutrientName"), r.get("NutrientUnit", "Unit")));
                }
            });
            Map<String, String> measureNames = new HashMap<>();
            if (measures != null) {
                measures.rows(r -> measureNames.put(r.get("MeasureID"), r.get("MeasureDescription", "MeasureName")));
            }
            Map<String, List<Portion>> portions = new HashMap<>();
            if (factors != null) {
                factors.rows(r -> {
                    Double factor = number(r.get("ConversionFactorValue"));
                    String measure = measureNames.get(r.get("MeasureID"));
                    String food = r.get("FoodID");
                    if (food != null && factor != null && factor > 0 && measure != null) {
                        portions.computeIfAbsent(food, f -> new ArrayList<>())
                                .add(new Portion("m" + r.get("MeasureID"), measure, factor * 100));
                    }
                });
            }
            Map<String, List<UsdaFood.FoodNutrient>> valuesOf = new HashMap<>();
            amounts.rows(r -> {
                UsdaFood.Nutrient nutrient = nutrientOf.get(r.get("NutrientID", "NutrientNameID"));
                Double value = number(r.get("NutrientValue"));
                String food = r.get("FoodID");
                if (food != null && nutrient != null && value != null) {
                    valuesOf.computeIfAbsent(food, f -> new ArrayList<>()).add(new UsdaFood.FoodNutrient(nutrient, value));
                }
            });

            List<Map<String, String>> rows = new ArrayList<>();
            foods.rows(r -> rows.add(r.values()));
            for (Map<String, String> values : rows) {
                food(sink, new Row(values), groupNames, portions, valuesOf);
            }
        }
    }

    private static void food(Sink sink, Row row, Map<String, String> groupNames, Map<String, List<Portion>> portions,
                             Map<String, List<UsdaFood.FoodNutrient>> valuesOf) throws Exception {
        String id = row.get("FoodID");
        String name = row.get("FoodDescription");
        String french = row.get("FoodDescriptionF");
        if (name == null) {
            name = french;
        }
        if (id == null || name == null || number(id) == null) {
            sink.warn("A food without an id or a name was left out");
            sink.skipped();
            return;
        }
        UsdaNutrients.Values values = UsdaNutrients.map(valuesOf.getOrDefault(id, List.of()));
        values.unmapped().forEach(sink::unmapped);
        for (String problem : values.problems()) {
            sink.warn("\"" + name + "\" (" + id + "): " + problem);
        }
        List<String> aliases = french != null && !french.equals(name) ? List.of(french) : List.of();
        sink.food(new ImportedFood(FoodSources.CNF, id, name, aliases, groupNames.get(row.get("FoodGroupID")),
                FOOD_URL.formatted(Long.parseLong(id)), portions.getOrDefault(id, List.of()), values.values()));
    }

    /** Whether the ZIP has the tables of a CNF download. */
    public static boolean isCnf(ZipEntry entry) {
        return baseName(entry.getName()).equalsIgnoreCase(NUTRIENT_AMOUNT);
    }

    private static Table table(ZipFile zip, String name) throws IOException {
        Table table = optionalTable(zip, name);
        if (table == null) {
            throw new IllegalArgumentException("not a Canadian Nutrient File download: " + name + " is missing");
        }
        return table;
    }

    /** A table of the ZIP by its file name (in any folder, any case), {@code null} when it is missing. */
    private static Table optionalTable(ZipFile zip, String name) throws IOException {
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (!entry.isDirectory() && baseName(entry.getName()).equalsIgnoreCase(name)) {
                try (InputStream in = zip.getInputStream(entry)) {
                    return new Table(name, decode(in.readAllBytes()));
                }
            }
        }
        return null;
    }

    private static String baseName(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    /** UTF-8 when the bytes are valid UTF-8, else Windows-1252 (the download's own). */
    static String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, WINDOWS_1252);
        }
    }

    /** A non-negative number, {@code null} for an empty cell or anything else. */
    static Double number(String text) {
        if (text == null) {
            return null;
        }
        try {
            double value = Double.parseDouble(text.trim());
            return value < 0 || Double.isNaN(value) || Double.isInfinite(value) ? null : value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** A row by column name. */
    private record Row(Map<String, String> values) {

        /** The first of the names the row has a non-empty cell for. */
        String get(String... names) {
            for (String name : names) {
                String value = values.get(name.toLowerCase(Locale.ROOT));
                if (value != null && !value.isEmpty()) {
                    return value;
                }
            }
            return null;
        }
    }

    /** A CSV table: a header line, then rows (RFC 4180: quoted cells may hold commas, quotes and line breaks). */
    private record Table(String name, String text) {

        void rows(Consumer<Row> consumer) {
            List<String> header = new ArrayList<>();
            parse(text, cells -> {
                if (header.isEmpty()) {
                    for (String cell : cells) {
                        header.add(cell.replace("﻿", "").trim().toLowerCase(Locale.ROOT));
                    }
                    return;
                }
                Map<String, String> values = new LinkedHashMap<>();
                for (int i = 0; i < header.size() && i < cells.size(); i++) {
                    if (!header.get(i).isEmpty()) {
                        values.putIfAbsent(header.get(i), cells.get(i).trim());
                    }
                }
                consumer.accept(new Row(values));
            });
        }
    }

    /** Splits CSV text into rows of cells; blank lines are skipped. */
    static void parse(String text, Consumer<List<String>> row) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        boolean any = false;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < n && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
                any = true;
            } else if (c == ',') {
                cells.add(cell.toString());
                cell.setLength(0);
                any = true;
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n') {
                    i++;
                }
                if (any || !cell.isEmpty()) {
                    cells.add(cell.toString());
                    row.accept(cells);
                }
                cells = new ArrayList<>();
                cell.setLength(0);
                any = false;
            } else {
                cell.append(c);
                any = true;
            }
        }
        if (any || !cell.isEmpty()) {
            cells.add(cell.toString());
            row.accept(cells);
        }
    }
}
