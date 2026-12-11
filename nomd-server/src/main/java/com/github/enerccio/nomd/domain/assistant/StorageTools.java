package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/** The tool of gauging how long a stored recipe keeps. */
public interface StorageTools {

    @LLMFunction(name = "set_keeps_for", description = "Sets how many days the stored recipe keeps, counted from the "
            + "day it was made, and where it is kept. Answers with the use-by day it gives.")
    void setKeepsFor(FunctionContinuation continuation,
                     @LLMParam(description = "Whole days it keeps from the day it was made (a freezer's months as "
                             + "days: 3 months is 90)") Integer days,
                     @LLMParam(description = "Where it is kept: fridge, freezer or room (room temperature); left "
                             + "out it stays where it is", required = false) String place,
                     @LLMParam(description = "Why, in a sentence in the user's language: what limits it (the "
                             + "ingredient, the cooking, the storage)") String reason);
}
