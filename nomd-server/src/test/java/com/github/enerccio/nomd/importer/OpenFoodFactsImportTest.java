package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The import of Open Food Facts' CSV export, on made-up products in its layout (a few of its columns, in another
 * order than the real export's: the reader finds them by name).
 */
class OpenFoodFactsImportTest extends NomdTestBase {

    private static final String HEADER = String.join("\t", "code", "url", "product_name", "generic_name", "quantity",
            "brands", "categories_en", "main_category_en", "serving_size", "serving_quantity", "product_quantity",
            "energy-kj_100g", "energy-kcal_100g", "fat_100g", "saturated-fat_100g", "carbohydrates_100g", "sugars_100g",
            "fiber_100g", "proteins_100g", "salt_100g", "sodium_100g", "alcohol_100g", "vitamin-d_100g", "calcium_100g");

    private static String row(String... values) {
        return String.join("\t", values);
    }

    private static final String EXPORT = String.join("\n", HEADER,
            // a full product: the serving and the package, sodium given, vitamin D in grams
            row("0099000000017", "x", "Test muesli \"crunchy\"", "Oat muesli", "500 g", "Zorvex Mills,Other Brand",
                    "Breakfasts,Cereals,Mueslis", "en:mueslis", "45 g", "45", "500",
                    "1700", "406", "12", "2", "60", "18", "8", "10", "0.1", "0.04", "", "0.0000025", "0.12"),
            // energy in kJ only, salt and no sodium, alcohol in % vol, a value that cannot be
            row("0099000000024", "x", "Test lager", "", "500 ml", ",", "Beers,", "", "", "", "500",
                    "180", "", "0", "", "3.5", "200", "", "0.5", "0.02", "", "5", "", ""),
            // no energy: left out
            row("0099000000031", "x", "Test mystery", "", "", "", "", "", "", "", "",
                    "", "", "1", "", "", "", "", "", "", "", "", "", ""),
            // no name: left out
            row("0099000000048", "x", "", "", "", "", "", "", "", "", "",
                    "", "100", "", "", "", "", "", "", "", "", "", "", "")) + "\n";

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @TempDir
    Path dir;

    @Test
    void productsWithANameAndEnergyAreImported() throws Exception {
        loginAdmin();
        Path file = dir.resolve("en.openfoodfacts.org.products.csv.gz");
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
            out.write(EXPORT.getBytes(StandardCharsets.UTF_8));
        }
        FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.OPEN_FOOD_FACTS, file, null);
        assertThat(result.foods()).isEqualTo(2);
        assertThat(result.skipped()).isEqualTo(2);

        login();
        Food muesli = foodService.findByBarcode("0099000000017").getFirst();
        assertThat(muesli.isTransient()).isTrue();
        assertThat(muesli.getSource()).isEqualTo(FoodSources.OPEN_FOOD_FACTS);
        assertThat(muesli.getName()).isEqualTo("Test muesli \"crunchy\"");
        assertThat(muesli.getAliases()).containsExactly("Oat muesli");
        assertThat(muesli.getBrand()).isEqualTo("Zorvex Mills");
        assertThat(muesli.getCategory()).isEqualTo("Mueslis");
        assertThat(muesli.getSourceUrl()).isEqualTo("https://world.openfoodfacts.org/product/0099000000017");
        assertThat(muesli.getPortions()).extracting(p -> p.key() + " " + p.name() + "=" + p.grams())
                .containsExactly("serving 1 serving (45 g)=45.0", "package 1 package (500 g)=500.0");
        Map<Nutrient, Double> values = foodService.getNutrients(muesli);
        assertThat(values.get(Nutrient.ENERGY)).isEqualTo(406.0);
        assertThat(values.get(Nutrient.SODIUM)).isCloseTo(40.0, within(1e-9));
        assertThat(values.get(Nutrient.VITAMIN_D)).isCloseTo(100.0, within(1e-6));
        assertThat(values.get(Nutrient.CALCIUM)).isCloseTo(120.0, within(1e-9));

        Food lager = foodService.findBySource(FoodSources.OPEN_FOOD_FACTS, "0099000000024");
        assertThat(lager.getId()).isNotNull();
        Map<Nutrient, Double> beer = foodService.getNutrients(lager);
        assertThat(beer.get(Nutrient.ENERGY)).isCloseTo(180 / 4.184, within(1e-9));
        assertThat(beer.get(Nutrient.SODIUM)).isCloseTo(8.0, within(1e-9));
        assertThat(beer.get(Nutrient.ALCOHOL)).isCloseTo(5 * 0.789, within(1e-9));
        assertThat(beer).doesNotContainKey(Nutrient.SUGARS);
        assertThat(lager.getPortions()).extracting(p -> p.name()).containsExactly("1 package (500 ml)");

        assertThat(foodService.search("test muesli", 10)).extracting(Food::getSourceId).containsExactly("0099000000017");
        assertThat(foodService.search("zorvex mills", 10)).extracting(Food::getSourceId).containsExactly("0099000000017");
    }

    @Test
    void otherFilesAreRefused() throws Exception {
        loginAdmin();
        Path csv = Files.writeString(dir.resolve("other.csv"), "id\tname\n1\tx\n");
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.OPEN_FOOD_FACTS, csv, null))
                .isInstanceOf(FoodDatabaseImportService.WrongFileException.class);
        Path gz = dir.resolve("other.csv.gz");
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(gz))) {
            out.write("hello".getBytes(StandardCharsets.UTF_8));
        }
        assertThatThrownBy(() -> importService.importFile(FoodDatabase.OPEN_FOOD_FACTS, gz, null))
                .isInstanceOf(FoodDatabaseImportService.WrongFileException.class);
        assertThat(List.of(FoodDatabase.values())).contains(FoodDatabase.OPEN_FOOD_FACTS);
    }
}
