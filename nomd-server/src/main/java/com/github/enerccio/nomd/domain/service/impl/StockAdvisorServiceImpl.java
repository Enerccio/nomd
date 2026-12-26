package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockProposalKind;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.collections.StockTakeReason;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.ShopTexts;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.RecipePlanService.Held;
import com.github.enerccio.nomd.domain.service.RecipePlanService.Reservation;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.github.enerccio.nomd.domain.service.impl.DiaryAssistantServiceImpl.num;

public class StockAdvisorServiceImpl implements StockAdvisorService {

    /** The most lots one answer lists. */
    private static final int MAX_LOTS = 150;
    private static final int USED_UP = 40;
    /** A recipe in a recipe in a recipe...: so deep and no deeper. */
    private static final int MAX_DEPTH = 6;
    /** What little is short of an amount is enough. */
    private static final double ENOUGH = 0.95;
    private static final int DATE_PAST = 400;
    private static final int DATE_AHEAD = 365 * 12;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockPlaceService placeService;

    @Autowired
    private StockLinkService linkService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private FoodService foodService;

    // cooking reads what a recipe takes from here
    @Autowired
    @Lazy
    private CookingService cookingService;

    // the plans are reckoned with what a recipe takes, too
    @Autowired
    @Lazy
    private RecipePlanService planService;

    @Autowired
    @Lazy
    private ShoppingListService listService;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    // --- whether there is anything ---

    private static boolean isOut(StockItem item) {
        return item.isStaple() && item.getLevel() == StapleLevel.OUT;
    }

    private static boolean isEdible(Lot lot, LocalDate day) {
        return !lot.isEmpty() && !isOut(lot.item()) && !lot.item().isSpoiled(day);
    }

    @Override
    @NoTx
    public StockState state(LocalDate day) throws Exception {
        List<Lot> stock = stockService.stock();
        if (stock.stream().anyMatch(lot -> isEdible(lot, day)) || !leftovers(day).isEmpty()) {
            return StockState.FOOD;
        }
        if (stock.stream().anyMatch(lot -> lot.item().isSpoiled(day))) {
            return StockState.SPOILED;
        }
        return stock.isEmpty() && stockService.usedUp(1).isEmpty() ? StockState.UNUSED : StockState.EMPTY;
    }

    @Override
    @NoTx
    public String stateText(StockState state) {
        return switch (state) {
            case FOOD -> null;
            case EMPTY -> "The inventory is empty: nothing to eat is known to be at home. Say so in a line; do not invent "
                    + "what is there.";
            case UNUSED -> "The user does not use the inventory: what is at home is not known. Say so in a line; do not invent "
                    + "what is there.";
            case SPOILED -> "Everything in the inventory is past its use by: spoiled, never to be suggested. Say so in a line; "
                    + "do not invent other food.";
        };
    }

    /** A stored recipe with what is left of it, {@code null} when that is not known. */
    private record Stored(Batch batch, Double left) {
    }

    private List<Stored> stored() throws Exception {
        List<Stored> stored = new ArrayList<>();
        for (Batch batch : batchService.findOpen()) {
            if (batch.getRecipe().isDeleted()) {
                continue;
            }
            Double left = batchService.remaining(batch);
            if (left == null || left >= 1) {
                stored.add(new Stored(batch, left));
            }
        }
        stored.sort(Comparator.comparing(one -> one.batch().getUseBy(), Comparator.nullsLast(Comparator.naturalOrder())));
        return stored;
    }

    private List<Stored> leftovers(LocalDate day) throws Exception {
        return stored().stream().filter(one -> !one.batch().isExpired(day)).toList();
    }

    // --- the inventory as text ---

    /** "Udon [food 33] (Brand)", with the user's own description of it. */
    private String name(Food food) throws Exception {
        String brand = food.getBrand() == null || food.getBrand().isBlank() ? "" : " (" + food.getBrand() + ")";
        String described = foodDescriptionService.describe(food);
        return food.getName() + " [food " + DiaryAssistantService.foodId(food) + "]" + brand + (described == null ? ""
                : "; the user describes it: " + described.strip().replace('\n', ' '));
    }

    private String name(StockItem item) throws Exception {
        if (item.getFood() != null) {
            return name(item.getFood());
        }
        return Objects.toString(item.getName(), item.getBarcode() == null ? "Something" : "Barcode " + item.getBarcode())
                + " (a food nomd does not know yet: no values, it can't be logged)";
    }

    private static String measureUnit(Food food) {
        return food != null && food.isPerUnit() ? food.getUnitName() == null ? "units" : food.getUnitName() : "g";
    }

    /** "2 × 200 g", "0.5 × 200 g = 100 g", "350 g", "4 pieces". */
    private static String amount(StockItem item, double amount) {
        Double one = StockService.measureOfOne(item);
        String unit = measureUnit(item.getFood());
        return switch (item.getUnit()) {
            case STAPLE -> switch (item.getLevel()) {
                case HAVE -> "there is some";
                case LOW -> "running low";
                case OUT -> "out";
            };
            case GRAMS -> num(amount) + " " + unit;
            case PIECE -> num(amount) + (amount == 1 ? " piece" : " pieces")
                    + (item.getSize() == null ? "" : " of " + num(item.getSize()) + " " + unit);
            case PACKAGE -> one == null ? num(amount) + (amount == 1 ? " package" : " packages") + " of an unknown size"
                    : num(amount) + " × " + num(one) + " " + unit
                    + (amount == Math.rint(amount) ? "" : " = " + num(amount * one) + " " + unit);
        };
    }

    private static String place(StockPlace place) {
        return place == null || place.isWaiting() ? "waits to be put away" : place.getName();
    }

    private static String date(StockItem item) {
        LocalDate until = item.getUntil();
        if (until == null) {
            return "";
        }
        boolean opened = !until.equals(item.getUntilDay());
        return switch (item.getUntilKind()) {
            case USE_BY -> "use by ";
            case BEST_BEFORE -> opened ? "opened, best until " : "best before ";
            case ESTIMATED -> "estimated good until ";
        } + until;
    }

