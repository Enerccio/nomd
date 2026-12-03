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
 * The import of the Swiss Food Composition Database, on a made-up workbook of its layout: a title row, a header row
 * starting with "ID", then the ID, older ids, name, synonyms, category, density, matrix unit and three columns per
 * component (value, derivation, source).
 */
class SwissImportTest extends NomdTestBase {

    private static final List<String> FIELDS = List.of("ID", "ID V 4.0", "ID SwissFIR", "Name", "Synonyms", "Category",
            "Density", "Matrix unit");

    private static final List<String> COMPONENTS = List.of("Energy, kilojoules (kJ)", "Energy, kilocalories (kcal)",
            "Fat, total (g)", "Fatty acids, saturated (g)", "Carbohydrates, available (g)", "Sugars (g)",
            "Dietary fibres (g)", "Protein (g)", "Salt (NaCl) (g)", "Water (g)", "Vitamin A activity, RE (µg)",
            "Vitamin A activity, RAE (µg)", "Vitamin B1 (thiamine) (mg)", "Niacin equivalent (mg)", "Niacin (mg)",
            "Vitamin D (calciferol) (µg)", "Vitamin E (α-tocopherol) (mg)", "Sodium (Na) (mg)", "Chloride (Cl) (mg)",
            "Magnesium (Mg) (mg)", "Iodide (I) (µg)");

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    @Test
    void foodsOfBothSheetsAreShared() throws Exception {
        loginAdmin();
        Path file = workbook("swiss.xlsx", "Generic Foods", List.of(
                // kJ kcal fat sat carbs sugars fiber protein salt water RE RAE B1 NE niacin D E Na Cl Mg I
                food("99501", "Test cheese, hard", "Hard test cheese", "Dairy products/Cheese", null,
                        1600.0, 380.0, 30.0, 19.0, "tr.", 0.0, 0.0, 28.0, 1.5, 35.0, 300.0, 290.0, 0.03, 6.0, 0.1,
                        0.5, "<0.5", 600.0, 900.0, 40.0, 15.0),
                // no kcal, no sodium but salt, no fiber
                food("99502", "Test juice", null, "Non-alcoholic beverages/Juices", 1.04,
                        180.0, "n.d.", 0.1, "n.d.", 10.0, 9.0, "n.d.", 0.4, 0.25, 88.0, "n.d.", "n.d.", 0.02, "n.d.",
                        0.2, "n.d.", "n.d.", "n.d.", "n.d.", 8.0, "n.d.")),
                List.of(food("99503", "Test mineral water", null, "Non-alcoholic beverages/Mineral water", 1.0,
                        0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.01, 99.9, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 4.0,
                        3.0, 2.0, "n.d.")));
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.SWISS, file, null);

        assertThat(result.foods()).isEqualTo(3);
        assertThat(result.warnings()).anyMatch(w -> w.contains("chloride (cl) (mg)"))
                .noneMatch(w -> w.contains("niacin equivalent") || w.contains("activity, re"));

        Food cheese = foodService.findSharedBySource(FoodSources.SWISS, "99501");
        assertThat(cheese.isShared()).isTrue();
        assertThat(cheese.getName()).isEqualTo("Test cheese, hard");
        assertThat(cheese.getAliases()).containsExactly("Hard test cheese");
        assertThat(cheese.getCategory()).isEqualTo("Dairy products/Cheese");
        assertThat(cheese.getPortions()).isEmpty();
        Map<Nutrient, Double> values = foodService.getNutrients(cheese);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(380.0);
        // a trace is 0; total carbohydrates are the available ones with fiber
        assertThat(values.get(Nutrient.CARBS)).isZero();
        assertThat(values.get(Nutrient.VITAMIN_A)).isEqualTo(290.0);
        assertThat(values.get(Nutrient.VITAMIN_B3)).isEqualTo(0.1);
        // vitamin D in µg, the catalog's in IU
        assertThat(values.get(Nutrient.VITAMIN_D)).isCloseTo(20.0, within(1e-9));
        // below a limit is 0
        assertThat(values.get(Nutrient.VITAMIN_E)).isZero();
        assertThat(values.get(Nutrient.SODIUM)).isEqualTo(600.0);
        assertThat(values.get(Nutrient.MAGNESIUM)).isEqualTo(40.0);
        assertThat(values.get(Nutrient.IODINE)).isEqualTo(15.0);

