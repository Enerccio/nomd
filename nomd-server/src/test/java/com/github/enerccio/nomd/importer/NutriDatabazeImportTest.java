package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The import of the NutriDatabáze.cz data export, on made-up foods in its layout and encoding.
 */
class NutriDatabazeImportTest extends NomdTestBase {

    private static final String HEADER = "OrigFdCd; OrigFdNm; EngFdNam; SciNam; EDIBLE; NCF; FACF; ENERC [kJ]; ENERC [kcal]; "
            + "FAT [g]; FASAT [g]; FAMS [g]; FAPU [g]; FATRN [g]; CHOT [g]; CHO [g]; SUGAR [g]; FIBT [g]; PROT [g]; ASH [g]; "
            + "NA [mg]; NACL [g]; WATER [g]";

    private static final String EXPORT = HEADER + "\r\n"
            // a non-breaking space in the Czech name, a decimal comma, an unknown value
            + "9901; Testovací knedlík houskový; Test bread dumpling; ; 1.00; 5.70; 0.800; 900; 215; 1,5; 0.4; 0.5; 0.4; -; "
            + "44.1; 41.0; 1.8; 3.1; 7.0; 1.2; 400; 1.00; 45.0\r\n"
            // no kcal, no sodium but salt
            + "9902; Testovací sýr; ; ; 1.00; 6.38; 0.950; 1000; -; 20.0; 12.0; 6.0; 1.0; 0.5; 2.0; 2.0; 0.5; 0; 25.0; 4.0; "
            + "-; 2.5; 49.0\r\n";

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    @Test
    void foodsOfTheWindows1250ExportAreShared() throws Exception {
        loginAdmin();
        Path file = Files.write(dir.resolve("export.csv"), EXPORT.getBytes(Charset.forName("windows-1250")));
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.NUTRIDATABAZE, file, null);

        assertThat(result.foods()).isEqualTo(2);
        assertThat(result.warnings()).noneMatch(w -> w.startsWith("Not in nomd's catalog"));

        Food dumpling = foodService.findSharedBySource(FoodSources.NUTRIDATABAZE, "9901");
        assertThat(dumpling.isShared()).isTrue();
        assertThat(dumpling.getName()).isEqualTo("Test bread dumpling");
        assertThat(dumpling.getAliases()).containsExactly("Testovací knedlík houskový");
        Map<Nutrient, Double> values = foodService.getNutrients(dumpling);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(215.0);
        assertThat(values.get(Nutrient.FAT)).isEqualTo(1.5);
        // total carbohydrates, fiber included, as the catalog's
        assertThat(values.get(Nutrient.CARBS)).isEqualTo(44.1);
        assertThat(values.get(Nutrient.FIBER)).isEqualTo(3.1);
        assertThat(values.get(Nutrient.SODIUM)).isEqualTo(400.0);
        assertThat(values).doesNotContainKey(Nutrient.TRANS);

        Food cheese = foodService.findSharedBySource(FoodSources.NUTRIDATABAZE, "9902");
        // no English name: the Czech one
        assertThat(cheese.getName()).isEqualTo("Testovací sýr");
        Map<Nutrient, Double> cheeseValues = foodService.getNutrients(cheese);
        assertThat(cheeseValues.get(Nutrient.ENERGY)).isCloseTo(1000 / 4.184, within(1e-9));
        // salt as sodium: 2.5 g of salt is 1 g of sodium
        assertThat(cheeseValues.get(Nutrient.SODIUM)).isCloseTo(1000.0, within(1e-9));
        assertThat(cheeseValues.get(Nutrient.FIBER)).isZero();
    }

    @Test
    void aUtf8ExportWithAByteOrderMarkIsReadToo() throws Exception {
        loginAdmin();
        String text = "﻿" + EXPORT.replace("9901", "9911").replace("9902", "9912");
        Path file = Files.writeString(dir.resolve("utf8.csv"), text, StandardCharsets.UTF_8);
        importService.importFile(FoodDatabase.NUTRIDATABAZE, file, null);

        assertThat(foodService.findSharedBySource(FoodSources.NUTRIDATABAZE, "9911").getAliases())
                .containsExactly("Testovací knedlík houskový");
    }

    @Test
    void aCsvWithoutComponentsIsRefused() throws Exception {
        loginAdmin();
        Path file = Files.writeString(dir.resolve("bad.csv"), "OrigFdCd; Something\r\n1; x\r\n");
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.NUTRIDATABAZE, file, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("NutriDatabáze");
    }
}
