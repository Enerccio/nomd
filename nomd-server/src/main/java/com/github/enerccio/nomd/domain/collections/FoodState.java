package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * Which state of a food its values describe: as sold (the powder) or as prepared (the pudding cooked with milk and sugar).
 */
public enum FoodState {

    AS_SOLD(NM_L.ENUM_FOOD_STATE_AS_SOLD),
    AS_PREPARED(NM_L.ENUM_FOOD_STATE_AS_PREPARED);

    private final NM_L label;

    FoodState(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
