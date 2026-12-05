package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.MatchMethod;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The food diary of the current user. The methods the user changes the diary with refuse a completed day
 * ({@link DayCompletedException}); what the program itself follows up (a food's portion that changed, an import) saves
 * the entries directly.
 */
public interface DiaryEntryService extends ExtendableService<DiaryEntry, DiaryEntryRepository> {

    /** A change of a day the user has marked completed. */
    class DayCompletedException extends IllegalStateException {
        public DayCompletedException(LocalDate day) {
            this(day, "The day " + day + " is completed");
        }

        protected DayCompletedException(LocalDate day, String message) {
            super(message);
        }
    }

    /**
     * Logs the food on the day: resolves the amount to grams and the factor, and remembers it on the user's own food as
     * the suggestion for next time.
     *
     * @param amount     portions, or grams when {@code portionKey} is {@code null}; units for a supplement
     * @param portionKey the key of one of the food's portions, or {@code null}
     * @param mealGroup  the key of a diary group, or {@code null} (Other)
     */
    DiaryEntry log(LocalDate day, Food food, double amount, String portionKey, String mealGroup) throws Exception;

    /** As {@link #log}, at the end of the group, at a time ({@code HH:mm}, or {@code null}). */
    DiaryEntry add(LocalDate day, Food food, double amount, String portionKey, String mealGroup, String time)
            throws Exception;

    /** As {@link #add}, with how the food was matched (the language model's proposal, a barcode...). */
    DiaryEntry add(LocalDate day, Food food, double amount, String portionKey, String mealGroup, String time,
                   MatchMethod method) throws Exception;

    /** Changes an entry's amount, unit and time. */
    DiaryEntry change(DiaryEntry entry, double amount, String portionKey, String time) throws Exception;

    /** Deletes the entries (to the trash). */
    void remove(List<DiaryEntry> entries) throws Exception;

    /**
     * Puts the entries into the group in this order (they may come from other groups of the day): the group's order
     * is the list's.
     */
    void arrange(LocalDate day, String mealGroup, List<DiaryEntry> ordered) throws Exception;

    /** Copies the entries to the end of the group of the day; the copies, in the same order. */
    List<DiaryEntry> copy(List<DiaryEntry> entries, LocalDate day, String mealGroup) throws Exception;

    /**
     * Breaks a recipe's entry down: in its place, an entry of each ingredient in the proportion eaten (a half portion of
     * the recipe is half of each ingredient), in the recipe's group at its time; the recipe's entry is deleted. The
     * values stay the same except the water the cooking took in or gave off.
     *
     * @return the ingredients' entries
     */
    List<DiaryEntry> breakDown(DiaryEntry recipeEntry) throws Exception;

    /** Whether the user marked the day completed: it can't be changed then. */
    boolean isCompleted(LocalDate day) throws Exception;

    /** The user's entries of the day, as they were logged. */
    List<DiaryEntry> findDay(LocalDate day) throws Exception;

    List<DiaryEntry> findDays(LocalDate from, LocalDate to) throws Exception;

    /** The days from and to (both included) with something logged. */
    List<LocalDate> findLoggedDays(LocalDate from, LocalDate to) throws Exception;

    /** What the user ate on the days from and to (both included), per nutrient in catalog order; unknown ones are missing. */
    Map<Nutrient, Double> totals(LocalDate from, LocalDate to) throws Exception;

}
