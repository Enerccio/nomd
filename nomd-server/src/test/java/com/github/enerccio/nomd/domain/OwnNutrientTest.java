package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.InputUnit;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OwnNutrientService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** A user's own nutrients: their values on foods, recipes and supplements, the day's sums, and the units to type in. */
class OwnNutrientTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 6, 1);

    @Autowired
    private OwnNutrientService ownNutrientService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    private OwnNutrient make(String name, NutrientUnit unit) throws Exception {
        OwnNutrient nutrient = new OwnNutrient();
        nutrient.setName(name);
        nutrient.setUnit(unit);
        nutrient.setMinimum(100.0);
        return ownNutrientService.saveOwn(nutrient);
    }

    @Test
    void ownNutrientsAreTheUsersAndCountedOnTheirDays() throws Exception {
        login();
        OwnNutrient acid = make("hyaluronic acid", NutrientUnit.MG);
        assertThat(acid.getCode()).startsWith(OwnNutrient.PREFIX);
        assertThat(OwnNutrient.isOwnCode(acid.getCode())).isTrue();
        String code = acid.getCode();
        acid.setName("hyaluronan");
        assertThat(ownNutrientService.saveOwn(acid).getCode()).isEqualTo(code);
        assertThat(ownNutrientService.findOwn()).extracting(OwnNutrient::getCode).containsExactly(code);

        Food capsule = new Food();
        capsule.setName(uniqueName("hyaluron capsule"));
        capsule.setKind(FoodKind.SUPPLEMENT);
        capsule.setUnitName("capsule");
        capsule = foodEditService.save(capsule, Map.of(Nutrient.VITAMIN_C, 40.0)).food();
        ownNutrientService.setValues(capsule, Map.of(code, 120.0, "own_0000000000000000", 5.0));
        assertThat(ownNutrientService.values(capsule)).containsOnlyKeys(code).containsEntry(code, 120.0);
        // the catalog's values stay
        assertThat(foodService.getNutrients(capsule)).containsEntry(Nutrient.VITAMIN_C, 40.0);
        // saving the catalog's values keeps the own ones
        foodEditService.save(foodService.find(capsule.getId()), Map.of(Nutrient.VITAMIN_C, 50.0));
        assertThat(ownNutrientService.values(capsule)).containsEntry(code, 120.0);

        diaryService.log(DAY, capsule, 2, null, null);
        assertThat(ownNutrientService.totals(DAY, DAY).get(code)).isCloseTo(240, within(0.001));

        // a supplement's changed value counts on the day logged too, as a food's
        ownNutrientService.setValues(foodService.find(capsule.getId()), Map.of(code, 200.0));
        assertThat(ownNutrientService.totals(DAY, DAY).get(code)).isCloseTo(400, within(0.001));
        diaryService.log(DAY.plusDays(1), capsule, 1, null, null);
        assertThat(ownNutrientService.totals(DAY.plusDays(1), DAY.plusDays(1)).get(code)).isCloseTo(200, within(0.001));

        // another user sees none of it
        login();
        assertThat(ownNutrientService.findOwn()).isEmpty();
        assertThat(ownNutrientService.findByCode(code)).isNull();
    }

    @Test
    void aRecipeSumsItsIngredientsOwnValuesAndAFoodsCount() throws Exception {
        login();
        String code = make("collagen", NutrientUnit.G).getCode();
        Food broth = new Food();
        broth.setName(uniqueName("bone broth"));
        broth = foodEditService.save(broth, Map.of(Nutrient.ENERGY, 40.0)).food();
        ownNutrientService.setValues(broth, Map.of(code, 4.0));

        Food soup = new Food();
        soup.setName(uniqueName("soup"));
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(broth);
        ingredient.setAmount(250.0);
        ingredient.setGrams(250.0);
        soup = foodEditService.saveRecipe(soup, List.of(ingredient)).food();
        assertThat(ownNutrientService.values(foodService.find(soup.getId())).get(code)).isCloseTo(4, within(0.001));

        diaryService.log(DAY, broth, 300, null, null);
        assertThat(ownNutrientService.totals(DAY, DAY).get(code)).isCloseTo(12, within(0.001));
    }

    @Test
    void anOwnNutrientNeedsANameAndAUnitOfAmount() throws Exception {
        login();
        assertThatThrownBy(() -> make(" ", NutrientUnit.MG)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> make("energy", NutrientUnit.KCAL)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void valuesAreTypedInTheUnitsOfTheirNutrient() {
        List<InputUnit> d = InputUnit.of(Nutrient.VITAMIN_D.getCode(), NutrientUnit.IU);
        assertThat(d).extracting(InputUnit::key).containsExactly("iu", "ug", "mg");
        assertThat(InputUnit.find(Nutrient.VITAMIN_D.getCode(), NutrientUnit.IU, "ug").toStored(50)).isCloseTo(2000, within(1e-9));

        InputUnit vitaminEIu = InputUnit.find(Nutrient.VITAMIN_E.getCode(), NutrientUnit.MG, "iu_natural");
        assertThat(vitaminEIu.toStored(100)).isCloseTo(67, within(1e-9));
        InputUnit vitaminAIu = InputUnit.find(Nutrient.VITAMIN_A.getCode(), NutrientUnit.UG, "iu");
        assertThat(vitaminAIu.toStored(1000)).isCloseTo(300, within(1e-9));

        InputUnit micro = InputUnit.find(Nutrient.ZINC.getCode(), NutrientUnit.MG, "ug");
        assertThat(micro.toStored(500)).isCloseTo(0.5, within(1e-12));
        assertThat(micro.fromStored(0.5)).isCloseTo(500, within(1e-9));
        // an unknown key is the stored unit
        assertThat(InputUnit.find(Nutrient.ZINC.getCode(), NutrientUnit.MG, "nonsense").key()).isEqualTo("mg");
        assertThat(InputUnit.of("own_x", NutrientUnit.IU)).hasSize(1);
    }
}
