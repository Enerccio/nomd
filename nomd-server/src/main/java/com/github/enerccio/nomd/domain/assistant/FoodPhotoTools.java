package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/**
 * Looking at a food's photos: its package, nutrition label, the list of ingredients. Every tool set that shows a
 * food (the tool {@code food}, which says how many photos it has) has it. The photo goes to the model as an image in
 * the message after the tool's answer, and only to a model that takes images.
 */
public interface FoodPhotoTools {

    @LLMFunction(name = "get_photo", description = "Shows one of a food's photos (the package, its nutrition label, "
            + "the ingredients list): the tool food says how many it has. The image follows in the next message. Use "
            + "it when the photo answers what the values do not, e.g. a supplement's ingredients or forms, the "
            + "allergens, what a label prints beside the values.")
    void getPhoto(FunctionContinuation continuation,
                  @LLMParam(description = "The food's id (from the tools that find foods)") String food,
                  @LLMParam(description = "Which photo: 1 for the main one (default), 2 for the second...",
                          required = false) Integer number);
}
