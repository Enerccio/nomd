package com.github.enerccio.nomd.ui.workspace.sharing;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.FoodShareService;
import com.github.enerccio.nomd.ui.workspace.parts.SharingPart;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The dialogs a food or a meal is offered and accepted in, and the badge of the offers waiting. */
class SharingUITest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodShareService shareService;

    @Autowired
    private DiaryEntryService diaryService;

    @Test
    void aFoodAndAMealAreOfferedAndAccepted() throws Exception {
        User cook = createUser();
        User guest = createUser();
        loginAs(cook);
        Food food = new Food();
        food.setName(uniqueName("dumplings"));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 200.0), null);
        ShareDialog dialog = new ShareDialog(food);
        dialog.open();
        dialog.offerForTest("nobody at all", "");
        assertThat(dialog.isRefusedForTest()).isTrue();
        assertThat(dialog.isOpened()).isTrue();
        dialog.offerForTest(guest.getLogin(), "For you");
        assertThat(dialog.isOpened()).isFalse();
        DiaryEntry entry = diaryService.log(LocalDate.of(2026, 5, 4), food, 150, null, "Lunch");
        new ShareDialog(List.of(entry)).offerForTest(guest.getLogin(), "");

        loginAs(guest);
        SharingPart part = new SharingPart();
        UI.getCurrent().add(part.create());
        assertThat(part.getBadge().isVisible()).isTrue();
        assertThat(part.getBadge().getElement().getText()).isEqualTo("2");
        // the meal is the newest; the food is copied with it, the food offered is then an update of that copy
        int[] answered = {0};
        new OfferDialog(shareService.received().getFirst(), () -> answered[0]++).acceptForTest(false);
        assertThat(foodService.findAllForUser()).hasSize(1);
        new OfferDialog(shareService.received().getFirst(), () -> answered[0]++).acceptForTest(true);
        assertThat(foodService.findAllForUser()).hasSize(1);
        assertThat(answered[0]).isEqualTo(2);
        part.refresh();
        assertThat(part.getBadge().isVisible()).isFalse();
    }
}
