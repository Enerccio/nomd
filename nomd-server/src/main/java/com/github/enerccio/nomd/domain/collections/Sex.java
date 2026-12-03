package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/** The sex the energy equations are fitted for. */
public enum Sex {

    MALE(NM_L.ENUM_SEX_MALE),
    FEMALE(NM_L.ENUM_SEX_FEMALE);

    private final NM_L label;

    Sex(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
