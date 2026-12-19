package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * The tools of the model that looks something up for {@link WebTools}: searches and pages, within the limits the
 * administrators set (a call over a limit is answered that it is over, so a model in a loop cannot hammer a paid
 * service).
 */
public interface WebResearchTools {

    @LLMFunction(name = "search", description = "Searches the web and gives the best results: title, address and "
            + "what matched.")
    void search(FunctionContinuation continuation,
                @LLMParam(description = "What to search for: a few words, as you would type them") String query,
                @LLMParam(description = "The name of the source to search, one of those listed; leave it out for the "
                        + "first", required = false) String source);

    @LLMFunction(name = "read_page", description = "Reads a web page or a document (a PDF) and gives its text.")
    void readPage(FunctionContinuation continuation,
                  @LLMParam(description = "The address of the page, as the search gave it") String url);
}
