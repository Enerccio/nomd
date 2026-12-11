package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** nomd's data file: export, import into another account, import again, and files written by other programs. */
class DataTransferTest extends NomdTestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private DataTransferService transferService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private NutrientTargetService targetService;

    private static final LocalDate DAY = LocalDate.of(2026, 3, 14);

    private Food sharedOats() throws Exception {
        loginAdmin();
        Food oats = new Food();
        oats.setName(uniqueName("shared oats"));
        oats.setSource("test-db");
        oats.setSourceId(UUID.randomUUID().toString());
        oats = foodService.saveShared(oats);
        foodService.setNutrients(oats, Map.of(Nutrient.ENERGY, 380.0, Nutrient.FIBER, 10.0), null);
        return oats;
    }

    private static JsonObject entry(JsonObject file, String name) {
        for (JsonElement food : file.getAsJsonArray("foods")) {
            if (food.getAsJsonObject().get("name").getAsString().equals(name)) {
                return food.getAsJsonObject();
            }
        }
        throw new AssertionError("no food " + name);
    }

    @Test
    void foodsAndRecipesMoveToAnotherAccount() throws Exception {
        Food oats = sharedOats();
        login();
        Food milk = new Food();
        milk.setName(uniqueName("my milk"));
        milk.setPortions(List.of(new Portion("cup", "1 cup", 240.0)));
        milk.setDefaultPortion("cup");
        milk.setAliases(List.of("mléko"));
        milk = foodService.save(milk);
        foodService.setNutrients(milk, Map.of(Nutrient.ENERGY, 60.0, Nutrient.CALCIUM, 120.0), "label");
        Food porridge = new Food();
        porridge.setName(uniqueName("my porridge"));
        porridge.setKind(FoodKind.RECIPE);
        RecipeIngredient withOats = new RecipeIngredient();
        withOats.setFood(oats);
        withOats.setAmount(50.0);
        RecipeIngredient withMilk = new RecipeIngredient();
        withMilk.setFood(milk);
        withMilk.setAmount(1.0);
        withMilk.setPortion("cup");
        porridge = foodService.setIngredients(porridge, List.of(withOats, withMilk));
        porridge.setCookedWeight(300.0);
        porridge = foodService.computeRecipe(foodService.save(porridge));
        Map<Nutrient, Double> porridgeValues = foodService.getNutrients(porridge);

        String json = transferService.exportData();
        JsonObject file = JsonParser.parseString(json).getAsJsonObject();
        assertThat(file.get("format").getAsString()).isEqualTo("nomd");
        assertThat(file.get("version").getAsInt()).isEqualTo(1);
        JsonObject milkEntry = entry(file, milk.getName());
        assertThat(milkEntry.get("id").getAsString()).isEqualTo(milk.getUuid());
        assertThat(milkEntry.getAsJsonObject("nutrients").get("calcium").getAsDouble()).isEqualTo(120.0);
        assertThat(milkEntry.get("valueSource").getAsString()).isEqualTo("label");
        JsonObject recipe = entry(file, porridge.getName()).getAsJsonObject("recipe");
        JsonArray ingredients = recipe.getAsJsonArray("ingredients");
        // a shared food by its source and id, an own one by its id in the file
        assertThat(ingredients.get(0).getAsJsonObject().getAsJsonObject("food").get("sourceId").getAsString())
                .isEqualTo(oats.getSourceId());
        assertThat(ingredients.get(1).getAsJsonObject().getAsJsonObject("food").get("ref").getAsString())
                .isEqualTo(milk.getUuid());
        assertThat(recipe.has("valuesAsGiven")).isFalse();

        login();
        DataTransferService.Result result = transferService.importData(json);
        assertThat(result.created()).isEqualTo(2);
        assertThat(result.warnings()).isEmpty();
        Food importedMilk = foodService.search(milk.getName(), 5).getFirst();
        assertThat(importedMilk.isShared()).isFalse();
        assertThat(importedMilk.getUuid()).isNotEqualTo(milk.getUuid());
        assertThat(importedMilk.getDefaultPortion()).isEqualTo("cup");
        assertThat(importedMilk.getAliases()).containsExactly("mléko");
        Food importedPorridge = foodService.search(porridge.getName(), 5).getFirst();
        assertThat(foodService.getIngredients(importedPorridge)).extracting(RecipeIngredient::getGrams).containsExactly(50.0, 240.0);
        Map<Nutrient, Double> imported = foodService.getNutrients(importedPorridge);
        assertThat(imported.get(Nutrient.ENERGY)).isCloseTo(porridgeValues.get(Nutrient.ENERGY), within(1e-9));
        assertThat(imported.get(Nutrient.CALCIUM)).isCloseTo(120 * 2.4 * 100 / 300, within(1e-9));

        // the same file again updates the same foods: they are found by their ids written... in the other account
        // they are new foods, so the export of this account is what finds them again
        DataTransferService.Result again = transferService.importData(transferService.exportData());
        assertThat(again.created()).isZero();
        assertThat(again.updated()).isEqualTo(2);
    }

    @Test
    void aSupplementsUnitWeightAndPortionsOfUnitsMove() throws Exception {
        login();
        Food oil = new Food();
        oil.setName(uniqueName("my fish oil"));
        oil.setKind(FoodKind.SUPPLEMENT);
        oil.setUnitName("capsule");
        oil.setUnitGrams(1.4);
        oil.setPortions(List.of(Portion.ofUnits("serving", "1 serving", 2, null)));
        oil = foodService.save(oil);
        foodService.setNutrients(oil, Map.of(Nutrient.FAT, 1.0), "label");

        String json = transferService.exportData();
        JsonObject entry = entry(JsonParser.parseString(json).getAsJsonObject(), oil.getName());
        assertThat(entry.get("unitGrams").getAsDouble()).isEqualTo(1.4);
        assertThat(entry.getAsJsonArray("portions").get(0).getAsJsonObject().get("units").getAsDouble()).isEqualTo(2);

        login();
        transferService.importData(json);
        Food imported = foodService.search(oil.getName(), 5).getFirst();
        assertThat(imported.getUnitGrams()).isEqualTo(1.4);
        assertThat(imported.getPortion("serving").units()).isEqualTo(2.0);
        assertThat(imported.getPortion("serving").grams()).isCloseTo(2.8, within(1e-9));
    }

    @Test
    void filesOfOtherProgramsKeepTheirValues() throws Exception {
        Food oats = sharedOats();
        login();
        String tag = uniqueName("conv");
        String json = """
                {"format": "nomd", "version": 1, "generator": "a converter", "foods": [
                  {"id": "f1", "name": "%1$s jam", "source": "elsewhere", "sourceId": "jam-1", "valueSource": "elsewhere",
                   "nutrients": {"energy": 250, "sugars": 60, "glitter": 5}},
                  {"id": "r1", "name": "%1$s bowl", "kind": "recipe", "source": "elsewhere", "sourceId": "bowl-1",
                   "valueSource": "elsewhere", "nutrients": {"energy": 321},
                   "recipe": {"valuesAsGiven": true, "cookedWeight": 150, "ingredients": [
                     {"food": {"ref": "f1"}, "grams": 20, "note": "1 tbsp"},
                     {"food": {"source": "%2$s", "sourceId": "%3$s"}, "grams": 80},
                     {"food": {"source": "nowhere", "sourceId": "x"}, "grams": 5}]}}
                ]}""".formatted(tag, oats.getSource(), oats.getSourceId());

        DataTransferService.Result result = transferService.importData(json);
        assertThat(result.created()).isEqualTo(2);
        assertThat(result.warnings()).anyMatch(w -> w.contains("glitter")).anyMatch(w -> w.contains("nowhere x"));
        Food bowl = foodService.findBySource("elsewhere", "bowl-1");
        // as given: the file's totals, not computed from the ingredients
        assertThat(foodService.getNutrients(bowl)).containsExactly(Map.entry(Nutrient.ENERGY, 321.0));
        assertThat(foodService.getValueSource(bowl)).isEqualTo("elsewhere");
        assertThat(foodService.getIngredients(bowl)).extracting(i -> i.getFood().getId(), RecipeIngredient::getNote)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(foodService.findBySource("elsewhere", "jam-1").getId(), "1 tbsp"),
                        org.assertj.core.groups.Tuple.tuple(oats.getId(), null));
        assertThat(bowl.getRawWeight()).isEqualTo(100.0);

        // found again by source and id
        DataTransferService.Result again = transferService.importData(json.replace("\"energy\": 250", "\"energy\": 260"));
        assertThat(again.created()).isZero();
        assertThat(foodService.getNutrients(foodService.findBySource("elsewhere", "jam-1")).get(Nutrient.ENERGY)).isEqualTo(260.0);
    }

    @Test
    void theDiaryBiometricsExerciseAndTargetsMoveAndReplace() throws Exception {
        Food oats = sharedOats();
        login();
        Food milk = new Food();
        milk.setName(uniqueName("diary milk"));
        milk.setPortions(List.of(new Portion("cup", "1 cup", 240.0)));
        milk = foodService.save(milk);
        foodService.setNutrients(milk, Map.of(Nutrient.ENERGY, 60.0, Nutrient.CALCIUM, 120.0), "label");
        diaryService.log(DAY, milk, 1, "cup", "Breakfast");
        diaryService.log(DAY, oats, 50, null, "Lunch");
        dayService.setCompleted(DAY, true);
        dayService.setNote(DAY, "a good day");
        Date weighed = Date.from(Instant.parse("2026-03-14T06:30:00Z"));
        Biometric weight = new Biometric();
        weight.setMetric(Biometric.WEIGHT);
        weight.setMeasuredAt(weighed);
        weight.setValue(80.5);
        weight.setUnit("kg");
        weight.setOrigin("manual");
        biometricService.save(weight);
        Exercise run = new Exercise();
        run.setDay(DAY);
        run.setName("Run");
        run.setMinutes(30.0);
        run.setEnergy(300);
        exerciseService.save(run);
        targetService.setTarget(Nutrient.CALCIUM, 1000.0, null, 2500.0);
        Map<Nutrient, Double> totals = diaryService.totals(DAY, DAY);

        String json = transferService.exportData();
        login();
        DataTransferService.Result result = transferService.importData(json);
        assertThat(result.days()).isEqualTo(1);
        assertThat(result.entries()).isEqualTo(2);
        assertThat(result.biometrics()).isEqualTo(1);
        assertThat(result.exercises()).isEqualTo(1);
        assertThat(result.targets()).isEqualTo(1);
        assertThat(result.warnings()).isEmpty();
        assertThat(diaryService.findDay(DAY)).extracting(DiaryEntry::getGrams, DiaryEntry::getMealGroup, DiaryEntry::getUnitLabel)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(240.0, "Breakfast", "1 cup"),
                        org.assertj.core.groups.Tuple.tuple(50.0, "Lunch", null));
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.CALCIUM)).isCloseTo(totals.get(Nutrient.CALCIUM), within(1e-9));
        assertThat(dayService.findDay(DAY).isCompleted()).isTrue();
        assertThat(dayService.findDay(DAY).getNote()).isEqualTo("a good day");
        assertThat(biometricService.findRange(Biometric.WEIGHT, new Date(0), new Date(Long.MAX_VALUE)))
                .extracting(b -> b.getMeasuredAt().getTime(), Biometric::getValue)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(weighed.getTime(), 80.5));
        assertThat(exerciseService.findDays(DAY, DAY)).extracting(Exercise::getName, Exercise::getEnergy)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Run", 300.0));
        assertThat(targetService.findTarget(Nutrient.CALCIUM).getUpperLimit()).isEqualTo(2500.0);

        // the same file again replaces the day and updates the measurement: nothing doubles
        transferService.importData(transferService.exportData());
        assertThat(diaryService.findDay(DAY)).hasSize(2);
        assertThat(exerciseService.findDays(DAY, DAY)).hasSize(1);
        assertThat(biometricService.findRange(Biometric.WEIGHT, new Date(0), new Date(Long.MAX_VALUE))).hasSize(1);
    }

    @Test
    void aConvertersDiaryKeepsWhereItCameFrom() throws Exception {
        Food oats = sharedOats();
        login();
        String json = """
                {"format": "nomd", "version": 1, "generator": "a converter",
                 "foods": [{"id": "jam", "name": "%1$s jam", "nutrients": {"energy": 250}}],
                 "diary": [{"day": "2026-03-15", "completed": true, "entries": [
                   {"food": {"ref": "jam"}, "amount": 1, "grams": 20, "unitLabel": "1.00 Serving", "time": "08:15",
                    "meal": "Breakfast", "origin": {"name": "Jam, home made", "id": "food-1"}},
                   {"food": {"source": "%2$s", "sourceId": "%3$s"}, "grams": 40, "time": "late"},
                   {"food": {"source": "nowhere", "sourceId": "x"}, "grams": 5},
                   {"food": {"ref": "jam"}}]}],
                 "biometrics": [{"metric": "hr_avg", "at": "2026-03-15", "value": 62, "unit": "bpm", "origin": "garmin"},
                   {"metric": "Weight!", "at": "2026-03-15T07:00", "value": 80}],
                 "exercise": [{"day": "2026-03-15", "name": "Walk", "minutes": 40, "energy": 150, "origin": "garmin"}],
                 "targets": [{"nutrient": "glitter", "minimum": 1}]}""".formatted(uniqueName("conv"), oats.getSource(), oats.getSourceId());

        DataTransferService.Result result = transferService.importData(json);
        assertThat(result.entries()).isEqualTo(2);
        assertThat(result.biometrics()).isEqualTo(1);
        assertThat(result.exercises()).isEqualTo(1);
        assertThat(result.targets()).isZero();
        assertThat(result.warnings()).anyMatch(w -> w.contains("late")).anyMatch(w -> w.contains("nowhere x"))
                .anyMatch(w -> w.contains("no amount")).anyMatch(w -> w.contains("Weight!")).anyMatch(w -> w.contains("glitter"));
        LocalDate day = LocalDate.of(2026, 3, 15);
        DiaryEntry jam = diaryService.findDay(day).stream().filter(e -> e.getOriginId() != null).findFirst().orElseThrow();
        assertThat(jam.getGrams()).isEqualTo(20.0);
        assertThat(jam.getUnitLabel()).isEqualTo("1.00 Serving");
        assertThat(jam.getTime()).isEqualTo("08:15");
        assertThat(jam.getOriginName()).isEqualTo("Jam, home made");
        assertThat(jam.getOriginId()).isEqualTo("food-1");
        assertThat(dayService.findDay(day).isCompleted()).isTrue();
        // a date alone is the start of that day in the server's zone
        assertThat(biometricService.findRange("hr_avg", new Date(0), new Date(Long.MAX_VALUE)).getFirst().getMeasuredAt().getTime())
                .isEqualTo(LocalDateTime.of(2026, 3, 15, 0, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
    }

    @Test
    void otherFilesAreRefused() throws Exception {
        login();
        assertThatThrownBy(() -> transferService.importData("{\"format\": \"nomd-foods\", \"version\": 1, \"foods\": []}")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nomd data file");
        assertThatThrownBy(() -> transferService.importData("{\"format\": \"nomd\", \"version\": 2, \"foods\": []}"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("version 2");
        assertThatThrownBy(() -> transferService.importData("not json")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> transferService.importData("""
                {"format": "nomd", "version": 1, "foods": [{"id": "a", "name": "x"}, {"id": "a", "name": "y"}]}"""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("\"a\"");
        assertThatThrownBy(() -> transferService.importData("""
                {"format": "nomd", "version": 1, "foods": [
                  {"id": "a", "name": "loop a", "recipe": {"ingredients": [{"food": {"ref": "b"}, "grams": 1}]}},
                  {"id": "b", "name": "loop b", "recipe": {"ingredients": [{"food": {"ref": "a"}, "grams": 1}]}}]}"""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("contains itself");
    }
}
