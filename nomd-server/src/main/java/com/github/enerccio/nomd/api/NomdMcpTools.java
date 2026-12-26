package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.api.McpTool;
import com.github.enerccio.llm.commons.api.McpToolProvider;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.nomd.domain.assistant.DiaryTools;
import com.github.enerccio.nomd.domain.assistant.InventoryChangeTools;
import com.github.enerccio.nomd.domain.assistant.InventoryTools;
import com.github.enerccio.nomd.domain.assistant.RecipeSaveTools;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * nomd's tools on the platform's MCP endpoint ({@code POST /api/v1/mcp}), for an agent the user connects (Claude, a desktop
 * agent): what the diary's own model may look up ({@link DiaryTools}, as text) and a set of the API's calls, each a route of
 * {@link NomdApi} so that the tools and the phone apps' API can't drift apart. Reading needs a key with {@code READ}, logging one
 * with {@code WRITE}.
 * <p>
 * There is no tool that creates a food: the model never invents nutrient values (DESIGN.md, Principles). An agent logs the foods
 * the user has and the databases', and a food that is missing is made from its label in nomd (Foods from photos).
 */
public class NomdMcpTools implements McpToolProvider {

    /** The functions of the diary's model an agent gets: all but the rows selected in the web. */
    static final Set<String> DIARY_FUNCTIONS = Set.of("search_foods", "food", "day", "week", "days", "biometrics", "top_foods",
            "search_diary");

    private static final String DAY = "A day, an ISO date like 2026-12-04";
    private static final String TIME = "The time on the day, HH:mm";

    @Autowired
    private List<NomdApi.Area> areas;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private DiaryAssistantService diaryAssistantService;

    private volatile List<McpTool> routeTools;

    @Override
    public String instructions() {
        return "nomd is the user's nutrition diary. Foods have ids: search_foods (or find_barcode) gives them, then log_food logs "
                + "one on a day with its amount in grams, or in portions of the food (food lists its portions). day and week "
                + "summarize days against the user's targets; day_entries gives the ids of a day's entries to change or remove "
                + "them. There is no tool that creates foods with values: when a food is missing, tell the user to add it in nomd "
                + "(Foods from photos reads a label). save_recipe saves a recipe of foods nomd has, whose values it computes: when "
                + "the user wants to cook something, look at their own recipes and the food at home first, then take a real recipe "
                + "from the web, show them what you take from it and what you replace, and save it once they agree; never make a "
                + "recipe up unless they ask for that. Never guess nutrient values. inventory shows the food the user has at home and "
                + "the cooked leftovers, cookable_recipes their recipes against it: look there before you suggest what to eat, "
                + "cook or buy; suggest leftovers and what ends soonest first, and never what is spoiled. When it says the "
                + "inventory is empty or not used, say so and do not invent what is at home. log_food with planned true puts "
                + "a suggestion into the diary, and logged food is taken off the inventory by itself. inventory_add, "
                + "inventory_take, inventory_move and recipe_cooked (a recipe of the user's was cooked: its ingredients are "
                + "taken) change the inventory at once: only what the user told you. shopping_list shows what the user wants to buy "
                + "and the recipes they planned to cook; plan_recipe plans one of their recipes (it reserves the food at home, "
                + "and what is missing goes on the shopping list by itself; it logs nothing) and shopping_add puts something else "
                + "on the list, at once: only what the user asked for.";
    }

    @Override
    public List<McpTool> tools() {
        List<FunctionDefinition> diary = inferenceServices.getFunctionRegistry().definitionsOf(DiaryTools.class).stream()
                .filter(f -> DIARY_FUNCTIONS.contains(f.getName())).toList();
        List<McpTool> tools = new ArrayList<>(McpTool.functions(diary, diaryAssistantService::diaryTools, ApiScope.READ, true));
        tools.addAll(McpTool.functions(inferenceServices.getFunctionRegistry().definitionsOf(InventoryTools.class),
                diaryAssistantService::inventoryTools, ApiScope.READ, true));
        tools.addAll(McpTool.functions(inferenceServices.getFunctionRegistry().definitionsOf(InventoryChangeTools.class),
                diaryAssistantService::inventoryChangeTools, ApiScope.WRITE, false));
        tools.addAll(McpTool.functions(inferenceServices.getFunctionRegistry().definitionsOf(RecipeSaveTools.class),
                diaryAssistantService::recipeSaveTools, ApiScope.WRITE, false));
        tools.addAll(routeTools());
        return tools;
    }

