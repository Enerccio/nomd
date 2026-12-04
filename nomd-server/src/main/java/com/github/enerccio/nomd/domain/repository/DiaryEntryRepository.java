package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface DiaryEntryRepository extends ExtendableRepository<DiaryEntry> {

    /** The user's entries of the days from and to (both included), by day and then as they were logged. */
    List<DiaryEntry> findByDays(User user, LocalDate from, LocalDate to) throws Exception;

    /** The days from and to (both included) the user logged something on. */
    List<LocalDate> findLoggedDays(User user, LocalDate from, LocalDate to) throws Exception;

    /** The user's entries of the food (not deleted). */
    List<DiaryEntry> findByFood(User user, Food food) throws Exception;

    /** Every user's entries of the food, not deleted (a shared food's, when its database is imported again). */
    List<DiaryEntry> findAllByFood(Food food) throws Exception;

    /**
     * The sums of the nutrients the user ate on the days from and to (both included): nutrient code to amount.
     * A nutrient no eaten food has a value of is missing.
     */
    Map<String, Double> sumNutrients(User user, LocalDate from, LocalDate to) throws Exception;

}
