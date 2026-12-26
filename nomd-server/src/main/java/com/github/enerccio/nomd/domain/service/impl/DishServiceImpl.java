package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.planner.DishLine;
import com.github.enerccio.nomd.domain.planner.DishOrigin;
import com.github.enerccio.nomd.domain.planner.DishStandIn;
import com.github.enerccio.nomd.domain.planner.DishState;
import com.github.enerccio.nomd.domain.planner.PlannedDish;
import com.github.enerccio.nomd.domain.service.*;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Have;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.loc.NM_L;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

public class DishServiceImpl implements DishService {

    private static final int MAX_NAME = 200;
    private static final int MAX_STEPS = 8000;
    private static final int MAX_LINES = 60;
    private static final double MAX_SERVINGS = 200;

    @Autowired
    private User currentUser;

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockAdvisorService advisorService;

    @Autowired
    private StockLinkService linkService;

    @Autowired
    private CookingService cookingService;

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private RecipeChatService chatService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private DiaryEntryService entryService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private EnergyProfileService profileService;

    // --- the foods ---

    @Override
    @CommonTxReadOnly
    public Food food(String id) throws Exception {
        if (StringUtils.isBlank(id)) {
            return null;
        }
        int colon = id.indexOf(':');
        if (colon <= 0) {
            return foodService.findVisible(id);
        }
        Food food = foodService.findReference(id.substring(0, colon), id.substring(colon + 1));
        Food version = foodService.versionOf(food);
        if (version != null) {
            return version;
        }
        if (food != null && food.getId() == null) {
            // the food at home is compared by it
            food.setUuid(id);
        }
        return food;
    }

    /** The user's own recipe, or why it is not one. */
    private Food own(String uuid) throws Exception {
        Food recipe = foodService.findVisible(uuid);
        if (recipe == null || !recipe.isRecipe() || recipe.isShared()
                || !recipe.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("only one of the user's own recipes can be the dish's recipe");
        }
        return recipe;
    }

    /** The ingredients as rows of a recipe; a food nobody has is new, by its name. */
    private List<RecipeIngredient> rows(PlannedDish dish) throws Exception {
        if (dish.isAsItIs()) {
            return foodService.getIngredients(own(dish.recipe()));
        }
        List<RecipeIngredient> rows = new ArrayList<>();
        Map<String, Food> unknown = new HashMap<>();
        for (DishLine line : dish.ingredients()) {
            Food food;
            if (line.food() == null) {
                food = unknown.computeIfAbsent(line.name().toLowerCase(Locale.ROOT), key -> {
                    Food made = new Food();
                    made.setName(line.name());
                    made.setKind(FoodKind.FOOD);
                    made.setUuid("new:" + key);
                    return made;
                });
            } else {
                food = food(line.food());
                if (food == null) {
                    throw new IllegalArgumentException("there is no food " + line.food() + " any more");
                }
            }
            RecipeIngredient row = new RecipeIngredient();
            row.setFood(food);
            row.setAmount(line.amount());
            row.setPortion(line.portion());
            row.setPosition(rows.size());
            rows.add(row);
        }
        return rows;
    }

    // --- checking ---

    private static String clean(String text, int max) {
        return StringUtils.isBlank(text) ? null : StringUtils.left(text.strip(), max);
    }

