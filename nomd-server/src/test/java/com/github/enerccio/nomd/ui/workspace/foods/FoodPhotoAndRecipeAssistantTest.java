package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

import static com.github.mvysny.kaributesting.v10.LocatorJ._find;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A food's photo (uploaded on its page, or kept by the model from the photo of the label it created the food from), and
 * the recipe assistant changing the recipe in the editor: ingredients weighed in a container, the final weight and
 * portions by count.
 */
class FoodPhotoAndRecipeAssistantTest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private AIService aiService;

    @Autowired
    private RecipeChatService recipeChatService;

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactions;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @Autowired
    private com.github.enerccio.llm.commons.domain.service.ResourceService resourceService;

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private Food food(String name, double kcal) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setPortions(List.of(new Portion("egg", "1 egg", 50.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal, Nutrient.PROTEIN, 2.0), null);
        return food;
    }

    private void waitFor(java.util.function.BooleanSupplier working) throws Exception {
        for (int i = 0; i < 2000 && working.getAsBoolean(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        MockVaadin.clientRoundtrip();
    }

    @Test
    void aPhotoUploadedOnTheFoodsPageIsSavedWithIt() throws Exception {
        login();
        Food food = food("cabbage", 25);
        FoodItemView view = new FoodItemView(food, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        assertThat(view.isDirty()).isFalse();

        view.photoForTest().pickForTest("cabbage.png", png());
        assertThat(view.isDirty()).isTrue();
        view.saveForTest();

        Food saved = view.foodForTest();
        assertThat(saved.getPhoto()).isNotNull();
        assertThat(foodService.photo(saved)).isNotNull();
        assertThat(view.isDirty()).isFalse();

        view.photoForTest().removeForTest();
        view.saveForTest();
        assertThat(view.foodForTest().getPhoto()).isNull();
    }

    @Test
    void aFoodTheModelCreatesFromALabelKeepsThePhotoItNames() throws Exception {
        login();
        AI ai = createAI();
        String name = uniqueName("oat crackers");
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", \"photo\": 2, "
                        + "\"values\": [{\"nutrient\": \"energy\", \"value\": 400}, {\"nutrient\": \"fat\", \"value\": 10}, "
                        + "{\"nutrient\": \"carbs\", \"value\": 62}, {\"nutrient\": \"protein\", \"value\": 11}]}}"),
                MockLLMResponse.text("Created."));
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "");
        message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", "label.jpg", png()));
        message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", "front.jpg", png()));

        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai, List.of(message),
                (n, a) -> { }, () -> false);

        assertThat(answer.created()).singleElement().satisfies(food -> {
            assertThat(food.getPhoto()).isNotNull();
            assertThat(foodService.photo(food).getOriginalName()).contains("front");
        });
    }

    /** Photos are counted over the conversation, so each message tells the numbers of its own. */
    @Test
    void aLaterMessagesPhotosAreToldByTheirNumbersAndGoToTheRightFood() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        String name = uniqueName("red beans");
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        llm.enqueue(MockLLMResponse.text("Nice onions."),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", \"photo\": 3, "
                        + "\"morePhotos\": [2, 9], \"values\": [{\"nutrient\": \"energy\", \"value\": 100}, "
                        + "{\"nutrient\": \"fat\", \"value\": 1}, {\"nutrient\": \"carbs\", \"value\": 15}, "
                        + "{\"nutrient\": \"protein\", \"value\": 7}]}}"),
                MockLLMResponse.text("Created."));
        RecipeAssistantDialog assistant = view.assistantForTest();
        assistant.sendForTest(Map.of("onions.png", png()), "Onions first");
        waitFor(assistant::isWorking);
        Map<String, byte[]> beans = new java.util.LinkedHashMap<>();
        beans.put("label.png", png());
        beans.put("front.png", png());
        assistant.sendForTest(beans, "Now these beans");
        waitFor(assistant::isWorking);

        String asked = llm.getCompletionRequests().get(1).getBody().getAsJsonArray("messages").toString();
        assertThat(asked).contains("the photo of this message is photo 1.")
                .contains("the photos of this message are, in their order, photos 2 to 3.");
        assertThat(llm.getCompletionRequests().get(2).getLastMessage().content())
                .contains("there is no photo 9 in this conversation");
        Food made = foodService.findAllForUser().stream().filter(food -> name.equals(food.getName())).findFirst()
                .orElseThrow();
        assertThat(foodService.photo(made).getOriginalName()).contains("front");
        // what is kept of the conversation is what the user wrote
        assertThat(assistant.conversationForTest().getFirst().getContent()).isEqualTo("Onions first");
    }

    @Test
    void theRecipeAssistantChangesTheRecipeInTheEditor() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        Food cabbage = food("cabbage", 25);
        Food eggs = food("eggs", 140);
        cookwareService.savePiece(cookwareService.fromWeights("Blue pot", 900.0, 1300.0, null), null, null);
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());

        llm.enqueue(MockLLMResponse.toolCall("add_ingredient", "{\"food\": \"" + cabbage.getId()
                        + "\", \"amount\": 1500, \"container\": \"blue pot\"}"),
                MockLLMResponse.toolCall("add_ingredient", "{\"food\": \"" + eggs.getId()
                        + "\", \"amount\": 2, \"portion\": \"1 egg\"}"),
                MockLLMResponse.toolCall("set_final_weight", "{\"grams\": 1800, \"container\": \"Blue pot\", "
                        + "\"withLid\": true}"),
                MockLLMResponse.toolCall("set_portion", "{\"name\": \"1 portion\", \"count\": 6}"),
                MockLLMResponse.toolCall("set_recipe_name", "{\"name\": \"Cabbage stew\"}"),
                MockLLMResponse.text("Added the cabbage and the eggs, 500 g cooked, 6 portions."));
        RecipeAssistantDialog assistant = view.assistantForTest();
        assistant.sendForTest(Map.of("scale.png", png()), "Add this cabbage, it was in the blue pot; 2 eggs");
        waitFor(assistant::isWorking);

        DiaryAssistantService.RecipeDraft draft = view.recipeDraft();
        assertThat(draft.name()).isEqualTo("Cabbage stew");
        assertThat(draft.ingredients()).extracting(RecipeIngredient::getAmount).containsExactly(600.0, 2.0);
        assertThat(draft.ingredients().get(1).getPortion()).isEqualTo("egg");
        // 1800 on the scale less the pot (900) and its lid (400)
        assertThat(draft.cookedWeight()).isCloseTo(500.0, within(0.001));
        assertThat(draft.portions()).singleElement().satisfies(portion -> {
            assertThat(portion.servings()).isEqualTo(6.0);
            assertThat(portion.grams()).isCloseTo(500.0 / 6, within(0.01));
        });
        assertThat(view.isDirty()).isTrue();
        // the photo and the recipe went with the message, the containers with the system prompt
        assertThat(assistant.conversationForTest().getFirst().getAttachments()).hasSize(1);
        String system = llm.getCompletionRequests().getFirst().getMessages("system").getFirst();
        assertThat(system).contains("Blue pot: empty 900 g, lid 400 g").doesNotContain("No ingredients yet");
        assertThat(llm.getCompletionRequests().getFirst().getLastMessage().content()).contains("No ingredients yet");
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content())
                .contains("600 g").contains("The ingredients weigh 600 g");
    }

    /** What a model's prompt cache needs: the next turn starts with the request of the turn before, byte for byte. */
    @Test
    void aTurnOfTheRecipeAssistantOnlyAddsToTheRequestBefore() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        Food cabbage = food("cabbage", 25);
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        llm.enqueue(MockLLMResponse.toolCall("add_ingredient", "{\"food\": \"" + cabbage.getId() + "\", \"amount\": 500}"),
                MockLLMResponse.text("Added the cabbage."),
                MockLLMResponse.toolCall("change_ingredient", "{\"number\": 1, \"amount\": 700}"),
                MockLLMResponse.text("It is 700 g now."),
                MockLLMResponse.text("You are welcome."));
        RecipeAssistantDialog assistant = view.assistantForTest();
        assistant.sendForTest(Map.of("scale.png", png()), "Add this cabbage");
        waitFor(assistant::isWorking);
        assistant.sendForTest(Map.of(), "Make it 700 g");
        waitFor(assistant::isWorking);
        assistant.sendForTest(Map.of(), "Thanks");
        waitFor(assistant::isWorking);

        // the first request of each turn
        List<com.google.gson.JsonObject> turns = java.util.stream.IntStream.of(0, 2, 4)
                .mapToObj(i -> llm.getCompletionRequests().get(i).getBody()).toList();
        for (int i = 1; i < turns.size(); i++) {
            List<com.google.gson.JsonElement> before = turns.get(i - 1).getAsJsonArray("messages").asList();
            List<com.google.gson.JsonElement> now = turns.get(i).getAsJsonArray("messages").asList();
            assertThat(now).hasSize(before.size() + 2);
            assertThat(now.subList(0, before.size())).isEqualTo(before);
            assertThat(turns.get(i).get("tools")).isEqualTo(turns.get(i - 1).get("tools"));
        }
        assertThat(llm.getCompletionRequests().get(2).getLastMessage().content())
                .startsWith("Make it 700 g").contains("The ingredients weigh 500 g");
        assertThat(llm.getCompletionRequests().get(4).getLastMessage().content())
                .startsWith("Thanks").contains("The ingredients weigh 700 g");
    }

    @Test
    void aPdfGoesToTheRecipeAssistantAsItsTextAndOnlyItsNameIsKept() throws Exception {
        login();
        // not multimodal: a PDF with text needs no pictures
        createAI();
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        llm.enqueue(MockLLMResponse.text("The Big Burger is not among your foods; shall I create it?"));
        RecipeAssistantDialog assistant = view.assistantForTest();
        assistant.sendForTest(Map.of("menu.pdf", com.github.enerccio.nomd.domain.assistant.TestPdfs.text(
                "Item  Serving  Energy  Fat  Carbs  Protein", "Big Burger  215 g  540 kcal  28 g  45 g  25 g")), "Add a Big Burger");
        waitFor(assistant::isWorking);

        assertThat(llm.getCompletionRequests().getFirst().getLastMessage().content())
                .startsWith("Add a Big Burger").contains("Big Burger  215 g").contains("menu.pdf");
        assertThat(assistant.conversationForTest().getFirst().getAttachments()).isEmpty();
        assertThat(recipeChatService.load(com.github.enerccio.nomd.domain.model.impl.RecipeChat.NEW))
                .first().satisfies(kept -> {
                    assertThat(kept.text()).isEqualTo("Add a Big Burger\n\n[menu.pdf]");
                    assertThat(kept.photos()).isZero();
                });
    }

    @Test
    void aRefusedCallKeepsWhatWasAddedBefore() throws Exception {
        login();
        createAI();
        Food cabbage = food("cabbage", 25);
        Food water = food("water", 0);
        Food eggs = food("eggs", 140);
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());

        llm.enqueue(MockLLMResponse.toolCall("add_ingredient", "{\"food\": \"" + cabbage.getId() + "\", \"amount\": 500}"),
                MockLLMResponse.toolCall("add_ingredient", "{\"food\": \"" + water.getId() + "\", \"amount\": 1000}"),
                MockLLMResponse.toolCall("set_final_weight", "{\"grams\": 1350}"),
                MockLLMResponse.toolCall("set_portion", "{\"name\": \"1 portion\", \"count\": 4}"),
                MockLLMResponse.toolCall("add_ingredient", "{\"food\": \"" + eggs.getId()
                        + "\", \"amount\": 2, \"portion\": \"1 ostrich egg\"}"),
                MockLLMResponse.toolCall("add_ingredient", "{\"food\": \"" + eggs.getId()
                        + "\", \"amount\": 2, \"portion\": \"1 egg\"}"),
                MockLLMResponse.text("Done."));
        RecipeAssistantDialog assistant = view.assistantForTest();
        assistant.sendForTest(Map.of(), "500 g cabbage, a litre of water, 2 eggs; 1350 g cooked, 4 portions");
        waitFor(assistant::isWorking);

        assertThat(view.recipeDraft().ingredients()).extracting(ingredient -> ingredient.getFood().getId())
                .containsExactly(cabbage.getId(), water.getId(), eggs.getId());
        assertThat(llm.getCompletionRequests().get(5).getLastMessage().content()).startsWith("Nothing changed");
    }

    @Test
    void theConversationIsKeptWithTheRecipeUntilCleared() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        Food cabbage = food("cabbage", 25);
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        recipe.setSource(com.github.enerccio.nomd.domain.collections.FoodSources.RECIPE);
        recipe.setName(uniqueName("stew"));
        recipe = foodService.save(recipe);

        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        llm.enqueue(MockLLMResponse.toolCall("add_ingredient", "{\"food\": \"" + cabbage.getId() + "\", \"amount\": 500}"),
                MockLLMResponse.text("Added the cabbage."));
        RecipeAssistantDialog assistant = view.assistantForTest();
        assistant.sendForTest(Map.of("scale.png", png()), "Add this cabbage");
        waitFor(assistant::isWorking);

        // the page is gone, the recipe is opened again: its conversation is there
        FoodItemView again = new FoodItemView(foodService.find(recipe.getId()), () -> { }, f -> { });
        UI.getCurrent().add(again.create());
        RecipeAssistantDialog reopened = again.assistantForTest();
        assertThat(reopened.conversationForTest()).extracting(LLMChatMessage::getRole, LLMChatMessage::getContent)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(LLMRole.USER, "Add this cabbage"),
                        org.assertj.core.groups.Tuple.tuple(LLMRole.ASSISTANT, "Added the cabbage."));
        assertThat(recipeChatService.load(recipe.getUuid())).extracting(com.github.enerccio.nomd.domain.model.impl.RecipeChat.Message::photos)
                .containsExactly(1, 0);

        // the next turn goes on from it
        llm.enqueue(MockLLMResponse.text("Anything else?"));
        reopened.sendForTest(Map.of(), "no");
        waitFor(reopened::isWorking);
        assertThat(llm.getCompletionRequests().getLast().getLastMessage().content()).startsWith("no\n\n## The recipe");
        assertThat(reopened.conversationForTest().get(2).getContent()).isEqualTo("no");
        assertThat(recipeChatService.load(recipe.getUuid())).hasSize(4);

        recipeChatService.clear(recipe.getUuid());
        assertThat(recipeChatService.load(recipe.getUuid())).isEmpty();
    }

    /** The photos of a conversation come back with it, from the page or a phone, until they go to the trash. */
    @Test
    void thePhotosOfAConversationAreKeptAndGoToTheTrashAfterAWhile() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        Food made = new Food();
        made.setKind(FoodKind.RECIPE);
        made.setSource(com.github.enerccio.nomd.domain.collections.FoodSources.RECIPE);
        made.setName(uniqueName("chili"));
        Food recipe = foodService.save(made);
        DiaryAssistantService.RecipeDraft draft = new DiaryAssistantService.RecipeDraft(recipe.getName(), List.of(), null,
                List.of());
        llm.enqueue(MockLLMResponse.text("Nice beans."), MockLLMResponse.text("Yes."), MockLLMResponse.text("Still."),
                MockLLMResponse.text("Gone."));
        LLMChatMessage first = LLMChatMessage.of(LLMRole.USER, "These beans");
        first.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/png", "beans.png", png()));
        assistantService.recipeTurn(ai, recipe, draft, List.of(first), (n, a) -> { }, () -> false);
        List<String> images = recipeChatService.load(recipe.getUuid()).getFirst().images();
        assertThat(images).hasSize(1);
        assertThat(resourceService.findImage(images.getFirst())).isNotNull();

        // a phone that opens the recipe again sends the words with a note; the photo goes to the model all the same
        List<LLMChatMessage> again = new java.util.ArrayList<>(List.of(
                LLMChatMessage.of(LLMRole.USER, "These beans\n\n(photos sent earlier)"),
                LLMChatMessage.of(LLMRole.ASSISTANT, "Nice beans."), LLMChatMessage.of(LLMRole.USER, "Do you see them?")));
        assistantService.recipeTurn(ai, recipe, draft, again, (n, a) -> { }, () -> false);
        assertThat(llm.getCompletionRequests().get(1).getBody().toString()).contains("image_url")
                .contains("the photo of this message is photo 1.").doesNotContain("sent earlier");
        assertThat(recipeChatService.load(recipe.getUuid()).getFirst()).satisfies(kept -> {
            assertThat(kept.images()).isEqualTo(images);
            assertThat(kept.text()).isEqualTo("These beans");
            assertThat(kept.photos()).isEqualTo(1);
        });

        // too young
        recipeChatService.trashPhotos(java.time.Instant.now().minus(java.time.Duration.ofDays(1)));
        assertThat(resourceService.findImage(images.getFirst())).isNotNull();
        assertThat(recipeChatService.trashPhotos(java.time.Instant.now().plusSeconds(60))).isPositive();
        assertThat(resourceService.findImage(images.getFirst())).isNull();
        again.add(LLMChatMessage.of(LLMRole.ASSISTANT, "Yes."));
        again.add(LLMChatMessage.of(LLMRole.USER, "And now?"));
        assistantService.recipeTurn(ai, recipe, draft, again, (n, a) -> { }, () -> false);
        assertThat(llm.getCompletionRequests().get(2).getBody().toString()).doesNotContain("image_url");
        assertThat(recipeChatService.load(recipe.getUuid())).hasSize(6);
    }

    @Test
    void anOldConversationAboutAnUnsavedRecipeIsNotTheNextOnes() throws Exception {
        login();
        String unsaved = com.github.enerccio.nomd.domain.model.impl.RecipeChat.NEW;
        recipeChatService.store(unsaved, List.of(LLMChatMessage.of(LLMRole.USER, "An old cake")), "Yes.");
        Long owner = foodService.save(foodService.find(food("flour", 340).getId())).getOwner().getId();
        new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(status ->
                entityManager.createQuery("UPDATE RecipeChat c SET c.modification = :old WHERE c.recipeKey = :key"
                                + " AND c.owner.id = :owner")
                        .setParameter("old", java.util.Date.from(java.time.Instant.now().minus(java.time.Duration.ofHours(30))))
                        .setParameter("key", unsaved).setParameter("owner", owner).executeUpdate());
        Food made = new Food();
        made.setKind(FoodKind.RECIPE);
        made.setSource(com.github.enerccio.nomd.domain.collections.FoodSources.RECIPE);
        made.setName(uniqueName("bread"));
        Food recipe = foodService.save(made);
        recipeChatService.adopt(recipe.getUuid());
        assertThat(recipeChatService.load(recipe.getUuid())).isEmpty();
        assertThat(recipeChatService.load(unsaved)).isEmpty();
    }

    @Test
    void theConversationAboutANewRecipeBecomesTheSavedRecipes() throws Exception {
        login();
        createAI();
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        llm.enqueue(MockLLMResponse.toolCall("set_recipe_name", "{\"name\": \"Rice\"}"), MockLLMResponse.text("Named it."));
        RecipeAssistantDialog assistant = view.assistantForTest();
        assistant.sendForTest(Map.of(), "Call it Rice");
        waitFor(assistant::isWorking);
        assertThat(recipeChatService.load(com.github.enerccio.nomd.domain.model.impl.RecipeChat.NEW)).hasSize(2);

        view.saveForTest();
        Food saved = view.foodForTest();
        assertThat(saved.getUuid()).isNotNull();
        assertThat(recipeChatService.load(com.github.enerccio.nomd.domain.model.impl.RecipeChat.NEW)).isEmpty();
        assertThat(recipeChatService.load(saved.getUuid())).extracting(com.github.enerccio.nomd.domain.model.impl.RecipeChat.Message::text)
                .containsExactly("Call it Rice", "Named it.");
    }

    @Test
    void aNewRecipeOnceSavedHasLogDeleteAndItsStorage() throws Exception {
        login();
        createAI();
        Food recipe = new Food();
        recipe.setKind(FoodKind.RECIPE);
        FoodItemView view = new FoodItemView(recipe, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        // not saved yet: nothing to log or delete
        assertThat(_find(com.vaadin.flow.component.button.Button.class, spec -> spec.withText("Log"))).isEmpty();
        assertThat(view.storageForTest()).isNull();
        llm.enqueue(MockLLMResponse.toolCall("set_recipe_name", "{\"name\": \"Rice\"}"), MockLLMResponse.text("Named it."));
        RecipeAssistantDialog assistant = view.assistantForTest();
        assistant.sendForTest(Map.of(), "Call it Rice");
        waitFor(assistant::isWorking);

        view.saveForTest();
        assertThat(_find(com.vaadin.flow.component.button.Button.class, spec -> spec.withText("Log"))).hasSize(1);
        assertThat(_find(com.vaadin.flow.component.button.Button.class, spec -> spec.withText("Delete"))).hasSize(1);
        assertThat(view.storageForTest()).isNotNull();
    }
}
