package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockProposalKind;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.collections.StockTakeReason;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService.ChatAnswer;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService.CookAnswer;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService.MealFood;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService.MealIdea;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService.MealsAnswer;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Have;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Part;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Query;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.RecipeMatch;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** What the model knows of the food at home: its tools, the suggestions, the recipes against the stock, its proposals. */
class StockAdvisorTest extends NomdTestBase {

    @Autowired
    private StockAdvisorService advisorService;
    @Autowired
    private StockService stockService;
    @Autowired
    private StockPlaceService placeService;
    @Autowired
    private StockLinkService linkService;
    @Autowired
    private BatchService batchService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;
    @Autowired
    private DiaryAssistantService assistantService;
    @Autowired
    private SettingService settingService;

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    private Food food(String name, double kcal, double protein) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setPortions(List.of(new Portion("package", "1 package (200 g)", 200.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal, Nutrient.PROTEIN, protein), null);
        return food;
    }

    private Food recipe(String name, Object... parts) throws Exception {
        Food recipe = new Food();
        recipe.setName(uniqueName(name));
        recipe.setKind(FoodKind.RECIPE);
        List<RecipeIngredient> ingredients = new ArrayList<>();
        for (int i = 0; i < parts.length; i += 2) {
            RecipeIngredient part = new RecipeIngredient();
            part.setFood((Food) parts[i]);
            part.setAmount(((Number) parts[i + 1]).doubleValue());
            ingredients.add(part);
        }
        return foodEditService.saveRecipe(recipe, ingredients).food();
    }

    private StockPlace place(StoragePlace kind) throws Exception {
        return placeService.places().stream().filter(p -> p.getKind() == kind).findFirst().orElseThrow();
    }

    private Lot packages(Food food, double count, LocalDate until, StockDateKind kind) throws Exception {
        return stockService.add(NewLot.of(food, StockUnit.PACKAGE, count, null).at(place(StoragePlace.FRIDGE))
                .until(until, kind));
    }

    private double left(Lot lot) throws Exception {
        return stockService.lot(lot.item().getUuid()).left();
    }

    private String inventory(Part part, String place, String words) throws Exception {
        return advisorService.inventoryText(new Query(part, place, words), today(), true);
    }

    private static List<LLMChatMessage> ask(String text) {
        return List.of(LLMChatMessage.of(LLMRole.USER, text));
    }

    private ChatAnswer chat(AI ai, String text) throws Exception {
        return assistantService.chat(ai, today(), List.of(), ask(text), (n, a) -> { }, () -> false);
    }

    private MealsAnswer eat(AI ai, String wish) throws Exception {
        return assistantService.suggestMeals(ai, today(), wish, List.of(), (n, a) -> { }, () -> false);
    }

    private static String number(Lot lot) {
        return "#" + lot.item().getId();
    }

    @Test
    void theInventoryIsReadByPartPlaceAndWordsWithTheSpoiledApart() throws Exception {
        login();
        Food yogurt = food("yogurt", 60, 5);
        Food ham = food("ham", 110, 20);
        Food rice = food("rice", 350, 7);
        Food salt = food("salt", 0, 0);
        Lot soon = packages(yogurt, 2, today().plusDays(1), StockDateKind.BEST_BEFORE);
        Lot spoiled = packages(ham, 1, today().minusDays(1), StockDateKind.USE_BY);
        packages(rice, 1.5, today().plusDays(300), StockDateKind.BEST_BEFORE);
        stockService.add(new NewLot(null, "A jar from the market", null, null, 1.0, null, null, null, null, null, null,
                null, null, null, null, null, null, null));
        Lot staple = stockService.add(NewLot.of(salt, StockUnit.STAPLE, null, null).at(place(StoragePlace.ROOM)));
        assertThat(staple.item().getLevel()).isEqualTo(StapleLevel.HAVE);

        String all = inventory(null, null, null);
        assertThat(all).contains(number(soon) + " " + yogurt.getName() + " [food " + yogurt.getId() + "]")
                .contains("2 × 200 g").contains("1.5 × 200 g = 300 g").contains("60 kcal, P 5")
                .contains("best before " + today().plusDays(1)).contains("there is some")
                .contains("A jar from the market (a food nomd does not know yet").contains("waits to be put away");
        assertThat(all.indexOf(ham.getName())).isGreaterThan(all.indexOf("SPOILED"));
        assertThat(all.indexOf(yogurt.getName())).isLessThan(all.indexOf(rice.getName()));

        assertThat(inventory(Part.EXPIRING, null, null)).contains(yogurt.getName()).contains(number(spoiled))
                .doesNotContain(rice.getName());
        assertThat(inventory(Part.WAITING, null, null)).contains("A jar").doesNotContain(yogurt.getName());
        assertThat(inventory(null, "room", null)).contains(salt.getName()).doesNotContain(yogurt.getName());
        assertThat(inventory(null, null, rice.getName().toUpperCase())).contains(rice.getName())
                .doesNotContain(yogurt.getName());
        assertThat(inventory(null, null, "caviar")).startsWith("Nothing in the inventory is like that");
    }

