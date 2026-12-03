package com.github.enerccio.nomd.domain.importer.bls;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the main file of the Bundeslebensmittelschlüssel 4.0 ({@code BLS_4_0_Daten_2025_DE.xlsx}, Max Rubner-Institut,
 * CC BY 4.0): one row per food, the BLS code, the German and the English name, then three columns per component
 * (value, origin, reference). A value column is headed {@code CODE Name (explanation) [unit/100g]}; the others are
 * left out. Values are per 100 g of the edible part. The sheet (about 3 million cells) is read as a stream.
 * <p>
 * Values: "-" or empty is unknown; "TR" (trace) and "&lt;LOQ" / "&lt;LOD" (below the limit of quantification or
 * detection) are 0. Text numbers may have a decimal comma.
 */
public class BlsReader implements FoodDatabaseReader {

    /** "ENERCC Energie (Kilokalorien) [kcal/100g]": the code and the unit. */
    private static final Pattern VALUE_HEADER = Pattern.compile("^(\\S+)\\s+(.*?)\\s*\\[([^/\\]]+)/\\s*100\\s*g\\]\\s*$");
    private static final Pattern NUMBER = Pattern.compile("^-?\\d+(?:[.,]\\d+)?(?:[eE][-+]?\\d+)?$");

    private record Column(String code, String name, String unit) {
    }

    @Override
    public void read(Path file, Sink sink) throws Exception {
        try (OPCPackage pkg = OPCPackage.open(file.toFile(), PackageAccess.READ)) {
            XSSFReader reader = new XSSFReader(pkg);
            ReadOnlySharedStringsTable strings = new ReadOnlySharedStringsTable(pkg);
            StylesTable styles = reader.getStylesTable();
            Iterator<InputStream> sheets = reader.getSheetsData();
            if (!sheets.hasNext()) {
                throw new IllegalArgumentException("the workbook has no sheet");
            }
            Rows rows = new Rows(sink);
            try (InputStream sheet = sheets.next()) {
                XMLReader parser = XMLHelper.newXMLReader();
                parser.setContentHandler(new XSSFSheetXMLHandler(styles, null, strings, rows, new RawNumbers(), false));
                parser.parse(new InputSource(sheet));
            } catch (SAXException e) {
                if (e.getCause() instanceof Exception cause) {
                    throw cause;
                }
                throw e;
            } catch (IllegalStateException e) {
                // a checked exception of the sink, carried out of the SAX callbacks
                if (e.getCause() instanceof Exception cause) {
                    throw cause;
                }
                throw e;
            }
            if (rows.columns == null) {
                throw new IllegalArgumentException("not a BLS 4.0 file: no header row with nutrient columns");
            }
        } catch (org.apache.poi.openxml4j.exceptions.InvalidFormatException | org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException e) {
            throw new IllegalArgumentException("not an XLSX file: " + e.getMessage(), e);
        }
    }

    /** Numbers as stored, not as the cell's format shows them (a format may round). */
    private static final class RawNumbers extends DataFormatter {
        RawNumbers() {
            super(Locale.ROOT);
        }

        @Override
        public String formatRawCellContents(double value, int formatIndex, String formatString) {
            return Double.toString(value);
        }

        @Override
        public String formatRawCellContents(double value, int formatIndex, String formatString, boolean use1904Windowing) {
            return Double.toString(value);
        }
    }

    /** The rows of the sheet: the first is the header, the others foods. */
    private static final class Rows implements XSSFSheetXMLHandler.SheetContentsHandler {
        final Sink sink;
        Map<Integer, Column> columns;
        final Map<Integer, String> cells = new HashMap<>();
        int row;

        Rows(Sink sink) {
            this.sink = sink;
        }

        @Override
        public void startRow(int rowNum) {
            row = rowNum;
            cells.clear();
        }

        @Override
        public void cell(String reference, String value, XSSFComment comment) {
            if (reference != null && value != null) {
                cells.put((int) new CellReference(reference).getCol(), value);
            }
        }

        @Override
        public void endRow(int rowNum) {
            try {
                if (columns == null) {
                    header();
                } else {
                    food();
                }
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                // out through the SAX parser, unwrapped in read()
                throw new IllegalStateException(e);
            }
        }

