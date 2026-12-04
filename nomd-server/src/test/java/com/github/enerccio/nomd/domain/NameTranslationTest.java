package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.exercise.Activity;
import com.github.enerccio.nomd.domain.exercise.ActivityCatalog;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NameTranslationService;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Translating the names of a food database and of the activities with the model chosen for it: what is sent, what is
 * kept, the cached copies, and who may do it.
 */
class NameTranslationTest extends NomdTestBase {

    @Autowired
    private NameTranslationService translationService;

    @Autowired
    private ReferenceStore referenceStore;

    @Autowired
    private FoodService foodService;

    @Autowired
    private ActivityCatalog activityCatalog;

    @TempDir
    Path folder;

    @AfterEach
    void noActivities() {
        activityCatalog.setFile(null);
    }

    /** Answers every request with the numbered names of its last message, each prefixed with "SK ". */
    private void translateWithPrefix() {
        llm.respondWith(request -> MockLLMResponse.text(answer(request)));
    }

    private static String answer(MockLLMRequest request) {
        JsonArray names = new JsonArray();
        for (String line : request.getLastMessage().content().split("\n")) {
            int dot = line.indexOf(". ");
            JsonObject item = new JsonObject();
            item.addProperty("number", Integer.parseInt(line.substring(0, dot)));
            item.addProperty("name", "SK " + line.substring(dot + 2));
            names.add(item);
        }
        JsonObject json = new JsonObject();
        json.add("names", names);
        return json.toString();
    }

    private String database(int foods) throws Exception {
        String prefix = uniqueName("Testfood");
        try (ReferenceStore.Writer writer = referenceStore.create(FoodDatabase.FINELI.getSource())) {
            for (int i = 0; i < foods; i++) {
                writer.add(new ImportedFood(FoodDatabase.FINELI.getSource(), "T" + i, prefix + " " + i, List.of(), null,
                        null, List.of(), Map.of(Nutrient.ENERGY, 40.0 + i)));
            }
            writer.commit();
        }
        return prefix;
    }

    @Test
    void aDatabaseIsTranslatedInChunksAndItsCachedFoodsFollow() throws Exception {
        loginAdmin();
        AI ai = createAI();
        translationService.setModel(ai);
        String prefix = database(NameTranslationService.CHUNK + 5);
        Food cached = foodService.findBySource(FoodDatabase.FINELI.getSource(), "T1");
        assertThat(cached.getId()).isNotNull();
        translateWithPrefix();
        List<int[]> progress = new ArrayList<>();

        NameTranslationService.Result result = translationService.translateFoods(FoodDatabase.FINELI, "sk",
                (done, total) -> progress.add(new int[]{done, total}), () -> false);

        assertThat(result.translated()).isEqualTo(NameTranslationService.CHUNK + 5);
        assertThat(result.failed()).isZero();
        assertThat(llm.getCompletionRequests()).hasSize(2);
        MockLLMRequest first = llm.getCompletionRequests().getFirst();
        assertThat(first.getMessages("system").getFirst()).contains("into Slovak");
        assertThat(first.getLastMessage().content()).startsWith("0. " + prefix + " 0\n1. " + prefix + " 1");
        // only the numbered names are sent
        assertThat(first.getLastMessage().content().split("\n")).hasSize(NameTranslationService.CHUNK)
                .allMatch(line -> line.matches("\\d+\\. " + java.util.regex.Pattern.quote(prefix) + " \\d+"));
        assertThat(progress.getLast()).containsExactly(NameTranslationService.CHUNK + 5, NameTranslationService.CHUNK + 5);
        assertThat(translationService.counts(FoodDatabase.FINELI)).containsEntry("sk", (long) NameTranslationService.CHUNK + 5);
        assertThat(translationService.language()).isEqualTo("sk");

        Food again = foodService.findVisible(cached.getUuid());
        assertThat(again.getName()).isEqualTo(prefix + " 1");
        assertThat(again.displayName("sk")).isEqualTo("SK " + prefix + " 1");
        assertThat(again.displayName("cs")).isEqualTo(prefix + " 1");
        // the reference food not cached yet carries the name too, and is found by it
        assertThat(foodService.findReference(FoodDatabase.FINELI.getSource(), "T7").displayName("sk"))
                .isEqualTo("SK " + prefix + " 7");

        // nothing left: no request
        int requests = llm.getCompletionRequests().size();
        assertThat(translationService.translateFoods(FoodDatabase.FINELI, "sk", null, null).translated()).isZero();
        assertThat(llm.getCompletionRequests()).hasSize(requests);
    }

    @Test
    void namesTheModelLeftOutAreTriedAgainNextTime() throws Exception {
        loginAdmin();
        translationService.setModel(createAI());
        database(3);
        // the model answers only the first name, and a number that was not asked
        llm.reply("{\"names\": [{\"number\": 0, \"name\": \"Prvé\"}, {\"number\": 9, \"name\": \"Navyše\"}]}");

        NameTranslationService.Result result = translationService.translateFoods(FoodDatabase.FINELI, "sk", null, null);

        assertThat(result.translated()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(2);
        assertThat(referenceStore.untranslated(FoodDatabase.FINELI.getSource(), "sk", 0, 10)).hasSize(2);
    }

    @Test
    void activitiesAreTranslatedByTheirTexts() throws Exception {
        loginAdmin();
        translationService.setModel(createAI());
        activityCatalog.setFile(folder.resolve("activities.json"));
        activityCatalog.store(List.of(
                new Activity("90001", "Rowing", 4.0, "Rowing, easy pace"),
                new Activity("90002", "Rowing", 8.0, "Rowing, vigorous pace"),
                new Activity("90010", "Walking", 3.0, "Walking the dog")));
        translateWithPrefix();

        NameTranslationService.Result result = translationService.translateActivities("sk", null, null);

        // Rowing (family and heading), easy pace, vigorous pace, Walking, Walking the dog
        assertThat(result.translated()).isEqualTo(5);
        assertThat(translationService.activityCounts("sk")).containsExactly(5, 5);
        Activity easy = activityCatalog.find("90001");
        assertThat(activityCatalog.describe(easy, "sk")).isEqualTo("SK Rowing, SK easy pace");
        assertThat(activityCatalog.describe(activityCatalog.find("90010"), "sk")).isEqualTo("SK Walking the dog");
        assertThat(activityCatalog.describe(easy, "cs")).isEqualTo("Rowing, easy pace");
        ActivityCatalog.Family rowing = activityCatalog.familyOf(easy);
        assertThat(activityCatalog.matches(rowing, "sk vigorous", "sk")).isTrue();
    }

    @Test
    void onlyAdministratorsTranslateWithAChosenModelAndNotBrandedProducts() throws Exception {
        loginAdmin();
        translationService.setModel(null);
        database(1);
        assertThatThrownBy(() -> translationService.translateFoods(FoodDatabase.FINELI, "sk", null, null))
                .isInstanceOf(IllegalStateException.class);
        translationService.setModel(createAI());
        assertThatThrownBy(() -> translationService.translateFoods(FoodDatabase.OPEN_FOOD_FACTS, "sk", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> translationService.translateFoods(FoodDatabase.FINELI, "not a language", null, null))
                .isInstanceOf(IllegalArgumentException.class);

        loginAs(createUser(uniqueName("user"), DEFAULT_PASSWORD, false));
        assertThatThrownBy(() -> translationService.translateFoods(FoodDatabase.FINELI, "sk", null, null))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> translationService.setModel(null)).isInstanceOf(SecurityException.class);
    }
}