    @Test
    void anEmptyAnUnusedAndASpoiledInventorySaySoAndAskNoModel() throws Exception {
        login();
        AI ai = createAI();
        assertThat(advisorService.state(today())).isEqualTo(StockState.UNUSED);
        assertThat(inventory(null, null, null)).contains("does not use the inventory").contains("do not invent");
        assertThat(eat(ai, null)).extracting(MealsAnswer::state).isEqualTo(StockState.UNUSED);

        Lot ham = packages(food("ham", 110, 20), 1, today().minusDays(1), StockDateKind.USE_BY);
        assertThat(advisorService.state(today())).isEqualTo(StockState.SPOILED);
        assertThat(eat(ai, "something warm").ideas()).isEmpty();

        stockService.throwAway(ham.item(), null);
        assertThat(advisorService.state(today())).isEqualTo(StockState.EMPTY);
        assertThat(inventory(null, null, null)).contains("inventory is empty");
        CookAnswer cook = assistantService.suggestCooking(ai, null, (n, a) -> { }, () -> false);
        assertThat(cook.state()).isEqualTo(StockState.EMPTY);
        assertThat(cook.ideas()).isEmpty();
        assertThat(llm.getCompletionRequests()).isEmpty();
    }

    @Test
    void suggestionsAreOfFoodAtHomeWithComputedValuesAndSpoiledFoodIsRefused() throws Exception {
        login();
        AI ai = createAI();
        Food yogurt = food("yogurt", 60, 5);
        Food ham = food("ham", 110, 20);
        Food bread = food("bread", 250, 8);
        Food soup = recipe("soup", bread, 500);
        packages(yogurt, 2, today().minusDays(2), StockDateKind.BEST_BEFORE);
        packages(ham, 1, today().minusDays(1), StockDateKind.USE_BY);
        Batch stored = batchService.store(soup, today());
        llm.enqueue(MockLLMResponse.toolCall("suggest_meals", """
                        {"meals": [{"title": "Ham", "foods": [{"food": "%s", "packages": 1}]}]}""".formatted(ham.getId())),
                MockLLMResponse.toolCall("suggest_meals", """
                        {"meals": [{"title": "Yogurt", "foods": [{"food": "%s", "packages": 5}]}]}"""
                        .formatted(yogurt.getId())),
                MockLLMResponse.toolCall("suggest_meals", """
                        {"meals": [{"title": "Soup and yogurt", "why": "The soup is cooked.", "meal": "Lunch", "foods": [
                          {"food": "%s", "grams": 200}, {"food": "%s", "packages": 0.5}]}]}"""
                        .formatted(soup.getId(), yogurt.getId())),
                MockLLMResponse.text("The yogurt is past its best before."));

        MealsAnswer answer = eat(ai, "something warm");
        List<MockLLMRequest> requests = llm.getCompletionRequests();
        assertThat(requests.getFirst().getMessages("user").getFirst()).contains("something warm");
        assertThat(requests.getFirst().getMessages("system").getFirst()).contains(yogurt.getName()).contains(soup.getName());
        assertThat(requests.get(1).getMessages("tool").getLast()).contains("not in the inventory, or spoiled");
        assertThat(requests.get(2).getMessages("tool").getLast()).contains("there is only 400 g");
        assertThat(requests.get(3).getMessages("tool").getLast()).contains("past its best before");
        assertThat(answer.text()).isEqualTo("The yogurt is past its best before.");
        MealIdea idea = answer.ideas().getFirst();
        assertThat(answer.ideas()).hasSize(1);
        assertThat(idea.mealGroup()).isEqualTo("Lunch");
        assertThat(idea.foods()).extracting(MealFood::past).containsExactly(false, true);
        assertThat(idea.foods().getFirst().leftover().getId()).isEqualTo(stored.getId());
        assertThat(idea.value(Nutrient.ENERGY)).isEqualTo(200 * 2.5 + 100 * 0.6, within(0.5));

        List<DiaryEntry> planned = assistantService.logProposal(today(), "Lunch", idea.entries(), true, null);
        assertThat(planned).hasSize(2).allMatch(DiaryEntry::isPlanned);
        assertThat(stockService.ofFood(yogurt).getFirst().left()).isEqualTo(2);
        List<DiaryEntry> eaten = assistantService.logProposal(today(), "Lunch", idea.entries());
        assertThat(eaten).noneMatch(DiaryEntry::isPlanned);
        assertThat(stockService.ofFood(yogurt).stream().mapToDouble(Lot::left).sum()).isEqualTo(1.5);
    }

