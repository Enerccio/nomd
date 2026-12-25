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

    /**
     * As {@link #add}, planned or not: an entry on a day after the user's today is planned whatever is asked
     * ({@link DiaryEntry#isPlanned()}).
     */
    DiaryEntry add(LocalDate day, Food food, double amount, String portionKey, String mealGroup, String time,
                   MatchMethod method, boolean planned) throws Exception;

    /**
     * As {@link #add}, with the user's switch whether food in stock is taken off it ({@code StockService}); it is unless
     * they say so.
     */
    DiaryEntry add(LocalDate day, Food food, double amount, String portionKey, String mealGroup, String time,
                   MatchMethod method, boolean planned, boolean fromStock) throws Exception;

    /** Changes an entry's amount, unit and time. */
    DiaryEntry change(DiaryEntry entry, double amount, String portionKey, String time) throws Exception;

    /**
     * Changes an entry's amount, unit and time, and whether it is planned ({@code null}: as it is). An entry of a day
     * after the user's today stays planned.
     */
    DiaryEntry change(DiaryEntry entry, double amount, String portionKey, String time, Boolean planned) throws Exception;

    /**
     * A search of the diary's food. Every part may be left out ({@code null}).
     *
     * @param text      words that must all be in the food's name, its brand or the name of its group of foods (case and
     *                  diacritics do not matter)
     * @param from      the first day searched
     * @param to        the last day searched (included)
     * @param mealGroup the meal group's key or name; empty (or "Other") for food of no group
     * @param nutrient  a nutrient the entry must have between {@code min} and {@code max} (in the nutrient's unit, for
     *                  the amount eaten)
     * @param forward   searched from the start ({@code from}, else today) onwards; else back from {@code to}, else today
     * @param byName    the results by the food's name; else by the day, the one closest to today first
     * @param limit     the most entries found (from the start, in the direction searched)
     * @param today     the user's today
     */
    record Search(String text, LocalDate from, LocalDate to, String mealGroup, Nutrient nutrient, Double min, Double max,
                  boolean forward, boolean byName, int limit, LocalDate today) {
    }

    /** An entry found, with its values for the amount eaten. */
    record Found(DiaryEntry entry, Map<Nutrient, Double> values) {
    }

    /** The user's entries that match the search, sorted as it asks. */
    List<Found> search(Search search) throws Exception;

    /**
     * Replaces the food of entries with another, each keeping its weight: in a portion of the new food when it has the
     * same portion of the same weight, else in grams (in units of a supplement that knows what one weighs). An entry
     * without a weight (a supplement by the piece) keeps its number of units for a supplement by the piece. The rest
     * stays: the group, the time, the place in the group, whether it is planned. All or none are changed.
     *
     * @throws IllegalArgumentException when the food is not the user's, or an entry's weight cannot be kept
     */
    List<DiaryEntry> replaceFood(List<DiaryEntry> entries, Food food) throws Exception;

    /**
     * Marks a planned entry eaten: an ordinary entry from then on, at the time now when its day is the user's today (it
     * keeps its time on another day). An entry of a later day can't be eaten yet ({@link IllegalArgumentException}).
     */
    DiaryEntry eaten(DiaryEntry entry) throws Exception;

    /** Makes the day's planned entries ordinary ones (when the day is finished). */
    void convertPlanned(LocalDate day) throws Exception;

    /** Whether the day is after the user's today: what is logged on it is planned. */
    boolean isAhead(LocalDate day) throws Exception;

    /** Deletes the entries (to the trash). */
    void remove(List<DiaryEntry> entries) throws Exception;

    /**
     * Puts the entries into the group in this order (they may come from other groups of the day): the group's order
     * is the list's.
     */
    void arrange(LocalDate day, String mealGroup, List<DiaryEntry> ordered) throws Exception;

    /**
     * As {@link #arrange(LocalDate, String, List)}, and the {@code joining} entries (dropped into a group of foods) join
     * the group {@code bundle} of the day, which ends in this meal; {@code null} joins none.
     */
    void arrange(LocalDate day, String mealGroup, List<DiaryEntry> ordered, String bundle, List<DiaryEntry> joining)
            throws Exception;

    /**
     * Groups the entries (of one day and meal, none of a supplement stack) as one: the diary shows them together under
     * the name and moves them as one. Entries already in a group bring their whole group in, and its name when no name
     * is given. The group takes the place of its first entry. At least two entries.
     *
     * @param name the group's name, {@code null} or blank for none (or the joined group's)
     * @return the group's key
     */
    String bundle(List<DiaryEntry> entries, String name) throws Exception;

    /** Names the group of the day ({@code null} or blank: no name). */
    void renameBundle(LocalDate day, String bundle, String name) throws Exception;

    /** Takes the entries out of their groups (they stay in the meal); a group left with one entry is no group. */
    void unbundle(List<DiaryEntry> entries) throws Exception;

    /** Disbands the group of the day: its entries stay in the meal, in its place. */
    void disband(LocalDate day, String bundle) throws Exception;

    /** Copies the entries to the end of the group of the day; the copies, in the same order. */
    List<DiaryEntry> copy(List<DiaryEntry> entries, LocalDate day, String mealGroup) throws Exception;

    /**
     * As {@link #copy(List, LocalDate, String)}; with {@code planned} the copies are planned on any day (food the user
     * means to eat there), else planned as a copy is (on a day ahead, or a plan copied to today or later).
     */
    List<DiaryEntry> copy(List<DiaryEntry> entries, LocalDate day, String mealGroup, boolean planned) throws Exception;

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
