package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/** The tool of estimating how long food without a printed date keeps where it is. */
public interface KeepTools {

    @LLMFunction(name = "set_good_for", description = "Sets how many more days the food keeps where it is, counted from "
            + "today. Answers with the date it gives.")
    void setGoodFor(FunctionContinuation continuation,
                    @LLMParam(description = "Whole days from today (a freezer's months as days: 3 months is 90)")
                    Integer days,
                    @LLMParam(description = "Why, in a sentence in the user's language") String reason);
}
