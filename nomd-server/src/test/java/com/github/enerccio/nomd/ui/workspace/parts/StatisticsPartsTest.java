package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import java.time.LocalTime;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.service.ReviewService;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.stats.LineChart;
import com.github.enerccio.nomd.ui.components.stats.StatRange;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The dashboard and the statistics: built for a user with and without data, the graphs' configuration. */
class StatisticsPartsTest extends PlatformUITestBase {

    @Autowired
    private SettingService settingService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private DiaryDayService diaryDayService;

    private static List<Span> empties(Component root) {
        List<Span> found = new ArrayList<>();
        walk(root).forEach(c -> {
            if (c instanceof Span span && span.hasClassName(NomdCssStyles.STAT_EMPTY)) {
                found.add(span);
            }
        });
        return found;
    }

    private static Stream<Component> walk(Component root) {
        return Stream.concat(Stream.of(root), root.getChildren().flatMap(StatisticsPartsTest::walk));
    }

    @Autowired
    private NutrientTargetService targetService;

    @Test
    void theNutrientsTabShowsTheGapsWithTheFoodsAndWhereANutrientCameFrom() throws Exception {
        login();
        targetService.setTarget(Nutrient.MAGNESIUM, 400.0, null, null);
        Food seeds = new Food();
        seeds.setName(uniqueName("pumpkin seeds"));
        seeds = foodService.save(seeds);
        foodService.setNutrients(seeds, Map.of(Nutrient.MAGNESIUM, 500.0), null);
        for (int back = 1; back <= 3; back++) {
            diaryService.log(LocalDate.now().minusDays(back), seeds, 20, null, null);
            diaryDayService.setCompleted(LocalDate.now().minusDays(back), true);
        }
        StatisticsPart part = new StatisticsPart(null);
        UI.getCurrent().add(part.create());
        part.onTabSwitched();
        part.getTabs().setSelectedTab(part.getNutrientsTab());

        NutrientGapsPanel panel = part.getNutrients();
        assertThat(panel.isVisible()).isTrue();
        assertThat(part.getGraphs().isVisible()).isFalse();
        List<String> texts = walk(panel.getGaps()).filter(c -> c instanceof Span).map(c -> ((Span) c).getText()).toList();
        String name = seeds.getName();
        assertThat(texts).anyMatch(text -> text.contains(name) && text.contains("20 g")
                && text.contains("100 mg"));
        // the first gap's nutrient is picked for the sources
        assertThat(panel.getNutrient().getValue()).isEqualTo(Nutrient.MAGNESIUM);
        assertThat(panel.getSources().getGenericDataView().getItems().toList()).singleElement()
                .satisfies(source -> assertThat(source.share()).isEqualTo(1.0));
    }

