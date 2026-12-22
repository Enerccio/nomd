package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.ReviewService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The review of a period: its prompts, its own tools (usual meals, earlier periods, reviews, evaluations), keeping it. */
class ReviewTest extends NomdTestBase {

    /** A Monday. */
    private static final LocalDate MONDAY = LocalDate.of(2026, 7, 13);

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private SettingService settingService;

    private Food food(String name, double energy, double protein) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, energy, Nutrient.PROTEIN, protein), null);
        return food;
    }

    private void weight(LocalDate day, double kg) throws Exception {
        biometricService.record(Biometric.WEIGHT, kg, "kg",
                Date.from(day.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant()));
    }

    @Test
    void theReviewLooksAtUsualMealsEarlierWeeksReviewsAndEvaluationsAndIsKept() throws Exception {
        login();
        AI ai = createAI();
        Food oats = food("oats", 380, 13);
        Food soup = food("lentil soup", 90, 6);
        // the week before: oats every breakfast
        LocalDate before = MONDAY.minusWeeks(1);
        for (int i = 0; i < 5; i++) {
            diaryService.log(before.plusDays(i), oats, 60, null, "Breakfast");
        }
        weight(before, 82.0);
        // the week reviewed: oats on three days, soup for lunch twice
        for (int i = 0; i < 3; i++) {
            diaryService.log(MONDAY.plusDays(i), oats, 80, null, "Breakfast");
        }
        diaryService.log(MONDAY, soup, 300, null, "Lunch");
        diaryService.log(MONDAY.plusDays(2), soup, 300, null, "Lunch");
        weight(MONDAY, 81.6);
        weight(MONDAY.plusDays(6), 81.2);
        diaryDayService.setAiNote(MONDAY.plusDays(1), "Low on **fiber**.");
        diaryDayService.setNote(MONDAY.plusDays(2), "Ate out.");
        diaryDayService.skipMeal(MONDAY, "Dinner", false);
        diaryDayService.skipMeal(MONDAY.plusDays(1), "Lunch", false);
        Review earlier = reviewService.store(ReviewPeriod.WEEK, before, before.plusDays(6), null,
                "Goal: more vegetables.", "Test model");

        llm.enqueue(MockLLMResponse.toolCall("usual_meals", "{\"from\": \"" + MONDAY + "\", \"to\": \""
                                + MONDAY.plusDays(6) + "\"}")
                        .andToolCall("periods", "{\"kind\": \"week\", \"until\": \"" + MONDAY + "\", \"count\": 2}")
                        .andToolCall("reviews", "{}")
                        .andToolCall("review", "{\"id\": \"" + earlier.getUuid() + "\"}")
                        .andToolCall("evaluations", "{\"from\": \"" + MONDAY + "\", \"to\": \""
                                + MONDAY.plusDays(6) + "\"}")
                        .andToolCall("periods", "{\"kind\": \"year\", \"until\": \"" + MONDAY + "\"}"),
                MockLLMResponse.text("A **better** week."));

        List<String> called = new ArrayList<>();
        Review review = assistantService.review(ai, ReviewPeriod.WEEK, MONDAY, MONDAY.plusDays(6), "Was it enough protein?",
                (name, arguments) -> called.add(name), () -> false);

        assertThat(review.getText()).isEqualTo("A **better** week.");
        assertThat(review.getPeriod()).isEqualTo(ReviewPeriod.WEEK);
        assertThat(review.getQuestion()).isEqualTo("Was it enough protein?");
        assertThat(review.getModel()).isEqualTo(ai.getName());
        assertThat(reviewService.latest(10)).extracting(Review::getUuid).startsWith(review.getUuid(), earlier.getUuid());
        assertThat(called).containsExactly("usual_meals", "periods", "reviews", "review", "evaluations", "periods");

        String system = llm.getCompletionRequests().getFirst().getMessages("system").getFirst();
        assertThat(system).contains("## The period: week 2026-07-13 to 2026-07-19")
                .contains("- Mon 2026-07-13: 574 kcal").contains("- Sun 2026-07-19: nothing logged")
                .contains("[review " + earlier.getUuid() + "] week 2026-07-06 to 2026-07-12").doesNotContain("{{");
        String user = llm.getCompletionRequests().getFirst().getMessages("user").getFirst();
        assertThat(user).startsWith("Review my week from 2026-07-13 to 2026-07-19.")
                .endsWith("I also ask: Was it enough protein?");

        List<String> results = llm.lastCompletionRequest().getMessages("tool");
        assertThat(results).hasSize(6);
        assertThat(results.get(0)).startsWith("# Usual meals, 2026-07-13 to 2026-07-19 (3 days logged)")
                .contains("## Breakfast: logged on 3 of 3 days, on average 304 kcal")
                .contains("- " + oats.getName() + " [food " + oats.getId() + "]: on 3 days, usually 80 g, 304 kcal a time")
                .contains("## Lunch: logged on 2 of 3 days, on average 270 kcal")
                .contains("; skipped on purpose on 1 day\n").contains("## Dinner: never logged; skipped on purpose on 1 day");
        assertThat(results.get(1)).startsWith("# 2 weeks, 2026-07-06 to 2026-07-19")
                .contains("- Week 2026-07-06 to 2026-07-12: 5 days logged, 0 finished; 228 kcal")
                .contains("weight 82 → 82 kg")
                .contains("- Week 2026-07-13 to 2026-07-19: 3 days logged").contains("weight 81.6 → 81.2 kg");
        assertThat(results.get(2)).contains("[review " + earlier.getUuid() + "]").contains("Goal: more vegetables.");
        assertThat(results.get(3)).contains("week 2026-07-06 to 2026-07-12").endsWith("Goal: more vegetables.");
        assertThat(results.get(4)).contains("# Tuesday 2026-07-14").contains("Low on **fiber**.")
                .contains("# Wednesday 2026-07-15").contains("The user's note: Ate out.")
                .doesNotContain("Monday");
        assertThat(results.get(5)).startsWith("Error:").contains("week or month");
    }

    @Test
    void aMonthIsTheCalendarMonthAndTheUsersOwnReviewPromptsWin() throws Exception {
        login();
        AI ai = createAI();
        assertThat(ReviewPeriod.MONTH.start(LocalDate.of(2026, 2, 17))).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(ReviewPeriod.MONTH.end(LocalDate.of(2026, 2, 17))).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(ReviewPeriod.WEEK.start(LocalDate.of(2026, 7, 19))).isEqualTo(MONDAY);
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setReviewSystemPrompt("Coach {{username}}. {{pastReviews}}");
        setting.setReviewPrompt("Rate my {{reviewPeriod}} {{reviewFrom}}..{{reviewTo}}. {{reviewQuestion}}");
        settingService.save(setting);
        llm.enqueue(MockLLMResponse.text("7 of 10."));

        Review review = assistantService.review(ai, ReviewPeriod.MONTH, LocalDate.of(2026, 6, 1),
                LocalDate.of(2026, 6, 30), null, (n, a) -> { }, () -> false);

        assertThat(review.getText()).isEqualTo("7 of 10.");
        assertThat(llm.lastCompletionRequest().getMessages("system").getFirst()).endsWith("None yet.");
        assertThat(llm.lastCompletionRequest().getMessages("user").getFirst())
                .isEqualTo("Rate my month 2026-06-01..2026-06-30.");
    }

    @Test
    void aTooLongOrCancelledReviewKeepsNothing() throws Exception {
        login();
        AI ai = createAI();
        assertThatThrownBy(() -> assistantService.review(ai, ReviewPeriod.DAYS, LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 6, 1), null, (n, a) -> { }, () -> false))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at most 92 days");
        assertThatThrownBy(() -> assistantService.review(ai, ReviewPeriod.DAYS, MONDAY, MONDAY.plusDays(2), null,
                (n, a) -> { }, () -> true)).isInstanceOf(CancellationException.class);
        assertThat(reviewService.latest(10)).isEmpty();
    }
}
