package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.permissions.PermissionType;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.planner.DishOrigin;
import com.github.enerccio.nomd.domain.planner.DishState;
import com.github.enerccio.nomd.domain.planner.PlannedDish;
import com.github.enerccio.nomd.domain.service.CookingPlannerService;
import com.github.enerccio.nomd.domain.service.CookingPlannerService.State;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DishService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.domain.service.WebSearchService;
import com.github.enerccio.nomd.domain.web.PageConfig;
import com.github.enerccio.nomd.domain.web.PageSourceType;
import com.github.enerccio.nomd.domain.web.SearchSource;
import com.github.enerccio.nomd.domain.web.SearchSourceType;
import com.github.enerccio.nomd.domain.web.WebSearchConfig;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** The cooking planner: what its tools allow, its conversations, and a dish confirmed once, all of it or nothing. */
class CookingPlannerTest extends NomdTestBase {

    @Autowired
    private CookingPlannerService plannerService;
    @Autowired
    private DishService dishService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;
    @Autowired
    private StockService stockService;
    @Autowired
    private StockLinkService linkService;
    @Autowired
    private RecipePlanService planService;
    @Autowired
    private ShoppingListService shoppingService;
    @Autowired
    private WebSearchService webSearchService;
    @Autowired
    private SettingService settingService;

    @Autowired
    private DiaryAssistantService assistantService;

    private HttpServer server;
    private String base;

