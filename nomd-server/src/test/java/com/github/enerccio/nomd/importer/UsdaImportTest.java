package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The import of FoodData Central's JSON downloads, on made-up foods in the shape of the three datasets.
 */
class UsdaImportTest extends NomdTestBase {

    /** SR Legacy: energy as 208, portions with an undetermined unit and a modifier, a nutrient nomd lacks. */
    private static final String SR_LEGACY = """
            {"SRLegacyFoods": [
              {"fdcId": 9100001, "description": "Test cheese, hard", "dataType": "SR Legacy",
               "foodCategory": {"description": "Dairy and Egg Products"},
               "nutrientConversionFactors": [], "inputFoods": [],
               "foodNutrients": [
                 {"type": "FoodNutrient", "id": 1, "amount": 400.0, "nutrient": {"id": 1008, "number": "208", "name": "Energy", "unitName": "kcal"}},
                 {"type": "FoodNutrient", "id": 2, "amount": 1674.0, "nutrient": {"id": 1062, "number": "268", "name": "Energy", "unitName": "kJ"}},
                 {"type": "FoodNutrient", "id": 3, "amount": 25.0, "nutrient": {"id": 1003, "number": "203", "name": "Protein", "unitName": "g"}},
                 {"type": "FoodNutrient", "id": 4, "amount": 700.0, "nutrient": {"id": 1087, "number": "301", "name": "Calcium, Ca", "unitName": "mg"}},
                 {"type": "FoodNutrient", "id": 5, "amount": 1.5, "nutrient": {"id": 1269, "number": "618", "name": "PUFA 18:2", "unitName": "g"}},
                 {"type": "FoodNutrient", "id": 6, "amount": 0.2, "nutrient": {"id": 9999, "number": "999", "name": "Mystery acid", "unitName": "g"}},
                 {"type": "FoodNutrient", "id": 7, "nutrient": {"id": 1005, "number": "205", "name": "Carbohydrate, by difference", "unitName": "g"}}
               ],
               "foodPortions": [
                 {"id": 11, "amount": 1.0, "gramWeight": 28.35, "sequenceNumber": 1, "modifier": "oz",
                  "measureUnit": {"id": 9999, "name": "undetermined", "abbreviation": "undetermined"}},
                 {"id": 12, "amount": 1.0, "gramWeight": 5.0, "sequenceNumber": 2, "modifier": "cubic inch",
                  "measureUnit": {"id": 9999, "name": "undetermined", "abbreviation": "undetermined"}},
                 {"id": 13, "amount": 1.0, "gramWeight": 0, "sequenceNumber": 3, "modifier": "nothing"}
               ]}
            ]}""";

    /** Foundation: energy only by Atwater factors, sugars as 269.3, vitamin D in µg, uppercase units. */
    private static final String FOUNDATION = """
            {"FoundationFoods": [
              {"fdcId": 9100002, "description": "Test lentils, dry", "dataType": "Foundation",
               "foodCategory": {"description": "Legumes and Legume Products"},
               "foodNutrients": [
                 {"amount": 352.0, "nutrient": {"id": 2047, "number": "957", "name": "Energy (Atwater General Factors)", "unitName": "KCAL"}},
                 {"amount": 340.0, "nutrient": {"id": 2048, "number": "958", "name": "Energy (Atwater Specific Factors)", "unitName": "KCAL"}},
                 {"amount": 2.1, "nutrient": {"id": 2000, "number": "269.3", "name": "Sugars, Total", "unitName": "G"}},
                 {"amount": 0.5, "nutrient": {"id": 1114, "number": "328", "name": "Vitamin D (D2 + D3)", "unitName": "UG"}},
                 {"amount": 180.0, "nutrient": {"id": 1190, "number": "435", "name": "Folate, DFE", "unitName": "µg"}},
                 {"amount": 40.0, "nutrient": {"id": 1102, "number": "316", "name": "Molybdenum, Mo", "unitName": "µg"}},
                 {"amount": 0.12, "nutrient": {"id": 1278, "number": "837", "name": "PUFA 20:5c", "unitName": "g"}},
                 {"amount": 0.3, "nutrient": {"id": 1280, "number": "839", "name": "PUFA 22:6 c", "unitName": "g"}},
                 {"amount": 0.25, "nutrient": {"id": 1232, "number": "526", "name": "Cysteine", "unitName": "g"}}
               ],
               "foodPortions": [
                 {"amount": 1.0, "gramWeight": 192.0, "sequenceNumber": 1, "modifier": "",
                  "measureUnit": {"name": "cup", "abbreviation": "cup"}},
                 {"id": 312701, "amount": 1.0, "gramWeight": 35.0, "sequenceNumber": 1,
                  "measureUnit": {"id": 1121, "name": "RACC", "abbreviation": "RACC"}}
               ]}
            ]}""";

