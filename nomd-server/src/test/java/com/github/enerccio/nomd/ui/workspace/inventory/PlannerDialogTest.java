package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Anchor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.github.mvysny.kaributesting.v10.LocatorJ._click;
import static com.github.mvysny.kaributesting.v10.LocatorJ._find;
import static com.github.mvysny.kaributesting.v10.LocatorJ._get;
import static com.github.mvysny.kaributesting.v10.LocatorJ._setValue;
import static org.assertj.core.api.Assertions.assertThat;

/** The cooking planner's dialog: asked with answers to tap, a card that is changed and confirmed, taken up again later. */
class PlannerDialogTest extends PlatformUITestBase {

    @Autowired
    private StockService stockService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private RecipePlanService planService;
    @Autowired
    private SettingService settingService;

    private Food food(String name, double kcal) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, kcal), null);
        return food;
    }

    private static PlannerDialog open(List<Food> opened) {
        PlannerDialog dialog = new PlannerDialog(opened == null ? null : opened::add, () -> { });
        dialog.open();
        MockVaadin.clientRoundtrip();
        return dialog;
    }

    private static void await(PlannerDialog dialog) throws Exception {
        for (int i = 0; i < 1000 && dialog.isWorking(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        assertThat(dialog.isWorking()).isFalse();
    }

    @Test
    void aDishIsAskedForChangedAndConfirmed() throws Exception {
        login();
        createAI();
        Food beef = food("beef", 200);
        Food tortilla = food("tortilla", 300);
        stockService.add(NewLot.of(beef, StockUnit.GRAMS, 500.0, null));
        List<Food> opened = new ArrayList<>();
        PlannerDialog dialog = open(opened);
        // where the user shops is asked once
        ComboBox<String> country = _get(dialog, ComboBox.class, spec -> spec.withLabel("Where do you shop?"));
        _setValue(country, "SK");
        _click(_get(dialog, Button.class, spec -> spec.withText("Save")));
        assertThat(settingService.getOrCreate(UserSetting.class).getCountry()).isEqualTo("SK");
        assertThat(_find(dialog, ComboBox.class)).isEmpty();

        llm.enqueue(MockLLMResponse.toolCall("ask_user", """
                        {"questions": [{"question": "What meat?", "choices": [{"text": "Beef"}, {"text": "Pork"}]},
                          {"question": "For how many?", "choices": [{"text": "Two"}, {"text": "Four"}]}]}"""),
                MockLLMResponse.text("Two questions."));
        dialog.sayForTest("Tacos");
        await(dialog);
        _click(_get(dialog, Button.class, spec -> spec.withText("Beef")));
        _click(_get(dialog, Button.class, spec -> spec.withText("Two")));
        _click(_get(dialog, Button.class, spec -> spec.withText("Four")));
        String name = uniqueName("Tacos");
        llm.enqueue(MockLLMResponse.toolCall("propose_dish", """
                        {"name": "%s", "servings": 4, "steps": "1. Fry.", "writtenBy": "user", "ingredients": [
                          {"food": "%s", "amount": 400}, {"food": "%s", "amount": 200, "insteadOf": "corn tortillas",
                           "effect": "softer"}]}""".formatted(name, beef.getId(), tortilla.getId())),
                MockLLMResponse.text("On the card."));
        _click(_get(dialog, Button.class, spec -> spec.withText("Send")));
        await(dialog);
        assertThat(llm.getCompletionRequests().get(2).getMessages("user").getLast()).contains("What meat? Beef")
                .contains("For how many? Four").doesNotContain("Two\n");
        PlannerDishCard card = dialog.cardsForTest().getFirst();
        assertThat(card.textForTest()).contains(name).contains("1 portion: 350").contains("At home")
                .contains(beef.getName() + " 400 g").contains("To buy")
                .contains(tortilla.getName() + " instead of corn tortillas: softer");

        // closed and opened again it is still there
        dialog.close();
        dialog = open(opened);
        assertThat(dialog.cardsForTest()).hasSize(1);
        dialog.cardsForTest().getFirst().confirmForTest(true, true);
        assertThat(dialog.isOpened()).isFalse();
        assertThat(opened).singleElement().satisfies(food -> assertThat(food.getName()).isEqualTo(name));
        assertThat(planService.open()).hasSize(1);
        // nothing is open any more: the next one begins anew, the earlier is a click away
        dialog = open(null);
        assertThat(dialog.idForTest()).isNull();
        assertThat(_get(dialog, Button.class, spec -> spec.withAttribute("aria-label", "Earlier conversations")).isVisible())
                .isTrue();
    }

    @Test
    void anAnswerThatFailedIsAskedAgain() throws Exception {
        login();
        createAI();
        PlannerDialog dialog = open(null);
        dialog.sayForTest("Pancakes");
        await(dialog);
        llm.reset();
        llm.enqueue(MockLLMResponse.text("Which ones? <b>"));
        _click(_get(dialog, Button.class, spec -> spec.withText("Ask again")));
        await(dialog);
        assertThat(_find(dialog, Button.class, spec -> spec.withText("Ask again"))).isEmpty();
    }

    @Test
    void aPageIsCalledByItsSite() {
        Anchor link = PlannerDialog.page("https://www.example.org/recipes/tacos?x=1");
        assertThat(link.getText()).isEqualTo("example.org");
        assertThat(link.getHref()).isEqualTo("https://www.example.org/recipes/tacos?x=1");
    }

    @Test
    void withoutAModelItSaysSo() throws Exception {
        login();
        PlannerDialog dialog = open(null);
        assertThat(dialog.getElement().getTextRecursively()).contains("No model to ask");
    }
}
