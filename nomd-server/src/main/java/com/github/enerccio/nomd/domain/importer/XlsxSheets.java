package com.github.enerccio.nomd.domain.importer;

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
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the sheets of an XLSX workbook as a stream of rows (POI's event model: a sheet of millions of cells does not
 * become objects). Numbers come as stored, not as the cell's format shows them (a format may round).
 */
public final class XlsxSheets {

    /** Gets the rows, sheet after sheet. */
    public interface RowHandler {
        /** A sheet starts, before its rows (also for a sheet without any). */
        default void sheet(int sheet, String name) throws Exception {
        }

        /**
         * @param sheet the sheet's index, from 0
         * @param name  the sheet's name
         * @param row   the row's index, from 0
         * @param cells the cells that have a value, by column index from 0; reused for the next row
         */
        void row(int sheet, String name, int row, Map<Integer, String> cells) throws Exception;
    }

    private XlsxSheets() {
    }

    /**
     * Reads every sheet of the workbook.
     *
     * @throws IllegalArgumentException when the file is not an XLSX workbook; the handler's own exceptions come out as
     *                                  they are
     */
    public static void read(Path file, RowHandler handler) throws Exception {
        try (OPCPackage pkg = OPCPackage.open(file.toFile(), PackageAccess.READ)) {
            XSSFReader reader = new XSSFReader(pkg);
            ReadOnlySharedStringsTable strings = new ReadOnlySharedStringsTable(pkg);
            StylesTable styles = reader.getStylesTable();
            XSSFReader.SheetIterator sheets = (XSSFReader.SheetIterator) reader.getSheetsData();
            int index = 0;
            while (sheets.hasNext()) {
                try (InputStream sheet = sheets.next()) {
                    handler.sheet(index, sheets.getSheetName());
                    Rows rows = new Rows(handler, index, sheets.getSheetName());
                    XMLReader parser = XMLHelper.newXMLReader();
                    parser.setContentHandler(new XSSFSheetXMLHandler(styles, null, strings, rows, new RawNumbers(), false));
                    parser.parse(new InputSource(sheet));
                } catch (SAXException e) {
                    if (e.getCause() instanceof Exception cause) {
                        throw cause;
                    }
                    throw e;
                } catch (Carried e) {
                    throw (Exception) e.getCause();
                }
                index++;
            }
        } catch (org.apache.poi.openxml4j.exceptions.InvalidFormatException | org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException e) {
            throw new IllegalArgumentException("not an XLSX file: " + e.getMessage(), e);
        }
    }

    /** A handler's exception, carried out of the SAX callbacks. */
    private static final class Carried extends RuntimeException {
        Carried(Exception cause) {
            super(cause);
        }
    }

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

    private static final class Rows implements XSSFSheetXMLHandler.SheetContentsHandler {
        final RowHandler handler;
        final int sheet;
        final String name;
        final Map<Integer, String> cells = new HashMap<>();

        Rows(RowHandler handler, int sheet, String name) {
            this.handler = handler;
            this.sheet = sheet;
            this.name = name;
        }

        @Override
        public void startRow(int rowNum) {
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
                handler.row(sheet, name, rowNum, cells);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new Carried(e);
            }
        }

        @Override
        public void headerFooter(String text, boolean isHeader, String tagName) {
        }
    }
}
