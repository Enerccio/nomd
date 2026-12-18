package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/** The tool of estimating what a deep-fried recipe left in its oil and what the oil lost otherwise. */
public interface FryingTools {

    @LLMFunction(name = "set_frying_estimate", description = "Sets the estimate: the grams of the food's crumbs left "
            + "in the oil and the grams of oil lost other than into the food. Answers with the oil the food took in.")
    void setFryingEstimate(FunctionContinuation continuation,
                           @LLMParam(description = "Grams of the food (batter, breading, bits) left in the oil, 0 or "
                                   + "more") Double crumbs,
                           @LLMParam(description = "Grams of oil lost other than into the food (spattered, smoked, "
                                   + "left on the basket and the tools), 0 or more") Double loss,
                           @LLMParam(description = "Why, in one or two sentences in the user's language: what the "
                                   + "photo and the recipe show") String reason);
}
