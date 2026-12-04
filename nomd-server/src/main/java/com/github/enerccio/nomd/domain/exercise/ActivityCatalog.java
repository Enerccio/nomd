package com.github.enerccio.nomd.domain.exercise;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The activities exercise is logged with, for every user of the server: the Compendium of Physical Activities, imported
 * by an administrator (Admin → Food databases) from its PDF into {@code <application folder>/reference/activities.json}
 * and read from there. An activity is offered by its family ("Bicycling, stationary" is "Bicycling" of the heading
 * Bicycling), whose variants are the efforts.
 */
public class ActivityCatalog {

    /** Where the activities come from, for the exercise logged with them. */
    public static final String SOURCE = "compendium-2024";

    /** An activity family: its name, heading and variants (efforts), the lowest MET first. */
    public record Family(String name, String heading, List<Activity> variants) {

        /** The variant offered first: the one called general, else moderate, else the middle one. */
        public Activity usual() {
            for (Activity activity : variants) {
                if (activity.variant().equalsIgnoreCase("general")) {
                    return activity;
                }
            }
            for (String word : List.of("general", "moderate")) {
                for (Activity activity : variants) {
                    if (activity.variant().toLowerCase(Locale.ROOT).contains(word)) {
                        return activity;
                    }
                }
            }
            return variants.get(variants.size() / 2);
        }
    }

    @Autowired
    private Configuration configuration;

    @Autowired
    private AdminGuard adminGuard;

    private Path file;
    private List<Activity> activities;
    private List<Family> families;

    /** For tests: the file of the activities, instead of the application folder's. */
    public synchronized void setFile(Path file) {
        this.file = file;
        this.activities = null;
        this.families = null;
    }

    private synchronized Path file() {
        if (file == null) {
            file = configuration.getFolder().toPath().resolve("reference").resolve("activities.json");
        }
        return file;
    }

    /** The activities, in the Compendium's order; none before the first import. */
    public synchronized List<Activity> all() throws IOException {
        if (activities == null) {
            Path path = file();
            activities = Files.exists(path)
                    ? List.copyOf(new Gson().<List<Activity>>fromJson(Files.readString(path, StandardCharsets.UTF_8),
                    new TypeToken<List<Activity>>() { }.getType()))
                    : List.of();
        }
        return activities;
    }

    /** The activity of the code, {@code null} when there is none. */
    public Activity find(String code) throws IOException {
        if (code == null) {
            return null;
        }
        for (Activity activity : all()) {
            if (activity.code().equals(code)) {
                return activity;
            }
        }
        return null;
    }

    /** The families, by name. */
    public synchronized List<Family> families() throws IOException {
        if (families == null) {
            Map<String, List<Activity>> byFamily = new LinkedHashMap<>();
            for (Activity activity : all()) {
                byFamily.computeIfAbsent(activity.heading() + "\u0000" + activity.family(), k -> new ArrayList<>())
                        .add(activity);
            }
            List<Family> list = new ArrayList<>();
            byFamily.forEach((key, variants) -> {
                List<Activity> sorted = new ArrayList<>(variants);
                sorted.sort(Comparator.comparingDouble(Activity::met));
                list.add(new Family(variants.getFirst().family(), variants.getFirst().heading(), List.copyOf(sorted)));
            });
            Collator collator = Collator.getInstance(Locale.ENGLISH);
            list.sort(Comparator.comparing(Family::name, collator).thenComparing(Family::heading, collator));
            families = List.copyOf(list);
        }
        return families;
    }

    /** The family of the activity. */
    public Family familyOf(Activity activity) throws IOException {
        for (Family family : families()) {
            if (family.variants().contains(activity)) {
                return family;
            }
        }
        return null;
    }

    /**
     * Whether the family matches what is typed: every word of it is in the family's name, its heading or one of its
     * variants (without accents, any case).
     */
    public static boolean matches(Family family, String typed) {
        if (typed == null || typed.isBlank()) {
            return true;
        }
        StringBuilder text = new StringBuilder(family.name()).append(' ').append(family.heading());
        for (Activity variant : family.variants()) {
            text.append(' ').append(variant.description());
        }
        String haystack = plain(text.toString());
        for (String word : plain(typed).split("\\s+")) {
            if (!word.isEmpty() && !haystack.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    /**
     * Imports the Compendium's PDF, replacing the activities there were; administrators only.
     *
     * @return the number of activities
     * @throws IllegalArgumentException when the file is not the Compendium
     * @throws SecurityException        when the user is not an administrator
     */
    public int importCompendium(Path pdf) throws Exception {
        if (!adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators import the activities");
        }
        List<Activity> read = CompendiumReader.read(pdf);
        if (read.size() < 100) {
            throw new IllegalArgumentException("only " + read.size() + " activities: not the Compendium");
        }
        store(read);
        return read.size();
    }

    /** Writes the activities (the file is replaced at once) and reads them from now on. */
    public synchronized void store(List<Activity> list) throws IOException {
        Path path = file();
        Files.createDirectories(path.getParent());
        Path temporary = path.resolveSibling(path.getFileName() + ".part");
        Files.writeString(temporary, new Gson().toJson(list), StandardCharsets.UTF_8);
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        activities = List.copyOf(list);
        families = null;
    }
}
