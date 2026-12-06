package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * What the model reviewing a period looks up besides the {@link DiaryTools}: the user's usual meals, the averages of
 * earlier weeks or months, the earlier reviews and the evaluations of single days. Answers are text; days are ISO
 * dates.
 */
public interface ReviewTools {

    @LLMFunction(name = "usual_meals", description = "What the user usually eats in each meal group between two days "
            + "(at most 92): on how many days the meal was logged and its average calories and macronutrients, then "
            + "the foods most often in it with their ids, on how many days, the usual amount and its calories.")
    void usualMeals(FunctionContinuation continuation,
                    @LLMParam(description = "The first day, an ISO date") String from,
                    @LLMParam(description = "The last day (included), an ISO date") String to);

    @LLMFunction(name = "periods", description = "The averages of consecutive weeks (Monday to Sunday) or calendar "
            + "months, one line each, the latest last: days logged and finished, the average calories, "
            + "macronutrients, fiber, exercise burned and water drunk per day logged, and the weight at the start and "
            + "the end. For trends and to compare the period with earlier ones.")
    void periods(FunctionContinuation continuation,
                 @LLMParam(description = "week or month") String kind,
                 @LLMParam(description = "Any day of the last period shown, an ISO date") String until,
                 @LLMParam(description = "How many periods (default 8; at most 26 weeks or 12 months)",
                         required = false) Integer count);

    @LLMFunction(name = "reviews", description = "The earlier reviews of the diary, the latest first: the id, the "
            + "period, its days and when it was written, and its first lines. Show one whole with `review`.")
    void reviews(FunctionContinuation continuation,
                 @LLMParam(description = "How many (default 10, at most 50)", required = false) Integer limit);

    @LLMFunction(name = "review", description = "An earlier review whole, by its id from `reviews`.")
    void review(FunctionContinuation continuation,
                @LLMParam(description = "The review's id") String id);

    @LLMFunction(name = "evaluations", description = "The evaluations of single days written by the language model "
            + "(the Evaluate button) and the user's own notes of the days, between two days (at most 92).")
    void evaluations(FunctionContinuation continuation,
                     @LLMParam(description = "The first day, an ISO date") String from,
                     @LLMParam(description = "The last day (included), an ISO date") String to);
}
