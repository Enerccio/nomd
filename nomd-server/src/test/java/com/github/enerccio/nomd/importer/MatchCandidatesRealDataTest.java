package com.github.enerccio.nomd.importer;

import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * How good the full-text candidates are for the food names of a real Cronometer diary: imports real food database
 * downloads into the test database, then prints the best candidates for the most frequent names of the diary's
 * {@code servings.csv}. Runs only when given both ({@code -Dnomd.match.diary=<servings.csv>
 * -Dnomd.match.databases=USDA_SR_LEGACY=<file>,FINELI=<file>} and optionally {@code -Dnomd.match.top=50}); the files
 * and the output are never part of the repository.
 */
@EnabledIfSystemProperty(named = "nomd.match.diary", matches = ".+")
class MatchCandidatesRealDataTest extends NomdTestBase {

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private FoodService foodService;

    @Test
    void printsTheCandidates() throws Exception {
        loginAdmin();
        for (String database : System.getProperty("nomd.match.databases", "").split(",")) {
            if (database.isBlank()) {
                continue;
            }
            String[] parts = database.split("=", 2);
            FoodDatabaseImportService.Result result = importService.importFile(FoodDatabase.valueOf(parts[0].trim()),
                    Path.of(parts[1].trim()), null);
            System.out.printf("%s: %d foods%n", parts[0], result.foods());
        }
        int top = Integer.parseInt(System.getProperty("nomd.match.top", "50"));
        Map<String, Integer> names = new LinkedHashMap<>();
        List<List<String>> rows = csv(Files.readString(Path.of(System.getProperty("nomd.match.diary")), StandardCharsets.UTF_8));
        int name = rows.getFirst().indexOf("Food Name");
        int category = rows.getFirst().indexOf("Category");
        for (List<String> row : rows.subList(1, rows.size())) {
            if (row.size() > Math.max(name, category) && !row.get(category).isBlank()) {
                names.merge(row.get(name), 1, Integer::sum);
            }
        }
        List<Map.Entry<String, Integer>> frequent = names.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(top).toList();
        long start = System.currentTimeMillis();
        for (Map.Entry<String, Integer> food : frequent) {
            List<Food> candidates = foodService.findSharedCandidates(food.getKey(), 5);
            System.out.printf("%4d  %s%n%s%n", food.getValue(), food.getKey(), candidates.stream()
                    .map(f -> "        " + f.getSource() + ": " + f.getName()).collect(Collectors.joining("\n")));
        }
        System.out.printf("%d names in %d ms%n", frequent.size(), System.currentTimeMillis() - start);
    }

    /** Rows of a CSV text (RFC 4180: quoted fields with doubled quotes and line breaks). */
    private static List<List<String>> csv(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == '\n') {
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else if (c != '\r') {
                field.append(c);
            }
        }
        if (!field.isEmpty() || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }
}
