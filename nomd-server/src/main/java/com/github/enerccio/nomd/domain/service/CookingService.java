package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.CookingRepository;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.Taken;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Cooking the user's recipes from the food at home: what so much of a recipe takes off the inventory, lot by lot, shown
 * before it is done; doing it, storing what was cooked, and taking all of it back. What is short or missing is said and
 * never refuses a cooking. The diary takes nothing for a recipe, so nothing is counted twice.
 */
public interface CookingService extends ExtendableService<Cooking, CookingRepository> {

    /** The most of a recipe cooked at once: a hundred times the whole of it. */
    double MAX_SHARE = 100;

    /** So much of a lot, in the lot's unit, and what that is in grams (units of a supplement) when known. */
    record Take(Lot lot, double amount, Double measure) {
    }

    /**
     * An ingredient with what would be taken for it.
     *
     * @param takes    of which lots, in the order they are taken; empty for a staple and for what is not there
     * @param leftover grams taken of the stored recipe it is ({@link Ingredient#stored()}), {@code null} for a food
     * @param last     the takes empty all there is of it
     */
    record Line(Ingredient ingredient, List<Take> takes, Double leftover, boolean last) {
    }

    /**
     * What cooking so much of the recipe would do.
     *
     * @param share  how much of the whole recipe
     * @param weight grams of the cooked food, {@code null} when the recipe has no weight
     */
    record Plan(Food recipe, double share, Double weight, List<Line> lines) {

        public long count(StockAdvisorService.Have have) {
            return lines.stream().filter(line -> line.ingredient().have() == have).count();
        }
    }

    /** The food at home stands for the food the recipe names from now on. */
    record StandIn(Food named, Food atHome) {
    }

    /**
     * A recipe cooked, as the user confirmed it.
     *
     * @param key       the phone's key: the same key again cooks nothing
     * @param amount    how much of it: so many of the portion, or of the whole recipe; {@code null}: one
     * @param portion   the key of the recipe's portion, {@code null} for the whole recipe
     * @param day       {@code null}: today
     * @param takes     the lots' uuids to how much of each, in its unit; {@code null}: as {@link #plan} says
     * @param leftovers the uuids of stored recipes to the grams taken of them; {@code null}: as {@link #plan} says
     * @param standIns  what to remember
     * @param store     what was cooked goes into the recipe's storage
     * @param planned   the uuid of the {@code PlannedRecipe} it was; {@code null}: the recipe's plan for the day, for some
     *                  day, or for one just over, when there is one
     */
    record Request(String key, Double amount, String portion, LocalDate day, Map<String, Double> takes,
                   Map<String, Double> leftovers, List<StandIn> standIns, boolean store, String planned) {

        public Request(String key, Double amount, String portion, LocalDate day, Map<String, Double> takes,
                       Map<String, Double> leftovers, List<StandIn> standIns, boolean store) {
            this(key, amount, portion, day, takes, leftovers, standIns, store, null);
        }

        /** So much of the whole recipe today, as the plan says. */
        public static Request of(double share, boolean store) {
            return new Request(null, share, null, null, null, null, List.of(), store);
        }
    }

    /**
     * What a cooking did.
     *
     * @param last    the foods it took the last of
     * @param storage where the cooked food is stored, {@code null} when it is not (any more)
     */
    record Cooked(Cooking cooking, List<Taken> taken, List<Food> last, Batch storage) {
    }

    /** The recipe's portions it can be cooked by: those whose share of the whole recipe is known. */
    List<Portion> portions(Food recipe);

    /**
     * How much of the whole recipe so many of its portions are.
     *
     * @param amount  {@code null}: one
     * @param portion the portion's key, {@code null} for the whole recipe
     * @throws IllegalArgumentException when the share is not known, or is no amount to cook
     */
    double share(Food recipe, Double amount, String portion);

    /** What cooking so much of the user's recipe on the day ({@code null}: today) would take; nothing is changed. */
    Plan plan(Food recipe, double share, LocalDate day) throws Exception;

    /**
     * As {@link #plan(Food, double, LocalDate)}, of what others leave.
     *
     * @param held the uuids of lots (and of stored recipes) to how much of each is not there for it, in the lot's unit
     *             (grams)
     */
    Plan plan(Food recipe, double share, LocalDate day, Map<String, Double> held) throws Exception;

    /**
     * Cooks the user's recipe: takes the food off, remembers what stands for what, and stores what was cooked. More than
     * there is of a lot takes what there is.
     */
    Cooked cook(Food recipe, Request request) throws Exception;

    /** What the cooking did, also of one taken back. */
    Cooked of(Cooking cooking) throws Exception;

    /** The user's cooking of the uuid. @throws IllegalArgumentException when it is not theirs or taken back */
    Cooking cooking(String uuid) throws Exception;

    /**
     * Takes a cooking back: everything it took is there again, packages opened for it are closed, and the storage it made is
     * gone. What was logged of the recipe stays in the diary.
     */
    void undo(Cooking cooking) throws Exception;

    /** The latest cookings of the recipe, the latest first. */
    List<Cooking> latest(Food recipe, int limit) throws Exception;
}