    @Test
    void foodThatIsSpoiledByTheDayAskedIsNotSuggestedForIt() throws Exception {
        login();
        Food ham = food("ham", 110, 20);
        packages(ham, 1, today().plusDays(1), StockDateKind.USE_BY);
        assertThat(advisorService.edible(ham, today())).hasSize(1);
        assertThat(advisorService.edible(ham, today().plusDays(2))).isEmpty();
        assertThat(advisorService.state(today().plusDays(2))).isEqualTo(StockState.SPOILED);
    }

    @Test
    void recipesAreMatchedByTheSameFoodItsVersionsAndWhatStandsForIt() throws Exception {
        login();
        Food pasta = food("pasta", 350, 12);
        Food butter = food("butter", 740, 1);
        Food margarine = food("margarine", 700, 0);
        Food cream = food("cream", 300, 2);
        Food water = food("water", 0, 0);
        foodService.setNutrients(water, Map.of(Nutrient.WATER, 100.0, Nutrient.ENERGY, 0.0), null);
        Food version = food("my pasta", 355, 12);
        version.setBasedOn(pasta.getUuid());
        foodService.save(version);
        Food simple = recipe("pasta with butter", pasta, 200, butter, 20, water, 1000);
        Food rich = recipe("pasta with cream", pasta, 800, cream, 200);
        Food other = recipe("cream alone", cream, 100);
        packages(version, 2, today().plusDays(2), StockDateKind.BEST_BEFORE);

        List<RecipeMatch> matches = advisorService.cookable(today());
        assertThat(matches).extracting(m -> m.recipe().getId()).containsExactly(simple.getId(), rich.getId())
                .doesNotContain(other.getId());
        RecipeMatch first = matches.getFirst();
        assertThat(first.ingredients()).extracting(one -> one.have()).containsExactly(Have.HAVE, Have.MISSING);
        assertThat(first.until()).isEqualTo(today().plusDays(2));
        assertThat(matches.get(1).ingredients().getFirst().have()).isEqualTo(Have.PARTLY);
        assertThat(matches.get(1).ingredients().getFirst().available()).isEqualTo(400);
        assertThat(advisorService.cookableText(matches, 10)).contains("has 1 of 2")
                .contains("missing: " + butter.getName() + " [food " + butter.getId() + "] 20 g");

        packages(margarine, 1, null, null);
        assertThat(advisorService.cookable(today()).getFirst().count(Have.MISSING)).isEqualTo(1);
        linkService.standFor(butter, margarine);
        RecipeMatch covered = advisorService.cookable(today()).getFirst();
        assertThat(covered.count(Have.HAVE)).isEqualTo(2);
        assertThat(covered.ingredients().get(1).standsFor().getId()).isEqualTo(margarine.getId());
        // the receipts' texts are not mixed with it
        assertThat(linkService.links()).isEmpty();
    }

