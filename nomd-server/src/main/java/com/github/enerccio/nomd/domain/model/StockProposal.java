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
 * @param food     the food added, {@code null} when it is only named, or the lot says it; the recipe cooked
 * @param name     what food without an entry in the databases is called
 * @param unit     the unit of the amount of food added
 * @param amount   in the unit; {@code null}: one (added), all of it (taken, moved); how much of the whole recipe is cooked
 * @param size     grams (units of a supplement) of one package added
 * @param place    where it goes; {@code null} of food added: it waits to be put away
 * @param until    its date, {@code null} for none (a lot moved keeps its own)
 * @param reason   why it is taken
 * @param frozen   it is frozen now
 * @param store    what is cooked goes into the recipe's storage
 * @param plan     what cooking takes, as it was when it was proposed; {@code null} for anything else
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

    /** Whether it corrects the other one: the same is done with the same lot, or the same food is added. */
    public boolean replaces(StockProposal other) {
        return kind == other.kind && (item != null ? other.item != null && item.getUuid().equals(other.item.getUuid())
                : food != null ? other.food != null && food.getUuid().equals(other.food.getUuid())
                : other.food == null && name != null && name.equalsIgnoreCase(other.name));
    }

    /**
     * Whether it cannot stand beside an earlier one of the same answer: a food that ran out leaves nothing to take of its
     * lots, so of the two the later one counts. A recipe said to be cooked again is the same cooking, corrected.
     */
    public boolean excludes(StockProposal earlier) {
        if (kind == StockProposalKind.COOK && earlier.kind == StockProposalKind.COOK) {
            return food.getUuid().equals(earlier.food.getUuid());
        }
        return kind == StockProposalKind.TAKE && earlier.kind == StockProposalKind.TAKE
                && (reason == StockTakeReason.RAN_OUT || earlier.reason == StockTakeReason.RAN_OUT)
                && (item.getUuid().equals(earlier.item.getUuid()) || item.getFood() != null && earlier.item.getFood() != null
                && item.getFood().getUuid().equals(earlier.item.getFood().getUuid()));
    }
}
