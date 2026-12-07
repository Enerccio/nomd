package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The users' own descriptions of foods: of any food they see, theirs only, given to the model with the food. */
class FoodDescriptionTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);

    @Autowired
    private FoodDescriptionService descriptionService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryAssistantService assistantService;

    private Food shared(String name) throws Exception {
        loginAdmin();
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setSource("usda-test");
        food.setSourceId(UUID.randomUUID().toString());
        food = foodService.saveShared(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 350.0), null);
        return food;
    }

    @Test
    void aSharedFoodsDescriptionIsTheUsersOwnAndTheModelSeesIt() throws Exception {
        Food onion = shared("onion");
        login();
        descriptionService.setDescription(onion, "  dried onion flakes  ");
        assertThat(descriptionService.describe(onion)).isEqualTo("dried onion flakes");
        assertThat(descriptionService.all()).containsEntry(onion.getUuid(), "dried onion flakes");

        diaryService.log(DAY, onion, 10, null, "Lunch");
        assertThat(assistantService.data(DAY, List.of()).getDayOverview())
                .contains("the user describes it: dried onion flakes");

        AI ai = createAI();
        llm.reply("Fine.");
        assistantService.evaluate(ai, DAY, List.of(), (n, a) -> { }, () -> false);
        assertThat(llm.lastCompletionRequest().getMessages("system").getFirst())
                .contains("the user describes it: dried onion flakes");

        // another user does not see it
        loginAdmin();
        assertThat(descriptionService.describe(onion)).isNull();
    }

    @Test
    void blankRemovesItACopyKeepsItAndItIsCut() throws Exception {
        login();
        Food bar = new Food();
        bar.setName(uniqueName("bar"));
        bar = foodEditService.save(bar, Map.of(Nutrient.ENERGY, 400.0)).food();
        descriptionService.setDescription(bar, "x".repeat(FoodDescriptionService.MAX_LENGTH + 20));
        assertThat(descriptionService.describe(bar)).hasSize(FoodDescriptionService.MAX_LENGTH);

        descriptionService.setDescription(bar, "a protein bar with nuts");
        Food copy = foodEditService.duplicate(bar, uniqueName("bar copy"));
        assertThat(descriptionService.describe(copy)).isEqualTo("a protein bar with nuts");

        descriptionService.setDescription(bar, " ");
        assertThat(descriptionService.describe(bar)).isNull();
        assertThat(descriptionService.describe(copy)).isEqualTo("a protein bar with nuts");
    }

    @Test
    void anotherUsersFoodCannotBeDescribed() throws Exception {
        login();
        Food mine = new Food();
        mine.setName(uniqueName("mine"));
        Food saved = foodEditService.save(mine, Map.of(Nutrient.ENERGY, 100.0)).food();
        login();
        assertThatThrownBy(() -> descriptionService.setDescription(saved, "not mine"))
                .isInstanceOf(SecurityException.class);
    }
}
