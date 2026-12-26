package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Food;

import java.time.LocalDate;
import java.util.List;

/**
 * What the food at home is good for: the inventory as the language model reads it, the user's recipes against it, and the
 * changes of it that the model proposes. Food past its use by is spoiled: it is said, and never counts as food to eat or
 * cook from.
 */
public interface StockAdvisorService {

    /** Which part of the inventory the model asks for. */
    enum Part {
        ALL, EXPIRING, WAITING, LEFTOVERS, USED_UP
    }

    /**
     * What the model asks for.
     *
     * @param part  {@code null}: all of it
     * @param place a place's name, or a part of it; {@code null}: every place
     * @param words words of the food's name (translated too), brand, category or note; {@code null}: every food
     */
    record Query(Part part, String place, String words) {

        public static final Query EVERYTHING = new Query(null, null, null);
    }

    /** Whether there is food to eat on the day (stored recipes count). */
    StockState state(LocalDate day) throws Exception;

    /** The state in a line for the model, which is told not to invent food then; {@code null} when there is food. */
    String stateText(StockState state);

    /**
     * The inventory as the model reads it: a line for each lot with its number ({@code #12}), its food's id, what is left,
     * the place and the date; what is spoiled apart, then what ends soonest first, the staples and the stored recipes.
     *
     * @param day    the day it is eaten on: what is past its use by then is spoiled
     * @param values with the calories and macronutrients per 100 g
     */
    String inventoryText(Query query, LocalDate day, boolean values) throws Exception;

    /** The lots to eat of a food (or its other versions) on a day, what ends soonest first; none of them spoiled. */
    List<StockService.Lot> edible(Food food, LocalDate day) throws Exception;

    /** The stored rest of a recipe, {@code null} when there is none, or it is past its day. */
    Batch leftover(Food recipe, LocalDate day) throws Exception;

    /** How much of an ingredient is at home. */
    enum Have {
        HAVE, PARTLY, MISSING
    }

    /**
     * An ingredient of a recipe against the stock.
     *
     * @param needed    grams (units of a supplement) the whole recipe takes, {@code null} when the recipe does not say
     * @param available what there is of it, at most what is known; {@code null} when the size of a package is not known,
     *                  or for a staple
     * @param lots      where it is, what ends soonest first
     * @param standsFor the food at home the user said stands for it, {@code null} when it is the food itself
     */
    record Ingredient(Food food, Double needed, Double available, Have have, List<StockService.Lot> lots, Food standsFor) {
    }

    /**
     * A recipe of the user's against the stock.
     *
     * @param score  0 to 1, how much of it is at home, by the count of the ingredients and by their weight
     * @param until  the soonest day anything of it ends, {@code null} when nothing it takes has a date
     * @param stored whether some of it is at home cooked
     */
    record RecipeMatch(Food recipe, List<Ingredient> ingredients, double score, LocalDate until, boolean stored) {

        public long count(Have have) {
            return ingredients.stream().filter(one -> one.have() == have).count();
        }
    }

    /**
     * The user's recipes that something at home goes into, the best match first. An ingredient is matched by the same food
     * and its versions, and by what the user said stands for it; a recipe in a recipe by its stored rest, else by its own
     * ingredients; water is always there. Of recipes of the same name the latest counts.
     */
    List<RecipeMatch> cookable(LocalDate day) throws Exception;

    /** The matches as the model reads them. */
    String cookableText(List<RecipeMatch> matches, int limit) throws Exception;

    /** The lot of a number the model gives ({@code #12}). @throws IllegalArgumentException when there is none */
    StockService.Lot lotOf(String number) throws Exception;

    /**
     * Food the model says came home, checked.
     *
     * @param food     the food, {@code null} for one only named
     * @param unit     package, piece, gram or staple; {@code null}: as the food was kept before
     * @param place    a place's name, {@code null}: it waits to be put away
     * @param until    an ISO date
     * @param dateKind use_by, best_before or estimated
     * @throws IllegalArgumentException when it can't be added, which says why
     */
    StockProposal proposeAdd(Food food, String name, Double amount, String unit, Double size, String place, String until,
                             String dateKind) throws Exception;

    /**
     * Food the model says is gone, checked.
     *
     * @param item   the lot's number
     * @param amount in the lot's unit; {@code null}: all
     * @param reason thrown_away, ran_out or eaten
     */
    StockProposal proposeTake(String item, Double amount, String reason) throws Exception;

    /** Food the model says is put elsewhere, or away, checked. */
    StockProposal proposeMove(String item, String place, Double amount, Boolean frozen, String until, String dateKind)
            throws Exception;

    /** The change in a line for the model. */
    String proposalText(StockProposal proposal) throws Exception;

    /** Does the changes the user confirmed, all of them or none; the lots as they are after it. */
    List<StockService.Lot> apply(List<StockProposal> proposals) throws Exception;
}
