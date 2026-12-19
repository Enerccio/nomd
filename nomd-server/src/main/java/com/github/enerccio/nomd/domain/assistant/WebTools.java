package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * Looking something up on the web, offered to every tool set of the models when the user may use the web (an
 * administrator, or the permission {@code WEB_SEARCH}) and the administrators set up a source. The call waits: the
 * user's model for the web ({@code WebSearchService#model}) searches and reads the pages ({@link WebResearchTools}),
 * and its answer, with the addresses it read, is the result.
 */
public interface WebTools {

    @LLMFunction(name = "web_search", description = "Looks something up on the web and waits for the answer: another "
            + "model searches, reads the pages and documents (PDFs too) and answers your question with the addresses "
            + "it used. Use it when the diary's foods and your knowledge do not answer: a product's label values or "
            + "ingredients from its maker, a supplement's forms and doses, a restaurant's menu, a study. Never take "
            + "values from it without saying where they come from.")
    void webSearch(FunctionContinuation continuation,
                   @LLMParam(description = "The question, complete, with what you already know (the brand, the "
                           + "product, the country), e.g. 'nutrition facts per 100 g of Brand X oat drink, EU'")
                   String question);

    @LLMFunction(name = "read_web_page", description = "Reads one web page or document (a PDF) and answers a "
            + "question about it; waits for the answer. Use it for an address the user gave or a search found.")
    void readWebPage(FunctionContinuation continuation,
                     @LLMParam(description = "The address, http or https") String url,
                     @LLMParam(description = "What to find on it; leave it out for a summary", required = false)
                     String question);
}
