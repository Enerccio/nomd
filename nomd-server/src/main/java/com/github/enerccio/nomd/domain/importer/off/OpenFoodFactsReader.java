package com.github.enerccio.nomd.domain.importer.off;

import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.NutrientUnits;
import com.github.enerccio.nomd.domain.model.Portion;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Reads the CSV export of Open Food Facts ({@code en.openfoodfacts.org.products.csv.gz}, about 1.5 GB compressed): one
 * product a line, the columns separated by tabs (the texts hold no tabs or line breaks, and quotes are not special),
 * the values per 100 g (per 100 ml for drinks) in grams, energy in kJ and kcal, alcohol in % vol. A product is taken
 * when it has a barcode, a name and its energy; a value that cannot be (negative, more than 100 g in 100 g) is left out.
 */
public class OpenFoodFactsReader implements FoodDatabaseReader {

    /** The first column of the export. */
    public static final String FIRST_COLUMN = "code\t";

    private static final String PRODUCT_URL = "https://world.openfoodfacts.org/product/%s";
    /** A photo's address: the folder made of the barcode, the photo with its language and revision, the size. */
    private static final Pattern PHOTO_URL = Pattern.compile(
            "https?://(?:images|static)\\.openfoodfacts\\.org/images/products/([0-9/]+/[a-z0-9_-]+\\.\\d+)\\.\\w+\\.jpg");
    /** Grams of ethanol in 1 ml. */
    private static final double ETHANOL_DENSITY = 0.789;
    /** A food has at most this much energy per 100 g (fat: about 900 kcal). */
    private static final double MAX_KCAL = 950;

    /** The columns of the values per 100 g (in grams) and the catalog's nutrients. */
    static final Map<String, Nutrient> GRAMS = new LinkedHashMap<>();

    static {
        GRAMS.put("fat_100g", Nutrient.FAT);
        GRAMS.put("saturated-fat_100g", Nutrient.SATURATED);
        GRAMS.put("monounsaturated-fat_100g", Nutrient.MONOUNSATURATED);
        GRAMS.put("polyunsaturated-fat_100g", Nutrient.POLYUNSATURATED);
        GRAMS.put("omega-3-fat_100g", Nutrient.OMEGA_3);
        GRAMS.put("alpha-linolenic-acid_100g", Nutrient.ALA);
        GRAMS.put("eicosapentaenoic-acid_100g", Nutrient.EPA);
        GRAMS.put("docosahexaenoic-acid_100g", Nutrient.DHA);
        GRAMS.put("omega-6-fat_100g", Nutrient.OMEGA_6);
        GRAMS.put("linoleic-acid_100g", Nutrient.LA);
        GRAMS.put("arachidonic-acid_100g", Nutrient.AA);
        GRAMS.put("trans-fat_100g", Nutrient.TRANS);
        GRAMS.put("cholesterol_100g", Nutrient.CHOLESTEROL);
        GRAMS.put("carbohydrates_100g", Nutrient.CARBS);
        GRAMS.put("sugars_100g", Nutrient.SUGARS);
        GRAMS.put("added-sugars_100g", Nutrient.ADDED_SUGARS);
        GRAMS.put("sucrose_100g", Nutrient.SUCROSE);
        GRAMS.put("glucose_100g", Nutrient.GLUCOSE);
        GRAMS.put("fructose_100g", Nutrient.FRUCTOSE);
        GRAMS.put("lactose_100g", Nutrient.LACTOSE);
        GRAMS.put("maltose_100g", Nutrient.MALTOSE);
        GRAMS.put("galactose_100g", Nutrient.GALACTOSE);
        GRAMS.put("starch_100g", Nutrient.STARCH);
        GRAMS.put("polyols_100g", Nutrient.SUGAR_ALCOHOL);
        GRAMS.put("fiber_100g", Nutrient.FIBER);
        GRAMS.put("soluble-fiber_100g", Nutrient.FIBER_SOLUBLE);
        GRAMS.put("insoluble-fiber_100g", Nutrient.FIBER_INSOLUBLE);
        GRAMS.put("proteins_100g", Nutrient.PROTEIN);
        GRAMS.put("sodium_100g", Nutrient.SODIUM);
        GRAMS.put("vitamin-a_100g", Nutrient.VITAMIN_A);
        GRAMS.put("beta-carotene_100g", Nutrient.BETA_CAROTENE);
        GRAMS.put("vitamin-d_100g", Nutrient.VITAMIN_D);
        GRAMS.put("vitamin-e_100g", Nutrient.VITAMIN_E);
        GRAMS.put("vitamin-k_100g", Nutrient.VITAMIN_K);
        GRAMS.put("phylloquinone_100g", Nutrient.VITAMIN_K);
        GRAMS.put("vitamin-c_100g", Nutrient.VITAMIN_C);
        GRAMS.put("vitamin-b1_100g", Nutrient.VITAMIN_B1);
        GRAMS.put("vitamin-b2_100g", Nutrient.VITAMIN_B2);
        GRAMS.put("vitamin-pp_100g", Nutrient.VITAMIN_B3);
        GRAMS.put("pantothenic-acid_100g", Nutrient.VITAMIN_B5);
        GRAMS.put("vitamin-b6_100g", Nutrient.VITAMIN_B6);
        GRAMS.put("vitamin-b9_100g", Nutrient.FOLATE);
        // the first column a product has wins: folates where vitamin B9 is missing, phylloquinone (K1) for vitamin K
        GRAMS.put("folates_100g", Nutrient.FOLATE);
        GRAMS.put("vitamin-b12_100g", Nutrient.VITAMIN_B12);
        GRAMS.put("biotin_100g", Nutrient.BIOTIN);
        GRAMS.put("choline_100g", Nutrient.CHOLINE);
        GRAMS.put("potassium_100g", Nutrient.POTASSIUM);
        GRAMS.put("calcium_100g", Nutrient.CALCIUM);
        GRAMS.put("phosphorus_100g", Nutrient.PHOSPHORUS);
        GRAMS.put("iron_100g", Nutrient.IRON);
        GRAMS.put("magnesium_100g", Nutrient.MAGNESIUM);
        GRAMS.put("zinc_100g", Nutrient.ZINC);
        GRAMS.put("copper_100g", Nutrient.COPPER);
        GRAMS.put("manganese_100g", Nutrient.MANGANESE);
        GRAMS.put("fluoride_100g", Nutrient.FLUORIDE);
        GRAMS.put("selenium_100g", Nutrient.SELENIUM);
        GRAMS.put("chromium_100g", Nutrient.CHROMIUM);
        GRAMS.put("molybdenum_100g", Nutrient.MOLYBDENUM);
        GRAMS.put("iodine_100g", Nutrient.IODINE);
        GRAMS.put("caffeine_100g", Nutrient.CAFFEINE);
        GRAMS.put("water_100g", Nutrient.WATER);
    }

