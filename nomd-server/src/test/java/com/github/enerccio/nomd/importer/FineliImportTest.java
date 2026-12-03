package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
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
 * The import of the Fineli open data package, on made-up foods in its tables and encoding (ISO-8859-1, semicolons,
 * decimal commas, names in capitals).
 */
class FineliImportTest extends NomdTestBase {

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    private static Map<String, String> tables() {
        Map<String, String> tables = new LinkedHashMap<>();
        tables.put("food.csv", """
                FOODID;FOODNAME;FOODTYPE;PROCESS;EDPORT;IGCLASS;IGCLASSP;FUCLASS;FUCLASSP
                99001;TESTIPUURO, KAURA;DISH;BOIL;100;DISH;NONINGR;PORRIDGE;CERDITOT
                99002;TESTIJUOMA;FOOD;IND;100;JUICE;FRUITTOT;JUICE;BEVTOT
                """);
        tables.put("foodname_EN.csv", """
                FOODID;FOODNAME;LANG
                99001;TEST PORRIDGE, OAT;EN
                99002;TEST DRINK;EN
                """);
        tables.put("foodname_FI.csv", """
                FOODID;FOODNAME;LANG
                99001;TESTIPUURO, KAURA;FI
                99002;TESTIJUOMA, MEHU;FI
                """);
        tables.put("foodname_SV.csv", """
                FOODID;FOODNAME;LANG
                99001;TESTGRÖT, HAVRE;SV
                """);
        tables.put("fuclass_EN.csv", """
                THSCODE;DESCRIPT;LANG
                PORRIDGE;Porridges;EN
                JUICE;Juices;EN
                """);
        tables.put("foodunit_EN.csv", """
                THSCODE;DESCRIPT;LANG
                DL;decilitre;EN
                PORTM;medium-sized portion;EN
                PORTTBL;Food composition table portion;EN
                """);
        tables.put("foodaddunit.csv", """
                FOODID;FOODUNIT;MASS
                99001;PORTM;250,00
                99001;DL;95,50
                99001;PORTTBL;100,00
                """);
        tables.put("component.csv", """
                EUFDNAME;COMPUNIT;CMPCLASS;CMPCLASSP
                ENERC;KJ;ENERGY;MACROCMP
                FAT;G;TOTALFAT;MACROCMP
                CHOAVL;G;TOTALCAR;MACROCMP
                PROT;G;PROTEIN;MACROCMP
                FIBC;G;FIBRE;MACROCMP
                NA;MG;MINERAL;NUTRIENT
                NACL;MG;MINERAL;NUTRIENT
                VITD;UG;VITAMIN;NUTRIENT
                F18D3N3;MG;FAPU;FATTYACID
                OA;G;ORGACID;MACROCMP
                """);
        tables.put("component_value.csv", """
                FOODID;EUFDNAME;BESTLOC;ACQTYPE;METHTYPE;METHIND
                99001;ENERC;251,04;S;S;MI0107
                99001;FAT;1,5;A;A;MI0001
                99001;CHOAVL;9,5;S;S;MI0181
                99001;PROT;2,3;A;A;MI0001
                99001;FIBC;1,2;A;A;MI0001
                99001;NA;150;A;A;MI0001
                99001;NACL;375;S;S;MI0001
                99001;VITD;0,5;A;A;MI0001
                99001;F18D3N3;25;A;A;MI0001
                99002;ENERC;180;S;S;MI0107
                99002;CHOAVL;10;S;S;MI0181
                99002;FIBC;;S;S;MI0181
                99002;NACL;25;S;S;MI0001
                99002;OA;0,8;A;A;MI0001
                """);
        return tables;
    }

    @Test
    void foodsOfThePackageAreShared() throws Exception {
        loginAdmin();
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.FINELI, zip("fineli.zip", tables()), null);

        assertThat(result.foods()).isEqualTo(2);
        assertThat(result.warnings()).anyMatch(w -> w.contains("OA (G)"))
                .noneMatch(w -> w.contains("CHOAVL") || w.contains("NACL"));

        Food porridge = foodService.findSharedBySource(FoodSources.FINELI, "99001");
        assertThat(porridge.isShared()).isTrue();
        assertThat(porridge.getName()).isEqualTo("Test porridge, oat");
        assertThat(porridge.getAliases()).containsExactly("Testipuuro, kaura", "Testgröt, havre");
        assertThat(porridge.getCategory()).isEqualTo("Porridges");
        assertThat(porridge.getSourceUrl()).isEqualTo("https://fineli.fi/fineli/en/elintarvikkeet/99001");
        assertThat(porridge.getPortions()).extracting(Portion::name, Portion::grams)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("1 medium-sized portion", 250.0),
                        org.assertj.core.groups.Tuple.tuple("1 decilitre", 95.5));
        Map<Nutrient, Double> values = foodService.getNutrients(porridge);
        // only kJ in Fineli
        assertThat(values.get(Nutrient.ENERGY)).isCloseTo(60.0, within(1e-9));
        assertThat(values.get(Nutrient.FAT)).isEqualTo(1.5);
        assertThat(values.get(Nutrient.CARBS)).isCloseTo(10.7, within(1e-9));
        // sodium as given, not from salt
        assertThat(values.get(Nutrient.SODIUM)).isEqualTo(150.0);
        // vitamin D in µg, the catalog's in IU; ALA in mg, the catalog's in g
        assertThat(values.get(Nutrient.VITAMIN_D)).isCloseTo(20.0, within(1e-9));
        assertThat(values.get(Nutrient.ALA)).isCloseTo(0.025, within(1e-12));

        Food drink = foodService.findSharedBySource(FoodSources.FINELI, "99002");
        assertThat(drink.getName()).isEqualTo("Test drink");
        assertThat(drink.getAliases()).containsExactly("Testijuoma, mehu");
        assertThat(drink.getPortions()).isEmpty();
        Map<Nutrient, Double> drinkValues = foodService.getNutrients(drink);
        // an empty fiber is unknown, so total carbohydrates are too; salt for the missing sodium
        assertThat(drinkValues).doesNotContainKeys(Nutrient.FIBER, Nutrient.CARBS);
        assertThat(drinkValues.get(Nutrient.SODIUM)).isCloseTo(10.0, within(1e-9));
    }

    @Test
    void otherZipsAreRefused() throws Exception {
        loginAdmin();
        Map<String, String> tables = tables();
        tables.remove("food.csv");
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.FINELI, zip("partial.zip", tables), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("food.csv");
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.CNF, zip("fineli-as-cnf.zip", tables()), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.FINELI_CSV.getLabel()));
        assertThat(importService.isRunning()).isFalse();
    }

    private Path zip(String name, Map<String, String> tables) throws Exception {
        Path file = dir.resolve(name);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            for (Map.Entry<String, String> table : tables.entrySet()) {
                zip.putNextEntry(new ZipEntry(table.getKey()));
                zip.write(table.getValue().replace("\n", "\r\n").getBytes(StandardCharsets.ISO_8859_1));
                zip.closeEntry();
            }
        }
        return file;
    }
}
