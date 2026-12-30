package com.github.enerccio.nomd.api;

import java.time.LocalTime;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.llm.commons.api.ApiDispatcher;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.google.gson.JsonArray;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Error;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SpecificationVersion;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.service.OwnNutrientService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** nomd's HTTP API through the platform's dispatcher (no HTTP), as the phone app calls it. */
class NomdApiTest extends NomdTestBase {

    private static final String DAY = "2026-07-02";

    @Autowired
    private ApiDispatcher dispatcher;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private AIService aiService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private OwnNutrientService ownNutrientService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.StockService stockService;

    private String token;

    private static final String BASE = "https://enerccio.github.io/nomd/protocol/";
    private static final SchemaRegistry SCHEMAS = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
            builder -> builder.schemaIdResolvers(r -> r.mapPrefix(BASE, "classpath:nomd-protocol/schemas/")));

    /** The answer follows the schema of nomd-protocol (an array: each item). */
    private static JsonElement check(String schema, JsonElement json) {
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(item -> check(schema, item));
            return json;
        }
        List<Error> errors = SCHEMAS.getSchema(SchemaLocation.of(BASE + schema + ".schema.json"))
                .validate(json.toString(), InputFormat.JSON);
        assertThat(errors).as(schema + ": " + json).isEmpty();
        return json;
    }

    @BeforeEach
    void setUp() throws Exception {
        loginAdmin();
        token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.WRITE), null).token();
    }

    private record Answer(int status, JsonElement json) {
        JsonObject object() {
            return json.getAsJsonObject();
        }

        JsonArray array() {
            return json.getAsJsonArray();
        }
    }

    private Answer call(String method, String path, String body) {
        return call(method, path, Map.of(), body);
    }

    private Answer call(String method, String path, Map<String, String> query, String body) {
        ApiResponse response = dispatcher.handle(new ApiRequest(method, ApiDispatcher.PREFIX + path, query, "Bearer " + token,
                body == null ? null : body.getBytes(StandardCharsets.UTF_8)));
        String text = response.bodyText();
        return new Answer(response.status(), text.isBlank() || !response.contentType().contains("json") ? null
                : JsonParser.parseString(text));
    }

    private Answer ok(String method, String path, String body) {
        Answer answer = call(method, path, body);
        assertThat(answer.status()).as(method + " " + path + ": " + answer.json()).isEqualTo(200);
        String schema = schemaOf(method, path);
        if (schema != null) {
            check(schema, answer.json());
        }
        return answer;
    }

    /** The schema of a call's answer. */
    private static String schemaOf(String method, String path) {
        if (path.equals("/assistant/storage")) {
            return "StorageAnswer";
        }
        if (path.equals("/storage") || path.matches("/foods/[^/]+/storage(/.+)?")) {
            return "Storage";
        }
        if (path.matches("/foods/[^/]+/cooking") || path.startsWith("/cookings")) {
            return method.equals("DELETE") ? "Done" : method.equals("POST") || path.startsWith("/cookings") ? "Cooking"
                    : "CookingPlan";
        }
        if (path.startsWith("/plans")) {
            return method.equals("DELETE") ? "Done" : path.endsWith("/cooked") ? "Cooking" : "PlannedRecipe";
        }
        if (path.startsWith("/shopping/list")) {
            return "ShoppingList";
        }
        if (path.equals("/calendar")) {
            return "DiaryCalendar";
        }
        if (path.startsWith("/inventory/stand-ins")) {
            return method.equals("DELETE") ? "Done" : "StandIn";
        }
        if (path.startsWith("/inventory") || path.startsWith("/shopping") || path.matches("/foods/[^/]+/stock")
                || path.startsWith("/statistics/wasted")) {
            return inventorySchema(method, path);
        }
        if (path.startsWith("/receipts")) {
            return path.equals("/receipts/links") ? "ReceiptText"
                    : method.equals("DELETE") && !path.endsWith("/files") ? "Done" : "Receipt";
        }
        if (path.startsWith("/assistant/planner")) {
            return path.equals("/assistant/planner") && method.equals("GET") ? "PlannerHome"
                    : method.equals("DELETE") && !path.contains("/dishes/") ? "Done" : "PlannerChat";
        }
        if (path.equals("/assistant/eat") || path.equals("/assistant/cook") || path.equals("/assistant/chat")) {
            return path.endsWith("eat") ? "EatAnswer" : path.endsWith("cook") ? "CookAnswer" : "ChatAnswer";
        }
        if (path.equals("/assistant/find")) {
            return "FindAnswer";
        }
        if (path.equals("/assistant/frying")) {
            return "FryingEstimate";
        }
        if (path.startsWith("/foods/search") || path.startsWith("/foods/find") || path.startsWith("/foods?")) {
            return "FoodSummary";
        }
        if (path.equals("/foods") || path.startsWith("/foods/") && !path.endsWith("/photo") || path.startsWith("/recipes/") && !path.equals("/recipes/preview") || path.equals("/recipes")) {
            return method.equals("DELETE") && !path.contains("/photos/") ? "Done" : "Food";
        }
        if (path.equals("/recipes/preview")) {
            return "RecipePreview";
        }
        if (path.matches("/days/[^/]+") || path.matches("/days/[^/]+/stacks/.+") || path.matches("/days/[^/]+/arrange")
                || path.matches("/days/[^/]+/bundles(/.+)?") || path.matches("/days/[^/]+/unbundle")) {
            return "DiaryDay";
        }
        if (path.matches("/days/[^/]+/entries") || path.startsWith("/entries/copy") || path.equals("/entries/replace") || path.equals("/diary/search") || path.equals("/assistant/log/accept")) {
            return "DiaryEntry";
        }
        if (path.startsWith("/entries/")) {
            return method.equals("DELETE") ? "Done" : "DiaryEntry";
        }
        if (path.startsWith("/stacks")) {
            return "Stack";
        }
        if (path.startsWith("/reviews")) {
            return method.equals("DELETE") ? "Done" : "Review";
        }
        if (path.equals("/shares")) {
            return method.equals("GET") ? "Shares" : "Share";
        }
        if (path.startsWith("/shares/")) {
            return path.endsWith("/accept") ? "ShareAccepted" : method.equals("GET") ? "ShareLook" : "Done";
        }
        if ((path.matches("/days/[^/]+/biometrics") || path.matches("/biometrics/[^/]+")) && !method.equals("DELETE")) {
            return "Biometric";
        }
        if (path.startsWith("/cookware")) {
            return "Cookware";
        }
        if (path.startsWith("/profile")) {
            return "Profile";
        }
        if (path.equals("/catalog")) {
            return "Catalog";
        }
        if (path.equals("/assistant/log")) {
            return "LogAnswer";
        }
        if (path.startsWith("/assistant/recipe/chat/")) {
            return method.equals("DELETE") ? "Done" : "RecipeChat";
        }
        if (path.equals("/health/sync")) {
            return "HealthSyncResult";
        }
        return null;
    }

    private static String inventorySchema(String method, String path) {
        if (path.equals("/inventory")) {
            return "Inventory";
        }
        if (path.equals("/inventory/cookable")) {
            return "RecipeMatches";
        }
        if (path.equals("/inventory/settings")) {
            return "StockSettings";
        }
        if (path.equals("/inventory/loose")) {
            return "FoodSummary";
        }
        if (path.startsWith("/inventory/barcode")) {
            return "FoundBarcode";
        }
        if (path.startsWith("/foods/")) {
            return "FoodStock";
        }
        if (path.startsWith("/statistics")) {
            return "Wasted";
        }
        if (path.endsWith("/dates")) {
            return "DatesAnswer";
        }
        if (path.endsWith("/estimate")) {
            return "KeepingAnswer";
        }
        if (path.endsWith("/moves")) {
            return "StockMove";
        }
        if (path.endsWith("/scan")) {
            return "ScanAnswer";
        }
        if (method.equals("DELETE") || path.equals("/inventory/read")) {
            return "Done";
        }
        return path.startsWith("/inventory/places") ? "StockPlace" : path.startsWith("/shopping/trips") ? "ShoppingTrip"
                : "StockItem";
    }

    private String food(String name, double kcal, double protein) {
        return ok("POST", "/foods", """
                {"name": "%s", "kind": "food", "portions": [{"name": "1 piece", "grams": 50}],
                 "nutrients": [{"code": "energy", "value": %s}, {"code": "protein", "value": %s},
                               {"code": "fat", "value": 1}, {"code": "carbs", "value": 10}]}
                """.formatted(name, kcal, protein)).object().get("id").getAsString();
    }

    private static double nutrient(JsonObject food, String code) {
        for (var item : food.getAsJsonArray("nutrients")) {
            if (item.getAsJsonObject().get("code").getAsString().equals(code)) {
                return item.getAsJsonObject().get("value").getAsDouble();
            }
        }
        throw new AssertionError("no " + code);
    }

    @Test
    void aEuropeanLabelsCarbsAreStoredAsTheTotal() {
        JsonObject withFiber = ok("POST", "/foods", """
                {"name": "%s", "carbsWithoutFiber": true,
                 "nutrients": [{"code": "energy", "value": 370}, {"code": "carbs", "value": 60},
                               {"code": "fiber", "value": 5}, {"code": "protein", "value": 10}, {"code": "fat", "value": 6}]}
                """.formatted(uniqueName("muesli"))).object();
        assertThat(nutrient(withFiber, "carbs")).isEqualTo(65);
        assertThat(withFiber.has("carbsWithoutFiber")).isFalse();

        JsonObject withoutFiber = ok("POST", "/foods", """
                {"name": "%s", "carbsWithoutFiber": true,
                 "nutrients": [{"code": "energy", "value": 480}, {"code": "carbs", "value": 64},
                               {"code": "protein", "value": 6}, {"code": "fat", "value": 22}]}
                """.formatted(uniqueName("wafers"))).object();
        assertThat(nutrient(withoutFiber, "carbs")).isEqualTo(64);
        assertThat(withoutFiber.get("carbsWithoutFiber").getAsBoolean()).isTrue();

        // the fiber, once known, is added to them
        JsonObject changed = ok("PUT", "/foods/" + withoutFiber.get("id").getAsString(), """
                {"carbsWithoutFiber": true,
                 "nutrients": [{"code": "energy", "value": 480}, {"code": "carbs", "value": 64}, {"code": "fiber", "value": 2},
                               {"code": "protein", "value": 6}, {"code": "fat", "value": 22}]}
                """).object();
        assertThat(nutrient(changed, "carbs")).isEqualTo(66);
        assertThat(changed.has("carbsWithoutFiber")).isFalse();
    }

    @Test
    void foodsAreCreatedFoundAndLoggedAndTheDayAddsUp() {
        String name = uniqueName("apple");
        String apple = food(name, 52, 0.3);
        JsonObject created = ok("GET", "/foods/" + apple, null).object();
        assertThat(created.get("own").getAsBoolean()).isTrue();
        assertThat(created.getAsJsonArray("portions").get(0).getAsJsonObject().get("grams").getAsDouble()).isEqualTo(50);

        Answer found = call("GET", "/foods/search", Map.of("q", name), null);
        assertThat(found.array().asList()).anySatisfy(item -> assertThat(item.getAsJsonObject().get("id").getAsString())
                .isEqualTo(apple));

        String portion = created.getAsJsonArray("portions").get(0).getAsJsonObject().get("key").getAsString();
        JsonObject entry = ok("POST", "/days/" + DAY + "/entries", """
                {"food": "%s", "amount": 3, "portion": "%s", "mealGroup": "Breakfast", "time": "8:15"}
                """.formatted(apple, portion)).object();
        assertThat(entry.get("grams").getAsDouble()).isEqualTo(150);
        assertThat(entry.get("energy").getAsDouble()).isCloseTo(78, within(0.01));
        assertThat(entry.get("time").getAsString()).isEqualTo("08:15");

        JsonObject day = ok("GET", "/days/" + DAY, null).object();
        assertThat(day.getAsJsonArray("entries")).hasSize(1);
        assertThat(day.getAsJsonObject("budget").get("eaten").getAsDouble()).isCloseTo(78, within(0.01));

        String id = entry.get("id").getAsString();
        JsonObject changed = ok("PUT", "/entries/" + id, "{\"amount\": 200, \"mealGroup\": \"Lunch\"}").object();
        assertThat(changed.get("grams").getAsDouble()).isEqualTo(200);
        assertThat(changed.get("mealGroup").getAsString()).isEqualTo("Lunch");

        JsonArray copies = ok("POST", "/entries/copy", "{\"entries\": [\"" + changed.get("id").getAsString()
                + "\"], \"day\": \"2026-07-03\"}").array();
        assertThat(copies).hasSize(1);
        assertThat(copies.get(0).getAsJsonObject().has("planned")
                && copies.get(0).getAsJsonObject().get("planned").getAsBoolean()).isFalse();
        JsonObject planned = ok("POST", "/entries/copy", "{\"entries\": [\"" + changed.get("id").getAsString()
                + "\"], \"day\": \"2026-07-03\", \"planned\": true}").array().get(0).getAsJsonObject();
        assertThat(planned.get("planned").getAsBoolean()).isTrue();
        // the planned copy's food replaced by a pear: 200 g of it
        String pear = food(uniqueName("pear"), 57, 0.4);
        JsonObject replaced = ok("POST", "/entries/replace", "{\"entries\": [\"" + planned.get("id").getAsString()
                + "\"], \"food\": \"" + pear + "\"}").array().get(0).getAsJsonObject();
        assertThat(replaced.get("grams").getAsDouble()).isEqualTo(200);
        assertThat(replaced.get("energy").getAsDouble()).isCloseTo(114, within(0.01));
        // the pear found forward from the day it is planned on, with its day
        JsonArray searched = call("GET", "/diary/search", Map.of("q", "pear", "from", "2026-07-03", "forward", "true",
                "nutrient", "energy", "min", "100"), null).array();
        assertThat(searched.asList()).anySatisfy(item -> assertThat(item.getAsJsonObject().get("id").getAsString())
                .isEqualTo(replaced.get("id").getAsString()));
        assertThat(searched.get(0).getAsJsonObject().get("day").getAsString()).isEqualTo("2026-07-03");

        // copied into another group of the same day, then arranged: the copy first, then the entry, in Breakfast
        String copy = ok("POST", "/entries/copy", "{\"entries\": [\"" + changed.get("id").getAsString()
                + "\"], \"day\": \"" + DAY + "\", \"mealGroup\": \"Dinner\"}").array().get(0).getAsJsonObject()
                .get("id").getAsString();
        JsonObject arranged = ok("POST", "/days/" + DAY + "/arrange", "{\"entries\": [\"" + copy + "\", \""
                + changed.get("id").getAsString() + "\"], \"mealGroup\": \"Breakfast\"}").object();
        JsonArray arrangedEntries = arranged.getAsJsonArray("entries");
        assertThat(arrangedEntries).hasSize(2);
        assertThat(arrangedEntries.get(0).getAsJsonObject().get("id").getAsString()).isEqualTo(copy);
        assertThat(arrangedEntries.get(1).getAsJsonObject().get("mealGroup").getAsString()).isEqualTo("Breakfast");
        assertThat(call("POST", "/days/2026-07-03/arrange", "{\"entries\": [\"" + copy + "\"]}").status())
                .as("only the day's entries").isEqualTo(400);

        // the two grouped as one dish, named, then disbanded
        JsonObject grouped = ok("POST", "/days/" + DAY + "/bundles", "{\"entries\": [\"" + copy + "\", \""
                + changed.get("id").getAsString() + "\"], \"name\": \"Salad\"}").object();
        JsonObject first = grouped.getAsJsonArray("entries").get(0).getAsJsonObject();
        String bundle = first.get("bundle").getAsString();
        assertThat(first.get("bundleName").getAsString()).isEqualTo("Salad");
        assertThat(grouped.getAsJsonArray("entries").get(1).getAsJsonObject().get("bundle").getAsString())
                .isEqualTo(bundle);
        assertThat(ok("PUT", "/days/" + DAY + "/bundles/" + bundle, "{\"name\": \"Bowl\"}").object()
                .getAsJsonArray("entries").get(0).getAsJsonObject().get("bundleName").getAsString()).isEqualTo("Bowl");
        String third = ok("POST", "/entries/copy", "{\"entries\": [\"" + copy + "\"], \"day\": \"" + DAY
                + "\", \"mealGroup\": \"Breakfast\"}").array().get(0).getAsJsonObject().get("id").getAsString();
        JsonObject joined = ok("POST", "/days/" + DAY + "/arrange", "{\"entries\": [\"" + copy + "\", \"" + third
                + "\", \"" + changed.get("id").getAsString() + "\"], \"mealGroup\": \"Breakfast\", \"bundle\": \""
                + bundle + "\", \"join\": [\"" + third + "\"]}").object();
        assertThat(joined.getAsJsonArray("entries")).hasSize(3).allSatisfy(item ->
                assertThat(item.getAsJsonObject().get("bundle").getAsString()).isEqualTo(bundle));
        assertThat(joined.getAsJsonArray("entries").get(1).getAsJsonObject().get("id").getAsString()).isEqualTo(third);
        ok("DELETE", "/entries/" + third, null);
        JsonObject left = ok("POST", "/days/" + DAY + "/unbundle", "{\"entries\": [\"" + copy + "\"]}").object();
        assertThat(left.getAsJsonArray("entries")).allSatisfy(item -> assertThat(item.getAsJsonObject().has("bundle"))
                .as("a group of one is none").isFalse());
        ok("POST", "/days/" + DAY + "/bundles", "{\"entries\": [\"" + copy + "\", \""
                + changed.get("id").getAsString() + "\"]}");
        String again = ok("GET", "/days/" + DAY, null).object().getAsJsonArray("entries").get(0).getAsJsonObject()
                .get("bundle").getAsString();
        assertThat(ok("DELETE", "/days/" + DAY + "/bundles/" + again, null).object().getAsJsonArray("entries"))
                .allSatisfy(item -> assertThat(item.getAsJsonObject().has("bundle")).isFalse());
        assertThat(call("POST", "/days/" + DAY + "/bundles", "{\"entries\": [\"" + copy + "\"]}").status())
                .as("a group needs two").isEqualTo(400);
        ok("DELETE", "/entries/" + copy, null);
        ok("DELETE", "/entries/" + changed.get("id").getAsString(), null);
        assertThat(ok("GET", "/days/" + DAY, null).object().getAsJsonArray("entries")).isEmpty();

        ok("PUT", "/days/" + DAY, "{\"completed\": true, \"note\": \"done\"}");
        assertThat(call("POST", "/days/" + DAY + "/entries", "{\"food\": \"" + apple + "\", \"amount\": 10}").status())
                .as("a finished day takes nothing").isEqualTo(409);
    }

    @Test
    void ownNutrientsAreInTheCatalogTheFoodsAndTheDay() throws Exception {
        OwnNutrient own = new OwnNutrient();
        own.setName("hyaluronic acid");
        own.setUnit(NutrientUnit.MG);
        own.setMinimum(100.0);
        String code = ownNutrientService.saveOwn(own).getCode();

        JsonObject catalog = check("Catalog", ok("GET", "/catalog", null).json()).getAsJsonObject();
        assertThat(catalog.getAsJsonArray("nutrients")).anySatisfy(item -> {
            JsonObject nutrient = item.getAsJsonObject();
            assertThat(nutrient.get("code").getAsString()).isEqualTo(code);
            assertThat(nutrient.get("own").getAsBoolean()).isTrue();
            assertThat(nutrient.get("minimum").getAsDouble()).isEqualTo(100);
            assertThat(nutrient.getAsJsonArray("units")).hasSize(3);
        });
        assertThat(catalog.getAsJsonArray("nutrients")).anySatisfy(item -> {
            JsonObject nutrient = item.getAsJsonObject();
            assertThat(nutrient.get("code").getAsString()).isEqualTo("vitamin_d");
            assertThat(nutrient.getAsJsonArray("units")).extracting(u -> u.getAsJsonObject().get("key").getAsString())
                    .containsExactly("iu", "ug", "mg");
        });

        JsonObject capsule = ok("POST", "/foods", """
                {"name": "%s", "kind": "supplement", "unitName": "capsule",
                 "nutrients": [{"code": "vitamin_c", "value": 40}, {"code": "%s", "value": 120}]}
                """.formatted(uniqueName("hyaluron"), code)).object();
        assertThat(nutrient(capsule, code)).isEqualTo(120);
        assertThat(nutrient(capsule, "vitamin_c")).isEqualTo(40);
        String id = capsule.get("id").getAsString();
        ok("POST", "/days/" + DAY + "/entries", "{\"food\": \"" + id + "\", \"amount\": 2}");
        JsonObject day = ok("GET", "/days/" + DAY, null).object();
        JsonObject totals = new JsonObject();
        totals.add("nutrients", day.getAsJsonArray("totals"));
        assertThat(nutrient(totals, code)).isEqualTo(240);

        // a change without the own value removes it
        JsonObject changed = ok("PUT", "/foods/" + id, """
                {"nutrients": [{"code": "vitamin_c", "value": 40}]}
                """).object();
        assertThat(changed.getAsJsonArray("nutrients")).noneSatisfy(item ->
                assertThat(item.getAsJsonObject().get("code").getAsString()).isEqualTo(code));
    }

    @Test
    void aPlannedEntryIsMarkedAndEaten() throws Exception {
        String oats = food(uniqueName("oats"), 380, 13);
        LocalDate today = settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
        JsonObject ahead = ok("POST", "/days/" + today.plusDays(2) + "/entries",
                "{\"food\": \"" + oats + "\", \"amount\": 50}").object();
        assertThat(ahead.get("planned").getAsBoolean()).isTrue();

        JsonObject plan = ok("POST", "/days/" + today + "/entries",
                "{\"food\": \"" + oats + "\", \"amount\": 50, \"planned\": true}").object();
        assertThat(plan.get("planned").getAsBoolean()).isTrue();
        JsonObject eaten = ok("POST", "/entries/" + plan.get("id").getAsString() + "/eaten", null).object();
        assertThat(eaten.has("planned")).isFalse();
        assertThat(eaten.get("time").getAsString()).matches("\\d{2}:\\d{2}");

        JsonObject again = ok("PUT", "/entries/" + eaten.get("id").getAsString(), "{\"planned\": true}").object();
        assertThat(again.get("planned").getAsBoolean()).isTrue();
        JsonObject atNine = ok("PUT", "/entries/" + eaten.get("id").getAsString(), "{\"planned\": false, \"time\": \"9:00\"}")
                .object();
        assertThat(atNine.has("planned")).isFalse();
        assertThat(atNine.get("time").getAsString()).isEqualTo("09:00");
        assertThat(call("POST", "/entries/" + ahead.get("id").getAsString() + "/eaten", null).status())
                .as("a day ahead can't be eaten yet").isEqualTo(400);
    }

    @Test
    void aMealIsSkippedPlannedToBeAndTakenBack() {
        String path = "/days/" + java.time.LocalDate.now().plusDays(3);
        assertThat(ok("GET", path, null).object().getAsJsonArray("skippedMeals")).isEmpty();
        assertThat(ok("PUT", path, "{\"opinion\": \"A rest day\"}").object().get("opinion").getAsString()).isEqualTo("A rest day");
        assertThat(ok("PUT", path, "{\"opinion\": \"\"}").object().has("opinion")).isFalse();
        // a day to come is always planned
        JsonObject day = ok("PUT", path, "{\"skipMeal\": {\"mealGroup\": \"Dinner\", \"state\": \"skipped\"}}").object();
        assertThat(day.getAsJsonArray("skippedMeals")).singleElement()
                .isEqualTo(JsonParser.parseString("{\"mealGroup\": \"Dinner\", \"state\": \"planned\"}"));
        assertThat(call("PUT", path, "{\"skipMeal\": {\"mealGroup\": \"Dinner\", \"state\": \"maybe\"}}").status()).isEqualTo(400);
        assertThat(call("PUT", path, "{\"skipMeal\": {\"mealGroup\": \"Second lunch\", \"state\": \"planned\"}}").status())
                .isEqualTo(400);
        day = ok("PUT", path, "{\"skipMeal\": {\"mealGroup\": \"Dinner\", \"state\": \"none\"}}").object();
        assertThat(day.getAsJsonArray("skippedMeals")).isEmpty();
    }

    @Test
    void aDayHasACheatMealOnlyWhenNoOtherIsWithinSevenDays() {
        JsonObject cheat = ok("GET", "/days/" + DAY, null).object().getAsJsonObject("cheat");
        assertThat(cheat.get("on").getAsBoolean()).isFalse();
        assertThat(cheat.has("blockedBy")).isFalse();

        cheat = ok("PUT", "/days/" + DAY, "{\"cheat\": true}").object().getAsJsonObject("cheat");
        assertThat(cheat.get("on").getAsBoolean()).isTrue();
        assertThat(cheat.get("day").getAsString()).isEqualTo(DAY);
        assertThat(cheat.get("until").getAsString()).isEqualTo("2026-07-09");
        assertThat(cheat.get("deficit").getAsDouble()).isZero();
        // a day after it is made up for it, and cannot have one of its own
        JsonObject after = ok("GET", "/days/2026-07-05", null).object().getAsJsonObject("cheat");
        assertThat(after.get("on").getAsBoolean()).isFalse();
        assertThat(after.get("day").getAsString()).isEqualTo(DAY);
        assertThat(after.get("blockedBy").getAsString()).isEqualTo(DAY);
        assertThat(call("PUT", "/days/2026-07-05", "{\"cheat\": true}").status()).isEqualTo(409);

        // repaying early on a day after it; the cheat meal's own day has nothing to repay
        JsonObject repaid = ok("PUT", "/days/2026-07-03", "{\"cheatRepay\": 50}").object().getAsJsonObject("cheat");
        assertThat(repaid.get("repay").getAsDouble()).isZero();
        assertThat(repaid.get("remaining").getAsDouble()).isZero();
        assertThat(call("PUT", "/days/" + DAY, "{\"cheatRepay\": 50}").status()).isEqualTo(409);
        assertThat(call("PUT", "/days/2026-07-03", "{\"cheatRepay\": -5}").status()).isEqualTo(400);

        ok("PUT", "/days/" + DAY, "{\"cheat\": false}");
        assertThat(ok("PUT", "/days/2026-07-05", "{\"cheat\": true}").object().getAsJsonObject("cheat")
                .get("on").getAsBoolean()).isTrue();
    }

    @Test
    void aFinishedTodaySavesCaloriesForTomorrow() {
        String today = ok("GET", "/days/" + DAY, null).object().get("today").getAsString();
        String tomorrow = java.time.LocalDate.parse(today).plusDays(1).toString();
        ok("PUT", "/profile", "{\"manualLimit\": 2000}");
        // an open day has nothing to save yet
        JsonObject saving = ok("GET", "/days/" + today, null).object().getAsJsonObject("saving");
        assertThat(saving.get("moved").getAsDouble()).isZero();
        assertThat(saving.has("available")).isFalse();
        assertThat(call("PUT", "/days/" + today, "{\"saveEnergy\": 100}").status()).isEqualTo(409);

        saving = ok("PUT", "/days/" + today, "{\"completed\": true, \"saveEnergy\": 300}").object()
                .getAsJsonObject("saving");
        assertThat(saving.get("available").getAsDouble()).isEqualTo(2000);
        assertThat(saving.get("moved").getAsDouble()).isEqualTo(300);
        JsonObject next = ok("GET", "/days/" + tomorrow, null).object();
        assertThat(next.getAsJsonObject("saving").get("received").getAsDouble()).isEqualTo(300);
        assertThat(next.getAsJsonObject("budget").get("budget").getAsDouble()).isEqualTo(2300);
        assertThat(call("PUT", "/days/" + today, "{\"saveEnergy\": -5}").status()).isEqualTo(400);
        assertThat(call("PUT", "/days/" + DAY, "{\"completed\": true, \"saveEnergy\": 100}").status()).isEqualTo(409);
        ok("PUT", "/days/" + today, "{\"saveEnergy\": 0}");
        assertThat(ok("GET", "/days/" + tomorrow, null).object().getAsJsonObject("budget").get("budget").getAsDouble())
                .isEqualTo(2000);
    }

    @Test
    void aHolidayRaisesTheDaysLimit() {
        ok("PUT", "/profile", "{\"manualLimit\": 1500}");
        JsonObject day = ok("GET", "/days/" + DAY, null).object();
        assertThat(day.getAsJsonObject("holiday").has("raise")).as("what they burn is not known").isFalse();
        ok("PUT", "/profile", "{\"bmrFormula\": \"custom\", \"customBmr\": 1500, \"activityLevel\": \"sedentary\"}");
        JsonObject holiday = ok("GET", "/days/" + DAY, null).object().getAsJsonObject("holiday");
        assertThat(holiday.get("on").getAsBoolean()).isFalse();
        assertThat(holiday.get("raise").getAsDouble()).isEqualTo(300);
        day = ok("PUT", "/days/" + DAY, "{\"holiday\": true}").object();
        assertThat(day.getAsJsonObject("holiday").get("on").getAsBoolean()).isTrue();
        assertThat(day.getAsJsonObject("budget").get("limit").getAsDouble()).isEqualTo(1800);
        assertThat(day.getAsJsonObject("budget").get("budget").getAsDouble()).isEqualTo(1800);
        ok("PUT", "/days/" + DAY, "{\"completed\": true}");
        assertThat(call("PUT", "/days/" + DAY, "{\"holiday\": false}").status()).isEqualTo(409);
    }

    @Test
    void waterIsLoggedOnTheDayAndTheGoalComesFromTheBody() {
        JsonObject water = ok("GET", "/days/" + DAY, null).object().getAsJsonObject("water");
        assertThat(water.get("amount").getAsDouble()).isZero();
        assertThat(water.get("goalAutomatic").getAsBoolean()).isTrue();
        assertThat(water.get("goal").getAsDouble()).isEqualTo(2000);
        assertThat(water.get("glass").getAsDouble()).isEqualTo(250);

        ok("PUT", "/days/" + DAY, "{\"waterAdd\": 250}");
        water = ok("PUT", "/days/" + DAY, "{\"waterAdd\": 330}").object().getAsJsonObject("water");
        assertThat(water.get("amount").getAsDouble()).isEqualTo(580);
        water = ok("PUT", "/days/" + DAY, "{\"water\": 1200, \"waterAdd\": 300}").object().getAsJsonObject("water");
        assertThat(water.get("amount").getAsDouble()).as("the total is set, then the amount added").isEqualTo(1500);
        assertThat(call("PUT", "/days/" + DAY, "{\"water\": -5}").status()).isEqualTo(400);

        // the weight sets the recommended goal; the profile has the goal of the user's own and the glass
        ok("POST", "/profile/weight", "{\"weight\": 70}");
        JsonObject profile = ok("GET", "/profile", null).object();
        assertThat(profile.get("waterRecommended").getAsDouble()).isEqualTo(2300);
        assertThat(profile.has("waterGoal")).isFalse();
        assertThat(ok("GET", "/days/" + DAY, null).object().getAsJsonObject("water").get("goal").getAsDouble()).isEqualTo(2300);
        profile = ok("PUT", "/profile", "{\"waterGoal\": 3000, \"waterGlass\": 330}").object();
        assertThat(profile.get("waterGoal").getAsDouble()).isEqualTo(3000);
        assertThat(profile.get("waterGlass").getAsDouble()).isEqualTo(330);
        water = ok("GET", "/days/" + DAY, null).object().getAsJsonObject("water");
        assertThat(water.get("goal").getAsDouble()).isEqualTo(3000);
        assertThat(water.get("goalAutomatic").getAsBoolean()).isFalse();
        assertThat(water.get("glass").getAsDouble()).isEqualTo(330);
        // 0 goes back to the recommendation
        ok("PUT", "/profile", "{\"waterGoal\": 0, \"waterGlass\": 0}");
        water = ok("GET", "/days/" + DAY, null).object().getAsJsonObject("water");
        assertThat(water.get("goalAutomatic").getAsBoolean()).isTrue();
        assertThat(water.get("glass").getAsDouble()).isEqualTo(250);

        ok("PUT", "/days/" + DAY, "{\"completed\": true}");
        assertThat(call("PUT", "/days/" + DAY, "{\"waterAdd\": 250}").status()).as("a finished day takes no water").isEqualTo(409);
        // one call reopens the day before the water, another finishes it after
        JsonObject day = ok("PUT", "/days/" + DAY, "{\"completed\": false, \"water\": 400}").object();
        assertThat(day.get("completed").getAsBoolean()).isFalse();
        assertThat(day.getAsJsonObject("water").get("amount").getAsDouble()).isEqualTo(400);
        day = ok("PUT", "/days/" + DAY, "{\"waterAdd\": 100, \"completed\": true}").object();
        assertThat(day.get("completed").getAsBoolean()).isTrue();
        assertThat(day.getAsJsonObject("water").get("amount").getAsDouble()).isEqualTo(500);
    }

    @Test
    void theWaterOfADayCountsTheFoodsKnownAndEstimated() {
        // without a water value: 100 - 5 - 1 - 10 = 84 g in 100 g by difference
        String bread = food(uniqueName("bread"), 100, 5);
        String soup = ok("POST", "/foods", """
                {"name": "%s", "nutrients": [{"code": "energy", "value": 40}, {"code": "water", "value": 90}]}
                """.formatted(uniqueName("soup"))).object().get("id").getAsString();
        ok("POST", "/days/" + DAY + "/entries", "{\"food\": \"" + bread + "\", \"amount\": 200}");
        ok("POST", "/days/" + DAY + "/entries", "{\"food\": \"" + soup + "\", \"amount\": 300}");
        ok("PUT", "/days/" + DAY, "{\"water\": 500}");

        JsonObject water = ok("GET", "/days/" + DAY, null).object().getAsJsonObject("water");
        assertThat(water.get("amount").getAsDouble()).isEqualTo(500);
        assertThat(water.get("food").getAsDouble()).isEqualTo(270);
        assertThat(water.get("estimated").getAsDouble()).isEqualTo(168);
    }

    @Test
    void aFoodsDescriptionForTheAiIsSetKeptAndRemoved() {
        String onion = food(uniqueName("onion"), 350, 9);
        JsonObject food = ok("PUT", "/foods/" + onion + "/description", "{\"aiDescription\": \"dried onion flakes\"}")
                .object();
        assertThat(food.get("aiDescription").getAsString()).isEqualTo("dried onion flakes");
        // a change that leaves it out keeps it
        food = ok("PUT", "/foods/" + onion, "{\"brand\": \"Mill\"}").object();
        assertThat(food.get("aiDescription").getAsString()).isEqualTo("dried onion flakes");
        food = ok("PUT", "/foods/" + onion, "{\"aiDescription\": \"\"}").object();
        assertThat(food.has("aiDescription")).isFalse();
    }

    @Test
    void theCountryOfTheUserAndOfADay() {
        assertThat(ok("PUT", "/profile", "{\"country\": \"sk\"}").object().get("country").getAsString()).isEqualTo("SK");
        JsonObject day = ok("PUT", "/days/" + DAY, "{\"country\": \"JP\"}").object();
        assertThat(day.get("country").getAsString()).isEqualTo("JP");
        day = ok("PUT", "/days/" + DAY, "{\"country\": \"\"}").object();
        assertThat(day.has("country")).isFalse();
        assertThat(call("PUT", "/days/" + DAY, "{\"country\": \"XX\"}").status()).isEqualTo(400);
        assertThat(ok("PUT", "/profile", "{\"country\": \"\"}").object().has("country")).isFalse();
    }

    @Test
    void anotherUsersFoodCannotBeChanged() throws Exception {
        String apple = food(uniqueName("apple"), 52, 0.3);
        login();
        token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.WRITE), null).token();
        assertThat(call("PUT", "/foods/" + apple, "{\"name\": \"mine\"}").status()).isEqualTo(404);
        assertThat(call("GET", "/foods/" + apple, null).status()).isEqualTo(404);
    }

    @Test
    void aRecipeIsBuiltWithAFinalWeightAndPortions() {
        String flour = food(uniqueName("flour"), 350, 10);
        JsonObject preview = ok("POST", "/recipes/preview", """
                {"ingredients": [{"food": "%s", "amount": 500}], "finalWeight": 800}
                """.formatted(flour)).object();
        assertThat(preview.get("rawWeight").getAsDouble()).isEqualTo(500);

        JsonObject bread = ok("POST", "/recipes", """
                {"name": "%s", "ingredients": [{"food": "%s", "amount": 500}], "finalWeight": 800,
                 "portions": [{"name": "1 slice", "servings": 16}]}
                """.formatted(uniqueName("bread"), flour)).object();
        assertThat(bread.get("kind").getAsString()).isEqualTo("recipe");
        assertThat(bread.getAsJsonArray("ingredients")).hasSize(1);
        assertThat(bread.getAsJsonArray("portions").get(0).getAsJsonObject().get("grams").getAsDouble()).isEqualTo(50);
        // 500 g of flour at 350 kcal in 800 g of bread
        assertThat(bread.get("energy").getAsDouble()).isCloseTo(218.75, within(0.01));

        JsonObject changed = ok("PUT", "/recipes/" + bread.get("id").getAsString(), "{\"finalWeight\": 1000}").object();
        assertThat(changed.get("energy").getAsDouble()).isCloseTo(175, within(0.01));
    }

    @Test
    void stacksKitchenwareAndTheProfile() throws Exception {
        String vitamin = ok("POST", "/foods", """
                {"name": "%s", "kind": "supplement", "unitName": "tablet", "nutrients": [{"code": "vitamin_c", "value": 500}]}
                """.formatted(uniqueName("vitamin c"))).object().get("id").getAsString();
        // a supplement's unit weighs what it does, its portions are so many units
        JsonObject oil = ok("POST", "/foods", """
                {"name": "%s", "kind": "supplement", "unitName": "capsule", "unitGrams": 1.4,
                 "portions": [{"name": "1 serving", "units": 2}], "nutrients": [{"code": "fat", "value": 1}]}
                """.formatted(uniqueName("fish oil"))).object();
        assertThat(oil.get("unitGrams").getAsDouble()).isEqualTo(1.4);
        JsonObject serving = oil.getAsJsonArray("portions").get(0).getAsJsonObject();
        assertThat(serving.get("units").getAsDouble()).isEqualTo(2);
        assertThat(serving.get("grams").getAsDouble()).isCloseTo(2.8, within(1e-9));
        JsonObject stack = ok("POST", "/stacks", """
                {"name": "Morning", "items": [{"food": "%s", "amount": 1}], "days": [], "time": "07:00"}
                """.formatted(vitamin)).object();
        assertThat(stack.getAsJsonArray("items")).hasSize(1);
        JsonObject day = ok("PUT", "/days/" + DAY + "/stacks/" + stack.get("id").getAsString(), "{\"taken\": true}").object();
        assertThat(day.getAsJsonArray("stacks").get(0).getAsJsonObject().get("taken").getAsBoolean()).isTrue();

        JsonObject pot = ok("POST", "/cookware", "{\"name\": \"Blue pot\", \"emptyWeight\": 900, \"lidWeight\": 400}").object();
        assertThat(ok("GET", "/cookware", null).array().asList())
                .anySatisfy(p -> assertThat(p.getAsJsonObject().get("id").getAsString()).isEqualTo(pot.get("id").getAsString()));
        // several photos (with the lid and without); one taken off
        String potId = pot.get("id").getAsString();
        JsonObject pictured = ok("PUT", "/cookware/" + potId, "{\"photos\": [\"%s\", \"%s\"]}".formatted(png(), png())).object();
        assertThat(pictured.get("hasPhoto").getAsBoolean()).isTrue();
        assertThat(pictured.getAsJsonArray("photos")).hasSize(2);
        String lidOn = pictured.getAsJsonArray("photos").get(0).getAsString();
        String lidOff = pictured.getAsJsonArray("photos").get(1).getAsString();
        assertThat(call("GET", "/cookware/" + potId + "/photos/" + lidOff, Map.of(), null).status()).isEqualTo(200);
        assertThat(call("GET", "/cookware/" + potId + "/photos/nope", Map.of(), null).status()).isEqualTo(404);
        JsonObject fewer = ok("PUT", "/cookware/" + potId, "{\"removePhotos\": [\"%s\"]}".formatted(lidOn)).object();
        assertThat(fewer.getAsJsonArray("photos").asList()).singleElement()
                .satisfies(p -> assertThat(p.getAsString()).isEqualTo(lidOff));
        assertThat(call("GET", "/cookware/" + potId + "/photo", Map.of(), null).status()).isEqualTo(200);

        JsonObject profile = ok("PUT", "/profile", """
                {"sex": "female", "age": 30, "height": 170, "bmrFormula": "mifflin_st_jeor", "computeTdee": true,
                 "activityLevel": "sedentary", "automaticCalories": false, "manualLimit": 1900}
                """).object();
        assertThat(profile.get("sex").getAsString()).isEqualTo("female");
        assertThat(profile.get("limit").getAsDouble()).isEqualTo(1900);
        JsonObject weighed = ok("POST", "/profile/weight", "{\"weight\": 65}").object();
        assertThat(weighed.get("weight").getAsDouble()).isEqualTo(65);
        assertThat(weighed.get("bmr").getAsDouble()).isGreaterThan(1000);
        // the trend starts at the first weigh-in; too short yet for a change a week or an energy estimate
        // (weighed on the calendar's day, which after midnight is not the user's yet)
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        LocalTime dayStart = setting.getDayStart();
        setting.setDayStart(LocalTime.MIDNIGHT);
        settingService.save(setting);
        JsonObject trend = ok("GET", "/statistics/trend", null).object();
        setting = settingService.getOrCreate(UserSetting.class);
        setting.setDayStart(dayStart);
        settingService.save(setting);
        assertThat(trend.get("trend").getAsDouble()).isEqualTo(65);
        assertThat(trend.getAsJsonArray("points").asList()).anySatisfy(p -> assertThat(p.getAsJsonObject()
                .get("reading").getAsDouble()).isEqualTo(65));
        assertThat(trend.has("weeklyChange")).isFalse();
        assertThat(trend.has("estimate")).isFalse();
        assertThat(trend.get("limit").getAsDouble()).isEqualTo(1900);
        assertThat(trend.getAsJsonArray("weeks")).isNotEmpty();
        // nutrient gaps need finished days; the sources of a nutrient by its code
        Answer gapsAnswer = call("GET", "/statistics/gaps", Map.of("days", "14"), null);
        assertThat(gapsAnswer.status()).isEqualTo(200);
        check("NutrientGaps", gapsAnswer.json());
        JsonObject gaps = gapsAnswer.object();
        assertThat(gaps.get("finishedDays").getAsInt()).isZero();
        assertThat(gaps.getAsJsonArray("gaps")).isEmpty();
        assertThat(call("GET", "/statistics/gaps", Map.of("days", "500"), null).status()).isEqualTo(400);
        assertThat(call("GET", "/statistics/sources", Map.of("nutrient", "magnesium"), null).status()).isEqualTo(200);
        assertThat(call("GET", "/statistics/sources", Map.of("nutrient", "nope"), null).status()).isEqualTo(400);
        // the user's own lean body mass, and taken away again
        assertThat(ok("PUT", "/profile", "{\"leanMass\": 48.5}").object().get("leanMass").getAsDouble()).isEqualTo(48.5);
        assertThat(ok("PUT", "/profile", "{\"leanMass\": 0}").object().has("leanMass")).isFalse();

        JsonObject catalog = ok("GET", "/catalog", null).object();
        assertThat(catalog.getAsJsonArray("nutrients").size()).isGreaterThan(50);
        assertThat(catalog.getAsJsonArray("mealGroups")).isNotEmpty();
        assertThat(call("GET", "/statistics/nutrients", Map.of("from", "2026-07-01", "to", "2026-07-07",
                "nutrients", "energy,protein"), null).status()).isEqualTo(200);
    }

    @Test
    void aStoredRecipeIsWeighedLoggedByWhatIsLeftAndHiddenOnceExpired() {
        String rice = food(uniqueName("rice"), 130, 3);
        String name = uniqueName("pilaf");
        JsonObject pilaf = ok("POST", "/recipes", """
                {"name": "%s", "ingredients": [{"food": "%s", "amount": 500}], "finalWeight": 1000}
                """.formatted(name, rice)).object();
        String id = pilaf.get("id").getAsString();
        assertThat(pilaf.has("storage")).isFalse();
        JsonObject box = ok("POST", "/cookware", "{\"name\": \"Glass box\", \"emptyWeight\": 400, \"lidWeight\": 100}").object();

        JsonObject stored = ok("POST", "/foods/" + id + "/storage", "{\"madeOn\": \"" + DAY + "\"}").object();
        assertThat(stored.get("remaining").getAsDouble()).isEqualTo(1000);
        assertThat(stored.get("place").getAsString()).isEqualTo("fridge");
        stored = ok("PUT", "/foods/" + id + "/storage", """
                {"cookware": "%s", "keepForDays": 3}""".formatted(box.get("id").getAsString())).object();
        assertThat(stored.get("useBy").getAsString()).isEqualTo("2026-07-05");
        assertThat(stored.get("expired").getAsBoolean()).isTrue();
        assertThat(stored.getAsJsonObject("cookware").get("name").getAsString()).isEqualTo("Glass box");
        assertThat(ok("GET", "/storage", null).array().asList())
                .anySatisfy(s -> assertThat(s.getAsJsonObject().get("food").getAsString()).isEqualTo(id));
        // the summary of the recipe carries its storage
        assertThat(ok("GET", "/foods/" + id, null).object().getAsJsonObject("storage").get("keepForDays").getAsInt())
                .isEqualTo(3);

        // the box with its lid shows 1200: 700 g left, 300 g eaten
        JsonObject entry = ok("POST", "/days/" + DAY + "/entries", """
                {"food": "%s", "amount": 1200, "remaining": true, "withLid": true}""".formatted(id)).object();
        assertThat(entry.get("grams").getAsDouble()).isEqualTo(300);
        assertThat(ok("POST", "/foods/" + id + "/storage/weigh", "{\"scale\": 1050}").object()
                .get("remaining").getAsDouble()).isEqualTo(650);

        // past its use-by day the diary's search leaves it out
        assertThat(call("GET", "/foods/search", Map.of("q", name), null).json().getAsJsonArray().asList())
                .anySatisfy(f -> assertThat(f.getAsJsonObject().get("id").getAsString()).isEqualTo(id));
        assertThat(call("GET", "/foods/search", Map.of("q", name, "hideExpired", "true"), null).json()
                .getAsJsonArray().asList())
                .noneSatisfy(f -> assertThat(f.getAsJsonObject().get("id").getAsString()).isEqualTo(id));

        JsonObject closed = ok("POST", "/foods/" + id + "/storage/close", "{\"status\": \"discarded\"}").object();
        assertThat(closed.get("status").getAsString()).isEqualTo("discarded");
        assertThat(call("POST", "/foods/" + id + "/storage/weigh", "{\"scale\": 900}").status()).isEqualTo(404);

        // eaten up, whether stored or not
        assertThat(ok("GET", "/foods/" + id, null).object().get("eatenUp").getAsBoolean()).isFalse();
        JsonObject eaten = ok("PUT", "/foods/" + id + "/eaten", "{\"eaten\": true}").object();
        assertThat(eaten.get("eatenUp").getAsBoolean()).isTrue();
        assertThat(eaten.has("storage")).isFalse();
        assertThat(ok("PUT", "/foods/" + id + "/eaten", "{\"eaten\": false}").object().has("storage")).isTrue();
        assertThat(call("PUT", "/foods/" + id + "/eaten", "{}").status()).isEqualTo(400);
    }

    @Test
    void theHealthStoreIsSynced() {
        String body = """
                {"from": "2026-03-02T00:00:00+01:00", "to": "2026-03-04T00:00:00+01:00",
                 "metrics": ["weight", "sleep"],
                 "samples": [{"metric": "weight", "value": 81.2, "unit": "kg", "at": "2026-03-02T07:10:00+01:00"},
                             {"metric": "sleep", "value": 7.5, "unit": "h", "at": "2026-03-03T00:00:00+01:00"}],
                 "workouts": [{"id": "W1", "day": "2026-03-03", "time": "18:00", "name": "Running", "minutes": 30,
                               "energy": 310}]}
                """;
        check("HealthSync", JsonParser.parseString(body));
        JsonObject result = check("HealthSyncResult", ok("POST", "/health/sync", body).json()).getAsJsonObject();
        assertThat(result.getAsJsonObject("biometrics").get("added").getAsInt()).isEqualTo(2);
        assertThat(result.getAsJsonObject("workouts").get("added").getAsInt()).isEqualTo(1);
        JsonObject day = ok("GET", "/days/2026-03-03", null).object();
        assertThat(day.getAsJsonArray("exercises")).anySatisfy(item ->
                assertThat(item.getAsJsonObject().get("energy").getAsDouble()).isEqualTo(310));
        // again: nothing changes; a sample outside the window is refused
        result = ok("POST", "/health/sync", body).object();
        assertThat(result.getAsJsonObject("biometrics").get("added").getAsInt()).isZero();
        assertThat(call("POST", "/health/sync", """
                {"from": "2026-03-02T00:00:00+01:00", "to": "2026-03-04T00:00:00+01:00", "metrics": ["weight"],
                 "samples": [{"metric": "weight", "value": 80, "at": "2026-04-01T08:00:00+01:00"}]}
                """).status()).isEqualTo(400);
    }

    @Test
    void theCatalogIsInTheUsersLanguage() throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setLanguage("sk");
        settingService.save(setting);
        try {
            JsonObject catalog = check("Catalog", ok("GET", "/catalog", null).json()).getAsJsonObject();
            assertThat(catalog.getAsJsonArray("nutrients")).anySatisfy(item ->
                    assertThat(item.getAsJsonObject().get("name").getAsString()).isEqualTo("Bielkoviny"));
            assertThat(catalog.getAsJsonArray("sexes")).anySatisfy(item ->
                    assertThat(item.getAsJsonObject().get("name").getAsString()).isEqualTo("Muž"));
        } finally {
            setting.setLanguage(null);
            settingService.save(setting);
        }
    }

    @Test
    void bloodworkReportsTheirResultsFilesAndAMarkersHistory() throws Exception {
        JsonArray markers = ok("GET", "/lab/markers", null).array();
        assertThat(markers).anySatisfy(item -> assertThat(item.getAsJsonObject().get("code").getAsString())
                .isEqualTo("sodium"));
        check("LabMarker", markers);
        JsonObject report = ok("POST", "/lab/reports", """
                {"day": "2026-04-22", "time": "07:15", "lab": "Town lab", "results": [
                  {"marker": "sodium", "name": "S_Natrium", "value": 143, "unit": "mmol/l", "low": 137, "high": 145},
                  {"marker": "mcv", "value": 79.8, "unit": "fl", "low": 82, "high": 98},
                  {"name": "Made-up marker", "value": 3.2, "unit": "U/l"}
                ], "files": [{"name": "page.png", "data": "%s"}]}
                """.formatted(png())).object();
        check("LabReport", report);
        String id = report.get("id").getAsString();
        assertThat(report.get("resultCount").getAsInt()).isEqualTo(3);
        assertThat(report.get("outOfRange").getAsInt()).isEqualTo(1);
        JsonArray results = report.getAsJsonArray("results");
        assertThat(results.get(1).getAsJsonObject().get("flag").getAsString()).isEqualTo("low");
        // a result named, not of the catalog, became a marker of the user's
        String own = results.get(2).getAsJsonObject().get("marker").getAsString();
        assertThat(own).startsWith("own_");
        assertThat(results.get(2).getAsJsonObject().get("markerName").getAsString()).isEqualTo("Made-up marker");
        String file = report.getAsJsonArray("files").get(0).getAsJsonObject().get("id").getAsString();
        assertThat(call("GET", "/lab/reports/" + id + "/files/" + file, null).status()).isEqualTo(200);

        assertThat(ok("GET", "/lab/reports", null).array()).anySatisfy(item ->
                assertThat(item.getAsJsonObject().get("id").getAsString()).isEqualTo(id));
        JsonArray history = ok("GET", "/lab/history/sodium", null).array();
        check("LabHistoryPoint", history);
        assertThat(history).singleElement().satisfies(point -> {
            assertThat(point.getAsJsonObject().get("day").getAsString()).isEqualTo("2026-04-22");
            assertThat(point.getAsJsonObject().get("value").getAsDouble()).isEqualTo(143);
        });
        assertThat(call("GET", "/lab/history/nonsense", null).status()).isEqualTo(404);

        // a change keeps what is not given; the file goes to the trash
        JsonObject changed = ok("PUT", "/lab/reports/" + id, "{\"lab\": \"Other lab\"}").object();
        assertThat(changed.get("resultCount").getAsInt()).isEqualTo(3);
        assertThat(changed.get("time").getAsString()).isEqualTo("07:15");
        assertThat(ok("DELETE", "/lab/reports/" + id + "/files/" + file, null).object().getAsJsonArray("files"))
                .isEmpty();
        assertThat(call("POST", "/lab/reports", "{\"lab\": \"No day\"}").status()).isEqualTo(400);
        assertThat(call("POST", "/lab/reports", "{\"day\": \"2026-04-22\", \"results\": [{\"marker\": \"nope\", "
                + "\"value\": 1}]}").status()).isEqualTo(400);
        call("DELETE", "/lab/reports/" + id, null);
        assertThat(call("GET", "/lab/reports/" + id, null).status()).isEqualTo(404);
    }

    @Test
    void theModelFillsABloodworkReportFromAPhotoNotSaved() throws Exception {
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        llm.enqueue(MockLLMResponse.toolCall("fill_report", """
                {"day": "2026-04-22", "lab": "Town lab", "results": [
                  {"marker": "sodium", "name": "S_Natrium", "value": 143, "unit": "mmol/l", "low": 137, "high": 145}]}"""),
                MockLLMResponse.text("Filled 1 result."));
        JsonObject answer = ok("POST", "/assistant/bloodwork", """
                {"messages": [{"role": "user", "text": "my blood test", "images": ["%s"]}]}
                """.formatted(png())).object();
        check("BloodworkAnswer", answer);
        JsonObject report = answer.getAsJsonObject("report");
        assertThat(report.has("id")).isFalse();
        assertThat(report.get("lab").getAsString()).isEqualTo("Town lab");
        assertThat(report.getAsJsonArray("results").get(0).getAsJsonObject().get("marker").getAsString())
                .isEqualTo("sodium");
    }

    @Test
    void theAssistantProposesAndTheProposalIsLogged() throws Exception {
        String apple = food(uniqueName("apple"), 52, 0.3);
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        llm.enqueue(MockLLMResponse.toolCall("propose_entries", "{\"entries\": [{\"food\": \"" + apple
                + "\", \"amount\": 150}]}"), MockLLMResponse.text("An apple."));
        JsonObject answer = ok("POST", "/assistant/log", """
                {"day": "%s", "messages": [{"role": "user", "text": "an apple", "images": ["%s"]}]}
                """.formatted(DAY, png())).object();
        assertThat(answer.get("text").getAsString()).isEqualTo("An apple.");
        JsonObject proposed = answer.getAsJsonArray("proposal").get(0).getAsJsonObject();
        assertThat(proposed.get("energy").getAsDouble()).isCloseTo(78, within(0.01));

        Map<String, Object> accept = new HashMap<>();
        accept.put("day", DAY);
        accept.put("mealGroup", "Snacks");
        accept.put("proposal", java.util.List.of(Map.of("food", proposed.getAsJsonObject("food").get("id").getAsString(),
                "amount", 150)));
        JsonArray entries = ok("POST", "/assistant/log/accept", ApiJson.GSON.toJson(accept)).array();
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).getAsJsonObject().get("mealGroup").getAsString()).isEqualTo("Snacks");
    }

    @Test
    void theRecipeAssistantsConversationIsKeptAndGoesWithTheRecipeWhenItIsSaved() throws Exception {
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        llm.enqueue(MockLLMResponse.toolCall("set_recipe_name", "{\"name\": \"Rice\"}"), MockLLMResponse.text("Named it."));
        ok("POST", "/assistant/recipe", """
                {"draft": {"ingredients": []}, "messages": [{"role": "user", "text": "Call it Rice"}]}
                """);

        JsonArray kept = ok("GET", "/assistant/recipe/chat/new", null).object().getAsJsonArray("messages");
        assertThat(kept).hasSize(2);
        assertThat(kept.get(0).getAsJsonObject().get("text").getAsString()).isEqualTo("Call it Rice");
        assertThat(kept.get(1).getAsJsonObject().get("role").getAsString()).isEqualTo("assistant");

        String apple = food(uniqueName("rice"), 130, 2.7);
        Answer created = call("POST", "/recipes", Map.of("chat", "adopt"), """
                {"name": "%s", "ingredients": [{"food": "%s", "amount": 100}]}
                """.formatted(uniqueName("Rice"), apple));
        assertThat(created.status()).isEqualTo(200);
        String recipe = created.object().get("id").getAsString();
        assertThat(ok("GET", "/assistant/recipe/chat/new", null).object().getAsJsonArray("messages")).isEmpty();
        assertThat(ok("GET", "/assistant/recipe/chat/" + recipe, null).object().getAsJsonArray("messages")).hasSize(2);

        ok("DELETE", "/assistant/recipe/chat/" + recipe, null);
        assertThat(ok("GET", "/assistant/recipe/chat/" + recipe, null).object().getAsJsonArray("messages")).isEmpty();
    }

    @Test
    void aReviewIsWrittenListedAndRemoved() throws Exception {
        createAI();
        assertThat(call("POST", "/reviews", "{\"period\": \"days\", \"from\": \"2026-07-01\"}").status())
                .isEqualTo(400);
        assertThat(call("POST", "/reviews", "{\"period\": \"days\", \"from\": \"2026-01-01\", "
                + "\"to\": \"2026-07-01\"}").status()).isEqualTo(400);
        llm.enqueue(MockLLMResponse.text("A **steady** week."));
        JsonObject review = ok("POST", "/reviews", """
                {"period": "week", "day": "2026-07-15", "question": "my fiber"}
                """).object();
        assertThat(review.get("period").getAsString()).isEqualTo("week");
        assertThat(review.get("from").getAsString()).isEqualTo("2026-07-13");
        assertThat(review.get("to").getAsString()).isEqualTo("2026-07-19");
        assertThat(review.get("text").getAsString()).isEqualTo("A **steady** week.");
        assertThat(review.get("question").getAsString()).isEqualTo("my fiber");
        assertThat(llm.lastCompletionRequest().getMessages("user").getFirst())
                .startsWith("Review my week from 2026-07-13 to 2026-07-19.").contains("I also ask: my fiber");

        String id = review.get("id").getAsString();
        JsonArray listed = ok("GET", "/reviews", null).array();
        assertThat(listed).anyMatch(r -> r.getAsJsonObject().get("id").getAsString().equals(id));
        assertThat(ok("GET", "/reviews/" + id, null).object().get("text").getAsString()).isEqualTo("A **steady** week.");
        ok("DELETE", "/reviews/" + id, null);
        assertThat(call("GET", "/reviews/" + id, null).status()).isEqualTo(404);
    }

    @Test
    void aPdfGoesToTheModelAsItsText() throws Exception {
        // not multimodal: the text of a PDF is enough
        createAI();
        llm.enqueue(MockLLMResponse.text("Read it."));
        String pdf = java.util.Base64.getEncoder().encodeToString(
                com.github.enerccio.nomd.domain.assistant.TestPdfs.text("Item  Serving  Energy  Fat  Carbs  Protein", "Big Burger  215 g  540 kcal"));
        JsonObject answer = ok("POST", "/assistant/foods", """
                {"messages": [{"role": "user", "text": "the burger", "documents": [{"name": "menu.pdf", "data": "%s"}]}]}
                """.formatted(pdf)).object();
        assertThat(answer.get("text").getAsString()).isEqualTo("Read it.");
        assertThat(llm.getCompletionRequests().getFirst().getLastMessage().content()).contains("Big Burger  215 g");

        // a scan needs a multimodal model
        String scan = java.util.Base64.getEncoder().encodeToString(com.github.enerccio.nomd.domain.assistant.TestPdfs.scan(1));
        assertThat(call("POST", "/assistant/foods", """
                {"messages": [{"role": "user", "documents": [{"name": "scan.pdf", "data": "%s"}]}]}
                """.formatted(scan)).status()).isEqualTo(409);
        assertThat(call("POST", "/assistant/foods", """
                {"messages": [{"role": "user", "documents": [{"name": "x.pdf", "data": "bm90IGEgcGRm"}]}]}
                """).status()).isEqualTo(400);
    }

    @Test
    void aBodyPhotoIsFetchedAndCanBePrivate() throws Exception {
        JsonObject photo = ok("POST", "/days/" + DAY + "/biometrics", """
                {"metric": "body_photo", "photo": "%s", "private": true}
                """.formatted(png())).object();
        assertThat(photo.get("hasPhoto").getAsBoolean()).isTrue();
        assertThat(photo.get("private").getAsBoolean()).isTrue();
        String id = photo.get("id").getAsString();

        ApiResponse image = dispatcher.handle(new ApiRequest("GET", ApiDispatcher.PREFIX + "/biometrics/" + id + "/photo", Map.of(),
                "Bearer " + token, null));
        assertThat(image.status()).isEqualTo(200);
        assertThat(image.contentType()).startsWith("image/");
        assertThat(image.body()).isNotEmpty();

        JsonObject shown = ok("PUT", "/biometrics/" + id, "{\"private\": false}").object();
        assertThat(shown.get("private").getAsBoolean()).isFalse();

        JsonObject weight = ok("POST", "/days/" + DAY + "/biometrics", "{\"metric\": \"weight\", \"value\": 70}").object();
        assertThat(weight.get("private").getAsBoolean()).isFalse();
        assertThat(call("GET", "/biometrics/" + weight.get("id").getAsString() + "/photo", null).status()).isEqualTo(404);
    }

    @Test
    void withoutAModelTheAssistantSaysSo() {
        Answer answer = call("POST", "/assistant/chat", "{\"day\": \"" + DAY + "\", \"messages\": [{\"text\": \"hi\"}]}");
        assertThat(answer.status()).isEqualTo(409);
    }

    private static String png() throws Exception {
        BufferedImage image = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }

    @Test
    void theDiaryAndItsSearchShowTheDaysBeforeTheStartOfTheTrackingClosed() throws Exception {
        String goose = food(uniqueName("christmas goose"), 300, 25);
        ok("POST", "/days/2025-12-24/entries", """
                {"food": "%s", "amount": 4, "portion": "1 piece", "mealGroup": "Dinner"}""".formatted(goose));
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setTrackingStart(java.time.LocalDate.of(2026, 6, 1));
        settingService.save(setting);
        try {
            JsonObject day = ok("GET", "/days/2025-12-24", null).object();
            assertThat(day.get("beforeStart").getAsBoolean()).isTrue();
            assertThat(day.get("completed").getAsBoolean()).isTrue();
            assertThat(day.getAsJsonArray("entries")).hasSize(1);
            String entry = day.getAsJsonArray("entries").get(0).getAsJsonObject().get("id").getAsString();
            assertThat(call("GET", "/calendar", Map.of("from", "2025-12-01", "to", "2025-12-31"), null).object()
                    .getAsJsonArray("logged").toString()).contains("2025-12-24");
            JsonArray found = call("GET", "/diary/search", Map.of("q", "christmas goose"), null).array();
            assertThat(found).hasSize(1);
            // shown, not changed
            assertThat(call("PUT", "/entries/" + entry, "{\"amount\": 1}").status()).isIn(404, 409);
            assertThat(call("POST", "/days/2025-12-24/entries", """
                    {"food": "%s", "amount": 1, "portion": "1 piece"}""".formatted(goose)).status()).isEqualTo(409);
            // a day after the start is as it was
            assertThat(ok("GET", "/days/2026-06-02", null).object().has("beforeStart")).isFalse();
        } finally {
            setting = settingService.getOrCreate(UserSetting.class);
            setting.setTrackingStart(null);
            settingService.save(setting);
        }
    }

    @Test
    void theUsersFoodsAreFoundByTheirNotesAndByTheModel() throws Exception {
        String tag = uniqueName("tag").replaceAll("[^A-Za-z0-9]", "");
        String soup = ok("POST", "/foods", """
                {"name": "Soup %s", "kind": "food", "category": "Soups", "notes": "Made for Christmas with grandma",
                 "nutrients": [{"code": "energy", "value": 60}]}""".formatted(tag)).object().get("id").getAsString();
        food("Bread " + tag, 250, 9);

        JsonArray found = call("GET", "/foods/find", Map.of("q", tag + " christmas", "hasNote", "true"), null).array();
        check("FoodSummary", found);
        assertThat(found).hasSize(1);
        assertThat(found.get(0).getAsJsonObject().get("id").getAsString()).isEqualTo(soup);
        assertThat(found.get(0).getAsJsonObject().get("notes").getAsString()).contains("grandma");
        assertThat(call("GET", "/foods/find", Map.of("q", tag, "kind", "recipe"), null).array()).isEmpty();
        assertThat(call("GET", "/foods/find", Map.of("q", tag, "nutrient", "energy", "min", "100", "sort", "name"),
                null).array()).hasSize(1);
        assertThat(call("GET", "/foods/find", Map.of("from", "2026-02-01", "to", "2026-01-01"), null).status())
                .isEqualTo(400);

        // the model searches, then shows the soup
        createAI();
        llm.enqueue(MockLLMResponse.toolCall("search_my_foods", "{\"words\": \"christmas\", \"hasNote\": true}"));
        llm.enqueue(MockLLMResponse.toolCall("show_foods", "{\"ids\": \"" + soup + "\"}"));
        llm.enqueue(MockLLMResponse.text("Your Christmas soup."));
        JsonObject answer = ok("POST", "/assistant/find", """
                {"kinds": ["food", "supplement"], "messages": [{"role": "user", "text": "the soup for Christmas"}]}
                """).object();
        assertThat(answer.get("text").getAsString()).isEqualTo("Your Christmas soup.");
        assertThat(answer.getAsJsonArray("foods")).hasSize(1);
        assertThat(answer.getAsJsonArray("foods").get(0).getAsJsonObject().get("id").getAsString()).isEqualTo(soup);
        // the model saw the soup's notes in the search
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content()).contains("Soup " + tag)
                .contains("grandma");
    }

    @Test
    void aPortionWithoutANameKeepsItsNameOrIsNamedByItsAmount() throws Exception {
        JsonObject food = ok("POST", "/foods", """
                {"name": "%s", "kind": "food", "portions": [{"name": "1 biscuit", "grams": 12}, {"name": " ", "grams": 30},
                 {"name": ""}]}
                """.formatted(uniqueName("Biscuit"))).object();
        JsonArray portions = food.getAsJsonArray("portions");
        assertThat(portions).hasSize(2);
        assertThat(portions.get(1).getAsJsonObject().get("name").getAsString()).isEqualTo("30 g");
        // sent back without its name, a portion keeps the one it has
        String key = portions.get(0).getAsJsonObject().get("key").getAsString();
        food = ok("PUT", "/foods/" + food.get("id").getAsString(), """
                {"portions": [{"key": "%s", "name": "", "grams": 12}]}
                """.formatted(key)).object();
        assertThat(food.getAsJsonArray("portions").get(0).getAsJsonObject().get("name").getAsString()).isEqualTo("1 biscuit");
    }

    @Test
    void aFoodKeepsSeveralPhotos() throws Exception {
        String id = ok("POST", "/foods", """
                {"name": "%s", "kind": "food", "nutrients": [{"code": "energy", "value": 100}]}
                """.formatted(uniqueName("Vitamin drops"))).object().get("id").getAsString();
        ok("PUT", "/foods/" + id + "/photo", "{\"photo\": \"%s\"}".formatted(png()));
        JsonObject food = ok("POST", "/foods/" + id + "/photos", "{\"photo\": \"%s\"}".formatted(png())).object();
        assertThat(food.getAsJsonArray("photos")).hasSize(2);
        String main = food.getAsJsonArray("photos").get(0).getAsString();
        String label = food.getAsJsonArray("photos").get(1).getAsString();
        assertThat(call("GET", "/foods/" + id + "/photos/" + label, Map.of(), null).status()).isEqualTo(200);
        assertThat(call("GET", "/foods/" + id + "/photos/nope", Map.of(), null).status()).isEqualTo(404);
        // the main photo replaced: the label stays
        food = ok("PUT", "/foods/" + id + "/photo", "{\"photo\": \"%s\"}".formatted(png())).object();
        assertThat(food.getAsJsonArray("photos")).hasSize(2);
        assertThat(food.getAsJsonArray("photos").get(1).getAsString()).isEqualTo(label);
        assertThat(food.getAsJsonArray("photos").get(0).getAsString()).isNotEqualTo(main);
        food = ok("DELETE", "/foods/" + id + "/photos/" + food.getAsJsonArray("photos").get(0).getAsString(), null).object();
        assertThat(food.getAsJsonArray("photos").asList()).singleElement()
                .satisfies(photo -> assertThat(photo.getAsString()).isEqualTo(label));
        assertThat(food.get("hasPhoto").getAsBoolean()).isTrue();
    }

    @Test
    void aDeepFriedRecipeCountsTheOilTheFoodTookIn() throws Exception {
        String tag = uniqueName("fry").replaceAll("[^A-Za-z0-9]", "");
        String oil = ok("POST", "/foods", """
                {"name": "Frying oil %s", "kind": "food", "nutrients": [{"code": "energy", "value": 900}, {"code": "fat", "value": 100}]}
                """.formatted(tag)).object().get("id").getAsString();
        String potatoes = ok("POST", "/foods", """
                {"name": "Potatoes %s", "kind": "food", "nutrients": [{"code": "energy", "value": 80}]}
                """.formatted(tag)).object().get("id").getAsString();
        // 1000 g of oil, 940 g after with 5 g of crumbs in it, 3 g spattered: the fries took in 62 g
        JsonObject recipe = ok("POST", "/recipes", """
                {"name": "Fries %s", "finalWeight": 400, "ingredients": [{"food": "%s", "amount": 500}],
                 "frying": {"oil": "%s", "before": 1000, "after": 940, "crumbs": 5, "loss": 3, "note": "battered"}}
                """.formatted(tag, potatoes, oil)).object();
        String id = recipe.get("id").getAsString();
        assertThat(recipe.getAsJsonArray("ingredients")).hasSize(1);
        JsonObject frying = recipe.getAsJsonObject("frying");
        assertThat(frying.getAsJsonObject("oil").get("id").getAsString()).isEqualTo(oil);
        assertThat(frying.get("uptake").getAsDouble()).isEqualTo(62.0);
        assertThat(frying.get("note").getAsString()).isEqualTo("battered");
        assertThat(recipe.get("rawWeight").getAsDouble()).isEqualTo(562.0);
        // (500 × 0.8 + 62 × 9) kcal in 400 g
        assertThat(recipe.get("energy").getAsDouble()).isCloseTo((400 + 558) / 4.0, within(0.1));

        // a change that says nothing of the frying keeps it; new weights count again
        recipe = ok("PUT", "/recipes/" + id, "{\"finalWeight\": 380}").object();
        assertThat(recipe.getAsJsonObject("frying").get("uptake").getAsDouble()).isEqualTo(62.0);
        recipe = ok("PUT", "/recipes/" + id, """
                {"ingredients": [{"food": "%s", "amount": 500}], "frying": {"oil": "%s", "before": 1000, "after": 950}}
                """.formatted(potatoes, oil)).object();
        assertThat(recipe.getAsJsonObject("frying").get("uptake").getAsDouble()).isEqualTo(50.0);
        assertThat(recipe.getAsJsonObject("frying").has("crumbs")).isFalse();

        JsonObject preview = ok("POST", "/recipes/preview", """
                {"finalWeight": 400, "ingredients": [{"food": "%s", "amount": 500}],
                 "frying": {"oil": "%s", "before": 1000, "after": 900}}
                """.formatted(potatoes, oil)).object();
        assertThat(preview.get("rawWeight").getAsDouble()).isEqualTo(600.0);

        // the model estimates the crumbs and the loss; nothing is saved
        createAI();
        llm.enqueue(MockLLMResponse.toolCall("set_frying_estimate", "{\"crumbs\": 4, \"loss\": 2, \"reason\": \"Little sediment.\"}"));
        llm.enqueue(MockLLMResponse.text("About 4 g of crumbs and 2 g spattered: the fries took in 52 g."));
        JsonObject estimate = ok("POST", "/assistant/frying", """
                {"draft": {"name": "Fries", "ingredients": [{"food": "%s", "amount": 500}], "finalWeight": 400},
                 "frying": {"oil": "%s", "before": 1000, "after": 950},
                 "message": {"role": "user", "text": "deep fried for 6 minutes"}}
                """.formatted(potatoes, oil)).object();
        assertThat(estimate.get("crumbs").getAsDouble()).isEqualTo(4.0);
        assertThat(estimate.get("loss").getAsDouble()).isEqualTo(2.0);
        assertThat(estimate.get("reason").getAsString()).isEqualTo("Little sediment.");
        assertThat(llm.getCompletionRequests().getFirst().getMessages().getFirst().content())
                .contains("Oil before frying: 1000 g").contains("Potatoes " + tag);
        assertThat(ok("GET", "/foods/" + id, null).object().getAsJsonObject("frying").has("crumbs")).isFalse();

        // an object without oil: not fried any more
        recipe = ok("PUT", "/recipes/" + id, "{\"frying\": {}}").object();
        assertThat(recipe.has("frying")).isFalse();
        assertThat(recipe.get("rawWeight").getAsDouble()).isEqualTo(500.0);
    }

    /** The calls of another user. */
    private void as(User user) throws Exception {
        loginAs(user);
        token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.WRITE), null).token();
    }

    @Test
    void foodsAndMealsAreSharedBetweenUsers() throws Exception {
        User cook = createUser();
        User guest = createUser();
        as(cook);
        String rice = food("Shared rice", 130, 3);
        String curry = ok("POST", "/recipes", """
                {"name": "Shared curry", "ingredients": [{"food": "%s", "amount": 200}]}
                """.formatted(rice)).object().get("id").getAsString();
        assertThat(call("POST", "/shares", "{\"food\": \"%s\", \"to\": \"nobody at all\"}".formatted(curry)).status()).isEqualTo(404);
        assertThat(call("POST", "/shares", "{\"to\": \"%s\"}".formatted(guest.getLogin())).status()).isEqualTo(400);
        ok("POST", "/shares", "{\"food\": \"%s\", \"to\": \"%s\", \"message\": \"Good one\"}".formatted(curry, guest.getLogin()));
        String entry = ok("POST", "/days/" + DAY + "/entries", "{\"food\": \"%s\", \"amount\": 100, \"mealGroup\": \"Lunch\"}"
                .formatted(rice)).object().get("id").getAsString();
        ok("POST", "/shares", "{\"entries\": [\"%s\"], \"to\": \"%s\"}".formatted(entry, guest.getLogin()));

        as(guest);
        JsonArray received = ok("GET", "/shares", null).object().getAsJsonArray("received");
        assertThat(received).hasSize(2);
        JsonObject meal = received.get(0).getAsJsonObject();
        JsonObject recipe = received.get(1).getAsJsonObject();
        assertThat(meal.get("name").getAsString()).isEqualTo("Lunch");
        assertThat(recipe.get("message").getAsString()).isEqualTo("Good one");
        String path = "/shares/" + recipe.get("id").getAsString();
        JsonObject look = ok("GET", path, null).object();
        assertThat(look.get("copied").getAsInt()).isEqualTo(1);
        assertThat(look.has("mine")).isFalse();
        String mine = ok("POST", path + "/accept", "{}").object().get("food").getAsString();
        assertThat(ok("GET", "/foods/" + mine, null).object().get("sharedBy").getAsString()).isNotBlank();
        assertThat(call("POST", path + "/accept", "{}").status()).isEqualTo(404);

        path = "/shares/" + meal.get("id").getAsString();
        // the rice came with the recipe
        assertThat(ok("GET", path, null).object().get("copied").getAsInt()).isZero();
        assertThat(call("POST", path + "/accept", "{}").status()).isEqualTo(400);
        ok("POST", path + "/accept", "{\"day\": \"%s\", \"mealGroup\": \"Dinner\"}".formatted(DAY));
        assertThat(ok("GET", "/days/" + DAY, null).object().toString()).contains("Shared rice");

        as(cook);
        assertThat(ok("GET", "/shares", null).object().getAsJsonArray("sent")).hasSize(2)
                .allMatch(s -> s.getAsJsonObject().get("status").getAsString().equals("accepted"));
        ok("POST", "/shares", "{\"food\": \"%s\", \"to\": \"%s\"}".formatted(curry, guest.getLogin()));
        as(guest);
        JsonObject update = ok("GET", "/shares", null).object().getAsJsonArray("received").get(0).getAsJsonObject();
        assertThat(update.get("update").getAsBoolean()).isTrue();
        path = "/shares/" + update.get("id").getAsString();
        assertThat(ok("GET", path, null).object().getAsJsonObject("mine").get("id").getAsString()).isEqualTo(mine);
        assertThat(ok("POST", path + "/accept", "{\"update\": true}").object().get("food").getAsString()).isEqualTo(mine);
    }

    // --- the inventory ---

    @Autowired
    private InventoryApi inventoryApi;

    @Autowired
    private ReceiptsApi receiptsApi;

    @Autowired
    private CookingApi cookingApi;

    @Autowired
    private ShoppingApi shoppingApi;

    @Autowired
    private PlannerApi plannerApi;

    /** A user with nothing at home. */
    private void loginAnother() throws Exception {
        login();
        token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.WRITE), null).token();
    }

    @Test
    void theModelSuggestsWhatToEatAndCookAndItsChangesAreConfirmed() throws Exception {
        createAI();
        assertThat(ok("POST", "/assistant/eat", "{\"day\": \"2026-07-02\"}").object().get("state").getAsString())
                .isEqualTo("unused");
        assertThat(ok("GET", "/inventory/cookable", null).object().getAsJsonArray("recipes")).isEmpty();
        String cheese = food(uniqueName("cheese"), 350, 25);
        String bread = food(uniqueName("bread"), 250, 8);
        String toast = ok("POST", "/recipes", """
                {"name": "%s", "ingredients": [{"food": "%s", "amount": 50}, {"food": "%s", "amount": 80}]}
                """.formatted(uniqueName("toast"), cheese, bread)).object().get("id").getAsString();
        JsonObject lot = ok("POST", "/inventory/items",
                "{\"food\": \"%s\", \"amount\": 2, \"size\": 100}".formatted(cheese)).object();
        JsonObject home = ok("GET", "/inventory", null).object();
        String today = home.get("today").getAsString();

        llm.enqueue(MockLLMResponse.toolCall("suggest_meals", """
                {"meals": [{"title": "Cheese", "why": "It is there.", "foods": [{"food": "%s", "packages": 0.5}]}]}"""
                .formatted(cheese)), MockLLMResponse.text("Cheese."));
        JsonObject eat = ok("POST", "/assistant/eat", "{\"day\": \"%s\", \"wish\": \"quick\", \"without\": [\"Soup\"]}"
                .formatted(today)).object();
        assertThat(eat.get("day").getAsString()).isEqualTo(today);
        JsonObject idea = eat.getAsJsonArray("ideas").get(0).getAsJsonObject();
        assertThat(idea.get("energy").getAsDouble()).isEqualTo(175);
        assertThat(idea.getAsJsonArray("foods").get(0).getAsJsonObject().get("item").getAsString())
                .isEqualTo(lot.get("id").getAsString());
        JsonObject planned = ok("POST", "/assistant/log/accept", """
                {"day": "%s", "planned": true, "proposal": [{"food": "%s", "amount": 50}]}""".formatted(today, cheese))
                .array().get(0).getAsJsonObject();
        assertThat(planned.get("planned").getAsBoolean()).isTrue();

        JsonObject match = ok("GET", "/inventory/cookable", null).object().getAsJsonArray("recipes").get(0).getAsJsonObject();
        assertThat(match.get("have").getAsInt()).isEqualTo(1);
        assertThat(match.getAsJsonArray("missing").get(0).getAsJsonObject().get("food").getAsString()).isEqualTo(bread);
        llm.enqueue(MockLLMResponse.toolCall("pick_recipes", """
                {"recipes": [{"recipe": "%s", "covers": [{"ingredient": "%s", "kind": "replacement"}]}]}"""
                .formatted(toast, bread)), MockLLMResponse.text("Toast."));
        JsonObject cook = ok("POST", "/assistant/cook", "{}").object();
        assertThat(cook.getAsJsonArray("ideas").get(0).getAsJsonObject().getAsJsonArray("covers")).hasSize(1);

        String number = "#" + stockService.lot(lot.get("id").getAsString()).item().getId();
        llm.enqueue(MockLLMResponse.toolCall("inventory_take", "{\"item\": \"" + number
                + "\", \"reason\": \"eaten\", \"amount\": 1}")
                .andToolCall("inventory_add", "{\"food\": \"" + bread + "\", \"place\": \"room\"}"),
                MockLLMResponse.text("Confirm it below."));
        JsonArray changes = ok("POST", "/assistant/chat", """
                {"day": "%s", "messages": [{"role": "user", "text": "I ate one cheese"}]}""".formatted(today)).object()
                .getAsJsonArray("changes");
        assertThat(changes).hasSize(2);
        assertThat(ok("GET", "/inventory/items/" + lot.get("id").getAsString(), null).object().get("left").getAsDouble())
                .isEqualTo(2);
        JsonObject added = changes.get(1).getAsJsonObject();
        String confirmed = """
                {"proposals": [{"kind": "take", "item": "%s", "reason": "eaten", "amount": 1},
                  {"kind": "add", "food": "%s", "place": "%s"}]}""".formatted(lot.get("id").getAsString(), bread,
                added.get("place").getAsString());
        assertThat(ok("POST", "/inventory/proposals", confirmed).array()).hasSize(2);
        assertThat(ok("GET", "/inventory/items/" + lot.get("id").getAsString(), null).object().get("left").getAsDouble())
                .isEqualTo(1);
        assertThat(call("POST", "/inventory/proposals", "{\"proposals\": [{\"kind\": \"take\"}]}").status()).isEqualTo(400);

        // a key that only reads can look, not change
        String writing = token;
        token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.READ), null).token();
        ok("GET", "/inventory/cookable", null);
        assertThat(call("POST", "/inventory/proposals", confirmed).status()).isEqualTo(403);
        token = writing;
    }

    /** The conversation once the model has answered. */
    private JsonObject planner(String id) throws Exception {
        JsonObject chat = ok("GET", "/assistant/planner/" + id, null).object();
        for (int i = 0; i < 500 && chat.get("working").getAsBoolean(); i++) {
            Thread.sleep(20);
            chat = ok("GET", "/assistant/planner/" + id, null).object();
        }
        assertThat(chat.get("working").getAsBoolean()).isFalse();
        return chat;
    }

    @Test
    void aDishIsTalkedOverWithTheCookingPlannerAndConfirmed() throws Exception {
        loginAnother();
        assertThat(ok("GET", "/assistant/planner", null).object().get("model").getAsBoolean()).isFalse();
        assertThat(call("POST", "/assistant/planner", "{\"text\": \"Tacos\"}").status()).isEqualTo(409);
        createAI();
        String beef = food(uniqueName("beef"), 200, 20);
        String wrap = food(uniqueName("wrap"), 300, 8);
        String lard = food(uniqueName("lard"), 900, 0);
        String at = ok("POST", "/inventory/items", "{\"food\": \"%s\", \"amount\": 1, \"size\": 300}".formatted(lard)).object()
                .get("id").getAsString();
        String number = "#" + stockService.lot(at).item().getId();
        String name = uniqueName("Tacos");
        llm.enqueue(MockLLMResponse.toolCall("ask_user", """
                        {"questions": [{"question": "What meat?", "choices": [{"text": "Beef"}, {"text": "Pork", "detail": "fatter"}]}]}"""),
                MockLLMResponse.text("What meat?"));
        String id = java.util.UUID.randomUUID().toString();
        JsonObject begun = ok("POST", "/assistant/planner", "{\"id\": \"%s\", \"text\": \"Tacos\"}".formatted(id)).object();
        assertThat(begun.get("id").getAsString()).isEqualTo(id);
        JsonObject asked = planner(id).getAsJsonArray("questions").get(0).getAsJsonObject();
        assertThat(asked.getAsJsonArray("choices")).hasSize(2);

        llm.enqueue(MockLLMResponse.toolCall("propose_dish", """
                        {"name": "%s", "servings": 2, "portions": 2, "steps": "1. Fry.", "writtenBy": "user", "ingredients": [
                          {"food": "%s", "amount": 300}, {"food": "%s", "amount": 100, "insteadOf": "corn tortillas", "effect": "softer"},
                          {"name": "epazote", "amount": 5}], "atHome": [{"ingredient": "%s", "item": "%s"}]}"""
                        .formatted(name, beef, wrap, wrap, number)), MockLLMResponse.text("Here."));
        ok("POST", "/assistant/planner/" + id, "{\"text\": \"Beef\"}");
        JsonObject dish = planner(id).getAsJsonArray("dishes").get(0).getAsJsonObject();
        assertThat(dish.get("state").getAsString()).isEqualTo("proposed");
        assertThat(dish.get("energy").getAsDouble()).isEqualTo(450);
        assertThat(dish.getAsJsonArray("unknown").get(0).getAsString()).isEqualTo("epazote");
        assertThat(dish.getAsJsonArray("items")).hasSize(3);
        assertThat(dish.getAsJsonArray("items").toString()).contains("corn tortillas").contains("softer");
        assertThat(dish.getAsJsonArray("standIns").get(0).getAsJsonObject().get("accepted").getAsBoolean()).isTrue();

        String path = "/assistant/planner/" + id + "/dishes/1";
        String day = ok("GET", "/inventory", null).object().get("today").getAsString();
        dish = ok("PUT", path, "{\"portions\": 4, \"day\": \"%s\", \"standIns\": []}".formatted(day)).object()
                .getAsJsonArray("dishes").get(0).getAsJsonObject();
        assertThat(dish.get("day").getAsString()).isEqualTo(day);
        assertThat(dish.getAsJsonArray("standIns").get(0).getAsJsonObject().get("accepted").getAsBoolean()).isFalse();
        // the day stays when only the portions are given, and goes when asked to
        assertThat(ok("PUT", path, "{\"portions\": 2}").json().toString()).contains("\"day\":\"" + day);
        assertThat(ok("PUT", path, "{\"someDay\": true}").object().getAsJsonArray("dishes").get(0).getAsJsonObject().has("day"))
                .isFalse();
        assertThat(call("PUT", path, "{\"portions\": -1}").status()).isEqualTo(400);
        assertThat(call("PUT", "/assistant/planner/" + id + "/dishes/7", "{}").status()).isEqualTo(400);

        dish = ok("POST", path + "/confirm", "{}").object().getAsJsonArray("dishes").get(0).getAsJsonObject();
        assertThat(dish.get("state").getAsString()).isEqualTo("confirmed");
        assertThat(dish.get("planned").getAsBoolean()).isTrue();
        String saved = dish.getAsJsonObject("saved").get("id").getAsString();
        JsonObject again = ok("POST", path + "/confirm", "{}").object().getAsJsonArray("dishes").get(0).getAsJsonObject();
        assertThat(again.getAsJsonObject("saved").get("id").getAsString()).isEqualTo(saved);
        assertThat(ok("GET", "/shopping/list", null).json().toString()).contains(name).contains("epazote");
        assertThat(call("DELETE", path, null).status()).isEqualTo(400);
        assertThat(ok("GET", "/assistant/planner", null).object().getAsJsonArray("chats").get(0).getAsJsonObject().get("title")
                .getAsString()).isEqualTo(name);

        // another user's is not there
        String mine = token;
        loginAnother();
        assertThat(call("GET", "/assistant/planner/" + id, null).status()).isEqualTo(404);
        assertThat(call("POST", path + "/confirm", "{}").status()).isEqualTo(404);
        token = mine;
        ok("DELETE", "/assistant/planner/" + id, null);
        assertThat(call("GET", "/assistant/planner/" + id, null).status()).isEqualTo(404);
        assertThat(ok("GET", "/foods/" + saved, null).object().get("name").getAsString()).isEqualTo(name);
    }

    /** Every call of the inventory is in openapi.yaml, and every one there is a route. */
    @Test
    void theInventorysCallsAreTheDocumentedOnes() throws Exception {
        String text = new String(getClass().getResourceAsStream("/nomd-protocol/openapi.yaml").readAllBytes(),
                StandardCharsets.UTF_8);
        java.util.Set<String> documented = new java.util.TreeSet<>();
        String path = null;
        for (String line : text.lines().toList()) {
            if (line.matches("  /\\S+:")) {
                path = line.strip().replaceAll(":$", "");
            } else if (path != null && line.matches("    (get|post|put|delete):") && (path.startsWith("/inventory")
                    || path.startsWith("/shopping") || path.startsWith("/receipts") || path.equals("/foods/{food}/stock")
                    || path.equals("/foods/{food}/cooking") || path.startsWith("/cookings") || path.startsWith("/plans")
                    || path.startsWith("/assistant/planner") || path.equals("/entries/{entry}/stock") || path.equals("/statistics/wasted"))) {
                documented.add(line.strip().replace(":", "").toUpperCase(java.util.Locale.ROOT) + " " + path);
            }
        }
        java.util.Set<String> routes = new java.util.TreeSet<>();
        for (NomdApi.Area area : List.of(inventoryApi, receiptsApi, cookingApi, shoppingApi, plannerApi)) {
            area.routes().forEach(route -> routes.add(route.route().method() + " " + route.route().path()));
        }
        assertThat(routes).isEqualTo(documented);
    }

    @Test
    void foodIsAddedTakenByEntriesAndThrownAway() throws Exception {
        loginAnother();
        String yogurt = food(uniqueName("yogurt"), 60, 10);
        JsonObject inventory = ok("GET", "/inventory", null).object();
        assertThat(inventory.getAsJsonArray("places")).hasSize(4);
        String fridge = null;
        for (var place : inventory.getAsJsonArray("places")) {
            if (place.getAsJsonObject().has("kind") && place.getAsJsonObject().get("kind").getAsString().equals("fridge")) {
                fridge = place.getAsJsonObject().get("id").getAsString();
            }
        }
        String shelf = ok("POST", "/inventory/places", "{\"name\": \"Top shelf\", \"kind\": \"fridge\"}").object()
                .get("id").getAsString();
        ok("PUT", "/inventory/places/" + shelf, "{\"name\": \"Upper shelf\"}");
        ok("POST", "/inventory/places/arrange", "{\"places\": [\"" + shelf + "\"]}");

        String until = LocalDate.now().plusDays(2).toString();
        String added = "{\"food\": \"%s\", \"amount\": 3, \"size\": 150, \"place\": \"%s\", \"until\": \"%s\", "
                + "\"dateKind\": \"use_by\", \"key\": \"%s\"}";
        String key = java.util.UUID.randomUUID().toString();
        JsonObject lot = ok("POST", "/inventory/items", added.formatted(yogurt, shelf, until, key)).object();
        String id = lot.get("id").getAsString();
        assertThat(ok("POST", "/inventory/items", added.formatted(yogurt, shelf, until, key)).object().get("id")
                .getAsString()).isEqualTo(id);
        assertThat(lot.get("measure").getAsDouble()).isEqualTo(450);
        assertThat(lot.get("expiring").getAsBoolean()).isTrue();

        String today = ok("GET", "/inventory", null).object().get("today").getAsString();
        JsonObject entry = ok("POST", "/days/" + today + "/entries", "{\"food\": \"%s\", \"amount\": 75}"
                .formatted(yogurt)).object();
        String entryId = entry.get("id").getAsString();
        JsonObject taken = entry.getAsJsonArray("stock").get(0).getAsJsonObject();
        assertThat(taken.get("amount").getAsDouble()).isEqualTo(0.5);
        assertThat(taken.get("placeName").getAsString()).isEqualTo("Upper shelf");
        JsonObject inStock = ok("GET", "/foods/" + yogurt + "/stock", null).object();
        assertThat(inStock.getAsJsonArray("items")).hasSize(2);
        assertThat(inStock.getAsJsonArray("items").get(0).getAsJsonObject().has("openedOn")).isTrue();
        assertThat(inStock.getAsJsonObject("remembered").get("size").getAsDouble()).isEqualTo(150);
        // the switch, before and after
        entry = ok("PUT", "/entries/" + entryId + "/stock", "{\"fromStock\": false}").object();
        assertThat(entry.has("stock")).isFalse();
        assertThat(entry.get("notFromStock").getAsBoolean()).isTrue();
        assertThat(ok("GET", "/inventory/items/" + id, null).object().get("left").getAsDouble()).isEqualTo(3);
        entry = ok("POST", "/days/" + today + "/entries", "{\"food\": \"%s\", \"amount\": 75, \"fromStock\": false}"
                .formatted(yogurt)).object();
        assertThat(entry.has("stock")).isFalse();

        String last = food(uniqueName("last"), 60, 4);
        ok("POST", "/inventory/items", "{\"food\": \"%s\", \"amount\": 1, \"size\": 100}".formatted(last));
        assertThat(ok("POST", "/days/" + today + "/entries", "{\"food\": \"%s\", \"amount\": 50}".formatted(last)).object()
                .has("lastOne")).isFalse();
        assertThat(ok("POST", "/days/" + today + "/entries", "{\"food\": \"%s\", \"amount\": 80}".formatted(last)).object()
                .get("lastOne").getAsBoolean()).isTrue();

        JsonObject opened = ok("POST", "/inventory/items/" + id + "/open", "{}").object();
        assertThat(opened.get("left").getAsDouble()).isEqualTo(1);
        String openedId = opened.get("id").getAsString();
        ok("POST", "/inventory/items/" + openedId + "/take", "{\"amount\": 0.25}");
        ok("POST", "/inventory/items/" + openedId + "/discard", "{}");
        assertThat(ok("GET", "/statistics/wasted", null).object().get("grams").getAsDouble()).isEqualTo(112.5);
        assertThat(ok("POST", "/inventory/items/" + openedId + "/restore", "{}").object().get("left").getAsDouble())
                .isEqualTo(0.75);
        assertThat(ok("GET", "/inventory/items/" + openedId + "/moves", null).array().size()).isGreaterThan(1);
        ok("POST", "/inventory/items/" + id + "/move", "{\"place\": \"%s\", \"amount\": 1}".formatted(fridge));
        JsonObject changed = ok("PUT", "/inventory/items/" + id, "{\"left\": 2, \"note\": \"for lunch\", \"openDays\": 4}")
                .object();
        assertThat(changed.get("left").getAsDouble()).isEqualTo(2);
        assertThat(changed.get("until").getAsString()).isEqualTo(until);
        assertThat(changed.get("openDays").getAsInt()).isEqualTo(4);
        changed = ok("PUT", "/inventory/items/" + id, "{\"noDate\": true}").object();
        assertThat(changed.has("until")).isFalse();
        assertThat(changed.get("openDays").getAsInt()).isEqualTo(4);
        assertThat(ok("PUT", "/inventory/items/" + id, "{\"level\": \"low\"}").object().get("unit").getAsString())
                .isEqualTo("staple");
        // it ran out: every lot, and taken back
        assertThat(ok("POST", "/inventory/items/" + openedId + "/ranout", "{}").object().get("left").getAsDouble()).isZero();
        assertThat(ok("GET", "/inventory/used-up", null).array()).hasSize(2);
        assertThat(ok("GET", "/inventory/items/" + openedId + "/moves", null).array().get(0).getAsJsonObject()
                .get("ranOut").getAsBoolean()).isTrue();
        assertThat(ok("POST", "/inventory/items/" + openedId + "/restore", "{}").object().get("left").getAsDouble())
                .isEqualTo(0.75);
        assertThat(ok("GET", "/inventory/used-up", null).array()).hasSize(1);
        ok("DELETE", "/inventory/items/" + id, null);
        assertThat(call("GET", "/inventory/items/" + id, null).status()).isEqualTo(404);
        ok("DELETE", "/inventory/places/" + shelf, null);
        ok("PUT", "/inventory/settings", "{\"warnDays\": 5, \"readPhotos\": false}");
        assertThat(ok("GET", "/inventory", null).object().getAsJsonObject("settings").get("warnDays").getAsInt()).isEqualTo(5);
    }

    @Test
    void theBasketOfATripIsPutAwayAtHome() throws Exception {
        loginAnother();
        ok("PUT", "/inventory/settings", "{\"readPhotos\": false}");
        String bananas = food(uniqueName("bananas"), 89, 1);
        // 29...: a shop's own code, asked of nobody
        String scan = "{\"key\": \"%s\", \"barcode\": \"2912345000000\"}";
        String key = java.util.UUID.randomUUID().toString();
        JsonObject first = ok("POST", "/shopping/trips/open/scan", scan.formatted(key)).object();
        assertThat(first.get("lookup").getAsString()).isEqualTo("not_found");
        ok("PUT", "/shopping/scans/" + key + "/photos/front", "{\"photo\": \"%s\"}".formatted(png()));
        JsonObject counted = ok("POST", "/shopping/scans/" + key + "/count", "{\"key\": \"%s\", \"amount\": 1}"
                .formatted(java.util.UUID.randomUUID())).object();
        assertThat(counted.get("left").getAsDouble()).isEqualTo(2);
        ok("POST", "/shopping/trips/open/scan", "{\"key\": \"%s\", \"food\": \"%s\"}"
                .formatted(java.util.UUID.randomUUID(), bananas));
        JsonObject trip = ok("POST", "/shopping/trips", "{\"shop\": \"Corner shop\"}").object();
        assertThat(trip.getAsJsonArray("items")).hasSize(2);
        assertThat(ok("GET", "/inventory", null).object().getAsJsonArray("items")).isEmpty();
        String id = first.getAsJsonObject("item").get("id").getAsString();
        assertThat(call("GET", "/inventory/items/" + id + "/photos/front", null).status()).isEqualTo(200);
        assertThat(call("GET", "/inventory/items/" + id + "/photos/date", null).status()).isEqualTo(404);
        assertThat(ok("POST", "/shopping/trips/open/done", "{}").object().get("open").getAsBoolean()).isFalse();
        assertThat(call("GET", "/shopping/trips/open", null).status()).isEqualTo(404);
        JsonObject inventory = ok("GET", "/inventory", null).object();
        assertThat(inventory.getAsJsonArray("items")).hasSize(2);
        assertThat(inventory.has("trip")).isFalse();
        String place = inventory.getAsJsonArray("places").get(1).getAsJsonObject().get("id").getAsString();
        ok("PUT", "/inventory/items/" + id, "{\"food\": \"%s\"}".formatted(food(uniqueName("cheese"), 350, 25)));
        JsonObject put = ok("POST", "/inventory/items/" + id + "/put", "{\"place\": \"%s\", \"amount\": 1, \"until\": \"%s\", "
                .formatted(place, LocalDate.now().plusDays(9)) + "\"dateKind\": \"best_before\"}").object();
        assertThat(put.get("waiting").getAsBoolean()).isFalse();
        assertThat(ok("GET", "/inventory/items/" + id, null).object().get("proposedPlace").getAsString()).isEqualTo(place);
        assertThat(ok("GET", "/inventory/barcode/2912345000000", null).object().get("lookup").getAsString()).isEqualTo("found");
        assertThat(ok("GET", "/inventory/loose", null).array()).hasSizeGreaterThanOrEqualTo(1);
        // another user sees none of it
        String mine = token;
        loginAnother();
        assertThat(call("GET", "/inventory/items/" + id, null).status()).isEqualTo(404);
        assertThat(call("POST", "/inventory/items/" + id + "/discard", "{}").status()).isEqualTo(404);
        assertThat(call("PUT", "/shopping/scans/" + key + "/photos/front", "{\"photo\": \"%s\"}".formatted(png())).status())
                .isEqualTo(404);
        assertThat(token).isNotEqualTo(mine);
    }

    @Test
    void aReceiptIsReadCorrectedAndConfirmed() throws Exception {
        loginAnother();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDefaultModel(ai.getId());
        settingService.save(setting);
        String today = ok("GET", "/inventory", null).object().get("today").getAsString();
        String bananas = food(uniqueName("bananas"), 89, 1);
        ok("POST", "/shopping/trips/open/scan", "{\"key\": \"%s\", \"food\": \"%s\"}"
                .formatted(java.util.UUID.randomUUID(), bananas));
        ok("POST", "/shopping/trips/open/scan", "{\"key\": \"%s\", \"food\": \"%s\"}"
                .formatted(java.util.UUID.randomUUID(), food(uniqueName("tea"), 1, 0)));
        String read = """
                {"shop": "Corner shop", "date": "%s", "time": "17:42", "total": 80, "currency": "CZK", "lines": [
                 {"text": "BANANY", "name": "Bananas", "kind": "food", "amount": 800, "unit": "gram", "price": 24},
                 {"text": "UDON 200G", "name": "Udon", "kind": "food", "amount": 2, "unit": "package", "packageGrams": 200, "price": 50},
                 {"text": "ZALOHA", "kind": "deposit", "price": 3}]}""".formatted(today);
        llm.enqueue(MockLLMResponse.toolCall("fill_receipt", read), MockLLMResponse.toolCall("match_lines",
                "{\"matches\": [{\"line\": 1, \"scanned\": 1}]}"), MockLLMResponse.text("Read."));
        assertThat(call("POST", "/receipts", "{\"files\": []}").status()).isEqualTo(400);
        assertThat(call("POST", "/receipts", "{\"files\": [{\"data\": \"bm8=\"}]}").status()).isEqualTo(400);
        String key = java.util.UUID.randomUUID().toString();
        String add = "{\"key\": \"%s\", \"files\": [{\"data\": \"%s\"}]}";
        String id = ok("POST", "/receipts", add.formatted(key, png())).object().get("id").getAsString();
        assertThat(ok("POST", "/receipts", add.formatted(key, png())).object().get("id").getAsString()).isEqualTo(id);
        String path = "/receipts/" + id;
        JsonObject receipt = null;
        for (int i = 0; i < 100; i++) {
            receipt = ok("GET", path, null).object();
            if (receipt.get("status").getAsString().equals("draft")) {
                break;
            }
            Thread.sleep(50);
        }
        assertThat(receipt.get("status").getAsString()).as(receipt.toString()).isEqualTo("draft");
        JsonObject first = receipt.getAsJsonArray("lines").get(0).getAsJsonObject();
        assertThat(first.get("effect").getAsString()).isEqualTo("weighs");
        assertThat(first.get("match").getAsString()).isEqualTo("scanned");
        assertThat(receipt.getAsJsonArray("notPaid")).hasSize(1);
        assertThat(receipt.get("difference").getAsDouble()).isEqualTo(-3);
        assertThat(ok("GET", "/inventory", null).object().getAsJsonArray("receipts")).hasSize(1);
        String file = receipt.getAsJsonArray("files").get(0).getAsJsonObject().get("id").getAsString();
        assertThat(call("GET", path + "/files/" + file, null).status()).isEqualTo(200);
        assertThat(call("GET", path + "/files/nothing", null).status()).isEqualTo(404);

        ok("PUT", path, "{\"total\": 77, \"shop\": \"The corner\"}");
        String udon = food(uniqueName("udon"), 130, 4);
        receipt = ok("PUT", path + "/lines/2", "{\"food\": \"%s\", \"size\": 210}".formatted(udon)).object();
        assertThat(receipt.has("difference")).isFalse();
        assertThat(receipt.get("time").getAsString()).isEqualTo("17:42");
        assertThat(receipt.getAsJsonArray("lines").get(1).getAsJsonObject().get("match").getAsString()).isEqualTo("chosen");
        assertThat(call("PUT", path + "/lines/9", "{\"out\": true}").status()).isEqualTo(400);
        assertThat(call("PUT", path, "{\"time\": \"noon\"}").status()).isEqualTo(400);
        String mine = token;
        login();
        token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.WRITE), null).token();
        assertThat(call("GET", path, null).status()).isEqualTo(404);
        assertThat(call("POST", path + "/confirm", "{}").status()).isEqualTo(404);
        assertThat(call("GET", path + "/files/" + file, null).status()).isEqualTo(404);
        assertThat(ok("GET", "/receipts", null).array()).isEmpty();
        token = mine;
        receipt = ok("POST", path + "/confirm", "{}").object();
        assertThat(receipt.get("status").getAsString()).isEqualTo("done");
        assertThat(receipt.has("trip")).isTrue();
        JsonArray items = ok("GET", "/inventory", null).object().getAsJsonArray("items");
        assertThat(items).hasSize(3);
        JsonObject lot = ok("GET", "/foods/" + udon + "/stock", null).object().getAsJsonArray("items").get(0).getAsJsonObject();
        assertThat(lot.get("price").getAsDouble()).isEqualTo(25);
        assertThat(lot.get("size").getAsDouble()).isEqualTo(210);
        JsonArray links = ok("GET", "/receipts/links", null).array();
        assertThat(links).hasSize(2);
        String link = links.get(0).getAsJsonObject().get("id").getAsString();
        ok("DELETE", "/receipts/links/" + link, null);
        assertThat(call("DELETE", "/receipts/links/" + link, null).status()).isEqualTo(404);
        assertThat(ok("DELETE", path + "/files", null).object().getAsJsonArray("files")).isEmpty();

        // the same receipt from another photo
        llm.enqueue(MockLLMResponse.toolCall("fill_receipt", read.replace("Corner shop", "The corner").replace("80,", "77,")),
                MockLLMResponse.text("Read."));
        String again = "/receipts/" + ok("POST", "/receipts", add.formatted(java.util.UUID.randomUUID(), png())).object()
                .get("id").getAsString();
        for (int i = 0; i < 100 && !ok("GET", again, null).object().get("status").getAsString().equals("draft"); i++) {
            Thread.sleep(50);
        }
        receipt = ok("GET", again, null).object();
        assertThat(receipt.getAsJsonObject("repeats").get("id").getAsString()).isEqualTo(id);
        assertThat(call("POST", again + "/confirm", "{}").status()).isEqualTo(409);
        ok("DELETE", again, null);
        assertThat(ok("GET", "/receipts", null).array()).hasSize(1);
        assertThat(ok("GET", "/inventory", null).object().getAsJsonArray("receipts")).isEmpty();
    }

    @Test
    void aRecipeIsCookedCorrectedStoredAndTakenBack() throws Exception {
        loginAnother();
        String rice = food(uniqueName("rice"), 350, 7);
        String broth = food(uniqueName("broth"), 10, 1);
        String stock = food(uniqueName("shop stock"), 12, 1);
        String risotto = ok("POST", "/recipes", """
                {"name": "%s", "portions": [{"name": "1 plate", "servings": 4}],
                 "ingredients": [{"food": "%s", "amount": 200}, {"food": "%s", "amount": 100}]}
                """.formatted(uniqueName("risotto"), rice, broth)).object().get("id").getAsString();
        String add = "{\"food\": \"%s\", \"amount\": 1, \"size\": 500}";
        String riceLot = ok("POST", "/inventory/items", add.formatted(rice)).object().get("id").getAsString();
        String stockLot = ok("POST", "/inventory/items", add.formatted(stock)).object().get("id").getAsString();

        JsonObject plan = ok("GET", "/foods/" + risotto + "/cooking", null).object();
        assertThat(plan.get("weight").getAsDouble()).isEqualTo(300);
        JsonObject first = plan.getAsJsonArray("lines").get(0).getAsJsonObject();
        assertThat(first.get("have").getAsString()).isEqualTo("have");
        assertThat(first.getAsJsonArray("takes").get(0).getAsJsonObject().get("amount").getAsDouble()).isEqualTo(0.4);
        JsonObject second = plan.getAsJsonArray("lines").get(1).getAsJsonObject();
        assertThat(second.get("have").getAsString()).isEqualTo("missing");
        assertThat(second.get("lacking").getAsDouble()).isEqualTo(100);
        JsonObject portion = plan.getAsJsonArray("portions").get(0).getAsJsonObject();
        assertThat(portion.get("share").getAsDouble()).isEqualTo(0.25);
        JsonObject plates = check("CookingPlan", call("GET", "/foods/" + risotto + "/cooking",
                Map.of("amount", "2", "portion", portion.get("key").getAsString()), null).json()).getAsJsonObject();
        assertThat(plates.get("share").getAsDouble()).isEqualTo(0.5);
        assertThat(call("GET", "/foods/" + rice + "/cooking", null).status()).isEqualTo(400);
        assertThat(call("GET", "/foods/" + risotto + "/cooking", Map.of("amount", "-1"), null).status()).isEqualTo(400);

        String cook = """
                {"key": "%s", "takes": [{"item": "%s", "amount": 0.4}, {"item": "%s", "amount": 0.2}],
                 "standIns": [{"food": "%s", "atHome": "%s"}], "store": true}
                """.formatted(java.util.UUID.randomUUID(), riceLot, stockLot, broth, stock);
        JsonObject cooked = ok("POST", "/foods/" + risotto + "/cooking", cook).object();
        assertThat(cooked.getAsJsonArray("taken")).hasSize(2);
        assertThat(cooked.getAsJsonObject("storage").get("remaining").getAsDouble()).isEqualTo(300);
        String id = cooked.get("id").getAsString();
        // the phone sends it again
        assertThat(ok("POST", "/foods/" + risotto + "/cooking", cook).object().get("id").getAsString()).isEqualTo(id);
        assertThat(left(rice)).isEqualTo(0.6);
        String opened = ok("GET", "/foods/" + rice + "/stock", null).object().getAsJsonArray("items").get(0).getAsJsonObject()
                .get("id").getAsString();
        assertThat(ok("GET", "/inventory/items/" + opened + "/moves", null).array().toString())
                .contains("\"cooked\"").contains(id);

        JsonArray standIns = ok("GET", "/inventory/stand-ins", null).array();
        assertThat(standIns).hasSize(1);
        JsonObject next = ok("GET", "/foods/" + risotto + "/cooking", null).object();
        assertThat(next.getAsJsonArray("lines").get(1).getAsJsonObject().getAsJsonArray("takes").get(0).getAsJsonObject()
                .get("standIn").getAsBoolean()).isTrue();
        assertThat(next.getAsJsonArray("cookings")).hasSize(1);
        assertThat(next.has("storage")).isTrue();
        ok("DELETE", "/inventory/stand-ins/" + standIns.get(0).getAsJsonObject().get("id").getAsString(), null);
        ok("POST", "/inventory/stand-ins", "{\"food\": \"%s\", \"atHome\": \"%s\"}".formatted(broth, stock));
        assertThat(call("POST", "/inventory/stand-ins", "{\"food\": \"%s\", \"atHome\": \"%s\"}".formatted(broth, broth))
                .status()).isEqualTo(400);

        String writing = token;
        token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.READ), null).token();
        ok("GET", "/cookings/" + id, null);
        assertThat(call("POST", "/foods/" + risotto + "/cooking", "{}").status()).isEqualTo(403);
        assertThat(call("DELETE", "/cookings/" + id, null).status()).isEqualTo(403);
        loginAnother();
        assertThat(call("GET", "/cookings/" + id, null).status()).isEqualTo(404);
        assertThat(call("DELETE", "/cookings/" + id, null).status()).isEqualTo(404);
        assertThat(ok("GET", "/inventory/stand-ins", null).array()).isEmpty();
        assertThat(call("POST", "/foods/" + risotto + "/cooking", "{}").status()).isIn(400, 404);

        token = writing;
        ok("DELETE", "/cookings/" + id, null);
        assertThat(left(rice)).isEqualTo(1);
        assertThat(ok("GET", "/foods/" + risotto + "/cooking", null).object().has("storage")).isFalse();
        assertThat(ok("POST", "/foods/" + risotto + "/cooking", cook).object().get("undone").getAsBoolean()).isTrue();
        assertThat(left(rice)).isEqualTo(1);

        assertThat(ok("POST", "/inventory/proposals", """
                {"proposals": [{"kind": "cook", "food": "%s", "amount": 0.5, "store": true}]}""".formatted(risotto)).array())
                .isNotEmpty();
        assertThat(left(rice)).isEqualTo(0.8);
    }

    @Test
    void aRecipeIsPlannedItsShoppingTickedOfflineAndItIsCooked() throws Exception {
        loginAnother();
        String rice = food(uniqueName("rice"), 350, 7);
        String broth = food(uniqueName("broth"), 10, 1);
        String risotto = ok("POST", "/recipes", """
                {"name": "%s", "ingredients": [{"food": "%s", "amount": 200}, {"food": "%s", "amount": 100}]}
                """.formatted(uniqueName("risotto"), rice, broth)).object().get("id").getAsString();
        String lot = ok("POST", "/inventory/items", "{\"food\": \"%s\", \"amount\": 1, \"size\": 500}".formatted(rice)).object()
                .get("id").getAsString();
        String day = LocalDate.parse(ok("GET", "/inventory", null).object().get("today").getAsString()).plusDays(1).toString();

        String wish = "{\"recipe\": \"%s\", \"day\": \"%s\", \"key\": \"p1\"}".formatted(risotto, day);
        JsonObject planned = ok("POST", "/plans", wish).object();
        String plan = planned.get("id").getAsString();
        assertThat(ok("POST", "/plans", wish).object().get("id").getAsString()).isEqualTo(plan);
        assertThat(planned.getAsJsonArray("missing")).hasSize(1);
        assertThat(planned.get("shopping").getAsBoolean()).isTrue();
        assertThat(ok("GET", "/plans", null).array()).hasSize(1);
        assertThat(ok("GET", "/days/" + day, null).object().getAsJsonArray("cooking")).hasSize(1);
        assertThat(ok("GET", "/days/" + day, null).object().getAsJsonArray("entries")).as("counts nothing").isEmpty();
        assertThat(check("DiaryCalendar", call("GET", "/calendar", Map.of("from", day, "to", day), null).json())
                .getAsJsonObject().getAsJsonArray("cooking").get(0).getAsString()).isEqualTo(day);
        assertThat(ok("GET", "/foods/" + risotto + "/cooking", null).object().getAsJsonArray("plans")).hasSize(1);
        JsonObject reserved = ok("GET", "/inventory/items/" + lot, null).object().getAsJsonArray("reserved").get(0)
                .getAsJsonObject();
        assertThat(reserved.get("plan").getAsString()).isEqualTo(plan);
        assertThat(reserved.get("amount").getAsDouble()).isEqualTo(0.4);

        JsonObject list = ok("GET", "/shopping/list", null).object();
        JsonObject row = list.getAsJsonArray("items").get(0).getAsJsonObject();
        String brothRow = row.get("id").getAsString();
        assertThat(row.getAsJsonObject("food").get("id").getAsString()).isEqualTo(broth);
        assertThat(row.getAsJsonArray("plans").get(0).getAsJsonObject().get("plan").getAsString()).isEqualTo(plan);
        assertThat(row.get("origin").getAsString()).isEqualTo("plan");
        ok("PUT", "/shopping/list/" + brothRow, "{\"unit\": \"package\", \"amount\": 2, \"size\": 500}");
        list = ok("POST", "/shopping/list", "{\"name\": \"Soap\", \"notFood\": true, \"key\": \"a1\"}").object();
        assertThat(ok("POST", "/shopping/list", "{\"name\": \"Soap\", \"notFood\": true, \"key\": \"a1\"}").object()
                .getAsJsonArray("items")).hasSize(2);
        assertThat(call("POST", "/shopping/list", "{}").status()).isEqualTo(400);

        // the phone ticked without a connection: once each, whatever comes twice
        String trip = ok("POST", "/shopping/trips", "{}").object().get("id").getAsString();
        String tick = "{\"key\": \"t1\", \"trip\": \"%s\", \"food\": \"%s\", \"unit\": \"package\", \"amount\": 2}"
                .formatted(trip, broth);
        ok("POST", "/shopping/list/" + brothRow + "/tick", tick);
        row = ok("POST", "/shopping/list/" + brothRow + "/tick", tick).object().getAsJsonArray("items").get(1).getAsJsonObject();
        assertThat(row.get("ticked").getAsBoolean()).isTrue();
        assertThat(row.has("item")).isTrue();
        assertThat(ok("GET", "/shopping/trips/" + trip, null).object().getAsJsonArray("items")).singleElement()
                .satisfies(one -> assertThat(one.getAsJsonObject().get("left").getAsDouble()).isEqualTo(2));
        ok("POST", "/shopping/list/" + brothRow + "/tick", "{\"key\": \"u1\", \"ticked\": false, \"of\": \"t1\"}");
        assertThat(ok("GET", "/shopping/trips/" + trip, null).object().getAsJsonArray("items")).isEmpty();
        ok("POST", "/shopping/list/" + brothRow + "/tick", tick.replace("t1", "t2"));
        // a row that is gone is no error for the phone: what was bought is bought
        ok("POST", "/shopping/list/gone/tick", "{\"key\": \"t3\", \"trip\": \"%s\", \"name\": \"Bread\", \"food\": \"gone\"}"
                .formatted(trip));
        assertThat(ok("POST", "/shopping/trips/" + trip + "/done", "{}").status()).isEqualTo(200);
        list = ok("GET", "/shopping/list", null).object();
        assertThat(list.getAsJsonArray("items")).hasSize(1);
        ok("DELETE", "/shopping/list/" + list.getAsJsonArray("items").get(0).getAsJsonObject().get("id").getAsString(), null);
        assertThat(call("PUT", "/shopping/list/gone", "{}").status()).isEqualTo(404);

        ok("PUT", "/plans/" + plan, "{\"someDay\": true}");
        planned = ok("PUT", "/plans/" + plan, "{\"amount\": 0.5}").object();
        assertThat(planned.has("day")).isFalse();
        assertThat(planned.getAsJsonArray("missing")).isEmpty();
        String writing = token;
        token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.READ), null).token();
        ok("GET", "/shopping/list", null);
        assertThat(call("POST", "/plans/" + plan + "/cooked", "{}").status()).isEqualTo(403);
        assertThat(call("POST", "/shopping/list", "{\"name\": \"x\"}").status()).isEqualTo(403);
        loginAnother();
        assertThat(call("PUT", "/plans/" + plan, "{}").status()).isEqualTo(404);
        assertThat(call("DELETE", "/plans/" + plan, null).status()).isEqualTo(404);
        token = writing;
        String id = ok("POST", "/plans/" + plan + "/cooked", "{\"key\": \"c1\"}").object().get("id").getAsString();
        assertThat(ok("POST", "/plans/" + plan + "/cooked", "{\"key\": \"c1\"}").object().get("id").getAsString()).isEqualTo(id);
        assertThat(left(rice)).isEqualTo(0.8);
        assertThat(ok("GET", "/plans", null).array()).isEmpty();
        ok("DELETE", "/cookings/" + id, null);
        assertThat(ok("GET", "/plans", null).array()).hasSize(1);
        ok("DELETE", "/plans/" + plan, null);

        ok("POST", "/inventory/proposals", """
                {"proposals": [{"kind": "buy", "name": "Candles"}, {"kind": "plan", "food": "%s", "amount": 5, "store": true}]}
                """.formatted(risotto));
        list = ok("GET", "/shopping/list", null).object();
        assertThat(list.toString()).contains("Candles");
        assertThat(list.getAsJsonArray("items")).hasSize(2);
        assertThat(list.getAsJsonArray("plans")).hasSize(1);
    }

    private double left(String food) {
        double left = 0;
        for (JsonElement item : ok("GET", "/foods/" + food + "/stock", null).object().getAsJsonArray("items")) {
            left += item.getAsJsonObject().get("left").getAsDouble();
        }
        return left;
    }
}
