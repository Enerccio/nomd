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
 * The import of the Ciqual XML package, on made-up foods in its tables, layout and encoding (Windows-1252, one field
 * per line, a bare "&amp;" in a name).
 */
class CiqualImportTest extends NomdTestBase {

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    private static String record(String tag, String... fields) {
        StringBuilder xml = new StringBuilder("   <" + tag + ">\n");
        for (int i = 0; i < fields.length; i += 2) {
            xml.append("      <").append(fields[i]).append("> ").append(fields[i + 1]).append(" </").append(fields[i])
                    .append(">\n");
        }
        return xml.append("   </").append(tag).append(">\n").toString();
    }

    private static String table(String... records) {
        return "<?xml version=\"1.0\" encoding=\"windows-1252\" ?>\n<TABLE>\n" + String.join("", records) + "</TABLE>\n";
    }

    private static String compo(String food, String constituent, String value) {
        return "   <COMPO>\n      <alim_code> " + food + " </alim_code>\n      <const_code> " + constituent
                + " </const_code>\n      <teneur> " + value + " </teneur>\n      <min missing=\" \" />\n"
                + "      <max missing=\" \" />\n      <code_confiance> C </code_confiance>\n   </COMPO>\n";
    }

    private static Map<String, String> tables() {
        Map<String, String> tables = new LinkedHashMap<>();
        tables.put("alim_2020_07_07.xml", table(
                record("ALIM", "alim_code", "99801", "alim_nom_fr", "Fromage test, pâte dure", "alim_nom_eng",
                        "Test cheese, hard", "alim_grp_code", "05", "alim_ssgrp_code", "0502"),
                record("ALIM", "alim_code", "99802", "alim_nom_fr", "Sauce test aigre & douce", "alim_nom_eng", "-",
                        "alim_grp_code", "05", "alim_ssgrp_code", "0599")));
        tables.put("alim_grp_2020_07_07.xml", table(
                record("ALIM_GRP", "alim_grp_code", "05", "alim_grp_nom_fr", "produits laitiers", "alim_grp_nom_eng",
                        "milk and milk products", "alim_ssgrp_code", "0502", "alim_ssgrp_nom_fr", "fromages",
                        "alim_ssgrp_nom_eng", "cheese")));
        tables.put("const_2020_07_07.xml", table(
                record("CONST", "const_code", "327", "const_nom_fr", "Energie (kJ/100 g)", "const_nom_eng",
                        "Energy, Regulation EU No 1169/2011 (kJ/100g)"),
                record("CONST", "const_code", "328", "const_nom_fr", "Energie (kcal/100 g)", "const_nom_eng",
                        "Energy, Regulation EU No 1169/2011 (kcal/100g)"),
                record("CONST", "const_code", "10004", "const_nom_fr", "Sel (g/100 g)", "const_nom_eng", "Salt (g/100g)"),
                record("CONST", "const_code", "10110", "const_nom_fr", "Sodium (mg/100 g)", "const_nom_eng", "Sodium (mg/100g)"),
                record("CONST", "const_code", "10170", "const_nom_fr", "Chlorure (mg/100 g)", "const_nom_eng", "Chloride (mg/100g)"),
                record("CONST", "const_code", "10340", "const_nom_fr", "Sélénium (µg/100 g)", "const_nom_eng", "Selenium (µg/100g)"),
                record("CONST", "const_code", "25000", "const_nom_fr", "Protéines (g/100 g)", "const_nom_eng", "Protein (g/100g)"),
                record("CONST", "const_code", "31000", "const_nom_fr", "Glucides (g/100 g)", "const_nom_eng", "Carbohydrate (g/100g)"),
                record("CONST", "const_code", "34100", "const_nom_fr", "Fibres (g/100 g)", "const_nom_eng", "Fibres (g/100g)"),
                record("CONST", "const_code", "51200", "const_nom_fr", "Rétinol (µg/100 g)", "const_nom_eng", "Retinol (µg/100g)"),
                record("CONST", "const_code", "51330", "const_nom_fr", "Beta-Carotène (µg/100 g)", "const_nom_eng", "Beta-carotene (µg/100g)"),
                record("CONST", "const_code", "52100", "const_nom_fr", "Vitamine D (µg/100 g)", "const_nom_eng", "Vitamin D (µg/100g)"),
                record("CONST", "const_code", "56600", "const_nom_fr", "Vitamine B12 (µg/100 g)", "const_nom_eng", "Vitamin B12 (µg/100g)")));
        tables.put("compo_2020_07_07.xml", table(
                compo("99801", "327", "1640"), compo("99801", "328", "395"), compo("99801", "10110", "620"),
                compo("99801", "10170", "900"), compo("99801", "10340", "7,5"), compo("99801", "25000", "28,1"),
                compo("99801", "31000", "traces"), compo("99801", "34100", "0"), compo("99801", "52100", "< 0,5"),
                compo("99801", "56600", "-"), compo("99801", "51200", "250"), compo("99801", "51330", "120"),
                compo("99802", "51330", "600"),
                compo("99802", "327", "600"), compo("99802", "328", "-"), compo("99802", "10004", "1,5"),
                compo("99802", "31000", "30,2")));
        return tables;
    }

