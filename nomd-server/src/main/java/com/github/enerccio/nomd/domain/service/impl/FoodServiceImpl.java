package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.NutrientParts;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodNutrient;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.repository.FoodNutrientRepository;
import com.github.enerccio.nomd.domain.repository.FoodRepository;
import com.github.enerccio.nomd.domain.repository.FoodTextQuery;
import com.github.enerccio.nomd.domain.repository.TypoCorrection;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.repository.RecipeIngredientRepository;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class FoodServiceImpl extends ExtendableServiceImpl<Food, FoodRepository> implements FoodService {

    /** The source of a recipe's derived values. */
    static final String RECIPE_VALUE_SOURCE = "recipe";

    @Autowired
    private AdminGuard adminGuard;

    @Autowired
    private DiaryEntryRepository diaryEntryRepository;

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private ReferenceStore referenceStore;

    private FoodNutrientRepository nutrientRepository;

    private RecipeIngredientRepository ingredientRepository;

    public void setNutrientRepository(FoodNutrientRepository nutrientRepository) {
        this.nutrientRepository = nutrientRepository;
    }

    public void setIngredientRepository(RecipeIngredientRepository ingredientRepository) {
        this.ingredientRepository = ingredientRepository;
    }

    @Override
    @CommonTxReadOnly
    public List<Food> search(String text, int limit) throws Exception {
        String query = FoodTextQuery.of(text, FoodTextQuery.Mode.ALL);
        // the stored foods are read in a window of their own, so the latest used is found among all of them
        int window = limit <= 0 ? limit : Math.max(limit, STORED_WINDOW);
        // a database's food the user has their own version of is that version
        if (query == null) {
            // blank, or only punctuation: the stored foods, or what contains it
            return withVersions(merge(limit, byUse(text, getRepository().findVisible(currentUser, text, window))));
        }
        // a barcode typed in: the foods with it first
        List<Food> barcoded = isBarcode(text) ? findByBarcode(text) : List.of();
        // the user's own and the stored shared foods (the used ones of the databases) first, then the databases'
        List<Food> found = merge(limit, barcoded, nameFirst(text, byUse(text, getRepository().findRanked(currentUser,
                query, false, window)), reference(referenceStore.search(query, limit))));
        if (found.isEmpty()) {
            // a word no food has: perhaps mistyped
            String corrected = correctTypos(text);
            if (corrected != null) {
                String fixed = FoodTextQuery.of(corrected, FoodTextQuery.Mode.ALL);
                found = merge(limit, nameFirst(corrected, byUse(corrected, getRepository().findRanked(currentUser, fixed,
                        false, window)), reference(referenceStore.search(fixed, limit))));
            }
            if (found.isEmpty()) {
                found = fallback(corrected == null ? text : corrected, limit, false);
            }
        }
        return withVersions(found);
    }

    @Override
    @CommonTxReadOnly
    public String correctTypos(String text) throws Exception {
        List<String> words = FoodTextQuery.words(text);
        List<String> fixed = new ArrayList<>();
        boolean changed = false;
        for (String word : words) {
            String correction = null;
            if (TypoCorrection.correctable(word)) {
                // how many foods have a word starting with it (a plural as its singular)
                int own = terms(FoodTextQuery.singular(word), 0).values().stream().mapToInt(Integer::intValue).sum();
                Map<String, Integer> candidates = new HashMap<>();
                for (String prefix : TypoCorrection.candidatePrefixes(word)) {
                    terms(prefix, 0).forEach((term, count) -> candidates.merge(term, count, Integer::sum));
                }
                // a word starting with it is what it already finds, not a correction
                String stem = FoodTextQuery.singular(word);
                candidates.keySet().removeIf(term -> term.startsWith(stem));
                String closest = TypoCorrection.correct(word, candidates);
                // a word no food has, or one as rare as a typo in a database beside a common one
                if (closest != null && (own == 0 || candidates.get(closest) >= TypoCorrection.COMMONER * own)) {
                    correction = closest;
                }
            }
            changed |= correction != null;
            fixed.add(correction == null ? word : correction);
        }
        return changed ? String.join(" ", fixed) : null;
    }

    /** The words of the stored foods' and the databases' indexes starting with the prefix, how many foods have each. */
    private Map<String, Integer> terms(String prefix, int limit) throws Exception {
        Map<String, Integer> terms = new HashMap<>(getRepository().findTerms(prefix, limit));
        referenceStore.terms(prefix, limit).forEach((term, count) -> terms.merge(term, count, Integer::sum));
        return terms;
    }

    /**
     * When no food has every word of the text: the foods with every word but one, the omission that leaves the fewest
     * foods first (the most telling words kept: "emma high protein pancake" finds Emma's protein pancake mix before
     * every high-protein pancake), else those with any word, the best first.
     *
     * @param sharedOnly the food databases only
     */
    private List<Food> fallback(String text, int limit, boolean sharedOnly) throws Exception {
        List<List<Food>> lists = new ArrayList<>();
        for (String query : FoodTextQuery.withoutOneWord(text)) {
            List<Food> found = sharedOnly ? shared(query, limit)
                    : merge(limit, getRepository().findRanked(currentUser, query, false, limit),
                    reference(referenceStore.search(query, limit)));
            if (!found.isEmpty()) {
                lists.add(found);
            }
        }
        if (lists.isEmpty()) {
            String any = FoodTextQuery.of(text, FoodTextQuery.Mode.ANY);
            return sharedOnly ? shared(any, limit) : merge(limit, getRepository().findRanked(currentUser, any, false,
                    limit), reference(referenceStore.search(any, limit)));
        }
        lists.sort(Comparator.comparingInt(List::size));
        @SuppressWarnings("unchecked")
        List<Food>[] ordered = lists.toArray(new List[0]);
        return merge(limit, ordered);
    }

    /** Only digits, as many as a barcode has (EAN-8 to GTIN-14), spaces allowed. */
    private static boolean isBarcode(String text) {
        return text != null && text.replace(" ", "").matches("\\d{8,14}");
    }

    /** How many stored foods a search orders by their use before it is cut to its limit. */
    private static final int STORED_WINDOW = 200;

    /**
     * The stored foods: the user's own and the database foods they logged, the best match first (the name is the
     * text, then starts with it, then the rest), and among matches as good the latest used first: logged last (before the start of the tracking not counted), or made last
     * when it is the user's own (a recipe of a newer date in its name comes before the older ones), then the most
     * logged; then the database foods never logged, in the order found.
     */
    private List<Food> byUse(String text, List<Food> found) throws Exception {
        if (found.size() < 2) {
            return found;
        }
        List<Long> ids = new ArrayList<>();
        for (Food food : found) {
            if (food.getId() != null) {
                ids.add(food.getId());
            }
        }
        Map<Long, DiaryEntryRepository.Usage> usage = diaryEntryRepository.findUsage(currentUser, ids,
                trackingStart.start());
        String plain = plain(text);
        Map<Food, Integer> tiers = new java.util.IdentityHashMap<>();
        Map<Food, java.time.LocalDate> lastUse = new java.util.IdentityHashMap<>();
        for (Food food : found) {
            String name = plain(food.getName());
            tiers.put(food, plain.isEmpty() ? 0 : nameTier(plain, name));
            DiaryEntryRepository.Usage used = food.getId() == null ? null : usage.get(food.getId());
            java.time.LocalDate last = used == null ? null : used.lastDay();
            if (food.getOwner() != null && food.getCreation() != null) {
                java.time.LocalDate made = food.getCreation().toInstant().atZone(java.time.ZoneId.systemDefault())
                        .toLocalDate();
                last = last == null || made.isAfter(last) ? made : last;
            }
            lastUse.put(food, last);
        }
        // the user's own and the database foods they logged first; a database food never logged after them
        List<Food> ordered = new ArrayList<>();
        List<Food> unused = new ArrayList<>();
        for (Food food : found) {
            (food.getOwner() != null || food.getId() != null && usage.containsKey(food.getId()) ? ordered : unused)
                    .add(food);
        }
        ordered.sort(java.util.Comparator.<Food>comparingInt(tiers::get)
                .thenComparing(lastUse::get, java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder()))
                .thenComparing(food -> {
                    DiaryEntryRepository.Usage used = food.getId() == null ? null : usage.get(food.getId());
                    return used == null ? 0L : used.count();
                }, java.util.Comparator.reverseOrder()));
        ordered.addAll(unused);
        return ordered;
    }

    /** How many database foods named by the text come before the stored foods whose name only contains it. */
    static final int NAMED_FIRST = 5;

    /**
     * The stored foods (in their order) and the databases' foods (in theirs), the foods the text names first (the name
     * is the text, or the text is what the name is about: Egg, whole, raw): the stored ones, then the first
     * {@value #NAMED_FIRST} such database foods, the name that is the text first; then the rest ("egg" finds Egg, whole,
     * raw before the Egg spread and the recipes with an egg somewhere in their name).
     */
    @SuppressWarnings("unchecked")
    static List<Food> nameFirst(String text, List<Food> stored, List<Food> shared) {
        String plain = plain(text);
        if (plain.isEmpty()) {
            return merge(0, stored, shared);
        }
        List<Food> named = new ArrayList<>();
        List<Food> rest = new ArrayList<>();
        for (Food food : stored) {
            (nameTier(plain, plain(food.getName())) < 2 ? named : rest).add(food);
        }
        List<Food> sharedNamed = new ArrayList<>();
        for (Food food : shared) {
            if (sharedNamed.size() < NAMED_FIRST && nameTier(plain, plain(food.getName())) < 2) {
                sharedNamed.add(food);
            }
        }
        sharedNamed.sort(Comparator.comparingInt(food -> nameTier(plain, plain(food.getName()))));
        return merge(0, named, sharedNamed, rest, shared);
    }

    /**
     * 0: the name is the text (or its plural, "eggs" for "egg", or singular); 1: the name is about it, the text as its
     * first words followed by no other word ("Egg, whole, raw", "Eggs (10 pcs)", "Chili 2026-11-03"); 2: the text
     * starts the name but a word follows, so it says what kind ("Egg spread"); 3: else ("Eggplant", "Omelette with
     * egg"). Both {@link #plain}.
     */
    static int nameTier(String plain, String name) {
        List<String> forms = new ArrayList<>(List.of(plain));
        int space = plain.lastIndexOf(' ');
        String last = plain.substring(space + 1);
        String singular = FoodTextQuery.singular(last);
        if (!singular.equals(last)) {
            // "eggs" → egg, "tomatoes" → tomato, "berries" → berry
            String stem = plain.substring(0, space + 1) + singular;
            forms.add(last.endsWith("ies") ? stem + "y" : last.endsWith("oes") ? stem : plain.substring(0, plain.length() - 1));
        }
        int tier = 3;
        for (String form : forms) {
            for (String suffix : new String[] {"", "s", "es"}) {
                String word = form + suffix;
                if (name.equals(word)) {
                    return 0;
                }
                if (name.startsWith(word) && !Character.isLetterOrDigit(name.charAt(word.length()))) {
                    String after = name.substring(word.length()).stripLeading();
                    tier = Math.min(tier, !after.isEmpty() && Character.isLetter(after.charAt(0)) ? 2 : 1);
                }
            }
        }
        return tier;
    }

    /** Lower case without diacritics and with single spaces, for comparing a name with the typed text. */
    private static String plain(String text) {
        if (text == null) {
            return "";
        }
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(java.util.Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    @Override
    @CommonTxReadOnly
    public List<Food> findSharedCandidates(String name, int limit) throws Exception {
        return shared(FoodTextQuery.of(name, FoodTextQuery.Mode.ANY), limit);
    }

    @Override
    @CommonTxReadOnly
    public List<Food> findOwnCandidates(String name, int limit) throws Exception {
        String query = FoodTextQuery.of(name, FoodTextQuery.Mode.ANY);
        if (query == null) {
            return List.of();
        }
        return getRepository().findRanked(currentUser, query, false, limit).stream().filter(f -> !f.isShared())
                .toList();
    }

    @Override
    @CommonTxReadOnly
    public List<Food> searchShared(String text, int limit) throws Exception {
        return searchSharedCorrected(text, limit).foods();
    }

    @Override
    @CommonTxReadOnly
    public SharedSearch searchSharedCorrected(String text, int limit) throws Exception {
        List<Food> barcoded = isBarcode(text) ? findByBarcode(text).stream().filter(Food::isShared).toList()
                : List.of();
        List<Food> found = merge(limit, barcoded, shared(FoodTextQuery.of(text, FoodTextQuery.Mode.ALL), limit));
        if (!found.isEmpty()) {
            return new SharedSearch(found, null);
        }
        // a word no food has: perhaps mistyped
        String corrected = correctTypos(text);
        if (corrected != null) {
            found = shared(FoodTextQuery.of(corrected, FoodTextQuery.Mode.ALL), limit);
        }
        if (found.isEmpty()) {
            found = fallback(corrected == null ? text : corrected, limit, true);
        }
        // the correction is told only when it found something (an index word of a food the user does not see is not)
        return new SharedSearch(found, found.isEmpty() ? null : corrected);
    }

    /** The databases' matches, then the stored shared foods not among them (shared foods made here). */
    private List<Food> shared(String query, int limit) throws Exception {
        if (query == null) {
            return List.of();
        }
        return merge(limit, reference(referenceStore.search(query, limit)),
                getRepository().findRanked(currentUser, query, true, limit));
    }

    /**
     * The lists' foods in order, a database's food once (its cached copy and its transient food are the same), at most
     * {@code limit} ({@code <= 0}: all).
     */
    @SafeVarargs
    private static List<Food> merge(int limit, List<Food>... lists) {
        List<Food> foods = new ArrayList<>();
        Set<Object> seen = new HashSet<>();
        for (List<Food> list : lists) {
            for (Food food : list) {
                if (limit > 0 && foods.size() >= limit) {
                    return foods;
                }
                Object key = food.isShared() && food.getSourceId() != null ? food.getSource() + ":" + food.getSourceId() : food;
                if (seen.add(key)) {
                    foods.add(food);
                }
            }
        }
        return foods;
    }

    @Override
    @CommonTxReadOnly
    public List<Food> findByBarcode(String barcode) throws Exception {
        List<Food> foods = new ArrayList<>(getRepository().findByBarcode(currentUser, barcode));
        String code = Food.normalizeBarcode(barcode);
        if (code != null) {
            Set<String> seen = new HashSet<>();
            for (Food food : foods) {
                if (food.isShared()) {
                    seen.add(food.getSource() + ":" + food.getSourceId());
                }
            }
            for (Food food : reference(referenceStore.findByBarcode(code))) {
                if (seen.add(food.getSource() + ":" + food.getSourceId())) {
                    foods.add(food);
                }
            }
        }
        return withVersions(foods);
    }

    @Override
    @CommonTx
    public Food findBySource(String source, String sourceId) throws Exception {
        Food food = getRepository().findBySource(currentUser, source, sourceId);
        if (food != null) {
            return food;
        }
        ImportedFood item = referenceStore.find(source, sourceId);
        return item == null ? null : cache(transientFood(item));
    }

    @Override
    @CommonTx
    public Food cache(Food food) throws Exception {
        if (food == null || food.getId() != null) {
            return food;
        }
        Food cached = getRepository().findShared(food.getSource(), food.getSourceId());
        if (cached != null && !cached.isDeleted()) {
            return cached;
        }
        ImportedFood item = referenceStore.find(food.getSource(), food.getSourceId());
        if (item == null) {
            throw new IllegalArgumentException("Not a food of a reference database: " + food.getSource() + ":" + food.getSourceId());
        }
        if (cached == null) {
            cached = new Food();
        }
        // a user's use stores the database's food as it is: not a change of shared data, so no administrator check
        return storeCached(cached, item);
    }

    @Override
    @CommonTx
    public Food updateCached(Food cached, ImportedFood item) throws Exception {
        if (sessionUserId() != null && !adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators change shared foods");
        }
        Food current = find(cached);
        if (current == null || !current.isShared()) {
            throw new IllegalArgumentException("Not a cached food");
        }
        return storeCached(current, item);
    }

    @Override
    @CommonTx
    public Food storeFound(ImportedFood item) throws Exception {
        Food stored = getRepository().findShared(item.source(), item.sourceId());
        if (stored != null && !stored.isDeleted()) {
            return stored;
        }
        return storeCached(stored == null ? new Food() : stored, item);
    }

    private Food storeCached(Food food, ImportedFood item) throws Exception {
        apply(food, item);
        food.setOwner(null);
        food.setDeleted(false);
        Food saved = getRepository().save(food);
        // null: the values' source is the food's own
        writeNutrients(saved, item.values(), null);
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<Food> findCached(String source) throws Exception {
        return getRepository().findAllShared(source);
    }

    @Override
    @CommonTx
    public int refreshTranslatedNames(String source) throws Exception {
        if (sessionUserId() != null && !adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators change shared foods");
        }
        int changed = 0;
        for (Food cached : getRepository().findAllShared(source)) {
            ImportedFood item = referenceStore.find(source, cached.getSourceId());
            if (item == null || item.names().equals(cached.getTranslatedNames())) {
                continue;
            }
            cached.setTranslatedNames(item.names());
            getRepository().save(cached);
            changed++;
        }
        return changed;
    }

    @Override
    @CommonTxReadOnly
    public Food findSharedBySource(String source, String sourceId) throws Exception {
        return getRepository().findShared(source, sourceId);
    }

    @Override
    public Map<String, Long> countSharedBySource() throws Exception {
        return referenceStore.counts();
    }

    /** The foods of a reference database's matches: the cached copy where there is one, else a transient food. */
    private List<Food> reference(List<ImportedFood> items) throws Exception {
        List<Food> foods = new ArrayList<>();
        for (ImportedFood item : items) {
            Food cached = getRepository().findShared(item.source(), item.sourceId());
            foods.add(cached != null && !cached.isDeleted() ? cached : transientFood(item));
        }
        return foods;
    }

    /** A reference database's food not stored: no id, no owner. */
    static Food transientFood(ImportedFood item) {
        Food food = new Food();
        apply(food, item);
        return food;
    }

    private static void apply(Food food, ImportedFood item) {
        food.setSource(item.source());
        food.setSourceId(item.sourceId());
        food.setName(item.name());
        food.setKind(FoodKind.FOOD);
        food.setBrand(item.brand());
        food.setBarcodes(item.barcodes());
        food.setCategory(item.category());
        food.setSourceUrl(item.sourceUrl());
        food.setAliases(item.aliases());
        food.setProvenance(Provenance.DATABASE);
        food.setPortions(item.portions());
        food.setTranslatedNames(item.names());
        food.setSourcePhotos(item.photo(), item.labelPhoto());
    }

    @Override
    @CommonTxReadOnly
    public Food findVisible(String uuid) throws Exception {
        Long id = uuid == null ? null : find(uuid);
        return id == null ? null : findVisible((long) id);
    }

    @Override
    @CommonTxReadOnly
    public Food findReference(String source, String sourceId) throws Exception {
        Food food = getRepository().findBySource(currentUser, source, sourceId);
        if (food != null) {
            return food;
        }
        ImportedFood item = referenceStore.find(source, sourceId);
        return item == null ? null : transientFood(item);
    }

    @Override
    @CommonTxReadOnly
    public Food findVisible(long id) throws Exception {
        Food food = find(id);
        if (food == null || food.isDeleted()) {
            return null;
        }
        return food.isShared() || food.getOwner().getId().equals(currentUser.getId()) ? food : null;
    }

    @Override
    @CommonTx
    public Food save(Food food) throws Exception {
        checkSharedWrite(food);
        if (food.getSource() == null || (food.isRecipe() && FoodSources.CUSTOM.equals(food.getSource()))) {
            food.setSource(food.isRecipe() ? FoodSources.RECIPE : FoodSources.CUSTOM);
        }
        return super.save(food);
    }

    @Override
    @CommonTx
    public Food setPhoto(Food food, String photoName, byte[] photo) throws Exception {
        if (food.isShared()) {
            throw new IllegalArgumentException("Only the user's own foods have photos");
        }
        Resource image = photo == null ? null : resourceService.uploadImage(photoName == null ? "photo.jpg" : photoName,
                photo);
        // the main photo replaced or taken away; the others stay (without a main one, the next is)
        List<String> photos = food.getPhotos();
        if (!photos.isEmpty() && food.getPhoto() != null) {
            photos.removeFirst();
        }
        if (image != null) {
            photos.addFirst(image.getUuid());
        }
        food.setPhotos(photos);
        Food saved = save(food);
        if (image != null) {
            resourceService.link(image, Food.class, saved.getId());
        }
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public Resource photo(Food food) throws Exception {
        return food == null || food.getPhoto() == null ? null : resourceService.findImage(food.getPhoto());
    }

    @Override
    @CommonTx
    public Food addPhoto(Food food, String photoName, byte[] photo) throws Exception {
        if (food.isShared()) {
            throw new IllegalArgumentException("Only the user's own foods have photos");
        }
        if (photo == null) {
            return food;
        }
        Resource image = resourceService.uploadImage(photoName == null ? "photo.jpg" : photoName, photo);
        List<String> photos = food.getPhotos();
        photos.add(image.getUuid());
        food.setPhotos(photos);
        Food saved = save(food);
        resourceService.link(image, Food.class, saved.getId());
        return saved;
    }

    @Override
    @CommonTx
    public Food removePhoto(Food food, String photo) throws Exception {
        List<String> photos = food.getPhotos();
        if (food.isShared() || !photos.remove(photo)) {
            return food;
        }
        food.setPhotos(photos);
        Food saved = save(food);
        Resource image = resourceService.findImage(photo);
        if (image != null) {
            resourceService.unlink(image);
        }
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<Resource> photos(Food food) throws Exception {
        List<Resource> photos = new ArrayList<>();
        for (String uuid : food == null ? List.<String>of() : food.getPhotos()) {
            Resource image = resourceService.findImage(uuid);
            if (image != null) {
                photos.add(image);
            }
        }
        return photos;
    }

    @Override
    @CommonTxReadOnly
    public Resource photo(Food food, String photo) throws Exception {
        return food == null || photo == null || !food.getPhotos().contains(photo) ? null
                : resourceService.findImage(photo);
    }

    @Override
    @CommonTx
    public Food delete(Food food, boolean hard) throws Exception {
        checkSharedWrite(food);
        if (!hard) {
            // the ingredients go to the trash with their recipe; the values stay, old diary entries still count them
            for (RecipeIngredient ingredient : ingredientRepository.findByRecipe(food)) {
                ingredientRepository.delete(ingredient, false);
            }
        }
        return super.delete(food, hard);
    }

    @Override
    @CommonTx
    public Food saveShared(Food food) throws Exception {
        if (sessionUserId() != null && !adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators change shared foods");
        }
        food.setOwner(null);
        if (food.getSource() == null) {
            food.setSource(FoodSources.CUSTOM);
        }
        return getRepository().save(food);
    }

    @Override
    @CommonTxReadOnly
    public String getValueSource(Food food) throws Exception {
        String source = null;
        for (FoodNutrient row : nutrientRepository.findByFood(food)) {
            if (row.getValueSource() == null || (source != null && !source.equals(row.getValueSource()))) {
                return null;
            }
            source = row.getValueSource();
        }
        return source;
    }

    @Override
    @CommonTxReadOnly
    public List<Food> searchOwn(OwnSearch search) throws Exception {
        if (search.from() != null && search.to() != null && search.to().isBefore(search.from())) {
            throw new IllegalArgumentException("The last day is before the first");
        }
        List<String> words = words(search.text());
        String category = search.category() == null || search.category().isBlank() ? null
                : search.category().strip().toLowerCase(java.util.Locale.ROOT);
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        List<Food> found = new ArrayList<>();
        for (Food food : findAllForUser()) {
            if (food.isDeleted() || search.kinds() != null && !search.kinds().isEmpty()
                    && !search.kinds().contains(food.getKind())) {
                continue;
            }
            if (category != null && (food.getCategory() == null
                    || !food.getCategory().strip().toLowerCase(java.util.Locale.ROOT).equals(category))) {
                continue;
            }
            if (search.hasNote() && (food.getNotes() == null || food.getNotes().isBlank())) {
                continue;
            }
            java.time.LocalDate created = food.getCreation() == null ? null
                    : food.getCreation().toInstant().atZone(zone).toLocalDate();
            if ((search.from() != null || search.to() != null) && created == null
                    || search.from() != null && created.isBefore(search.from())
                    || search.to() != null && created.isAfter(search.to())) {
                continue;
            }
            if (!words.isEmpty()) {
                String text = plain(String.join(" ", food.getName() == null ? "" : food.getName(),
                        String.join(" ", food.getTranslatedNames().values()),
                        food.getBrand() == null ? "" : food.getBrand(),
                        food.getCategory() == null ? "" : food.getCategory(),
                        food.getAliases() == null ? "" : String.join(" ", food.getAliases()),
                        food.getNotes() == null ? "" : food.getNotes()));
                if (!words.stream().allMatch(text::contains)) {
                    continue;
                }
            }
            if (search.nutrient() != null && (search.min() != null || search.max() != null)) {
                Double value = getNutrients(food).get(search.nutrient());
                if (value == null || search.min() != null && value < search.min()
                        || search.max() != null && value > search.max()) {
                    continue;
                }
            }
            found.add(food);
        }
        // the limit counts from the start, in the direction searched
        Comparator<Food> oldestFirst = Comparator.comparing(Food::getCreation,
                Comparator.nullsFirst(Comparator.naturalOrder()));
        found.sort(search.forward() ? oldestFirst : oldestFirst.reversed());
        if (search.limit() > 0 && found.size() > search.limit()) {
            found = new ArrayList<>(found.subList(0, search.limit()));
        }
        if (search.byName()) {
            found.sort(Comparator.comparing((Food food) -> food.getName() == null ? ""
                    : plain(food.getName())).thenComparing(oldestFirst.reversed()));
        } else {
            found.sort(oldestFirst.reversed());
        }
        return found;
    }

    /** The words of a search, plain (no case, no diacritics). */
    private static List<String> words(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(plain(text).split("\\s+")).filter(word -> !word.isEmpty()).toList();
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, Double> getNutrients(Food food) throws Exception {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        if (food != null && food.getId() == null && food.getSourceId() != null) {
            // a transient food of a reference database
            ImportedFood item = referenceStore.find(food.getSource(), food.getSourceId());
            if (item != null) {
                values.putAll(item.values());
            }
            return values;
        }
        if (food != null && food.getId() == null) {
            // not saved yet: it has none
            return values;
        }
        nutrientRepository.findAmounts(food).forEach((code, amount) -> {
            Nutrient nutrient = Nutrient.ofCode(code);
            if (nutrient != null) {
                values.put(nutrient, amount);
            }
        });
        return values;
    }

    @Override
    @CommonTxReadOnly
    public Map<String, Double> getOwnValues(Food food) throws Exception {
        Map<String, Double> values = new java.util.LinkedHashMap<>();
        if (food == null || food.getId() == null) {
            return values;
        }
        nutrientRepository.findAmounts(food).forEach((code, amount) -> {
            if (OwnNutrient.isOwnCode(code)) {
                values.put(code, amount);
            }
        });
        return values;
    }

    @Override
    @CommonTxReadOnly
    public Map<String, Double> getAllValues(Food food) throws Exception {
        Map<String, Double> values = new java.util.LinkedHashMap<>();
        getNutrients(food).forEach((nutrient, amount) -> values.put(nutrient.getCode(), amount));
        values.putAll(getOwnValues(food));
        return values;
    }

    @Override
    @CommonTx
    public void setOwnValues(Food food, Map<String, Double> values) throws Exception {
        Food current = find(food);
        if (current == null || current.isShared()) {
            throw new IllegalArgumentException("Own nutrients are on the user's own foods only");
        }
        checkOwner(current);
        writeOwnValues(current, values);
        followValues(current);
    }

    /**
     * A supplement's values changed: its diary entries count them from now on, the days already logged too (as a food's
     * do). Its entries keep the values they were logged with only so that a change of a stack leaves the logged days
     * alone; a change of the supplement's own values is a correction, so they let go of them.
     */
    private void followValues(Food food) throws Exception {
        if (food.getKind() != FoodKind.SUPPLEMENT || food.getId() == null) {
            return;
        }
        List<DiaryEntry> entries = food.isShared() ? diaryEntryRepository.findAllByFood(food)
                : diaryEntryRepository.findByFood(currentUser, food);
        for (DiaryEntry entry : entries) {
            if (entry.getKeptValues() != null) {
                entry.setKeptValues(null, null);
                diaryEntryRepository.save(entry);
            }
        }
    }

    private void writeOwnValues(Food current, Map<String, Double> values) throws Exception {
        Map<String, FoodNutrient> existing = new java.util.HashMap<>();
        for (FoodNutrient row : nutrientRepository.findByFood(current)) {
            if (values.containsKey(row.getNutrientCode())) {
                if (existing.containsKey(row.getNutrientCode())) {
                    nutrientRepository.delete(row, true);
                } else {
                    existing.put(row.getNutrientCode(), row);
                }
            }
        }
        for (Map.Entry<String, Double> value : values.entrySet()) {
            if (!OwnNutrient.isOwnCode(value.getKey())) {
                throw new IllegalArgumentException("Not an own nutrient: " + value.getKey());
            }
            FoodNutrient row = existing.get(value.getKey());
            if (value.getValue() == null) {
                if (row != null) {
                    nutrientRepository.delete(row, true);
                }
                continue;
            }
            if (row == null) {
                row = new FoodNutrient();
                row.setFood(current);
                row.setOwner(current.getOwner());
                row.setNutrientCode(value.getKey());
            }
            row.setAmount(value.getValue());
            nutrientRepository.save(row);
        }
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, Double> getEntryNutrients(DiaryEntry entry) throws Exception {
        // what an entry counts: a total its food lacks comes from its parts
        Map<Nutrient, Double> kept = entry.getKeptValues();
        return NutrientParts.withTotals(kept != null ? kept : getNutrients(entry.getFood()));
    }

    @Override
    @CommonTxReadOnly
    public Food versionOf(Food food) throws Exception {
        if (food == null || !food.isShared()) {
            return null;
        }
        Map<String, Food> versions = versions();
        if (versions.isEmpty()) {
            return null;
        }
        for (String key : keys(food)) {
            Food version = versions.get(key);
            if (version != null) {
                return version;
            }
        }
        return null;
    }

    @Override
    @CommonTxReadOnly
    public Food original(Food version) throws Exception {
        if (version == null || version.getBasedOn() == null) {
            return null;
        }
        Food original = findVisible(version.getBasedOn());
        return original != null && original.isShared() ? original : null;
    }

    @Override
    @CommonTxReadOnly
    public List<Food> withVersions(List<Food> foods) throws Exception {
        if (foods.isEmpty()) {
            return foods;
        }
        Map<String, Food> versions = versions();
        if (versions.isEmpty()) {
            return foods;
        }
        List<Food> result = new ArrayList<>();
        Set<Food> added = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Set<Long> ids = new HashSet<>();
        for (Food food : foods) {
            Food shown = food;
            if (food.isShared()) {
                for (String key : keys(food)) {
                    if (versions.containsKey(key)) {
                        shown = versions.get(key);
                        break;
                    }
                }
            }
            if (shown.getId() != null ? ids.add(shown.getId()) : added.add(shown)) {
                result.add(shown);
            }
        }
        return result;
    }

    @Override
    @CommonTx
    public int moveIngredients(Food from, Food to) throws Exception {
        if (from == null || from.getId() == null || to == null || to.getId() == null) {
            return 0;
        }
        int count = 0;
        for (RecipeIngredient ingredient : ingredientRepository.findOfUserUsing(currentUser, from)) {
            ingredient.setFood(to);
            ingredientRepository.save(ingredient);
            count++;
        }
        return count;
    }

    /** The user's versions by the keys of their originals ({@link #keys}). */
    private Map<String, Food> versions() throws Exception {
        Map<String, Food> versions = new java.util.HashMap<>();
        for (Food version : getRepository().findVersions(currentUser)) {
            Long id = find(version.getBasedOn());
            Food original = id == null ? null : find(id);
            if (original != null && original.isShared()) {
                for (String key : keys(original)) {
                    versions.putIfAbsent(key, version);
                }
            }
        }
        return versions;
    }

    /** A shared food's keys: its uuid when stored, its database's id when it has one. */
    private static List<String> keys(Food food) {
        List<String> keys = new ArrayList<>(2);
        if (food.getId() != null) {
            keys.add(food.getUuid());
        }
        if (food.getSourceId() != null) {
            keys.add(food.getSource() + ":" + food.getSourceId());
        }
        return keys;
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, String> getValueSources(Food food) throws Exception {
        Map<Nutrient, String> sources = new EnumMap<>(Nutrient.class);
        if (food == null || food.getId() == null) {
            return sources;
        }
        for (FoodNutrient row : nutrientRepository.findByFood(food)) {
            if (row.getNutrient() != null && row.getValueSource() != null) {
                sources.put(row.getNutrient(), row.getValueSource());
            }
        }
        return sources;
    }

    @Override
    @CommonTxReadOnly
    public String getValueSource(Food food, Nutrient nutrient) throws Exception {
        if (food == null || food.getId() == null) {
            return null;
        }
        for (FoodNutrient row : nutrientRepository.findByFood(food)) {
            if (row.getNutrient() == nutrient) {
                return row.getValueSource();
            }
        }
        return null;
    }

    @Override
    @CommonTx
    public void setNutrients(Food food, Map<Nutrient, Double> values, String valueSource) throws Exception {
        Food current = find(food);
        checkSharedWrite(current);
        checkOwner(current);
        writeNutrients(current, values, valueSource);
        followValues(current);
    }

    @Override
    @CommonTx
    public void setNutrient(Food food, Nutrient nutrient, Double amount, String valueSource) throws Exception {
        Food current = find(food);
        if (current == null || nutrient == null) {
            throw new IllegalArgumentException("No food or nutrient");
        }
        checkSharedWrite(current);
        checkOwner(current);
        followValues(current);
        FoodNutrient row = null;
        for (FoodNutrient existing : nutrientRepository.findByFood(current)) {
            if (existing.getNutrient() == nutrient) {
                if (row == null && amount != null) {
                    row = existing;
                } else {
                    nutrientRepository.delete(existing, true);
                }
            }
        }
        if (amount == null) {
            return;
        }
        if (row == null) {
            row = new FoodNutrient();
            row.setFood(current);
            row.setOwner(current.getOwner());
            row.setNutrient(nutrient);
        }
        row.setAmount(amount);
        row.setValueSource(valueSource);
        nutrientRepository.save(row);
    }

    private void writeNutrients(Food food, Map<Nutrient, Double> values, String valueSource) throws Exception {
        Map<Nutrient, FoodNutrient> existing = new EnumMap<>(Nutrient.class);
        for (FoodNutrient row : nutrientRepository.findByFood(food)) {
            if (row.getNutrient() == null && OwnNutrient.isOwnCode(row.getNutrientCode())) {
                // a user's own nutrient is written on its own (setOwnValues, a recipe's sums)
                continue;
            }
            if (row.getNutrient() == null || existing.containsKey(row.getNutrient())
                    || !values.containsKey(row.getNutrient()) || values.get(row.getNutrient()) == null) {
                // unknown codes, duplicates and values no longer given go; nobody restores a single value
                nutrientRepository.delete(row, true);
            } else {
                existing.put(row.getNutrient(), row);
            }
        }
        List<FoodNutrient> changed = new ArrayList<>();
        for (Map.Entry<Nutrient, Double> value : values.entrySet()) {
            if (value.getKey() == null || value.getValue() == null) {
                continue;
            }
            FoodNutrient row = existing.get(value.getKey());
            if (row == null) {
                row = new FoodNutrient();
                row.setFood(food);
                row.setOwner(food.getOwner());
                row.setNutrient(value.getKey());
            } else if (row.getAmount() == value.getValue()
                    && (valueSource == null || valueSource.equals(row.getValueSource()))) {
                // the user's edit: a value that did not change keeps where it came from (an estimate stays one)
                continue;
            }
            row.setAmount(value.getValue());
            row.setValueSource(valueSource);
            existing.remove(value.getKey());
            changed.add(row);
        }
        nutrientRepository.saveAll(changed);
        // the rows are not needed any more: a change that computes hundreds of recipes would get slower with each
        for (FoodNutrient row : existing.values()) {
            nutrientRepository.evict(row);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<RecipeIngredient> getIngredients(Food recipe) throws Exception {
        List<RecipeIngredient> ingredients = ingredientRepository.findByRecipe(recipe);
        // the foods are read here, so that they can be used after the transaction (the recipe view)
        for (RecipeIngredient ingredient : ingredients) {
            ingredient.setFood((Food) Hibernate.unproxy(ingredient.getFood()));
        }
        return ingredients;
    }

    @Override
    @CommonTx
    public Food setIngredients(Food recipe, List<RecipeIngredient> ingredients) throws Exception {
        if (!recipe.isRecipe()) {
            throw new IllegalArgumentException("Not a recipe: " + recipe.getName());
        }
        Food saved = save(recipe);
        for (RecipeIngredient old : ingredientRepository.findByRecipe(saved)) {
            ingredientRepository.delete(old, true);
        }
        int position = 0;
        // the frying oil goes last, its grams from the recipe's frying weights
        List<RecipeIngredient> rows = new ArrayList<>();
        RecipeIngredient oil = null;
        for (RecipeIngredient ingredient : ingredients) {
            if (!ingredient.isFrying()) {
                rows.add(ingredient);
            } else if (oil == null) {
                oil = ingredient;
            } else {
                throw new IllegalArgumentException("A recipe is fried in one oil");
            }
        }
        if (oil != null) {
            rows.add(oil);
        } else {
            saved.setFryingBefore(null);
            saved.setFryingAfter(null);
            saved.setFryingCrumbs(null);
            saved.setFryingLoss(null);
            saved.setFryingNote(null);
            saved = save(saved);
        }
        for (RecipeIngredient ingredient : rows) {
            Food food = ingredient.getFood() == null ? null : find(cache(ingredient.getFood()));
            if (food == null) {
                throw new IllegalArgumentException("An ingredient has no food");
            }
            if (food.getId().equals(saved.getId()) || uses(food, saved.getId(), new HashSet<>())) {
                throw new IllegalArgumentException("A recipe can't contain itself");
            }
            if (ingredient.isFrying()) {
                if (food.isPerUnit() || food.isRecipe()) {
                    throw new IllegalArgumentException("The frying oil is a food weighed in grams: " + food.getName());
                }
                double uptake = saved.fryingUptake();
                RecipeIngredient row = new RecipeIngredient();
                row.setRecipe(saved);
                row.setFood(food);
                row.setOwner(saved.getOwner());
                row.setAmount(uptake);
                row.setGrams(uptake);
                row.setPosition(position++);
                row.setFrying(true);
                ingredientRepository.save(row);
                continue;
            }
            double amount = ingredient.getAmount() == null ? 0 : ingredient.getAmount();
            Amounts.Resolved resolved = Amounts.resolve(food, amount, ingredient.getPortion());
            RecipeIngredient row = new RecipeIngredient();
            row.setRecipe(saved);
            row.setFood(food);
            row.setOwner(saved.getOwner());
            row.setAmount(amount);
            row.setPortion(ingredient.getPortion());
            row.setGrams(food.isPerUnit() ? resolved.factor() : resolved.grams());
            row.setPosition(position++);
            row.setNote(ingredient.getNote());
            ingredientRepository.save(row);
        }
        return computeRecipe(saved);
    }

    /** Whether the recipe has the food of the id among its ingredients, at any depth. */
    private boolean uses(Food recipe, Long foodId, Set<Long> seen) throws Exception {
        if (!recipe.isRecipe() || !seen.add(recipe.getId())) {
            return false;
        }
        for (RecipeIngredient ingredient : ingredientRepository.findByRecipe(recipe)) {
            Food food = ingredient.getFood();
            if (food.getId().equals(foodId) || uses(food, foodId, seen)) {
                return true;
            }
        }
        return false;
    }

    @Override
    @CommonTx
    public void setIngredientsAsGiven(Food recipe, List<RecipeIngredient> ingredients) throws Exception {
        Food current = find(recipe);
        if (current == null || !current.isRecipe()) {
            throw new IllegalArgumentException("Not a recipe");
        }
        checkSharedWrite(current);
        checkOwner(current);
        for (RecipeIngredient old : ingredientRepository.findByRecipe(current)) {
            ingredientRepository.delete(old, true);
        }
        int position = 0;
        for (RecipeIngredient ingredient : ingredients) {
            Food food = ingredient.getFood() == null ? null : find(cache(ingredient.getFood()));
            if (food == null) {
                throw new IllegalArgumentException("An ingredient has no food");
            }
            RecipeIngredient row = new RecipeIngredient();
            row.setRecipe(current);
            row.setFood(food);
            row.setOwner(current.getOwner());
            row.setAmount(ingredient.getAmount());
            row.setPortion(ingredient.getPortion());
            row.setGrams(ingredient.getGrams());
            row.setPosition(position++);
            row.setNote(ingredient.getNote());
            row.setFrying(ingredient.isFrying());
            ingredientRepository.save(row);
        }
    }

    @Override
    @CommonTxReadOnly
    public RecipeValues computeValues(List<RecipeIngredient> ingredients, Double cookedWeight) throws Exception {
        Map<Nutrient, Double> totals = new EnumMap<>(Nutrient.class);
        double raw = 0;
        for (RecipeIngredient ingredient : ingredients) {
            Food food = ingredient.getFood();
            if (food == null) {
                continue;
            }
            double amount = ingredientAmount(food, ingredient);
            // per unit for a supplement (the "grams" hold units), per 100 g for the rest
            double factor = food.isPerUnit() ? amount : amount / 100.0;
            if (!food.isPerUnit()) {
                raw += amount;
            }
            // an ingredient's missing total counts from its parts, as on the diary
            for (Map.Entry<Nutrient, Double> value : NutrientParts.withTotals(getNutrients(food)).entrySet()) {
                totals.merge(value.getKey(), value.getValue() * factor, Double::sum);
            }
        }
        boolean weighed = cookedWeight != null && cookedWeight > 0;
        if (weighed && raw > 0) {
            // what cooking added or took away is water
            Double water = totals.get(Nutrient.WATER);
            totals.put(Nutrient.WATER, Math.max(0, (water == null ? 0 : water) + cookedWeight - raw));
        }
        Double weight = weighed ? cookedWeight : (raw > 0 ? raw : null);
        Map<Nutrient, Double> per100 = new EnumMap<>(Nutrient.class);
        if (weight != null) {
            for (Map.Entry<Nutrient, Double> total : totals.entrySet()) {
                per100.put(total.getKey(), total.getValue() * 100.0 / weight);
            }
        }
        return new RecipeValues(raw, weight, totals, per100);
    }

    /** The recipe's values of own nutrients per 100 g of its final weight, from its ingredients'. */
    private Map<String, Double> ownPer100(List<RecipeIngredient> ingredients, Double weight) throws Exception {
        Map<String, Double> totals = new java.util.HashMap<>();
        if (weight == null || weight <= 0) {
            return totals;
        }
        for (RecipeIngredient ingredient : ingredients) {
            Food food = ingredient.getFood();
            if (food == null) {
                continue;
            }
            double amount = ingredientAmount(food, ingredient);
            double factor = food.isPerUnit() ? amount : amount / 100.0;
            getOwnValues(food).forEach((code, value) -> totals.merge(code, value * factor * 100.0 / weight, Double::sum));
        }
        return totals;
    }

    /** The ingredient's grams (units for a supplement): as resolved, else from its amount and portion. */
    private static double ingredientAmount(Food food, RecipeIngredient ingredient) {
        if (ingredient.getGrams() != null) {
            return ingredient.getGrams();
        }
        double amount = ingredient.getAmount() == null ? 0 : ingredient.getAmount();
        try {
            Amounts.Resolved resolved = Amounts.resolve(food, amount, ingredient.getPortion());
            return food.isPerUnit() ? resolved.factor() : resolved.grams();
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }

    @Override
    @CommonTx
    public Food computeRecipe(Food recipe) throws Exception {
        Food current = find(recipe);
        if (current == null || current.getKind() != FoodKind.RECIPE) {
            throw new IllegalArgumentException("Not a recipe");
        }
        checkSharedWrite(current);
        checkOwner(current);
        List<RecipeIngredient> ingredients = ingredientRepository.findByRecipe(current);
        RecipeValues computed = computeValues(ingredients, current.getCookedWeight());
        current.setRawWeight(computed.rawWeight());
        // the portions by count follow the final weight
        List<Portion> portions = new ArrayList<>();
        for (Portion portion : current.getPortions()) {
            portions.add(portion.forFinalWeight(computed.finalWeight()));
        }
        current.setPortions(portions);
        Food saved = getRepository().save(current);
        writeNutrients(saved, computed.per100(), RECIPE_VALUE_SOURCE);
        if (!saved.isShared()) {
            // the owner's own nutrients sum as the catalog's do
            Map<String, Double> own = new java.util.HashMap<>();
            for (String code : getOwnValues(saved).keySet()) {
                own.put(code, null);
            }
            own.putAll(ownPer100(ingredients, computed.finalWeight()));
            if (!own.isEmpty()) {
                writeOwnValues(saved, own);
            }
        }
        // written and no longer needed, as the values above
        for (RecipeIngredient ingredient : ingredients) {
            ingredientRepository.evict(ingredient);
        }
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<Long> findRecipeIdsUsing(Food food) throws Exception {
        return new ArrayList<>(ingredientRepository.findRecipeIdsUsing(food));
    }

    /** A shared food (no owner in the database) is changed by administrators and the application's own work only. */
    private void checkSharedWrite(Food food) throws Exception {
        if (food == null || food.getId() == null || sessionUserId() == null) {
            return;
        }
        List<Long> stored = getRepository().findStoredOwnerId(food.getId());
        boolean shared = !stored.isEmpty() && stored.getFirst() == null;
        if (shared && !adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators change shared foods");
        }
    }

    private Long sessionUserId() {
        try {
            return currentUser.getId();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
