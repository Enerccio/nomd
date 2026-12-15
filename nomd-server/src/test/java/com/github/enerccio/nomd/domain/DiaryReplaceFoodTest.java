package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Replacing the food of entries with another: each keeps its weight, its group, time and place. */
class DiaryReplaceFoodTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 9);

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    private Food food(String name, List<Portion> portions) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setPortions(portions);
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0), null);
        return food;
    }

    @Test
    void theEntriesKeepTheirWeightsGroupsAndTimes() throws Exception {
        login();
        Food bread = food("white bread", List.of(new Portion("slice", "slice", 30.0)));
        Food rye = food("rye bread", List.of(new Portion("slice", "slice", 30.0)));
        Food cheese = food("cheese", List.of(new Portion("slice", "slice", 20.0)));
        DiaryEntry slices = diaryService.add(DAY, bread, 2, "slice", "breakfast", "08:15");
        DiaryEntry grams = diaryService.add(DAY, bread, 75, null, "dinner", null);
        DiaryEntry other = diaryService.add(DAY, cheese, 2, "slice", "breakfast", null);

        List<DiaryEntry> replaced = diaryService.replaceFood(List.of(slices, grams, other), rye);

        // a portion of the same weight stays; the rest is in grams of the new food
        assertThat(replaced).allSatisfy(entry -> assertThat(entry.getFood().getId()).isEqualTo(rye.getId()));
        DiaryEntry first = replaced.get(0);
        assertThat(first.getPortion()).isEqualTo("slice");
        assertThat(first.getAmount()).isEqualTo(2.0);
        assertThat(first.getGrams()).isCloseTo(60.0, within(1e-9));
        assertThat(first.getMealGroup()).isEqualTo("breakfast");
        assertThat(first.getTime()).isEqualTo("08:15");
        assertThat(replaced.get(1).getGrams()).isCloseTo(75.0, within(1e-9));
        assertThat(replaced.get(1).getMealGroup()).isEqualTo("dinner");
        // the cheese's slice weighs 20 g, the rye's 30 g: 40 g of rye
        assertThat(replaced.get(2).getPortion()).isNull();
        assertThat(replaced.get(2).getAmount()).isCloseTo(40.0, within(1e-9));
        assertThat(diaryService.findDay(DAY)).hasSize(3);
    }

    @Test
    void aWeightThatCannotBeKeptChangesNothing() throws Exception {
        login();
        Food bread = food("bread", List.of());
        Food zinc = new Food();
        zinc.setName(uniqueName("zinc"));
        zinc.setKind(FoodKind.SUPPLEMENT);
        zinc = foodService.save(zinc);
        Food magnesium = new Food();
        magnesium.setName(uniqueName("magnesium"));
        magnesium.setKind(FoodKind.SUPPLEMENT);
        magnesium = foodService.save(magnesium);
        LocalDate day = DAY.plusDays(1);
        DiaryEntry toast = diaryService.add(day, bread, 50, null, null, null);
        DiaryEntry tablets = diaryService.add(day, zinc, 2, null, null, null);

        // a supplement by the piece keeps its count for another one
        assertThat(diaryService.replaceFood(List.of(tablets), magnesium)).singleElement()
                .satisfies(entry -> assertThat(entry.getFactor()).isEqualTo(2.0));
        // the bread's 50 g as tablets that do not say what one weighs: refused, and nothing changed
        Long breadId = bread.getId();
        Food tablet = magnesium;
        assertThatThrownBy(() -> diaryService.replaceFood(List.of(toast), tablet))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(diaryService.findForUser(toast.getUuid()).getFood().getId()).isEqualTo(breadId);
    }
}
