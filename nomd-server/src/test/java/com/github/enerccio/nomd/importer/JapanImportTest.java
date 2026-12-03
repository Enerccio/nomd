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
 * The import of the main table of the Standard Tables of Food Composition in Japan, on a made-up workbook of its
 * layout: the sheet 表全体 with spaced-out Japanese headers, a units row whose units span columns, a row of component
 * identifiers, then the foods; a sheet per food group after it.
 */
class JapanImportTest extends NomdTestBase {

    /** The identifiers from column E on, and the units row: a unit spans the columns up to the next one. */
    private static final List<String> TAGS = List.of("REFUSE", "ENERC", "ENERC_KCAL", "WATER", "PROTCAA", "PROT-",
            "FAT-", "CHOCDF-", "FIB-", "OA", "NA", "K", "ID", "SE", "RETOL", "VITA_RAE", "VITD", "TOCPHA", "VITK ",
            "THIA", "VITB12", "FOL", "VITC", "NACL_EQ");
    private static final List<String> UNITS = List.of("%", "kJ", "kcal", "(…… g ……)", "", "", "", "", "", "",
            "(…… mg ……)", "", "(…… μg ……)", "", "", "", "", "(… mg …)", "μg", "mg", "(… μg …)", "", "mg", "(……g……)");

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    @Test
    void foodsOfTheWholeTableAreShared() throws Exception {
        loginAdmin();
        Path file = workbook("mext.xlsx", "表全体", List.of(
                // refuse kJ kcal water protAA prot fat carbs fiber OA Na K I Se retinol RAE D E K B1 B12 folate C salt
                List.of("01", "99001", "9001", "テスト米　精白米", "0", "1430", "342", "14.9", "(5.3)", "6.1", "0.9",
                        "77.6", "0.5", "-", "1", "89", "(0)", "Tr", "(0)", "(0)", "(0)", "0.1", "(0)", "0.08",
                        "(Tr)", "12", "(0)", "0"),
                // no kcal, no sodium but salt, a footnote mark
                List.of("10", "99002", "9002", "テスト魚　生", "40", "500", "", "75.0", "*", "20.1†", "3.0", "0.1",
                        "(0)", "-", "-", "300", "20", "40", "10", "12", "8.0", "1.5", "-", "0.10", "5.0", "3", "1",
                        "0.5")));
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.JAPAN, file, null);

        assertThat(result.foods()).isEqualTo(2);
        assertThat(result.warnings()).noneMatch(w -> w.contains("PROTCAA") || w.contains("REFUSE") || w.contains("NACL_EQ"));

        Food rice = foodService.findSharedBySource(FoodSources.MEXT, "99001");
        assertThat(rice.isShared()).isTrue();
        assertThat(rice.getName()).isEqualTo("テスト米 精白米");
        assertThat(rice.getCategory()).isEqualTo("穀類");
        assertThat(rice.getSourceUrl()).isEqualTo("https://fooddb.mext.go.jp/details/details.pl?ITEM_NO=1_99001_7");
        Map<Nutrient, Double> values = foodService.getNutrients(rice);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(342.0);
        // total protein, not protein from amino acids
        assertThat(values.get(Nutrient.PROTEIN)).isEqualTo(6.1);
        assertThat(values.get(Nutrient.CARBS)).isEqualTo(77.6);
        // a trace is 0, an estimated 0 is 0, "-" is unknown
        assertThat(values.get(Nutrient.SELENIUM)).isZero();
        assertThat(values.get(Nutrient.RETINOL)).isZero();
        assertThat(values.get(Nutrient.VITAMIN_B12)).isZero();
        assertThat(values.get(Nutrient.IODINE)).isEqualTo(0.0);
        assertThat(values.get(Nutrient.SODIUM)).isEqualTo(1.0);
        assertThat(values.get(Nutrient.VITAMIN_E)).isEqualTo(0.1);
        assertThat(values.get(Nutrient.FOLATE)).isEqualTo(12.0);

        Food fish = foodService.findSharedBySource(FoodSources.MEXT, "99002");
        assertThat(fish.getCategory()).isEqualTo("魚介類");
        Map<Nutrient, Double> fishValues = foodService.getNutrients(fish);
        assertThat(fishValues.get(Nutrient.ENERGY)).isCloseTo(500 / 4.184, within(1e-9));
        assertThat(fishValues.get(Nutrient.PROTEIN)).isEqualTo(20.1);
        // salt equivalent as sodium: 0.5 g of salt is 200 mg of sodium
        assertThat(fishValues.get(Nutrient.SODIUM)).isCloseTo(200.0, within(1e-9));
        assertThat(fishValues.get(Nutrient.IODINE)).isEqualTo(20.0);
        assertThat(fishValues.get(Nutrient.VITAMIN_A)).isEqualTo(12.0);
        // vitamin D in µg, the catalog's in IU
        assertThat(fishValues.get(Nutrient.VITAMIN_D)).isCloseTo(320.0, within(1e-9));
        assertThat(fishValues.get(Nutrient.VITAMIN_B1)).isEqualTo(0.1);
        assertThat(fishValues).doesNotContainKey(Nutrient.VITAMIN_K);
        assertThat(fishValues.get(Nutrient.FIBER)).isZero();
    }

    @Test
    void theTableIsNotAnotherWorkbook() throws Exception {
        loginAdmin();
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.BLS, workbook("mext-as-bls.xlsx", "表全体", List.of()), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.JAPAN_XLSX.getLabel()));
        assertThat(importService.isRunning()).isFalse();
    }

    private Path workbook(String name, String tableSheet, List<List<String>> foods) throws Exception {
        Path file = dir.resolve(name);
        try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(file)) {
            Sheet sheet = workbook.createSheet(tableSheet);
            sheet.createRow(0).createCell(10).setCellValue("更新日：2026年3月27日");
            Row titles = sheet.createRow(1);
            titles.createCell(0).setCellValue("食　品　群");
            titles.createCell(1).setCellValue("食　品　番　号");
            titles.createCell(2).setCellValue("索　引　番　号");
            sheet.createRow(2).createCell(3).setCellValue("食　品　名");
            Row units = sheet.createRow(10);
            units.createCell(3).setCellValue("単位");
            Row tags = sheet.createRow(11);
            tags.createCell(3).setCellValue("成分識別子");
            for (int i = 0; i < TAGS.size(); i++) {
                if (!UNITS.get(i).isEmpty()) {
                    units.createCell(4 + i).setCellValue(UNITS.get(i));
                }
                tags.createCell(4 + i).setCellValue(TAGS.get(i));
            }
            int r = 12;
            for (List<String> food : foods) {
                Row row = sheet.createRow(r++);
                for (int i = 0; i < food.size(); i++) {
                    if (!food.get(i).isEmpty()) {
                        row.createCell(i).setCellValue(food.get(i));
                    }
                }
            }
            workbook.createSheet("1穀類");
            workbook.createSheet("10魚介類");
            workbook.write(out);
        }
        return file;
    }
}
