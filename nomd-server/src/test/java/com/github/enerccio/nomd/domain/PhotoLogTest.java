package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

/**
 * Logging from photos: the photos go to the model, its proposal is checked against the foods, then logged; a food
 * missing from the databases is created from its label, here and in the Foods section.
 */
class PhotoLogTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.OwnNutrientService ownNutrientService;

    private Food bread() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("rye bread"));
        food.setPortions(List.of(new Portion("slice", "slice", 30.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 250.0, Nutrient.PROTEIN, 8.0), null);
        return food;
    }

    private static LLMChatMessage photo(String text) {
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, text);
        message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", "plate.jpg", new byte[]{1, 2, 3}));
        return message;
    }

    private static String propose(String entries) {
        return "{\"entries\": [" + entries + "]}";
    }

    @Test
    void thePhotosGoToTheModelAndItsProposalIsTheFoodsValuesForTheAmount() throws Exception {
        login();
        AI ai = createAI();
        Food bread = bread();
        llm.enqueue(MockLLMResponse.toolCall("search_foods", "{\"query\": \"rye bread\"}"),
                MockLLMResponse.toolCall("propose_entries", propose("{\"food\": \"" + bread.getId()
                        + "\", \"amount\": 2, \"portion\": \"slice\", \"note\": \"two slices on the plate\"}")),
                MockLLMResponse.text("Two slices of **rye bread**."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY,
                List.of(photo("breakfast")), List.of(), (n, a) -> { }, () -> false);

        assertThat(answer.text()).isEqualTo("Two slices of **rye bread**.");
        assertThat(answer.proposal()).singleElement().satisfies(entry -> {
            assertThat(entry.food().getId()).isEqualTo(bread.getId());
            assertThat(entry.amountText()).isEqualTo("2 × slice (60 g)");
            assertThat(entry.value(Nutrient.ENERGY)).isCloseTo(150, within(0.01));
            assertThat(entry.note()).isEqualTo("two slices on the plate");
        });
        assertThat(llm.getCompletionRequests().getFirst().getRawBody()).contains("data:image/jpeg;base64,AQID");
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst())
                .contains("propose_entries").doesNotContain("{{");
        assertThat(llm.getCompletionRequests().get(2).getLastMessage().content())
                .contains("Proposed to the user").contains("150 kcal").contains("Total: 150 kcal");
    }

    @Test
    void aWrongEntryProposesNothingAndTheNextTurnSeesTheProposal() throws Exception {
        login();
        AI ai = createAI();
        Food bread = bread();
        llm.enqueue(MockLLMResponse.toolCall("propose_entries", propose("{\"food\": \"" + bread.getId()
                        + "\", \"amount\": 1, \"portion\": \"loaf\"}, {\"food\": \"999999999\", \"amount\": 10}")),
                MockLLMResponse.toolCall("propose_entries", propose("{\"food\": \"" + bread.getId()
                        + "\", \"amount\": 80}")),
                MockLLMResponse.text("Bread."));
        List<LLMChatMessage> conversation = new ArrayList<>(List.of(photo("lunch")));

        DiaryAssistantService.PhotoAnswer first = assistantService.logFromPhotos(ai, DAY, conversation, List.of(),
                (n, a) -> { }, () -> false);

        String refused = llm.getCompletionRequests().get(1).getLastMessage().content();
        assertThat(refused).contains("Nothing was proposed").contains("has no portion \"loaf\"; its portions: slice")
                .contains("Entry 2: there is no food 999999999");
        assertThat(first.proposal()).singleElement().satisfies(entry -> assertThat(entry.amountText()).isEqualTo("80 g"));

        // the user answers: the proposal is in the system prompt, a turn without a new proposal keeps it
        conversation.add(LLMChatMessage.of(LLMRole.ASSISTANT, first.text()));
        conversation.add(LLMChatMessage.of(LLMRole.USER, "Is that right?"));
        llm.reply("Yes.");
        DiaryAssistantService.PhotoAnswer second = assistantService.logFromPhotos(ai, DAY, conversation,
                first.proposal(), (n, a) -> { }, () -> false);
        assertThat(second.proposal()).isEqualTo(first.proposal());
        assertThat(llm.lastCompletionRequest().getMessages("system").getFirst()).contains("## Proposed so far")
                .contains("80 g").contains("Total: 200 kcal");
        // the photos are sent again with the conversation
        assertThat(llm.lastCompletionRequest().getRawBody()).contains("data:image/jpeg;base64,AQID");
    }

    @Test
    void anAcceptedProposalIsLoggedInTheGroupAsMatchedByTheModel() throws Exception {
        login();
        AI ai = createAI();
        Food bread = bread();
        llm.enqueue(MockLLMResponse.toolCall("propose_entries", propose("{\"food\": \"" + bread.getId()
                + "\", \"amount\": 1, \"portion\": \"Slice\"}")), MockLLMResponse.text("Done."));
        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("")),
                List.of(), (n, a) -> { }, () -> false);

        assistantService.logProposal(DAY, "Breakfast", answer.proposal());

        List<DiaryEntry> logged = diaryService.findDay(DAY);
        assertThat(logged).singleElement().satisfies(entry -> {
            assertThat(entry.getFood().getId()).isEqualTo(bread.getId());
            assertThat(entry.getPortion()).isEqualTo("slice");
            assertThat(entry.getGrams()).isEqualTo(30.0);
            assertThat(entry.getMealGroup()).isEqualTo("Breakfast");
            assertThat(entry.getMatchMethod()).isEqualTo(MatchMethod.LLM);
        });
    }

    /** A made-up label: per 100 g, energy in kJ only, salt; a 200 g package. */
    private static String label(String name, String barcode, String extra) {
        return "{\"food\": {\"name\": \"" + name + "\", \"brand\": \"Example Mill\", \"category\": \"Crackers\", "
                + (barcode == null ? "" : "\"barcode\": \"" + barcode + "\", ")
                + extra
                + "\"values\": [{\"nutrient\": \"energy_kj\", \"value\": 1700}, {\"nutrient\": \"fat\", \"value\": 10}, "
                + "{\"nutrient\": \"saturated\", \"value\": 1.5}, {\"nutrient\": \"carbs\", \"value\": 62}, "
                + "{\"nutrient\": \"sugars\", \"value\": 3}, {\"nutrient\": \"fiber\", \"value\": 7}, "
                + "{\"nutrient\": \"protein\", \"value\": 11}, {\"nutrient\": \"salt\", \"value\": 1.0}], "
                + "\"portions\": [{\"name\": \"1 package\", \"grams\": 200}]}}";
    }

    @Test
    void aSupplementIsCreatedPerUnitWithItsFiberIngredientAndAZeroFoodIsNoDuplicateOfAnother() throws Exception {
        login();
        AI ai = createAI();
        // a food of the user's with zero values: not the same product as every other zero one
        Food zero = new Food();
        zero.setName(uniqueName("diet cola"));
        foodEditService.save(zero, Map.of(Nutrient.ENERGY, 0.0, Nutrient.FAT, 0.0, Nutrient.CARBS, 0.0,
                Nutrient.PROTEIN, 0.0));
        String name = uniqueName("Glucomannan tablets");
        String water = uniqueName("sparkling water");
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", "
                        + "\"supplement\": true, \"unitName\": \"tablet\", \"perUnits\": 6, "
                        + "\"values\": [{\"nutrient\": \"fiber\", \"value\": 3}]}}"),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + water + "\", \"values\": ["
                        + "{\"nutrient\": \"energy\", \"value\": 0}, {\"nutrient\": \"fat\", \"value\": 0}, "
                        + "{\"nutrient\": \"carbs\", \"value\": 0}, {\"nutrient\": \"protein\", \"value\": 0}]}}"),
                MockLLMResponse.text("Created both."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("pills")),
                List.of(), (n, a) -> { }, () -> false);

        assertThat(answer.created()).extracting(Food::getName).containsExactly(name, water);
        Food tablets = answer.created().getFirst();
        assertThat(tablets.getKind()).isEqualTo(FoodKind.SUPPLEMENT);
        assertThat(tablets.getUnitName()).isEqualTo("tablet");
        assertThat(foodService.getNutrients(tablets)).containsOnlyKeys(Nutrient.FIBER);
        assertThat(foodService.getNutrients(tablets).get(Nutrient.FIBER)).isCloseTo(0.5, within(1e-9));
    }

    @Test
    void labelValuesAreGivenInThePrintedUnitAndConvertedByNomd() throws Exception {
        login();
        AI ai = createAI();
        String name = uniqueName("Multivitamin tablets");
        String wrong = uniqueName("Vitamin C drops");
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + wrong + "\", "
                        + "\"supplement\": true, \"unitName\": \"drop\", "
                        + "\"values\": [{\"nutrient\": \"vitamin_c\", \"value\": 80, \"unit\": \"IU\"}]}}"),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", "
                        + "\"supplement\": true, \"unitName\": \"tablet\", \"values\": ["
                        + "{\"nutrient\": \"vitamin_a\", \"value\": 800, \"unit\": \"µg\"}, "
                        + "{\"nutrient\": \"beta_carotene\", \"value\": 0.2, \"unit\": \"mg\"}, "
                        + "{\"nutrient\": \"vitamin_d\", \"value\": 5, \"unit\": \"µg\"}, "
                        + "{\"nutrient\": \"selenium\", \"value\": 55, \"unit\": \"mcg\"}, "
                        + "{\"nutrient\": \"vitamin_e\", \"value\": 12, \"unit\": \"mg\"}, "
                        + "{\"nutrient\": \"calcium\", \"value\": 162}]}}"),
                MockLLMResponse.text("Created it."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("pills")),
                List.of(), (n, a) -> { }, () -> false);

        // vitamin C has no IU: refused, nothing made of it
        assertThat(answer.created()).extracting(Food::getName).containsExactly(name);
        Map<Nutrient, Double> values = foodService.getNutrients(answer.created().getFirst());
        assertThat(values.get(Nutrient.VITAMIN_A)).isCloseTo(800, within(1e-9));
        assertThat(values.get(Nutrient.BETA_CAROTENE)).isCloseTo(200, within(1e-9));
        assertThat(values.get(Nutrient.VITAMIN_D)).isCloseTo(200, within(1e-9));
        assertThat(values.get(Nutrient.SELENIUM)).isCloseTo(55, within(1e-9));
        assertThat(values.get(Nutrient.VITAMIN_E)).isCloseTo(12, within(1e-9));
        assertThat(values.get(Nutrient.CALCIUM)).isCloseTo(162, within(1e-9));
        assertThat(llm.getCompletionRequests().get(1).getMessages("tool").getFirst())
                .contains("Nothing was created").contains("vitamin_c cannot be given in 'IU'");
    }

    @Test
    void aSupplementGetsTheWeightOfOneUnitAndPortionsOfUnits() throws Exception {
        login();
        AI ai = createAI();
        String name = uniqueName("Fish oil capsules");
        String bare = uniqueName("Fish oil softgels");
        // the package's portion with its weight gives what one capsule weighs; a portion without units is refused
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + bare + "\", "
                        + "\"supplement\": true, \"unitName\": \"softgel\", \"values\": [{\"nutrient\": \"fat\", "
                        + "\"value\": 1}], \"portions\": [{\"name\": \"1 package\", \"grams\": 120}]}}"),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", "
                        + "\"supplement\": true, \"unitName\": \"capsule\", \"perUnits\": 2, \"values\": ["
                        + "{\"nutrient\": \"energy\", \"value\": 18}, {\"nutrient\": \"fat\", \"value\": 2}], "
                        + "\"portions\": [{\"name\": \"1 serving\", \"units\": 2}, "
                        + "{\"name\": \"1 package\", \"units\": 240, \"grams\": 336}]}}"),
                MockLLMResponse.text("Created it."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("oil")),
                List.of(), (n, a) -> { }, () -> false);

        assertThat(answer.created()).extracting(Food::getName).containsExactly(name);
        Food capsules = answer.created().getFirst();
        assertThat(capsules.getUnitGrams()).isCloseTo(1.4, within(1e-9));
        assertThat(capsules.getPortions()).extracting(Portion::name, Portion::units)
                .containsExactly(tuple("1 serving", 2.0), tuple("1 package", 240.0));
        assertThat(capsules.getPortions().getFirst().grams()).isCloseTo(2.8, within(1e-9));
        // the values per unit, the fat and energy the label prints kept
        assertThat(foodService.getNutrients(capsules).get(Nutrient.FAT)).isCloseTo(1, within(1e-9));
        assertThat(foodService.getNutrients(capsules).get(Nutrient.ENERGY)).isCloseTo(9, within(1e-9));
    }

    @Test
    void theUserMayHaveAFoodCreatedAnywayWithOnlyTheValuesGiven() throws Exception {
        login();
        AI ai = createAI();
        String name = uniqueName("konjac jelly");
        Food existing = new Food();
        existing.setName(name);
        foodEditService.save(existing, Map.of(Nutrient.ENERGY, 5.0));
        String request = "{\"food\": {\"name\": \"" + name + "\", \"values\": [{\"nutrient\": \"fiber\", "
                + "\"value\": 2}]%s}}";
        llm.enqueue(MockLLMResponse.toolCall("create_food", request.formatted("")),
                MockLLMResponse.toolCall("create_food", request.formatted(", \"override\": true")),
                MockLLMResponse.text("Created it as you asked."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("jelly")),
                List.of(), (n, a) -> { }, () -> false);

        // refused without the override (no energy and macronutrients), created with it, nothing filled in
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content()).startsWith("Nothing was created")
                .contains("override true");
        assertThat(answer.created()).singleElement().satisfies(food -> {
            assertThat(food.getId()).isNotEqualTo(existing.getId());
            assertThat(foodService.getNutrients(food)).containsOnlyKeys(Nutrient.FIBER);
        });
    }

    @Test
    void aFoodMissingFromTheDatabasesIsCreatedFromItsLabelOnce() throws Exception {
        login();
        AI ai = createAI();
        String name = uniqueName("oat crackers");
        llm.enqueue(MockLLMResponse.toolCall("find_barcode", "{\"barcode\": \"4006381333931\"}"),
                MockLLMResponse.toolCall("create_food", label(name, "4006381333931", "")),
                MockLLMResponse.toolCall("create_food", label(name, "4006381333931", "")),
                MockLLMResponse.toolCall("find_barcode", "{\"barcode\": \"4006381333931\"}"),
                MockLLMResponse.text("Created **" + name + "**."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("snack")),
                List.of(), (n, a) -> { }, () -> false);

        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content()).startsWith("No food has the barcode");
        assertThat(answer.created()).singleElement().satisfies(food -> {
            assertThat(food.getName()).isEqualTo(name);
            assertThat(food.getBrand()).isEqualTo("Example Mill");
            assertThat(food.getBarcodes()).containsExactly("4006381333931");
            assertThat(food.getProvenance()).isEqualTo(Provenance.LABEL_PHOTO);
            assertThat(food.getPortions()).singleElement().satisfies(p -> {
                assertThat(p.name()).isEqualTo("1 package");
                assertThat(p.grams()).isEqualTo(200.0);
            });
            Map<Nutrient, Double> values = foodService.getNutrients(food);
            assertThat(values.get(Nutrient.ENERGY)).isCloseTo(1700 / 4.184, within(0.01));
            assertThat(values.get(Nutrient.SODIUM)).isCloseTo(400, within(0.01));
            assertThat(values.get(Nutrient.SATURATED)).isEqualTo(1.5);
            assertThat(values.get(Nutrient.FIBER)).isEqualTo(7.0);
            // a European label's carbohydrates are without fiber: stored as the total
            assertThat(values.get(Nutrient.CARBS)).isCloseTo(69, within(1e-9));
            assertThat(food.isCarbsWithoutFiber()).isFalse();
        });
        String created = llm.getCompletionRequests().get(2).getLastMessage().content();
        assertThat(created).startsWith("Created the user's food").contains("Portions: 1 package = 200 g")
                .doesNotContain("Check the reading");
        // the same barcode again is refused, and now it is found
        assertThat(llm.getCompletionRequests().get(3).getLastMessage().content())
                .startsWith("Nothing was created: the barcode 4006381333931 is already the food " + name);
        assertThat(llm.getCompletionRequests().get(4).getLastMessage().content()).contains(name)
                .contains("[food " + answer.created().getFirst().getId() + "]");
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst()).contains("create_food");
    }

    @Test
    void carbohydratesAreStoredAsTheTotalAndThoseWithoutFiberGetItOnceItIsKnown() throws Exception {
        login();
        AI ai = createAI();
        String us = uniqueName("us crackers");
        String noFiber = uniqueName("wafers");
        llm.enqueue(MockLLMResponse.toolCall("create_food", label(us, null, "\"carbsIncludeFiber\": true, ")),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + noFiber + "\", \"values\": ["
                        + "{\"nutrient\": \"energy\", \"value\": 480}, {\"nutrient\": \"fat\", \"value\": 22}, "
                        + "{\"nutrient\": \"carbs\", \"value\": 64}, {\"nutrient\": \"protein\", \"value\": 6}]}}"),
                MockLLMResponse.text("Created both."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("")),
                List.of(), (n, a) -> { }, () -> false);

        assertThat(answer.created()).hasSize(2);
        Food usFood = answer.created().get(0);
        Food wafers = answer.created().get(1);
        // a US label's total carbohydrate is kept as printed
        assertThat(foodService.getNutrients(usFood).get(Nutrient.CARBS)).isEqualTo(62.0);
        assertThat(usFood.isCarbsWithoutFiber()).isFalse();
        // a European label without fiber: as printed, marked
        assertThat(foodService.getNutrients(wafers).get(Nutrient.CARBS)).isEqualTo(64.0);
        assertThat(wafers.isCarbsWithoutFiber()).isTrue();

        // the fiber (here estimated) completes them
        foodEditService.setValues(wafers, Map.of(Nutrient.FIBER, 2.5), NutrientEstimateService.AI_VALUE_SOURCE);
        Food fresh = foodService.find(wafers.getId());
        assertThat(foodService.getNutrients(fresh).get(Nutrient.CARBS)).isCloseTo(66.5, within(1e-9));
        assertThat(fresh.isCarbsWithoutFiber()).isFalse();
        assertThat(foodService.getValueSource(fresh, Nutrient.CARBS))
                .isNotEqualTo(NutrientEstimateService.AI_VALUE_SOURCE);
    }

    @Test
    void aLabelThatIsIncompleteOrMisreadCreatesNothing() throws Exception {
        login();
        AI ai = createAI();
        llm.enqueue(MockLLMResponse.toolCall("create_food", label(uniqueName("crackers"), "4006381333932", "")),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"Plain crackers\", \"values\": "
                        + "[{\"nutrient\": \"energy\", \"value\": 400}, {\"nutrient\": \"vitamin_x\", \"value\": 1}]}}"),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"Plain crackers\", \"values\": "
                        + "[{\"nutrient\": \"energy\", \"value\": 400}]}}"),
                MockLLMResponse.text("I could not read it."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("")),
                List.of(), (n, a) -> { }, () -> false);

        assertThat(answer.created()).isEmpty();
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content())
                .contains("not a valid EAN");
        assertThat(llm.getCompletionRequests().get(2).getLastMessage().content())
                .contains("unknown nutrient codes: vitamin_x");
        assertThat(llm.getCompletionRequests().get(3).getLastMessage().content())
                .contains("the label's fat, carbs, protein are missing");
    }

    @Test
    void valuesPerServingAreStoredPer100GramsAndADoubtfulEnergyIsPointedOut() throws Exception {
        login();
        AI ai = createAI();
        String name = uniqueName("granola bar");
        // per a 40 g bar: 4·20 + 4·4 + 9·6 = 150 kcal from the macronutrients, the "label" says 250
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", "
                        + "\"perGrams\": 40, \"values\": [{\"nutrient\": \"energy\", \"value\": 250}, "
                        + "{\"nutrient\": \"fat\", \"value\": 6}, {\"nutrient\": \"carbs\", \"value\": 20}, "
                        + "{\"nutrient\": \"protein\", \"value\": 4}]}}"),
                MockLLMResponse.text("Created."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("")),
                List.of(), (n, a) -> { }, () -> false);

        Map<Nutrient, Double> values = foodService.getNutrients(answer.created().getFirst());
        assertThat(values.get(Nutrient.ENERGY)).isCloseTo(625, within(0.01));
        assertThat(values.get(Nutrient.FAT)).isCloseTo(15, within(0.01));
        assertThat(llm.lastCompletionRequest().getLastMessage().content()).contains("Check the reading");
    }

    @Test
    void theFoodsSectionFindsAndCreatesFoodsButCannotPropose() throws Exception {
        login();
        AI ai = createAI();
        String name = uniqueName("rice cakes");
        llm.enqueue(MockLLMResponse.toolCall("create_food", label(name, null, "")),
                MockLLMResponse.text("Created **" + name + "**."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai, List.of(photo("")),
                (n, a) -> { }, () -> false);

        assertThat(answer.proposal()).isEmpty();
        assertThat(answer.created()).singleElement().satisfies(food -> assertThat(food.getName()).isEqualTo(name));
        String body = llm.getCompletionRequests().getFirst().getRawBody();
        assertThat(body).contains("create_food").contains("find_barcode").contains("search_foods")
                .doesNotContain("propose_entries");
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst())
                .contains("Nothing is logged to the diary").doesNotContain("{{");
    }

    @Test
    void aFoodSpelledDifferentlyOrWithTheSameValuesIsNotCreatedTwice() throws Exception {
        login();
        AI ai = createAI();
        String word = uniqueName("Spelt").replaceAll("[^A-Za-z0-9]", "");
        Food stored = new Food();
        stored.setName(word + " pop corn");
        stored = foodService.save(stored);
        foodService.setNutrients(stored, Map.of(Nutrient.ENERGY, 400.0, Nutrient.FAT, 5.0, Nutrient.CARBS, 70.0,
                Nutrient.PROTEIN, 12.0), null);
        String values = "\"values\": [{\"nutrient\": \"energy\", \"value\": %s}, {\"nutrient\": \"fat\", \"value\": 5}, "
                + "{\"nutrient\": \"carbs\", \"value\": 70}, {\"nutrient\": \"protein\", \"value\": 12}]";
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + word.toUpperCase()
                        + " Pópcorn\", " + values.formatted("410") + "}}"),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + word + " puffs\", "
                        + values.formatted("400") + "}}"),
                MockLLMResponse.text("It was there."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai, List.of(photo("")),
                (n, a) -> { }, () -> false);

        assertThat(answer.created()).isEmpty();
        for (int request = 1; request <= 2; request++) {
            assertThat(llm.getCompletionRequests().get(request).getLastMessage().content())
                    .startsWith("Nothing was created: the user already has the food " + stored.getName())
                    .contains("[food " + stored.getId() + "]");
        }
    }

    @Test
    void aDatabaseFoodMissingValuesIsCorrectedAsTheUsersOwnVersion() throws Exception {
        loginAdmin();
        AI ai = createAI();
        Food shared = new Food();
        shared.setName(uniqueName("protein pancake mix"));
        shared.setBrand("Example Mill");
        shared.setSource("test");
        shared.setSourceId(java.util.UUID.randomUUID().toString());
        shared = foodService.saveShared(shared);
        foodService.setNutrients(shared, Map.of(Nutrient.ENERGY, 372.0, Nutrient.FAT, 3.3, Nutrient.CARBS, 50.0),
                null);
        String correction = "{\"correction\": {\"id\": \"" + shared.getId() + "\", \"values\": ["
                + "{\"nutrient\": \"protein\", \"value\": 32}, {\"nutrient\": \"fiber\", \"value\": 5}, "
                + "{\"nutrient\": \"salt\", \"value\": 0.375}, {\"nutrient\": \"energy\", \"value\": 372}, "
                + "{\"nutrient\": \"carbs\", \"value\": 50}]}}";
        llm.enqueue(MockLLMResponse.toolCall("correct_food", correction),
                MockLLMResponse.text("Added the protein, fiber and salt."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai, List.of(photo("")),
                (n, a) -> { }, () -> false);

        // the database's food stays; the user's version has the label's values besides the others
        assertThat(foodService.getNutrients(shared)).doesNotContainKey(Nutrient.PROTEIN);
        Food original = shared;
        assertThat(answer.created()).singleElement().satisfies(version -> {
            assertThat(version.isShared()).isFalse();
            assertThat(foodService.original(version).getId()).isEqualTo(original.getId());
            Map<Nutrient, Double> values = foodService.getNutrients(version);
            assertThat(values.get(Nutrient.PROTEIN)).isEqualTo(32.0);
            assertThat(values.get(Nutrient.FIBER)).isEqualTo(5.0);
            assertThat(values.get(Nutrient.SODIUM)).isCloseTo(150, within(0.01));
            // a European label's carbohydrates get its fiber (nomd's are the total); the energy stays
            assertThat(values.get(Nutrient.CARBS)).isEqualTo(55.0);
            assertThat(values.get(Nutrient.ENERGY)).isEqualTo(372.0);
            assertThat(values.get(Nutrient.FAT)).isEqualTo(3.3);
            assertThat(version.getNotes()).contains("Values corrected from a label");
        });
        // the model is told what changed, value by value (the energy as it was is no change)
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content())
                .startsWith("Corrected the user's own version of the database food").contains("protein: none → 32 g")
                .contains("fiber: none → 5 g").contains("carbs: 50 → 55 g").doesNotContain("energy:");
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst()).contains("correct_food");
    }

    @Test
    void aDatabaseFoodWithAPoorNameIsRenamedAsTheUsersOwnVersion() throws Exception {
        loginAdmin();
        AI ai = createAI();
        Food shared = new Food();
        shared.setName("BREAD " + uniqueName("x"));
        shared.setSource("test");
        shared.setSourceId(java.util.UUID.randomUUID().toString());
        shared = foodService.saveShared(shared);
        foodService.setNutrients(shared, Map.of(Nutrient.ENERGY, 240.0, Nutrient.CARBS, 45.0), null);
        String sharedName = shared.getName();
        String name = uniqueName("Whole rye bread with sunflower seeds");
        String rename = "{\"id\": \"%s\", \"name\": \" %s \", \"brand\": \"Example Bakery\"}";
        llm.enqueue(MockLLMResponse.toolCall("rename_food", rename.formatted(shared.getId(), name)),
                MockLLMResponse.toolCall("rename_food", "{\"id\": \"%s\", \"name\": \" \"}".formatted(shared.getId())),
                MockLLMResponse.text("Renamed the bread."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai, List.of(photo("")),
                (n, a) -> { }, () -> false);

        // the database's food keeps its name; the user's version has the new one, its values and a note
        assertThat(foodService.findSharedBySource("test", shared.getSourceId()).getName()).isEqualTo(sharedName);
        Food original = shared;
        assertThat(answer.created()).singleElement().satisfies(version -> {
            assertThat(version.isShared()).isFalse();
            assertThat(foodService.original(version).getId()).isEqualTo(original.getId());
            assertThat(version.getName()).isEqualTo(name);
            assertThat(version.getBrand()).isEqualTo("Example Bakery");
            assertThat(foodService.getNutrients(version).get(Nutrient.ENERGY)).isEqualTo(240.0);
            assertThat(version.getNotes()).contains("Renamed by the language model").contains(sharedName);
        });
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content())
                .startsWith("Renamed the user's own version of the database food").contains(name);
        assertThat(llm.getCompletionRequests().get(2).getLastMessage().content())
                .startsWith("Nothing was changed: the new name is empty");
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst()).contains("rename_food");
    }

    @Test
    void theUsersOwnFoodIsCorrectedInPlaceButNotARecipe() throws Exception {
        login();
        AI ai = createAI();
        Food own = new Food();
        own.setName(uniqueName("granola"));
        own = foodEditService.save(own, Map.of(Nutrient.ENERGY, 400.0, Nutrient.FAT, 15.0, Nutrient.CARBS, 60.0,
                Nutrient.PROTEIN, 9.0)).food();
        Food recipe = new Food();
        recipe.setName(uniqueName("granola bowl"));
        recipe.setKind(FoodKind.RECIPE);
        recipe = foodService.save(recipe);
        String correction = "{\"correction\": {\"id\": \"%s\", \"values\": [{\"nutrient\": \"energy\", "
                + "\"value\": 450}], \"barcode\": \"4006381333931\"}}";
        llm.enqueue(MockLLMResponse.toolCall("correct_food", correction.formatted(own.getId())),
                MockLLMResponse.toolCall("correct_food", correction.formatted(own.getId())),
                MockLLMResponse.toolCall("correct_food", correction.formatted(recipe.getId())),
                MockLLMResponse.text("Corrected the energy."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("")),
                List.of(), (n, a) -> { }, () -> false);

        Long id = own.getId();
        assertThat(answer.created()).singleElement().satisfies(food -> {
            assertThat(food.getId()).isEqualTo(id);
            assertThat(foodService.getNutrients(food).get(Nutrient.ENERGY)).isEqualTo(450.0);
            assertThat(foodService.getNutrients(food).get(Nutrient.PROTEIN)).isEqualTo(9.0);
            assertThat(food.getBarcodes()).containsExactly("4006381333931");
        });
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content())
                .startsWith("Corrected the user's food").contains("energy: 400 → 450 kcal").contains("barcode");
        assertThat(llm.getCompletionRequests().get(2).getLastMessage().content()).startsWith("Nothing changed");
        assertThat(llm.getCompletionRequests().get(3).getLastMessage().content())
                .startsWith("Nothing was changed: a recipe's values come from its ingredients");
    }

    @Test
    void aDatabaseFoodOfTheBrandWithTheLabelsValuesIsNotCreatedAgain() throws Exception {
        loginAdmin();
        AI ai = createAI();
        String brand = "Brand" + java.util.UUID.randomUUID().toString().substring(0, 8);
        Food shared = new Food();
        shared.setName("Couscous moroccan style");
        shared.setBrand(brand);
        shared.setSource("test");
        shared.setSourceId(java.util.UUID.randomUUID().toString());
        shared = foodService.saveShared(shared);
        foodService.setNutrients(shared, Map.of(Nutrient.ENERGY, 364.0, Nutrient.FAT, 3.4, Nutrient.CARBS, 66.0,
                Nutrient.PROTEIN, 15.0), null);
        llm.enqueue(MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"Kuskus po marocku\", "
                        + "\"brand\": \"" + brand + "\", \"values\": [{\"nutrient\": \"energy\", \"value\": 364}, "
                        + "{\"nutrient\": \"fat\", \"value\": 3.4}, {\"nutrient\": \"carbs\", \"value\": 66}, "
                        + "{\"nutrient\": \"protein\", \"value\": 15}]}}"),
                MockLLMResponse.text("It is in the database."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.logFromPhotos(ai, DAY, List.of(photo("")),
                List.of(), (n, a) -> { }, () -> false);

        assertThat(answer.created()).isEmpty();
        assertThat(llm.lastCompletionRequest().getLastMessage().content())
                .startsWith("Nothing was created: the food databases have the food Couscous moroccan style");
    }

    @Test
    void aLabelsVitaminsAndOwnNutrientsAreLookedUpAndKept() throws Exception {
        login();
        AI ai = createAI();
        com.github.enerccio.nomd.domain.model.impl.OwnNutrient own = new com.github.enerccio.nomd.domain.model.impl.OwnNutrient();
        own.setName("hyaluronic acid");
        own.setUnit(com.github.enerccio.nomd.domain.collections.NutrientUnit.MG);
        own = ownNutrientService.saveOwn(own);
        String name = uniqueName("vitamin tablets");
        llm.enqueue(MockLLMResponse.toolCall("nutrient_codes", "{}"),
                MockLLMResponse.toolCall("create_food", "{\"food\": {\"name\": \"" + name + "\", \"supplement\": true, "
                        + "\"unitName\": \"tablet\", \"values\": [{\"nutrient\": \"vitamin_c\", \"value\": 80}, "
                        + "{\"nutrient\": \"vitamin_d\", \"value\": 400}, {\"nutrient\": \"" + own.getCode()
                        + "\", \"value\": 120}]}}"),
                MockLLMResponse.text("Created it."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai, List.of(photo("")),
                (n, a) -> { }, () -> false);

        String codes = llm.getCompletionRequests().get(1).getMessages("tool").getFirst();
        assertThat(codes).contains("- vitamin_c: ").contains("- vitamin_d: ").contains("IU").contains("never convert")
                .contains("- " + own.getCode() + ": hyaluronic acid, mg");
        String code = own.getCode();
        assertThat(answer.created()).singleElement().satisfies(food -> {
            assertThat(foodService.getNutrients(food)).containsEntry(Nutrient.VITAMIN_C, 80.0)
                    .containsEntry(Nutrient.VITAMIN_D, 400.0).doesNotContainKey(Nutrient.ENERGY);
            assertThat(ownNutrientService.values(food)).containsEntry(code, 120.0);
        });
        assertThat(llm.getCompletionRequests().getFirst().getMessages("system").getFirst())
                .contains("A supplement with 0 kcal").contains("nutrient_codes");
    }
}