        Food juice = foodService.findSharedBySource(FoodSources.SWISS, "99502");
        Map<Nutrient, Double> juiceValues = foodService.getNutrients(juice);
        assertThat(juiceValues.get(Nutrient.ENERGY)).isCloseTo(180 / 4.184, within(1e-9));
        // without fiber, the total carbohydrates are unknown
        assertThat(juiceValues).doesNotContainKeys(Nutrient.CARBS, Nutrient.FIBER, Nutrient.SATURATED);
        assertThat(juiceValues.get(Nutrient.SODIUM)).isCloseTo(100.0, within(1e-9));
        assertThat(juice.getPortions()).extracting(p -> p.name() + "=" + p.grams()).containsExactly("100 ml=104.0");

        Food water = foodService.findSharedBySource(FoodSources.SWISS, "99503");
        assertThat(water.getCategory()).isEqualTo("Non-alcoholic beverages/Mineral water");
    }

    @Test
    void otherWorkbooksAreRefused() throws Exception {
        loginAdmin();
        // the Swiss workbook is not BLS, and a workbook of another layout is not the Swiss one
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.BLS,
                workbook("swiss-as-bls.xlsx", "Generic Foods", List.of(), List.of()), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.SWISS_XLSX.getLabel()));
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.SWISS,
                workbook("other.xlsx", "Sheet1", List.of(), List.of()), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.BLS_XLSX.getLabel()));
        assertThat(importService.isRunning()).isFalse();
    }

    private static List<Object> food(String id, String name, String synonyms, String category, Double density,
                                     Object... components) {
        List<Object> row = new java.util.ArrayList<>(List.of(id, "", "", name, synonyms == null ? "" : synonyms, category,
                density == null ? "" : density, "per 100g edible portion"));
        row.addAll(List.of(components));
        return row;
    }

    /** A workbook of the Swiss layout: the first sheet's name given, a "Branded foods" sheet after it. */
    private Path workbook(String name, String firstSheet, List<List<Object>> generic, List<List<Object>> branded)
            throws Exception {
        Path file = dir.resolve(name);
        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(file)) {
            sheet(workbook.createSheet(firstSheet), generic);
            sheet(workbook.createSheet("Branded foods"), branded);
            workbook.write(out);
        }
        return file;
    }

    private static void sheet(Sheet sheet, List<List<Object>> rows) {
        sheet.createRow(0).createCell(0).setCellValue("Swiss food composition database – test");
        Row header = sheet.createRow(2);
        int column = 0;
        for (String field : FIELDS) {
            header.createCell(column++).setCellValue(field);
        }
        for (String component : COMPONENTS) {
            header.createCell(column++).setCellValue(component);
            header.createCell(column++).setCellValue("Derivation of value");
            header.createCell(column++).setCellValue("Source");
        }
        int r = 3;
        for (List<Object> values : rows) {
            Row row = sheet.createRow(r++);
            for (int i = 0; i < values.size(); i++) {
                // the fields in their columns, each value in the first of its three columns
                int c = i < FIELDS.size() ? i : FIELDS.size() + (i - FIELDS.size()) * 3;
                Object value = values.get(i);
                if (value instanceof Double d) {
                    row.createCell(c).setCellValue(d);
                } else if (value instanceof String s && !s.isEmpty()) {
                    row.createCell(c).setCellValue(s);
                }
            }
        }
    }
}
