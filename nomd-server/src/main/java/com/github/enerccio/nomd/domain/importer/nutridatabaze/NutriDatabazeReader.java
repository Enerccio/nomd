package com.github.enerccio.nomd.domain.importer.nutridatabaze;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the data export of NutriDatabáze.cz (ÚZEI, the Czech food composition database; the free "basic package" a
 * registered user downloads): a semicolon separated CSV in Windows-1250 (UTF-8 is accepted too), one row per food, the
 * food code, the Czech, English and scientific name, the edible share and conversion factors, then about 15
 * components headed {@code CODE [unit]} (EuroFIR codes: "ENERC [kcal]", "CHOT [g]", "NA [mg]"). Values are per 100 g;
 * "-" is unknown; decimal points, now and then a comma.
 */
public class NutriDatabazeReader implements FoodDatabaseReader {

    /** The first column of the header: how the format is recognized. */
    public static final String FIRST_COLUMN = "OrigFdCd";

    private static final Pattern VALUE_HEADER = Pattern.compile("^(\\S+)\\s*\\[([^\\]]+)\\]$");
    private static final Pattern NUMBER = Pattern.compile("^-?\\d+(?:[.,]\\d+)?$");
    private static final Charset WINDOWS_1250 = Charset.forName("windows-1250");

    /** The components taken as they are. Total carbohydrates (CHOT) include fiber, as the catalog's do. */
    private static final Map<String, Nutrient> DIRECT = Map.ofEntries(
            Map.entry("FAT", Nutrient.FAT),
            Map.entry("FASAT", Nutrient.SATURATED),
            Map.entry("FAMS", Nutrient.MONOUNSATURATED),
            Map.entry("FAPU", Nutrient.POLYUNSATURATED),
            Map.entry("FATRN", Nutrient.TRANS),
            Map.entry("CHOT", Nutrient.CARBS),
            Map.entry("SUGAR", Nutrient.SUGARS),
            Map.entry("FIBT", Nutrient.FIBER),
            Map.entry("PROT", Nutrient.PROTEIN),
            Map.entry("ASH", Nutrient.ASH),
            Map.entry("NA", Nutrient.SODIUM),
            Map.entry("WATER", Nutrient.WATER));

    /** Available carbohydrates (CHOT without fiber), and salt: used otherwise, not reported as missing. */
    private static final Set<String> HANDLED = Set.of("CHO", "NACL");

    private record Column(int index, String code, String unit) {
    }

    @Override
    public void read(Path file, Sink sink) throws Exception {
        String text = decode(Files.readAllBytes(file));
        List<String> lines = text.lines().filter(l -> !l.isBlank()).toList();
        if (lines.isEmpty() || !strip(lines.getFirst()).startsWith(FIRST_COLUMN)) {
            throw new IllegalArgumentException("not a NutriDatabáze export: the first column is not " + FIRST_COLUMN);
        }
        List<String> header = split(strip(lines.getFirst()));
        int code = header.indexOf(FIRST_COLUMN);
        int czech = header.indexOf("OrigFdNm");
        int english = header.indexOf("EngFdNam");
        List<Column> columns = new ArrayList<>();
        for (int i = 0; i < header.size(); i++) {
            Matcher m = VALUE_HEADER.matcher(header.get(i));
            if (m.matches()) {
                columns.add(new Column(i, m.group(1), m.group(2).trim()));
            }
        }
        if (czech < 0 || english < 0 || columns.size() < 5) {
            throw new IllegalArgumentException("not a NutriDatabáze export: names or components are missing in the header");
        }
        for (int row = 1; row < lines.size(); row++) {
            List<String> cells = split(lines.get(row));
            food(sink, row + 1, cell(cells, code), cell(cells, czech), cell(cells, english), cells, columns);
        }
    }

    private static void food(Sink sink, int line, String code, String czech, String english, List<String> cells,
                             List<Column> columns) throws Exception {
        String name = english != null ? english : czech;
        if (code == null || name == null) {
            sink.warn("Line " + line + ": a food without a code or a name was left out");
            sink.skipped();
            return;
        }
        Map<String, Double> byCode = new HashMap<>();
        Map<String, Column> columnOf = new HashMap<>();
        for (Column column : columns) {
            Double value = value(cell(cells, column.index()));
            if (value != null) {
                // the first of a code wins: energy comes in kJ and kcal, the kcal column is looked up by its unit below
                byCode.putIfAbsent(column.code() + " " + column.unit(), value);
                columnOf.putIfAbsent(column.code() + " " + column.unit(), column);
                byCode.putIfAbsent(column.code(), value);
                columnOf.putIfAbsent(column.code(), column);
            }
        }
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        for (Column column : columns) {
            Double value = byCode.get(column.code() + " " + column.unit());
            if (value == null || column.code().equals("ENERC")) {
                continue;
            }
            Nutrient nutrient = DIRECT.get(column.code());
            if (nutrient == null) {
                if (!HANDLED.contains(column.code())) {
                    sink.unmapped(column.code() + " [" + column.unit() + "]");
                }
                continue;
            }
            put(sink, values, nutrient, value, column.unit(), name, code);
        }
        // energy: the kcal column, the kJ one where kcal is missing
        Double kcal = byCode.get("ENERC kcal");
        Double kj = byCode.get("ENERC kJ");
        if (kcal != null) {
            values.put(Nutrient.ENERGY, kcal);
        } else if (kj != null) {
            values.put(Nutrient.ENERGY, kj / NutrientUnits.KJ_PER_KCAL);
        }
        // salt is stored as sodium (salt / 2.5), only where sodium itself is missing
        Double salt = byCode.get("NACL");
        if (!values.containsKey(Nutrient.SODIUM) && salt != null) {
            Double sodium = NutrientUnits.convert(salt / 2.5, columnOf.get("NACL").unit(), Nutrient.SODIUM);
            if (sodium != null) {
                values.put(Nutrient.SODIUM, sodium);
            }
        }
        List<String> aliases = czech != null && !czech.equals(name) ? List.of(czech) : List.of();
        sink.food(new ImportedFood(FoodSources.NUTRIDATABAZE, code, name, aliases, null, null, List.of(), values));
    }

    private static void put(Sink sink, Map<Nutrient, Double> values, Nutrient nutrient, double amount, String unit,
                            String name, String code) {
        Double converted = NutrientUnits.convert(amount, unit, nutrient);
        if (converted == null) {
            sink.warn("\"" + name + "\" (" + code + "): unit \"" + unit + "\" is not " + nutrient.getUnit().getSymbol());
        } else {
            values.put(nutrient, converted);
        }
    }

    /** UTF-8 when the bytes are valid UTF-8, else Windows-1250 (the export's own). */
    static String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, WINDOWS_1250);
        }
    }

    /** The cells of a line, trimmed, non-breaking spaces as spaces. Names hold no semicolons in the export. */
    private static List<String> split(String line) {
        List<String> cells = new ArrayList<>();
        for (String cell : line.split(";", -1)) {
            cells.add(cell.replace(' ', ' ').trim());
        }
        return cells;
    }

    private static String cell(List<String> cells, int index) {
        if (index < 0 || index >= cells.size()) {
            return null;
        }
        String value = cells.get(index);
        return value.isEmpty() ? null : value;
    }

    private static String strip(String line) {
        return line.startsWith("﻿") ? line.substring(1) : line;
    }

    /** A number (decimal point or comma), {@code null} for "-", empty or anything else. */
    static Double value(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (!NUMBER.matcher(t).matches()) {
            return null;
        }
        double value = Double.parseDouble(t.replace(',', '.'));
        return value < 0 ? null : value;
    }
}
