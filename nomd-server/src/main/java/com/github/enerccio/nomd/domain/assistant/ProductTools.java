package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * What the model reading the photos of a bought product can do: find the food it is, or give the food its label
 * describes, and read its date. Everything is a draft the user confirms: nothing is created or changed.
 */
public interface ProductTools extends FoodLookupTools {

    @LLMFunction(name = "propose_known", description = "Says that the product is a food that search_foods or "
            + "find_barcode found: the same product (its barcode, or its brand and name), not merely a similar one.")
    void proposeKnown(FunctionContinuation continuation,
                      @LLMParam(description = "The food's id") String id);

    @LLMFunction(name = "propose_food", description = "Proposes a new food read from the product's nutrition label, when "
            + "no known food is this product. Transcribe the label exactly: never estimate or fill in a value the label "
            + "does not print. Without a readable label don't call this; call propose_name. Answers with what was "
            + "understood, or with what was wrong (then fix it and call again).")
    void proposeFood(FunctionContinuation continuation,
                     @LLMParam(description = "The food as the label gives it") LabelTools.NewFood food);

    @LLMFunction(name = "propose_name", description = "Only names the product, when its label cannot be read and no "
            + "known food is it.")
    void proposeName(FunctionContinuation continuation,
                     @LLMParam(description = "The product's name as on the package, with its brand") String name,
                     @LLMParam(description = "The net weight of the package in grams, when it is printed",
                             required = false) Double grams);

    @LLMFunction(name = "set_date", description = "Gives the date printed on the package, only when a photo shows it.")
    void setDate(FunctionContinuation continuation,
                 @LLMParam(description = "The date as yyyy-MM-dd; a date with only a month and a year is that month's "
                         + "last day") String date,
                 @LLMParam(description = "use_by for a safety date (Use by, Spotřebujte do, Zu verbrauchen bis, À "
                         + "consommer jusqu'au), best_before for a quality date (Best before, Minimální trvanlivost do, "
                         + "Mindestens haltbar bis, À consommer de préférence avant)") String kind);

    @LLMFunction(name = "set_keeping", description = "Says how the package is to be kept, as it is printed on it.")
    void setKeeping(FunctionContinuation continuation,
                    @LLMParam(description = "Where: fridge, freezer or room", required = false) String place,
                    @LLMParam(description = "How many days it keeps once opened, when the package says so",
                            required = false) Integer daysOpened);
}