    /** FNDDS: whole portion descriptions and the WWEIA category. */
    private static final String FNDDS = """
            {"SurveyFoods": [
              {"fdcId": 9100003, "description": "Test soup, vegetable", "dataType": "Survey (FNDDS)", "foodCode": 1,
               "wweiaFoodCategory": {"wweiaFoodCategoryCode": 1, "wweiaFoodCategoryDescription": "Soups"},
               "foodNutrients": [
                 {"amount": 40.0, "nutrient": {"number": "208", "name": "Energy", "unitName": "kcal"}}
               ],
               "foodPortions": [
                 {"portionDescription": "1 cup", "gramWeight": 245.0, "sequenceNumber": 1},
                 {"portionDescription": "Quantity not specified", "gramWeight": 245.0, "sequenceNumber": 2}
               ]}
            ]}""";

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    @Autowired
    private NutrientEstimateService estimateService;

    @TempDir
    Path dir;

    @Test
    void srLegacyFoodsAreSharedWithTheirValuesAndPortions() throws Exception {
        loginAdmin();
        List<Integer> progress = new ArrayList<>();
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.USDA_SR_LEGACY, json("sr.json", SR_LEGACY), progress::add);

        assertThat(result.foods()).isEqualTo(1);
        assertThat(result.refreshed()).isZero();
        assertThat(result.warnings()).anyMatch(w -> w.contains("999 Mystery acid"));
        Food cheese = foodService.findBySource(FoodSources.USDA_SR_LEGACY, "9100001");
        assertThat(cheese.isShared()).isTrue();
        assertThat(cheese.getName()).isEqualTo("Test cheese, hard");
        assertThat(cheese.getCategory()).isEqualTo("Dairy and Egg Products");
        assertThat(cheese.getProvenance()).isEqualTo(Provenance.DATABASE);
        assertThat(cheese.getSourceUrl()).isEqualTo("https://fdc.nal.usda.gov/food-details/9100001/nutrients");
        assertThat(cheese.getPortions()).extracting(p -> p.key() + " " + p.name() + "=" + p.grams())
                .containsExactly("u11 1 oz=28.35", "u12 1 cubic inch=5.0");

        Map<Nutrient, Double> values = foodService.getNutrients(cheese);
        // the carbohydrate row has no amount: unknown, not zero; 268 (kJ) is not used when 208 is there
        assertThat(values).containsOnlyKeys(Nutrient.ENERGY, Nutrient.PROTEIN, Nutrient.CALCIUM, Nutrient.LA);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(400.0);
        assertThat(values.get(Nutrient.CALCIUM)).isEqualTo(700.0);
        assertThat(values.get(Nutrient.LA)).isEqualTo(1.5);