    @Override
    @CommonTxReadOnly
    public PlannedDish check(PlannedDish dish) throws Exception {
        Food own = dish.recipe() == null ? null : own(dish.recipe());
        String name = clean(dish.name(), MAX_NAME);
        name = name == null && own != null ? own.getName() : name;
        if (name == null) {
            throw new IllegalArgumentException("the dish has no name");
        }
        List<DishLine> lines = dish.ingredients();
        if (lines == null && own == null) {
            throw new IllegalArgumentException("the ingredients are missing (or the user's recipe)");
        }
        if (lines != null && (lines.isEmpty() || lines.size() > MAX_LINES)) {
            throw new IllegalArgumentException("a recipe has 1 to " + MAX_LINES + " ingredients");
        }
        Double servings = dish.servings();
        if (dish.isAsItIs()) {
            Portion portion = portionOf(own);
            servings = portion == null ? null : portion.servings();
        } else if (servings == null && own != null && portionOf(own) != null) {
            servings = portionOf(own).servings();
        } else if (servings == null) {
            throw new IllegalArgumentException("say how many portions the whole recipe makes (servings)");
        }
        if (servings != null && !(servings > 0 && servings <= MAX_SERVINGS)) {
            throw new IllegalArgumentException("servings is the number of portions the whole recipe makes");
        }
        Double portions = dish.portions() == null ? servings == null ? Double.valueOf(1) : servings : dish.portions();
        if (!(portions > 0) || portions / (servings == null ? 1 : servings) > CookingService.MAX_SHARE) {
            throw new IllegalArgumentException("portions is how many portions are cooked");
        }
        if (dish.day() != null) {
            LocalDate on;
            try {
                on = LocalDate.parse(dish.day());
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("the day is YYYY-MM-DD, not " + dish.day());
            }
            LocalDate today = stockService.today();
            if (on.isBefore(today) || on.isAfter(today.plusDays(RecipePlanService.MAX_AHEAD))) {
                throw new IllegalArgumentException(on + " is over or too far ahead: today is " + today);
            }
        }
        String steps = clean(dish.steps(), MAX_STEPS);
        if (own == null && steps == null) {
            throw new IllegalArgumentException("the steps are missing");
        }
        if (dish.origin() == DishOrigin.WEB && StringUtils.isBlank(dish.source())) {
            throw new IllegalArgumentException("the page the recipe was read from is missing (source)");
        }
        PlannedDish checked = new PlannedDish(dish.number(), dish.key(), dish.state(), name, dish.recipe(), lines, servings,
                steps, dish.source(), dish.origin(), portions, dish.day(), dish.standIns(), dish.saved(), dish.planned());
        Set<String> foods = new HashSet<>();
        for (RecipeIngredient row : rows(checked)) {
            Food food = row.getFood();
            if (own != null && own.getId().equals(food.getId())) {
                throw new IllegalArgumentException("a recipe can't be its own ingredient");
            }
            if (!checked.isAsItIs()) {
                if (row.getAmount() == null || !(row.getAmount() > 0)) {
                    throw new IllegalArgumentException("the amount of " + food.getName() + " is missing");
                }
                Amounts.resolve(food, row.getAmount(), row.getPortion());
            }
            foods.add(food.sameUuid());
        }
        List<DishStandIn> standing = new ArrayList<>();
        for (StandIn one : standIns(checked)) {
            if (one.ingredient() == null || !foods.contains(one.ingredient().sameUuid())) {
                throw new IllegalArgumentException("what stands for an ingredient names an ingredient of the dish");
            }
            if (one.lot() == null || one.lot().item().getFood() == null) {
                throw new IllegalArgumentException("only an item at home with a food (one with a food id) stands for "
                        + one.ingredient().getName());
            }
            if (!one.ingredient().sameUuid().equals(one.lot().item().getFood().sameUuid())) {
                standing.add(one.standIn());
            }
        }
        return checked.with(standing);
    }

    /** The recipe's portion by count, by which it is planned. */
    private Portion portionOf(Food recipe) {
        return cookingService.portions(recipe).stream().filter(Portion::isByCount).findFirst().orElse(null);
    }

    private List<StandIn> standIns(PlannedDish dish) throws Exception {
        List<StandIn> found = new ArrayList<>();
        for (DishStandIn one : dish.standIns()) {
            StockItem item = stockService.findForUser(one.item());
            // removed since: no lot
            found.add(new StandIn(one, food(one.food()), item == null || item.isDeleted() ? null
                    : stockService.lot(one.item())));
        }
        return found;
    }

    // --- the card ---

    private LocalDate dayOf(PlannedDish dish) throws Exception {
        LocalDate day = dish.day() == null ? null : LocalDate.parse(dish.day());
        LocalDate today = stockService.today();
        return day != null && day.isBefore(today) ? today : day;
    }

    private static double share(PlannedDish dish) {
        return dish.portions() / (dish.servings() == null ? 1 : dish.servings());
    }

    @Override
    @CommonTxReadOnly
    public Card card(PlannedDish dish) throws Exception {
        List<RecipeIngredient> rows = rows(dish);
        LocalDate day = dayOf(dish);
        LocalDate on = day == null ? stockService.today() : day;
        List<StandIn> standIns = standIns(dish);
        Map<String, List<Food>> also = new HashMap<>();
        for (StandIn one : standIns) {
            if (one.standIn().accepted() && one.lot() != null && one.ingredient() != null
                    && one.lot().item().getFood() != null) {
                also.computeIfAbsent(one.ingredient().sameUuid(), key -> new ArrayList<>()).add(one.lot().item().getFood());
            }
        }
        Map<String, Double> held = new HashMap<>();
        planService.reservations().forEach((lot, by) -> held.put(lot,
                by.stream().mapToDouble(RecipePlanService.Reservation::amount).sum()));
        List<Ingredient> stock = advisorService.ingredientsOf(rows, share(dish), on, held, also);

        double servings = dish.servings() == null ? 1 : dish.servings();
        Map<Nutrient, Double> portion = new EnumMap<>(Nutrient.class);
        Map<String, Food> unknown = new LinkedHashMap<>();
        for (RecipeIngredient row : rows) {
            Map<Nutrient, Double> values = foodService.getNutrients(row.getFood());
            if (!values.containsKey(Nutrient.ENERGY) && !isSaltOrWater(values)) {
                unknown.put(row.getFood().sameUuid(), row.getFood());
            }
            double factor = factor(row);
            values.forEach((nutrient, value) -> portion.merge(nutrient, value * factor / servings, Double::sum));
        }
        double burned = exerciseService.findDays(on, on).stream().mapToDouble(Exercise::getEnergy).sum();
        Double budget = dayService.budget(on, burned, profileService.profile());
        Double left = budget == null ? null : budget - entryService.totals(on, on).getOrDefault(Nutrient.ENERGY, 0.0)
                - portion.getOrDefault(Nutrient.ENERGY, 0.0);
        String recipe = dish.saved() != null ? dish.saved() : dish.recipe();
        return new Card(dish, recipe == null ? null : foodService.findVisible(recipe), rows, stock, standIns, portion,
                List.copyOf(unknown.values()), day, left);
    }

