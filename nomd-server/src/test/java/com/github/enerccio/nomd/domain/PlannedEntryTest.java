package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Planned entries: logged ahead or ticked as planned, counted as the plan, eaten by hand or when the day is finished. */
class PlannedEntryTest extends NomdTestBase {

    private static final LocalDate PAST = LocalDate.of(2026, 3, 10);

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private SettingService settingService;

    private Food food() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("oats"));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 380.0), null);
        return food;
    }

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    @Test
    void foodOnALaterDayIsPlannedAndCannotBeEatenYet() throws Exception {
        login();
        Food oats = food();
        LocalDate tomorrow = today().plusDays(1);
        assertThat(diaryService.isAhead(tomorrow)).isTrue();
        assertThat(diaryService.isAhead(today())).isFalse();

        DiaryEntry ahead = diaryService.log(tomorrow, oats, 50, null, "Breakfast");
        assertThat(ahead.isPlanned()).isTrue();
        // it stays planned there whatever is asked, and can't be eaten yet
        DiaryEntry changed = diaryService.change(ahead, 60, null, "08:00", false);
        assertThat(changed.isPlanned()).isTrue();
        assertThatThrownBy(() -> diaryService.eaten(changed)).isInstanceOf(IllegalArgumentException.class);
        // the plan counts in the day's totals
        assertThat(diaryService.totals(tomorrow, tomorrow).get(Nutrient.ENERGY)).isCloseTo(228, within(0.001));

        // copied to today it stays planned, copied to an earlier day it is eaten there
        DiaryEntry today = diaryService.copy(List.of(changed), today(), null).getFirst();
        assertThat(today.isPlanned()).isTrue();
        assertThat(diaryService.copy(List.of(changed), PAST, null).getFirst().isPlanned()).isFalse();
    }

    @Test
    void entriesArePastedAsPlanned() throws Exception {
        login();
        Food oats = food();
        DiaryEntry eaten = diaryService.log(PAST, oats, 50, null, "Breakfast");
        assertThat(eaten.isPlanned()).isFalse();
        // eaten food copied to today is eaten, pasted as planned it is the plan
        assertThat(diaryService.copy(List.of(eaten), today(), "Dinner").getFirst().isPlanned()).isFalse();
        DiaryEntry plan = diaryService.copy(List.of(eaten), today(), "Dinner", true).getFirst();
        assertThat(plan.isPlanned()).isTrue();
        assertThat(plan.getMealGroup()).isEqualTo("Dinner");
        assertThat(diaryService.copy(List.of(eaten), today().plusDays(2), null, false).getFirst().isPlanned()).isTrue();
    }

    @Test
    void aPlannedEntryIsEatenAtTheTimeNowOrWithTheTimeGiven() throws Exception {
        login();
        Food oats = food();
        LocalDate today = today();
        DiaryEntry plan = diaryService.add(today, oats, 50, null, "Breakfast", "07:00", MatchMethod.MANUAL, true);
        assertThat(plan.isPlanned()).isTrue();
        DiaryEntry eaten = diaryService.eaten(plan);
        assertThat(eaten.isPlanned()).isFalse();
        assertThat(eaten.getTime()).isNotNull().isNotEqualTo("07:00").matches("\\d{2}:\\d{2}");

        DiaryEntry second = diaryService.add(today, oats, 30, null, "Snacks", null, MatchMethod.MANUAL, true);
        DiaryEntry atTen = diaryService.change(second, 30, null, "10:00", false);
        assertThat(atTen.isPlanned()).isFalse();
        assertThat(atTen.getTime()).isEqualTo("10:00");
        // null keeps it as it is; true plans it again
        assertThat(diaryService.change(atTen, 30, null, "10:00", null).isPlanned()).isFalse();
        assertThat(diaryService.change(atTen, 30, null, "10:00", true).isPlanned()).isTrue();
        // an ordinary log on today is eaten
        assertThat(diaryService.log(today, oats, 10, null, null).isPlanned()).isFalse();
    }

    @Test
    void finishingTheDayMakesItsPlannedEntriesEaten() throws Exception {
        login();
        Food oats = food();
        DiaryEntry plan = diaryService.add(PAST, oats, 50, null, "Dinner", "19:00", MatchMethod.MANUAL, true);
        diaryService.add(PAST, oats, 20, null, "Lunch", null, MatchMethod.MANUAL, false);
        assertThat(diaryService.findDay(PAST)).filteredOn(DiaryEntry::isPlanned).hasSize(1);

        dayService.setCompleted(PAST, true);
        assertThat(diaryService.findDay(PAST)).noneMatch(DiaryEntry::isPlanned);
        assertThat(diaryService.findDay(PAST)).filteredOn(e -> e.getId().equals(plan.getId())).singleElement()
                .satisfies(e -> assertThat(e.getTime()).isEqualTo("19:00"));
    }
}