    @Test
    void foodsOfTheXmlPackageAreShared() throws Exception {
        loginAdmin();
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.CIQUAL, zip("ciqual.zip", tables()), null);

        assertThat(result.foods()).isEqualTo(2);
        assertThat(result.warnings()).anyMatch(w -> w.contains("10170 Chloride"))
                .noneMatch(w -> w.contains("10004") || w.contains("31000") || w.contains("327 "));

        Food cheese = foodService.findBySource(FoodSources.CIQUAL, "99801");
        assertThat(cheese.isShared()).isTrue();
        assertThat(cheese.getName()).isEqualTo("Test cheese, hard");
        assertThat(cheese.getAliases()).containsExactly("Fromage test, pâte dure");
        assertThat(cheese.getCategory()).isEqualTo("milk and milk products/cheese");
        Map<Nutrient, Double> values = foodService.getNutrients(cheese);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(395.0);
        assertThat(values.get(Nutrient.PROTEIN)).isEqualTo(28.1);
        assertThat(values.get(Nutrient.SELENIUM)).isEqualTo(7.5);
        // traces of available carbohydrates and no fiber: 0 in all
        assertThat(values.get(Nutrient.CARBS)).isZero();
        // below a limit is 0
        assertThat(values.get(Nutrient.VITAMIN_D)).isZero();
        assertThat(values).doesNotContainKey(Nutrient.VITAMIN_B12);
        // vitamin A as RAE from retinol and beta-carotene / 12
        assertThat(values.get(Nutrient.VITAMIN_A)).isCloseTo(260.0, within(1e-9));

        Food sauce = foodService.findBySource(FoodSources.CIQUAL, "99802");
        // no English name: the French one, with its bare "&"; the group without a known subgroup
        assertThat(sauce.getName()).isEqualTo("Sauce test aigre & douce");
        assertThat(sauce.getCategory()).isEqualTo("milk and milk products");
        Map<Nutrient, Double> sauceValues = foodService.getNutrients(sauce);
        assertThat(sauceValues.get(Nutrient.ENERGY)).isCloseTo(600 / 4.184, within(1e-9));
        // without fiber, total carbohydrates are unknown
        // without retinol, vitamin A is unknown too
        assertThat(sauceValues).doesNotContainKeys(Nutrient.CARBS, Nutrient.VITAMIN_A);
        assertThat(sauceValues.get(Nutrient.SODIUM)).isCloseTo(600.0, within(1e-9));
    }

    @Test
    void otherZipsAreRefused() throws Exception {
        loginAdmin();
        Map<String, String> tables = tables();
        tables.remove("const_2020_07_07.xml");
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.CIQUAL, zip("partial.zip", tables), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("const_");
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.CNF, zip("ciqual-as-cnf.zip", tables()), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.CIQUAL_XML.getLabel()));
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