        private void header() {
            Map<Integer, Column> found = new HashMap<>();
            for (Map.Entry<Integer, String> cell : cells.entrySet()) {
                Matcher m = VALUE_HEADER.matcher(cell.getValue().trim());
                if (cell.getKey() >= 3 && m.matches()) {
                    found.put(cell.getKey(), new Column(m.group(1), m.group(2), m.group(3).trim()));
                }
            }
            if (found.size() < 10) {
                throw new IllegalArgumentException("not a BLS 4.0 file: the first row has no nutrient columns ("
                        + "expected headers like \"ENERCC Energie (Kilokalorien) [kcal/100g]\")");
            }
            columns = found;
        }

        private void food() throws Exception {
            String code = text(0);
            String german = text(1);
            String english = text(2);
            if (code == null && german == null && english == null) {
                return;
            }
            String name = english != null ? english : german;
            if (code == null || name == null) {
                sink.warn("Row " + (row + 1) + ": a food without a BLS code or a name was left out");
                sink.skipped();
                return;
            }
            Map<String, Double> byCode = new HashMap<>();
            Map<String, Column> columnOf = new HashMap<>();
            for (Map.Entry<Integer, Column> column : columns.entrySet()) {
                Double value = value(cells.get(column.getKey()));
                if (value != null) {
                    byCode.put(column.getValue().code(), value);
                    columnOf.put(column.getValue().code(), column.getValue());
                }
            }
            Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
            for (Map.Entry<String, Double> value : byCode.entrySet()) {
                Column column = columnOf.get(value.getKey());
                Nutrient nutrient = BlsNutrients.DIRECT.get(value.getKey());
                if (nutrient == null) {
                    if (!BlsNutrients.HANDLED.contains(value.getKey())) {
                        sink.unmapped(value.getKey() + " " + column.name());
                    }
                    continue;
                }
                put(values, nutrient, value.getValue(), column, name, code);
            }
            if (!values.containsKey(Nutrient.ENERGY) && byCode.containsKey(BlsNutrients.ENERGY_KJ)) {
                put(values, Nutrient.ENERGY, byCode.get(BlsNutrients.ENERGY_KJ), columnOf.get(BlsNutrients.ENERGY_KJ), name, code);
            }
            // BLS gives available carbohydrates; the catalog's are the total, fiber included (net carbs are computed)
            Double available = byCode.get(BlsNutrients.AVAILABLE_CARBS);
            if (available != null && values.containsKey(Nutrient.FIBER)) {
                Column column = columnOf.get(BlsNutrients.AVAILABLE_CARBS);
                Double grams = NutrientUnits.convert(available, column.unit(), Nutrient.CARBS);
                if (grams != null) {
                    values.put(Nutrient.CARBS, grams + values.get(Nutrient.FIBER));
                }
            }
            List<String> aliases = new ArrayList<>();
            if (german != null && !german.equals(name)) {
                aliases.add(german);
            }
            sink.food(new ImportedFood(FoodSources.BLS, code, name, aliases, null, null, List.of(), values));
        }

        private void put(Map<Nutrient, Double> values, Nutrient nutrient, double amount, Column column, String name, String code) {
            Double converted = NutrientUnits.convert(amount, column.unit(), nutrient);
            if (converted == null) {
                sink.warn("\"" + name + "\" (" + code + "): " + column.code() + ": unit \"" + column.unit() + "\" is not "
                        + nutrient.getUnit().getSymbol());
            } else {
                values.put(nutrient, converted);
            }
        }

        private String text(int column) {
            String value = cells.get(column);
            return value == null || value.isBlank() ? null : value.trim();
        }

        @Override
        public void headerFooter(String text, boolean isHeader, String tagName) {
        }
    }

    /** The value of a cell: a number, 0 for trace or below a limit, {@code null} for missing or unreadable. */
    static Double value(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.isEmpty() || t.equals("-")) {
            return null;
        }
        String upper = t.toUpperCase(Locale.ROOT);
        if (upper.equals("TR") || upper.startsWith("<LOQ") || upper.startsWith("<LOD")) {
            return 0.0;
        }
        if (!NUMBER.matcher(t).matches()) {
            return null;
        }
        double value = Double.parseDouble(t.replace(',', '.'));
        return value < 0 || Double.isNaN(value) || Double.isInfinite(value) ? null : value;
    }
}
