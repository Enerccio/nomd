package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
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
 * The import of the Swedish Food Agency's whole-database export, on made-up workbooks of its layout in English and
 * Swedish: two title rows, a header row (name, number, group, then the components), a food per row.
 */
class SwedishImportTest extends NomdTestBase {

    private static final List<String> ENGLISH = List.of("Food Name", "Food Number", "Filter group", "Energy (kcal)",
            "Energy (kJ)", "Fat, total (g)", "Protein (g)", "Carbohydrates, available (g)", "Fibre (g)", "Water (g)",
            "Sugar total (g)", "Fatty acids, total saturated (g)", "Fatty acid 12:0 (g)", "Retinol equivalents (RE/µg)", "Retinol (µg)", "Beta-carotene (µg)",
            "Vitamin D (µg)", "Niacin equivalents (NE/mg)", "Vitamin B-6 (mg)", "Iodide, I (µg)", "Sodium, Na (mg)",
            "Salt, NaCl (g)", "Waste (e.g. peel) (%)");

    private static final List<String> SWEDISH = List.of("Livsmedelsnamn", "Livsmedelsnummer", "Gruppering", "Energi (kcal)",
            "Energi (kJ)", "Fett, totalt (g)", "Protein (g)", "Kolhydrater, tillgängliga (g)", "Fiber (g)", "Vatten (g)",
            "Sockerarter, totalt (g)", "Summa mättade fettsyror (g)", "Laurinsyra C12:0 (g)", "Vitamin A (RE/µg)", "Retinol (µg)", "Betakaroten/β-Karoten (µg)",
            "Vitamin D (µg)", "Niacinekvivalenter (NE/mg)", "Vitamin B6 (mg)", "Jod, I (µg)", "Natrium, Na (mg)",
            "Salt, NaCl (g)", "Avfall (skal etc.) (%)");

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    @Test
    void foodsOfTheEnglishExportAreShared() throws Exception {
        loginAdmin();
        Path file = workbook("en.xlsx", "The Swedish Food Agency food database, version 2026-07-01", ENGLISH, List.of(
                // kcal kJ fat protein carbs fiber water sugars sat 12:0 RE retinol beta-carotene D NE B6 I Na salt waste
                List.of("Test rye bread", 99701.0, "Bread", 230.0, 965.0, 1.5, 7.0, 40.0, 8.0, 40.0, 3.0, 0.2, 0.0,
                        65.0, 40.0, 300.0, 0.1, 2.5, 0.15, 3.0, 450.0, 1.1, 0.0),
                // no kcal, no fiber, no sodium but salt
                List.of("Test broth", 99702.0, "Soups", "", 50.0, 0.3, 1.0, 0.5, "", 97.0, "", "", "", "", "", "", "",
                        "", "", "", "", 0.75, "")));
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.SWEDISH, file, null);

        assertThat(result.foods()).isEqualTo(2);
        assertThat(result.warnings()).anyMatch(w -> w.contains("fatty acid 12:0"))
                .noneMatch(w -> w.contains("retinol equivalents") || w.contains("niacin equivalents") || w.contains("waste"));

        Food bread = foodService.findBySource(FoodSources.SWEDISH, "99701");
        assertThat(bread.isShared()).isTrue();
        assertThat(bread.getName()).isEqualTo("Test rye bread");
        assertThat(bread.getCategory()).isEqualTo("Bread");
        Map<Nutrient, Double> values = foodService.getNutrients(bread);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(230.0);
        // available carbohydrates with fiber
        assertThat(values.get(Nutrient.CARBS)).isEqualTo(48.0);
        assertThat(values.get(Nutrient.SUGARS)).isEqualTo(3.0);
        assertThat(values.get(Nutrient.VITAMIN_D)).isCloseTo(4.0, within(1e-9));
        assertThat(values.get(Nutrient.VITAMIN_B6)).isEqualTo(0.15);
        assertThat(values.get(Nutrient.IODINE)).isEqualTo(3.0);
        assertThat(values.get(Nutrient.SODIUM)).isEqualTo(450.0);
        // vitamin A as RAE from retinol and beta-carotene / 12, not the retinol equivalents
        assertThat(values.get(Nutrient.VITAMIN_A)).isCloseTo(65.0, within(1e-9));
        assertThat(values.get(Nutrient.RETINOL)).isEqualTo(40.0);

        Map<Nutrient, Double> broth = foodService.getNutrients(foodService.findBySource(FoodSources.SWEDISH, "99702"));
        assertThat(broth.get(Nutrient.ENERGY)).isCloseTo(50 / 4.184, within(1e-9));
        assertThat(broth).doesNotContainKeys(Nutrient.CARBS, Nutrient.FIBER, Nutrient.VITAMIN_A);
        assertThat(broth.get(Nutrient.SODIUM)).isCloseTo(300.0, within(1e-9));
    }

    @Test
    void theSwedishExportIsReadToo() throws Exception {
        loginAdmin();
        Path file = workbook("sv.xlsx", "Livsmedelsverkets livsmedelsdatabas version 2026-07-01", SWEDISH, List.of(
                List.of("Testrågbröd", 99711.0, "Bröd", 230.0, 965.0, 1.5, 7.0, 40.0, 8.0, 40.0, 3.0, 0.2, 0.0, 65.0,
                        40.0, 300.0, 0.1, 2.5, 0.15, 3.0, 450.0, 1.1, 0.0)));
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.SWEDISH, file, null);

        assertThat(result.warnings()).noneMatch(w -> w.contains("vitamin a") || w.contains("niacinekvivalenter") || w.contains("avfall"));
        Food bread = foodService.findBySource(FoodSources.SWEDISH, "99711");
        assertThat(bread.getName()).isEqualTo("Testrågbröd");
        Map<Nutrient, Double> values = foodService.getNutrients(bread);
        assertThat(values.get(Nutrient.CARBS)).isEqualTo(48.0);
        assertThat(values.get(Nutrient.VITAMIN_B6)).isEqualTo(0.15);
        assertThat(values.get(Nutrient.SATURATED)).isEqualTo(0.2);
        assertThat(values.get(Nutrient.VITAMIN_A)).isCloseTo(65.0, within(1e-9));
    }

    @Test
    void theExportIsNotAnotherWorkbook() throws Exception {
        loginAdmin();
        Path file = workbook("sv-as-bls.xlsx", "Livsmedelsverkets livsmedelsdatabas version 2026-07-01", SWEDISH, List.of());
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.BLS, file, null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.SWEDISH_XLSX.getLabel()));
        assertThat(importService.isRunning()).isFalse();
    }

    private Path workbook(String name, String title, List<String> headers, List<List<Object>> rows) throws Exception {
        Path file = dir.resolve(name);
        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(file)) {
            Sheet sheet = workbook.createSheet("Blad1");
            sheet.createRow(0).createCell(0).setCellValue(title);
            sheet.createRow(1).createCell(0).setCellValue("Nutrient contents per 100 g food.");
            Row header = sheet.createRow(2);
            for (int i = 0; i < headers.size(); i++) {
                header.createCell(i).setCellValue(headers.get(i));
            }
            int r = 3;
            for (List<Object> values : rows) {
                Row row = sheet.createRow(r++);
                for (int i = 0; i < values.size(); i++) {
                    Object value = values.get(i);
                    if (value instanceof Double d) {
                        row.createCell(i).setCellValue(d);
                    } else if (value instanceof String s && !s.isEmpty()) {
                        row.createCell(i).setCellValue(s);
                    }
                }
            }
            workbook.write(out);
        }
        return file;
    }
}