    @Override
    public void read(Path file, Sink sink) throws Exception {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(open(file), StandardCharsets.UTF_8), 1 << 20)) {
            String header = reader.readLine();
            if (header == null || !header.replace("﻿", "").startsWith(FIRST_COLUMN)) {
                throw new IllegalArgumentException("not an Open Food Facts CSV export");
            }
            Columns columns = new Columns(header.replace("﻿", "").split("\t", -1));
            String line;
            while ((line = reader.readLine()) != null) {
                ImportedFood food = food(columns, line.split("\t", -1));
                if (food == null) {
                    sink.skipped();
                } else {
                    sink.food(food);
                }
            }
        }
    }

    /** The export as downloaded (gzip) or unpacked. */
    public static InputStream open(Path file) throws IOException {
        InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 16);
        in.mark(4);
        byte[] magic = in.readNBytes(2);
        in.reset();
        if (isGzip(magic)) {
            return new GZIPInputStream(in, 1 << 16);
        }
        return in;
    }

    public static boolean isGzip(byte[] magic) {
        return magic.length >= 2 && (magic[0] & 0xff) == 0x1f && (magic[1] & 0xff) == 0x8b;
    }

    /** Where each column is. */
    static final class Columns {
        final Map<String, Integer> index = new HashMap<>();

        Columns(String[] names) {
            for (int i = 0; i < names.length; i++) {
                index.putIfAbsent(names[i].trim(), i);
            }
        }

        String text(String[] row, String column) {
            Integer i = index.get(column);
            if (i == null || i >= row.length) {
                return null;
            }
            String value = row[i].trim();
            return value.isEmpty() ? null : value;
        }

        Double number(String[] row, String column) {
            String text = text(row, column);
            if (text == null) {
                return null;
            }
            try {
                double value = Double.parseDouble(text.replace(',', '.'));
                return Double.isFinite(value) ? value : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** The product of a line, {@code null} when it is left out. */
    static ImportedFood food(Columns columns, String[] row) {
        String code = columns.text(row, "code");
        String barcode = code == null ? null : code.replaceAll("[^0-9]", "");
        String name = columns.text(row, "product_name");
        if (barcode == null || barcode.isEmpty() || name == null) {
            return null;
        }
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        Double kcal = columns.number(row, "energy-kcal_100g");
        if (kcal == null) {
            Double kj = columns.number(row, "energy-kj_100g");
            if (kj == null) {
                kj = columns.number(row, "energy_100g");
            }
            kcal = kj == null ? null : kj / NutrientUnits.KJ_PER_KCAL;
        }
        if (kcal == null || kcal < 0 || kcal > MAX_KCAL) {
            return null;
        }
        values.put(Nutrient.ENERGY, kcal);
        for (Map.Entry<String, Nutrient> column : GRAMS.entrySet()) {
            Double grams = columns.number(row, column.getKey());
            if (grams == null || grams < 0 || grams > 100) {
                continue;
            }
            Double value = NutrientUnits.convert(grams, "g", column.getValue());
            if (value != null) {
                values.putIfAbsent(column.getValue(), value);
            }
        }
        if (!values.containsKey(Nutrient.SODIUM)) {
            // labels give salt: sodium = salt / 2.5
            Double salt = columns.number(row, "salt_100g");
            if (salt != null && salt >= 0 && salt <= 100) {
                values.put(Nutrient.SODIUM, salt / 2.5 * 1000);
            }
        }
        Double alcohol = columns.number(row, "alcohol_100g");
        if (alcohol != null && alcohol >= 0 && alcohol <= 100) {
            values.put(Nutrient.ALCOHOL, alcohol * ETHANOL_DENSITY);
        }
        String photo = photo(columns, row, "image_url");
        List<String> aliases = new ArrayList<>();
        String generic = columns.text(row, "generic_name");
        if (generic != null && !generic.equalsIgnoreCase(name)) {
            aliases.add(generic);
        }
        return new ImportedFood(FoodSources.OPEN_FOOD_FACTS, barcode, name, aliases, category(columns, row),
                PRODUCT_URL.formatted(barcode), portions(columns, row), values, brand(columns, row), List.of(barcode),
                Map.of(), photo, photo == null ? null : labelPhoto(columns, row, photo));
    }

    /** The path of a photo's address without its size, {@code null} when the column has none (or no address of theirs). */
    private static String photo(Columns columns, String[] row, String column) {
        String url = columns.text(row, column);
        Matcher matcher = url == null ? null : PHOTO_URL.matcher(url);
        return matcher != null && matcher.matches() ? matcher.group(1) : null;
    }

    /** The name of the nutrition table's photo, which lies in the folder of the product's photo. */
    private static String labelPhoto(Columns columns, String[] row, String photo) {
        String label = photo(columns, row, "image_nutrition_url");
        String folder = photo.substring(0, photo.lastIndexOf('/') + 1);
        return label != null && label.startsWith(folder) ? label.substring(folder.length()) : null;
    }

    private static String brand(Columns columns, String[] row) {
        String brands = columns.text(row, "brands");
        if (brands == null) {
            return null;
        }
        // the first brand named ("," alone names none)
        for (String brand : brands.split(",")) {
            if (!brand.isBlank()) {
                return brand.trim();
            }
        }
        return null;
    }

    /** The main category, else the most specific of the categories. */
    private static String category(Columns columns, String[] row) {
        String main = columns.text(row, "main_category_en");
        if (main != null && !main.contains(":")) {
            return main;
        }
        String categories = columns.text(row, "categories_en");
        if (categories == null) {
            return null;
        }
        String[] all = categories.split(",");
        for (int i = all.length - 1; i >= 0; i--) {
            String category = all[i].trim();
            if (!category.isEmpty() && !category.contains(":")) {
                return category;
            }
        }
        return null;
    }

    /** The label's serving and the package, when their weight is known. */
    static List<Portion> portions(Columns columns, String[] row) {
        List<Portion> portions = new ArrayList<>();
        Double serving = columns.number(row, "serving_quantity");
        if (serving != null && serving > 0 && serving < 10000) {
            String text = columns.text(row, "serving_size");
            portions.add(new Portion("serving", text == null ? "1 serving (" + amount(serving) + " g)" : "1 serving (" + text + ")",
                    serving));
        }
        Double quantity = columns.number(row, "product_quantity");
        if (quantity != null && quantity > 0 && quantity < 100000 && (serving == null || !quantity.equals(serving))) {
            String text = columns.text(row, "quantity");
            portions.add(new Portion("package", text == null ? "1 package (" + amount(quantity) + " g)" : "1 package (" + text + ")",
                    quantity));
        }
        return portions;
    }

    private static String amount(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.1f", value);
    }
}
