package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/**
 * What the model logging food from photos can do: what {@link LabelTools} can, and propose the diary entries (each call
 * replaces the proposal; the user accepts it, changes it by talking, or discards it).
 */
public interface PhotoTools extends LabelTools {

    /** An entry the model proposes. */
    record EntryRequest(
            @JsonPropertyDescription("The food's id from search_foods or food: a number, or source:id") String food,
            @JsonPropertyDescription("How much: grams, or the number of the portion when a portion is given") Double amount,
            @JsonPropertyDescription("The name of one of the food's portions (as food shows them) when the amount "
                    + "counts portions; leave it out for grams") String portion,
            @JsonPropertyDescription("A short note for the user, e.g. 'estimated from the photo'") String note) {
    }

    @LLMFunction(name = "propose_entries", description = "Sets the diary entries proposed to the user, replacing any "
            + "proposed before. Answers with each entry's food, amount and calories, or with what was wrong (then "
            + "nothing is proposed: fix it and call again).")
    void proposeEntries(FunctionContinuation continuation,
                        @LLMParam(description = "The entries, all of them") List<EntryRequest> entries);
}