    /** "Steaks (to cook, 2026-12-28)", "Yogurt (to eat, 2026-12-28)". */
    private static String plannedFor(Held held) {
        return held.food().getName() + (held.planned() != null ? " (to cook, " : " (to eat, ")
                + (held.day() == null ? "some day" : held.day()) + ")";
    }

    private static String reserved(StockItem item, List<Reservation> reservations) {
        return String.join(", ", reservations.stream().map(one -> amount(item, one.amount()) + " for "
                + plannedFor(one.by())).toList());
    }

    private String line(Lot lot, boolean values, Map<String, List<Reservation>> reservations) throws Exception {
        StockItem item = lot.item();
        StringBuilder text = new StringBuilder("- #").append(item.getId()).append(' ').append(name(item)).append(": ")
                .append(amount(item, lot.left())).append("; ").append(place(item.getPlace()));
        String date = date(item);
        if (!date.isEmpty()) {
            text.append("; ").append(date);
        }
        if (item.getOpenedOn() != null) {
            text.append("; opened ").append(item.getOpenedOn());
        }
        if (item.getFrozenOn() != null) {
            text.append("; frozen ").append(item.getFrozenOn());
        }
        List<Reservation> held = reservations.get(item.getUuid());
        if (held != null) {
            text.append("; planned: ").append(reserved(item, held));
        }
        if (values && item.getFood() != null) {
            text.append("; ").append(values(item.getFood()));
        }
        return text.append('\n').toString();
    }

    private String line(Stored stored, LocalDate day, boolean values) throws Exception {
        Batch batch = stored.batch();
        StringBuilder text = new StringBuilder("- ").append(name(batch.getRecipe())).append(": ")
                .append(stored.left() == null ? "an unknown amount" : num(stored.left()) + " g").append(" left");
        if (batch.getPlace() != null) {
            text.append("; ").append(batch.getPlace().name().toLowerCase(Locale.ROOT));
        }
        if (batch.getCookedOn() != null) {
            text.append("; made ").append(batch.getCookedOn());
        }
        if (batch.getUseBy() != null) {
            text.append("; good until ").append(batch.getUseBy());
        }
        if (batch.isExpired(day)) {
            text.append("; PAST THAT DAY, never suggest it");
        } else if (values) {
            text.append("; ").append(values(batch.getRecipe()));
        }
        return text.append('\n').toString();
    }

    private String values(Food food) throws Exception {
        Map<Nutrient, Double> values = foodService.getNutrients(food);
        StringBuilder text = new StringBuilder(food.isPerUnit() ? "per unit " : "per 100 g ");
        Double energy = values.get(Nutrient.ENERGY);
        text.append(energy == null ? "energy unknown" : Math.round(energy) + " kcal");
        append(text, ", P ", values.get(Nutrient.PROTEIN));
        append(text, ", C ", values.get(Nutrient.CARBS));
        append(text, ", F ", values.get(Nutrient.FAT));
        return text.toString();
    }

    private static void append(StringBuilder text, String label, Double value) {
        if (value != null) {
            text.append(label).append(num(value));
        }
    }

    @Override
    @NoTx
    public String inventoryText(Query query, LocalDate day, boolean values) throws Exception {
        Query asked = query == null ? Query.EVERYTHING : query;
        Part part = asked.part() == null ? Part.ALL : asked.part();
        boolean narrowed = part != Part.ALL || !isBlank(asked.place()) || !isBlank(asked.words());
        if (part == Part.USED_UP) {
            return usedUpText(asked);
        }
        LocalDate today = stockService.today();
        LocalDate soon = day.plusDays(stockService.warnDays());
        Map<String, List<Reservation>> reservations = planService.reservations();
        StringBuilder spoiled = new StringBuilder();
        StringBuilder past = new StringBuilder();
        StringBuilder ends = new StringBuilder();
        StringBuilder rest = new StringBuilder();
        StringBuilder staples = new StringBuilder();
        int shown = 0;
        int more = 0;
        for (Lot lot : part == Part.LEFTOVERS ? List.<Lot>of() : stockService.stock()) {
            StockItem item = lot.item();
            LocalDate until = item.getUntil();
            if (part == Part.WAITING && !item.isWaiting() || part == Part.EXPIRING && (until == null || until.isAfter(soon))
                    || !isAt(item.getPlace(), asked.place()) || !matches(item, asked.words())) {
                continue;
            }
            if (shown >= MAX_LOTS) {
                more++;
                continue;
            }
            shown++;
            (item.isSpoiled(day) ? spoiled : item.isStaple() ? staples : item.isPast(day) ? past
                    : until != null && !until.isAfter(soon) ? ends : rest).append(line(lot, values && !item.isSpoiled(day),
                            reservations));
        }
        StringBuilder leftovers = new StringBuilder();
        if (part != Part.WAITING) {
            for (Stored one : stored()) {
                LocalDate until = one.batch().getUseBy();
                if ((part != Part.EXPIRING || until != null && !until.isAfter(soon))
                        && (isBlank(asked.place()) || one.batch().getPlace() != null
                                && isPlaceOf(one.batch().getPlace(), asked.place()))
                        && hasWords(asked.words(), one.batch().getRecipe())) {
                    leftovers.append(line(one, day, values));
                    shown++;
                }
            }
        }
        if (shown == 0) {
            String nothing = stateText(state(day));
            return nothing != null ? nothing : "Nothing in the inventory is like that"
                    + (narrowed ? " (without a part, place and words it shows everything)." : ".");
        }
        StringBuilder text = new StringBuilder("The inventory, today ").append(today);
        if (!day.equals(today)) {
            text.append(", as it will be on ").append(day);
        }
        text.append(". What ends soonest is first.\n");
        if (!reservations.isEmpty()) {
            text.append("Food marked as planned is spoken for by what the user wants to cook or eat: it can be used for "
                    + "something else, but say that it is planned.\n");
        }
        section(text, "Cooked recipes stored (leftovers)", leftovers);
        section(text, "Ends within " + stockService.warnDays() + " days", ends);
        section(text, "Past its best before: mostly still good, say so", past);
        section(text, "The rest", rest);
        section(text, "Staples, kept without an amount", staples);
        section(text, "SPOILED, past its use by: never suggest it, it can be thrown away", spoiled);
        if (more > 0) {
            text.append("\n(and ").append(more).append(" more: ask with a place or words)");
        }
        return text.toString().strip();
    }

