package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockProposalKind;
import com.github.enerccio.nomd.domain.collections.StockTakeReason;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.CookingService;

import java.time.LocalDate;

/**
 * A change of the inventory that the language model proposes and the user confirms. Nothing of it is done until then.
 *
 * @param item     the lot taken from or moved, {@code null} for food added
 * @param food     the food added or to buy, {@code null} when it is only named, or the lot says it; the recipe cooked or
 *                 planned
 * @param name     what food without an entry in the databases is called
 * @param unit     the unit of the amount of food added
 * @param amount   in the unit; {@code null}: one (added), all of it (taken, moved); how much of the whole recipe is cooked
 *                 or planned; {@code null} to buy: no amount
 * @param size     grams (units of a supplement) of one package added
 * @param place    where it goes; {@code null} of food added: it waits to be put away
 * @param until    its date, {@code null} for none (a lot moved keeps its own); the day a recipe is planned for, {@code
 *                 null} for some day
 * @param reason   why it is taken
 * @param frozen   it is frozen now
 * @param store    what is cooked goes into the recipe's storage; what a planned recipe lacks goes on the shopping list
 * @param plan     what cooking takes and lacks, as it was when it was proposed; {@code null} for anything but a recipe
 */
public record StockProposal(StockProposalKind kind, StockItem item, Food food, String name, StockUnit unit, Double amount,
                            Double size, StockPlace place, LocalDate until, StockDateKind dateKind, StockTakeReason reason,
                            boolean frozen, boolean store, CookingService.Plan plan) {

    /** A change of what is there, not a cooking. */
    public StockProposal(StockProposalKind kind, StockItem item, Food food, String name, StockUnit unit, Double amount,
                         Double size, StockPlace place, LocalDate until, StockDateKind dateKind, StockTakeReason reason,
                         boolean frozen) {
        this(kind, item, food, name, unit, amount, size, place, until, dateKind, reason, frozen, false, null);
    }

    /** So much of the recipe was cooked. */
    public static StockProposal cooked(Food recipe, double share, boolean store, CookingService.Plan plan) {
        return new StockProposal(StockProposalKind.COOK, null, recipe, null, null, share, null, null, null, null, null, false,
                store, plan);
    }

    /** Something for the shopping list. */
    public static StockProposal buy(Food food, String name, StockUnit unit, Double amount, Double size) {
        return new StockProposal(StockProposalKind.BUY, null, food, name, unit, amount, size, null, null, null, null, false);
    }

    /** So much of the recipe is to be cooked. */
    public static StockProposal planned(Food recipe, double share, LocalDate day, boolean shopping, CookingService.Plan plan) {
        return new StockProposal(StockProposalKind.PLAN, null, recipe, null, null, share, null, null, day, null, null, false,
                shopping, plan);
    }

    /** Whether it corrects the other one: the same is done with the same lot, or the same food is added. */
    public boolean replaces(StockProposal other) {
        return kind == other.kind && (item != null ? other.item != null && item.getUuid().equals(other.item.getUuid())
                : food != null ? other.food != null && food.getUuid().equals(other.food.getUuid())
                : other.food == null && name != null && name.equalsIgnoreCase(other.name));
    }

    /**
     * Whether it cannot stand beside an earlier one of the same answer: a food that ran out leaves nothing to take of its
     * lots, so of the two the later one counts. A recipe said to be cooked again is the same cooking, corrected; so is one
     * planned again for the same day, and a food to buy that is named again.
     */
    public boolean excludes(StockProposal earlier) {
        if (kind == StockProposalKind.COOK && earlier.kind == StockProposalKind.COOK) {
            return food.getUuid().equals(earlier.food.getUuid());
        }
        if (kind == StockProposalKind.BUY && earlier.kind == StockProposalKind.BUY) {
            return replaces(earlier);
        }
        if (kind == StockProposalKind.PLAN && earlier.kind == StockProposalKind.PLAN) {
            return food.getUuid().equals(earlier.food.getUuid()) && java.util.Objects.equals(until, earlier.until);
        }
        return kind == StockProposalKind.TAKE && earlier.kind == StockProposalKind.TAKE
                && (reason == StockTakeReason.RAN_OUT || earlier.reason == StockTakeReason.RAN_OUT)
                && (item.getUuid().equals(earlier.item.getUuid()) || item.getFood() != null && earlier.item.getFood() != null
                && item.getFood().getUuid().equals(earlier.item.getFood().getUuid()));
    }
}
