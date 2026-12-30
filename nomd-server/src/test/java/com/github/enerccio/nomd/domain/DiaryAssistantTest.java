package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Sex;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The diary's language model: the day in the system prompt, the tools it looks into foods with, the evaluation. */
class DiaryAssistantTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private com.github.enerccio.llm.commons.domain.service.AIService aiService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private NutrientTargetService targetService;

    private Food food(String name, double energy, double protein) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, energy, Nutrient.PROTEIN, protein), null);
        return food;
    }

    private Food recipe(String name, Food ingredient, double grams) throws Exception {
        Food recipe = new Food();
        recipe.setName(uniqueName(name));
        recipe.setKind(FoodKind.RECIPE);
        RecipeIngredient part = new RecipeIngredient();
        part.setFood(ingredient);
        part.setAmount(grams);
        return foodEditService.saveRecipe(recipe, List.of(part)).food();
    }

    private static String id(Food food) {
        return "{\"id\": \"" + food.getId() + "\"}";
    }

    @Test
    void theEvaluationGoesDownARecipeToItsIngredientAndIsKeptAsTheDaysNote() throws Exception {
        login();
        AI ai = createAI();
        Food cabbage = food("cabbage", 25, 1.3);
        Food pancakes = recipe("cabbage pancakes", cabbage, 400);
        diaryService.log(DAY, pancakes, 200, null, "Dinner");
        llm.enqueue(MockLLMResponse.toolCall("food", id(pancakes)),
                MockLLMResponse.toolCall("food", id(cabbage)),
                MockLLMResponse.toolCall("search_foods", "{\"query\": \"" + cabbage.getName() + "\"}")
                        .andToolCall("selected_items", "{}"),
                MockLLMResponse.text("A **light** day."));

        List<String> called = new ArrayList<>();
        String answer = assistantService.evaluate(ai, DAY, List.of(), (name, arguments) -> called.add(name), () -> false);

        assertThat(answer).isEqualTo("A **light** day.");
        assertThat(called).containsExactly("food", "food", "search_foods", "selected_items");
        List<MockLLMRequest> requests = llm.getCompletionRequests();
        assertThat(requests).hasSize(4);
        String system = requests.getFirst().getMessages("system").getFirst();
        assertThat(system).contains(pancakes.getName() + " [food " + pancakes.getId() + "]")
                .contains("Tuesday 2026-07-14").contains("**Dinner** (50 kcal").doesNotContain("{{")
                .containsPattern("today is \\d{4}-\\d{2}-\\d{2}, the time now \\d{2}:\\d{2};");
        assertThat(requests.getFirst().getMessages("user").getFirst()).startsWith("Evaluate my day 2026-07-14.");
        // the recipe shows its ingredient with its id, the model looks into it in the next round
        String recipeAnswer = requests.get(1).getLastMessage().content();
        assertThat(recipeAnswer).contains("Ingredients").contains(cabbage.getName() + " [food " + cabbage.getId() + "]")
                .contains("400 g").contains("Energy: 25 kcal");
        assertThat(requests.get(2).getLastMessage().content()).contains("Energy: 25 kcal").doesNotContain("Ingredients");
        assertThat(requests.get(3).getPromptText()).contains("Nothing is selected");
        assertThat(diaryDayService.findDay(DAY).getAiNote()).isEqualTo("A **light** day.");
        assertThat(diaryDayService.findDay(DAY).getAiNoteAt()).isNotNull();
    }

    @Test
    void theEvaluationAnswersWhatTheUserSaysOfTheDay() throws Exception {
        login();
        AI ai = createAI();
        diaryService.log(DAY, food("rice", 130, 2.7), 100, null, "Lunch");
        llm.reply("Too little protein.");
        assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false);
        assertThat(llm.lastCompletionRequest().getMessages("user").getFirst()).doesNotContain("my_message");

        // a finished day takes it too
        diaryDayService.setCompleted(DAY, true);
        diaryDayService.setOpinion(DAY, "  I had a fever and could not eat. ");
        assertThat(diaryDayService.findDay(DAY).getOpinion()).isEqualTo("I had a fever and could not eat.");
        llm.reply("Get well.");
        assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false);
        assertThat(llm.lastCompletionRequest().getMessages("user").getFirst()).startsWith("Evaluate my day")
                .contains("<previous_evaluation>\nToo little protein.")
                .contains("<my_message>\nI had a fever and could not eat.\n</my_message>");
        assertThat(diaryDayService.findDay(DAY).getOpinion()).isNotNull();

        diaryDayService.setOpinion(DAY, " ");
        assertThat(diaryDayService.findDay(DAY).getOpinion()).isNull();
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException().isThrownBy(() -> diaryDayService.setOpinion(DAY,
                "x".repeat(com.github.enerccio.nomd.domain.service.DiaryDayService.MAX_OPINION + 1)));
    }

    @Test
    void theModelMayCallToolsMoreThanTheTenRoundsOfThePlatform() throws Exception {
        login();
        AI ai = createAI();
        for (int i = 0; i < 30; i++) {
            llm.enqueue(MockLLMResponse.toolCall("selected_items", "{}"));
        }
        llm.enqueue(MockLLMResponse.text("Done."));
        DiaryAssistantService.Selected bread = new DiaryAssistantService.Selected("entry", "rye bread", "12",
                "2 × slice (80 g)", "Breakfast", Map.of(Nutrient.ENERGY, 200.0));

        assertThat(assistantService.evaluate(ai, DAY, List.of(bread), (n, a) -> { }, () -> false)).isEqualTo("Done.");
        assertThat(llm.getCompletionRequests()).hasSize(31);
        assertThat(llm.lastCompletionRequest().getLastMessage().content())
                .contains("entry: rye bread [food 12], 2 × slice (80 g) (in Breakfast): 200 kcal");
    }

    @Test
    void whenTheRoundsRunOutTheModelHasToAnswer() throws Exception {
        login();
        AI ai = createAI();
        // a model that would never stop calling: the last round offers no tools, so it answers
        AtomicInteger rounds = new AtomicInteger();
        llm.respondWith(request -> rounds.incrementAndGet() <= DiaryAssistantService.MAX_TOOL_ROUNDS
                ? MockLLMResponse.toolCall("selected_items", "{}") : MockLLMResponse.text("Out of rounds."));

        assertThat(assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false))
                .isEqualTo("Out of rounds.");
        assertThat(llm.getCompletionRequests()).hasSize(DiaryAssistantService.MAX_TOOL_ROUNDS + 1);
    }

    @Test
    void energysTargetIsTheBudgetInForceNotAnOldStoredOne() throws Exception {
        login();
        AI ai = createAI();
        // an energy target left from a manual limit, then the limit made automatic: 40 years, 180 cm, 80 kg,
        // Mifflin-St Jeor 1730 kcal less the default 500
        targetService.setTarget(Nutrient.ENERGY, null, 1500.0, null);
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setSex(Sex.MALE);
        setting.setAge(40, LocalDate.now());
        setting.setHeight(180.0);
        setting.setComputeTdee(false);
        setting.setAutomaticCalories(true);
        setting.setCalorieChange(500.0);
        setting.setDiarySystemPrompt("Budget {{budget}}.\n{{nutrients}}");
        settingService.save(setting);
        energyProfileService.enterWeight(80, null);
        diaryService.log(DAY, food("rice", 130, 2.7), 100, null, "Lunch");
        llm.reply("Fine.");

        assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false);
        String system = llm.lastCompletionRequest().getMessages("system").getFirst();
        assertThat(system).contains("Budget 1230 kcal.").contains("Energy: 130 kcal (target: max 1230 kcal)")
                .doesNotContain("1500");
    }

    @Test
    void theModelIsToldTheMacronutrientsTargetsTheDiaryShows() throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        energyProfileService.save(setting, 2000.0);
        diaryService.log(DAY, food("rice", 130, 2.7), 100, null, "Lunch");
        // from the budget: 20 % protein, 50 % carbohydrates and 30 % fat, 5 points either way
        assertThat(assistantService.data(DAY, List.of()).getNutrients())
                .contains("(target: 100 g for the day's budget, low below 75 g, high above 125 g)")
                .contains("(target: 250 g for the day's budget, low below 225 g, high above 275 g)")
                .contains("(target: 28 g for the day's budget, low below 28 g)");
        // set by hand: no target from the budget
        setting = settingService.getOrCreate(UserSetting.class);
        setting.setMacrosAutomatic(false);
        settingService.save(setting);
        assertThat(assistantService.data(DAY, List.of()).getNutrients()).doesNotContain("for the day's budget");
    }

    @Test
    void theModelIsToldOfCaloriesSavedForTheNextDay() throws Exception {
        login();
        AI ai = createAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        energyProfileService.save(setting, 2000.0);
        LocalDate yesterday = setting.dayOf(java.time.LocalDateTime.now()).minusDays(1);
        LocalDate today = yesterday.plusDays(1);
        diaryService.log(yesterday, food("rice", 1600, 2.7), 100, null, "Lunch");
        diaryDayService.setCompleted(yesterday, true);
        diaryDayService.setSavedEnergy(yesterday, 400);
        llm.reply("Fine.");
        llm.reply("Fine.");

        assistantService.evaluate(ai, today, List.of(), (n, a) -> { }, () -> false);
        assertThat(llm.lastCompletionRequest().getMessages("system").getFirst())
                .contains("of a budget of 2400 kcal (raised: 400 kcal of it were saved by the user on " + yesterday);
        assistantService.evaluate(ai, yesterday, List.of(), (n, a) -> { }, () -> false);
        assertThat(llm.lastCompletionRequest().getMessages("system").getFirst())
                .contains("of a budget of 2000 kcal (the user saved 400 kcal of what this day left and moved them to "
                        + "the budget of " + today);
    }

    @Test
    void theModelIsToldOfAHoliday() throws Exception {
        login();
        AI ai = createAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setBmrFormula(com.github.enerccio.nomd.domain.collections.BmrFormula.CUSTOM);
        setting.setCustomBmr(1500.0);
        setting.setActivityLevel(com.github.enerccio.nomd.domain.collections.ActivityLevel.SEDENTARY);
        energyProfileService.save(setting, 1300.0);
        diaryDayService.setHoliday(DAY, true);
        llm.reply("Fine.");
        assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false);
        assertThat(llm.lastCompletionRequest().getMessages("system").getFirst())
                .contains("of a budget of 1800 kcal (holiday: the user raised this day's limit by 500 kcal");
    }

    @Test
    void theModelIsToldHowTheDailyEnergyAndExerciseAreSetUp() throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setSex(Sex.MALE);
        setting.setAge(40, LocalDate.now());
        setting.setHeight(180.0);
        setting.setAutomaticCalories(true);
        setting.setCalorieChange(500.0);
        setting.setTargetWeight(70.0);
        setting.setComputeTdee(true);
        setting.setActivityLevel(ActivityLevel.MODERATELY_ACTIVE);
        settingService.save(setting);
        energyProfileService.enterWeight(80, null);

        assertThat(assistantService.data(DAY, List.of()).getEnergySetup())
                .contains("TDEE (BMR × 1.55, activity level moderately active)")
                .contains("automatic: 500 kcal a day below")
                .contains("already counted in the TDEE");

        setting.setComputeTdee(false);
        setting.setExerciseNotBudgeted(false);
        settingService.save(setting);
        assertThat(assistantService.data(DAY, List.of()).getEnergySetup())
                .contains("the BMR alone").contains("adds to the day's budget");

        setting.setExerciseNotBudgeted(true);
        settingService.save(setting);
        assertThat(assistantService.data(DAY, List.of()).getEnergySetup()).contains("extra burn");
    }

    @Test
    void theUsersOwnPromptsReplaceTheBuiltInOnes() throws Exception {
        login();
        AI ai = createAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDiarySystemPrompt("Diary of {{username}} on {{dayOfWeek}}; eaten {{eaten}}.");
        setting.setDiaryEvaluationPrompt("Rate {{day}} from 1 to 10.");
        settingService.save(setting);
        llm.reply("7");

        assertThat(assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false)).isEqualTo("7");
        MockLLMRequest request = llm.lastCompletionRequest();
        assertThat(request.getMessages("system").getFirst()).endsWith("on Tuesday; eaten 0 kcal.");
        assertThat(request.getMessages("user")).containsExactly("Rate 2026-07-14 from 1 to 10.");
    }

    @Test
    void theChatSendsTheLastMessagesStartingWithAQuestionAndKeepsNothing() throws Exception {
        login();
        AI ai = createAI();
        List<LLMChatMessage> conversation = new ArrayList<>();
        conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, "Welcome."));
        for (int i = 0; i < 15; i++) {
            conversation.add(LLMChatMessage.of(LLMRole.USER, "question " + i));
            conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, "answer " + i));
        }
        conversation.add(LLMChatMessage.of(LLMRole.USER, "And now?"));
        llm.reply("Now this.");

        assertThat(assistantService.chat(ai, DAY, List.of(), conversation, (n, a) -> { }, () -> false).text())
                .isEqualTo("Now this.");
        MockLLMRequest request = llm.lastCompletionRequest();
        assertThat(request.getMessages().getFirst().role()).isEqualTo("system");
        // the last 20 messages, from a question on
        assertThat(request.getMessages("user")).hasSize(10).startsWith("question 6").endsWith("And now?");
        assertThat(request.getMessages("assistant")).hasSize(9).doesNotContain("Welcome.");
        assertThat(diaryDayService.findDay(DAY)).satisfiesAnyOf(
                day -> assertThat(day).isNull(), day -> assertThat(day.getAiNote()).isNull());
        assertThat(DiaryAssistantService.describeCall("days", "{\"from\": \"2026-07-01\", \"to\": \"2026-07-07\"}"))
                .isEqualTo("days 2026-07-01 2026-07-07");
    }

    @Test
    void anUnknownFoodIsSaidSoAndACancelledEvaluationKeepsNothing() throws Exception {
        login();
        AI ai = createAI();
        llm.enqueue(MockLLMResponse.toolCall("food", "{\"id\": \"999999999\"}"), MockLLMResponse.text("No such food."));
        assertThat(assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false)).isEqualTo("No such food.");
        assertThat(llm.lastCompletionRequest().getLastMessage().content()).contains("There is no food 999999999");

        LocalDate other = DAY.plusDays(1);
        assertThatThrownBy(() -> assistantService.evaluate(ai, other, List.of(), (n, a) -> { }, () -> true))
                .isInstanceOf(CancellationException.class);
        assertThat(diaryDayService.findDay(other)).satisfiesAnyOf(
                day -> assertThat(day).isNull(), day -> assertThat(day.getAiNote()).isNull());
    }

    @Test
    void theOnlyModelIsUsedWhenNoDefaultIsChosen() throws Exception {
        login();
        assertThat(assistantService.model(AssistantTask.CHAT)).isNull();
        AI ai = createAI();
        assertThat(assistantService.model(AssistantTask.CHAT).getId()).isEqualTo(ai.getId());
    }

    @Test
    void aTaskAsksItsOwnModelElseTheDefaultOne() throws Exception {
        login();
        AI usual = createAI();
        AI recipes = createAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDefaultModel(usual.getId());
        setting.setTaskModel(AssistantTask.RECIPE, recipes.getId());
        setting.setTaskModel(AssistantTask.CHAT, recipes.getId());
        setting.setTaskModel(AssistantTask.CHAT, null);
        settingService.save(setting);

        assertThat(assistantService.model(AssistantTask.RECIPE).getId()).isEqualTo(recipes.getId());
        assertThat(assistantService.model(AssistantTask.CHAT).getId()).isEqualTo(usual.getId());

        aiService.delete(recipes, false);
        assertThat(assistantService.model(AssistantTask.RECIPE).getId()).as("its model is gone").isEqualTo(usual.getId());
    }

    @Test
    void otherDaysWeeksMeasurementsAndTheTopFoodsCanBeLookedUp() throws Exception {
        login();
        AI ai = createAI();
        Food cheese = food("cheese", 400, 25);
        Food apple = food("apple", 50, 0.3);
        LocalDate monday = DAY.minusDays(1);
        diaryService.log(monday, cheese, 100, null, "Lunch");
        diaryService.log(monday, apple, 200, null, "Snacks");
        diaryService.log(DAY, cheese, 50, null, "Lunch");
        biometricService.record(Biometric.WEIGHT, 81.5, "kg",
                Date.from(monday.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant()));
        biometricService.record(Biometric.WEIGHT, 81.0, "kg",
                Date.from(DAY.atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant()));
        llm.enqueue(MockLLMResponse.toolCall("day", "{\"date\": \"" + monday + "\"}")
                        .andToolCall("week", "{\"date\": \"2026-07-16\"}")
                        .andToolCall("days", "{\"from\": \"" + DAY + "\", \"to\": \"" + monday + "\"}")
                        .andToolCall("biometrics", "{\"metric\": \"weight\", \"from\": \"2026-07-01\", "
                                + "\"to\": \"2026-07-31\"}")
                        .andToolCall("top_foods", "{\"nutrient\": \"protein\", \"from\": \"2026-07-13\", "
                                + "\"to\": \"2026-07-19\"}"),
                MockLLMResponse.text("Steady."));

        assertThat(assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false)).isEqualTo("Steady.");
        List<String> results = llm.lastCompletionRequest().getMessages("tool");
        assertThat(results).hasSize(5);
        assertThat(results.get(0)).startsWith("# Monday 2026-07-13").contains("Weight: 81.5 kg")
                .contains("Eaten: 500 kcal").contains(cheese.getName() + " [food " + cheese.getId() + "]");
        assertThat(results.get(1)).startsWith("# 2026-07-13 to 2026-07-19")
                .contains("- Mon 2026-07-13: 500 kcal; protein 25.6 g").contains("weight 81.5 kg")
                .contains("- Tue 2026-07-14: 200 kcal; protein 12.5 g").contains("- Sun 2026-07-19: nothing logged")
                .contains("Average of the 2 days logged").contains("350 kcal");
        assertThat(results.get(2)).startsWith("Error:").contains("before the first");
        assertThat(results.get(3)).contains("- 2026-07-13 07:00: 81.5 kg").contains("- 2026-07-14 07:00: 81 kg")
                .contains("change -0.5 kg");
        assertThat(results.get(4)).contains("38.1 g in all")
                .contains("- " + cheese.getName() + " [food " + cheese.getId() + "]: 37.5 g (98 %)")
                .contains(apple.getName() + " [food " + apple.getId() + "]: 0.6 g (2 %)");
    }

    @Test
    void theDiaryIsSearchedByTheModel() throws Exception {
        login();
        AI ai = createAI();
        Food cheese = food("cheese", 400, 25);
        Food apple = food("apple", 50, 0.3);
        LocalDate monday = DAY.minusDays(1);
        diaryService.log(monday, cheese, 100, null, "Lunch");
        diaryService.log(monday, apple, 200, null, "Snacks");
        diaryService.log(DAY, cheese, 20, null, "Breakfast");
        llm.enqueue(MockLLMResponse.toolCall("search_diary", "{\"query\": \"" + cheese.getName() + "\", \"from\": \""
                                + monday + "\", \"forward\": true, \"nutrient\": \"protein\", \"min\": 10}")
                        .andToolCall("search_diary", "{\"from\": \"" + monday + "\", \"to\": \"" + DAY
                                + "\", \"meal\": \"snacks\"}"),
                MockLLMResponse.text("Found."));

        assertThat(assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false)).isEqualTo("Found.");
        List<String> results = llm.lastCompletionRequest().getMessages("tool");
        // the cheese of Monday has 25 g of protein, of Tuesday 5 g
        assertThat(results.get(0)).contains("- 2026-07-13 MON, Lunch: " + cheese.getName() + " [food " + cheese.getId()
                + "], 100 g, 400 kcal, P 25 g").doesNotContain("2026-07-14");
        assertThat(results.get(1)).contains("Snacks: " + apple.getName()).doesNotContain(cheese.getName());
    }

    @Test
    void theDaySaysWhatIsEatenAndWhatIsPlannedApart() throws Exception {
        login();
        AI ai = createAI();
        Food cheese = food("cheese", 400, 25);
        Food apple = food("apple", 50, 0.3);
        LocalDate monday = DAY.minusDays(1);
        diaryService.log(monday, cheese, 100, null, "Lunch");
        diaryService.add(monday, apple, 200, null, "Snacks", null, null, true);
        llm.enqueue(MockLLMResponse.toolCall("day", "{\"date\": \"" + monday + "\"}"), MockLLMResponse.text("Fine."));

        assertThat(assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false)).isEqualTo("Fine.");
        String day = llm.lastCompletionRequest().getMessages("tool").getFirst();
        assertThat(day).contains("Eaten: 400 kcal; planned on top of it, not eaten yet: 100 kcal (500 kcal with the plan)")
                .contains("[planned] " + apple.getName()).contains("never add them to a total again")
                .contains("(The amounts include the planned food.)");
    }

    @Test
    void theModelSeesTheMealsSkippedAndPlannedToBe() throws Exception {
        login();
        AI ai = createAI();
        Food cheese = food("cheese", 400, 25);
        LocalDate today = LocalDate.now();
        LocalDate gone = today.minusDays(3);
        LocalDate ahead = today.plusDays(3);
        diaryService.log(gone, cheese, 100, null, "Lunch");
        diaryDayService.skipMeal(gone, "Breakfast", false);
        diaryDayService.skipMeal(ahead, "Dinner", true);
        llm.enqueue(MockLLMResponse.toolCall("day", "{\"date\": \"" + ahead + "\"}")
                        .andToolCall("days", "{\"from\": \"" + gone + "\", \"to\": \"" + ahead + "\"}"),
                MockLLMResponse.text("Fine."));

        assertThat(assistantService.evaluate(ai, gone, List.of(), (n, a) -> { }, () -> false)).isEqualTo("Fine.");
        assertThat(assistantService.data(gone, List.of()).getDayOverview())
                .contains("**Breakfast**: [skipped] the user skipped this meal").contains("**Dinner**: nothing logged");
        List<String> results = llm.lastCompletionRequest().getMessages("tool");
        assertThat(results.get(0)).contains("**Dinner**: [plan to skip]").contains("**Lunch**: nothing logged");
        assertThat(results.get(1)).containsPattern(gone + ": 400 kcal[^\n]*; skipped: Breakfast")
                .contains(ahead + ": nothing logged; plans to skip: Dinner");
    }

    @Test
    void theChatReadsTheEvaluationsOfTheDays() throws Exception {
        login();
        AI ai = createAI();
        diaryDayService.setAiNote(DAY, "A light day, little protein.");
        diaryDayService.setNote(DAY.minusDays(1), "Ate out.");
        List<LLMChatMessage> conversation = new ArrayList<>();
        conversation.add(LLMChatMessage.of(LLMRole.USER, "What did the evaluation say?"));
        llm.enqueue(MockLLMResponse.toolCall("evaluations", "{\"from\": \"" + DAY.minusDays(1) + "\", \"to\": \""
                + DAY + "\"}"), MockLLMResponse.text("Little protein."));

        assertThat(assistantService.chat(ai, DAY, List.of(), conversation, (n, a) -> { }, () -> false).text())
                .isEqualTo("Little protein.");
        String result = llm.lastCompletionRequest().getMessages("tool").getFirst();
        assertThat(result).contains("# Monday " + DAY.minusDays(1)).contains("The user's note: Ate out.")
                .contains(DAY + "").contains("A light day, little protein.");
    }

    @Test
    void theDayShowsTheUsersGroupsOfFoods() throws Exception {
        login();
        AI ai = createAI();
        Food cheese = food("cheese", 400, 25);
        Food apple = food("apple", 50, 0.3);
        DiaryEntry a = diaryService.log(DAY, cheese, 50, null, "Lunch");
        DiaryEntry b = diaryService.log(DAY, apple, 100, null, "Lunch");
        diaryService.bundle(List.of(a, b), "Plate");
        llm.reply("Fine.");

        assistantService.evaluate(ai, DAY, List.of(), (n, x) -> { }, () -> false);
        String system = llm.lastCompletionRequest().getMessages("system").getFirst();
        assertThat(system).contains("- Group \"Plate\" (eaten together as one dish; 250 kcal")
                .contains("  - " + cheese.getName()).contains("  - " + apple.getName())
                .contains("never add the group's values to them again");
    }
}
