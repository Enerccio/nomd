package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The catalog's codes are stored in the database and sent through the API: they must be unique and fit the protocol's
 * schema, and its units must be the schema's.
 */
class NutrientCatalogTest {

    private static JsonObject schema() throws Exception {
        try (var in = NutrientCatalogTest.class.getClassLoader().getResourceAsStream("nomd-protocol/schemas/Nutrient.schema.json")) {
            assertThat(in).isNotNull();
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void codesAreUniqueAndFitTheSchema() throws Exception {
        JsonObject properties = schema().getAsJsonObject("properties");
        Pattern pattern = Pattern.compile(properties.getAsJsonObject("code").get("pattern").getAsString());
        Set<String> codes = new HashSet<>();
        Set<Integer> usda = new HashSet<>();
        for (Nutrient n : Nutrient.values()) {
            assertThat(pattern.matcher(n.getCode()).matches()).as(n.name()).isTrue();
            assertThat(codes.add(n.getCode())).as(n.name()).isTrue();
            if (n.getUsdaNumber() > 0) {
                assertThat(usda.add(n.getUsdaNumber())).as(n.name()).isTrue();
                assertThat(Nutrient.ofUsdaNumber(n.getUsdaNumber())).isEqualTo(n);
            }
            assertThat(Nutrient.ofCode(n.getCode())).isEqualTo(n);
        }
    }

    @Test
    void unitsAreTheSchemas() throws Exception {
        List<String> schemaUnits = schema().getAsJsonObject("properties").getAsJsonObject("unit").getAsJsonArray("enum")
                .asList().stream().map(e -> e.getAsString()).toList();
        for (NutrientUnit unit : NutrientUnit.values()) {
            assertThat(schemaUnits).contains(unit.getSymbol());
        }
    }

    @Test
    void parentsComeFirstAndTheCatalogCoversCronometer() {
        for (Nutrient n : Nutrient.values()) {
            if (n.getParent() != null) {
                assertThat(n.getParent().ordinal()).as(n.name()).isLessThan(n.ordinal());
            }
        }
        // Cronometer's daily summary has 59 nutrients besides net carbs (computed: carbs - fiber)
        assertThat(Nutrient.values().length).isGreaterThanOrEqualTo(59);
        assertThat(Nutrient.FIBER.getChildren()).containsExactly(Nutrient.FIBER_SOLUBLE, Nutrient.FIBER_INSOLUBLE);
        assertThat(Arrays.stream(Nutrient.values()).filter(n -> n.getParent() == null)).contains(Nutrient.ENERGY, Nutrient.PROTEIN);
    }
}
