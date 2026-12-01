package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.CronometerImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Imports a real export into the test database and prints what came of it. Runs only when given the folder with
 * {@code nomd-custom-foods.json} and {@code nomd-custom-recipes.json}
 * ({@code -Dnomd.cronometer.dir=...}); the files are the user's and never part of the repository.
 */
@EnabledIfSystemProperty(named = "nomd.cronometer.dir", matches = ".+")
class CronometerRealDataTest extends NomdTestBase {

    @Autowired
    private CronometerImportService importService;

    @Autowired
    private FoodService foodService;

    @Test
    void importsTheExport() throws Exception {
        Path dir = Path.of(System.getProperty("nomd.cronometer.dir"));
        login();
        long start = System.currentTimeMillis();
        CronometerImportService.Result foods = importService.importFile(Files.readString(dir.resolve("nomd-custom-foods.json")));
        CronometerImportService.Result recipes = importService.importFile(Files.readString(dir.resolve("nomd-custom-recipes.json")));
        long ms = System.currentTimeMillis() - start;

        List<Food> all = foodService.findAllForUser();
        int withEnergy = 0;
        int recipesWithValues = 0;
        for (Food food : all) {
            Map<Nutrient, Double> values = foodService.getNutrients(food);
            if (values.containsKey(Nutrient.ENERGY)) {
                withEnergy++;
            }
            if (food.getKind() == FoodKind.RECIPE && !values.isEmpty()) {
                recipesWithValues++;
            }
        }
        Map<String, Integer> sources = new TreeMap<>();
        for (Food food : all) {
            sources.merge(food.getSource(), 1, Integer::sum);
        }
        Map<String, Integer> warningKinds = new TreeMap<>();
        for (String w : foods.warnings()) {
            warningKinds.merge(kind(w), 1, Integer::sum);
        }
        for (String w : recipes.warnings()) {
            warningKinds.merge(kind(w), 1, Integer::sum);
        }
        System.out.println("CRONOMETER IMPORT: " + ms + " ms; foods " + foods.foods() + ", recipes " + recipes.recipes()
                + ", placeholders " + recipes.placeholders() + "; foods in nomd " + all.size() + " " + sources
                + "; with energy " + withEnergy + "; recipes with values " + recipesWithValues
                + "; warnings " + warningKinds);
        System.out.println("CRONOMETER IMPORT check: own foods from cronometer " + all.stream()
                .filter(f -> FoodSources.CRONOMETER.equals(f.getSource())).count());
    }

    /** The kind of a warning without the names in it. */
    private static String kind(String warning) {
        return warning.replaceAll("\"[^\"]*\"", "\"…\"");
    }
}
