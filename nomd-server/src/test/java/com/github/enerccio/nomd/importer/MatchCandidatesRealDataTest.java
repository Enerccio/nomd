package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The full-text candidates of real food databases for a list of food names, for matching them outside nomd (with a
 * language model): imports real downloads into the test database, then writes, for every name of the list (one per
 * line), the best candidates with their source, id, names and main values as JSON. Runs only when given the files
 * ({@code -Dnomd.match.names=<names.txt> -Dnomd.match.out=<candidates.json>
 * -Dnomd.match.databases=USDA_SR_LEGACY=<file>,FINELI=<file>}, or {@code -Dnomd.match.reference=<folder>} to use the
 * reference files already built there, optionally {@code -Dnomd.match.limit=25}); the files
 * and the output are never part of the repository. With {@code -Dnomd.match.import=<foods.json>} it then imports that
 * nomd data file as a user (a converter's output, checked against the same databases) and prints its warnings; with
 * {@code -Dnomd.match.totals=<totals.json>} it also writes what nomd computes for every day of the diary, per nutrient
 * code (to compare with what the other program computed).
 */
@EnabledIfSystemProperty(named = "nomd.match.names", matches = ".+")
class MatchCandidatesRealDataTest extends NomdTestBase {

    private static final java.util.Set<String> BRANDED = java.util.Set.of(
            com.github.enerccio.nomd.domain.collections.FoodSources.OPEN_FOOD_FACTS,
            com.github.enerccio.nomd.domain.collections.FoodSources.USDA_BRANDED);

    private static final List<Nutrient> SHOWN = List.of(Nutrient.ENERGY, Nutrient.PROTEIN, Nutrient.FAT, Nutrient.CARBS,
            Nutrient.FIBER, Nutrient.SUGARS);

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DataTransferService transferService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private com.github.enerccio.nomd.domain.reference.ReferenceStore referenceStore;

    record Candidate(String source, String sourceId, String name, String brand, List<String> aliases, String category,
                     Map<String, Double> per100g) {
    }

    record Candidates(String name, List<Candidate> candidates) {
    }

    @Test
    void writesTheCandidates() throws Exception {
        loginAdmin();
        String reference = System.getProperty("nomd.match.reference");
        if (reference != null && !reference.isBlank()) {
            referenceStore.setFolder(Path.of(reference));
        }
        for (String database : System.getProperty("nomd.match.databases", "").split(",")) {
            if (database.isBlank()) {
                continue;
            }
            String[] parts = database.split("=", 2);
            long start = System.currentTimeMillis();
            FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.valueOf(parts[0].trim()),
                    Path.of(parts[1].trim()), null);
            System.out.printf("%s: %d foods in %d s%n", parts[0], result.foods(), (System.currentTimeMillis() - start) / 1000);
        }
        int limit = Integer.parseInt(System.getProperty("nomd.match.limit", "25"));
        List<Candidates> out = new ArrayList<>();
        long start = System.currentTimeMillis();
        for (String name : Files.readAllLines(Path.of(System.getProperty("nomd.match.names")), StandardCharsets.UTF_8)) {
            if (name.isBlank()) {
                continue;
            }
            List<Candidate> candidates = new ArrayList<>();
            // the products of the branded databases (millions) would crowd out the national tables: at most half each
            List<Food> pool = foodService.findSharedCandidates(name, limit * 4);
            List<Food> picked = new ArrayList<>();
            int branded = 0;
            int generic = 0;
            for (Food food : pool) {
                boolean isBranded = BRANDED.contains(food.getSource());
                if (isBranded ? branded < (limit + 1) / 2 : generic < limit / 2) {
                    picked.add(food);
                    if (isBranded) {
                        branded++;
                    } else {
                        generic++;
                    }
                }
            }
            for (Food food : pool) {
                if (picked.size() >= limit) {
                    break;
                }
                if (!picked.contains(food)) {
                    picked.add(food);
                }
            }
            for (Food food : picked) {
                Map<Nutrient, Double> values = foodService.getNutrients(food);
                Map<String, Double> shown = new LinkedHashMap<>();
                for (Nutrient nutrient : SHOWN) {
                    if (values.containsKey(nutrient)) {
                        shown.put(nutrient.getCode(), Math.round(values.get(nutrient) * 10) / 10.0);
                    }
                }
                List<String> aliases = food.getAliases();
                candidates.add(new Candidate(food.getSource(), food.getSourceId(), food.getName(), food.getBrand(),
                        aliases.size() > 2 ? aliases.subList(0, 2) : aliases, food.getCategory(), shown));
            }
            out.add(new Candidates(name, candidates));
        }
        Files.writeString(Path.of(System.getProperty("nomd.match.out")),
                new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(out), StandardCharsets.UTF_8);
        System.out.printf("%d names in %d ms%n", out.size(), System.currentTimeMillis() - start);
        String foodsFile = System.getProperty("nomd.match.import");
        if (foodsFile != null && !foodsFile.isBlank()) {
            login();
            start = System.currentTimeMillis();
            DataTransferService.Result result = transferService.importData(Files.readString(Path.of(foodsFile), StandardCharsets.UTF_8));
            System.out.printf("data file: %d created, %d updated foods, %d days, %d entries, %d biometrics, %d exercises, "
                            + "%d warnings in %d s%n", result.created(), result.updated(), result.days(), result.entries(),
                    result.biometrics(), result.exercises(), result.warnings().size(), (System.currentTimeMillis() - start) / 1000);
            result.warnings().forEach(warning -> System.out.println("  " + warning));
            String totalsFile = System.getProperty("nomd.match.totals");
            if (totalsFile != null && !totalsFile.isBlank()) {
                TreeSet<LocalDate> days = new TreeSet<>();
                for (DiaryEntry entry : diaryService.findDays(LocalDate.of(1900, 1, 1), LocalDate.of(2999, 12, 31))) {
                    days.add(entry.getDay());
                }
                Map<String, Map<String, Double>> totals = new TreeMap<>();
                for (LocalDate day : days) {
                    Map<String, Double> values = new TreeMap<>();
                    diaryService.totals(day, day).forEach((nutrient, value) -> values.put(nutrient.getCode(), value));
                    totals.put(day.toString(), values);
                }
                Files.writeString(Path.of(totalsFile), new GsonBuilder().create().toJson(totals), StandardCharsets.UTF_8);
                System.out.printf("totals of %d days%n", totals.size());
            }
        }
    }
}
