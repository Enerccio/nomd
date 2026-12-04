package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class DiaryEntryServiceImpl extends ExtendableServiceImpl<DiaryEntry, DiaryEntryRepository> implements DiaryEntryService {

    @Autowired
    private FoodService foodService;

    @Override
    @CommonTx
    public DiaryEntry log(LocalDate day, Food food, double amount, String portionKey, String mealGroup) throws Exception {
        Food current = food == null ? null : foodService.find(foodService.cache(food));
        if (current == null || !(current.isShared() || current.getOwner().getId().equals(currentUser.getId()))) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        Amounts.Resolved resolved = Amounts.resolve(current, amount, portionKey);
        DiaryEntry entry = new DiaryEntry();
        entry.setDay(day);
        entry.setFood(current);
        entry.setAmount(amount);
        entry.setPortion(portionKey);
        entry.setUnitLabel(resolved.unitLabel());
        entry.setGrams(resolved.grams());
        entry.setFactor(resolved.factor());
        entry.setMealGroup(mealGroup);
        entry.setMatchMethod(MatchMethod.MANUAL);
        DiaryEntry saved = save(entry);
        if (!current.isShared()) {
            // the suggestion for next time; a shared food has no per-user place for it yet
            current.setLastAmount(amount);
            current.setLastPortion(portionKey);
            foodService.saveWithoutModification(current);
        }
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<DiaryEntry> findDay(LocalDate day) throws Exception {
        return findDays(day, day);
    }

    @Override
    @CommonTxReadOnly
    public List<DiaryEntry> findDays(LocalDate from, LocalDate to) throws Exception {
        return getRepository().findByDays(currentUser, from, to);
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, Double> totals(LocalDate from, LocalDate to) throws Exception {
        Map<Nutrient, Double> totals = new EnumMap<>(Nutrient.class);
        for (Map.Entry<String, Double> sum : getRepository().sumNutrients(currentUser, from, to).entrySet()) {
            Nutrient nutrient = Nutrient.ofCode(sum.getKey());
            if (nutrient != null) {
                totals.put(nutrient, sum.getValue());
            }
        }
        return totals;
    }
}
