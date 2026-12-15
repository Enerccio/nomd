package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/** The tool of reading a piece of cookware from photos: what it is and what the scale or the user says it weighs. */
public interface CookwareTools {

    @LLMFunction(name = "save_cookware", description = "Saves the piece of cookware the photos show. Give the weights "
            + "only as a scale in a photo shows them or as the user's description says (a scale's ml is grams): never "
            + "estimate a weight. Answers with what was saved or what was wrong.")
    void saveCookware(FunctionContinuation continuation,
                      @LLMParam(description = "A short name that tells the piece apart, e.g. 'Black roasting pan "
                              + "with glass lid' or 'Steel mixing bowl'") String name,
                      @LLMParam(description = "Grams of the empty piece without its lid", required = false)
                      Double withoutLid,
                      @LLMParam(description = "Grams of the empty piece with its lid on", required = false)
                      Double withLid,
                      @LLMParam(description = "Grams of the lid alone, when it was weighed by itself",
                              required = false) Double lid,
                      @LLMParam(description = "The numbers of the photos that show this piece, counted from 1 in the "
                              + "order they were sent, e.g. '1,3'; kept with the piece. Leave out when all of them "
                              + "show it", required = false) String photos);
}
