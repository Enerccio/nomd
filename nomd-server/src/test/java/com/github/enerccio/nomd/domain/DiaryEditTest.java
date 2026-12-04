package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.DiaryOrder;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** The diary as its view changes it: groups, order, copies, recipes broken down, completed days. */
class DiaryEditTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 1);

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private BiometricService biometricService;

    private Food food(String name, double energy) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setPortions(List.of(new Portion("slice", "slice", 30.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, energy, Nutrient.PROTEIN, 10.0), null);
        return food;
    }

    private static List<String> names(List<DiaryEntry> entries) {
        return entries.stream().map(entry -> entry.getFood().getName()).toList();
    }

    private List<DiaryEntry> group(LocalDate day, String key) throws Exception {
        return DiaryOrder.sort(diaryService.findDay(day).stream()
                .filter(entry -> java.util.Objects.equals(MealGroup.resolve(MealGroup.DEFAULTS, entry.getMealGroup()), key))
                .toList());
    }

    @Test
    void groupsAreKeptByKeyAndFoundByName() {
        assertThat(new UserSetting().getMealGroups()).isEqualTo(MealGroup.DEFAULTS);
        List<MealGroup> renamed = List.of(new MealGroup("Breakfast", "Morning"), new MealGroup("g-1", "Second dinner"));
        assertThat(MealGroup.resolve(renamed, "Breakfast")).isEqualTo("Breakfast");
        assertThat(MealGroup.resolve(renamed, "second DINNER")).isEqualTo("g-1");
        assertThat(MealGroup.resolve(renamed, "Lunch")).isNull();
        assertThat(MealGroup.resolve(renamed, null)).isNull();
        UserSetting setting = new UserSetting();
        setting.setMealGroups(List.of());
        assertThat(setting.getMealGroups()).isEmpty();
    }

    @Test
    void entriesAreOrderedMovedAndCopied() throws Exception {
        login();
        Food bread = food("bread", 250);
        Food butter = food("butter", 700);
        Food tea = food("tea", 1);
        DiaryEntry a = diaryService.add(DAY, bread, 2, "slice", "Breakfast", "08:00");
        DiaryEntry b = diaryService.add(DAY, butter, 10, null, "Breakfast", null);
        DiaryEntry c = diaryService.add(DAY, tea, 250, null, "Snacks", null);
        assertThat(a.getGrams()).isEqualTo(60.0);
        assertThat(names(group(DAY, "Breakfast"))).containsExactly(bread.getName(), butter.getName());

        // the tea dragged between the bread and the butter
        diaryService.arrange(DAY, "Breakfast", List.of(a, c, b));
        assertThat(names(group(DAY, "Breakfast"))).containsExactly(bread.getName(), tea.getName(), butter.getName());
        assertThat(group(DAY, "Snacks")).isEmpty();

        LocalDate next = DAY.plusDays(1);
        List<DiaryEntry> copies = diaryService.copy(List.of(a, b), next, null);
        assertThat(copies).hasSize(2);
        assertThat(names(group(next, null))).containsExactly(bread.getName(), butter.getName());
        assertThat(copies.getFirst().getTime()).isEqualTo("08:00");
        assertThat(diaryService.findLoggedDays(DAY, next.plusDays(5))).containsExactly(DAY, next);

        diaryService.remove(List.of(copies.getFirst()));
        assertThat(names(diaryService.findDay(next))).containsExactly(butter.getName());
    }

    @Test
    void aRecipeBreaksDownIntoItsIngredientsInProportion() throws Exception {
        login();
        Food cabbage = food("cabbage", 25);
        Food oil = food("oil", 880);
        Food recipe = new Food();
        recipe.setName(uniqueName("fried cabbage"));
        recipe.setKind(FoodKind.RECIPE);
        recipe.setCookedWeight(400.0);
        recipe.setPortions(List.of(new Portion("half", "half", null, 2.0)));
        RecipeIngredient first = new RecipeIngredient();
        first.setFood(cabbage);
        first.setAmount(380.0);
        RecipeIngredient second = new RecipeIngredient();
        second.setFood(oil);
        second.setAmount(20.0);
        recipe = foodEditService.saveRecipe(recipe, List.of(first, second)).food();

        Food tea = food("tea", 1);
        DiaryEntry before = diaryService.add(DAY.plusDays(3), tea, 200, null, "Lunch", null);
        DiaryEntry eaten = diaryService.add(DAY.plusDays(3), recipe, 1, "half", "Lunch", "12:30");
        DiaryEntry after = diaryService.add(DAY.plusDays(3), tea, 100, null, "Lunch", null);
        double energy = diaryService.totals(DAY.plusDays(3), DAY.plusDays(3)).get(Nutrient.ENERGY);

        List<DiaryEntry> parts = diaryService.breakDown(eaten);
        assertThat(parts).hasSize(2);
        assertThat(parts.get(0).getGrams()).isCloseTo(190.0, within(1e-9));
        assertThat(parts.get(1).getGrams()).isCloseTo(10.0, within(1e-9));
        assertThat(parts.get(0).getTime()).isEqualTo("12:30");
        List<DiaryEntry> lunch = group(DAY.plusDays(3), "Lunch");
        assertThat(lunch).extracting(DiaryEntry::getId)
                .containsExactly(before.getId(), parts.get(0).getId(), parts.get(1).getId(), after.getId());
        assertThat(diaryService.totals(DAY.plusDays(3), DAY.plusDays(3)).get(Nutrient.ENERGY))
                .isCloseTo(energy, within(1e-6));
    }

    @Test
    void aCompletedDayCantBeChangedByTheUser() throws Exception {
        login();
        Food bread = food("bread", 250);
        LocalDate day = DAY.plusDays(10);
        DiaryEntry entry = diaryService.add(day, bread, 1, "slice", null, null);
        diaryDayService.setCompleted(day, true);
        assertThat(diaryService.isCompleted(day)).isTrue();
        assertThatThrownBy(() -> diaryService.add(day, bread, 1, "slice", null, null))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
        assertThatThrownBy(() -> diaryService.remove(List.of(entry)))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
        assertThatThrownBy(() -> diaryService.change(entry, 2, "slice", null))
                .isInstanceOf(DiaryEntryService.DayCompletedException.class);
        // copying from it is not a change of it
        assertThat(diaryService.copy(List.of(entry), day.plusDays(1), null)).hasSize(1);

        diaryDayService.setCompleted(day, false);
        assertThat(diaryService.change(entry, 2, "slice", "07:15").getGrams()).isEqualTo(60.0);
    }

    @Test
    void aDaysBiometricsAreItsCalendarDays() throws Exception {
        login();
        LocalDate day = DAY.plusDays(20);
        ZoneId zone = ZoneId.systemDefault();
        biometricService.record("sleep", 7.5, "h", Date.from(day.atStartOfDay(zone).toInstant()));
        biometricService.record("weight", 70.2, "kg", Date.from(day.atTime(23, 59).atZone(zone).toInstant()));
        biometricService.record("weight", 70.0, "kg", Date.from(day.plusDays(1).atStartOfDay(zone).toInstant()));
        assertThat(biometricService.findDay(day)).extracting(b -> b.getMetric()).containsExactly("sleep", "weight");
    }
}
