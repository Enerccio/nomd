package com.github.enerccio.nomd.domain.importer.usda;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.model.Portion;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.MalformedJsonException;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads a JSON download of USDA FoodData Central (Foundation Foods, SR Legacy, FNDDS, Branded): the ZIP as downloaded
 * or the JSON inside it, as a stream (SR Legacy's JSON is about 200 MB, Branded's about 3 GB).
 */
public class UsdaReader implements FoodDatabaseReader {

    private static final Gson GSON = new Gson();
    private static final String FOOD_URL = "https://fdc.nal.usda.gov/food-details/%d/nutrients";

    @Override
    public void read(Path file, Sink sink) throws Exception {
        try (InputStream in = open(file)) {
            read(new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8)), sink);
        } catch (JsonParseException | MalformedJsonException | IllegalStateException e) {
            // Gson's and JsonReader's ways of saying the text is not JSON of the expected shape
            throw new IllegalArgumentException("not a FoodData Central JSON file: " + e.getMessage(), e);
        }
    }

    /** The download itself (a ZIP with one JSON file) or the JSON file. */
    static InputStream open(Path file) throws IOException {
        InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 16);
        in.mark(4);
        byte[] magic = in.readNBytes(2);
        in.reset();
        if (magic.length == 2 && magic[0] == 'P' && magic[1] == 'K') {
            ZipInputStream zip = new ZipInputStream(in);
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (!entry.isDirectory() && name.toLowerCase(Locale.ROOT).endsWith(".json") && !name.contains("__MACOSX")) {
                    return zip;
                }
            }
            zip.close();
            throw new IllegalArgumentException("the ZIP has no JSON file");
        }
        return in;
    }

    /**
     * The downloads are one object with an array of foods ({@code {"SRLegacyFoods": [...]}}); the name of the array is
     * not relied on, every array of objects is read. A bare array of foods (as the API returns) is read too.
     */
    private void read(JsonReader reader, Sink sink) throws Exception {
        if (reader.peek() == JsonToken.BEGIN_ARRAY) {
            readFoods(reader, null, sink);
            return;
        }
        reader.beginObject();
        while (reader.hasNext()) {
            String name = reader.nextName();
            if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                readFoods(reader, name, sink);
            } else {
                reader.skipValue();
            }
        }
        reader.endObject();
    }

    private void readFoods(JsonReader reader, String arrayName, Sink sink) throws Exception {
        reader.beginArray();
        while (reader.hasNext()) {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                reader.skipValue();
                continue;
            }
            UsdaFood item = GSON.fromJson(reader, UsdaFood.class);
            String source = source(item.dataType(), arrayName);
            if (source == null) {
                sink.warn("A food of the unknown type \"" + item.dataType() + "\" was left out");
                sink.skipped();
                continue;
            }
            if (item.fdcId() == null || item.description() == null || item.description().isBlank()) {
                sink.warn("A food without an FDC id or a name was left out");
                sink.skipped();
                continue;
            }
            UsdaNutrients.Values values = UsdaNutrients.map(item.foodNutrients());
            values.unmapped().forEach(sink::unmapped);
            String name = sentenceCase(item.description().trim());
            for (String problem : values.problems()) {
                sink.warn("\"" + name + "\" (" + item.fdcId() + "): " + problem);
            }
            List<Portion> portions = portions(item.foodPortions());
            Portion serving = serving(item);
            if (serving != null) {
                portions.addFirst(serving);
            }
            String barcode = item.gtinUpc() == null ? null : item.gtinUpc().replaceAll("[^0-9]", "");
            sink.food(new ImportedFood(source, String.valueOf(item.fdcId()), name, List.of(), category(item),
                    FOOD_URL.formatted(item.fdcId()), portions, values.values(), brand(item),
                    barcode == null || barcode.isEmpty() ? List.of() : List.of(barcode)));
        }
        reader.endArray();
    }

    /**
     * The source of a food: by its data type, by the name of its array when the type is missing.
     *
     */
    static String source(String dataType, String arrayName) {
        String type = dataType == null || dataType.isBlank() ? arrayName : dataType;
        String t = type == null ? "" : type.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        if (t.contains("branded")) {
            return FoodSources.USDA_BRANDED;
        }
        if (t.contains("foundation")) {
            return FoodSources.USDA_FOUNDATION;
        }
        if (t.contains("srlegacy")) {
            return FoodSources.USDA_SR_LEGACY;
        }
        if (t.contains("survey") || t.contains("fndds")) {
            return FoodSources.USDA_FNDDS;
        }
        return null;
    }

    /** The label's serving of a branded food, {@code null} without one. */
    static Portion serving(UsdaFood item) {
        if (item.servingSize() == null || !(item.servingSize() > 0) || item.servingSizeUnit() == null) {
            return null;
        }
        String unit = switch (item.servingSizeUnit().trim().toLowerCase(Locale.ROOT)) {
            case "g", "grm" -> "g";
            // the values are per 100 ml then, so the millilitres weigh as the grams do
            case "ml", "mlt" -> "ml";
            default -> null;
        };
        if (unit == null) {
            return null;
        }
        double size = item.servingSize();
        String amount = (size == Math.rint(size) ? String.valueOf((long) size) : String.valueOf(size)) + " " + unit;
        String text = item.householdServingFullText() == null ? "" : item.householdServingFullText().trim();
        String name = text.isEmpty() || text.equalsIgnoreCase(amount) ? "1 serving (" + amount + ")" : text + " (" + amount + ")";
        return new Portion("serving", name, size);
    }

    private static String brand(UsdaFood item) {
        String brand = item.brandName() != null && !item.brandName().isBlank() ? item.brandName() : item.brandOwner();
        return brand == null || brand.isBlank() ? null : sentenceCase(brand.trim());
    }

    /** "CHOCOLATE CHIP COOKIES" as "Chocolate chip cookies"; a name with small letters stays as it is. */
    static String sentenceCase(String text) {
        if (text.isEmpty() || !text.equals(text.toUpperCase(Locale.ROOT)) || text.equals(text.toLowerCase(Locale.ROOT))) {
            return text;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static String category(UsdaFood item) {
        if (item.brandedFoodCategory() != null && !item.brandedFoodCategory().isBlank()) {
            return item.brandedFoodCategory().trim();
        }
        if (item.foodCategory() != null && item.foodCategory().description() != null && !item.foodCategory().description().isBlank()) {
            return item.foodCategory().description().trim();
        }
        if (item.wweiaFoodCategory() != null && item.wweiaFoodCategory().wweiaFoodCategoryDescription() != null
                && !item.wweiaFoodCategory().wweiaFoodCategoryDescription().isBlank()) {
            return item.wweiaFoodCategory().wweiaFoodCategoryDescription().trim();
        }
        return null;
    }

    /**
     * The portions with a weight, keyed by FDC's portion id (unique and kept between releases, so diary entries keep
     * their portion when the food is imported again), by the sequence number or the position when it has none.
     */
    static List<Portion> portions(List<UsdaFood.FoodPortion> portions) {
        List<Portion> result = new ArrayList<>();
        if (portions == null) {
            return result;
        }
        Set<String> keys = new LinkedHashSet<>();
        int index = 0;
        for (UsdaFood.FoodPortion portion : portions) {
            index++;
            if (portion == null || portion.gramWeight() == null || !(portion.gramWeight() > 0)) {
                continue;
            }
            String name = portionName(portion);
            if (name == null) {
                continue;
            }
            String key = portion.id() != null ? "u" + portion.id()
                    : "s" + (portion.sequenceNumber() != null ? portion.sequenceNumber() : index);
            if (!keys.add(key)) {
                key = "u" + index + "-" + keys.size();
                keys.add(key);
            }
            result.add(new Portion(key, name, portion.gramWeight()));
        }
        return result;
    }

    /**
     * "1 cup" (FNDDS), "1 tablespoon", "1 pat (1\" sq, 1/3\" high)", "1 serving (RACC)" (amount, unit unless
     * undetermined, modifier).
     */
    static String portionName(UsdaFood.FoodPortion portion) {
        if (portion.portionDescription() != null && !portion.portionDescription().isBlank()) {
            return portion.portionDescription().trim();
        }
        StringBuilder name = new StringBuilder();
        if (portion.amount() != null && portion.amount() > 0) {
            double amount = portion.amount();
            name.append(amount == Math.rint(amount) ? String.valueOf((long) amount) : String.valueOf(amount));
        }
        String unit = portion.measureUnit() == null || portion.measureUnit().name() == null ? "" : portion.measureUnit().name().trim();
        if (unit.equalsIgnoreCase("RACC")) {
            // the Reference Amount Customarily Consumed: the serving of US labels
            unit = "serving (RACC)";
        }
        if (!unit.isEmpty() && !unit.equalsIgnoreCase("undetermined")) {
            name.append(name.isEmpty() ? "" : " ").append(unit);
        }
        String modifier = portion.modifier() == null ? "" : portion.modifier().trim();
        if (!modifier.isEmpty()) {
            name.append(name.isEmpty() ? "" : " ").append(modifier);
        }
        String text = name.toString().trim();
        return text.isEmpty() || text.matches("^[\\d.]+$") ? null : text;
    }
}
