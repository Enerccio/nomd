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
 * The import of the CoFID workbook, on made-up foods in its layout: a sheet per table, each with column titles (the
 * unit in the last parentheses), component codes and long names, then the same foods in the same order.
 */
class CofidImportTest extends NomdTestBase {

    private static final List<String> FIELDS = List.of("Food Code", "Food Name", "Description", "Group", "Previous",
            "Main data references", "Footnote");

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    /** A table: its components as {title, code}, then a row of values per food (code, name, group, values...). */
    private record Table(String name, List<String[]> components, List<List<String>> foods) {
    }

    private static List<List<String>> foods(String... rows) {
        return java.util.Arrays.stream(rows).map(r -> List.of(r.split("\\|", -1))).toList();
    }

    @Test
    void foodsOfTheWorkbookAreShared() throws Exception {
        loginAdmin();
        Path file = workbook("cofid.xlsx", List.of(
                new Table("1.3 Proximates", List.of(new String[]{"Water (g)", "WATER"}, new String[]{"Protein (g)", "PROT"},
                        new String[]{"Fat (g)", "FAT"}, new String[]{"Carbohydrate (g)", "CHO"},
                        new String[]{"Energy (kcal) (kcal)", "KCALS"}, new String[]{"Energy (kJ) (kJ)", "KJ"},
                        new String[]{"Oligosaccharide (g)", "OLIGO"}, new String[]{"NSP (g)", "ENGFIB"},
                        new String[]{"AOAC fibre (g)", "AOACFIB"}, new String[]{"Satd FA /100g FA (g)", "SATFAC"},
                        new String[]{"Satd FA /100g fd (g)", "SATFOD"}, new String[]{"Cholesterol (mg)", "CHOL"}),
                        foods("99-001|Test beans, boiled|DG|70.1|7.5|0.5|15.2|99|420|0.4|5.0|6.1|20.0|0.1|0",
                                "99-002|Test bread, toasted|AB|30.0|9.0|2.0|50.0|N|1100|N|2.5|N||0.4|Tr",
                                "99-002|Test cress, raw|DG|94.0|2.0|0.3|Tr|11|N||1.5||||0",
                                "99-003|Test ale, bitter|QA|93.0|0.3|Tr|2.2|30|125||||||0")),
                new Table("1.4 Inorganics", List.of(new String[]{"Sodium (mg)", "NA"}, new String[]{"Chloride (mg)", "CL"},
                        new String[]{"Selenium (µg)", "SE"}, new String[]{"Iodine (µg)", "I"}),
                        foods("99-001|Test beans, boiled|DG|5|20|1|Tr",
                                "99-002|Test bread, toasted|AB|450|700|N|N",
                                "99-002|Test cress, raw|DG|40|100|Tr|N",
                                "99-003|Test ale, bitter|QA|8|30|Tr|N")),
                new Table("1.5 Vitamins", List.of(new String[]{"Retinol (µg)", "RET"},
                        new String[]{"Carotene (µg)", "CAREQU"},
                        new String[]{"Retinol Equivalent (µg)", "RETEQU"}, new String[]{"Vitamin D (µg)", "VITD"},
                        new String[]{"Vitamin E (mg)", "VITE"}, new String[]{"Vitamin B12 (µg)", "VITB12"}),
                        foods("99-001|Test beans, boiled|DG|0|N|N|0.0|0.40|0",
                                "99-002|Test bread, toasted|AB|N|0|0|0.0|0.30|N",
                                "99-002|Test cress, raw|DG|0|1800|300|0.0|1.20|0",
                                "99-003|Test ale, bitter|QA|0|0|0|0.0|0.00|0.1")),
                new Table("1.6 Vitamin Fractions", List.of(new String[]{"Alpha-tocopherol (mg)", "ATOPH"},
                        new String[]{"Lutein (µg)", "LUT"}),
                        foods("99-001|Test beans, boiled|DG|0.25|80",
                                "99-002|Test bread, toasted|AB||",
                                "99-002|Test cress, raw|DG||",
                                "99-003|Test ale, bitter|QA||")),
                // per 100 g fatty acids: not read
                new Table("1.11 (PUFA per 100gFA)", List.<String[]>of(new String[]{"cis n-3 C18:3 /100g FA (g)", "FAC18:3cn3"}),
                        foods("99-001|Test beans, boiled|DG|55.0")),
                new Table("1.12 (PUFA per 100gFood)", List.of(new String[]{"C18:2 /100g food (g)", "FOD18:2"},
                        new String[]{"cis n-3 C18:3 /100g food (g)", "FOD18:3cn3"}),
                        foods("99-001|Test beans, boiled|DG|0.20|0.15",
                                "99-002|Test bread, toasted|AB|N|N",
                                "99-002|Test cress, raw|DG||",
                                "99-003|Test ale, bitter|QA||"))));
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.COFID, file, null);

