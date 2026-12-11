package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.nomd.domain.collections.InputUnit;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class LabelUnitsTest {

    @Test
    void massesConvertIntoTheStoredUnit() {
        assertThat(LabelUnits.toStored("vitamin_a", NutrientUnit.UG, 800, "µg")).isCloseTo(800, within(1e-9));
        assertThat(LabelUnits.toStored("vitamin_a", NutrientUnit.UG, 800, "μg")).isCloseTo(800, within(1e-9));
        assertThat(LabelUnits.toStored("selenium", NutrientUnit.UG, 55, "mcg")).isCloseTo(55, within(1e-9));
        assertThat(LabelUnits.toStored("beta_carotene", NutrientUnit.UG, 0.2, "mg")).isCloseTo(200, within(1e-9));
        assertThat(LabelUnits.toStored("calcium", NutrientUnit.MG, 0.162, "g")).isCloseTo(162, within(1e-9));
        assertThat(LabelUnits.toStored("calcium", NutrientUnit.MG, 162, null)).isCloseTo(162, within(1e-9));
    }

    @Test
    void internationalUnitsConvertWhereTheyAreDefined() {
        assertThat(LabelUnits.toStored("vitamin_d", NutrientUnit.IU, 5, "µg")).isCloseTo(200, within(1e-9));
        assertThat(LabelUnits.toStored("vitamin_d", NutrientUnit.IU, 400, "IU")).isCloseTo(400, within(1e-9));
        assertThat(LabelUnits.toStored("vitamin_a", NutrientUnit.UG, 1000, "IU")).isCloseTo(300, within(1e-9));
        assertThat(LabelUnits.toStored("vitamin_e", NutrientUnit.MG, 100, "IU synthetic")).isCloseTo(45, within(1e-9));
        assertThatThrownBy(() -> LabelUnits.toStored("vitamin_e", NutrientUnit.MG, 100, "IU"))
                .hasMessageContaining("IU natural");
        assertThatThrownBy(() -> LabelUnits.toStored("vitamin_c", NutrientUnit.MG, 100, "IU"))
                .hasMessageContaining("vitamin_c cannot be given in 'IU'");
    }

    @Test
    void energyAndSalt() {
        assertThat(LabelUnits.toStored("energy", NutrientUnit.KCAL, 418.4, "kJ")).isCloseTo(100, within(1e-9));
        assertThat(LabelUnits.kilojoules(100, "kcal")).isCloseTo(418.4, within(1e-9));
        assertThat(LabelUnits.saltGrams(500, "mg")).isCloseTo(0.5, within(1e-9));
        assertThatThrownBy(() -> LabelUnits.toStored("energy", NutrientUnit.KCAL, 1, "g")).hasMessageContaining("kcal");
    }

    @Test
    void vitaminAIsNeverShownInIu() {
        assertThat(InputUnit.of("vitamin_a", NutrientUnit.UG)).extracting(InputUnit::key).contains("iu");
        assertThat(InputUnit.shownIn("vitamin_a", NutrientUnit.UG)).extracting(InputUnit::key).doesNotContain("iu");
        assertThat(InputUnit.findShown("vitamin_a", NutrientUnit.UG, "iu").key()).isEqualTo("ug");
        assertThat(InputUnit.shownIn("retinol", NutrientUnit.UG)).extracting(InputUnit::key).contains("iu");
    }
}