    /** The web: a search that finds one recipe, and its page. */
    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        serve("/search", "application/json", "{\"results\": [{\"title\": \"Salisbury steak\", \"url\": \"" + base
                + "/steak\", \"content\": \"Beef patties in onion gravy\"}]}");
        serve("/steak", "text/html", "<html><body><h1>Salisbury steak</h1><p>Serves 4. 500 g minced beef, 200 g onion.</p>"
                + "<p>Fry the patties, simmer them in the gravy.</p></body></html>");
        server.start();
    }

    private void serve(String path, String type, String text) {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        server.createContext(path, exchange -> {
            exchange.getResponseHeaders().add("Content-Type", type);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void withWeb() throws Exception {
        loginAdmin();
        webSearchService.save(new WebSearchConfig(List.of(new SearchSource("sx", "Local", SearchSourceType.SEARXNG, true, false,
                base, null, List.of(), null)), null, 0, 0, null, false, null, false, 3, 3), new PageConfig(PageSourceType.DIRECT,
                null, false, null, 0, 0, true), Map.of());
        User user = login();
        setPermission(user, PermissionType.WEB_SEARCH, true);
    }

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    private Food food(String name, double kcal) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal, Nutrient.PROTEIN, 10.0), null);
        return food;
    }

    private Lot home(Food food, double grams) throws Exception {
        return stockService.add(NewLot.of(food, StockUnit.GRAMS, grams, null));
    }

    private static String number(Lot lot) {
        return "#" + lot.item().getId();
    }

    private State done(State state) throws Exception {
        long until = System.currentTimeMillis() + 20_000;
        State now = plannerService.chat(state.id());
        while (now.working() && System.currentTimeMillis() < until) {
            Thread.sleep(20);
            now = plannerService.chat(state.id());
        }
        assertThat(now.working()).isFalse();
        return now;
    }

    /** What the last tool call was answered. */
    private String answered(int request) {
        return llm.getCompletionRequests().get(request).getMessages("tool").getLast();
    }

    private static String dish(String name, Food beef, Food onion, String more) {
        return """
                {"name": "%s", "servings": 4, "steps": "1. Fry.\\n2. Simmer.", "ingredients": [
                  {"food": "%s", "amount": 500}, {"food": "%s", "amount": 200}]%s}"""
                .formatted(name, beef.getId(), onion.getId(), more);
    }

    /** A dish the model wrote because the user asked for it, on its card. */
    private State proposed(String name, Food beef, Food onion, String more) throws Exception {
        if (assistantService.model(AssistantTask.PLANNER) == null) {
            createAI();
        }
        llm.enqueue(MockLLMResponse.toolCall("propose_dish", dish(name, beef, onion, ", \"writtenBy\": \"model\"" + more)),
                MockLLMResponse.text("Here it is."));
        State state = done(plannerService.say(null, "Write me a recipe"));
        assertThat(state.chat().getDishes()).as(answered(1)).hasSize(1);
        return state;
    }

    private PlannedDish first(State state) throws Exception {
        return plannerService.chat(state.id()).chat().getDishes().getFirst();
    }

    @Test
    void aRecipeOfTheWebKeepsThePageItWasReadFromAndOneNotReadIsRefused() throws Exception {
        withWeb();
        createAI();
        Food beef = food("beef", 200);
        Food onion = food("onion", 40);
        home(beef, 300);
        String name = uniqueName("Salisbury steak");
        String page = base + "/steak";
        llm.enqueue(MockLLMResponse.toolCall("web_search", "{\"question\": \"Salisbury steak recipes\"}"),
                MockLLMResponse.toolCall("search", "{\"query\": \"salisbury steak recipe\"}"),
                MockLLMResponse.text("Salisbury steak: " + page),
                // an address nobody gave, then the one of the search
                MockLLMResponse.toolCall("ask_user", """
                        {"questions": [{"question": "Which one?", "choices": [{"text": "Mine", "url": "https://example.org/x"}]}]}"""),
                MockLLMResponse.toolCall("ask_user", """
                        {"questions": [{"question": "Which one?", "choices": [
                          {"text": "Classic", "detail": "onion gravy", "url": "%s"}]}]}""".formatted(page)),
                MockLLMResponse.text("Pick one."));
        State state = done(plannerService.say(null, "I want to make Salisbury steaks"));
        assertThat(answered(4)).contains("the web search did not give the address");
        assertThat(state.chat().getQuestions()).singleElement().satisfies(question ->
                assertThat(question.choices()).singleElement().satisfies(choice -> {
                    assertThat(choice.url()).isEqualTo(page);
                    assertThat(choice.detail()).isEqualTo("onion gravy");
                }));

        llm.reset();
        llm.enqueue(MockLLMResponse.toolCall("propose_dish", dish(name, beef, onion, ", \"source\": \"" + page + "\"")),
                MockLLMResponse.toolCall("read_web_page", "{\"url\": \"" + page + "\", \"question\": \"the recipe\"}"),
                MockLLMResponse.toolCall("read_page", "{\"url\": \"" + page + "\"}"),
                MockLLMResponse.text("Serves 4: 500 g minced beef, 200 g onion."),
                MockLLMResponse.toolCall("propose_dish", dish(name, beef, onion, ", \"source\": \"" + page + "\"")),
                MockLLMResponse.text("On the card."));
        state = done(plannerService.say(state.id(), "Classic (" + page + ")"));
        assertThat(answered(1)).contains("was not read in this conversation");
        // the page's words are what the model of the web read
        assertThat(answered(3)).contains("500 g minced beef");
        assertThat(answered(5)).contains("not saved yet").contains("At home: " + beef.getName() + " 300 g")
                .contains("To buy: " + beef.getName() + " 200 g, " + onion.getName() + " 200 g");
        assertThat(state.chat().getQuestions()).isEmpty();
        assertThat(state.chat().getTitle()).isEqualTo(name);
        PlannedDish dish = first(state);
        assertThat(dish.origin()).isEqualTo(DishOrigin.WEB);
        assertThat(foodService.search(name, 5)).isEmpty();

        PlannedDish confirmed = plannerService.confirm(state.id(), 1, true, true);
        Food recipe = foodService.findVisible(confirmed.saved());
        assertThat(recipe.getSourceUrl()).isEqualTo(page);
        assertThat(recipe.getNotes()).startsWith("1. Fry.\n2. Simmer.");
        assertThat(foodService.getNutrients(recipe).get(Nutrient.ENERGY)).isEqualTo(1080.0 / 7, within(0.1));
    }

    @Test
    void confirmingSavesTheRecipePlansItAndFillsTheListOnce() throws Exception {
        login();
        Food beef = food("beef", 200);
        Food onion = food("onion", 40);
        home(beef, 1000);
        LocalDate day = today().plusDays(2);
        State state = proposed("Patties", beef, onion, ", \"portions\": 2, \"day\": \"" + day + "\"");
        assertThat(planService.open()).isEmpty();
        DishService.Card card = dishService.card(first(state));
        assertThat(card.day()).isEqualTo(day);
        assertThat(card.portion().get(Nutrient.ENERGY)).isEqualTo(270, within(0.01));
        assertThat(card.recipe()).isNull();

        PlannedDish confirmed = plannerService.confirm(state.id(), 1, true, true);
        PlannedDish again = plannerService.confirm(state.id(), 1, true, true);
        assertThat(again).isEqualTo(confirmed);
        assertThat(confirmed.state()).isEqualTo(DishState.CONFIRMED);
        assertThat(planService.open()).singleElement().satisfies(plan ->
                assertThat(plan.getUuid()).isEqualTo(confirmed.planned()));
        assertThat(shoppingService.rows()).anySatisfy(row -> assertThat(row.item().getName()).isEqualTo(onion.getName()))
                .noneSatisfy(row -> assertThat(row.item().getName()).isEqualTo(beef.getName()));
        Food recipe = foodService.findVisible(confirmed.saved());
        assertThat(recipe.getPortions()).singleElement().satisfies(portion ->
                assertThat(portion.servings()).isEqualTo(4));
        // the model wrote it: the recipe says so
        assertThat(recipe.getNotes().lines().count()).isEqualTo(4);
        // a confirmed dish is not changed or dropped any more
        assertThatThrownBy(() -> plannerService.drop(state.id(), 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> plannerService.change(state.id(), 1, 1.0, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        // what was confirmed stays when the conversation goes
        plannerService.remove(state.id());
        assertThat(planService.open()).hasSize(1);
        assertThat(foodService.findVisible(confirmed.saved())).isNotNull();
    }

    @Test
    void partsOfTheConfirmationAreLeftOut() throws Exception {
        login();
        Food beef = food("beef", 200);
        Food onion = food("onion", 40);
        State saved = proposed("Only saved", beef, onion, "");
        PlannedDish dish = plannerService.confirm(saved.id(), 1, false, true);
        assertThat(dish.saved()).isNotNull();
        assertThat(dish.planned()).isNull();
        assertThat(planService.open()).isEmpty();
        assertThat(shoppingService.rows()).isEmpty();
        llm.reset();
        State planned = proposed("Without shopping", beef, onion, "");
        assertThat(plannerService.confirm(planned.id(), 1, true, false).planned()).isNotNull();
        assertThat(shoppingService.rows()).isEmpty();
    }

    @Test
    void aConfirmationThatFailsLeavesNothingBehind() throws Exception {
        login();
        Food beef = food("beef", 200);
        Food onion = food("onion", 40);
        String name = uniqueName("Half done");
        State state = proposed(name, beef, onion, "");
        Object target = AopTestUtils.getUltimateTargetObject(dishService);
        // the plan is refused after the recipe was saved
        ReflectionTestUtils.setField(target, "planService", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{RecipePlanService.class}, (_, method, arguments) -> {
                    if (method.getName().equals("plan")) {
                        assertThat(foodService.findAllForUser()).extracting(Food::getName).contains(name);
                        throw new IllegalStateException("No plan today");
                    }
                    return method.invoke(planService, arguments);
                }));
        try {
            assertThatThrownBy(() -> plannerService.confirm(state.id(), 1, true, true)).hasMessageContaining("No plan today");
        } finally {
            ReflectionTestUtils.setField(target, "planService", planService);
        }
        // the search offers similar foods when it finds none: only the name itself counts
        assertThat(foodService.search(name, 0)).extracting(Food::getName).doesNotContain(name);
        assertThat(foodService.findAllForUser()).extracting(Food::getName).doesNotContain(name).contains(beef.getName());
        assertThat(planService.open()).isEmpty();
        assertThat(first(state).state()).isEqualTo(DishState.PROPOSED);
        plannerService.confirm(state.id(), 1, true, true);
        assertThat(planService.open()).hasSize(1);
    }

    @Test
    void anIngredientNoFoodFitsIsSaidToHaveNoValuesAndIsMadeOnlyWhenConfirmed() throws Exception {
        login();
        Food beef = food("beef", 200);
        createAI();
        String chile = uniqueName("guajillo chile");
        llm.enqueue(MockLLMResponse.toolCall("propose_dish", """
                        {"name": "Birria", "servings": 2, "steps": "1. Cook.", "writtenBy": "user", "ingredients": [
                          {"food": "%s", "amount": 400}, {"name": "%s", "amount": 20, "insteadOf": "ancho", "effect": "milder"}]}"""
                        .formatted(beef.getId(), chile)), MockLLMResponse.text("There."));
        State state = done(plannerService.say(null, "My mother's birria"));
        assertThat(answered(1)).contains("Without nutrient values").contains(chile);
        assertThat(foodService.search(chile, 5)).isEmpty();
        assertThat(dishService.card(first(state)).unknown()).singleElement()
                .satisfies(food -> assertThat(food.getName()).isEqualTo(chile));
        PlannedDish confirmed = plannerService.confirm(state.id(), 1, true, true);
        assertThat(foodService.search(chile, 5)).singleElement().satisfies(food -> {
            assertThat(food.getKind()).isEqualTo(FoodKind.FOOD);
            assertThat(foodService.getNutrients(food)).isEmpty();
        });
        assertThat(foodService.findVisible(confirmed.saved()).getNotes()).contains(chile).contains("ancho").contains("milder");
    }

    @Test
    void anIngredientsNameIsOnlyItsNameAndSaltMissesNoCalories() throws Exception {
        login();
        Food beef = food("beef", 200);
        Food salt = foodService.save(named("salt"));
        foodService.setNutrients(salt, Map.of(Nutrient.SODIUM, 38_700.0, Nutrient.ASH, 99.0), null);
        createAI();
        String panko = uniqueName("panko");
        llm.enqueue(MockLLMResponse.toolCall("propose_dish", """
                        {"name": "Patties", "servings": 2, "steps": "1. Fry.", "writtenBy": "user", "ingredients": [
                          {"food": "%s", "amount": 400}, {"food": "%s", "amount": 4}, {"name": "%s|panko strúhanka", "amount": 20}]}"""
                        .formatted(beef.getId(), salt.getId(), panko)), MockLLMResponse.text("There."));
        State state = done(plannerService.say(null, "Patties"));
        assertThat(dishService.card(first(state)).unknown()).singleElement()
                .satisfies(food -> assertThat(food.getName()).isEqualTo(panko));
    }

    private Food named(String name) {
        Food food = new Food();
        food.setName(uniqueName(name));
        return food;
    }

    @Test
    void theUsersOwnRecipeIsOnlyPlannedAndAChangedOneIsACopy() throws Exception {
        login();
        Food beef = food("beef", 200);
        Food onion = food("onion", 40);
        Food own = new Food();
        own.setName(uniqueName("own stew"));
        own.setKind(FoodKind.RECIPE);
        own.setNotes("Grandmother's way");
        own.setPortions(List.of(new Portion("p", "1 portion", null, 5.0)));
        RecipeIngredient row = new RecipeIngredient();
        row.setFood(beef);
        row.setAmount(500.0);
        own = foodEditService.saveRecipe(own, List.of(row)).food();
        createAI();
        llm.enqueue(MockLLMResponse.toolCall("propose_dish", "{\"recipe\": \"" + own.getId() + "\"}"),
                MockLLMResponse.toolCall("propose_dish", """
                        {"name": "Onion stew", "recipe": "%s", "ingredients": [{"food": "%s", "amount": 300},
                          {"food": "%s", "amount": 100}]}""".formatted(own.getId(), beef.getId(), onion.getId())),
                MockLLMResponse.text("Two."));
        State state = done(plannerService.say(null, "My stew"));
        assertThat(state.chat().getDishes()).as(answered(2)).hasSize(2);
        assertThat(first(state).servings()).isEqualTo(5);
        assertThatThrownBy(() -> plannerService.confirm(state.id(), 1, false, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(plannerService.confirm(state.id(), 1, true, false).saved()).isEqualTo(own.getUuid());
        Food copy = foodService.findVisible(plannerService.confirm(state.id(), 2, false, false).saved());
        assertThat(copy.getUuid()).isNotEqualTo(own.getUuid());
        assertThat(copy.getCopiedFrom()).isEqualTo(own.getUuid());
        assertThat(copy.getNotes()).isEqualTo("Grandmother's way");
        assertThat(foodService.getIngredients(own)).hasSize(1);
    }

    @Test
    void foodAtHomeStandsForAnIngredientOnceTheUserConfirmsIt() throws Exception {
        login();
        Food beef = food("beef", 200);
        Food onion = food("onion", 40);
        Food shallot = food("shallot", 70);
        Lot lot = home(shallot, 500);
        Lot meat = home(beef, 100);
        State state = proposed("Stand-in", beef, onion, ", \"atHome\": [{\"ingredient\": \"" + onion.getId()
                + "\", \"item\": \"" + number(lot) + "\"}, {\"ingredient\": \"" + beef.getId() + "\", \"item\": \""
                + number(meat) + "\"}]");
        assertThat(answered(1)).contains(", " + onion.getName() + " 200 g\nTo buy");
        // the ingredient itself needs nothing to stand for it
        assertThat(first(state).standIns()).hasSize(1);
        assertThat(linkService.standIns()).isEmpty();
        // refused by the user: it has to be bought again
        plannerService.change(state.id(), 1, null, null, Set.of());
        assertThat(dishService.card(first(state)).stock()).allSatisfy(one ->
                assertThat(one.lacking()).isPositive());
        plannerService.change(state.id(), 1, null, null, Set.of(lot.item().getUuid()));
        plannerService.confirm(state.id(), 1, true, true);
        assertThat(linkService.standIns()).isNotEmpty();
        assertThat(shoppingService.rows()).noneSatisfy(row -> assertThat(row.item().getName()).isEqualTo(onion.getName()));
    }

    @Test
    void theFoodAnotherPlanNeedsIsNotCounted() throws Exception {
        login();
        Food beef = food("beef", 200);
        Food onion = food("onion", 40);
        home(beef, 500);
        State state = proposed("First", beef, onion, "");
        plannerService.confirm(state.id(), 1, true, false);
        llm.reset();
        State second = proposed("Second", beef, onion, "");
        assertThat(answered(1)).contains("At home: nothing of it");
        assertThat(second.chat().getDishes()).hasSize(1);
    }

    @Test
    void theIngredientsAreFoundInOneCallWithTheFoodAtHome() throws Exception {
        login();
        Food cream = food("sour cream", 200);
        home(cream, 180);
        stockService.add(new NewLot(null, "Pickled habanero jar", null, null, 1.0, null, null, null, null, null, null,
                null, null, null, null, null, null, null));
        createAI();
        llm.enqueue(MockLLMResponse.toolCall("find_ingredients", """
                        {"names": ["%s|kyslá smotana", "habanero", "qqxyz nothing"]}""".formatted(cream.getName())),
                MockLLMResponse.text("Found."));
        done(plannerService.say(null, "What do I have?"));
        assertThat(answered(1)).contains("[food " + cream.getId() + "]").contains("AT HOME #").contains("180 g")
                .contains("Pickled habanero jar").contains("No food matches");
    }

    @Test
    void theAnswerToAMessageThatFailedIsAskedAgainAndEachRequestBeginsAsTheOneBefore() throws Exception {
        login();
        createAI();
        // no answer at all: it fails
        State state = done(plannerService.say(null, "Something with beans"));
        assertThat(state.isUnanswered()).isTrue();
        assertThat(state.chat().getError()).isNotBlank();
        llm.reset();
        llm.enqueue(MockLLMResponse.text("Chili?"));
        state = done(plannerService.say(state.id(), null));
        assertThat(state.isUnanswered()).isFalse();
        assertThat(state.chat().getError()).isNull();
        assertThat(state.chat().getMessages()).hasSize(2);
        MockLLMRequest before = llm.getCompletionRequests().getFirst();
        llm.reset();
        llm.enqueue(MockLLMResponse.text("Good."));
        state = done(plannerService.say(state.id(), "Yes"));
        assertThat(state.chat().getMessages()).hasSize(4);
        MockLLMRequest after = llm.getCompletionRequests().getFirst();
        assertThat(after.getMessages("system")).isEqualTo(before.getMessages("system"));
        assertThat(after.getMessages("user").getFirst()).isEqualTo(before.getMessages("user").getFirst());
        // nothing waits for an answer: nothing is asked
        int asked = llm.getCompletionRequests().size();
        assertThat(plannerService.say(state.id(), null).working()).isFalse();
        assertThat(llm.getCompletionRequests()).hasSize(asked);
    }

    @Test
    void anAnswerIsStoppedAndTheConversationGoesOn() throws Exception {
        login();
        createAI();
        CountDownLatch gate = new CountDownLatch(1);
        llm.enqueue(MockLLMResponse.text("Too late.").waitFor(gate));
        State state = plannerService.say(null, "Pancakes");
        assertThat(state.working()).isTrue();
        assertThatThrownBy(() -> plannerService.say(state.id(), "Something else"))
                .isInstanceOf(IllegalArgumentException.class);
        // the phone sends the same message again: it is the same one
        assertThat(plannerService.say(state.id(), "Pancakes").chat().getMessages()).hasSize(1);
        assertThat(plannerService.stop(state.id()).isUnanswered()).isTrue();
        gate.countDown();
        Thread.sleep(300);
        assertThat(plannerService.chat(state.id()).chat().getMessages()).hasSize(1);
        llm.reset();
        llm.enqueue(MockLLMResponse.text("Potato ones?"));
        State after = done(plannerService.say(state.id(), "With potatoes"));
        assertThat(after.chat().getMessages()).hasSize(2);
        assertThat(after.chat().getMessages().getFirst().text()).contains("Pancakes").contains("With potatoes");
    }

    @Test
    void conversationsAreTheUsersOwnAndTheOldestGoes() throws Exception {
        login();
        createAI();
        String mine = UUID.randomUUID().toString();
        llm.enqueue(MockLLMResponse.text("Hello."));
        done(plannerService.say(mine, "Mine"));
        assertThat(plannerService.chats()).singleElement().satisfies(one -> assertThat(one.id()).isEqualTo(mine));
        login();
        assertThat(plannerService.chats()).isEmpty();
        assertThatThrownBy(() -> plannerService.chat(mine)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> plannerService.confirm(mine, 1, true, true)).isInstanceOf(IllegalArgumentException.class);
        createAI();
        for (int i = 0; i < CookingPlannerService.MAX_CHATS + 1; i++) {
            llm.reset();
            llm.enqueue(MockLLMResponse.text("Hello."));
            done(plannerService.say(null, "Dish " + i));
        }
        assertThat(plannerService.chats()).hasSize(CookingPlannerService.MAX_CHATS)
                .noneSatisfy(one -> assertThat(one.chat().getTitle()).isEqualTo("Dish 0"));
    }

    @Test
    void withoutTheWebTheModelHasNoWebToolsAndIsToldSo() throws Exception {
        login();
        AI ai = createAI();
        assertThat(ai).isNotNull();
        llm.enqueue(MockLLMResponse.text("What do you have at home?"));
        done(plannerService.say(null, "Tacos"));
        assertThat(llm.getCompletionRequests().getFirst().getBody().toString()).doesNotContain("\"name\":\"web_search\"")
                .contains("propose_dish").contains("cookable_recipes");
    }
}
