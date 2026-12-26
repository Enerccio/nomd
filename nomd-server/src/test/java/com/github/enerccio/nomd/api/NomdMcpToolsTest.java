package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiDispatcher;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** nomd's tools on the MCP endpoint, as an agent calls them: find a food, log it, read the day, change and remove the entry. */
class NomdMcpToolsTest extends NomdTestBase {

    private static final String DAY = "2026-07-03";

    @Autowired
    private ApiDispatcher dispatcher;

    @Autowired
    private ApiKeyService apiKeyService;

    private String write;
    private String read;
    private int id;

    @BeforeEach
    void setUp() throws Exception {
        loginAdmin();
        write = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.WRITE), null).token();
        read = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.READ), null).token();
    }

    private ApiResponse http(String token, String method, String path, String body) {
        return dispatcher.handle(new ApiRequest(method, ApiDispatcher.PREFIX + path, Map.of(), "Bearer " + token,
                body == null ? null : body.getBytes(StandardCharsets.UTF_8)));
    }

    private JsonObject rpc(String token, String method, JsonObject params) {
        JsonObject message = new JsonObject();
        message.addProperty("jsonrpc", "2.0");
        message.addProperty("id", ++id);
        message.addProperty("method", method);
        message.add("params", params);
        ApiResponse response = http(token, "POST", "/mcp", message.toString());
        assertThat(response.status()).isEqualTo(200);
        return JsonParser.parseString(response.bodyText()).getAsJsonObject();
    }

    /** The text a tool answers; fails on an error result. */
    private String call(String token, String tool, String arguments) {
        JsonObject result = callResult(token, tool, arguments);
        String text = result.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString();
        assertThat(result.get("isError").getAsBoolean()).as(tool + ": " + text).isFalse();
        return text;
    }

    private JsonObject callResult(String token, String tool, String arguments) {
        JsonObject params = new JsonObject();
        params.addProperty("name", tool);
        params.add("arguments", JsonParser.parseString(arguments));
        JsonObject answer = rpc(token, "tools/call", params);
        assertThat(answer.has("result")).as(answer.toString()).isTrue();
        return answer.getAsJsonObject("result");
    }

    private List<String> tools(String token) {
        List<String> names = new ArrayList<>();
        for (JsonElement tool : rpc(token, "tools/list", new JsonObject()).getAsJsonObject("result").getAsJsonArray("tools")) {
            names.add(tool.getAsJsonObject().get("name").getAsString());
        }
        return names;
    }

    @Test
    void theToolsAreListedByScopeAndNoneCreatesFoods() {
        JsonObject init = rpc(write, "initialize", JsonParser.parseString("{\"protocolVersion\":\"2025-06-18\"}").getAsJsonObject())
                .getAsJsonObject("result");
        assertThat(init.get("instructions").getAsString()).contains("search_foods");
        List<String> all = tools(write);
        assertThat(all).contains("search_foods", "food", "day", "week", "days", "biometrics", "top_foods", "day_entries",
                "calendar", "find_barcode", "targets", "weight_trend", "catalog", "find_activity", "log_food",
                "change_entry", "remove_entry", "log_exercise", "record_measurement", "take_supplements", "finish_day",
                "inventory", "cookable_recipes", "inventory_add", "inventory_take", "inventory_move", "recipe_cooked", "save_recipe");
        assertThat(all).doesNotContain("selected_items").noneMatch(name -> name.contains("create"));
        List<String> reading = tools(read);
        assertThat(reading).contains("search_foods", "day_entries", "targets", "inventory", "cookable_recipes")
                .doesNotContain("log_food", "remove_entry", "inventory_add", "inventory_take", "inventory_move",
                        "recipe_cooked", "save_recipe");
        assertThat(init.get("instructions").getAsString()).contains("cookable_recipes");
    }

    @Test
    void anAgentSavesARecipeOfKnownFoodsWithItsPage() {
        String name = uniqueName("lentil");
        http(write, "POST", "/foods", """
                {"name": "%s", "kind": "food", "nutrients": [{"code": "energy", "value": 350}]}""".formatted(name));
        String food = call(read, "search_foods", "{\"query\":\"" + name + "\"}").replaceAll("(?s).*\\[food ([^\\]]+)].*", "$1");
        String recipe = """
                {"name": "%s", "servings": 2, "steps": "1. Boil.", %s "ingredients": [{"food": "%s", "amount": 200}]}""";
        // where it comes from has to be said
        assertThat(call(write, "save_recipe", recipe.formatted(name + " soup", "", food)))
                .startsWith("Error: say where the recipe comes from");
        String saved = call(write, "save_recipe", recipe.formatted(name + " soup",
                "\"source\": \"https://example.org/soup\",", food));
        assertThat(saved).contains("Saved ").contains("350 kcal");
        String found = JsonParser.parseString(http(read, "GET", "/foods/" + saved.replaceAll(
                "(?s).*?\\[food ([^\\]]+)].*", "$1"), null).bodyText()).toString();
        assertThat(found).contains("https://example.org/soup").contains("1. Boil.");
        assertThat(call(write, "save_recipe", recipe.formatted("x", "\"writtenBy\": \"user\",", "999999999")))
                .startsWith("Error: ");
    }

    @Test
    void anAgentFindsAFoodLogsItReadsTheDayAndChangesTheEntry() {
        String name = uniqueName("pear");
        String created = JsonParser.parseString(http(write, "POST", "/foods", """
                {"name": "%s", "kind": "food", "portions": [{"name": "1 piece", "grams": 150}],
                 "nutrients": [{"code": "energy", "value": 57}, {"code": "protein", "value": 0.4}]}
                """.formatted(name)).bodyText()).getAsJsonObject().get("id").getAsString();
        assertThat(created).isNotBlank();

        String found = call(read, "search_foods", "{\"query\":\"" + name + "\"}");
        assertThat(found).contains(name);
        // the tools name foods by a number: log_food takes it
        String foodId = found.replaceAll("(?s).*\\[food ([^\\]]+)].*", "$1");

        JsonObject entry = JsonParser.parseString(call(write, "log_food", """
                {"day": "%s", "food": "%s", "amount": 2, "portion": "1 piece"}
                """.formatted(DAY, foodId))).getAsJsonObject();
        String entryId = entry.get("id").getAsString();
        assertThat(entry.get("grams").getAsDouble()).isEqualTo(300.0);

        JsonObject day = JsonParser.parseString(call(read, "day_entries", "{\"day\":\"" + DAY + "\"}")).getAsJsonObject();
        assertThat(day.getAsJsonArray("entries").toString()).contains(entryId);
        assertThat(call(read, "day", "{\"date\":\"" + DAY + "\"}")).contains(name);

        // reading keys can't log
        JsonObject denied = rpc(read, "tools/call", JsonParser.parseString(
                "{\"name\":\"remove_entry\",\"arguments\":{\"entry\":\"" + entryId + "\"}}").getAsJsonObject());
        assertThat(denied.has("error")).isTrue();

        call(write, "change_entry", "{\"entry\":\"" + entryId + "\",\"amount\":100}");
        call(write, "remove_entry", "{\"entry\":\"" + entryId + "\"}");
        JsonObject after = JsonParser.parseString(call(read, "day_entries", "{\"day\":\"" + DAY + "\"}")).getAsJsonObject();
        assertThat(after.getAsJsonArray("entries").toString()).doesNotContain(entryId);
    }

    @Test
    void anAgentReadsTheInventoryAndChangesItAtOnce() {
        String name = uniqueName("market jam");
        assertThat(call(write, "inventory_add", "{\"name\": \"" + name + "\", \"amount\": 2, \"place\": \"fridge\"}"))
                .startsWith("Done: ").contains(name);
        String listed = call(read, "inventory", "{\"words\": \"" + name + "\"}");
        assertThat(listed).contains("2 packages");
        String item = listed.replaceAll("(?s).*- (#\\d+) .*", "$1");
        call(write, "inventory_move", "{\"item\": \"" + item + "\", \"place\": \"freezer\"}");
        assertThat(call(read, "inventory", "{\"place\": \"freezer\"}")).contains(name);
        call(write, "inventory_take", "{\"item\": \"" + item + "\", \"reason\": \"ran_out\"}");
        assertThat(call(read, "inventory", "{\"words\": \"" + name + "\"}")).doesNotContain(name);
        assertThat(call(write, "inventory_take", "{\"item\": \"" + item + "\", \"reason\": \"eaten\"}"))
                .startsWith("Nothing was changed: ");
        JsonObject denied = rpc(read, "tools/call", JsonParser.parseString(
                "{\"name\":\"inventory_take\",\"arguments\":{\"item\":\"" + item + "\",\"reason\":\"eaten\"}}").getAsJsonObject());
        assertThat(denied.has("error")).isTrue();
    }

    @Test
    void aMistakeIsAnErrorTheAgentCanCorrect() {
        JsonObject unknown = callResult(write, "log_food", "{\"day\":\"" + DAY + "\",\"food\":\"999999999\",\"amount\":100}");
        assertThat(unknown.get("isError").getAsBoolean()).isTrue();
        JsonObject missing = callResult(write, "log_food", "{\"food\":\"1\",\"amount\":100}");
        assertThat(missing.get("isError").getAsBoolean()).isTrue();
        assertThat(missing.toString()).contains("day is missing");
    }

    @Test
    void anAgentCooksARecipeAtOnce() {
        String name = uniqueName("polenta");
        String food = JsonParser.parseString(http(write, "POST", "/foods", """
                {"name": "%s", "kind": "food", "nutrients": [{"code": "energy", "value": 350}]}""".formatted(name)).bodyText())
                .getAsJsonObject().get("id").getAsString();
        String dish = uniqueName("polenta dish");
        http(write, "POST", "/recipes", """
                {"name": "%s", "ingredients": [{"food": "%s", "amount": 300}]}""".formatted(dish, food));
        http(write, "POST", "/inventory/items", "{\"food\": \"%s\", \"amount\": 1, \"size\": 500}".formatted(food));
        String recipe = call(read, "search_foods", "{\"query\":\"" + dish + "\"}").replaceAll("(?s).*\\[food ([^\\]]+)].*", "$1");
        assertThat(call(write, "recipe_cooked", "{\"recipe\": \"" + recipe + "\", \"amount\": 2}"))
                .startsWith("Done: ").contains(dish).contains("not there");
        assertThat(call(read, "inventory", "{\"words\": \"" + name + "\"}")).doesNotContain("500 g");
        assertThat(call(write, "recipe_cooked", "{\"recipe\": \"" + recipe + "\", \"portion\": \"bucket\"}"))
                .startsWith("Nothing was changed: ");
        assertThat(rpc(read, "tools/call", JsonParser.parseString("{\"name\":\"recipe_cooked\",\"arguments\":{\"recipe\":\""
                + recipe + "\"}}").getAsJsonObject()).has("error")).isTrue();
    }

    @Test
    void anAgentPlansARecipeAndReadsAndFillsTheShoppingList() {
        String food = JsonParser.parseString(http(write, "POST", "/foods", """
                {"name": "%s", "kind": "food", "nutrients": [{"code": "energy", "value": 350}]}"""
                .formatted(uniqueName("semolina"))).bodyText()).getAsJsonObject().get("id").getAsString();
        String dish = uniqueName("semolina dish");
        http(write, "POST", "/recipes", """
                {"name": "%s", "ingredients": [{"food": "%s", "amount": 300}]}""".formatted(dish, food));
        String recipe = call(read, "search_foods", "{\"query\":\"" + dish + "\"}").replaceAll("(?s).*\\[food ([^\\]]+)].*", "$1");
        assertThat(call(write, "plan_recipe", "{\"recipe\": \"" + recipe + "\", \"amount\": 2}"))
                .startsWith("Done: ").contains(dish).contains("not there");
        String words = uniqueName("candles");
        assertThat(call(write, "shopping_add", "{\"name\": \"" + words + "\"}")).startsWith("Done: ").contains(words);
        assertThat(call(read, "shopping_list", "{}")).contains(words).contains("600 g").contains(dish);
        assertThat(call(write, "plan_recipe", "{\"recipe\": \"" + recipe + "\", \"day\": \"2001-01-01\"}"))
                .startsWith("Nothing was changed: ");
        for (String tool : java.util.List.of("shopping_add", "plan_recipe")) {
            assertThat(rpc(read, "tools/call", JsonParser.parseString("{\"name\":\"" + tool
                    + "\",\"arguments\":{\"name\":\"x\",\"recipe\":\"" + recipe + "\"}}").getAsJsonObject()).has("error")).isTrue();
        }
    }
}
