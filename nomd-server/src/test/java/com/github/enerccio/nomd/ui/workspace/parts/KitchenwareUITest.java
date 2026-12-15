package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.ui.components.food.RecipeIngredients;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The kitchenware: a piece saved with its photo and listed, one read from photos by the language model, and a recipe
 * weighed in a container (its weight taken off the final weight).
 */
class KitchenwareUITest extends PlatformUITestBase {

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private AIService aiService;

    private static byte[] png(int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void aPieceIsSavedWithItsPhotoAndListed() throws Exception {
        login();
        KitchenwarePart part = new KitchenwarePart(null);
        UI.getCurrent().add(part.create());
        assertThat(part.piecesForTest()).isEmpty();

        part.editForTest(new Cookware());
        part.saveForTest("Blue box", 210.0, 35.0, png(40, 30));

        assertThat(part.piecesForTest()).singleElement().satisfies(piece -> {
            assertThat(piece.getName()).isEqualTo("Blue box");
            assertThat(piece.getEmptyWeight()).isEqualTo(210.0);
            assertThat(piece.getLidWeight()).isEqualTo(35.0);
            assertThat(cookwareService.photo(piece)).isNotNull();
        });
        // a second photo (the lid on) is added to the first, which stays the main one; one taken off goes
        Cookware box = part.piecesForTest().getFirst();
        String first = box.getPhoto();
        part.editForTest(box);
        part.saveForTest("Blue box", 210.0, 35.0, png(30, 40));
        box = cookwareService.findForUser(box.getUuid());
        assertThat(box.getPhotos()).hasSize(2).first().isEqualTo(first);
        assertThat(cookwareService.photos(box)).hasSize(2);
        box = cookwareService.removePhoto(box, first);
        assertThat(box.getPhotos()).hasSize(1).doesNotContain(first);
        assertThat(box.getPhoto()).isEqualTo(box.getPhotos().getFirst());
        // without a name nothing is saved
        part.editForTest(new Cookware());
        part.saveForTest(" ", 100.0, null, null);
        assertThat(part.piecesForTest()).hasSize(1);
        assertThatThrownBy(() -> {
            Cookware negative = new Cookware();
            negative.setName("Pot");
            negative.setEmptyWeight(-1.0);
            cookwareService.savePiece(negative, null, null);
        }).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void weightsReadWithAndWithoutTheLidGiveTheLidsWeight() {
        Cookware pan = cookwareService.fromWeights("Pan", 929.0, 1660.0, null);
        assertThat(pan.getEmptyWeight()).isEqualTo(929.0);
        assertThat(pan.getLidWeight()).isEqualTo(731.0);
        Cookware fromLid = cookwareService.fromWeights("Pot", null, 1500.0, 400.0);
        assertThat(fromLid.getEmptyWeight()).isEqualTo(1100.0);
        Cookware bowl = cookwareService.fromWeights("Bowl", 174.0, null, null);
        assertThat(bowl.getLidWeight()).isNull();
    }

    @Test
    void theModelSavesAPieceFromPhotosWithTheFirstPhoto() throws Exception {
        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        String name = uniqueName("Roasting pan");
        llm.enqueue(MockLLMResponse.toolCall("save_cookware", "{\"name\": \"" + name
                + "\", \"withoutLid\": 929, \"withLid\": 1660}"), MockLLMResponse.text("Saved the pan."));
        AtomicReference<List<Cookware>> saved = new AtomicReference<>();
        KitchenwarePhotoDialog dialog = new KitchenwarePhotoDialog(saved::set);
        dialog.open();

        dialog.readForTest(Map.of("pan.png", png(400, 300)), "with lid 1660, without 929");
        for (int i = 0; i < 2000 && dialog.isWorking(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        MockVaadin.clientRoundtrip();

        assertThat(saved.get()).singleElement().satisfies(piece -> {
            assertThat(piece.getName()).isEqualTo(name);
            assertThat(piece.getEmptyWeight()).isEqualTo(929.0);
            assertThat(piece.getLidWeight()).isEqualTo(731.0);
            assertThat(cookwareService.photo(piece)).isNotNull();
        });
        assertThat(llm.getCompletionRequests().getFirst().getRawBody()).contains("save_cookware");
        assertThat(dialog.isOpened()).isFalse();
    }

    @Test
    void aRecipeWeighedInAContainerSavesTheFoodsWeight() throws Exception {
        login();
        Cookware pan = cookwareService.savePiece(cookwareService.fromWeights("Pan", 929.0, 1660.0, null), null, null);
        RecipeIngredients ingredients = new RecipeIngredients(true).create();
        UI.getCurrent().add(ingredients);
        Food recipe = new Food();
        recipe.setName("Stew");
        ingredients.show(recipe, List.of(), 1200.0, false);
        assertThat(ingredients.getCookedWeight()).isEqualTo(1200.0);

        ingredients.weighInForTest(pan, 2000, true);
        assertThat(ingredients.getCookedWeight()).isEqualTo(340.0);
        ingredients.weighInForTest(pan, 2000, false);
        assertThat(ingredients.getCookedWeight()).isEqualTo(1071.0);
        assertThat(ingredients.isChanged()).isTrue();

        // shown again (as after saving), the container is gone and the weight is the food's
        ingredients.show(recipe, List.of(), 1071.0, false);
        assertThat(ingredients.getCookedWeight()).isEqualTo(1071.0);
        assertThat(ingredients.isChanged()).isFalse();
    }
}
