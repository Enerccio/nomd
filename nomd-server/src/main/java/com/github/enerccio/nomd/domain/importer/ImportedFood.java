package com.github.enerccio.nomd.domain.importer;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;

import java.util.List;
import java.util.Map;

/**
 * One food read from a food database download, in nomd's terms, before it is saved as a shared food.
 *
 * @param source    the food's source code ({@code FoodSources})
 * @param sourceId  its id in the source (an FDC id, a BLS code)
 * @param name      the name shown
 * @param aliases   other names it is found by (the original language's)
 * @param category  the source's category, {@code null} without one
 * @param sourceUrl the food's page in the source, {@code null} without one
 * @param portions  portions with a weight
 * @param values    per 100 g, in the catalog's units; a nutrient not in the map is unknown
 */
public record ImportedFood(String source, String sourceId, String name, List<String> aliases, String category,
                           String sourceUrl, List<Portion> portions, Map<Nutrient, Double> values) {
}