    private List<McpTool> routeTools() {
        List<McpTool> tools = routeTools;
        if (tools == null) {
            tools = List.copyOf(makeRouteTools());
            routeTools = tools;
        }
        return tools;
    }

    private List<McpTool> makeRouteTools() {
        List<McpTool> tools = new ArrayList<>();
        // reading
        tools.add(tool("GET", "/days/{day}", "day_entries", "A day of the diary as JSON with the ids of its entries, exercise, "
                        + "measurements and supplement stacks (to change or remove them), its totals per nutrient and its "
                        + "calorie budget. Use day for a readable summary against the targets.",
                schema().string("day", DAY).required("day")));
        tools.add(tool("GET", "/calendar", "calendar", "The days logged and the days finished between two days.",
                schema().string("from", "The first day, ISO").string("to", "The last day, ISO").required("from", "to")));
        tools.add(tool("GET", "/foods/barcode/{code}", "find_barcode", "The foods with a barcode (EAN or UPC digits), with their "
                + "ids.", schema().string("code", "The barcode's digits").required("code")));
        tools.add(tool("GET", "/targets", "targets", "The user's nutrient targets: minimum, maximum and upper limit of each "
                + "nutrient code.", schema()));
        tools.add(tool("GET", "/statistics/trend", "weight_trend", "The weight trend (a smoothed average of the weigh-ins, "
                + "kg) today and its change a week; the energy the user really spends (kcal a day: eaten on the finished "
                + "days of four weeks less the trend's change at 7,700 kcal a kg) next to the equation's and what eating "
                + "the limit does; the trend each day and the weeks between two days (default the last 90).",
                schema().string("from", "The first day, ISO").string("to", "The last day, ISO")));
        tools.add(tool("GET", "/statistics/gaps", "nutrient_gaps", "The nutrients the user ate less of than their "
                + "target's minimum on average over the finished days of the last days (default 7), the lowest first, each "
                + "with the foods the user already eats (last 90 days) that have the most of it in their usual amount: "
                + "the amount, the portion, what it gives, on how many days it was eaten.",
                schema().number("days", "Days back from today, 1 to 90 (default 7)")));
        tools.add(tool("GET", "/statistics/sources", "nutrient_sources", "Which foods gave the user a nutrient between "
                + "two days (default the last 7), the most first: the amount, the share of all of it, the days eaten. "
                + "Answers 'what gives me the most sodium'.", schema().string("nutrient", "The nutrient's code (catalog)")
                .string("from", "The first day, ISO").string("to", "The last day, ISO").required("nutrient")));
        tools.add(tool("GET", "/catalog", "catalog", "Names and units: the nutrient codes, the measurement metrics, the user's meal "
                + "groups and the choices of the profile.", schema()));
        tools.add(tool("GET", "/activities", "find_activity", "Activities of exercise whose name has the words, with their codes "
                + "for log_exercise (at most 100).", schema().string("q", "Words of the activity's name, e.g. 'cycling'").required("q")));
        // logging
        tools.add(tool("POST", "/days/{day}/entries", "log_food", "Logs a food on a day. Answers the entry with its id and "
                        + "calories.",
                schema().string("day", DAY)
                        .string("food", "The food's id from search_foods, find_barcode or food: a number, or source:id of a "
                                + "food database")
                        .number("amount", "Grams; or the number of portions when portion is given (units for a supplement)")
                        .string("portion", "One of the food's portions as food lists them (e.g. '1 slice'); none: grams")
                        .string("mealGroup", "The meal group's name or key (catalog lists them); none: the group the time "
                                + "falls in, or Other")
                        .string("time", TIME)
                        .bool("planned", "Planned, not eaten yet (food the user means to eat later); a day after today is "
                                + "always planned")
                        .required("day", "food", "amount")));
        tools.add(tool("PUT", "/entries/{entry}", "change_entry", "Changes an entry (ids from day_entries): a field left out "
                        + "keeps its value.",
                schema().string("entry", "The entry's id").number("amount", "Grams, or portions with portion")
                        .string("portion", "A portion of the food").string("mealGroup", "The meal group").string("time", TIME)
                        .bool("planned", "false: eaten (give the time it was eaten), true: planned again")
                        .required("entry")));
        tools.add(tool("POST", "/entries/{entry}/eaten", "mark_eaten", "Marks a planned entry eaten (ids from day_entries), "
                        + "at the time now when its day is today; change_entry with planned false sets another time.",
                schema().string("entry", "The entry's id from day_entries").required("entry")));
        tools.add(tool("DELETE", "/entries/{entry}", "remove_entry", "Removes an entry from the diary (to the trash).",
                schema().string("entry", "The entry's id from day_entries").required("entry")));
        tools.add(tool("POST", "/days/{day}/exercises", "log_exercise", "Logs exercise on a day; the calories burned come from "
                        + "the activity and the user's weight unless given.",
                schema().string("day", DAY).string("activity", "The activity's code from find_activity")
                        .number("minutes", "How long").string("time", TIME).number("energy", "kcal burned, if known")
                        .required("day", "activity", "minutes")));
        tools.add(tool("POST", "/days/{day}/biometrics", "record_measurement", "Records a measurement on a day (weight in kg, body "
                        + "fat in %, blood pressure...; the metrics and units are in catalog).",
                schema().string("day", DAY).string("metric", "The metric, e.g. weight").number("value", "The value in the "
                        + "metric's unit").string("time", TIME).required("day", "metric", "value")));
        tools.add(tool("PUT", "/days/{day}/stacks/{stack}", "take_supplements", "Ticks a supplement stack as taken on a day (its "
                        + "supplements are logged), or unticks it.",
                schema().string("day", DAY).string("stack", "The stack's id from day_entries")
                        .bool("taken", "true to tick, false to untick").required("day", "stack", "taken")));
        tools.add(tool("PUT", "/days/{day}", "finish_day", "Marks a day finished (or reopens it) and sets its note.",
                schema().string("day", DAY).bool("completed", "Finished").string("note", "The day's note")
                        .required("day")));
        tools.add(tool("PUT", "/days/{day}", "log_water", "Adds water to a day (millilitres; a glass is about 250), or sets the "
                        + "day's total. day_entries has the day's water against its goal. A finished day refuses it.",
                schema().string("day", DAY).number("waterAdd", "Millilitres to add (negative: take off)")
                        .number("water", "Sets the day's water to this many millilitres instead").required("day")));
        return tools;
    }

