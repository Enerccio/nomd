package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * A recipe in storage: what is left (the diary takes from it, a weighing logs the difference), how long it keeps, and
 * the language model's gauge of it.
 */
class StorageTest extends NomdTestBase {

    @Autowired
    private BatchService batchService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private SettingService settingService;

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    /** A recipe of 1000 g of a food cooked to {@code cooked} grams. */
    private Food recipe(String name, Double cooked) throws Exception {
        Food rice = new Food();
        rice.setName(uniqueName("rice"));
        rice = foodService.save(rice);
        foodService.setNutrients(rice, Map.of(Nutrient.ENERGY, 130.0), null);
        Food recipe = new Food();
        recipe.setName(uniqueName(name));
        recipe.setKind(FoodKind.RECIPE);
        recipe.setCookedWeight(cooked);
        RecipeIngredient part = new RecipeIngredient();
        part.setFood(rice);
        part.setAmount(1000.0);
        return foodEditService.saveRecipe(recipe, List.of(part)).food();
    }

    private Cookware box() throws Exception {
        return cookwareService.savePiece(cookwareService.fromWeights(uniqueName("blue box"), 300.0, 380.0, null),
                null, null);
    }

    @Test
    void theDiaryTakesFromAStoredRecipeAndAWeighingLogsTheDifference() throws Exception {
        login();
        Food risotto = recipe("risotto", 1200.0);
        // 200 g eaten before it was stored: what is stored is the rest
        diaryService.log(today(), risotto, 200, null, "Lunch");
        Batch storage = batchService.store(risotto, null);
        assertThat(batchService.storage(risotto).getId()).isEqualTo(storage.getId());
        assertThat(storage.getCookedOn()).isEqualTo(today());
        assertThat(storage.getPlace()).isEqualTo(StoragePlace.FRIDGE);
        assertThat(batchService.remaining(storage)).isEqualTo(1000.0);
        // storing again keeps the one storage
        assertThat(batchService.store(risotto, null).getId()).isEqualTo(storage.getId());

        // an entry of it is taken from it, a planned one not yet, a deleted one goes back
        DiaryEntry dinner = diaryService.log(today(), risotto, 150, null, "Dinner");
        assertThat(dinner.getBatch().getId()).isEqualTo(storage.getId());
        DiaryEntry plan = diaryService.add(today().plusDays(1), risotto, 300, null, "Lunch", null);
        assertThat(plan.isPlanned()).isTrue();
        assertThat(batchService.remaining(storage)).isCloseTo(850.0, within(1e-9));
        DiaryEntry mistake = diaryService.log(today(), risotto, 100, null, "Dinner");
        assertThat(batchService.remaining(storage)).isCloseTo(750.0, within(1e-9));
        diaryService.remove(List.of(mistake));
        assertThat(batchService.remaining(storage)).isCloseTo(850.0, within(1e-9));

        // in a box (300 g, its lid 80 g): the scale with the box and lid shows 1080, so 700 g are left: 150 g eaten
        storage = batchService.change(storage, box(), StoragePlace.FRIDGE, null, 4);
        DiaryEntry weighed = batchService.logRemaining(today(), storage, 1080, true, "Snacks", "21:00");
        assertThat(weighed.getGrams()).isCloseTo(150.0, within(1e-9));
        assertThat(weighed.getMealGroup()).isEqualTo("Snacks");
        assertThat(weighed.getFood().getId()).isEqualTo(risotto.getId());
        assertThat(batchService.remaining(storage)).isCloseTo(700.0, within(1e-9));
        // more left than there was is no eating
        Batch stored = storage;
        assertThatThrownBy(() -> batchService.logRemaining(today(), stored, 1200, true, null, null))
                .isInstanceOf(IllegalArgumentException.class);

        // moved into another box and weighed there: what is left is reset, nothing logged
        Cookware other = cookwareService.savePiece(cookwareService.fromWeights(uniqueName("glass box"), 500.0, null,
                null), null, null);
        storage = batchService.weigh(storage, 1100, false, other);
        assertThat(storage.getCookware().getId()).isEqualTo(other.getId());
        assertThat(batchService.remaining(storage)).isCloseTo(600.0, within(1e-9));
        assertThat(diaryService.findDays(today(), today().plusDays(1))).hasSize(4);

        // eaten up: no storage any more, the next entry is no batch's
        batchService.close(storage, BatchStatus.FINISHED, null);
        assertThat(batchService.storage(risotto)).isNull();
        assertThat(diaryService.log(today(), risotto, 50, null, "Dinner").getBatch()).isNull();
    }

