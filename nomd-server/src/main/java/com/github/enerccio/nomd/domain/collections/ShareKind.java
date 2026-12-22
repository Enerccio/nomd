package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** What a user offers another one: a food, a recipe or a supplement of theirs, or food of their diary as a meal. */
public enum ShareKind {

    FOOD(NM_L.ENUM_FOOD_KIND_FOOD),
    RECIPE(NM_L.ENUM_FOOD_KIND_RECIPE),
    SUPPLEMENT(NM_L.ENUM_FOOD_KIND_SUPPLEMENT),
    MEAL(NM_L.ENUM_SHARE_KIND_MEAL);

    private final NM_L label;

    ShareKind(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }

    public static ShareKind of(FoodKind kind) {
        return switch (kind) {
            case FOOD -> FOOD;
            case RECIPE -> RECIPE;
            case SUPPLEMENT -> SUPPLEMENT;
        };
    }
}
