package com.github.enerccio.nomd.ui.components.food;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryEntryDialog;
import com.github.enerccio.nomd.ui.workspace.parts.KitchenwarePart;
import com.github.enerccio.nomd.ui.workspace.parts.WeighingDialog;
import com.github.enerccio.nomd.ui.workspace.foods.FoodItemView;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A recipe in storage on the web: stored on its page with what is left and its use-by day, logged in the diary by
 * weighing what is left, hidden from the diary's search once expired, listed in the kitchenware, weighed in another
 * box with the calculator.
 */
class RecipeStorageUITest extends PlatformUITestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private SettingService settingService;

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    private Food recipe(String name) throws Exception {
        Food lentils = new Food();
        lentils.setName(uniqueName("lentils"));
        lentils = foodService.save(lentils);
        foodService.setNutrients(lentils, Map.of(Nutrient.ENERGY, 120.0), null);
        Food recipe = new Food();
        recipe.setName(uniqueName(name));
        recipe.setKind(FoodKind.RECIPE);
        recipe.setCookedWeight(1500.0);
        RecipeIngredient part = new RecipeIngredient();
        part.setFood(lentils);
        part.setAmount(1500.0);
        return foodEditService.saveRecipe(recipe, List.of(part)).food();
    }

    @Test
    void aRecipeIsStoredOnItsPageAndLoggedByWeighingWhatIsLeft() throws Exception {
        login();
        Food dal = recipe("dal");
        RecipeStorage storage = new RecipeStorage(dal).create();
        UI.getCurrent().add(storage);
        assertThat(storage.storageForTest()).isNull();

        storage.storeForTest();
        assertThat(storage.storageForTest()).isNotNull();
        assertThat(storage.statusForTest()).contains("1,500 g left").contains("not set");
        storage.keepForForTest(3);
        assertThat(storage.storageForTest().getKeepForDays()).isEqualTo(3);
        assertThat(storage.statusForTest()).contains("use by");
        assertThat(storage.expiredForTest()).isFalse();

        // in a box of 250 g, its lid 50 g: the scale shows 1300 with the lid, so 1000 g are left and 500 g eaten
        Cookware box = cookwareService.savePiece(cookwareService.fromWeights(uniqueName("box"), 250.0, 300.0, null),
                null, null);
        batchService.change(storage.storageForTest(), box, null, null, 3);
        DiaryEntryDialog dialog = new DiaryEntryDialog(today(), "Dinner", null, false, () -> { });
        UI.getCurrent().add(dialog);
        dialog.enterForTest(dal, 100, Food.GRAMS);
        assertThat(dialog.storageLineForTest()).contains("Fridge").contains(box.getName()).contains("1,500 g left");
        dialog.remainingForTest(1300, true);
        assertThat(dialog.weightForTest()).isEqualTo("Left 1,000 g, so 500 g eaten");
        dialog.saveForTest();
        DiaryEntry logged = diaryService.findDay(today()).stream()
                .filter(e -> e.getFood().getId().equals(dal.getId())).findFirst().orElseThrow();
        assertThat(logged.getGrams()).isCloseTo(500.0, within(1e-9));
        storage.reload();
        assertThat(storage.statusForTest()).contains("1,000 g left");
    }

    /** The checkbox on the recipe's page: without storing it first, and what is stored follows it. */
    @Test
    void aRecipeIsMarkedEatenUpOnItsPage() throws Exception {
        login();
        Food soup = recipe("soup");
        FoodItemView view = new FoodItemView(soup, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        assertThat(view.eatenUpForTest().getValue()).isFalse();
        com.github.mvysny.kaributesting.v10.LocatorJ._setValue(view.eatenUpForTest(), true);
        assertThat(batchService.eatenUpRecipes()).contains(soup.getId());
        assertThat(view.storageForTest().storageForTest()).isNull();
        com.github.mvysny.kaributesting.v10.LocatorJ._setValue(view.eatenUpForTest(), false);
        assertThat(batchService.eatenUpRecipes()).doesNotContain(soup.getId());
        assertThat(batchService.findByRecipe(soup)).isEmpty();

        // stored: marking closes it, taking the mark off opens it again, storing it anew takes the mark off
        view.storageForTest().storeForTest();
        Long stored = view.storageForTest().storageForTest().getId();
        com.github.mvysny.kaributesting.v10.LocatorJ._setValue(view.eatenUpForTest(), true);
        assertThat(view.storageForTest().storageForTest()).isNull();
        com.github.mvysny.kaributesting.v10.LocatorJ._setValue(view.eatenUpForTest(), false);
        assertThat(view.storageForTest().storageForTest().getId()).isEqualTo(stored);
        com.github.mvysny.kaributesting.v10.LocatorJ._setValue(view.eatenUpForTest(), true);
        view.storageForTest().storeForTest();
        assertThat(view.eatenUpForTest().getValue()).isFalse();
        assertThat(view.isDirty()).isFalse();
    }

    @Test
    void anExpiredRecipeIsHiddenFromTheDiaryUnlessAskedForAndListedInTheKitchen() throws Exception {
        login();
        Food stew = recipe("stew");
        Batch batch = batchService.change(batchService.store(stew, today().minusDays(6)), null, null, null, 4);
        assertThat(batchService.isExpired(batch)).isTrue();

        DiaryEntryDialog dialog = new DiaryEntryDialog(today(), null, null, false, () -> { });
        UI.getCurrent().add(dialog);
        assertThat(dialog.searchForTest(stew.getName(), false)).extracting(Food::getId).doesNotContain(stew.getId());
        assertThat(dialog.searchForTest(stew.getName(), true)).extracting(Food::getId).contains(stew.getId());
        dialog.enterForTest(stew, 100, Food.GRAMS);
        assertThat(dialog.storageLineForTest()).contains("Past its use-by day");
        assertThat(dialog.expiredForTest()).isTrue();

        KitchenwarePart part = new KitchenwarePart(null);
        UI.getCurrent().add(part.create());
        assertThat(part.storedForTest()).extracting(b -> b.getRecipe().getId()).contains(stew.getId());

        // moved into a glass box (500 g) and weighed there with the calculator: 700 g left
        Cookware glass = cookwareService.savePiece(cookwareService.fromWeights(uniqueName("glass"), 500.0, null, null),
                null, null);
        WeighingDialog weighing = new WeighingDialog(() -> { });
        UI.getCurrent().add(weighing);
        weighing.weighForTest(glass, 1200, false);
        assertThat(weighing.resultForTest()).isEqualTo("The food weighs 700 g");
        weighing.setLeftForTest(batch);
        Batch moved = batchService.storage(stew);
        assertThat(moved.getCookware().getId()).isEqualTo(glass.getId());
        assertThat(batchService.remaining(moved)).isEqualTo(700.0);
    }
}
