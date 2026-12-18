package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.google.gson.JsonArray;
import com.vaadin.flow.component.UI;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A food's several photos: the model keeps the label and the ingredients beside the main photo when it creates a food,
 * and looks at a food's photo with get_photo (the image follows the tool's answer as a message of its own).
 */
class FoodPhotosTest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private AIService aiService;

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private static LLMChatMessage photos(String... names) throws Exception {
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "");
        for (String name : names) {
            message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", name, png()));
        }
        return message;
    }

    @Test
    void theModelKeepsTheLabelAndTheIngredientsWithTheFoodItCreates() throws Exception {
        login();
        AI ai = createAI();
        String name = uniqueName("magnesium");
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", \"photo\": 2, "
                        + "\"morePhotos\": [3, 1, 9], \"supplement\": true, \"unitName\": \"tablet\", "
                        + "\"values\": [{\"nutrient\": \"magnesium\", \"value\": 300, \"unit\": \"mg\"}]}}"),
                MockLLMResponse.text("Created."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai,
                List.of(photos("label.jpg", "front.jpg", "ingredients.jpg")), (n, a) -> { }, () -> false);

        Food food = answer.created().getFirst();
        assertThat(foodService.photos(food)).extracting(photo -> photo.getOriginalName())
                .containsExactly("front.png", "ingredients.png", "label.png");

        // the main photo taken away: the next one is the main photo
        String front = food.getPhoto();
        food = foodService.removePhoto(food, front);
        assertThat(food.getPhotos()).hasSize(2);
        assertThat(foodService.photo(food).getOriginalName()).isEqualTo("ingredients.png");
    }

    @Test
    void getPhotoShowsTheModelAFoodsPhotoInTheNextMessage() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        Food food = new Food();
        food.setName(uniqueName("vitamin b"));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 0.0), null);
        food = foodService.addPhoto(food, "front.jpg", png());
        food = foodService.addPhoto(food, "ingredients.jpg", png());
        String id = String.valueOf(food.getId());

        llm.enqueue(MockLLMResponse.toolCall("food", "{\"id\": \"" + id + "\"}"),
                MockLLMResponse.toolCall("get_photo", "{\"food\": \"" + id + "\", \"number\": 2}"),
                MockLLMResponse.text("It holds methylcobalamin."));
        LLMChatMessage question = LLMChatMessage.of(LLMRole.USER, "Which B12 is in " + food.getName() + "?");
        assistantService.foodsFromPhotos(ai, List.of(question), (n, a) -> { }, () -> false);

        assertThat(llm.getCompletionRequests().get(1).getMessages("tool").getLast()).contains("Photos: 2");
        JsonArray messages = llm.getCompletionRequests().get(2).getBody().getAsJsonArray("messages");
        assertThat(messages.get(messages.size() - 2).getAsJsonObject().get("content").getAsString())
                .contains("Photo 2 of 2");
        JsonObject last = messages.get(messages.size() - 1).getAsJsonObject();
        assertThat(last.get("role").getAsString()).isEqualTo("user");
        assertThat(last.get("content").toString()).contains("image_url");

        // a model that takes no images is told so
        ai.setMultimodal(false);
        aiService.save(ai);
        llm.reset();
        llm.enqueue(MockLLMResponse.toolCall("get_photo", "{\"food\": \"" + id + "\"}"), MockLLMResponse.text("Sorry."));
        assistantService.foodsFromPhotos(ai, List.of(question), (n, a) -> { }, () -> false);
        assertThat(llm.getCompletionRequests().get(1).getMessages("tool").getLast()).contains("does not take images");
    }

    @Test
    void theFoodsPageAddsPhotosAndTakesThemAway() throws Exception {
        login();
        Food food = new Food();
        food.setName(uniqueName("fish oil"));
        food = foodService.save(food);
        FoodItemView view = new FoodItemView(food, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        view.photoForTest().pickForTest("front.png", png());
        view.photoForTest().pickForTest("label.png", png());
        assertThat(view.photoForTest().countForTest()).isEqualTo(2);
        view.saveForTest();
        Food saved = foodService.find(food.getId());
        assertThat(foodService.photos(saved)).extracting(photo -> photo.getOriginalName())
                .containsExactly("front.jpeg", "label.jpeg");

        // the main one taken away: the label is the main photo now
        view.photoForTest().removeForTest();
        view.saveForTest();
        saved = foodService.find(food.getId());
        assertThat(foodService.photos(saved)).extracting(photo -> photo.getOriginalName()).containsExactly("label.jpeg");
        assertThat(view.isDirty()).isFalse();
    }
}
