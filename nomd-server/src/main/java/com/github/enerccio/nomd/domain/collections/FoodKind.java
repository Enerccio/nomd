package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * What a food is. It decides what its nutrient values are per: 100 g for a food and a recipe, one unit (tablet, capsule, scoop) for a supplement.
 */
public enum FoodKind {

    FOOD(NM_L.ENUM_FOOD_KIND_FOOD),
    RECIPE(NM_L.ENUM_FOOD_KIND_RECIPE),
    SUPPLEMENT(NM_L.ENUM_FOOD_KIND_SUPPLEMENT);

    private final NM_L label;

    FoodKind(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
