package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.loc.NM_L;

import java.nio.file.Path;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Imports the download of one of the supported food databases ({@link FoodDatabase}) into its file of the reference
 * store: one copy for every user of the server, imported only by administrators. The administrator picks the database; a file of another
 * database, or of none, is refused before anything is written ({@link WrongFileException}). The databases:
 * <ul>
 *     <li>USDA FoodData Central JSON (Foundation Foods, SR Legacy or FNDDS; the ZIP as downloaded or the JSON inside
 *     it): sources {@code usda-foundation}, {@code usda-sr-legacy}, {@code usda-fndds}, the FDC id as the source id.</li>
 *     <li>Bundeslebensmittelschlüssel 4.0 (the XLSX main file, German or English edition): source {@code bls}, the BLS
 *     code as the source id.</li>
 *     <li>NutriDatabáze.cz (the CSV data export): source {@code nutridatabaze}, the food code as the source id.</li>
 *     <li>Fineli (the ZIP of CSV tables): source {@code fineli}, the FOODID as the source id.</li>
 *     <li>Canadian Nutrient File 2015 (the ZIP of CSV tables): source {@code cnf}, the FoodID as the source id.</li>
 *     <li>Swiss Food Composition Database (the XLSX): source {@code swiss}, its ID as the source id.</li>
 *     <li>Swedish Food Agency food database (the whole-database XLSX export): source {@code swedish}, the food number
 *     as the source id.</li>
 *     <li>Standard Tables of Food Composition in Japan (the main table's XLSX): source {@code mext}, the food number
 *     as the source id.</li>
 *     <li>Ciqual (the ZIP of XML tables): source {@code ciqual}, the alim_code as the source id.</li>
 *     <li>CoFID (the XLSX workbook): source {@code cofid}, the food code as the source id.</li>
 *     <li>USDA FoodData Central Branded Foods (the JSON ZIP): source {@code usda-branded}, the FDC id as the source id.</li>
 *     <li>Open Food Facts (the CSV export): source {@code off}, the barcode as the source id.</li>
 * </ul>
 * Values are per 100 g. Importing a file again (a newer release) replaces the database's file and refreshes the copies
 * of its foods that are in use, so the diary entries and recipes that use them follow. Whether a database's licence allows the server's use of it is the
 * administrator's matter (see {@code DESIGN.md}, Food database).
 */
public interface FoodDatabaseImportService {

    /**
     * @param foods     foods imported
     * @param refreshed cached foods (used by someone) refreshed from the new release
     * @param skipped   foods left out (no id or name, an id twice)
     * @param warnings what the catalog lacks and other things to look at
     */
    record Result(int foods, int refreshed, int skipped, List<String> warnings) {
    }

    /** The file is not a download of the chosen database. */
    class WrongFileException extends IllegalArgumentException {

        private final FoodDatabase expected;
        private final NM_L found;

        /**
         * @param found what the file looks like instead (a database's or a format's label), {@code null} when it is
         *              nothing nomd knows
         */
        public WrongFileException(FoodDatabase expected, NM_L found) {
            super("not a download of " + expected + (found == null ? "" : ": it looks like " + found));
            this.expected = expected;
            this.found = found;
        }

        public FoodDatabase getExpected() {
            return expected;
        }

        public NM_L getFound() {
            return found;
        }
    }

    /**
     * Imports one file of the database; administrators only. One import runs at a time.
     *
     * @param progress told the number of foods read so far, every so often; may be {@code null}
     * @throws WrongFileException       when the file is not a download of the database
     * @throws IllegalArgumentException when the file is broken or holds no foods
     * @throws IllegalStateException    when an import is already running
     * @throws SecurityException        when the user is not an administrator
     */
    Result importFile(FoodDatabase database, Path file, IntConsumer progress) throws Exception;

    /**
     * Imports one file of the database for the server's own schedule ({@code FoodDatabaseSyncService}), which runs
     * without a user; as {@link #importFile}, but refused within a user's session.
     *
     * @throws SecurityException when called within a user's session
     */
    Result importScheduled(FoodDatabase database, Path file, IntConsumer progress) throws Exception;

    /** Whether an import runs now. */
    boolean isRunning();

}