        assertThat(result.foods()).isEqualTo(4);
        assertThat(result.warnings()).anyMatch(w -> w.contains("CL (mg)")).anyMatch(w -> w.contains("OLIGO (g)"))
                .anyMatch(w -> w.contains("LUT (µg)")).noneMatch(w -> w.contains("alcoholic"))
                .anyMatch(w -> w.contains("99-002"))
                .noneMatch(w -> w.contains("SATFAC") || w.contains("RETEQU") || w.contains("FOD18:2 ")
                        || w.contains("FAC18") || w.contains("KJ") || w.contains("ENGFIB"));

        Food beans = foodService.findBySource(FoodSources.COFID, "99-001");
        assertThat(beans.isShared()).isTrue();
        assertThat(beans.getName()).isEqualTo("Test beans, boiled");
        assertThat(beans.getCategory()).isEqualTo("Vegetables");
        Map<Nutrient, Double> values = foodService.getNutrients(beans);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(99.0);
        assertThat(values.get(Nutrient.PROTEIN)).isEqualTo(7.5);
        // AOAC fiber, not NSP; total carbohydrates are the available ones and fiber
        assertThat(values.get(Nutrient.FIBER)).isEqualTo(6.1);
        assertThat(values.get(Nutrient.CARBS)).isCloseTo(21.3, within(1e-9));
        assertThat(values.get(Nutrient.SATURATED)).isEqualTo(0.1);
        assertThat(values.get(Nutrient.CHOLESTEROL)).isZero();
        assertThat(values.get(Nutrient.IODINE)).isZero();
        // alpha-tocopherol over the main table's vitamin E
        assertThat(values.get(Nutrient.VITAMIN_E)).isEqualTo(0.25);
        assertThat(values.get(Nutrient.ALA)).isEqualTo(0.15);
        // retinol without the carotene: vitamin A is unknown
        assertThat(values).doesNotContainKeys(Nutrient.VITAMIN_A, Nutrient.LA, Nutrient.LUTEIN_ZEAXANTHIN);

        Food bread = foodService.findBySource(FoodSources.COFID, "99-002 Test bread, toasted");
        assertThat(bread.getCategory()).isEqualTo("Cereals and cereal products");
        Map<Nutrient, Double> breadValues = foodService.getNutrients(bread);
        // no kcal: from kJ; NSP fiber where AOAC is missing
        assertThat(breadValues.get(Nutrient.ENERGY)).isCloseTo(1100 / 4.184, within(1e-9));
        assertThat(breadValues.get(Nutrient.FIBER)).isEqualTo(2.5);
        assertThat(breadValues.get(Nutrient.CARBS)).isEqualTo(52.5);
        assertThat(breadValues.get(Nutrient.SODIUM)).isEqualTo(450.0);
        assertThat(breadValues.get(Nutrient.VITAMIN_E)).isEqualTo(0.3);
        assertThat(breadValues.get(Nutrient.SATURATED)).isEqualTo(0.4);
        assertThat(breadValues).doesNotContainKeys(Nutrient.SELENIUM, Nutrient.VITAMIN_B12, Nutrient.VITAMIN_A);