        // every user sees it
        login();
        assertThat(foodService.findBySource(FoodSources.USDA_SR_LEGACY, "9100001")).isNotNull();
    }

    @Test
    void foundationFoodsInTheZipUseTheStandInNumbersAndConvertUnits() throws Exception {
        loginAdmin();
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.USDA_FOUNDATION, zip("foundation.zip", "foundation.json", FOUNDATION), null);

        assertThat(result.foods()).isEqualTo(1);
        Food lentils = foodService.findBySource(FoodSources.USDA_FOUNDATION, "9100002");
        Map<Nutrient, Double> values = foodService.getNutrients(lentils);
        // the specific factors before the general ones
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(340.0);
        assertThat(values.get(Nutrient.SUGARS)).isEqualTo(2.1);
        assertThat(values.get(Nutrient.VITAMIN_D)).isCloseTo(20.0, within(1e-9));
        assertThat(values.get(Nutrient.FOLATE)).isCloseTo(180.0, within(1e-9));
        assertThat(values.get(Nutrient.MOLYBDENUM)).isCloseTo(40.0, within(1e-9));
        assertThat(values.get(Nutrient.EPA)).isEqualTo(0.12);
        assertThat(values.get(Nutrient.DHA)).isEqualTo(0.3);
        assertThat(values.get(Nutrient.CYSTINE)).isEqualTo(0.25);
        // the second portion repeats the sequence number: its FDC id keys it
        assertThat(lentils.getPortions()).extracting(p -> p.key() + " " + p.name() + "=" + p.grams())
                .containsExactly("s1 1 cup=192.0", "u312701 1 serving (RACC)=35.0");
    }

    @Test
    void fnddsFoodsKeepTheirPortionDescriptions() throws Exception {
        loginAdmin();
        importService.importFile(FoodDatabase.USDA_FNDDS, json("fndds.json", FNDDS), null);

        Food soup = foodService.findBySource(FoodSources.USDA_FNDDS, "9100003");
        assertThat(soup.getCategory()).isEqualTo("Soups");
        assertThat(soup.getPortions()).extracting(p -> p.name() + "=" + p.grams())
                .containsExactly("1 cup=245.0", "Quantity not specified=245.0");
    }

    @Test
    void importingAgainRefreshesTheUsedFoodsAndKeepsThoseNoLongerThere() throws Exception {
        loginAdmin();
        String first = SR_LEGACY.replace("9100001", "9100011");
        importService.importFile(FoodDatabase.USDA_SR_LEGACY, json("a.json", first), null);
        // used: cached in the main database
        Food food = foodService.findBySource(FoodSources.USDA_SR_LEGACY, "9100011");
        assertThat(food.getId()).isNotNull();

        FoodDatabaseImportService.Result again = importService.importFile(FoodDatabase.USDA_SR_LEGACY, json("b.json",
                first.replace("Test cheese, hard", "Test cheese, aged").replace("\"amount\": 25.0", "\"amount\": 26.0")), null);
        assertThat(again.refreshed()).isEqualTo(1);
        Food updated = foodService.findBySource(FoodSources.USDA_SR_LEGACY, "9100011");
        assertThat(updated.getId()).isEqualTo(food.getId());
        assertThat(updated.getName()).isEqualTo("Test cheese, aged");
        assertThat(foodService.getNutrients(updated).get(Nutrient.PROTEIN)).isEqualTo(26.0);

        // a release without the food: the cached copy stays as it was
        FoodDatabaseImportService.Result third = importService.importFile(FoodDatabase.USDA_SR_LEGACY,
                json("c.json", first.replace("9100011", "9100012")), null);
        assertThat(third.refreshed()).isZero();
        Food kept = foodService.findBySource(FoodSources.USDA_SR_LEGACY, "9100011");
        assertThat(kept.getId()).isEqualTo(food.getId());
        assertThat(foodService.getNutrients(kept).get(Nutrient.PROTEIN)).isEqualTo(26.0);
    }

    @Test
    void aDatabaseFoodIsTransientUntilUsedAndItsUsesFollowANewRelease() throws Exception {
        loginAdmin();
        String first = SR_LEGACY.replace("9100001", "9100031").replace("Test cheese, hard", "Test cheese, smoked");
        importService.importFile(FoodDatabase.USDA_SR_LEGACY, json("a.json", first), null);

        login();
        Food found = foodService.search("Test cheese smoked", 10).getFirst();
        assertThat(found.getId()).isNull();
        assertThat(found.isTransient()).isTrue();
        assertThat(foodService.getNutrients(found).get(Nutrient.PROTEIN)).isEqualTo(25.0);
        assertThat(foodService.findSharedBySource(FoodSources.USDA_SR_LEGACY, "9100031")).isNull();

        // logging it stores a copy; a recipe uses the same copy
        DiaryEntry entry = diaryEntryService.log(java.time.LocalDate.of(2026, 1, 5), found, 2, "u11", null);
        Food cached = entry.getFood();
        assertThat(cached.getId()).isNotNull();
        assertThat(cached.isShared()).isTrue();
        assertThat(entry.getGrams()).isEqualTo(56.7);
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(foodService.search("Test cheese smoked", 10).getFirst());
        ingredient.setAmount(100.0);
        Food recipe = new Food();
        recipe.setName("Cheese plate");
        recipe.setKind(FoodKind.RECIPE);
        recipe = foodService.setIngredients(recipe, List.of(ingredient));
        assertThat(foodService.getIngredients(recipe).getFirst().getFood().getId()).isEqualTo(cached.getId());
        assertThat(foodService.getNutrients(recipe).get(Nutrient.PROTEIN)).isEqualTo(25.0);

        // the next release: an ounce weighs 30 g now and there is more protein
        loginAdmin();
        FoodDatabaseImportService.Result again = importService.importFile(FoodDatabase.USDA_SR_LEGACY, json("b.json",
                first.replace("\"gramWeight\": 28.35", "\"gramWeight\": 30.0").replace("\"amount\": 25.0", "\"amount\": 27.0")), null);
        assertThat(again.refreshed()).isEqualTo(1);
        DiaryEntry followed = diaryEntryService.find(entry.getId());
        assertThat(followed.getAmount()).isEqualTo(2.0);
        assertThat(followed.getGrams()).isEqualTo(60.0);
        assertThat(foodService.getNutrients(foodService.find(recipe.getId())).get(Nutrient.PROTEIN)).isEqualTo(27.0);
    }

    @Test
    void brandedFoodsComeWithBrandBarcodeAndServing() throws Exception {
        loginAdmin();
        importService.importFile(FoodDatabase.USDA_BRANDED, json("branded.json", """
                {"BrandedFoods": [
                  {"fdcId": 9100041, "description": "TEST OAT COOKIES", "dataType": "Branded",
                   "brandOwner": "Test Bakery Inc.", "brandName": "", "gtinUpc": "000123456789",
                   "servingSize": 30.0, "servingSizeUnit": "GRM", "householdServingFullText": "2 cookies",
                   "brandedFoodCategory": "Cookies & Biscuits",
                   "foodNutrients": [
                     {"amount": 467.0, "nutrient": {"id": 1008, "number": "208", "name": "Energy", "unitName": "KCAL"}},
                     {"amount": 6.67, "nutrient": {"id": 1003, "number": "203", "name": "Protein", "unitName": "G"}}
                   ],
                   "foodPortions": []}
                ]}"""), null);

        login();
        Food cookies = foodService.findByBarcode("000123456789").getFirst();
        assertThat(cookies.isTransient()).isTrue();
        assertThat(cookies.getSource()).isEqualTo(FoodSources.USDA_BRANDED);
        assertThat(cookies.getName()).isEqualTo("Test oat cookies");
        // the brand name is empty: the owner, as written
        assertThat(cookies.getBrand()).isEqualTo("Test Bakery Inc.");
        assertThat(cookies.getCategory()).isEqualTo("Cookies & Biscuits");
        assertThat(cookies.getPortions()).extracting(p -> p.key() + " " + p.name() + "=" + p.grams())
                .containsExactly("serving 2 cookies (30 g)=30.0");
        assertThat(foodService.getNutrients(cookies).get(Nutrient.ENERGY)).isEqualTo(467.0);
        assertThat(foodService.search("Test bakery oat", 10)).extracting(Food::getSourceId).containsExactly("9100041");
    }

    @Test
    void otherFilesAreRefused() throws Exception {
        loginAdmin();
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.USDA_FOUNDATION, json("branded.json",
                "{\"BrandedFoods\": [{\"fdcId\": 1, \"description\": \"x\", \"dataType\": \"Branded\"}]}"), null))
                .isInstanceOf(FoodDatabaseImportService.WrongFileException.class);
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.USDA_FOUNDATION, json("empty.json", "{\"other\": 1}"), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.USDA_FOUNDATION, json("broken.json", "not json at all"), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.USDA_FOUNDATION, zip("nojson.zip", "readme.txt", "hello"), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(importService.isRunning()).isFalse();
    }

    @Test
    void aFileOfAnotherDatabaseIsRefusedBeforeAnythingIsWritten() throws Exception {
        loginAdmin();
        // SR Legacy's JSON uploaded as Foundation Foods: the same format, another database
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.USDA_FOUNDATION,
                json("sr-as-foundation.json", SR_LEGACY.replace("9100001", "9100021")), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class, e -> {
                    assertThat(e.getExpected()).isEqualTo(FoodDatabase.USDA_FOUNDATION);
                    assertThat(e.getFound()).isEqualTo(FoodDatabase.USDA_SR_LEGACY.getLabel());
                });
        assertThat(foodService.findBySource(FoodSources.USDA_SR_LEGACY, "9100021")).isNull();
        // a USDA JSON uploaded as BLS: another format
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.BLS, json("usda-as-bls.json", SR_LEGACY), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class,
                        e -> assertThat(e.getFound()).isEqualTo(FoodDatabase.Format.USDA_JSON.getLabel()));
        // nothing nomd knows
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.USDA_SR_LEGACY, json("text.json", "hello"), null))
                .isInstanceOfSatisfying(FoodDatabaseImportService.WrongFileException.class, e -> assertThat(e.getFound()).isNull());
        assertThat(importService.isRunning()).isFalse();
    }

    @Test
    void aDatabaseFoodNotUsedYetIsAReferenceForVitaminsAndMinerals() throws Exception {
        loginAdmin();
        String first = SR_LEGACY.replace("9100001", "9100041").replace("Test cheese, hard", "Test cheese, grated");
        importService.importFile(FoodDatabase.USDA_SR_LEGACY, json("r.json", first), null);

        login();
        Food reference = foodService.search("Test cheese grated", 10).getFirst();
        assertThat(reference.isTransient()).isTrue();
        Food own = new Food();
        own.setName(uniqueName("cheese from the market"));
        own = foodService.save(own);
        foodService.setNutrients(own, java.util.Map.of(Nutrient.ENERGY, 390.0, Nutrient.PROTEIN, 24.0), null);

        java.util.List<NutrientEstimateService.ReferencePart> parts =
                java.util.List.of(new NutrientEstimateService.ReferencePart(reference, 100));
        assertThat(estimateService.referenceValues(own, parts, java.util.Set.of()))
                .containsEntry(Nutrient.CALCIUM, 700.0);
        estimateService.saveReferenced(own, java.util.Map.of(Nutrient.CALCIUM, 700.0), parts);
        assertThat(foodService.getNutrients(own)).containsEntry(Nutrient.CALCIUM, 700.0);
        // the reference is only read, not stored
        assertThat(foodService.findSharedBySource(FoodSources.USDA_SR_LEGACY, "9100041")).isNull();
    }

    @Test
    void onlyAdministratorsImport() throws Exception {
        login();
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.USDA_FNDDS, json("user.json", FNDDS), null))
                .isInstanceOf(SecurityException.class);
    }

    private Path json(String name, String text) throws Exception {
        return Files.writeString(dir.resolve(name), text, StandardCharsets.UTF_8);
    }

    private Path zip(String name, String entry, String text) throws Exception {
        Path file = dir.resolve(name);
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("FoodData_Central/" + entry));
            zip.write(text.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return file;
    }
}
