package com.github.enerccio.nomd.domain.planner;

import java.util.List;

/**
 * A question of the cooking planner with answers to tap; the user may always answer in their own words.
 *
 * @param several more than one answer may be picked
 */
public record PlannerQuestion(String question, List<Choice> choices, boolean several) {

    /**
     * An answer to tap.
     *
     * @param detail a few words about it, {@code null} for none
     * @param url    the page of a recipe, {@code null} when it is not one
     */
    public record Choice(String text, String detail, String url) {
    }

    public PlannerQuestion {
        choices = choices == null ? List.of() : List.copyOf(choices);
    }
}
