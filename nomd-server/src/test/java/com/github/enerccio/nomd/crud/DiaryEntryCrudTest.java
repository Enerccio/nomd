package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class DiaryEntryCrudTest extends ExtendableCrudContract<DiaryEntry> {

    @Autowired
    private DiaryEntryService service;

    @Autowired
    private FoodService foodService;

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(name);
        return foodService.save(food);
    }

    @Override
    protected OwnedService<DiaryEntry, ?> service() {
        return service;
    }

    @Override
    protected DiaryEntry newEntity() throws Exception {
        DiaryEntry entry = new DiaryEntry();
        entry.setDay(LocalDate.of(2026, 1, 2));
        entry.setFood(food("Apple"));
        entry.setGrams(150.0);
        entry.setFactor(1.5);
        entry.setAmount(150.0);
        entry.setMealGroup("Snacks");
        entry.setPhrase("an apple");
        entry.setMatchMethod(MatchMethod.LLM);
        return entry;
    }

    @Override
    protected void assertCreated(DiaryEntry loaded) {
        assertThat(loaded.getDay()).isEqualTo(LocalDate.of(2026, 1, 2));
        assertThat(loaded.getGrams()).isEqualTo(150.0);
        assertThat(loaded.getFactor()).isEqualTo(1.5);
        assertThat(loaded.getMealGroup()).isEqualTo("Snacks");
        assertThat(loaded.getPhrase()).isEqualTo("an apple");
        assertThat(loaded.getMatchMethod()).isEqualTo(MatchMethod.LLM);
    }

    @Override
    protected void modify(DiaryEntry entity) {
        entity.setMealGroup("Lunch");
        entity.setTime("12:30");
    }

    @Override
    protected void assertModified(DiaryEntry loaded) {
        assertThat(loaded.getMealGroup()).isEqualTo("Lunch");
        assertThat(loaded.getTime()).isEqualTo("12:30");
    }
}
