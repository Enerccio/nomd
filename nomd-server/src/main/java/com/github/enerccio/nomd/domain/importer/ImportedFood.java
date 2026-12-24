package com.github.enerccio.nomd.domain.importer;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Portion;

import java.util.List;
import java.util.Map;

/**
 * One food of a reference database (read from a download, or from the database's file in the {@code ReferenceStore}),
 * in nomd's terms.
 *
 * @param source    the food's source code ({@code FoodSources})
 * @param sourceId  its id in the source (an FDC id, a BLS code, a barcode)
 * @param name      the name shown
 * @param aliases   other names it is found by (the original language's)
 * @param category  the source's category, {@code null} without one
 * @param sourceUrl the food's page in the source, {@code null} without one
 * @param portions  portions with a weight
 * @param values    per 100 g, in the catalog's units; a nutrient not in the map is unknown
 * @param brand     the brand of a product, {@code null} for a generic food
 * @param barcodes  the EAN/UPC codes of a product, digits only
 * @param names     the name translated into other languages (language code → name), made by an administrator's
 *                  translation of the database; empty for a food read from a download
 * @param photo     where the source has the product's photo (its path without the size, {@code
 *                  301/762/042/2003/front_en.879}), {@code null} without one
 * @param labelPhoto the name of the photo of its nutrition table in the same folder ({@code nutrition_en.822}), {@code
 *                  null} without one
 */
public record ImportedFood(String source, String sourceId, String name, List<String> aliases, String category,
                           String sourceUrl, List<Portion> portions, Map<Nutrient, Double> values, String brand,
                           List<String> barcodes, Map<String, String> names, String photo, String labelPhoto) {

    public ImportedFood {
        aliases = aliases == null ? List.of() : aliases;
        portions = portions == null ? List.of() : portions;
        values = values == null ? Map.of() : values;
        barcodes = barcodes == null ? List.of() : barcodes;
        names = names == null ? Map.of() : names;
    }

    /** A food without photos. */
    public ImportedFood(String source, String sourceId, String name, List<String> aliases, String category,
                        String sourceUrl, List<Portion> portions, Map<Nutrient, Double> values, String brand,
                        List<String> barcodes, Map<String, String> names) {
        this(source, sourceId, name, aliases, category, sourceUrl, portions, values, brand, barcodes, names, null, null);
    }

    /** A food without translated names. */
    public ImportedFood(String source, String sourceId, String name, List<String> aliases, String category,
                        String sourceUrl, List<Portion> portions, Map<Nutrient, Double> values, String brand,
                        List<String> barcodes) {
        this(source, sourceId, name, aliases, category, sourceUrl, portions, values, brand, barcodes, Map.of());
    }

    /** A generic food: no brand, no barcodes. */
    public ImportedFood(String source, String sourceId, String name, List<String> aliases, String category,
                        String sourceUrl, List<Portion> portions, Map<Nutrient, Double> values) {
        this(source, sourceId, name, aliases, category, sourceUrl, portions, values, null, List.of());
    }
}
