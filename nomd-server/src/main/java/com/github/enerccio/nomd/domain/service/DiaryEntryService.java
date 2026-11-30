package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The food diary of the current user.
 */
public interface DiaryEntryService extends ExtendableService<DiaryEntry, DiaryEntryRepository> {

    /**
     * Logs the food on the day: resolves the amount to grams and the factor, and remembers it on the user's own food as
     * the suggestion for next time.
     *
     * @param amount     portions, or grams when {@code portionKey} is {@code null}; units for a supplement
     * @param portionKey the key of one of the food's portions, or {@code null}
     * @param mealGroup  Breakfast, Lunch... or {@code null}
     */
    DiaryEntry log(LocalDate day, Food food, double amount, String portionKey, String mealGroup) throws Exception;

    /** The user's entries of the day, as they were logged. */
    List<DiaryEntry> findDay(LocalDate day) throws Exception;

    List<DiaryEntry> findDays(LocalDate from, LocalDate to) throws Exception;

    /** What the user ate on the days from and to (both included), per nutrient in catalog order; unknown ones are missing. */
    Map<Nutrient, Double> totals(LocalDate from, LocalDate to) throws Exception;

}
