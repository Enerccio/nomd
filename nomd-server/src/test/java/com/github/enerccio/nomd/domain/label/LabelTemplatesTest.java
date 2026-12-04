package com.github.enerccio.nomd.domain.label;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class LabelTemplatesTest {

    @Test
    void theBuiltInLabelsAreThereUntilChanged() {
        List<LabelTemplate> templates = LabelTemplates.read(null);
        assertThat(templates).extracting(LabelTemplate::key).containsExactly(LabelTemplates.EUROPE, LabelTemplates.USA);
        // as they ship, nothing is stored
        assertThat(LabelTemplates.write(templates)).isNull();
        LabelTemplate europe = templates.getFirst();
        assertThat(europe.rows()).extracting(LabelRow::item)
                .contains(Nutrient.FIBER.getCode(), LabelItems.SALT);
    }

    @Test
    void aChangedBuiltInAndOwnLabelsAreKept() {
        List<LabelTemplate> templates = LabelTemplates.read(null);
        List<LabelRow> rows = new ArrayList<>(templates.getFirst().rows());
        rows.add(new LabelRow(Nutrient.VITAMIN_C.getCode(), 0));
        templates.set(0, templates.getFirst().withRows(rows));
        templates.add(new LabelTemplate("custom-1", "Minerals", LabelStyle.USA,
                List.of(new LabelRow(Nutrient.IRON.getCode(), 5), new LabelRow("no-such-nutrient", 0))));

        List<LabelTemplate> read = LabelTemplates.read(LabelTemplates.write(templates));
        assertThat(read).extracting(LabelTemplate::key).containsExactly(LabelTemplates.EUROPE, LabelTemplates.USA, "custom-1");
        assertThat(read.getFirst().rows()).last().extracting(LabelRow::item).isEqualTo(Nutrient.VITAMIN_C.getCode());
        // an unknown item goes, the indent stays in range
        assertThat(read.get(2).rows()).containsExactly(new LabelRow(Nutrient.IRON.getCode(), LabelRow.MAX_INDENT));
        assertThat(LabelTemplates.pick(read, "custom-1").name()).isEqualTo("Minerals");
        assertThat(LabelTemplates.pick(read, "gone").key()).isEqualTo(LabelTemplates.EUROPE);
    }

    @Test
    void saltIsShownFromSodium() {
        Map<Nutrient, Double> values = Map.of(Nutrient.SODIUM, 400.0);
        assertThat(LabelItems.value(LabelItems.SALT, values, 1)).isCloseTo(1.0, within(1e-9));
        assertThat(LabelItems.value(LabelItems.SALT, values, 0.5)).isCloseTo(0.5, within(1e-9));
        // 0.3 g of salt in a 30 g portion is 400 mg of sodium per 100 g
        assertThat(LabelItems.stored(LabelItems.SALT, 0.3, 0.3)).isCloseTo(400, within(1e-9));
        assertThat(LabelItems.stored(Nutrient.FAT.getCode(), 6, 0.3)).isCloseTo(20, within(1e-9));
    }
}