    @Test
    void withoutDataTheGraphsSayThereIsNothingAndWithFoodTheEnergyGraphShows() throws Exception {
        login();
        // the test logs on the calendar's day: also after midnight it is the user's
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDayStart(LocalTime.MIDNIGHT);
        settingService.save(setting);
        StatisticsPart part = new StatisticsPart(null);
        UI.getCurrent().add(part.create());
        Component layout = part.getGraphs();
        part.onTabSwitched();
        assertThat(empties(layout)).hasSize(4).allMatch(Component::isVisible);
        assertThat(part.getPlotted().getValue()).extracting(StatisticsPart.Plot::key)
                .containsExactlyInAnyOrder("energy-eaten", "metric:weight");

        Food food = new Food();
        food.setName(uniqueName("rice"));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 130.0, Nutrient.CARBS, 28.0), null);
        diaryService.log(LocalDate.now(), food, 150, null, null);
        part.onTabSwitched();
        // the energy graph and the general one (energy eaten) have data, the weight and its trend have none
        assertThat(empties(layout)).extracting(Component::isVisible).containsExactly(true, false, true, false);

        part.getRanges().getFirst().select(StatRange.CUSTOM, LocalDate.now().minusDays(20), LocalDate.now().minusDays(10));
        assertThat(empties(layout).get(1).isVisible()).isTrue();
    }

    @Test
    void theWeightTrendShowsTheTrendTheChangeAndTheEnergySpent() throws Exception {
        login();
        Food food = new Food();
        food.setName(uniqueName("porridge"));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0), null);
        LocalDate today = LocalDate.now();
        // 60 days losing 0.1 kg a day, 2,000 kcal eaten on each finished day
        for (int i = 0; i < 60; i++) {
            LocalDate day = today.minusDays(59 - i);
            biometricService.record(Biometric.WEIGHT, 80 - 0.1 * i, "kg",
                    Date.from(day.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant()));
            diaryService.log(day, food, 2000, null, null);
            diaryDayService.setCompleted(day, true);
        }
        StatisticsPart part = new StatisticsPart(null);
        UI.getCurrent().add(part.create());
        part.onTabSwitched();
        WeightTrendCard card = part.getTrendCard();
        List<String> values = walk(card.getSummary()).filter(c -> c instanceof Span span
                && span.hasClassName(NomdCssStyles.TREND_TILE_VALUE)).map(c -> ((Span) c).getText()).toList();
        assertThat(values).hasSize(4);
        // the trend lags behind at first: a little under 0.7 kg a week
        assertThat(values.get(1)).matches("-0\\.(69|70) kg");
        // 0.7 kg a week less at 2,000 kcal a day: about 2,770 kcal spent
        assertThat(values.get(2)).matches("2,7\\d\\d kcal");
        assertThat(card.getWeeks().getListDataView().getItemCount()).isGreaterThanOrEqualTo(9);
        assertThat(empties(card)).singleElement().matches(empty -> !empty.isVisible());
    }

    @Test
    void theReviewsTabListsTheReviewsTheLatestShownInFull() throws Exception {
        login();
        StatisticsPart part = new StatisticsPart(null);
        UI.getCurrent().add(part.create());
        part.getTabs().setSelectedIndex(2);
        ReviewsPanel reviews = part.getReviews();
        assertThat(reviews.isVisible()).isTrue();
        assertThat(part.getGraphs().isVisible()).isFalse();
        assertThat(reviews.getPeriod().getValue()).isEqualTo(ReviewPeriod.WEEK);
        assertThat(reviews.getFrom().getValue().getDayOfWeek()).isEqualTo(java.time.DayOfWeek.MONDAY);
        assertThat(reviews.getTo().getValue()).isEqualTo(reviews.getFrom().getValue().plusDays(6));
        assertThat(empties(reviews)).singleElement().matches(Component::isVisible);
        assertThat(reviews.getShown().isVisible()).isFalse();

        reviewService.store(ReviewPeriod.WEEK, LocalDate.of(2026, 7, 6), LocalDate.of(2026, 7, 12), null, "Older.", "m");
        reviewService.store(ReviewPeriod.MONTH, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31), "fiber?",
                "The **latest**.", "m");
        part.refresh();
        assertThat(reviews.getList().getChildren()).hasSize(2);
        assertThat(reviews.getShown().isVisible()).isTrue();
        assertThat(walk(reviews.getShown()).filter(c -> c instanceof com.vaadin.flow.component.markdown.Markdown)
                .map(c -> ((com.vaadin.flow.component.markdown.Markdown) c).getContent())).containsExactly("The **latest**.");
    }

    @Test
    void theDashboardShowsTodayAndTheStreaks() throws Exception {
        login();
        DashboardPart part = new DashboardPart(null);
        Component layout = part.create();
        UI.getCurrent().add(layout);
        assertThat(part.getWeightRange().getRange()).isEqualTo(StatRange.ALL);
        assertThat(empties(layout)).singleElement().matches(Component::isVisible);
    }

    @Test
    void aStackedGraphFillsEachSeriesOnTheOneBelowAndGapsAreNulls() {
        LocalDate day = LocalDate.of(2026, 7, 1);
        String json = new LineChart(day, day.plusDays(2), Locale.ENGLISH).stacked()
                .add("Protein", "kcal", "#199e70", Map.of(day, 400.0))
                .add("Carbs", "kcal", "#3987e5", Map.of(day, 940.54, day.plusDays(2), 10.0))
                .toJson();
        assertThat(json).contains("\"data\":[400.0,null,null]").contains("\"data\":[940.5,null,10.0]")
                .contains("\"fill\":\"origin\"").contains("\"fill\":\"-1\"").contains("\"stacked\":true")
                .contains("Jul 1, 2026");
        String twoUnits = new LineChart(day, day, Locale.ENGLISH).add("Weight", "kg", "#000", Map.of(), true)
                .add("Energy eaten", "kcal", "#111", Map.of()).toJson();
        assertThat(twoUnits).contains("\"yAxisID\":\"y1\"").contains("\"text\":\"kcal\"")
                // only the measurement bridges its gaps
                .containsOnlyOnce("\"spanGaps\":true");
    }
}
