package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * What the diary's language model can look up: foods by name, the rows the user selected, a food or recipe by its id
 * (the ingredients of a recipe have ids too, so the model goes down a recipe one call at a time), any other day, a week
 * or a range of days, the history of a measurement and the foods that gave the most of a nutrient. Answers are text;
 * days are ISO dates.
 */
public interface DiaryTools extends FoodPhotoTools {

    @LLMFunction(name = "search_foods", description = "Finds foods by name in the user's own foods, recipes and the food "
            + "databases. Returns each food's id, name, brand, category and energy per 100 g. Use the id with `food`.")
    void searchFoods(FunctionContinuation continuation,
                     @LLMParam(description = "Words of the food's name, e.g. 'rye bread'") String query,
                     @LLMParam(description = "How many foods at most (default 10, at most 30)", required = false)
                     Integer limit);

    @LLMFunction(name = "selected_items", description = "The rows the user selected in the diary (entries, ingredients "
            + "of a recipe eaten, groups, measurements, exercise) with their amounts, calories, macronutrients and food "
            + "ids; says so when nothing is selected.")
    void selectedItems(FunctionContinuation continuation);

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: name, kind, brand, category, portions, "
            + "every known nutrient per 100 g and, for a recipe, its final weight and its ingredients with their ids and "
            + "amounts (look into an ingredient with `food` again).")
    void food(FunctionContinuation continuation,
              @LLMParam(description = "The food's id: a number like 260411, or source:id for a database food") String id);

    @LLMFunction(name = "day", description = "Shows another day of the diary as the system prompt shows the current one: "
            + "calories eaten, burned, budget and left, macronutrients, water against its goal, the food by group with ids, amounts and "
            + "calories, biometrics, exercise and the day's nutrients against the targets.")
    void day(FunctionContinuation continuation,
             @LLMParam(description = "The day, an ISO date like 2026-11-17") String date);

    @LLMFunction(name = "week", description = "The week (Monday to Sunday) that holds the date: each day's calories, "
            + "macronutrients, exercise burned, weight, water drunk and whether it is finished, then the averages of the days logged "
            + "and their average nutrients against the targets. Use `day` for one day's food.")
    void week(FunctionContinuation continuation,
              @LLMParam(description = "Any day of the week, an ISO date like 2026-11-17") String date);

    @LLMFunction(name = "days", description = "As `week`, for any range of days (at most 92): each day's calories, "
            + "macronutrients, burned, weight and water, then the averages and the average nutrients against the targets.")
    void days(FunctionContinuation continuation,
              @LLMParam(description = "The first day, an ISO date") String from,
              @LLMParam(description = "The last day (included), an ISO date") String to);

    @LLMFunction(name = "biometrics", description = "The history of a measurement between two days: each value with "
            + "its date, then the first, last, lowest and highest. Metrics: weight, body_fat, waist, resting_hr, "
            + "hrv, sleep, sleep_score, recovery, bp_systolic, bp_diastolic, muscle_mass, body_water, spo2_avg, "
            + "respiration_avg.")
    void biometrics(FunctionContinuation continuation,
                    @LLMParam(description = "The metric, e.g. weight") String metric,
                    @LLMParam(description = "The first day, an ISO date") String from,
                    @LLMParam(description = "The last day (included), an ISO date") String to);

    @LLMFunction(name = "top_foods", description = "The foods (and recipes, as eaten) that gave the most of a nutrient "
            + "between two days (at most 92), with the amounts, their share of the total and their ids; look into a "
            + "recipe with `food` to see which ingredient gave it.")
    void topFoods(FunctionContinuation continuation,
                  @LLMParam(description = "The nutrient's code or name, e.g. energy, protein, fat, carbs, fiber, sugars, "
                          + "sodium, saturated, calcium, iron, vitamin_d") String nutrient,
                  @LLMParam(description = "The first day, an ISO date") String from,
                  @LLMParam(description = "The last day (included), an ISO date") String to,
                  @LLMParam(description = "How many foods (default 10, at most 30)", required = false) Integer limit);

    @LLMFunction(name = "search_diary", description = "Finds the entries of the diary (what the user logged, on any "
            + "day) by words of the food's name or brand, a range of days, a meal and the amount of a nutrient eaten. "
            + "Searches back from today (or from `to`) by default, or forward from today (or from `from`). Returns each "
            + "entry's day, meal, food with its id, amount, calories and macronutrients, the day closest to today first "
            + "(or by name). Use it to answer when the user ate something, how often, or which meals had much of a "
            + "nutrient.")
    void searchDiary(FunctionContinuation continuation,
                     @LLMParam(description = "Words that must all be in the food's name or brand, e.g. 'yogurt'; "
                             + "leave out for any food", required = false) String query,
                     @LLMParam(description = "The first day searched, an ISO date", required = false) String from,
                     @LLMParam(description = "The last day searched (included), an ISO date", required = false)
                     String to,
                     @LLMParam(description = "A meal group's name, e.g. Breakfast; Other for food of no meal",
                             required = false) String meal,
                     @LLMParam(description = "A nutrient whose amount eaten in the entry is filtered by min and max: "
                             + "energy, protein, carbs, fat, fiber, sugars, or any nutrient's code", required = false)
                     String nutrient,
                     @LLMParam(description = "The least of the nutrient in the entry (kcal for energy, g for "
                             + "macronutrients)", required = false) Double min,
                     @LLMParam(description = "The most of the nutrient in the entry", required = false) Double max,
                     @LLMParam(description = "true to search forward (from `from`, else today, onwards); default "
                             + "false, back in time", required = false) Boolean forward,
                     @LLMParam(description = "date (default, the day closest to today first) or name",
                             required = false) String sort,
                     @LLMParam(description = "How many entries at most (default 30, at most 100)", required = false)
                     Integer limit);

    @LLMFunction(name = "evaluations", description = "The evaluations of single days written by the language model "
            + "(the Evaluate button) and the user's own notes of the days, between two days (at most 92).")
    void evaluations(FunctionContinuation continuation,
                     @LLMParam(description = "The first day, an ISO date") String from,
                     @LLMParam(description = "The last day (included), an ISO date") String to);
}
