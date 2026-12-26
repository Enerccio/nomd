package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
     * @param needed    grams (units of a supplement) so much of the recipe takes, {@code null} when it does not say
     * @param available what there is of it, at most what is known; {@code null} when the size of a package is not known,
     *                  or for a staple
     * @param lots      where it is, in the order it is taken: of the food itself, then of what stands for it
     * @param standsFor the food at home the user said stands for it, {@code null} when it is the food itself only
     * @param stored    the storage of the recipe that it is, {@code null} when it is a food, or not cooked at home
     * @param named     when there is not enough: the lots that are only a name and may be it, by the words of the name
     * @param spoiled   the lots of it that are past their use by, never counted
     */
    record Ingredient(Food food, Double needed, Double available, Have have, List<StockService.Lot> lots, Food standsFor,
                      Batch stored, List<StockService.Lot> named, List<StockService.Lot> spoiled) {

        /** How much there is too little of, {@code null} when that is not known; 0 when there is enough. */
        public Double lacking() {
            return have == Have.HAVE ? Double.valueOf(0) : needed == null ? null
                    : Double.valueOf(Math.max(0, needed - (available == null ? 0 : available)));
        }

        /** Whether it is kept as a staple only, without an amount. */
        public boolean isStaple() {
            return !lots.isEmpty() && lots.stream().allMatch(lot -> lot.item().isStaple());
        }
    }

    /** So much of a recipe: 1 is the whole of it, 0.5 half. */
    record Share(Food recipe, double share) {
    }

    /**
     * What so much of the recipes takes together, against the stock on the day: ingredients of the same food are added up, a
     * recipe in a recipe is its stored rest when there is enough of it, else its own ingredients; water is always there and
     * left out. Not counted: food bought after the day, and what is past its use by then.
     */
    List<Ingredient> ingredients(List<Share> recipes, LocalDate day) throws Exception;

    /**
     * As {@link #ingredients(List, LocalDate)}, of what others leave.
     *
     * @param held the uuids of lots (and of stored recipes) to how much of each is not there, in the lot's unit (grams)
     */
    List<Ingredient> ingredients(List<Share> recipes, LocalDate day, Map<String, Double> held) throws Exception;

    /**
     * As {@link #ingredients(List, LocalDate, Map)}, of a recipe that is not saved.
     *
     * @param rows        its ingredients: stored foods, foods of the databases nobody used yet, and new ones
     * @param alsoStandIn what stands for a food (its {@code sameUuid}) besides what the user had remembered
     */
    List<Ingredient> ingredientsOf(List<RecipeIngredient> rows, double share, LocalDate day, Map<String, Double> held,
                                   Map<String, List<Food>> alsoStandIn) throws Exception;

    /**
     * What is missing for so much of the recipes, in full or in part, with how much ({@link Ingredient#lacking()}): what a
     * shopping list needs.
     */
    List<Ingredient> missing(List<Share> recipes, LocalDate day) throws Exception;

    /**
     * A recipe of the user's against the stock.
     *
     * @param score  0 to 1, how much of it is at home, by the count of the ingredients and by their weight
     * @param until  the soonest day anything of it ends, {@code null} when nothing it takes has a date
     * @param stored whether some of it is at home cooked
     * @param held   what else is planned with the food it takes, so that there is not enough for both
     */
    record RecipeMatch(Food recipe, List<Ingredient> ingredients, double score, LocalDate until, boolean stored,
                       List<RecipePlanService.Held> held) {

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

    /**
     * A recipe the model says was cooked, checked, with what that takes.
     *
     * @param recipe  one of the user's own
     * @param amount  so many of the portion, or of the whole recipe; {@code null}: one
     * @param portion the name or key of one of the recipe's portions, {@code null}: the whole recipe
     * @param store   what was cooked goes into the recipe's storage
     */
    StockProposal proposeCooked(Food recipe, Double amount, String portion, Boolean store) throws Exception;

    /**
     * Something the model puts on the shopping list, checked.
     *
     * @param food   {@code null} for words
     * @param unit   package, piece or gram; {@code null}: packages, when there is an amount
     * @param amount {@code null}: no amount
     */
    StockProposal proposeBuy(Food food, String name, Double amount, String unit, Double size) throws Exception;

    /**
     * A recipe the model says the user wants to cook, checked, with what that takes and lacks.
     *
     * @param recipe   one of the user's own
     * @param amount   as in {@link #proposeCooked}
     * @param day      an ISO date, {@code null}: some day
     * @param shopping what it lacks goes on the shopping list; {@code null}: yes
     */
    StockProposal proposePlan(Food recipe, Double amount, String portion, String day, Boolean shopping) throws Exception;

    /** The shopping list, the planned recipes with what each lacks, and what ran out, as the model reads them. */
    String shoppingText() throws Exception;

    /** The change in a line for the model. */
    String proposalText(StockProposal proposal) throws Exception;

    /** Does the changes the user confirmed, all of them or none; the lots as they are after it. */
    List<StockService.Lot> apply(List<StockProposal> proposals) throws Exception;
}
