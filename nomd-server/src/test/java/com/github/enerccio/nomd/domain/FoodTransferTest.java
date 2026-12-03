package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.FoodTransferService;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** nomd's foods file: export, import into another account, import again, and files written by other programs. */
class FoodTransferTest extends NomdTestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodTransferService transferService;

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

        String json = transferService.exportFoods();
        JsonObject file = JsonParser.parseString(json).getAsJsonObject();
        assertThat(file.get("format").getAsString()).isEqualTo("nomd-foods");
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
        FoodTransferService.Result result = transferService.importFoods(json);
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
        FoodTransferService.Result again = transferService.importFoods(transferService.exportFoods());
        assertThat(again.created()).isZero();
        assertThat(again.updated()).isEqualTo(2);
    }

    @Test
    void filesOfOtherProgramsKeepTheirValues() throws Exception {
        Food oats = sharedOats();
        login();
        String tag = uniqueName("conv");
        String json = """
                {"format": "nomd-foods", "version": 1, "generator": "a converter", "foods": [
                  {"id": "f1", "name": "%1$s jam", "source": "elsewhere", "sourceId": "jam-1", "valueSource": "elsewhere",
                   "nutrients": {"energy": 250, "sugars": 60, "glitter": 5}},
                  {"id": "r1", "name": "%1$s bowl", "kind": "recipe", "source": "elsewhere", "sourceId": "bowl-1",
                   "valueSource": "elsewhere", "nutrients": {"energy": 321},
                   "recipe": {"valuesAsGiven": true, "cookedWeight": 150, "ingredients": [
                     {"food": {"ref": "f1"}, "grams": 20, "note": "1 tbsp"},
                     {"food": {"source": "%2$s", "sourceId": "%3$s"}, "grams": 80},
                     {"food": {"source": "nowhere", "sourceId": "x"}, "grams": 5}]}}
                ]}""".formatted(tag, oats.getSource(), oats.getSourceId());

        FoodTransferService.Result result = transferService.importFoods(json);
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
        FoodTransferService.Result again = transferService.importFoods(json.replace("\"energy\": 250", "\"energy\": 260"));
        assertThat(again.created()).isZero();
        assertThat(foodService.getNutrients(foodService.findBySource("elsewhere", "jam-1")).get(Nutrient.ENERGY)).isEqualTo(260.0);
    }

    @Test
    void otherFilesAreRefused() throws Exception {
        login();
        assertThatThrownBy(() -> transferService.importFoods("{\"foods\": []}")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nomd-foods");
        assertThatThrownBy(() -> transferService.importFoods("{\"format\": \"nomd-foods\", \"version\": 2, \"foods\": []}"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("version 2");
        assertThatThrownBy(() -> transferService.importFoods("not json")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> transferService.importFoods("""
                {"format": "nomd-foods", "version": 1, "foods": [{"id": "a", "name": "x"}, {"id": "a", "name": "y"}]}"""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("\"a\"");
        assertThatThrownBy(() -> transferService.importFoods("""
                {"format": "nomd-foods", "version": 1, "foods": [
                  {"id": "a", "name": "loop a", "recipe": {"ingredients": [{"food": {"ref": "b"}, "grams": 1}]}},
                  {"id": "b", "name": "loop b", "recipe": {"ingredients": [{"food": {"ref": "a"}, "grams": 1}]}}]}"""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("contains itself");
    }
}
