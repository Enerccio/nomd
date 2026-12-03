package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The import of the Bundeslebensmittelschlüssel 4.0 main file, on a made-up workbook of its layout: the code, the
 * German and the English name, then value, origin and reference columns per component.
 */
class BlsImportTest extends NomdTestBase {

    /** The components of the made-up file, as BLS heads its value columns. */
    private static final List<String> HEADERS = List.of(
            "ENERCJ Energie (Kilojoule) [kJ/100g]",
            "ENERCC Energie (Kilokalorien) [kcal/100g]",
            "PROT625 Protein (Nx6,25) [g/100g]",
            "FAT Fett [g/100g]",
            "CHO Kohlenhydrate, verfügbar [g/100g]",
            "FIBT Ballaststoffe, gesamt [g/100g]",
            "SUGAR Zucker, gesamt [g/100g]",
            "VITD Vitamin D [µg/100g]",
            "VITB6 Vitamin B6 [µg/100g]",
            "CU Kupfer [µg/100g]",
            "NA Natrium [mg/100g]",
            "RETOL Retinol [µg/100g]",
            "FAX Fettsäuren, sonstige [g/100g]",
            "NACL Salz (Natriumchlorid) [g/100g]",
            "CYSTE Cystein [g/100g]");

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    @Test
    void foodsAreSharedWithConvertedValues() throws Exception {
        loginAdmin();
        Path file = workbook("bls.xlsx", true, List.of(
                // code, German, English, then one value per header
                List.of("X910001", "Testquark mager", "Test quark, low fat",
                        280.0, 66.0, 12.0, 0.3, 3.5, 0.5, "0,1", 90.0, 25.0, 40.0, "TR", "-", 0.1, 0.1, 0.08),
                List.of("X910002", "Testöl", "",
                        3700.0, "-", 0.0, 100.0, 0.0, "-", 0.0, "<LOD or <LOQ", "-", "-", 0.0, 0.0, 1.0, 0.0, "-")));

        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.BLS, file, null);

        assertThat(result.foods()).isEqualTo(2);
        assertThat(result.warnings()).anyMatch(w -> w.startsWith("Not in nomd's catalog: FAX "));
        assertThat(result.warnings()).noneMatch(w -> w.contains("NACL") || w.contains("ENERCJ") || w.contains(" CHO "));

        Food quark = foodService.findSharedBySource(FoodSources.BLS, "X910001");
        assertThat(quark.isShared()).isTrue();
        assertThat(quark.getName()).isEqualTo("Test quark, low fat");
        assertThat(quark.getAliases()).containsExactly("Testquark mager");
        assertThat(quark.getProvenance()).isEqualTo(Provenance.DATABASE);
        Map<Nutrient, Double> values = foodService.getNutrients(quark);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(66.0);
        assertThat(values.get(Nutrient.PROTEIN)).isEqualTo(12.0);
        // available carbohydrates and fiber: the catalog's total
        assertThat(values.get(Nutrient.CARBS)).isCloseTo(4.0, within(1e-9));
        assertThat(values.get(Nutrient.FIBER)).isEqualTo(0.5);
        // a decimal comma in a text cell
        assertThat(values.get(Nutrient.SUGARS)).isCloseTo(0.1, within(1e-9));
        // µg to IU, µg to mg
        assertThat(values.get(Nutrient.VITAMIN_D)).isCloseTo(3600.0, within(1e-9));
        assertThat(values.get(Nutrient.VITAMIN_B6)).isCloseTo(0.025, within(1e-12));
        assertThat(values.get(Nutrient.COPPER)).isCloseTo(0.04, within(1e-12));
        // trace is 0, "-" is unknown
        assertThat(values.get(Nutrient.SODIUM)).isZero();
        assertThat(values).doesNotContainKey(Nutrient.RETINOL);
        // the file's code for cysteine
        assertThat(values.get(Nutrient.CYSTINE)).isEqualTo(0.08);

