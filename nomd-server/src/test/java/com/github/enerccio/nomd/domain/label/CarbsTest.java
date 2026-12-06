package com.github.enerccio.nomd.domain.label;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CarbsTest {

    private static Map<Nutrient, Double> values(Double carbs, Double fiber) {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        if (carbs != null) {
            values.put(Nutrient.CARBS, carbs);
        }
        if (fiber != null) {
            values.put(Nutrient.FIBER, fiber);
        }
        return values;
    }

    @Test
    void theAvailableCarbohydratesAreTheTotalWithoutTheFiber() {
        assertThat(Carbs.available(values(69.0, 7.0))).isEqualTo(62.0);
        // the fiber unknown (a marked food's carbohydrates are without it already)
        assertThat(Carbs.available(values(64.0, null))).isEqualTo(64.0);
        assertThat(Carbs.available(values(null, 3.0))).isNull();
        // never below zero
        assertThat(Carbs.available(values(2.0, 3.0))).isEqualTo(0.0);
    }

    @Test
    void aEuropeanLabelsCarbohydratesAreStoredWithTheFiberOrMarked() {
        Map<Nutrient, Double> withFiber = values(null, 7.0);
        assertThat(Carbs.storeAvailable(withFiber, 62.0)).isFalse();
        assertThat(withFiber.get(Nutrient.CARBS)).isEqualTo(69.0);

        Map<Nutrient, Double> withoutFiber = values(null, null);
        assertThat(Carbs.storeAvailable(withoutFiber, 64.0)).isTrue();
        assertThat(withoutFiber.get(Nutrient.CARBS)).isEqualTo(64.0);

        Map<Nutrient, Double> removed = values(69.0, 7.0);
        assertThat(Carbs.storeAvailable(removed, null)).isFalse();
        assertThat(removed).doesNotContainKey(Nutrient.CARBS);
    }

    @Test
    void carbohydratesWithoutFiberGetItOnceItIsKnown() {
        Map<Nutrient, Double> still = values(64.0, null);
        assertThat(Carbs.fiberKnown(still, true)).isTrue();
        assertThat(still.get(Nutrient.CARBS)).isEqualTo(64.0);

        Map<Nutrient, Double> known = values(64.0, 2.5);
        assertThat(Carbs.fiberKnown(known, true)).isFalse();
        assertThat(known.get(Nutrient.CARBS)).isEqualTo(66.5);

        // total carbohydrates stay as they are
        Map<Nutrient, Double> total = values(69.0, 7.0);
        assertThat(Carbs.fiberKnown(total, false)).isFalse();
        assertThat(total.get(Nutrient.CARBS)).isEqualTo(69.0);
    }
}