        Food cress = foodService.findBySource(FoodSources.COFID, "99-002 Test cress, raw");
        Map<Nutrient, Double> cressValues = foodService.getNutrients(cress);
        assertThat(cressValues.get(Nutrient.ENERGY)).isEqualTo(11.0);
        // vitamin D in µg, the catalog's in IU
        assertThat(cressValues.get(Nutrient.VITAMIN_D)).isZero();
        // a trace of available carbohydrates and NSP fiber
        assertThat(cressValues.get(Nutrient.CARBS)).isEqualTo(1.5);
        // vitamin A as RAE: retinol and the carotene (beta-carotene equivalents) / 12, not CoFID's retinol equivalents
        assertThat(cressValues.get(Nutrient.VITAMIN_A)).isCloseTo(150.0, within(1e-9));

        // per 100 ml, taken as per 100 g, with a 100 ml portion
        Food ale = foodService.findBySource(FoodSources.COFID, "99-003");
        assertThat(foodService.getNutrients(ale).get(Nutrient.ENERGY)).isEqualTo(30.0);
        assertThat(foodService.getNutrients(ale).get(Nutrient.VITAMIN_A)).isZero();
        assertThat(ale.getPortions()).extracting(p -> p.name() + "=" + p.grams()).containsExactly("100 ml=100.0");
    }

    @Test
    void theWorkbookIsNotAnotherOne() throws Exception {
        loginAdmin();
        Path file = workbook("cofid-as-bls.xlsx", List.of(new Table("1.3 Proximates",
                List.<String[]>of(new String[]{"Protein (g)", "PROT"}, new String[]{"Fat (g)", "FAT"}), List.of())));
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.BLS, file, null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.COFID_XLSX.getLabel()));
        Path noCodes = workbook("no-codes.xlsx", List.of(new Table("1.3 Proximates",
                List.<String[]>of(new String[]{"Water (g)", "WATER"}), List.of())));
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.COFID, noCodes, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("PROT");
        assertThat(importService.isRunning()).isFalse();
    }

    private Path workbook(String name, List<Table> tables) throws Exception {
        Path file = dir.resolve(name);
        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(file)) {
            workbook.createSheet("List of tables").createRow(0).createCell(0).setCellValue("List of tables in CoFID");
            workbook.createSheet("1.1 Notes");
            for (Table table : tables) {
                Sheet sheet = workbook.createSheet(table.name());
                Row titles = sheet.createRow(0);
                Row codes = sheet.createRow(1);
                Row longNames = sheet.createRow(2);
                for (int i = 0; i < FIELDS.size(); i++) {
                    // the inorganics' first title is blank
                    titles.createCell(i).setCellValue(i == 0 && table.name().contains("Inorganics") ? " " : FIELDS.get(i));
                }
                for (int i = 0; i < table.components().size(); i++) {
                    titles.createCell(FIELDS.size() + i).setCellValue(table.components().get(i)[0]);
                    codes.createCell(FIELDS.size() + i).setCellValue(table.components().get(i)[1]);
                    longNames.createCell(FIELDS.size() + i).setCellValue(table.components().get(i)[0].replaceAll("\\s*\\(.*$", ""));
                }
                int r = 3;
                for (List<String> food : table.foods()) {
                    Row row = sheet.createRow(r++);
                    row.createCell(0).setCellValue(food.get(0));
                    row.createCell(1).setCellValue(food.get(1));
                    row.createCell(2).setCellValue("made up");
                    row.createCell(3).setCellValue(food.get(2));
                    for (int i = 3; i < food.size(); i++) {
                        if (!food.get(i).isEmpty()) {
                            row.createCell(FIELDS.size() + i - 3).setCellValue(food.get(i));
                        }
                    }
                }
            }
            workbook.write(out);
        }
        return file;
    }
}