    @Test
    void theModelPicksRecipesAndNamesWhatCoversTheMissing() throws Exception {
        login();
        AI ai = createAI();
        Food pasta = food("pasta", 350, 12);
        Food butter = food("butter", 740, 1);
        Food margarine = food("margarine", 700, 0);
        Food dish = recipe("pasta with butter", pasta, 200, butter, 20);
        packages(pasta, 2, null, null);
        Lot spread = packages(margarine, 1, null, null);
        llm.enqueue(MockLLMResponse.toolCall("pick_recipes", """
                        {"recipes": [{"recipe": "%s", "why": "Quick."}, {"recipe": "%s"}]}"""
                        .formatted(dish.getId(), pasta.getId())),
                MockLLMResponse.toolCall("pick_recipes", """
                        {"recipes": [{"recipe": "%s", "why": "Quick.", "covers": [
                          {"ingredient": "%s", "item": "%s", "kind": "replacement", "note": "the same amount"}]}]}"""
                        .formatted(dish.getId(), butter.getId(), number(spread))),
                MockLLMResponse.text("Pasta."));

        CookAnswer answer = assistantService.suggestCooking(ai, "quick", (n, a) -> { }, () -> false);
        assertThat(llm.getCompletionRequests().get(1).getMessages("tool").getLast()).contains("not one of the recipes");
        assertThat(answer.ideas()).hasSize(1);
        assertThat(answer.ideas().getFirst().why()).isEqualTo("Quick.");
        assertThat(answer.ideas().getFirst().covers()).singleElement().satisfies(cover -> {
            assertThat(cover.guess()).isFalse();
            assertThat(cover.item().item().getId()).isEqualTo(spread.item().getId());
            assertThat(cover.ingredient().getId()).isEqualTo(butter.getId());
        });
    }

    @Test
    void theChatOnlyProposesAndTheUserConfirms() throws Exception {
        login();
        AI ai = createAI();
        Food milk = food("milk", 60, 3);
        Lot lot = packages(milk, 3, today().plusDays(3), StockDateKind.USE_BY);
        llm.enqueue(MockLLMResponse.toolCall("inventory", "{\"words\": \"" + milk.getName() + "\"}"),
                MockLLMResponse.toolCall("inventory_take", """
                        {"item": "%s", "reason": "thrown_away", "amount": 9}""".formatted(number(lot))),
                MockLLMResponse.toolCall("inventory_take", """
                        {"item": "%s", "reason": "thrown_away", "amount": 1}""".formatted(number(lot)))
                        .andToolCall("inventory_move", "{\"item\": \"" + number(lot)
                                + "\", \"place\": \"freezer\", \"amount\": 1, \"frozen\": true}")
                        .andToolCall("inventory_add", "{\"name\": \"Honey\", \"unit\": \"piece\", \"amount\": 2}"),
                MockLLMResponse.text("I propose three changes."));

        ChatAnswer answer = chat(ai, "I threw a milk away and froze one; and I have two honeys.");
        List<MockLLMRequest> requests = llm.getCompletionRequests();
        assertThat(requests.get(1).getMessages("tool").getLast()).contains(number(lot));
        assertThat(requests.get(2).getMessages("tool").getLast()).startsWith("Nothing was proposed: there is only");
        assertThat(requests.get(3).getMessages("tool").getLast()).startsWith("Proposed, not done yet");
        assertThat(answer.changes()).extracting(StockProposal::kind)
                .containsExactly(StockProposalKind.TAKE, StockProposalKind.MOVE, StockProposalKind.ADD);
        assertThat(answer.changes().getFirst().reason()).isEqualTo(StockTakeReason.THROWN_AWAY);
        // nothing is done yet
        assertThat(left(lot)).isEqualTo(3);
        assertThat(stockService.stock()).hasSize(1);

        advisorService.apply(answer.changes());
        assertThat(left(lot)).isEqualTo(1);
        assertThat(stockService.stock()).hasSize(3).anyMatch(one -> "Honey".equals(one.item().getName()) && one.left() == 2)
                .anyMatch(one -> one.item().getFrozenOn() != null && one.left() == 1);
    }

