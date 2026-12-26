package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.repository.PlannedRecipeRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The recipes the user wants to cook. Planning to cook is not planning to eat: a planned recipe counts nothing in the diary
 * (a planned entry does), it reserves the food at home that it needs, and says what it lacks for the shopping list. A
 * reservation is computed and only said: whatever is reserved can still be eaten, cooked or thrown away. A plan whose day
 * is over reserves nothing until it gets another day.
 */
public interface RecipePlanService extends ExtendableService<PlannedRecipe, PlannedRecipeRepository> {

    /** How far ahead a recipe is planned at most, days. */
    int MAX_AHEAD = 366;

    /**
     * A recipe to plan, or what a plan is changed to.
     *
     * @param amount   so many of the portion, or of the whole recipe; {@code null}: one
     * @param portion  the key of the recipe's portion, {@code null} for the whole recipe
     * @param day      {@code null}: some day
     * @param shopping whether what it lacks goes on the shopping list
     */
    record Wish(Double amount, String portion, LocalDate day, boolean shopping) {
    }

    /** The user's recipes still to be cooked, by day (those whose day is over first), those without a day last. */
    List<PlannedRecipe> open() throws Exception;

    /** The recipes planned for the days and not cooked yet. */
    List<PlannedRecipe> ofDays(LocalDate from, LocalDate to) throws Exception;

    /** The user's plan of the uuid, open or cooked. @throws IllegalArgumentException when it is not theirs or cancelled */
    PlannedRecipe planned(String uuid) throws Exception;

    /**
     * Plans one of the user's own recipes.
     *
     * @param key the phone's key: the same key again plans nothing
     */
    PlannedRecipe plan(Food recipe, Wish wish, String key) throws Exception;

    /** Changes how much of it is planned, for when, and whether the shopping list gets what it lacks. */
    PlannedRecipe change(PlannedRecipe planned, Wish wish) throws Exception;

    /** It is not cooked: what it reserved is free, what it put on the shopping list goes from it. */
    void cancel(PlannedRecipe planned) throws Exception;

    /** How much of the whole recipe it is, by the recipe as it is now. */
    double share(PlannedRecipe planned);

    /**
     * The planned recipe was cooked, today, as much as was planned.
     *
     * @param store whether what was cooked is stored; {@code null}: as when the recipe was cooked the last time
     */
    CookingService.Cooked cooked(PlannedRecipe planned, String key, Boolean store) throws Exception;

    /**
     * What a plan holds of the food at home.
     *
     * @param planned the planned recipe, {@code null} for a planned entry of the diary
     * @param entry   the planned entry, {@code null} for a planned recipe
     * @param day     {@code null}: some day
     * @param lots    the uuids of the lots (and of stored recipes) to how much of each it needs, in the lot's unit (grams)
     * @param plan    what cooking it takes and lacks, after what the plans before it hold; {@code null} for an entry
     */
    record Held(PlannedRecipe planned, DiaryEntry entry, LocalDate day, Map<String, Double> lots, CookingService.Plan plan) {

        public Food food() {
            return planned != null ? planned.getRecipe() : entry.getFood();
        }
    }

    /**
     * What the plans hold, one after another by their day: what one holds is not there for the next. Planned entries of
     * foods in the diary hold theirs too.
     */
    List<Held> held() throws Exception;

    /** What each planned recipe lacks, by the plan's uuid, after what the plans before it hold; the plans over are not in it. */
    Map<String, List<StockAdvisorService.Ingredient>> missing() throws Exception;

    /** So much of a lot is spoken for, in the lot's unit. */
    record Reservation(Held by, double amount) {
    }

    /** What of each lot (or stored recipe), by its uuid, is spoken for; what is free is not in it. */
    Map<String, List<Reservation>> reservations() throws Exception;
}
