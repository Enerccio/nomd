package com.github.enerccio.nomd.domain.importer.usda;

import java.util.List;

/**
 * One food of a FoodData Central JSON download (Foundation Foods, SR Legacy, FNDDS), as Gson reads it. Only the
 * fields nomd uses; the rest (input foods, conversion factors, attributes) is skipped. Values are per 100 g.
 *
 * @param fdcId             the food's id in FoodData Central
 * @param description       the name
 * @param dataType          "Foundation", "SR Legacy", "Survey (FNDDS)", "Branded"
 * @param foodCategory      the category of Foundation and SR Legacy foods
 * @param wweiaFoodCategory the category of FNDDS foods
 */
public record UsdaFood(Long fdcId, String description, String dataType, Category foodCategory,
                       WweiaCategory wweiaFoodCategory, List<FoodNutrient> foodNutrients, List<FoodPortion> foodPortions) {

    public record Category(String description) {
    }

    public record WweiaCategory(String wweiaFoodCategoryDescription) {
    }

    /** A value per 100 g; the amount can be missing (a nutrient analysed with no result). */
    public record FoodNutrient(Nutrient nutrient, Double amount) {
    }

    /**
     * @param id       FoodData Central's nutrient id (1008 for energy in kcal)
     * @param number   the nutrient number, a string in the downloads ("208", "269.3"); Gson reads a JSON number into it too
     * @param unitName "g", "mg", "µg" or "UG", "kcal", "kJ", "IU", in whatever case
     */
    public record Nutrient(Long id, String number, String name, String unitName) {
    }

    /**
     * A portion: FNDDS gives a whole description ("1 cup"), Foundation and SR Legacy an amount, a unit and a
     * modifier ("1" "tablespoon" "", or "1" "undetermined" "pat (1\" sq, 1/3\" high)"). The id is FDC's and unique; the
     * sequence number repeats within some Foundation foods.
     */
    public record FoodPortion(Long id, Integer sequenceNumber, Double amount, MeasureUnit measureUnit, String modifier,
                              String portionDescription, Double gramWeight) {
    }

    public record MeasureUnit(String name, String abbreviation) {
    }
}
