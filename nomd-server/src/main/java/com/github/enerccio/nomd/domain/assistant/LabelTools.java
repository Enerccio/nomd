package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/**
 * What a model reading food photos can do: find foods (by name or barcode), look into one, create a food from a
 * nutrition label it sees, correct a found food whose values the label shows wrong or missing, and rename a found food
 * whose name is too short or poor. The Foods section
 * uses these alone; logging to the diary adds {@link PhotoTools}.
 */
public interface LabelTools extends FoodPhotoTools {
    /** A value read from a nutrition label. */
    record LabelValue(
            @JsonPropertyDescription("The nutrient's code: energy (kcal), energy_kj, fat, saturated, monounsaturated, "
                    + "polyunsaturated, trans, carbs, sugars, added_sugars, sugar_alcohol, starch, fiber, protein, salt "
                    + "(grams of salt), sodium (mg), cholesterol (mg), or another code from nutrient_codes (vitamins, "
                    + "minerals, the user's own nutrients)") String nutrient,
            @JsonPropertyDescription("The number exactly as the label prints it, never converted") Double value,
            @JsonPropertyDescription("The unit the label prints beside the number: g, mg, µg (mcg), IU, kcal or kJ "
                    + "('IU natural' or 'IU synthetic' for vitamin E); nomd converts it") String unit) {
    }

    /** A portion of a new food. */
    record PortionRequest(
            @JsonPropertyDescription("Its name, e.g. '1 package', '1 piece' or a supplement's '1 serving'") String name,
            @JsonPropertyDescription("Its weight in grams (for a supplement's portion of units, only when the label "
                    + "prints it)") Double grams,
            @JsonPropertyDescription("A supplement's portion: how many units it is, e.g. 2 for a serving of 2 "
                    + "capsules, the count for the package (240 for a box of 240 capsules)") Double units) {
    }

    /** A food read from a nutrition label. */
    record NewFood(
            @JsonPropertyDescription("The product's name as on the package") String name,
            @JsonPropertyDescription("The brand or producer, when the package shows it") String brand,
            @JsonPropertyDescription("A short category, e.g. 'Pastry' or 'Grains'") String category,
            @JsonPropertyDescription("The barcode (EAN) digits, when the photo shows all of them") String barcode,
            @JsonPropertyDescription("How many grams the values are given for: 100 for a 'per 100 g' table (default), "
                    + "or the serving's grams when the label gives values per serving only; not for a supplement")
            Double perGrams,
            @JsonPropertyDescription("True for a supplement taken by the piece (tablets, capsules, a scoop) whose label "
                    + "gives amounts per dose: its values are kept per unit; energy and macronutrients are not needed, "
                    + "but give those the label prints (an oil capsule's fat and energy)") Boolean supplement,
            @JsonPropertyDescription("A supplement's unit, e.g. 'tablet', 'capsule', 'scoop'") String unitName,
            @JsonPropertyDescription("A supplement: what one unit weighs in grams, as the label prints it or the "
                    + "package's net weight divided by how many units it holds (336 g of 240 capsules: 1.4)")
            Double unitGrams,
            @JsonPropertyDescription("A supplement: how many units the values are given for, e.g. 6 for 'per 6 "
                    + "tablets' (default 1)") Double perUnits,
            @JsonPropertyDescription("The label's values, each as printed") List<LabelValue> values,
            @JsonPropertyDescription("Whether the label's carbohydrates include the fiber: true for a US 'Total "
                    + "Carbohydrate' with dietary fiber under it; false or left out for a European label, whose "
                    + "carbohydrates are without fiber (fiber is its own line). nomd stores the total, so it adds the "
                    + "fiber to a European label's carbohydrates") Boolean carbsIncludeFiber,
            @JsonPropertyDescription("Portions: the package weight as '1 package', a piece or serving the label names. "
                    + "A supplement's portions are counts of units with units: the serving the label names ('1 "
                    + "serving', 2 capsules) and the package ('1 package', its count), never the package's net "
                    + "weight as one unit") List<PortionRequest> portions,
            @JsonPropertyDescription("Which photo shows the product best (its front or package), kept as the food's "
                    + "photo: 1 for the first photo the user sent, 2 for the second; leave it out when none does")
            Integer photo,
            @JsonPropertyDescription("The other photos of this same product, kept with the food: its nutrition "
                    + "label, the ingredients, the back of the package (2 for the second photo the user sent...); "
                    + "never a photo of another product") List<Integer> morePhotos,
            @JsonPropertyDescription("True only when the user explicitly asked to create this food although a food "
                    + "like it exists or the label lacks energy or macronutrients: it is created anyway (with only "
                    + "the values given)") Boolean override) {
    }

