package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.repository.SupplementStackRepository;

import java.time.LocalDate;
import java.util.List;

/**
 * The user's supplement stacks: what each holds, the days it is planned on, and taking it (its items logged to the
 * diary, marked with it), by hand or by itself.
 */
public interface SupplementStackService extends ExtendableService<SupplementStack, SupplementStackRepository> {

    /** An item of a stack with its food; {@code food} is {@code null} when the food is gone. */
    record Item(Food food, double amount, String portion) {
    }

    /** The user's stacks, not deleted, in their order (then by name). */
    List<SupplementStack> findStacks() throws Exception;

    /** The stack's items with their foods, in their order (an item whose food is gone has none). */
    List<Item> items(SupplementStack stack) throws Exception;

    /** Saves the stack (new ones at the end) with its items. */
    SupplementStack saveStack(SupplementStack stack, List<Item> items) throws Exception;

    /** The stacks planned on the day, in their order. */
    List<SupplementStack> plannedOn(LocalDate day) throws Exception;

    /** Puts the food {@code to} in place of {@code from} in the user's stacks; returns how many items changed. */
    int replaceFood(Food from, Food to) throws Exception;

    /**
     * Takes the stack on the day: an entry of each item (at the stack's time, none in a group), marked with the stack.
     * Taking it again changes nothing. The day must not be completed.
     *
     * @return the stack's entries of the day
     */
    List<DiaryEntry> take(SupplementStack stack, LocalDate day) throws Exception;

    /** Unticks the stack on the day: its entries of the day go to the trash and it does not log itself again. */
    void untake(SupplementStack stack, LocalDate day) throws Exception;

    /**
     * Logs the stacks that log themselves, planned on the day and not taken or unticked yet, when the day is not after
     * today and not completed. A stack without a start date does not fill in the days before it was created.
     *
     * @return how many stacks were logged
     */
    int logAutomatic(LocalDate day, LocalDate today) throws Exception;
}
