package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface DiaryEntryRepository extends ExtendableRepository<DiaryEntry> {

    /** The user's entries of the days from and to (both included), by day and then as they were logged. */
    List<DiaryEntry> findByDays(User user, LocalDate from, LocalDate to) throws Exception;

    /** The days from and to (both included) the user logged something on. */
    List<LocalDate> findLoggedDays(User user, LocalDate from, LocalDate to) throws Exception;

    /** The user's entries of the food (not deleted). */
    List<DiaryEntry> findByFood(User user, Food food) throws Exception;

    /** The ids of the foods (and recipes) the user logged from the day on ({@code null}: ever), each once, not deleted entries. */
    List<Long> findLoggedFoodIds(User user, LocalDate from) throws Exception;

    /** How the user logged a food: the last day and how many times. */
    record Usage(LocalDate lastDay, long count) {
    }

    /** How the user logged each of the foods (ids) from the day on ({@code null}: ever); a food never logged is missing. */
    Map<Long, Usage> findUsage(User user, Collection<Long> foods, LocalDate from) throws Exception;

    /** Every user's entries of the food, not deleted (a shared food's, when its database is imported again). */
    List<DiaryEntry> findAllByFood(Food food) throws Exception;

    /**
     * The sums of the nutrients the user ate on the days from and to (both included): nutrient code to amount.
     * A nutrient no eaten food has a value of is missing.
     */
    Map<String, Double> sumNutrients(User user, LocalDate from, LocalDate to) throws Exception;

    /**
     * The sums of the given nutrients (codes) the user ate on each day from and to (both included): day to nutrient
     * code to amount. A day nothing is logged on is missing; so is a nutrient no food of the day has a value of.
     */
    Map<LocalDate, Map<String, Double>> sumNutrientsByDay(User user, LocalDate from, LocalDate to,
                                                          Collection<String> codes) throws Exception;

}