    /** Whether it can't have calories, though its database does not say so: next to all of it is water and minerals. */
    private static boolean isSaltOrWater(Map<Nutrient, Double> values) {
        return values.getOrDefault(Nutrient.WATER, 0.0) + values.getOrDefault(Nutrient.ASH, 0.0) >= 99
                || values.getOrDefault(Nutrient.SODIUM, 0.0) >= 35_000;
    }

    private static double factor(RecipeIngredient row) {
        try {
            return row.getAmount() == null ? 0 : Amounts.resolve(row.getFood(), row.getAmount(), row.getPortion()).factor();
        } catch (IllegalArgumentException e) {
            return row.getGrams() == null ? 0 : row.getGrams() / 100;
        }
    }

    private static String num(double value) {
        return String.format(Locale.ROOT, Math.abs(value) >= 10 || value == Math.rint(value) ? "%.0f" : "%.1f", value);
    }

    private static String amount(Food food, Double value) {
        return value == null ? "" : " " + num(value) + (food.isPerUnit() ? " units" : " g");
    }

    @Override
    @CommonTxReadOnly
    public String text(Card card) throws Exception {
        PlannedDish dish = card.dish();
        StringBuilder text = new StringBuilder("Dish ").append(dish.number()).append(", ").append(dish.name()).append(": ")
                .append(num(dish.portions())).append(dish.servings() == null ? " × the whole recipe" : " portions")
                .append(", ").append(card.day() == null ? "some day" : card.day()).append('\n');
        text.append(dish.servings() == null ? "The whole: " : "A portion: ")
                .append(num(card.portion().getOrDefault(Nutrient.ENERGY, 0.0))).append(" kcal, protein ")
                .append(num(card.portion().getOrDefault(Nutrient.PROTEIN, 0.0))).append(" g, carbohydrates ")
                .append(num(card.portion().getOrDefault(Nutrient.CARBS, 0.0))).append(" g, fat ")
                .append(num(card.portion().getOrDefault(Nutrient.FAT, 0.0))).append(" g");
        if (card.left() != null) {
            text.append(card.left() >= 0 ? "; it leaves " + num(card.left()) + " kcal of the day's budget"
                    : "; that is " + num(-card.left()) + " kcal OVER the day's budget");
        }
        text.append('\n');
        List<String> home = new ArrayList<>();
        List<String> buy = new ArrayList<>();
        List<String> maybe = new ArrayList<>();
        List<String> spoiled = new ArrayList<>();
        for (Ingredient one : card.stock()) {
            String name = one.food().getName();
            if (one.have() != Have.MISSING) {
                home.add(name + amount(one.food(), one.have() == Have.HAVE ? one.needed() : one.available()));
            }
            if (one.have() != Have.HAVE) {
                buy.add(name + amount(one.food(), one.lacking()));
            }
            one.named().forEach(lot -> maybe.add("\"" + lot.item().getName() + "\" may be " + name));
            if (!one.spoiled().isEmpty() && one.have() != Have.HAVE) {
                spoiled.add(name);
            }
        }
        text.append("At home: ").append(home.isEmpty() ? "nothing of it" : String.join(", ", home)).append('\n');
        text.append("To buy: ").append(buy.isEmpty() ? "nothing" : String.join(", ", buy)).append('\n');
        if (!maybe.isEmpty()) {
            text.append("At home only by name: ").append(String.join(", ", maybe)).append('\n');
        }
        if (!spoiled.isEmpty()) {
            text.append("At home but spoiled: ").append(String.join(", ", spoiled)).append('\n');
        }
        if (!card.unknown().isEmpty()) {
            text.append("Without nutrient values, so the portion is more than that (say so): ")
                    .append(String.join(", ", card.unknown().stream().map(Food::getName).toList())).append('\n');
        }
        return text.toString().strip();
    }

    // --- saving ---

