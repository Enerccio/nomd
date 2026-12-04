package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * The food databases an administrator can import as shared foods, each from its own download (Admin → Food databases).
 * The administrator picks the database and uploads its file; a file of another database is refused.
 */
public enum FoodDatabase {

    USDA_FOUNDATION(FoodSources.USDA_FOUNDATION, Format.USDA_JSON, "https://fdc.nal.usda.gov/download-datasets",
            NM_L.ENUM_FOOD_DATABASE_USDA_FOUNDATION, NM_L.MSG_FOOD_DATABASE_USDA_FOUNDATION),
    USDA_SR_LEGACY(FoodSources.USDA_SR_LEGACY, Format.USDA_JSON, "https://fdc.nal.usda.gov/download-datasets",
            NM_L.ENUM_FOOD_DATABASE_USDA_SR_LEGACY, NM_L.MSG_FOOD_DATABASE_USDA_SR_LEGACY),
    USDA_FNDDS(FoodSources.USDA_FNDDS, Format.USDA_JSON, "https://fdc.nal.usda.gov/download-datasets",
            NM_L.ENUM_FOOD_DATABASE_USDA_FNDDS, NM_L.MSG_FOOD_DATABASE_USDA_FNDDS),
    BLS(FoodSources.BLS, Format.BLS_XLSX, "https://doi.org/10.25826/Data20251217-134202-0",
            NM_L.ENUM_FOOD_DATABASE_BLS, NM_L.MSG_FOOD_DATABASE_BLS),
    NUTRIDATABAZE(FoodSources.NUTRIDATABAZE, Format.NUTRIDATABAZE_CSV, "https://www.nutridatabaze.cz/data-ke-stazeni/",
            NM_L.ENUM_FOOD_DATABASE_NUTRIDATABAZE, NM_L.MSG_FOOD_DATABASE_NUTRIDATABAZE),
    CNF(FoodSources.CNF, Format.CNF_CSV,
            "https://www.canada.ca/en/health-canada/services/food-nutrition/healthy-eating/nutrient-data/canadian-nutrient-file-2015-download-files.html",
            NM_L.ENUM_FOOD_DATABASE_CNF, NM_L.MSG_FOOD_DATABASE_CNF),
    SWISS(FoodSources.SWISS, Format.SWISS_XLSX, "https://naehrwertdaten.ch/en/downloads/",
            NM_L.ENUM_FOOD_DATABASE_SWISS, NM_L.MSG_FOOD_DATABASE_SWISS),
    SWEDISH(FoodSources.SWEDISH, Format.SWEDISH_XLSX, "https://soknaringsinnehall.livsmedelsverket.se/",
            NM_L.ENUM_FOOD_DATABASE_SWEDISH, NM_L.MSG_FOOD_DATABASE_SWEDISH),
    JAPAN(FoodSources.MEXT, Format.JAPAN_XLSX, "https://www.mext.go.jp/a_menu/syokuhinseibun/mext_00001.html",
            NM_L.ENUM_FOOD_DATABASE_JAPAN, NM_L.MSG_FOOD_DATABASE_JAPAN),
    CIQUAL(FoodSources.CIQUAL, Format.CIQUAL_XML, "https://ciqual.anses.fr/#/cms/telechargement/node/20",
            NM_L.ENUM_FOOD_DATABASE_CIQUAL, NM_L.MSG_FOOD_DATABASE_CIQUAL),
    COFID(FoodSources.COFID, Format.COFID_XLSX,
            "https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid",
            NM_L.ENUM_FOOD_DATABASE_COFID, NM_L.MSG_FOOD_DATABASE_COFID),
    FINELI(FoodSources.FINELI, Format.FINELI_CSV, "https://fineli.fi/fineli/en/avoin-data",
            NM_L.ENUM_FOOD_DATABASE_FINELI, NM_L.MSG_FOOD_DATABASE_FINELI),
    USDA_BRANDED(FoodSources.USDA_BRANDED, Format.USDA_JSON, "https://fdc.nal.usda.gov/download-datasets",
            NM_L.ENUM_FOOD_DATABASE_USDA_BRANDED, NM_L.MSG_FOOD_DATABASE_USDA_BRANDED),
    OPEN_FOOD_FACTS(FoodSources.OPEN_FOOD_FACTS, Format.OFF_CSV, "https://world.openfoodfacts.org/data",
            NM_L.ENUM_FOOD_DATABASE_OPEN_FOOD_FACTS, NM_L.MSG_FOOD_DATABASE_OPEN_FOOD_FACTS);

