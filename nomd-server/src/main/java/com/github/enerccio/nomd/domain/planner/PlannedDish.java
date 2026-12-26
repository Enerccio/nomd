package com.github.enerccio.nomd.domain.planner;

import java.util.List;

/**
 * A dish the cooking planner proposes: a recipe with where it comes from, how much of it is cooked and when. Nothing of it
 * is saved until the user confirms it; it is kept with the conversation.
 *
 * @param number      its number in the conversation, from 1
 * @param key         confirms it once: the key of the planned recipe
 * @param recipe      the uuid of the user's own recipe it is or is based on, {@code null} for a new one
 * @param ingredients {@code null}: those of the user's recipe, which is cooked as it is
 * @param servings    how many portions the whole recipe makes, {@code null}: not known (the user's own recipe)
 * @param source      the address of the page the recipe was read from
 * @param portions    how many portions are cooked, or how many times the whole recipe without {@code servings}
 * @param day         an ISO date, {@code null}: some day
 * @param saved       the uuid of the recipe it became, once confirmed
 * @param planned     the uuid of the plan it became, once confirmed
 */
public record PlannedDish(int number, String key, DishState state, String name, String recipe, List<DishLine> ingredients,
                          Double servings, String steps, String source, DishOrigin origin, Double portions, String day,
                          List<DishStandIn> standIns, String saved, String planned) {

    public PlannedDish {
        standIns = standIns == null ? List.of() : List.copyOf(standIns);
        ingredients = ingredients == null ? null : List.copyOf(ingredients);
    }

    public boolean isProposed() {
        return state == DishState.PROPOSED;
    }

    /** Whether it is one of the user's recipes as it is: there is nothing to save but the plan. */
    public boolean isAsItIs() {
        return recipe != null && ingredients == null;
    }

    public PlannedDish in(DishState now) {
        return new PlannedDish(number, key, now, name, recipe, ingredients, servings, steps, source, origin, portions, day,
                standIns, saved, planned);
    }

    public PlannedDish cookedAs(Double much, String on) {
        return new PlannedDish(number, key, state, name, recipe, ingredients, servings, steps, source, origin, much, on,
                standIns, saved, planned);
    }

    public PlannedDish with(List<DishStandIn> stand) {
        return new PlannedDish(number, key, state, name, recipe, ingredients, servings, steps, source, origin, portions, day,
                stand, saved, planned);
    }

    public PlannedDish confirmed(String recipeSaved, String plan) {
        return new PlannedDish(number, key, DishState.CONFIRMED, name, recipe, ingredients, servings, steps, source, origin,
                portions, day, standIns, recipeSaved, plan);
    }
}