    private String notes(PlannedDish dish, Food base) {
        StringBuilder notes = new StringBuilder(dish.steps() != null ? dish.steps()
                : base == null || base.getNotes() == null ? "" : base.getNotes().strip());
        StringBuilder more = new StringBuilder();
        for (DishLine line : dish.ingredients()) {
            if (line.insteadOf() != null) {
                String name = line.name();
                try {
                    Food food = food(line.food());
                    name = food == null ? name : food.displayName(loc.getCurrentLanguage().code());
                } catch (Exception e) {
                    // its own name is as good
                }
                more.append('\n').append(loc.getValue(NM_L.MSG_INSTEAD_OF).formatted(name, line.insteadOf()));
                if (line.effect() != null) {
                    more.append(": ").append(line.effect());
                }
            }
        }
        if (dish.origin() == DishOrigin.MODEL) {
            more.append('\n').append(loc.getValue(NM_L.MSG_RECIPE_BY_MODEL));
        }
        return (more.isEmpty() ? notes : notes.append(notes.isEmpty() ? "" : "\n").append(more)).toString().strip();
    }

    @Override
    @CommonTx
    public Food save(PlannedDish asked) throws Exception {
        PlannedDish dish = check(asked);
        if (dish.isAsItIs()) {
            return own(dish.recipe());
        }
        Food base = dish.recipe() == null ? null : own(dish.recipe());
        Food recipe = new Food();
        recipe.setName(dish.name());
        recipe.setKind(FoodKind.RECIPE);
        String notes = notes(dish, base);
        recipe.setNotes(notes.isEmpty() ? null : notes);
        recipe.setSourceUrl(dish.source() != null ? dish.source() : base == null ? null : base.getSourceUrl());
        if (base != null) {
            recipe.setCopiedFrom(base.getUuid());
            recipe.setCategory(base.getCategory());
        }
        recipe.setPortions(List.of(new Portion("p-" + UUID.randomUUID().toString().substring(0, 8),
                loc.getValue(NM_L.LABEL_ONE_PORTION), null, dish.servings())));
        List<RecipeIngredient> rows = rows(dish);
        Map<String, Food> made = new HashMap<>();
        for (RecipeIngredient row : rows) {
            Food food = row.getFood();
            if (food.getId() == null && food.getSourceId() == null) {
                Food known = made.get(food.getUuid());
                if (known == null) {
                    // nobody knows its values, and nobody makes them up
                    Food fresh = new Food();
                    fresh.setName(food.getName());
                    fresh.setKind(FoodKind.FOOD);
                    known = foodEditService.save(fresh, null).food();
                    made.put(food.getUuid(), known);
                }
                row.setFood(known);
            }
        }
        return foodEditService.saveRecipe(recipe, rows).food();
    }

    @Override
    @CommonTx
    public PlannedDish confirm(String chat, int number, boolean plan, boolean shopping) throws Exception {
        RecipeChat conversation = chatService.planner(chat);
        List<PlannedDish> dishes = new ArrayList<>(conversation.getDishes());
        int at = -1;
        for (int i = 0; i < dishes.size(); i++) {
            at = dishes.get(i).number() == number ? i : at;
        }
        if (at < 0 || dishes.get(at).state() == DishState.DROPPED) {
            throw new IllegalArgumentException("No dish " + number);
        }
        PlannedDish dish = dishes.get(at);
        if (dish.state() == DishState.CONFIRMED) {
            return dish;
        }
        if (dish.isAsItIs() && !plan) {
            throw new IllegalArgumentException(loc.getValue(NM_L.ERROR_NOTHING_TO_CONFIRM));
        }
        LocalDate day = dayOf(dish);
        dish = dish.cookedAs(dish.portions(), day == null ? null : day.toString());
        // an item eaten up since is no reason to refuse the dish
        List<StandIn> standing = standIns(dish).stream().filter(one -> one.standIn().accepted() && one.lot() != null
                && one.lot().item().getFood() != null && one.ingredient() != null).toList();
        dish = dish.with(standing.stream().map(StandIn::standIn).toList());
        Food recipe = save(dish);
        for (StandIn one : standing) {
            linkService.standFor(foodService.cache(one.ingredient()), one.lot().item().getFood());
        }
        String planned = null;
        if (plan) {
            Portion portion = dish.servings() == null ? null : portionOf(recipe);
            planned = planService.plan(recipe, new RecipePlanService.Wish(portion == null && dish.servings() != null
                    ? Double.valueOf(share(dish)) : dish.portions(), portion == null ? null : portion.key(), day, shopping),
                    dish.key()).getUuid();
        }
        PlannedDish confirmed = dish.confirmed(recipe.getUuid(), planned);
        dishes.set(at, confirmed);
        conversation.setDishes(dishes);
        chatService.save(conversation);
        return confirmed;
    }
}