    /** The kinds of file the databases come in. */
    public enum Format {
        /** FoodData Central's JSON, or the ZIP with it. */
        USDA_JSON(NM_L.ENUM_FOOD_DATABASE_FORMAT_USDA_JSON),
        /** An XLSX workbook in BLS's layout. */
        BLS_XLSX(NM_L.ENUM_FOOD_DATABASE_FORMAT_BLS_XLSX),
        /** NutriDatabáze's CSV export. */
        NUTRIDATABAZE_CSV(NM_L.ENUM_FOOD_DATABASE_FORMAT_NUTRIDATABAZE_CSV),
        /** The Canadian Nutrient File's ZIP of CSV tables. */
        CNF_CSV(NM_L.ENUM_FOOD_DATABASE_FORMAT_CNF_CSV),
        /** The Swiss database's XLSX workbook. */
        SWISS_XLSX(NM_L.ENUM_FOOD_DATABASE_FORMAT_SWISS_XLSX),
        /** The Swedish database's whole-database XLSX export. */
        SWEDISH_XLSX(NM_L.ENUM_FOOD_DATABASE_FORMAT_SWEDISH_XLSX),
        /** The Japanese main table's XLSX. */
        JAPAN_XLSX(NM_L.ENUM_FOOD_DATABASE_FORMAT_JAPAN_XLSX),
        /** Ciqual's ZIP of XML tables. */
        CIQUAL_XML(NM_L.ENUM_FOOD_DATABASE_FORMAT_CIQUAL_XML),
        /** CoFID's XLSX workbook. */
        COFID_XLSX(NM_L.ENUM_FOOD_DATABASE_FORMAT_COFID_XLSX),
        /** Fineli's ZIP of CSV tables. */
        FINELI_CSV(NM_L.ENUM_FOOD_DATABASE_FORMAT_FINELI_CSV),
        /** Open Food Facts' CSV export (gzip or unpacked). */
        OFF_CSV(NM_L.ENUM_FOOD_DATABASE_FORMAT_OFF_CSV);

        private final NM_L label;

        Format(NM_L label) {
            this.label = label;
        }

        /** What a file of this kind is, for "it looks like ...". */
        public NM_L getLabel() {
            return label;
        }
    }

    /**
     * Whether an administrator may translate the database's names (Admin → Food databases): the generic tables, not
     * the branded products, whose names are product names (and of which there are millions).
     */
    public boolean isTranslatable() {
        return this != USDA_BRANDED && this != OPEN_FOOD_FACTS;
    }

    private final String source;
    private final Format format;
    private final String downloadUrl;
    private final NM_L label;
    private final NM_L description;

    FoodDatabase(String source, Format format, String downloadUrl, NM_L label, NM_L description) {
        this.source = source;
        this.format = format;
        this.downloadUrl = downloadUrl;
        this.label = label;
        this.description = description;
    }

    /** The source code of its foods ({@link FoodSources}). */
    public String getSource() {
        return source;
    }

    public Format getFormat() {
        return format;
    }

    /** Where the administrator downloads the file. */
    public String getDownloadUrl() {
        return downloadUrl;
    }

    public NM_L getLabel() {
        return label;
    }

    /** What it is, which file to upload and its licence. */
    public NM_L getDescription() {
        return description;
    }

    /** The database of a source code, {@code null} for a source that is not one. */
    public static FoodDatabase ofSource(String source) {
        for (FoodDatabase database : values()) {
            if (database.source.equals(source)) {
                return database;
            }
        }
        return null;
    }
}
