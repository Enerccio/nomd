package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.security.LoginRules;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.repository.UserRepository;
import com.github.enerccio.llm.commons.domain.service.ApplicationWork;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.ShareKind;
import com.github.enerccio.nomd.domain.collections.ShareStatus;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.repository.FoodRepository;
import com.github.enerccio.nomd.domain.repository.FoodShareRepository;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.FoodShareService;
import com.github.enerccio.nomd.domain.transfer.SharedFoods;
import com.vaadin.flow.component.UI;
import org.springframework.beans.factory.annotation.Autowired;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

public class FoodShareServiceImpl extends ExtendableServiceImpl<FoodShare, FoodShareRepository>
        implements FoodShareService {

    private static final List<Nutrient> MAIN = List.of(Nutrient.ENERGY, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT);

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private FoodRepository foodRepository;

    @Autowired
    private SettingService settingService;

    @Autowired
    private UserRepository userRepository;

    // --- people ---

    @Override
    @CommonTxReadOnly
    public List<Person> people() throws Exception {
        return getRepository().findPeople(currentUser).stream().map(Person::of)
                .sorted(Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private User recipient(String login) throws Exception {
        String name = login == null ? "" : login.strip();
        for (Map.Entry<Long, String> user : userRepository.findLogins().entrySet()) {
            if (LoginRules.sameName(user.getValue(), name) && !user.getKey().equals(currentUser.getId())) {
                return userService.find(user.getKey());
            }
        }
        throw new NoSuchUserException(name);
    }

    // --- offering ---

    @Override
    @CommonTx
    public FoodShare offer(Food food, String login, String message) throws Exception {
        Food own = food == null || food.getUuid() == null ? null : foodService.findForUser(food.getUuid());
        if (own == null || own.isDeleted()) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        User recipient = recipient(login);
        FoodShare share = getRepository().findSentOf(currentUser, own.getUuid()).stream()
                .filter(s -> s.getRecipient().getId().equals(recipient.getId())).findFirst().orElseGet(FoodShare::new);
        share.setUpdate(share.isUpdate() || share.getStatus() == ShareStatus.ACCEPTED);
        share.setKind(ShareKind.of(own.getKind()));
        share.setSourceUuid(own.getUuid());
        Map<String, SharedFoods.Item> items = new LinkedHashMap<>();
        collect(own, items);
        return send(share, recipient, own.getName(), message,
                new SharedFoods(own.getUuid(), List.copyOf(items.values()), null));
    }

    @Override
    @CommonTx
    public FoodShare offerMeal(List<DiaryEntry> entries, String name, String login, String message) throws Exception {
        if (entries == null || entries.isEmpty()) {
            throw new IllegalArgumentException("There is no food to share");
        }
        User recipient = recipient(login);
        Map<String, SharedFoods.Item> items = new LinkedHashMap<>();
        List<SharedFoods.Line> lines = new ArrayList<>();
        for (DiaryEntry given : entries) {
            DiaryEntry entry = diaryEntryService.findForUser(given.getUuid());
            if (entry == null || entry.isDeleted()) {
                throw new IllegalArgumentException("Not an entry of the user's diary");
            }
            Food food = foodService.find(entry.getFood().getId());
            collect(food, items);
            double base = food.isPerUnit() || entry.getGrams() == null
                    ? entry.getFactor() * (food.isPerUnit() ? 1 : 100) : entry.getGrams();
            lines.add(new SharedFoods.Line(food.getUuid(), entry.getAmount(), entry.getPortion(),
                    entry.getPortion() == null ? null : entry.getUnitLabel(), base, null, false, entry.getBundle(),
                    entry.getBundleName()));
        }
        FoodShare share = new FoodShare();
        share.setKind(ShareKind.MEAL);
        return send(share, recipient, name == null || name.isBlank() ? mealName(entries) : name.strip(), message,
                new SharedFoods(null, List.copyOf(items.values()), lines));
    }

    /** The name of the group all the entries are in, else of their meal, else of the first food. */
    private String mealName(List<DiaryEntry> entries) throws Exception {
        DiaryEntry first = entries.getFirst();
        if (first.getBundleName() != null
                && entries.stream().allMatch(e -> Objects.equals(e.getBundle(), first.getBundle()))) {
            return first.getBundleName();
        }
        List<MealGroup> groups = settingService.getOrCreate(UserSetting.class).getMealGroups();
        String key = MealGroup.resolve(groups, first.getMealGroup());
        return groups.stream().filter(g -> g.key().equals(key)).map(MealGroup::name).findFirst()
                .orElse(foodService.find(first.getFood().getId()).getName());
    }

    private FoodShare send(FoodShare share, User recipient, String name, String message, SharedFoods content)
            throws Exception {
        share.setRecipient(recipient);
        share.setName(name);
        share.setMessage(message == null || message.isBlank() ? null : message.strip());
        share.setContent(content.toJson());
        share.setStatus(ShareStatus.PENDING);
        share.setSentAt(System.currentTimeMillis());
        share.setAnsweredAt(null);
        FoodShare saved = save(share);
        UserDataChanges.changed(recipient.getId(), UI.getCurrent());
        return saved;
    }

    /** The food and, of a recipe, every food down its ingredients. */
    private void collect(Food food, Map<String, SharedFoods.Item> items) throws Exception {
        if (items.containsKey(food.getUuid())) {
            return;
        }
        // its place first: a food used twice is in once
        items.put(food.getUuid(), null);
        List<SharedFoods.Line> ingredients = null;
        boolean given = false;
        String valueSource = null;
        if (food.isRecipe()) {
            ingredients = new ArrayList<>();
            for (RecipeIngredient ingredient : foodService.getIngredients(food)) {
                Food used = foodService.find(ingredient.getFood().getId());
                collect(used, items);
                Portion portion = ingredient.getPortion() == null ? null : used.getPortion(ingredient.getPortion());
                double amount = ingredient.getAmount() == null ? 0 : ingredient.getAmount();
                double base = used.isPerUnit() ? amount * (portion == null ? 1 : portion.unitCount())
                        : ingredient.getGrams() != null ? ingredient.getGrams() : amount;
                ingredients.add(new SharedFoods.Line(used.getUuid(), amount, ingredient.getPortion(),
                        portion == null ? null : portion.name(), base, ingredient.getNote(), ingredient.isFrying(),
                        null, null));
            }
            valueSource = foodService.getValueSource(food);
            given = valueSource != null && !FoodServiceImpl.RECIPE_VALUE_SOURCE.equals(valueSource);
        }
        Map<String, Double> values = new TreeMap<>();
        foodService.getNutrients(food).forEach((nutrient, value) -> values.put(nutrient.getCode(), value));
        Map<String, String> sources = new TreeMap<>();
        List<SharedFoods.Photo> photos = new ArrayList<>();
        if (!food.isShared()) {
            if (!food.isRecipe()) {
                foodService.getValueSources(food).forEach((nutrient, source) -> sources.put(nutrient.getCode(), source));
            }
            for (Resource photo : foodService.photos(food)) {
                photos.add(new SharedFoods.Photo(photo.getUuid(), photo.getHash()));
            }
        }
        items.put(food.getUuid(), new SharedFoods.Item(food.getUuid(), food.isShared(), food.getSharedFrom(),
                food.getBasedOn(), food.getName(), food.getKind(), food.getBrand(), food.getCategory(), food.getNotes(),
                foodDescriptionService.describe(food), food.getAliases(), food.getBarcodes(), food.getSource(),
                food.getSourceId(), food.getSourceUrl(), food.getState(), food.getProvenance(),
                food.isCarbsWithoutFiber(), food.getDensity(), food.getUnitName(), food.getUnitGrams(),
                food.getPortions(), food.getDefaultPortion(), photos, values, sources, given, valueSource,
                food.getCookedWeight(), food.getServings(), food.getFryingBefore(), food.getFryingAfter(),
                food.getFryingCrumbs(), food.getFryingLoss(), food.getFryingNote(), ingredients));
    }

    // --- the lists ---

    @Override
    @CommonTxReadOnly
    public List<FoodShare> received() throws Exception {
        return getRepository().findPending(currentUser);
    }

    @Override
    @CommonTxReadOnly
    public long countReceived() throws Exception {
        return getRepository().countPending(currentUser);
    }

    @Override
    @CommonTxReadOnly
    public List<FoodShare> sent() throws Exception {
        return getRepository().findSent(currentUser, MAX_LIST);
    }

    @Override
    @CommonTxReadOnly
    public List<FoodShare> sentOf(Food food) throws Exception {
        return food == null || food.getUuid() == null ? List.of()
                : getRepository().findSentOf(currentUser, food.getUuid());
    }

    @Override
    @CommonTxReadOnly
    public boolean isChanged(FoodShare share) throws Exception {
        Food food = share.getSourceUuid() == null ? null : foodService.findForUser(share.getSourceUuid());
        return food != null && !food.isDeleted() && food.getModification() != null && share.getSentAt() != null
                && food.getModification().getTime() > share.getSentAt();
    }

    @Override
    @CommonTxReadOnly
    public FoodShare findReceived(String uuid) throws Exception {
        return getRepository().findPending(currentUser).stream().filter(s -> s.getUuid().equals(uuid)).findFirst()
                .orElse(null);
    }

    // --- the same food ---

    /**
     * The user's food (or a database's) that is the same as the one offered, {@code null} when there is none. A recipe
     * is only the same as its copy: two of one name are two batches.
     */
    private Food same(SharedFoods.Item item) throws Exception {
        if (item.database()) {
            Food food = foodService.findVisible(item.uuid());
            Food version = foodService.versionOf(food);
            return version != null ? version : food;
        }
        Food copy = copyOf(item);
        if (copy != null || item.recipe()) {
            return copy;
        }
        if (item.sourceId() != null && !FoodSources.CUSTOM.equals(item.source())) {
            Food food = foodRepository.findBySource(currentUser, item.source(), item.sourceId());
            if (usable(food, item)) {
                return food;
            }
        }
        for (String barcode : item.barcodes()) {
            for (Food food : foodRepository.findByBarcode(currentUser, barcode)) {
                if (usable(food, item)) {
                    return food;
                }
            }
        }
        if (item.basedOn() != null) {
            // their version of a database's food: the user's own version of it, or the original, when it says the same
            Food original = foodService.findVisible(item.basedOn());
            Food version = foodService.versionOf(original);
            Food food = version != null ? version : original;
            if (food != null && food.isPerUnit() == item.perUnit() && alike(food, item)) {
                return food;
            }
        }
        for (Food food : foodService.findOwnCandidates(item.name(), 20)) {
            if (usable(food, item) && plain(food.getName()).equals(plain(item.name()))
                    && plain(food.getBrand()).equals(plain(item.brand())) && alike(food, item)) {
                return food;
            }
        }
        return null;
    }

    /** The user's copy of the food offered, or their food it is itself a copy of; {@code null} when there is none. */
    private Food copyOf(SharedFoods.Item item) throws Exception {
        List<String> uuids = new ArrayList<>(List.of(item.uuid()));
        if (item.sharedFrom() != null) {
            uuids.add(item.sharedFrom());
        }
        return foodRepository.findSame(currentUser, uuids).stream().filter(f -> f.getKind() == item.kind()).findFirst()
                .orElse(null);
    }

    private static boolean usable(Food food, SharedFoods.Item item) {
        return food != null && !food.isShared() && !food.isDeleted() && food.getKind() == item.kind();
    }

    private static String plain(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }

    /** The energy, protein, carbohydrates and fat are known in both or neither, and close. */
    private boolean alike(Food food, SharedFoods.Item item) throws Exception {
        Map<Nutrient, Double> mine = foodService.getNutrients(food);
        Map<Nutrient, Double> theirs = item.values();
        boolean known = false;
        for (Nutrient nutrient : MAIN) {
            Double a = mine.get(nutrient);
            Double b = theirs.get(nutrient);
            if (a == null && b == null) {
                continue;
            }
            if (a == null || b == null || Math.abs(a - b) > Math.max(0.5, 0.03 * Math.max(a, b))) {
                return false;
            }
            known = true;
        }
        return known;
    }

    // --- accepting ---

    /** The foods of an offer on the recipient's side: found once, copied when there is none. */
    private final class Run {
        final SharedFoods content;
        final User from;
        final Map<String, Food> foods = new HashMap<>();
        int created;

        Run(FoodShare share) {
            content = SharedFoods.fromJson(share.getContent());
            from = share.getOwner();
        }

        Food find(String uuid) throws Exception {
            if (!foods.containsKey(uuid)) {
                foods.put(uuid, same(content.food(uuid)));
            }
            return foods.get(uuid);
        }

        /** The user's food of a line: the one they have, else a copy. */
        Food use(String uuid) throws Exception {
            Food food = find(uuid);
            if (food == null) {
                food = write(content.food(uuid), null);
                foods.put(uuid, food);
                created++;
            }
            return food;
        }

        /** The foods {@link #use} would copy for these lines. */
        void missing(List<SharedFoods.Line> lines, Set<String> missing) throws Exception {
            for (SharedFoods.Line line : lines == null ? List.<SharedFoods.Line>of() : lines) {
                if (find(line.food()) == null && missing.add(line.food())) {
                    missing(content.food(line.food()).ingredients(), missing);
                }
            }
        }

        /** Writes the food into a new one of the user's, or onto {@code into}. */
        Food write(SharedFoods.Item item, Food into) throws Exception {
            Food food = into == null ? new Food() : foodRepository.findDetached(into.getId());
            item.write(food);
            if (item.database()) {
                // a database's food that is no longer on the server: from now on the user's own
                food.setSource(FoodSources.CUSTOM);
                food.setSourceId(null);
            }
            if (into == null || Objects.equals(into.getSharedFrom(), item.uuid())) {
                food.setSharedFrom(item.uuid());
                food.setSharedBy(Person.of(from).name());
            }
            Food saved = item.recipe() ? recipe(item, food) : food(item, food);
            if (item.description() != null && foodDescriptionService.describe(saved) == null) {
                foodDescriptionService.setDescription(saved, item.description());
            }
            return photos(item, saved);
        }

        private Food food(SharedFoods.Item item, Food food) throws Exception {
            Map<Nutrient, Double> values = item.values();
            Food saved = foodEditService.save(food, values).food();
            Set<String> sources = new HashSet<>(item.valueSources().values());
            if (sources.size() == 1 && item.valueSources().keySet().containsAll(item.nutrients().keySet())) {
                foodService.setNutrients(saved, foodService.getNutrients(saved), sources.iterator().next());
            } else {
                for (Nutrient nutrient : values.keySet()) {
                    String source = item.valueSources().get(nutrient.getCode());
                    if (source != null) {
                        foodService.setNutrient(saved, nutrient, foodService.getNutrients(saved).get(nutrient), source);
                    }
                }
            }
            return foodService.find(saved.getId());
        }

        private Food recipe(SharedFoods.Item item, Food food) throws Exception {
            List<RecipeIngredient> ingredients = new ArrayList<>();
            for (SharedFoods.Line line : item.ingredients()) {
                Food used = use(line.food());
                Amount amount = Amount.of(line, used);
                RecipeIngredient ingredient = new RecipeIngredient();
                ingredient.setFood(used);
                ingredient.setAmount(amount.amount());
                ingredient.setPortion(amount.portion());
                ingredient.setGrams(Amounts.resolve(used, amount.amount(), amount.portion()).grams());
                ingredient.setNote(line.note());
                ingredient.setFrying(line.frying());
                ingredients.add(ingredient);
            }
            Food saved = foodEditService.saveRecipe(food, ingredients).food();
            if (item.given()) {
                // values entered by hand stay what they were
                foodService.setNutrients(saved, item.values(), item.valueSource());
            }
            return foodService.find(saved.getId());
        }

        /** The photos offered first, then those only the user's copy has; one it has already is not copied again. */
        private Food photos(SharedFoods.Item item, Food food) throws Exception {
            if (item.photos().isEmpty()) {
                return food;
            }
            Map<String, String> mine = new HashMap<>();
            for (Resource photo : foodService.photos(food)) {
                mine.put(photo.getHash(), photo.getUuid());
            }
            Set<String> photos = new LinkedHashSet<>();
            List<Resource> copied = new ArrayList<>();
            for (SharedFoods.Photo photo : item.photos()) {
                String known = mine.get(photo.hash());
                if (known != null) {
                    photos.add(known);
                    continue;
                }
                Resource copy = resourceService.copyImageOf(photo.uuid(), from);
                if (copy != null) {
                    photos.add(copy.getUuid());
                    copied.add(copy);
                }
            }
            photos.addAll(food.getPhotos());
            food.setPhotos(new ArrayList<>(photos));
            Food saved = foodService.save(food);
            for (Resource copy : copied) {
                resourceService.link(copy, Food.class, saved.getId());
            }
            return saved;
        }
    }

    /** A line's amount in the recipient's food: its portion when theirs is the same, else grams (units). */
    private record Amount(double amount, String portion) {

        static Amount of(SharedFoods.Line line, Food food) {
            if (line.portion() != null && line.amount() != null && food.getPortion(line.portion()) != null) {
                Portion portion = food.getPortion(line.portion());
                if (food.isPerUnit() || portion.grams() != null) {
                    double base = food.isPerUnit() ? line.amount() * portion.unitCount()
                            : line.amount() * portion.grams();
                    if (Math.abs(base - line.base()) <= 0.01 * line.base()) {
                        return new Amount(line.amount(), line.portion());
                    }
                }
            }
            return new Amount(line.base(), null);
        }
    }

    private FoodShare pending(FoodShare share) throws Exception {
        FoodShare stored = share == null ? null : findReceived(share.getUuid());
        if (stored == null) {
            throw new IllegalArgumentException("The offer is not waiting for an answer any more");
        }
        return stored;
    }

    @Override
    @CommonTxReadOnly
    public Look look(FoodShare share) throws Exception {
        Run run = new Run(pending(share));
        SharedFoods.Item item = run.content.root() == null ? null : run.content.food(run.content.root());
        List<SharedFoods.Line> lines = item == null ? run.content.lines() : item.ingredients();
        List<Part> parts = new ArrayList<>();
        Map<Nutrient, Double> values = item == null ? new EnumMap<>(Nutrient.class) : item.values();
        for (SharedFoods.Line line : lines == null ? List.<SharedFoods.Line>of() : lines) {
            SharedFoods.Item food = run.content.food(line.food());
            parts.add(new Part(line, food, run.find(line.food())));
            if (item == null) {
                double factor = food.perUnit() ? line.base() : line.base() / 100;
                food.values().forEach((nutrient, value) -> values.merge(nutrient, value * factor, Double::sum));
            }
        }
        Set<String> missing = new HashSet<>();
        run.missing(lines, missing);
        Food target = item == null ? null : copyOf(item);
        return new Look(item, parts, values, target, item == null || target != null ? null : same(item), missing.size());
    }

    @Override
    @CommonTx
    public Accepted accept(FoodShare share, boolean update) throws Exception {
        FoodShare offer = pending(share);
        if (offer.getKind() == ShareKind.MEAL) {
            throw new IllegalArgumentException("A meal is accepted into a day of the diary");
        }
        Run run = new Run(offer);
        SharedFoods.Item item = run.content.food(run.content.root());
        Food food = run.write(item, update ? copyOf(item) : null);
        answer(offer, ShareStatus.ACCEPTED);
        return new Accepted(food, List.of(), run.created);
    }

    @Override
    @CommonTx
    public Accepted acceptMeal(FoodShare share, LocalDate day, String mealGroup, boolean planned) throws Exception {
        FoodShare offer = pending(share);
        if (offer.getKind() != ShareKind.MEAL) {
            throw new IllegalArgumentException("Not a meal");
        }
        if (diaryEntryService.isCompleted(day)) {
            throw new DiaryEntryService.DayCompletedException(day);
        }
        Run run = new Run(offer);
        List<DiaryEntry> entries = new ArrayList<>();
        Map<String, List<DiaryEntry>> bundles = new LinkedHashMap<>();
        Map<String, String> names = new HashMap<>();
        for (SharedFoods.Line line : run.content.lines()) {
            Food food = run.use(line.food());
            Amount amount = Amount.of(line, food);
            DiaryEntry entry = diaryEntryService.add(day, food, amount.amount(), amount.portion(), mealGroup, null,
                    MatchMethod.IMPORT, planned);
            entries.add(entry);
            if (line.bundle() != null) {
                bundles.computeIfAbsent(line.bundle(), _ -> new ArrayList<>()).add(entry);
                names.put(line.bundle(), line.bundleName());
            }
        }
        for (Map.Entry<String, List<DiaryEntry>> bundle : bundles.entrySet()) {
            if (bundle.getValue().size() >= 2) {
                diaryEntryService.bundle(bundle.getValue(), names.get(bundle.getKey()));
            }
        }
        answer(offer, ShareStatus.ACCEPTED);
        return new Accepted(null, entries, run.created);
    }

    @Override
    @CommonTx
    public void decline(FoodShare share) throws Exception {
        answer(pending(share), ShareStatus.DECLINED);
    }

    /** The recipient's answer on the owner's row. */
    private void answer(FoodShare offer, ShareStatus status) throws Exception {
        offer.setStatus(status);
        offer.setAnsweredAt(System.currentTimeMillis());
        offer.setContent(null);
        // checked to be offered to the current user: the one change of another user's row they make
        ApplicationWork.call(() -> save(offer));
        UserDataChanges.changed(currentUser.getId(), UI.getCurrent());
    }

    @Override
    @CommonTx
    public void withdraw(FoodShare share) throws Exception {
        FoodShare own = share == null ? null : findForUser(share.getUuid());
        if (own == null) {
            throw new IllegalArgumentException("Not an offer of the user");
        }
        User recipient = own.getRecipient();
        delete(own, true);
        UserDataChanges.changed(recipient.getId(), UI.getCurrent());
    }
}