        Food oil = foodService.findSharedBySource(FoodSources.BLS, "X910002");
        // no English name: the German one, and no alias
        assertThat(oil.getName()).isEqualTo("Testöl");
        assertThat(oil.getAliases()).isEmpty();
        Map<Nutrient, Double> oilValues = foodService.getNutrients(oil);
        // no kcal: from kJ
        assertThat(oilValues.get(Nutrient.ENERGY)).isCloseTo(3700 / 4.184, within(1e-9));
        // no fiber: the total carbohydrates are unknown
        assertThat(oilValues).doesNotContainKey(Nutrient.CARBS);
        // below the limit of detection or quantification is 0
        assertThat(oilValues.get(Nutrient.VITAMIN_D)).isZero();
    }

    @Test
    void importingAgainUpdates() throws Exception {
        loginAdmin();
        List<Object> row = List.of("X910011", "Testbrot", "Test bread",
                1000.0, 240.0, 8.0, 1.0, 45.0, 6.0, 3.0, "-", "-", "-", 500.0, "-", "-", 1.25, "-");
        importService.importFile(FoodDatabase.BLS, workbook("a.xlsx", true, List.of(row)), null);
        Food bread = foodService.findSharedBySource(FoodSources.BLS, "X910011");

        List<Object> changed = new java.util.ArrayList<>(row);
        changed.set(2, "Test bread, rye");
        changed.set(5, 9.0);
        FoodDatabaseImportService.Result again = importService.importFile(FoodDatabase.BLS, workbook("b.xlsx", true, List.of(changed)), null);

        assertThat(again.created()).isZero();
        Food updated = foodService.findSharedBySource(FoodSources.BLS, "X910011");
        assertThat(updated.getId()).isEqualTo(bread.getId());
        assertThat(updated.getName()).isEqualTo("Test bread, rye");
        assertThat(foodService.getNutrients(updated).get(Nutrient.PROTEIN)).isEqualTo(9.0);
    }

    @Test
    void otherWorkbooksAreRefused() throws Exception {
        loginAdmin();
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.BLS, workbook("other.xlsx", false,
                List.of(List.of("a", "b", "c", 1.0))), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("BLS");
        // a BLS workbook is not a NutriDatabáze export
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.NUTRIDATABAZE, workbook("bls.xlsx", true, List.of()), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.BLS_XLSX.getLabel()));
        assertThat(importService.isRunning()).isFalse();
    }

    /** A workbook of BLS's layout (or, without {@code blsHeader}, a sheet of anything). */
    private Path workbook(String name, boolean blsHeader, List<List<Object>> rows) throws Exception {
        Path file = dir.resolve(name);
        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(file)) {
            Sheet sheet = workbook.createSheet("BLS");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("BLS Code");
            header.createCell(1).setCellValue("Lebensmittelbezeichnung");
            header.createCell(2).setCellValue("Food name");
            if (blsHeader) {
                int column = 3;
                for (String h : HEADERS) {
                    String code = h.substring(0, h.indexOf(' '));
                    header.createCell(column++).setCellValue(h);
                    header.createCell(column++).setCellValue(code + " Datenherkunft");
                    header.createCell(column++).setCellValue(code + " Referenz");
                }
            }
            int r = 1;
            for (List<Object> values : rows) {
                Row row = sheet.createRow(r++);
                for (int i = 0; i < values.size(); i++) {
                    // the names in their columns, each value in the first of its three columns
                    int column = i < 3 ? i : 3 + (i - 3) * 3;
                    Object value = values.get(i);
                    if (value instanceof Double d) {
                        row.createCell(column).setCellValue(d);
                    } else if (!value.toString().isEmpty()) {
                        row.createCell(column).setCellValue(value.toString());
                    }
                    if (i >= 3 && blsHeader) {
                        row.createCell(column + 1).setCellValue("Analyse");
                    }
                }
            }
            workbook.write(out);
        }
        return file;
    }
}
