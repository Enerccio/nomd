package com.github.enerccio.nomd.domain.collections;

/**
 * The unit a {@link Nutrient} is measured in. The symbols are those of {@code Nutrient.schema.json}.
 */
public enum NutrientUnit {

    KCAL("kcal"),
    G("g"),
    MG("mg"),
    UG("µg"),
    IU("IU");

    private final String symbol;

    NutrientUnit(String symbol) {
        this.symbol = symbol;
    }

    public String getSymbol() {
        return symbol;
    }
}
