package com.github.enerccio.nomd.domain.planner;

/** Where the recipe of a dish of the cooking planner comes from. */
public enum DishOrigin {

    /** A page of the web that was read for the user. */
    WEB,
    /** One of the user's own recipes, as it is or changed. */
    RECIPE,
    /** The user told the recipe in the conversation. */
    USER,
    /** The language model wrote it, because the user asked for that. */
    MODEL
}