    @Test
    void anExpiredEatenUpOrThrownAwayRecipeIsHiddenFromTheDiary() throws Exception {
        login();
        Food fresh = recipe("soup", null);
        Food old = recipe("stew", null);
        Food binned = recipe("curry", null);
        Food untouched = recipe("salad", null);
        Food eaten = recipe("goulash", null);
        Food again = recipe("chili", null);
        batchService.close(batchService.store(eaten, null), BatchStatus.FINISHED, null);
        // eaten up, then cooked and stored again: the new storage decides
        batchService.close(batchService.store(again, today().minusDays(3)), BatchStatus.FINISHED, null);
        batchService.store(again, null);
        batchService.change(batchService.store(fresh, today().minusDays(2)), null, null, null, 4);
        Batch stew = batchService.change(batchService.store(old, today().minusDays(5)), null, null, null, 4);
        batchService.close(batchService.store(binned, null), BatchStatus.DISCARDED, null);

        assertThat(stew.getUseBy()).isEqualTo(today().minusDays(1));
        assertThat(batchService.isExpired(stew)).isTrue();
        assertThat(batchService.isExpired(batchService.storage(fresh))).isFalse();
        assertThat(batchService.hiddenRecipes()).contains(old.getId(), binned.getId(), eaten.getId())
                .doesNotContain(fresh.getId(), untouched.getId(), again.getId());
        assertThat(batchService.eatenUpRecipes()).contains(eaten.getId())
                .doesNotContain(binned.getId(), old.getId(), again.getId());
        // not weighed after cooking: what is left is the raw weight
        assertThat(batchService.remaining(stew)).isEqualTo(1000.0);
    }

    @Test
    void theModelGaugesHowLongItKeeps() throws Exception {
        login();
        AI ai = createAI();
        Food risotto = recipe("risotto", 1200.0);
        llm.enqueue(MockLLMResponse.text("Did it go into the fridge within two hours of cooking?"),
                MockLLMResponse.toolCall("set_keeps_for", "{\"days\": 90, \"place\": \"freezer\", \"reason\": "
                        + "\"Frozen at once, it keeps for quality about three months.\"}"),
                MockLLMResponse.text("It keeps **90 days** in the freezer."));

        DiaryAssistantService.StorageAnswer first = assistantService.gaugeStorage(ai, risotto,
                List.of(LLMChatMessage.of(LLMRole.USER, "How long does it keep?")), (n, a) -> { }, () -> false);
        assertThat(first.text()).contains("fridge within two hours");
        // the recipe is stored to be gauged
        assertThat(first.storage().getKeepForDays()).isNull();
        String system = llm.getCompletionRequests().getFirst().getMessages("system").getFirst();
        assertThat(system).contains(risotto.getName()).contains("Ingredients").contains("Made on " + today())
                .contains("not set yet").doesNotContain("{{");

        DiaryAssistantService.StorageAnswer second = assistantService.gaugeStorage(ai, risotto, List.of(
                LLMChatMessage.of(LLMRole.USER, "How long does it keep?"),
                LLMChatMessage.of(LLMRole.ASSISTANT, first.text()),
                LLMChatMessage.of(LLMRole.USER, "Yes, and I froze it right away.")), (n, a) -> { }, () -> false);
        assertThat(second.text()).contains("90 days");
        Batch storage = second.storage();
        assertThat(storage.getKeepForDays()).isEqualTo(90);
        assertThat(storage.getPlace()).isEqualTo(StoragePlace.FREEZER);
        assertThat(storage.getKeepForNote()).contains("three months");
        assertThat(storage.getUseBy()).isEqualTo(today().plusDays(90));
        List<MockLLMRequest> requests = llm.getCompletionRequests();
        assertThat(requests.getLast().getLastMessage().content()).contains("Set: keeps 90 days").contains("freezer");
    }
}