    /** Values of a stored food that a nutrition label shows to be wrong or missing. */
    record FoodCorrection(
            @JsonPropertyDescription("The food's id (from search_foods or find_barcode)") String id,
            @JsonPropertyDescription("Every value the label prints, each as printed (the same codes as create_food), "
                    + "also those the food already has: nomd works out what changes (a European label's carbohydrates "
                    + "get the fiber); the food's values the label does not print stay") List<LabelValue> values,
            @JsonPropertyDescription("How many grams the values are given for: 100 for a 'per 100 g' table (default), "
                    + "or the serving's grams when the label gives values per serving only; not for a supplement")
            Double perGrams,
            @JsonPropertyDescription("A supplement: how many units the values are given for (default 1)")
            Double perUnits,
            @JsonPropertyDescription("Whether the label's carbohydrates include the fiber (a US 'Total "
                    + "Carbohydrate'); false or left out for a European label") Boolean carbsIncludeFiber,
            @JsonPropertyDescription("The barcode digits when the photo shows all of them and the food lacks it")
            String barcode,
            @JsonPropertyDescription("The photos of this product the user sent (its label, the ingredients), kept "
                    + "with the corrected food: 1 for the first photo, 2 for the second; leave it out when none shows "
                    + "it") List<Integer> photos) {
    }

    @LLMFunction(name = "search_foods", description = "Finds foods by name in the user's own foods, recipes and the food "
            + "databases. Returns each food's id, name, brand, category and energy per 100 g; the other tools take "
            + "the id.")
    void searchFoods(FunctionContinuation continuation,
                     @LLMParam(description = "Words of the food's name, e.g. 'rye bread'") String query,
                     @LLMParam(description = "How many foods at most (default 10, at most 30)", required = false)
                     Integer limit);

    @LLMFunction(name = "food", description = "Shows a food or recipe by its id: name, kind, brand, category, portions, "
            + "every known nutrient per 100 g and, for a recipe, its final weight and its ingredients with their ids.")
    void food(FunctionContinuation continuation,
              @LLMParam(description = "The food's id: a number like 260411, or source:id for a database food") String id);

    @LLMFunction(name = "find_barcode", description = "Finds the foods with a barcode (EAN) in the user's own foods and "
            + "the food databases.")
    void findBarcode(FunctionContinuation continuation,
                     @LLMParam(description = "The barcode's digits") String barcode);

    @LLMFunction(name = "nutrient_codes", description = "Every nutrient nomd keeps, with its code: vitamins, "
            + "minerals and the rest beyond a label's usual lines, then the user's own nutrients (codes own_...). Call it "
            + "when a label (or a supplement's) prints such values, so that each goes into create_food with its code "
            + "and the unit the label prints.")
    void nutrientCodes(FunctionContinuation continuation);

    @LLMFunction(name = "correct_food", description = "Corrects a food that search_foods or find_barcode found "
            + "when a nutrition label in a photo or a document shows the same product (its barcode, or its brand and "
            + "name) and the food has values wrong or missing (protein, fiber, salt left out of a database's entry). "
            + "Give every value the label prints, transcribed exactly as for create_food, also those that already "
            + "match (nomd stores the total carbohydrates, so a European label's need its fiber); never estimate. A database's food is not changed: the user gets their own version of it (their diary and "
            + "recipes use it from then on); the user's own food is changed. Not for a recipe. Answers with what "
            + "changed, value by value (or with what was wrong: then nothing changed).")
    void correctFood(FunctionContinuation continuation,
                     @LLMParam(description = "The food and the label's values") FoodCorrection correction);

    @LLMFunction(name = "rename_food", description = "Renames a food that search_foods, find_barcode or food found "
            + "when its name is too short, vague or wrong for what it is, so that the user recognizes and finds it "
            + "again: a database entry called 'Bread' or 'Yogurt' for a particular branded product, a name in capitals, "
            + "with codes or cut off. The new name comes from the package's name in a photo or a document, or from "
            + "what the user says, never a guess about a different product. Not to translate or restyle a name that "
            + "is fine. A database's food is not changed: the user gets their own version of it (their diary and "
            + "recipes use it from then on); the user's own food is renamed. Not for a recipe. Answers with the "
            + "food as it is named now (or with what was wrong: then nothing changed).")
    void renameFood(FunctionContinuation continuation,
                    @LLMParam(description = "The food's id (from search_foods or find_barcode)") String id,
                    @LLMParam(description = "The new name, e.g. 'Whole rye bread with sunflower seeds'") String name,
                    @LLMParam(description = "The brand or producer, when the package shows it and the food has "
                            + "none or a wrong one", required = false) String brand);

    @LLMFunction(name = "create_food", description = "Creates a food of the user's from a nutrition label that a photo "
            + "or a document (a PDF's nutrition table) shows, when neither search_foods nor find_barcode found the product, "
            + "or one the user asks for. Transcribe the label exactly: never estimate or fill in a value the label does "
            + "not print; a value the user states counts as printed. Energy, fat, carbs and protein are needed, except "
            + "for a supplement or with override: a supplement with no energy and no macronutrients (only vitamins, "
            + "minerals or fiber) is normal, create it as it is without remarks. Answers with the new food's id and values (or with what was wrong: "
            + "then nothing was created).")
    void createFood(FunctionContinuation continuation,
                    @LLMParam(description = "The food as the label gives it") NewFood food);
}
