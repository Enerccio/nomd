package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.Food;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class AmountsTest {

    private static Food food(FoodKind kind, Portion... portions) {
        Food food = new Food();
        food.setName("x");
        food.setKind(kind);
        food.setPortions(List.of(portions));
        return food;
    }

    @Test
    void gramsArePer100() {
        Amounts.Resolved r = Amounts.resolve(food(FoodKind.FOOD), 150, null);
        assertThat(r.grams()).isEqualTo(150.0);
        assertThat(r.factor()).isEqualTo(1.5);
        assertThat(r.unitLabel()).isNull();
    }

    @Test
    void portionsBecomeGrams() {
        Amounts.Resolved r = Amounts.resolve(food(FoodKind.FOOD, new Portion("egg", "1 large", 50.0)), 2, "egg");
        assertThat(r.grams()).isEqualTo(100.0);
        assertThat(r.factor()).isEqualTo(1.0);
        assertThat(r.unitLabel()).isEqualTo("1 large");
    }

    @Test
    void supplementsCountUnits() {
        Amounts.Resolved r = Amounts.resolve(food(FoodKind.SUPPLEMENT, new Portion("tab", "1 tablet", null)), 2, "tab");
        assertThat(r.grams()).isNull();
        assertThat(r.factor()).isEqualTo(2.0);
    }

    @Test
    void aSupplementsPortionIsSoManyUnitsWeighingWhatTheyDo() {
        Food capsules = food(FoodKind.SUPPLEMENT, Portion.ofUnits("serving", "1 serving", 2, null),
                Portion.ofUnits("box", "1 package", 240, null), new Portion("old", "1 big capsule", 1.6));
        capsules.setUnitGrams(1.4);
        // the portions of units weigh what their units do
        assertThat(capsules.getPortion("serving").grams()).isCloseTo(2.8, within(1e-9));
        assertThat(capsules.getPortion("box").grams()).isCloseTo(336, within(1e-9));
        Amounts.Resolved serving = Amounts.resolve(capsules, 1, "serving");
        assertThat(serving.factor()).isEqualTo(2.0);
        assertThat(serving.grams()).isCloseTo(2.8, within(1e-9));
        assertThat(Amounts.resolve(capsules, 0.5, "box").factor()).isEqualTo(120.0);
        // units without a portion weigh the unit's weight
        assertThat(Amounts.resolve(capsules, 3, null).grams()).isCloseTo(4.2, within(1e-9));
        // a portion without units is one unit of its own weight
        Amounts.Resolved old = Amounts.resolve(capsules, 2, "old");
        assertThat(old.factor()).isEqualTo(2.0);
        assertThat(old.grams()).isCloseTo(3.2, within(1e-9));
        // without the unit's weight, the units count and the grams are unknown
        capsules.setUnitGrams(null);
        assertThat(Amounts.resolve(capsules, 1, "serving").grams()).isNull();
        assertThat(Amounts.resolve(capsules, 1, "serving").factor()).isEqualTo(2.0);
    }

    @Test
    void badAmountsAreRefused() {
        assertThatThrownBy(() -> Amounts.resolve(food(FoodKind.FOOD), 1, "nope")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Amounts.resolve(food(FoodKind.FOOD), -1, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Amounts.resolve(food(FoodKind.FOOD, new Portion("p", "1 piece", null)), 1, "p"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cookwareTakesItsWeightOff() {
        Cookware pot = new Cookware();
        pot.setEmptyWeight(1200.0);
        pot.setLidWeight(300.0);
        assertThat(pot.netWeight(2000, false)).isEqualTo(800.0);
        assertThat(pot.netWeight(2300, true)).isEqualTo(800.0);
    }

    @Test
    void barcodesKeepDigitsOnly() {
        Food food = new Food();
        food.setBarcodes(List.of(" 859-0000 ", "859-0000", "abc"));
        assertThat(food.getBarcodes()).containsExactly("8590000");
    }
}