    private static void section(StringBuilder text, String title, StringBuilder lines) {
        if (!lines.isEmpty()) {
            text.append('\n').append("## ").append(title).append('\n').append(lines);
        }
    }

    private String usedUpText(Query query) throws Exception {
        StringBuilder text = new StringBuilder();
        for (Lot lot : stockService.usedUp(USED_UP)) {
            if (matches(lot.item(), query.words())) {
                text.append("- ").append(name(lot.item()));
                if (lot.item().getBoughtOn() != null) {
                    text.append("; last bought ").append(lot.item().getBoughtOn());
                }
                text.append('\n');
            }
        }
        return text.isEmpty() ? "No food like that has run out." : "The user had these and has no more:\n" + text;
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static boolean isAt(StockPlace place, String wanted) {
        if (isBlank(wanted)) {
            return true;
        }
        if (place == null || place.isWaiting()) {
            return ShopTexts.text("waits to be put away").contains(ShopTexts.text(wanted));
        }
        return ShopTexts.text(place.getName()).contains(ShopTexts.text(wanted))
                || place.getKind() != null && isPlaceOf(place.getKind(), wanted);
    }

    private static boolean isPlaceOf(StoragePlace kind, String wanted) {
        return kind.name().equals(ShopTexts.text(wanted));
    }

    private static boolean matches(StockItem item, String words) {
        return isBlank(words) || hasWords(words, ShopTexts.text(item.getName()) + " " + ShopTexts.text(item.getNote()) + " "
                + ShopTexts.text(item.getBarcode()) + " " + searched(item.getFood()));
    }

    private static boolean hasWords(String words, Food food) {
        return isBlank(words) || hasWords(words, searched(food));
    }

    private static String searched(Food food) {
        if (food == null) {
            return "";
        }
        StringBuilder text = new StringBuilder(ShopTexts.text(food.getName())).append(' ')
                .append(ShopTexts.text(food.getBrand())).append(' ').append(ShopTexts.text(food.getCategory()));
        food.getTranslatedNames().values().forEach(name -> text.append(' ').append(ShopTexts.text(name)));
        return text.toString();
    }

    private static boolean hasWords(String words, String text) {
        for (String word : ShopTexts.text(words).split(" ")) {
            if (!text.contains(word)) {
                return false;
            }
        }
        return true;
    }

    // --- the stock by food ---

    /**
     * The stock on a day.
     *
     * @param foods   what there is to eat, by food, in the order it is taken
     * @param named   what there is to eat that is only a name
     * @param spoiled what is past its use by, by food
     */
    private record AtHome(Map<String, List<Lot>> foods, List<Lot> named, Map<String, List<Lot>> spoiled) {

        List<Lot> of(Food food) {
            return foods.getOrDefault(food.sameUuid(), List.of());
        }
    }

    private AtHome atHome(LocalDate day) throws Exception {
        return atHome(day, Map.of());
    }

    private AtHome atHome(LocalDate day, Map<String, Double> held) throws Exception {
        AtHome home = new AtHome(new HashMap<>(), new ArrayList<>(), new HashMap<>());
        for (Lot whole : stockService.stock().stream().sorted(StockService.TAKING).toList()) {
            StockItem item = whole.item();
            Double gone = item.isStaple() ? null : held.get(item.getUuid());
            Lot lot = gone == null ? whole : new Lot(item, Math.max(0, whole.left() - gone));
            if (gone != null && lot.left() < StockService.NOTHING) {
                continue;
            }
            if (item.getBoughtOn() != null && item.getBoughtOn().isAfter(day)) {
                continue;
            }
            if (isEdible(lot, day)) {
                if (item.getFood() != null) {
                    home.foods().computeIfAbsent(item.getFood().sameUuid(), key -> new ArrayList<>()).add(lot);
                } else if (!isBlank(item.getName())) {
                    home.named().add(lot);
                }
            } else if (item.getFood() != null && !lot.isEmpty() && item.isSpoiled(day)) {
                home.spoiled().computeIfAbsent(item.getFood().sameUuid(), key -> new ArrayList<>()).add(lot);
            }
        }
        return home;
    }

    @Override
    @NoTx
    public List<Lot> edible(Food food, LocalDate day) throws Exception {
        return food == null ? List.of() : atHome(day).of(food);
    }

    @Override
    @NoTx
    public Batch leftover(Food recipe, LocalDate day) throws Exception {
        for (Stored one : recipe == null || recipe.getId() == null ? List.<Stored>of() : leftovers(day)) {
            if (one.batch().getRecipe().getId().equals(recipe.getId())) {
                return one.batch();
            }
        }
        return null;
    }

    // --- the recipes against the stock ---

    /** An ingredient with how much the whole recipe takes, added up over its lines. */
    private static final class Need {
        private final Food food;
        private Double amount = 0.0;
        /** It is there already: the stored rest of a recipe. */
        private Stored stored;

        private Need(Food food) {
            this.food = food;
        }

        private void add(Double more) {
            amount = amount == null || more == null ? null : Double.valueOf(amount + more);
        }
    }

    @Override
    @NoTx
    public List<RecipeMatch> cookable(LocalDate day) throws Exception {
        AtHome home = atHome(day);
        if (home.foods().isEmpty()) {
            return List.of();
        }
        Map<String, List<Food>> standIns = linkService.standIns();
        Map<Long, Stored> leftovers = leftoversByRecipe(day);
        Map<String, List<Reservation>> reservations = planService.reservations();
        List<Food> recipes = foodService.searchOwn(new FoodService.OwnSearch(null, EnumSet.of(FoodKind.RECIPE), null, null,
                null, null, null, null, false, false, false, Integer.MAX_VALUE));
        List<RecipeMatch> matches = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (Food recipe : recipes) {
            // the newest first: a recipe saved again for another day is the same recipe
            if (!names.add(ShopTexts.text(recipe.getName()))) {
                continue;
            }
            Map<String, Need> needs = new LinkedHashMap<>();
            collect(foodService.getIngredients(recipe), 1, needs, leftovers, 0);
            List<Ingredient> ingredients = new ArrayList<>();
            for (Need need : needs.values()) {
                ingredients.add(ingredient(need, home, standIns));
            }
            RecipeMatch match = match(recipe, ingredients, leftovers.containsKey(recipe.getId()), held(recipe, ingredients,
                    reservations));
            if (match != null) {
                matches.add(match);
            }
        }
        LocalDate soon = day.plusDays(stockService.warnDays());
        matches.sort(Comparator.comparingDouble((RecipeMatch match) -> -match.score()
                - (match.until() != null && !match.until().isAfter(soon) ? 0.1 : 0))
                .thenComparing(match -> match.recipe().getName(), String.CASE_INSENSITIVE_ORDER));
        return matches;
    }

    private Map<Long, Stored> leftoversByRecipe(LocalDate day) throws Exception {
        Map<Long, Stored> leftovers = new HashMap<>();
        leftovers(day).forEach(one -> leftovers.put(one.batch().getRecipe().getId(), one));
        return leftovers;
    }

    @Override
    @NoTx
    public List<Ingredient> ingredients(List<Share> recipes, LocalDate day) throws Exception {
        return ingredients(recipes, day, Map.of());
    }

    @Override
    @NoTx
    public List<Ingredient> ingredients(List<Share> recipes, LocalDate day, Map<String, Double> held) throws Exception {
        Map<String, Need> needs = new LinkedHashMap<>();
        Map<Long, Stored> leftovers = leftoversByRecipe(day, held);
        for (Share one : recipes) {
            collect(foodService.getIngredients(one.recipe()), one.share(), needs, leftovers, 0);
        }
        return against(needs, day, held, linkService.standIns());
    }

    @Override
    @NoTx
    public List<Ingredient> ingredientsOf(List<RecipeIngredient> rows, double share, LocalDate day, Map<String, Double> held,
                                          Map<String, List<Food>> alsoStandIn) throws Exception {
        Map<String, Need> needs = new LinkedHashMap<>();
        collect(rows, share, needs, leftoversByRecipe(day, held), 0);
        Map<String, List<Food>> standIns = new HashMap<>(linkService.standIns());
        alsoStandIn.forEach((food, others) -> standIns.merge(food, others, (known, more) -> {
            List<Food> all = new ArrayList<>(more);
            all.addAll(known);
            return all;
        }));
        return against(needs, day, held, standIns);
    }

    /** The stored recipes with what others leave of them. */
    private Map<Long, Stored> leftoversByRecipe(LocalDate day, Map<String, Double> held) throws Exception {
        Map<Long, Stored> leftovers = leftoversByRecipe(day);
        leftovers.replaceAll((recipe, one) -> one.left() == null ? one : new Stored(one.batch(),
                Math.max(0, one.left() - held.getOrDefault(one.batch().getUuid(), 0.0))));
        leftovers.values().removeIf(one -> one.left() != null && one.left() < 1);
        return leftovers;
    }

    private List<Ingredient> against(Map<String, Need> needs, LocalDate day, Map<String, Double> held,
                                     Map<String, List<Food>> standIns) throws Exception {
        AtHome home = atHome(day, held);
        List<Ingredient> ingredients = new ArrayList<>();
        for (Need need : needs.values()) {
            ingredients.add(ingredient(need, home, standIns));
        }
        return ingredients;
    }

    @Override
    @NoTx
    public List<Ingredient> missing(List<Share> recipes, LocalDate day) throws Exception {
        return ingredients(recipes, day).stream().filter(one -> one.have() != Have.HAVE).toList();
    }

    /** Adds what so much of the recipe takes; a recipe in it that is not at home cooked adds its own ingredients. */
    private void collect(List<RecipeIngredient> rows, double part, Map<String, Need> needs, Map<Long, Stored> leftovers,
                         int depth) throws Exception {
        for (RecipeIngredient ingredient : rows) {
            Food food = ingredient.getFood();
            if (food == null || isWater(food)) {
                continue;
            }
            Double amount = needed(ingredient);
            amount = amount == null ? null : Double.valueOf(amount * part);
            Stored left = food.isRecipe() ? leftovers.get(food.getId()) : null;
            boolean enough = left != null && (left.left() == null || amount == null || left.left() >= amount * ENOUGH);
            if (food.isRecipe() && !enough && depth < MAX_DEPTH) {
                Double whole = food.getFinalWeight() != null ? food.getFinalWeight() : food.getRawWeight();
                collect(foodService.getIngredients(food), amount == null || whole == null || whole <= 0 ? part : amount / whole,
                        needs, leftovers, depth + 1);
                continue;
            }
            Need need = needs.computeIfAbsent(food.sameUuid(), key -> new Need(food));
            need.add(amount);
            if (enough) {
                need.stored = left;
            }
        }
    }

    /** Grams, or units of a supplement; {@code null} when the recipe does not say. */
    private static Double needed(RecipeIngredient ingredient) {
        Food food = ingredient.getFood();
        if (ingredient.getAmount() != null) {
            try {
                Amounts.Resolved resolved = Amounts.resolve(food, ingredient.getAmount(), ingredient.getPortion());
                return food.isPerUnit() ? Double.valueOf(resolved.factor()) : resolved.grams();
            } catch (IllegalArgumentException e) {
                // a portion the food has no more
            }
        }
        return food.isPerUnit() ? null : ingredient.getGrams();
    }

    /** Water from the tap: nobody keeps it in an inventory. */
    private boolean isWater(Food food) throws Exception {
        if (food.isPerUnit() || food.isRecipe()) {
            return false;
        }
        Map<Nutrient, Double> values = foodService.getNutrients(food);
        return values.getOrDefault(Nutrient.WATER, 0.0) >= 99 && values.getOrDefault(Nutrient.ENERGY, 0.0) < 1;
    }

    private static Ingredient ingredient(Need need, AtHome home, Map<String, List<Food>> standIns) {
        if (need.stored != null) {
            return new Ingredient(need.food, need.amount, need.stored.left(), Have.HAVE, List.of(), null, need.stored.batch(),
                    List.of(), List.of());
        }
        List<Lot> lots = new ArrayList<>(home.of(need.food));
        Food standsFor = null;
        for (Food other : standIns.getOrDefault(need.food.sameUuid(), List.of())) {
            if (isEnough(lots, need.amount)) {
                break;
            }
            List<Lot> more = home.of(other);
            if (!more.isEmpty() && !lots.contains(more.getFirst())) {
                standsFor = standsFor == null ? more.getFirst().item().getFood() : standsFor;
                lots.addAll(more);
            }
        }
        List<Lot> spoiled = home.spoiled().getOrDefault(need.food.sameUuid(), List.of());
        Have have = isEnough(lots, need.amount) ? Have.HAVE : lots.isEmpty() ? Have.MISSING : Have.PARTLY;
        List<Lot> named = have == Have.HAVE ? List.of() : home.named().stream().filter(lot -> isNamed(lot, need.food)).toList();
        return new Ingredient(need.food, need.amount, lots.isEmpty() ? Double.valueOf(0) : available(lots), have,
                List.copyOf(lots), standsFor, null, named, spoiled);
    }

    /** What the lots weigh together, {@code null} when that of one is not known (a staple, a package of an unknown size). */
    private static Double available(List<Lot> lots) {
        double available = 0;
        for (Lot lot : lots) {
            Double measure = lot.measure();
            if (measure == null) {
                return null;
            }
            available += measure;
        }
        return available;
    }

    /** There is some and how much is not known counts as enough: what is not known is not called missing. */
    private static boolean isEnough(List<Lot> lots, Double needed) {
        Double available = available(lots);
        return !lots.isEmpty() && (available == null || needed == null || available >= needed * ENOUGH);
    }

    /** Whether a lot that is only a name may be the food: every word of the one is in the other. */
    private static boolean isNamed(Lot lot, Food food) {
        String name = lot.item().getName();
        if (ShopTexts.text(name).length() < 3) {
            return false;
        }
        String searched = searched(food) + " " + ShopTexts.text(String.join(" ", food.getAliases()));
        return hasWords(name, searched) || hasWords(food.getName(), ShopTexts.text(name))
                || food.getTranslatedNames().values().stream().anyMatch(other -> hasWords(other, ShopTexts.text(name)));
    }

    /** The other plans that need the same food, where there is not enough for both. */
    private static List<Held> held(Food recipe, List<Ingredient> ingredients, Map<String, List<Reservation>> reservations) {
        Set<Held> held = new LinkedHashSet<>();
        for (Ingredient one : ingredients) {
            Set<Held> others = new LinkedHashSet<>();
            double reserved = 0;
            for (Lot lot : one.lots()) {
                Double measure = StockService.measureOfOne(lot.item());
                for (Reservation by : reservations.getOrDefault(lot.item().getUuid(), List.of())) {
                    if (by.by().planned() == null || !by.by().food().getId().equals(recipe.getId())) {
                        reserved += measure == null ? 0 : by.amount() * measure;
                        others.add(by.by());
                    }
                }
            }
            if (one.needed() != null && one.available() != null && one.available() - reserved < one.needed() * ENOUGH) {
                held.addAll(others);
            }
        }
        return List.copyOf(held);
    }

    /** The recipe with how much of it there is, {@code null} when nothing is. */
    private static RecipeMatch match(Food recipe, List<Ingredient> ingredients, boolean stored, List<Held> held) {
        double count = 0;
        double weight = 0;
        double weighed = 0;
        LocalDate until = null;
        for (Ingredient one : ingredients) {
            double part = switch (one.have()) {
                case HAVE -> 1;
                case PARTLY -> one.available() / one.needed();
                case MISSING -> 0;
            };
            count += part;
            double grams = one.needed() == null || one.food().isPerUnit() ? 0 : one.needed();
            weight += grams;
            weighed += grams * part;
            for (Lot lot : one.lots()) {
                until = sooner(until, lot.item().getUntil());
            }
            until = one.stored() == null ? until : sooner(until, one.stored().getUseBy());
        }
        if (count <= 0) {
            return null;
        }
        double byCount = count / ingredients.size();
        return new RecipeMatch(recipe, List.copyOf(ingredients), weight <= 0 ? byCount : (byCount + weighed / weight) / 2,
                until, stored, held);
    }

    private static LocalDate sooner(LocalDate one, LocalDate other) {
        return one == null || other != null && other.isBefore(one) ? other : one;
    }

    @Override
    @NoTx
    public String cookableText(List<RecipeMatch> matches, int limit) throws Exception {
        if (matches.isEmpty()) {
            return "None of the user's recipes uses anything that is at home (or they have no recipes).";
        }
        StringBuilder text = new StringBuilder("The user's recipes against the inventory, the best match first. Ingredients "
                + "are matched by the same food, or what the user said stands for it; water is always there.\n");
        for (RecipeMatch match : matches.subList(0, Math.min(limit, matches.size()))) {
            text.append("- ").append(name(match.recipe())).append(": has ").append(match.count(Have.HAVE)).append(" of ")
                    .append(match.ingredients().size());
            if (match.until() != null) {
                text.append("; uses food that ends ").append(match.until());
            }
            if (match.stored()) {
                text.append("; some of it is stored cooked");
            }
            List<String> standIns = match.ingredients().stream().filter(one -> one.standsFor() != null)
                    .map(one -> one.standsFor().getName() + " for " + one.food().getName()).toList();
            if (!standIns.isEmpty()) {
                text.append("; as the user said, ").append(String.join(", ", standIns));
            }
            if (!match.held().isEmpty()) {
                text.append("; takes food that is planned for ").append(String.join(", ",
                        match.held().stream().map(StockAdvisorServiceImpl::plannedFor).distinct().toList()));
            }
            append(text, "; partly: ", match, Have.PARTLY);
            append(text, "; missing: ", match, Have.MISSING);
            text.append('\n');
        }
        if (matches.size() > limit) {
            text.append("(and ").append(matches.size() - limit).append(" that match less)\n");
        }
        return text.toString().strip();
    }

    private static void append(StringBuilder text, String label, RecipeMatch match, Have have) {
        List<String> names = new ArrayList<>();
        for (Ingredient one : match.ingredients()) {
            if (one.have() == have) {
                String unit = " " + measureUnit(one.food());
                names.add(one.food().getName() + " [food " + DiaryAssistantService.foodId(one.food()) + "]"
                        + (one.needed() == null ? "" : " " + (have == Have.PARTLY ? num(one.available()) + " of " : "")
                        + num(one.needed()) + unit));
            }
        }
        if (!names.isEmpty()) {
            text.append(label).append(String.join(", ", names));
        }
    }

    // --- the changes the model proposes ---

    @Override
    @NoTx
    public Lot lotOf(String number) throws Exception {
        String digits = number == null ? "" : number.replaceAll("[^0-9]", "");
        for (Lot lot : stockService.stock()) {
            if (String.valueOf(lot.item().getId()).equals(digits)) {
                return lot;
            }
        }
        throw new IllegalArgumentException("there is no item " + number + " in the inventory; `inventory` lists them with "
                + "their numbers (#12)");
    }

    private StockPlace placeOf(String name) throws Exception {
        List<StockPlace> places = placeService.places();
        String wanted = ShopTexts.text(name);
        for (StockPlace place : places) {
            if (!place.isWaiting() && ShopTexts.text(place.getName()).equals(wanted)) {
                return place;
            }
        }
        List<StockPlace> alike = places.stream().filter(place -> !place.isWaiting() && !wanted.isEmpty()
                && (ShopTexts.text(place.getName()).contains(wanted) || place.getKind() != null
                && isPlaceOf(place.getKind(), wanted))).toList();
        if (alike.size() == 1) {
            return alike.getFirst();
        }
        throw new IllegalArgumentException("there is no one place \"" + name + "\"; the user's places: " + String.join(", ",
                places.stream().filter(place -> !place.isWaiting()).map(StockPlace::getName).toList()));
    }

    private static StockUnit unitOf(String unit) {
        return isBlank(unit) ? null : switch (unit.strip().toLowerCase(Locale.ROOT)) {
            case "package", "packages", "pack" -> StockUnit.PACKAGE;
            case "gram", "grams", "g" -> StockUnit.GRAMS;
            case "piece", "pieces", "pcs" -> StockUnit.PIECE;
            case "staple" -> StockUnit.STAPLE;
            default -> throw new IllegalArgumentException("the unit is package, piece, gram or staple");
        };
    }

    private LocalDate dateOf(String date) throws Exception {
        if (isBlank(date)) {
            return null;
        }
        LocalDate day;
        try {
            day = LocalDate.parse(date.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("the date is YYYY-MM-DD, not " + date);
        }
        LocalDate today = stockService.today();
        if (day.isBefore(today.minusDays(DATE_PAST)) || day.isAfter(today.plusDays(DATE_AHEAD))) {
            throw new IllegalArgumentException(day + " is no likely date");
        }
        return day;
    }

    private static StockDateKind kindOf(LocalDate until, String kind) {
        if (until == null) {
            return null;
        }
        return isBlank(kind) ? StockDateKind.ESTIMATED : switch (kind.strip().toLowerCase(Locale.ROOT)) {
            case "use_by" -> StockDateKind.USE_BY;
            case "best_before" -> StockDateKind.BEST_BEFORE;
            case "estimated" -> StockDateKind.ESTIMATED;
            default -> throw new IllegalArgumentException("the kind of the date is use_by, best_before or estimated");
        };
    }

    private static Double checked(Double amount) {
        if (amount != null && !(amount > 0 && amount < 1_000_000)) {
            throw new IllegalArgumentException("the amount is more than 0");
        }
        return amount;
    }

    @Override
    @NoTx
    public StockProposal proposeAdd(Food food, String name, Double amount, String unit, Double size, String place,
                                    String until, String dateKind) throws Exception {
        if (food == null && isBlank(name)) {
            throw new IllegalArgumentException("give the food's id, or a name when no food fits");
        }
        if (food != null && food.isRecipe()) {
            throw new IllegalArgumentException("a cooked recipe is stored on its own page in nomd, not added here");
        }
        LocalDate day = dateOf(until);
        return new StockProposal(StockProposalKind.ADD, null, food, food == null ? name.strip() : null, unitOf(unit),
                checked(amount), checked(size), isBlank(place) ? null : placeOf(place), day, kindOf(day, dateKind), null, false);
    }

    @Override
    @NoTx
    public StockProposal proposeTake(String item, Double amount, String reason) throws Exception {
        Lot lot = lotOf(item);
        StockTakeReason why = switch (reason == null ? "" : reason.strip().toLowerCase(Locale.ROOT)) {
            case "thrown_away" -> StockTakeReason.THROWN_AWAY;
            case "ran_out" -> StockTakeReason.RAN_OUT;
            case "eaten" -> StockTakeReason.EATEN;
            default -> throw new IllegalArgumentException("the reason is thrown_away, ran_out or eaten");
        };
        if (lot.item().isStaple() && why == StockTakeReason.EATEN) {
            throw new IllegalArgumentException("a staple has no amount to eat from; when there is none left, it ran_out");
        }
        Double taken = why == StockTakeReason.RAN_OUT || lot.item().isStaple() ? null : checked(amount);
        if (taken != null && taken > lot.left() + StockService.NOTHING) {
            throw new IllegalArgumentException("there is only " + amount(lot.item(), lot.left())
                    + "; the amount counts what the item counts (packages, pieces or grams)");
        }
        return new StockProposal(StockProposalKind.TAKE, lot.item(), null, null, null, taken, null, null, null, null, why,
                false);
    }

    @Override
    @NoTx
    public StockProposal proposeMove(String item, String place, Double amount, Boolean frozen, String until,
                                     String dateKind) throws Exception {
        Lot lot = lotOf(item);
        StockPlace target = placeOf(place);
        Double moved = lot.item().isStaple() ? null : checked(amount);
        if (moved != null && moved > lot.left() + StockService.NOTHING) {
            throw new IllegalArgumentException("there is only " + amount(lot.item(), lot.left())
                    + "; the amount counts what the item counts (packages, pieces or grams)");
        }
        LocalDate day = dateOf(until);
        return new StockProposal(StockProposalKind.MOVE, lot.item(), null, null, null, moved, null, target, day,
                kindOf(day, dateKind), null, Boolean.TRUE.equals(frozen) && target.getKind() == StoragePlace.FREEZER);
    }

    /** The key of the recipe's portion of the name or key, {@code null} for the whole recipe. */
    private String portionOf(Food recipe, String portion) {
        if (isBlank(portion)) {
            return null;
        }
        List<Portion> portions = cookingService.portions(recipe);
        return portions.stream().filter(one -> portion.strip().equals(one.key())
                || portion.strip().equalsIgnoreCase(one.name())).map(Portion::key).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("the recipe has no portion \"" + portion
                        + "\" of a known size; it has: " + String.join(", ", portions.stream().map(Portion::name).toList())
                        + ". Leave the portion out for the whole recipe"));
    }

    @Override
    @NoTx
    public StockProposal proposeCooked(Food recipe, Double amount, String portion, Boolean store) throws Exception {
        if (recipe == null || !recipe.isRecipe() || recipe.isShared()) {
            throw new IllegalArgumentException("only the user's own recipes are cooked: give a recipe's food id");
        }
        String key = portionOf(recipe, portion);
        double share = cookingService.share(recipe, amount, key);
        return StockProposal.cooked(recipe, share, Boolean.TRUE.equals(store), cookingService.plan(recipe, share, null));
    }

    @Override
    @NoTx
    public StockProposal proposeBuy(Food food, String name, Double amount, String unit, Double size) throws Exception {
        if (food == null && isBlank(name)) {
            throw new IllegalArgumentException("give the food's id, or a name when no food fits");
        }
        if (food != null && food.isRecipe()) {
            throw new IllegalArgumentException("a recipe is not bought: plan it with plan_recipe, and what it lacks is on the "
                    + "shopping list");
        }
        StockUnit counted = unitOf(unit);
        if (counted == StockUnit.STAPLE) {
            counted = null;
        }
        return StockProposal.buy(food, food == null ? name.strip() : null, counted, checked(amount), checked(size));
    }

    @Override
    @NoTx
    public StockProposal proposePlan(Food recipe, Double amount, String portion, String day, Boolean shopping)
            throws Exception {
        if (recipe == null || !recipe.isRecipe() || recipe.isShared()) {
            throw new IllegalArgumentException("only the user's own recipes are planned: give a recipe's food id");
        }
        double share = cookingService.share(recipe, amount, portionOf(recipe, portion));
        LocalDate on = null;
        if (!isBlank(day)) {
            try {
                on = LocalDate.parse(day.strip());
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("the day is YYYY-MM-DD, not " + day);
            }
            LocalDate today = stockService.today();
            if (on.isBefore(today) || on.isAfter(today.plusDays(RecipePlanService.MAX_AHEAD))) {
                throw new IllegalArgumentException(on + " is over or too far ahead: today is " + today);
            }
        }
        Map<String, Double> held = new HashMap<>();
        planService.reservations().forEach((lot, by) -> held.put(lot, by.stream().mapToDouble(Reservation::amount).sum()));
        return StockProposal.planned(recipe, share, on, !Boolean.FALSE.equals(shopping),
                cookingService.plan(recipe, share, on, held));
    }

    /** "2 × 500 g", "300 g", "6 pieces"; empty without an amount. */
    private static String amount(Food food, StockUnit unit, Double amount, Double size) {
        if (amount == null) {
            return "";
        }
        StockItem item = new StockItem();
        item.setFood(food);
        item.setUnit(unit == null ? StockUnit.PACKAGE : unit);
        item.setSize(size);
        return amount(item, amount);
    }

    @Override
    @NoTx
    public String shoppingText() throws Exception {
        StringBuilder toBuy = new StringBuilder();
        StringBuilder ticked = new StringBuilder();
        for (ShoppingListService.Row row : listService.rows()) {
            ShoppingItem item = row.item();
            String amount = amount(item.getFood(), item.getUnit(), item.getAmount(), item.getSize());
            StringBuilder line = new StringBuilder("- ").append(item.getFood() == null ? item.getText() : name(item.getFood()));
            if (!amount.isEmpty()) {
                line.append(": ").append(amount);
            }
            if (!row.plans().isEmpty()) {
                line.append("; for ").append(String.join(", ", row.plans().stream()
                        .map(planned -> planned.getRecipe().getName()).toList()));
            }
            (row.isTicked() ? ticked : toBuy).append(line).append('\n');
        }
        StringBuilder planned = new StringBuilder();
        LocalDate today = stockService.today();
        for (Held one : planService.held()) {
            if (one.planned() != null) {
                planned.append(planned(one.planned())).append(planText(one.plan())).append('\n');
            }
        }
        for (PlannedRecipe one : planService.open()) {
            if (one.isPast(today)) {
                planned.append(planned(one)).append("; its day is over and it was not marked as cooked: it reserves nothing\n");
            }
        }
        StringBuilder offers = new StringBuilder();
        for (ShoppingListService.Offer offer : listService.offers(USED_UP)) {
            offers.append("- ").append(name(offer.item())).append(offer.low() ? "; running low\n" : "\n");
        }
        StringBuilder text = new StringBuilder(toBuy.isEmpty() ? "Nothing is to be bought: the shopping list is empty.\n"
                : "The shopping list. What planned recipes lack is on it by itself.\n");
        section(text, "To buy", toBuy);
        section(text, "In the basket already", ticked);
        section(text, "Recipes planned to cook", planned);
        section(text, "Ran out or runs low, not on the list", offers);
        return text.toString().strip();
    }

    private String planned(PlannedRecipe one) throws Exception {
        return "- " + (one.getDay() == null ? "some day" : one.getDay()) + ": " + name(one.getRecipe()) + ", "
                + num(planService.share(one)) + " × the whole recipe";
    }

    /** What cooking takes and lacks, for the model. */
    private static String planText(CookingService.Plan plan) {
        List<String> takes = new ArrayList<>();
        List<String> lacks = new ArrayList<>();
        for (CookingService.Line line : plan.lines()) {
            Ingredient one = line.ingredient();
            String unit = " " + measureUnit(one.food());
            for (CookingService.Take take : line.takes()) {
                takes.add(take.lot().item().getLabel() + " " + (take.measure() == null ? amount(take.lot().item(), take.amount())
                        : num(take.measure()) + unit));
            }
            if (line.leftover() != null) {
                takes.add(one.food().getName() + " " + num(line.leftover()) + " g (cooked before)");
            }
            if (one.have() != Have.HAVE) {
                lacks.add(one.food().getName() + (one.lacking() == null ? "" : " " + num(one.lacking()) + unit));
            }
        }
        return "; takes " + (takes.isEmpty() ? "nothing" : String.join(", ", takes))
                + (lacks.isEmpty() ? "" : "; not there: " + String.join(", ", lacks));
    }

    @Override
    @NoTx
    public String proposalText(StockProposal proposal) throws Exception {
        StockItem item = proposal.item();
        String date = proposal.until() == null || proposal.dateKind() == null ? "" : ", " + switch (proposal.dateKind()) {
            case USE_BY -> "use by ";
            case BEST_BEFORE -> "best before ";
            case ESTIMATED -> "estimated good until ";
        } + proposal.until();
        String some = item == null || proposal.amount() == null ? "all" : amount(item, proposal.amount());
        return switch (proposal.kind()) {
            case ADD -> "add " + (proposal.amount() == null ? "" : num(proposal.amount()) + " "
                    + (proposal.unit() == null ? "" : proposal.unit().name().toLowerCase(Locale.ROOT) + " of "))
                    + (proposal.food() == null ? proposal.name() + " (a name only)" : name(proposal.food()))
                    + (proposal.size() == null ? "" : ", " + num(proposal.size()) + " g each") + ", "
                    + (proposal.place() == null ? "to be put away" : "to " + proposal.place().getName()) + date;
            case TAKE -> switch (proposal.reason()) {
                case THROWN_AWAY -> "throw away " + some + " of #" + item.getId() + " " + item.getLabel();
                case RAN_OUT -> item.getLabel() + " ran out: every item of it is emptied";
                case EATEN -> some + " of #" + item.getId() + " " + item.getLabel() + " eaten without logging it";
            };
            case COOK -> "cooked " + name(proposal.food()) + ", " + num(proposal.amount()) + " × the whole recipe"
                    + (proposal.plan() == null ? "" : planText(proposal.plan()))
                    + (proposal.store() ? "; what was cooked is stored" : "");
            case BUY -> "put on the shopping list: " + (proposal.food() == null ? proposal.name() : name(proposal.food()))
                    + (proposal.amount() == null ? "" : ", " + amount(proposal.food(), proposal.unit(), proposal.amount(),
                    proposal.size()));
            case PLAN -> "plan to cook " + name(proposal.food()) + (proposal.until() == null ? " some day"
                    : " on " + proposal.until()) + ", " + num(proposal.amount()) + " × the whole recipe"
                    + (proposal.plan() == null ? "" : planText(proposal.plan()))
                    + (proposal.store() ? "; what is missing goes on the shopping list" : "");
            case MOVE -> "move " + some + " of #" + item.getId() + " " + item.getLabel() + " to "
                    + proposal.place().getName() + (proposal.frozen() ? ", frozen now" : "") + date;
        };
    }

    @Override
    @CommonTx
    public List<Lot> apply(List<StockProposal> proposals) throws Exception {
        List<Lot> done = new ArrayList<>();
        for (StockProposal one : proposals) {
            if (one.kind() == StockProposalKind.COOK) {
                for (StockService.Taken taken : cookingService.cook(one.food(),
                        CookingService.Request.of(one.amount() == null ? 1 : one.amount(), one.store())).taken()) {
                    done.add(stockService.lot(taken.item().getUuid()));
                }
                continue;
            }
            if (one.kind() == StockProposalKind.BUY) {
                listService.add(new ShoppingListService.NewItem(one.food(), one.name(), one.unit(), one.amount(), one.size(),
                        null, null, null));
                continue;
            }
            if (one.kind() == StockProposalKind.PLAN) {
                planService.plan(one.food(), new RecipePlanService.Wish(one.amount(), null, one.until(), one.store()), null);
                continue;
            }
            done.add(switch (one.kind()) {
                case ADD -> stockService.add(new StockService.NewLot(one.food(), one.name(), null, one.unit(), one.amount(),
                        one.size(), null, one.place(), one.until(), one.dateKind(), null, null, null, null, null, null, null,
                        null));
                case TAKE -> switch (one.reason()) {
                    case THROWN_AWAY -> stockService.throwAway(one.item(), one.amount());
                    case RAN_OUT -> stockService.ranOut(one.item());
                    case EATEN -> stockService.take(one.item(), one.amount() != null ? one.amount()
                            : stockService.lot(one.item().getUuid()).left());
                };
                case MOVE -> move(one);
                case COOK, BUY, PLAN -> throw new IllegalStateException();
            });
        }
        return done;
    }

    private Lot move(StockProposal proposal) throws Exception {
        Lot now = stockService.lot(proposal.item().getUuid());
        if (now.item().isWaiting()) {
            return stockService.putAway(now.item(), proposal.place(), proposal.amount(), proposal.until(), proposal.dateKind(),
                    proposal.frozen());
        }
        Lot moved = stockService.move(now.item(), proposal.place(), proposal.amount(), proposal.frozen());
        return proposal.until() == null ? moved : stockService.setDate(moved.item(), proposal.until(), proposal.dateKind(),
                moved.item().getOpenDays());
    }
}
