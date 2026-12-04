package com.github.enerccio.nomd.domain.label;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NutritionCheckTest {

    @Test
    void sensibleValuesGiveNoHints() {
        // made-up bread: 4×9 + 9×3 + 4×48 = 255 kcal
        assertThat(NutritionCheck.check(Map.of(Nutrient.ENERGY, 250.0, Nutrient.PROTEIN, 9.0, Nutrient.FAT, 3.0,
                Nutrient.CARBS, 48.0, Nutrient.FIBER, 6.0, Nutrient.SUGARS, 3.0), false)).isEmpty();
    }

    @Test
    void energyTooLowForTheFat() {
        assertThat(NutritionCheck.check(Map.of(Nutrient.ENERGY, 70.0, Nutrient.FAT, 20.0), false))
                .extracting(NutritionCheck.Hint::kind).containsExactly(NutritionCheck.Kind.ENERGY_LOW);
    }

    @Test
    void energyTooHigh() {
        assertThat(NutritionCheck.check(Map.of(Nutrient.ENERGY, 500.0, Nutrient.PROTEIN, 10.0, Nutrient.CARBS, 20.0), false))
                .extracting(NutritionCheck.Hint::kind).containsExactly(NutritionCheck.Kind.ENERGY_HIGH);
    }

    @Test
    void moreThan100GramsAndPartsOverTheWhole() {
        assertThat(NutritionCheck.check(Map.of(Nutrient.FAT, 60.0, Nutrient.CARBS, 50.0, Nutrient.SUGARS, 55.0,
                Nutrient.SATURATED, 65.0), false)).extracting(NutritionCheck.Hint::kind)
                .containsExactly(NutritionCheck.Kind.OVER_WEIGHT, NutritionCheck.Kind.PART_OVER_WHOLE,
                        NutritionCheck.Kind.PART_OVER_WHOLE);
        // a supplement's values are per unit: no weight to check
        assertThat(NutritionCheck.check(Map.of(Nutrient.PROTEIN, 150.0), true)).isEmpty();
    }
}
