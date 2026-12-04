package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The dialog of logging from photos: a photo made small, the proposal shown, talked over, added to the diary; in the
 * Foods section, the foods created from labels listed and opened.
 */
class PhotoLogDialogTest extends PlatformUITestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);

    @Autowired
    private AIService aiService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    private static byte[] png(int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private void await(PhotoLogDialog dialog) throws Exception {
        for (int i = 0; i < 2000 && dialog.isWorking(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        MockVaadin.clientRoundtrip();
    }

    @Test
    void aPhotoIsMadeSmallAndTheProposalIsTalkedOverAndAdded() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        Food apple = new Food();
        apple.setName(uniqueName("apple"));
        apple = foodService.save(apple);
        foodService.setNutrients(apple, Map.of(Nutrient.ENERGY, 52.0), null);
        llm.enqueue(MockLLMResponse.toolCall("propose_entries", "{\"entries\": [{\"food\": \"" + apple.getId()
                        + "\", \"amount\": 150}]}"), MockLLMResponse.text("An apple."),
                MockLLMResponse.toolCall("propose_entries", "{\"entries\": [{\"food\": \"" + apple.getId()
                        + "\", \"amount\": 200}]}"), MockLLMResponse.text("A bigger one, then."));
        AtomicBoolean saved = new AtomicBoolean();
        PhotoLogDialog dialog = new PhotoLogDialog(DAY, null, () -> saved.set(true));
        dialog.open();

        dialog.proposeForTest(Map.of("apple.png", png(3000, 2000)), "an apple");
        await(dialog);
        assertThat(dialog.proposalForTest()).singleElement()
                .satisfies(entry -> assertThat(entry.amountText()).isEqualTo("150 g"));
        byte[] sent = dialog.conversationForTest().getFirst().getAttachments().getFirst().getData();
        BufferedImage image = ImageIO.read(new java.io.ByteArrayInputStream(sent));
        assertThat(Math.max(image.getWidth(), image.getHeight())).isEqualTo(PhotoLogDialog.MAX_SIDE);

        dialog.replyForTest("It was bigger.");
        await(dialog);
        llm.awaitCompletionRequests(4, Duration.ofSeconds(10));
        assertThat(dialog.proposalForTest()).singleElement()
                .satisfies(entry -> assertThat(entry.amountText()).isEqualTo("200 g"));
        assertThat(dialog.conversationForTest()).hasSize(4);

        dialog.acceptForTest();
        assertThat(saved).isTrue();
        assertThat(diaryService.findDay(DAY)).singleElement()
                .satisfies(entry -> assertThat(entry.getGrams()).isEqualTo(200.0));
    }

    @Test
    void theFoodsSectionListsTheCreatedFoodsAndOpensOne() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        String name = uniqueName("lentil chips");
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", \"values\": ["
                        + "{\"nutrient\": \"energy\", \"value\": 480}, {\"nutrient\": \"fat\", \"value\": 22}, "
                        + "{\"nutrient\": \"carbs\", \"value\": 55}, {\"nutrient\": \"protein\", \"value\": 14}]}}"),
                MockLLMResponse.text("Created it."));
        AtomicBoolean changed = new AtomicBoolean();
        AtomicReference<Food> opened = new AtomicReference<>();
        PhotoLogDialog dialog = new PhotoLogDialog(() -> changed.set(true), opened::set);
        dialog.open();

        dialog.proposeForTest(Map.of("label.png", png(400, 300)), "");
        await(dialog);

        assertThat(dialog.conversationForTest().getFirst().getContent()).isEqualTo(PhotoLogDialog.NO_FOODS_DESCRIPTION);
        assertThat(dialog.createdForTest()).singleElement().satisfies(food -> assertThat(food.getName()).isEqualTo(name));
        assertThat(llm.getCompletionRequests().getFirst().getRawBody()).doesNotContain("propose_entries");
        dialog.openCreatedForTest(dialog.createdForTest().getFirst());
        assertThat(changed).isTrue();
        assertThat(opened.get().getName()).isEqualTo(name);
        assertThat(dialog.isOpened()).isFalse();
    }
}
