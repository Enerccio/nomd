package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Supplement stacks: planned by days and dates, taken into the diary, unticked, logging themselves. */
class SupplementStackTest extends NomdTestBase {

    /** A Monday. */
    private static final LocalDate MONDAY = LocalDate.of(2026, 3, 2);

    @Autowired
    private SupplementStackService stackService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    private Food supplement(String name, Nutrient nutrient, double perUnit) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setKind(FoodKind.SUPPLEMENT);
        food.setUnitName("tablet");
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(nutrient, perUnit), null);
        return food;
    }

    private SupplementStack stack(String name, boolean autoLog, Set<DayOfWeek> days, Food... foods) throws Exception {
        SupplementStack stack = new SupplementStack();
        stack.setName(name);
        stack.setAutoLog(autoLog);
        stack.setDays(days);
        stack.setTime("08:00");
        List<SupplementStackService.Item> items = java.util.Arrays.stream(foods)
                .map(food -> new SupplementStackService.Item(food, 2, null)).toList();
        return stackService.saveStack(stack, items);
    }

    @Test
    void aStackIsPlannedOnItsDaysWithinItsDatesInItsOrder() throws Exception {
        login();
        Food d = supplement("vitamin D", Nutrient.VITAMIN_D, 25);
        SupplementStack daily = stack("Daily", false, Set.of(), d);
        SupplementStack weekend = stack("Weekend", false, Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), d);
        daily.setActiveFrom(MONDAY.plusDays(1));
        daily = stackService.save(daily);

        assertThat(stackService.findStacks()).extracting(SupplementStack::getName).containsExactly("Daily", "Weekend");
        assertThat(stackService.plannedOn(MONDAY)).isEmpty();
        assertThat(stackService.plannedOn(MONDAY.plusDays(1))).extracting(SupplementStack::getName)
                .containsExactly("Daily");
        assertThat(stackService.plannedOn(MONDAY.plusDays(5))).extracting(SupplementStack::getName)
                .containsExactly("Daily", "Weekend");
        assertThat(stackService.items(weekend)).singleElement().satisfies(item -> {
            assertThat(item.food().getId()).isEqualTo(d.getId());
            assertThat(item.amount()).isEqualTo(2.0);
        });
    }

    @Test
    void takingLogsTheItemsMarkedWithTheStackOnceAndUntickingTakesThemBack() throws Exception {
        login();
        Food d = supplement("vitamin D", Nutrient.VITAMIN_D, 25);
        Food zinc = supplement("zinc", Nutrient.ZINC, 15);
        SupplementStack stack = stack("Morning", false, Set.of(), d, zinc);

        List<DiaryEntry> taken = stackService.take(stack, MONDAY);
        assertThat(stackService.take(stack, MONDAY)).hasSize(2);

        List<DiaryEntry> day = diaryService.findDay(MONDAY);
        assertThat(day).hasSize(2).allSatisfy(entry -> {
            assertThat(entry.getStack()).isEqualTo(stack.getId());
            assertThat(entry.getMatchMethod()).isEqualTo(MatchMethod.STACK);
            assertThat(entry.getTime()).isEqualTo("08:00");
            assertThat(entry.getMealGroup()).isNull();
        });
        assertThat(taken).extracting(e -> e.getFood().getId()).containsExactly(d.getId(), zinc.getId());
        assertThat(diaryService.totals(MONDAY, MONDAY).get(Nutrient.ZINC)).isCloseTo(30, within(0.001));

        stackService.untake(stack, MONDAY);
        assertThat(diaryService.findDay(MONDAY)).isEmpty();
        assertThat(diaryDayService.findSkippedStacks(MONDAY)).containsExactly(stack.getId());
        // taking it again clears the skip
        stackService.take(stack, MONDAY);
        assertThat(diaryDayService.findSkippedStacks(MONDAY)).isEmpty();
    }

    @Test
    void aStackLogsItselfOnPlannedDaysUpToTodayUnlessUntickedOrTheDayIsFinished() throws Exception {
        login();
        Food d = supplement("vitamin D", Nutrient.VITAMIN_D, 25);
        SupplementStack auto = stack("Auto", true, Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), d);
        stack("By hand", false, Set.of(), d);
        LocalDate tuesday = MONDAY.plusDays(1);
        LocalDate wednesday = MONDAY.plusDays(2);
        // created today without a start date: the days before are not filled in
        assertThat(stackService.logAutomatic(MONDAY, tuesday)).isZero();
        auto.setActiveFrom(MONDAY);
        stackService.saveStack(auto, stackService.items(auto));

        assertThat(stackService.logAutomatic(MONDAY, tuesday)).isEqualTo(1);
        assertThat(stackService.logAutomatic(MONDAY, tuesday)).isZero();
        assertThat(diaryService.findDay(MONDAY)).singleElement()
                .satisfies(entry -> assertThat(entry.getStack()).isEqualTo(auto.getId()));
        // not planned on Wednesday, and Tuesday is not logged ahead of today
        assertThat(stackService.logAutomatic(wednesday, wednesday)).isZero();
        assertThat(stackService.logAutomatic(tuesday, MONDAY)).isZero();

        stackService.untake(auto, MONDAY);
        assertThat(stackService.logAutomatic(MONDAY, tuesday)).isZero();
        assertThat(diaryService.findDay(MONDAY)).isEmpty();

        diaryDayService.setCompleted(tuesday, true);
        assertThat(stackService.logAutomatic(tuesday, tuesday)).isZero();
        assertThatThrownBy(() -> stackService.take(auto, tuesday))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
    }
}