    private McpTool tool(String method, String path, String name, String description, Schema schema) {
        for (NomdApi.Area area : areas) {
            for (ApiRoute route : area.routes()) {
                if (route.route().method().equals(method) && route.route().path().equals(path)) {
                    return McpTool.route(route, name, description, schema.json);
                }
            }
        }
        throw new IllegalStateException("No route " + method + " " + path + " for the tool " + name);
    }

    private static Schema schema() {
        return new Schema();
    }

    /** The JSON Schema of a tool's arguments. */
    private static final class Schema {
        final JsonObject json = new JsonObject();
        final JsonObject properties = new JsonObject();

        Schema() {
            json.addProperty("type", "object");
            json.add("properties", properties);
        }

        Schema string(String name, String description) {
            return property(name, "string", description);
        }

        Schema number(String name, String description) {
            return property(name, "number", description);
        }

        Schema bool(String name, String description) {
            return property(name, "boolean", description);
        }

        private Schema property(String name, String type, String description) {
            JsonObject property = new JsonObject();
            property.addProperty("type", type);
            property.addProperty("description", description);
            properties.add(name, property);
            return this;
        }

        Schema required(String... names) {
            JsonArray required = new JsonArray();
            for (String name : names) {
                required.add(name);
            }
            json.add("required", required);
            return this;
        }
    }
}
