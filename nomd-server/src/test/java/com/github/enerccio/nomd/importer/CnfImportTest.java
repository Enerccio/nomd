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

import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The import of the Canadian Nutrient File, on made-up foods in its tables, layout and encoding.
 */
class CnfImportTest extends NomdTestBase {

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    private static Map<String, String> tables() {
        Map<String, String> tables = new LinkedHashMap<>();
        tables.put("FOOD NAME.csv", """
                FoodID,FoodCode,FoodGroupID,FoodSourceID,FoodDescription,FoodDescriptionF,FoodDateOfEntry,FoodDateOfPublication,CountryCode,ScientificName
                99001,99001,1,20,"Test cheese, aged","Fromage d'essai, affiné",1981-01-01,,,
                99002,99002,2,20,Test herb,Herbe d'essai,1981-01-01,,,
                """);
        // a line break inside a quoted French name, as in the real table
        tables.put("FOOD GROUP.csv", """
                FoodGroupID,FoodGroupCode,FoodGroupName,FoodGroupNameF
                1,1,Dairy and Egg Products,"Produits laitiers et d'oeufs
                "
                2,2,Spices and Herbs,Épices et fines herbes
                """);
        tables.put("NUTRIENT NAME.csv", """
                NutrientID,NutrientCode,NutrientSymbol,NutrientUnit,NutrientName,NutrientNameF,Tagname,NutrientDecimals
                203,203,PROT,g,PROTEIN,PROTÉINES,PROCNT,2
                208,208,KCAL,kCal,ENERGY (KILOCALORIES),ÉNERGIE (KILOCALORIES),ENERC_KCAL,0
                268,268,KJ,kJ,ENERGY (KILOJOULES),ÉNERGIE (KILOJOULES),ENERC_KJ,0
                317,317,SE,µg,SELENIUM,SÉLÉNIUM,SE,1
                339,328,D3+D2-µG,µg,VITAMIN D (D2 + D3),VITAMINE D (D2 + D3),VITD_ µG,1
                550,550,ASPA,mg,ASPARTAME,ASPARTAME,,0
                """);
        tables.put("NUTRIENT AMOUNT.csv", """
                FoodID,NutrientID,NutrientValue,StandardError,NumberofObservations,NutrientSourceID,NutrientDateOfEntry
                99001,203,25.0,0,0,102,2010-04-16
                99001,208,400,0,0,102,2010-04-16
                99001,317,14.5,0,0,102,2010-04-16
                99001,339,0.5,0,0,102,2010-04-16
                99002,268,1000,0,0,102,2010-04-16
                99002,550,12,0,0,102,2010-04-16
                """);
        tables.put("MEASURE NAME.csv", """
                MeasureID,MeasureDescription,MeasureDescriptionF,,
                341,"1 cup, diced",1 tasse,,
                383,1 slice,1 tranche,,
                """);
        tables.put("CONVERSION FACTOR.csv", """
                FoodID,MeasureID,ConversionFactorValue,ConvFactorDateOfEntry
                99001,341,1.32,1997-05-01
                99001,383,0.25,2003-08-12
                """);
        return tables;
    }

    @Test
    void foodsOfTheWindows1252TablesAreShared() throws Exception {
        loginAdmin();
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.CNF, zip("cnf.zip", tables()), null);

        assertThat(result.foods()).isEqualTo(2);
        assertThat(result.warnings()).anyMatch(w -> w.contains("550 ASPARTAME"));

        Food cheese = foodService.findSharedBySource(FoodSources.CNF, "99001");
        assertThat(cheese.isShared()).isTrue();
        assertThat(cheese.getName()).isEqualTo("Test cheese, aged");
        assertThat(cheese.getAliases()).containsExactly("Fromage d'essai, affiné");
        assertThat(cheese.getCategory()).isEqualTo("Dairy and Egg Products");
        assertThat(cheese.getSourceUrl()).isEqualTo("https://food-nutrition.canada.ca/cnf-fce/serving-portion?id=99001");
        assertThat(cheese.getPortions()).extracting(p -> p.name() + "=" + p.grams())
                .containsExactly("1 cup, diced=132.0", "1 slice=25.0");
        Map<Nutrient, Double> values = foodService.getNutrients(cheese);
        assertThat(values.get(Nutrient.PROTEIN)).isEqualTo(25.0);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(400.0);
        // µg in Windows-1252, converted to the catalog's unit
        assertThat(values).containsKey(Nutrient.SELENIUM);
        assertThat(values.get(Nutrient.VITAMIN_D)).isCloseTo(20.0, within(1e-9));

        Food herb = foodService.findSharedBySource(FoodSources.CNF, "99002");
        assertThat(herb.getCategory()).isEqualTo("Spices and Herbs");
        assertThat(foodService.getNutrients(herb).get(Nutrient.ENERGY)).isCloseTo(1000 / 4.184, within(1e-9));
    }

    @Test
    void aZipWithoutTheTablesIsRefused() throws Exception {
        loginAdmin();
        Map<String, String> tables = tables();
        tables.remove("FOOD NAME.csv");
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.CNF, zip("partial.zip", tables), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("FOOD NAME.csv");
        // a CNF download is not a USDA one
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.USDA_SR_LEGACY, zip("cnf.zip", tables()), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.CNF_CSV.getLabel()));
        assertThat(importService.isRunning()).isFalse();
    }

    private Path zip(String name, Map<String, String> tables) throws Exception {
        Path file = dir.resolve(name);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            for (Map.Entry<String, String> table : tables.entrySet()) {
                zip.putNextEntry(new ZipEntry(table.getKey()));
                zip.write(table.getValue().replace("\n", "\r\n").getBytes(Charset.forName("windows-1252")));
                zip.closeEntry();
            }
        }
        return file;
    }
}
