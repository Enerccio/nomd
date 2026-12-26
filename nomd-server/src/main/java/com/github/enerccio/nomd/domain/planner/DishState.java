package com.github.enerccio.nomd.domain.planner;

/** What became of a dish the cooking planner proposed. */
public enum DishState {

    /** Shown to the user, nothing is saved. */
    PROPOSED,
    /** The user confirmed it. */
    CONFIRMED,
    /** The user or the model dropped it. */
    DROPPED
}
