package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.importer.FoodDatabaseReader;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.bls.BlsReader;
import com.github.enerccio.nomd.domain.importer.nutridatabaze.NutriDatabazeReader;
import com.github.enerccio.nomd.domain.importer.usda.UsdaReader;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class FoodDatabaseImportServiceImpl implements FoodDatabaseImportService {

    private static final Logger log = LoggerFactory.getLogger(FoodDatabaseImportServiceImpl.class);

    private static final int MAX_WARNINGS = 200;
    private static final int MAX_UNMAPPED = 60;
    private static final int PROGRESS_EVERY = 100;

    @Autowired
    private FoodService foodService;

    @Autowired
    private AdminGuard adminGuard;

    private final AtomicBoolean running = new AtomicBoolean();

    @Override
    public boolean isRunning() {
        return running.get();
    }

    /**
     * Not one transaction: each food is written in its own (through {@link FoodService}), as the Cronometer import
     * does, so the persistence context stays small over thousands of foods. An import that stops half way is simply
     * run again (it updates what it imported). The readers read the files as streams.
     */
    @Override
    @NoTx
    public Result importFile(FoodDatabase database, Path file, IntConsumer progress) throws Exception {
        if (!adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators import food databases");
        }
        FoodDatabase.Format format = formatOf(file);
        if (format != database.getFormat()) {
            throw new WrongFileException(database, format == null ? null : format.getLabel());
        }
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("A food database import is already running");
        }
        try {
            Run run = new Run(database, progress);
            readerFor(format).read(file, run);
            if (run.read == 0) {
                throw new IllegalArgumentException("no foods in the file");
            }
            return run.result();
        } finally {
            running.set(false);
        }
    }

    private static FoodDatabaseReader readerFor(FoodDatabase.Format format) {
        return switch (format) {
            case USDA_JSON -> new UsdaReader();
            case BLS_XLSX -> new BlsReader();
            case NUTRIDATABAZE_CSV -> new NutriDatabazeReader();
        };
    }

    /**
     * What the file is, from its start: a CSV whose header starts with {@code OrigFdCd} is NutriDatabáze's; a ZIP with
     * {@code xl/workbook.xml} is an XLSX workbook (BLS); a ZIP with a JSON file, or JSON itself, is USDA's;
     * {@code null} for anything else. Which of the USDA databases a JSON is shows only in its foods.
     */
    static FoodDatabase.Format formatOf(Path file) throws IOException {
        byte[] magic;
        try (InputStream in = Files.newInputStream(file)) {
            magic = in.readNBytes(16);
        }
        String start = new String(magic, StandardCharsets.ISO_8859_1).replace("\u00ef\u00bb\u00bf", "");
        if (start.startsWith(NutriDatabazeReader.FIRST_COLUMN)) {
            return FoodDatabase.Format.NUTRIDATABAZE_CSV;
        }
        if (magic.length >= 2 && magic[0] == 'P' && magic[1] == 'K') {
            boolean json = false;
            try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(file))) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (entry.getName().equals("xl/workbook.xml")) {
                        return FoodDatabase.Format.BLS_XLSX;
                    }
                    json |= !entry.isDirectory() && entry.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".json");
                }
            } catch (IOException e) {
                return null;
            }
            return json ? FoodDatabase.Format.USDA_JSON : null;
        }
        String trimmed = start.strip();
        return trimmed.startsWith("{") || trimmed.startsWith("[") ? FoodDatabase.Format.USDA_JSON : null;
    }

    /** One import: counts, warnings, and the writing of each food. */
    private final class Run implements FoodDatabaseReader.Sink {
        final FoodDatabase database;
        final IntConsumer progress;
        int read;
        int foods;
        int created;
        int skipped;
        int withoutEnergy;
        final Set<String> warnings = new LinkedHashSet<>();
        final Map<String, Integer> unmapped = new HashMap<>();

        Run(FoodDatabase database, IntConsumer progress) {
            this.database = database;
            this.progress = progress;
        }

        @Override
        public void food(ImportedFood food) throws Exception {
            // the first food tells a USDA file of another database, before anything is written
            if (!database.getSource().equals(food.source())) {
                FoodDatabase other = FoodDatabase.ofSource(food.source());
                throw new WrongFileException(database, other == null ? null : other.getLabel());
            }
            read++;
            write(this, food);
            if (read % PROGRESS_EVERY == 0) {
                if (progress != null) {
                    progress.accept(read);
                }
                if (read % 1000 == 0) {
                    log.info("Food database import: {} foods read", read);
                }
            }
        }

        @Override
        public void unmapped(String nutrient) {
            unmapped.merge(nutrient, 1, Integer::sum);
        }

        @Override
        public void warn(String text) {
            if (warnings.size() < MAX_WARNINGS) {
                warnings.add(text);
            }
        }

        @Override
        public void skipped() {
            skipped++;
        }

        Result result() {
            List<String> all = new ArrayList<>();
            if (withoutEnergy > 0) {
                all.add(withoutEnergy + " foods have no energy value");
            }
            unmapped.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey()))
                    .limit(MAX_UNMAPPED)
                    .forEach(e -> all.add("Not in nomd's catalog: " + e.getKey() + " (" + e.getValue() + " foods)"));
            if (unmapped.size() > MAX_UNMAPPED) {
                all.add((unmapped.size() - MAX_UNMAPPED) + " more nutrients not in nomd's catalog");
            }
            all.addAll(warnings);
            return new Result(foods, created, skipped, List.copyOf(all));
        }
    }

    private void write(Run run, ImportedFood item) throws Exception {
        Food food = foodService.findSharedBySource(item.source(), item.sourceId());
        if (food != null && food.isDeleted()) {
            run.skipped++;
            return;
        }
        if (food == null) {
            food = new Food();
            food.setSource(item.source());
            food.setSourceId(item.sourceId());
            run.created++;
        }
        food.setName(item.name());
        food.setKind(FoodKind.FOOD);
        food.setCategory(item.category());
        food.setSourceUrl(item.sourceUrl());
        food.setAliases(item.aliases());
        food.setProvenance(Provenance.DATABASE);
        food.setPortions(item.portions());
        food = foodService.saveShared(food);
        if (!item.values().containsKey(Nutrient.ENERGY)) {
            run.withoutEnergy++;
        }
        // null: the values' source is the food's own
        foodService.setNutrients(food, item.values(), null);
        run.foods++;
    }
}