    @Test
    void ofRunningOutAndTakingTheSameFoodTheLaterProposalCounts() throws Exception {
        login();
        AI ai = createAI();
        Food milk = food("milk", 60, 3);
        Food butter = food("butter", 700, 1);
        Lot lot = packages(milk, 3, today().plusDays(3), StockDateKind.USE_BY);
        Lot other = packages(milk, 1, today().plusDays(9), StockDateKind.USE_BY);
        Lot spread = packages(butter, 1, null, null);
        String take = "{\"item\": \"%s\", \"reason\": \"%s\"}";
        llm.enqueue(MockLLMResponse.toolCall("inventory_take", take.formatted(number(spread), "eaten"))
                        .andToolCall("inventory_take", take.formatted(number(lot), "eaten")),
                MockLLMResponse.toolCall("inventory_take", take.formatted(number(other), "ran_out")),
                MockLLMResponse.text("There is no milk."));

        ChatAnswer answer = chat(ai, "I ate the butter and the milk ran out.");
        assertThat(llm.getCompletionRequests().get(2).getMessages("tool").getLast()).contains("in place of the earlier");
        assertThat(answer.changes()).extracting(StockProposal::reason)
                .containsExactly(StockTakeReason.EATEN, StockTakeReason.RAN_OUT);
        assertThat(answer.changes().getFirst().item().getId()).isEqualTo(spread.item().getId());
        advisorService.apply(answer.changes());
        assertThat(left(lot)).isZero();
        assertThat(left(other)).isZero();
    }

    @Test
    void changesAreDoneAllOrNoneAndOnlyInOnesOwnInventory() throws Exception {
        login();
        Food milk = food("milk", 60, 3);
        Lot lot = packages(milk, 2, null, null);
        StockProposal one = advisorService.proposeTake(number(lot), 1.5, "eaten");
        StockProposal wrong = new StockProposal(StockProposalKind.ADD, null, null, null, null, 1.0, null, null, null, null,
                null, false);
        assertThatThrownBy(() -> advisorService.apply(List.of(one, wrong))).isInstanceOf(IllegalArgumentException.class);
        assertThat(left(lot)).isEqualTo(2);

        login();
        assertThat(inventory(null, null, null)).doesNotContain(milk.getName());
        assertThatThrownBy(() -> advisorService.proposeTake(number(lot), null, "ran_out"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("there is no item");
        assertThatThrownBy(() -> advisorService.apply(List.of(one))).isInstanceOf(Exception.class);
    }

    @Test
    void theChatProposesThatARecipeWasCooked() throws Exception {
        login();
        AI ai = createAI();
        Food rice = food("rice", 350, 7);
        Lot lot = packages(rice, 2, null, null);
        Food pudding = recipe("pudding", rice, 100, food("cream", 300, 2), 50);
        String cooked = "{\"recipe\": \"" + pudding.getId() + "\", \"amount\": %s, \"store\": true}";
        llm.enqueue(MockLLMResponse.toolCall("recipe_cooked", "{\"recipe\": \"" + rice.getId() + "\"}"),
                MockLLMResponse.toolCall("recipe_cooked", cooked.formatted("1")),
                MockLLMResponse.toolCall("recipe_cooked", cooked.formatted("2")),
                MockLLMResponse.text("Confirm it."));
        ChatAnswer answer = chat(ai, "I made the pudding, twice as much.");
        List<MockLLMRequest> requests = llm.getCompletionRequests();
        assertThat(requests.get(1).getMessages("tool").getLast()).startsWith("Nothing was proposed: ");
        assertThat(requests.get(2).getMessages("tool").getLast()).startsWith("Proposed, not done yet").contains("cream");
        // said again, the recipe is cooked once, as it was said last
        assertThat(answer.changes()).singleElement().satisfies(change -> {
            assertThat(change.kind()).isEqualTo(StockProposalKind.COOK);
            assertThat(change.amount()).isEqualTo(2);
            assertThat(change.store()).isTrue();
        });
        assertThat(left(lot)).isEqualTo(2);
        advisorService.apply(answer.changes());
        assertThat(left(lot)).isEqualTo(1);
        assertThat(batchService.remaining(batchService.storage(pudding))).isEqualTo(300);
    }
}
