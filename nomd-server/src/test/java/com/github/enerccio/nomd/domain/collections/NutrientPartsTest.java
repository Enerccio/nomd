package com.github.enerccio.nomd.domain.collections;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class NutrientPartsTest {

    @Test
    void aMissingTotalIsTheSumOfThePartsGiven() {
        Map<Nutrient, Double> values = NutrientParts.withTotals(Map.of(Nutrient.ALA, 0.15, Nutrient.EPA, 0.072,
                Nutrient.DHA, 0.048, Nutrient.LA, 0.19, Nutrient.SUCROSE, 5.0, Nutrient.ADDED_SUGARS, 5.0));
        assertThat(values.get(Nutrient.OMEGA_3)).isCloseTo(0.27, within(1e-9));
        assertThat(values.get(Nutrient.OMEGA_6)).isCloseTo(0.19, within(1e-9));
        assertThat(values.get(Nutrient.POLYUNSATURATED)).isCloseTo(0.46, within(1e-9));
        // added sugars are among the sugars, not beside them
        assertThat(values.get(Nutrient.SUGARS)).isCloseTo(5.0, within(1e-9));
        // never a total whose parts are not all of it
        assertThat(values).doesNotContainKeys(Nutrient.FAT, Nutrient.CARBS);
    }

    @Test
    void aTotalGivenStaysAndNothingIsMadeWithoutParts() {
        Map<Nutrient, Double> given = Map.of(Nutrient.OMEGA_3, 0.1, Nutrient.ALA, 0.5,
                Nutrient.POLYUNSATURATED, 1.0);
        assertThat(NutrientParts.withTotals(given)).isSameAs(given);
        Map<Nutrient, Double> none = Map.of(Nutrient.ENERGY, 100.0);
        assertThat(NutrientParts.withTotals(none)).isSameAs(none);
        assertThat(NutrientParts.withTotalCodes(Map.of("epa", 1.0, "own_x", 2.0)))
                .containsEntry("omega_3", 1.0).containsEntry("polyunsaturated", 1.0).containsEntry("own_x", 2.0);
    }

    @Test
    void theCodesOfATotalBringItsParts() {
        assertThat(NutrientParts.withPartCodes(List.of("polyunsaturated", "energy")))
                .contains("polyunsaturated", "energy", "omega_3", "omega_6", "ala", "epa", "dha", "la", "aa")
                .doesNotContain("fat");
    }
}
