package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryInfoPanel;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryTable;
import com.github.enerccio.nomd.ui.workspace.parts.settings.TargetsSection;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The Supplements tab saving a stack, the diary's Supplements group (a stack planned and not taken, then taken), and
 * the nutrient targets with the warning of an upper limit passed.
 */
class SupplementsUITest extends PlatformUITestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 5, 4);

    @Autowired
    private FoodService foodService;

    @Autowired
    private SupplementStackService stackService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private NutrientTargetService targetService;

    @Autowired
    private SettingService settingService;

    private Food zinc() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("zinc"));
        food.setKind(FoodKind.SUPPLEMENT);
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ZINC, 25.0), null);
        return food;
    }

    private static Stream<Component> walk(Component root) {
        return Stream.concat(Stream.of(root), root.getChildren().flatMap(SupplementsUITest::walk));
    }

    @Test
    void theTabSavesAStackAndListsIt() throws Exception {
        login();
        Food zinc = zinc();
        SupplementsPart part = new SupplementsPart(null);
        UI.getCurrent().add(part.create());
        assertThat(part.stacksForTest()).isEmpty();

        part.editForTest(new SupplementStack());
        part.saveForTest("Morning", "08:30", Set.of(DayOfWeek.MONDAY), true, List.of(zinc), 2);

        assertThat(part.stacksForTest()).singleElement().satisfies(stack -> {
            assertThat(stack.getName()).isEqualTo("Morning");
            assertThat(stack.getTime()).isEqualTo("08:30");
            assertThat(stack.getDays()).containsExactly(DayOfWeek.MONDAY);
            assertThat(stack.isAutoLog()).isTrue();
            assertThat(stackService.items(stack)).singleElement()
                    .satisfies(item -> assertThat(item.amount()).isEqualTo(2.0));
        });
    }

    @Test
    void theDiaryShowsAPlannedStackNotTakenThenTakenWithItsItems() throws Exception {
        login();
        Food zinc = zinc();
        SupplementStack stack = new SupplementStack();
        stack.setName("Evening");
        stack = stackService.saveStack(stack, List.of(new SupplementStackService.Item(zinc, 2, null)));
        DiaryTable table = new DiaryTable().create();
        UI.getCurrent().add(table);

        table.show(DAY, false, List.of(), false, diaryService.findDay(DAY), List.of(), List.of(),
                stackService.plannedOn(DAY));
        DiaryTable.Row supplements = table.getRoots().getLast();
        assertThat(supplements.getKind()).isEqualTo(DiaryTable.Kind.SUPPLEMENTS);
        assertThat(supplements.getChildren()).singleElement().satisfies(row -> {
            assertThat(row.getKind()).isEqualTo(DiaryTable.Kind.STACK);
            assertThat(row.getChildren()).isEmpty();
            assertThat(row.getAmountText()).isNotEmpty();
        });

        stackService.take(stack, DAY);
        table.show(DAY, false, List.of(), false, diaryService.findDay(DAY), List.of(), List.of(),
                stackService.plannedOn(DAY));
        supplements = table.getRoots().getLast();
        // the stack's entries stand under it, not under Other
        assertThat(table.getRoots().get(table.getRoots().size() - 2).getChildren()).isEmpty();
        assertThat(supplements.getChildren().getFirst().getChildren()).hasSize(1);
        assertThat(supplements.getValues().get(Nutrient.ZINC)).isCloseTo(50, within(0.001));
    }

    @Test
    void theDiaryShowsAGroupOfFoodsAsOneRowWithItsFoodsUnderIt() throws Exception {
        login();
        Food zinc = zinc();
        DiaryEntry a = diaryService.log(DAY, zinc, 1, null, null);
        DiaryEntry b = diaryService.log(DAY, zinc, 2, null, null);
        DiaryEntry c = diaryService.log(DAY, zinc, 3, null, null);
        diaryService.bundle(List.of(a, c), "Salad");
        DiaryTable table = new DiaryTable().create();
        UI.getCurrent().add(table);

        table.show(DAY, false, List.of(), false, diaryService.findDay(DAY), List.of(), List.of(), List.of());
        DiaryTable.Row other = table.getRoots().getLast();
        assertThat(other.getChildren()).extracting(DiaryTable.Row::getKind)
                .containsExactly(DiaryTable.Kind.BUNDLE, DiaryTable.Kind.ENTRY);
        DiaryTable.Row salad = other.getChildren().getFirst();
        assertThat(salad.getName()).isEqualTo("Salad");
        assertThat(salad.getBundle()).isEqualTo(a.getBundle() == null ? diaryService.findForUser(a.getUuid()).getBundle()
                : a.getBundle());
        assertThat(salad.getChildren()).extracting(row -> row.getEntry().getAmount()).containsExactly(1.0, 3.0);
        assertThat(salad.getValues().get(Nutrient.ZINC)).isCloseTo(100, within(0.001));
        assertThat(other.getValues().get(Nutrient.ZINC)).isCloseTo(150, within(0.001));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aGroupsCheckboxTicksWhatIsInIt() throws Exception {
        login();
        Food zinc = zinc();
        DiaryEntry a = diaryService.log(DAY.plusDays(1), zinc, 1, null, null);
        diaryService.log(DAY.plusDays(1), zinc, 2, null, null);
        DiaryEntry c = diaryService.log(DAY.plusDays(1), zinc, 3, null, null);
        diaryService.bundle(List.of(a, c), "Salad");
        DiaryTable table = new DiaryTable().create();
        UI.getCurrent().add(table);
        table.show(DAY.plusDays(1), false, List.of(), false, diaryService.findDay(DAY.plusDays(1)), List.of(), List.of(),
                List.of());
        java.lang.reflect.Field field = DiaryTable.class.getDeclaredField("grid");
        field.setAccessible(true);
        com.vaadin.flow.component.treegrid.TreeGrid<DiaryTable.Row> grid =
                (com.vaadin.flow.component.treegrid.TreeGrid<DiaryTable.Row>) field.get(table);
        com.vaadin.flow.component.grid.GridMultiSelectionModel<DiaryTable.Row> model =
                (com.vaadin.flow.component.grid.GridMultiSelectionModel<DiaryTable.Row>) grid.getSelectionModel();
        DiaryTable.Row other = table.getRoots().getLast();
        DiaryTable.Row salad = other.getChildren().getFirst();

        // the meal's checkbox: the meal, its group of foods and every food
        model.selectFromClient(other);
        assertThat(table.selected()).hasSize(5);
        // one food unticked: the groups it is in too
        model.deselectFromClient(salad.getChildren().getFirst());
        assertThat(table.selected()).containsExactly(salad.getChildren().getLast(), other.getChildren().getLast());
        // the meal's checkbox again, then off: nothing
        model.selectFromClient(other);
        model.deselectFromClient(other);
        assertThat(table.selected()).isEmpty();
        // a group of foods' checkbox: it and its foods
        model.selectFromClient(salad);
        assertThat(table.selected()).containsExactly(salad, salad.getChildren().getFirst(), salad.getChildren().getLast());
    }

    @Test
    void targetsAreSavedAndAnUpperLimitPassedIsWarnedAbout() throws Exception {
        login();
        TargetsSection section = new TargetsSection();
        UI.getCurrent().add(section.create());
        section.load();
        assertThat(section.shownForTest()).doesNotContain(Nutrient.ENERGY).contains(Nutrient.ZINC);

        section.setForTest(Nutrient.ZINC, 11.0, null, 40.0);
        section.apply();
        assertThat(targetService.findTarget(Nutrient.ZINC).getUpperLimit()).isEqualTo(40.0);
        section.onlySetForTest(true);
        assertThat(section.shownForTest()).containsExactly(Nutrient.ZINC);

        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        DiaryInfoPanel panel = new DiaryInfoPanel().create();
        UI.getCurrent().add(panel);
        panel.show(new DiaryInfoPanel.DayInfo(0, null, false, Map.of(Nutrient.ZINC, 30.0), List.of(), List.of(), 1,
                false, setting, null, 0, null, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_UPPER_WARNING))).isEmpty();
        panel.show(new DiaryInfoPanel.DayInfo(0, null, false, Map.of(Nutrient.ZINC, 50.0), List.of(), List.of(), 1,
                false, setting, null, 0, null, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_UPPER_WARNING))).hasSize(1);

        // cleared targets are removed
        section.setForTest(Nutrient.ZINC, null, null, null);
        section.apply();
        assertThat(targetService.findTarget(Nutrient.ZINC)).isNull();
    }

    @Test
    void theWaterBarCountsTheWaterOfFoodAndDrinksBehindTheLoggedWater() throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        var water = new com.github.enerccio.nomd.domain.service.DiaryDayService.Water(500,
                new com.github.enerccio.nomd.domain.model.WaterTargets.Goal(2000,
                        com.github.enerccio.nomd.domain.model.WaterTargets.Source.MANUAL), 250);
        DiaryInfoPanel panel = new DiaryInfoPanel().create();
        UI.getCurrent().add(panel);

        // nothing but logged water: one plain fill
        panel.show(new DiaryInfoPanel.DayInfo(0, null, false, Map.of(), List.of(), List.of(), 0, false, setting, water, 0, null, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled
                && styled.hasClassName(NomdCssStyles.DIARY_BAR_FILL_LOGGED))).isEmpty();

        // 1800 g of water in a drink: the bar holds 2300 ml, the logged 500 ml of it in front, said in words
        panel.show(new DiaryInfoPanel.DayInfo(0, null, false, Map.of(Nutrient.WATER, 1800.0), List.of(), List.of(), 1,
                false, setting, water, 0, null, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled
                && styled.hasClassName(NomdCssStyles.DIARY_BAR_FILL_FOOD))).hasSize(1);
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled
                && styled.hasClassName(NomdCssStyles.DIARY_BAR_FILL_LOGGED)).findFirst().orElseThrow()
                .getElement().getStyle().get("width")).isEqualTo("21.7%");
        assertThat(walk(panel).filter(c -> c instanceof com.vaadin.flow.component.HasText text
                && text.getText().contains("2,300") || c instanceof com.vaadin.flow.component.HasText other
                && other.getText().contains("2 300") || c instanceof com.vaadin.flow.component.HasText third
                && third.getText().contains("2300"))).isNotEmpty();

        // 200 ml more by difference from foods without a water value: hatched behind the known water, said in words
        panel.show(new DiaryInfoPanel.DayInfo(0, null, false, Map.of(Nutrient.WATER, 1300.0), List.of(), List.of(), 1,
                false, setting, water, 200, null, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled
                && styled.hasClassName(NomdCssStyles.DIARY_BAR_FILL_ESTIMATED))).hasSize(1);
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled
                && styled.hasClassName(NomdCssStyles.DIARY_BAR_FILL_KNOWN)).findFirst().orElseThrow()
                .getElement().getStyle().get("width")).isEqualTo("90.0%");
        assertThat(walk(panel).filter(c -> c instanceof com.vaadin.flow.component.HasText text
                && text.getText().contains("200 ml"))).isNotEmpty();
    }

    @Test
    void theDeficitIsShownWhenTheExerciseDoesNotAddToTheBudget() throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        DiaryInfoPanel panel = new DiaryInfoPanel().create();
        UI.getCurrent().add(panel);

        // BMR 2000 and 300 kcal of exercise as extra burn, 1500 eaten: about 800 kcal less than spent
        panel.show(new DiaryInfoPanel.DayInfo(300, 1500.0, false, Map.of(Nutrient.ENERGY, 1500.0), List.of(), List.of(),
                1, false, setting, null, 0, 2000.0, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_TILE_NET)))
                .singleElement().satisfies(tile -> assertThat(tile.getElement().getText() + text(tile))
                        .contains("800").contains("Deficit"));

        // eaten more than spent: a surplus
        panel.show(new DiaryInfoPanel.DayInfo(0, 1500.0, false, Map.of(Nutrient.ENERGY, 2600.0), List.of(), List.of(),
                1, false, setting, null, 0, 2000.0, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_TILE_NET)))
                .singleElement().satisfies(tile -> assertThat(text(tile)).contains("600").contains("Surplus"));

        // a sedentary TDEE of 2000: the logged exercise is extra on top of it, about 800 kcal again
        setting.setComputeTdee(true);
        setting.setActivityLevel(ActivityLevel.SEDENTARY);
        panel.show(new DiaryInfoPanel.DayInfo(300, 1500.0, false, Map.of(Nutrient.ENERGY, 1500.0), List.of(), List.of(),
                1, false, setting, null, 0, 2000.0, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_TILE_NET)))
                .singleElement().satisfies(tile -> assertThat(text(tile)).contains("800"));

        // a moderately active TDEE counts the exercise already: about 500 kcal
        setting.setActivityLevel(ActivityLevel.MODERATELY_ACTIVE);
        panel.show(new DiaryInfoPanel.DayInfo(300, 1500.0, false, Map.of(Nutrient.ENERGY, 1500.0), List.of(), List.of(),
                1, false, setting, null, 0, 2000.0, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_TILE_NET)))
                .singleElement().satisfies(tile -> assertThat(text(tile)).contains("500").doesNotContain("800"));

        // the exercise adds to the budget: Left says it, no deficit
        panel.show(new DiaryInfoPanel.DayInfo(300, 1500.0, true, Map.of(Nutrient.ENERGY, 1500.0), List.of(), List.of(),
                1, false, setting, null, 0, 2000.0, null, null, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_TILE_NET)))
                .isEmpty();
    }

    @Test
    void caloriesSavedOnTheDayBeforeRaiseTheBudgetAndAreNamedInTheSummary() throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        LocalDate day = LocalDate.of(2026, 9, 10);
        DiaryInfoPanel.DayInfo info = new DiaryInfoPanel.DayInfo(0, 2000.0, false, Map.of(Nutrient.ENERGY, 1000.0),
                List.of(), List.of(), 1, false, setting, null, 0, null, day, null,
                new DiaryDayService.Saving(0, 300, null, null));
        assertThat(info.budget()).isEqualTo(2300);
        DiaryInfoPanel panel = new DiaryInfoPanel().create();
        panel.show(info);
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_SAVING_NOTE)))
                .singleElement().satisfies(note -> assertThat(note.getElement().getText()).contains("300 kcal saved on"));
    }

    @Test
    void aCheatMealLowersTheBudgetOfTheDaysAfterItAndIsNamedInTheSummary() throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        DiaryInfoPanel panel = new DiaryInfoPanel().create();
        UI.getCurrent().add(panel);
        java.time.LocalDate day = java.time.LocalDate.of(2026, 9, 10);
        DiaryDayService.Cheat cheat = DiaryDayService.Cheat.of(day, 700, Map.of());

        // a day after the cheat meal: 100 kcal off its budget of 2000
        panel.show(new DiaryInfoPanel.DayInfo(0, 2000.0, false, Map.of(Nutrient.ENERGY, 1000.0), List.of(), List.of(),
                1, false, setting, null, 0, null, day.plusDays(2), cheat, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_CHEAT_NOTE)))
                .singleElement().satisfies(note -> assertThat(note.getElement().getText()).contains("100"));
        assertThat(text(panel)).contains("1,900").doesNotContain("2,000");

        // the cheat meal's own day keeps its budget and says what it takes off
        panel.show(new DiaryInfoPanel.DayInfo(0, 2000.0, false, Map.of(Nutrient.ENERGY, 2700.0), List.of(), List.of(),
                1, false, setting, null, 0, null, day, cheat, null));
        assertThat(walk(panel).filter(c -> c instanceof HasStyle styled && styled.hasClassName(NomdCssStyles.DIARY_CHEAT_NOTE)))
                .singleElement().satisfies(note -> assertThat(note.getElement().getText()).contains("700").contains("100"));
        assertThat(text(panel)).contains("2,000");
    }

    private static String text(Component component) {
        StringBuilder text = new StringBuilder();
        walk(component).forEach(c -> {
            if (c instanceof com.vaadin.flow.component.html.Span span) {
                text.append(span.getText()).append(' ');
            }
        });
        return text.toString();
    }
}
