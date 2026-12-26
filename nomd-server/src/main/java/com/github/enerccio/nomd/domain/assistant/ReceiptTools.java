package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/**
 * What the model reading a receipt can do: transcribe it, then say which foods its lines mean. Everything is a draft the
 * user confirms.
 */
public interface ReceiptTools extends FoodLookupTools {

    /** A line as the receipt prints it. */
    record LineRequest(
            @JsonPropertyDescription("The product's text exactly as printed, abbreviations and all, without the amount and "
                    + "the price; of an unreadable line only what can be read") String text,
            @JsonPropertyDescription("What it is in plain full words in the user's language, with its brand when the text "
                    + "has it: 'Cherry tomatoes' for 'RAJC.CHERRY 250G'. Left out when the text does not tell") String name,
            @JsonPropertyDescription("food (drinks too), deposit (bottles, crates, paid or returned), not_food (bags, "
                    + "household goods, services, pet food) or unreadable") String kind,
            @JsonPropertyDescription("How much was bought: the number of packages or pieces, or the weight in grams of goods "
                    + "sold by weight (0,452 kg is 452)") Double amount,
            @JsonPropertyDescription("package, piece (eggs, rolls sold one by one) or gram (sold by weight)") String unit,
            @JsonPropertyDescription("Grams of ONE package (millilitres of a drink as grams), only when the text prints "
                    + "it: 250G is 250, 1L is 1000") Double packageGrams,
            @JsonPropertyDescription("What was paid for the whole line, after the discounts of this line; below zero for "
                    + "money given back") Double price,
            @JsonPropertyDescription("The sum of the discounts of this line, above zero; left out without one")
            Double discount,
            @JsonPropertyDescription("For food: 1 to 3 English words to find it by in a food database, without the brand: "
                    + "'cherry tomatoes'") String search) {
    }

    /** What a line means. */
    record MatchRequest(
            @JsonPropertyDescription("The number of the line") Integer line,
            @JsonPropertyDescription("The number of the scanned item it is") Integer scanned,
            @JsonPropertyDescription("Else the id of the food it is") String food,
            @JsonPropertyDescription("Grams of one package, when the receipt or the food tells it") Double packageGrams) {
    }

    @LLMFunction(name = "fill_receipt", description = "Fills the receipt with everything it prints, replacing what was "
            + "filled before. Answers with the numbered lines: which foods are known already, what was scanned, and foods "
            + "that may be the others.")
    void fillReceipt(FunctionContinuation continuation,
                     @LLMParam(description = "The shop's name as people call it (the chain, without the branch, the address and "
                             + "the company's legal form)", required = false) String shop,
                     @LLMParam(description = "The date of the purchase, YYYY-MM-DD", required = false) String date,
                     @LLMParam(description = "The time of the purchase, HH:MM", required = false) String time,
                     @LLMParam(description = "The total paid as printed", required = false) Double total,
                     @LLMParam(description = "A discount on the whole purchase that belongs to no line, above zero",
                             required = false) Double discount,
                     @LLMParam(description = "The currency's ISO code: CZK, EUR", required = false) String currency,
                     @LLMParam(description = "Every line of goods, in the receipt's order") List<LineRequest> lines);

    @LLMFunction(name = "match_lines", description = "Says which scanned item or which food the lines are. Give all of them "
            + "in one call; a line without a fitting food is left out. Answers with what was taken.")
    void matchLines(FunctionContinuation continuation,
                    @LLMParam(description = "The lines with what they are") List<MatchRequest> matches);
}
