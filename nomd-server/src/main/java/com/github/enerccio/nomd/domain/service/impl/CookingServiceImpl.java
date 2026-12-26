package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.repository.CookingRepository;
import com.github.enerccio.nomd.domain.repository.PlannedRecipeRepository;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CookingServiceImpl extends ExtendableServiceImpl<Cooking, CookingRepository> implements CookingService {

    /** How many days after its day a plan is still the one that is cooked. */
    private static final int OVERDUE = 7;

    @Autowired
    private PlannedRecipeRepository planRepository;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockAdvisorService advisorService;

    @Autowired
    private StockLinkService linkService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private FoodService foodService;

    /** The user's own recipe as stored now. */
    private Food own(Food recipe) throws Exception {
        Food current = recipe == null || recipe.getId() == null ? null : foodService.find(recipe.getId());
        if (current == null || !current.isRecipe() || current.isShared() || current.isDeleted()
                || !current.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Only the user's own recipes are cooked");
        }
        return current;
    }

    // --- how much ---

    /** Which part of the whole recipe one of the portion is, {@code null} when that is not known. */
    private static Double shareOf(Food recipe, Portion portion) {
        if (portion.isByCount()) {
            return 1 / portion.servings();
        }
        Double whole = recipe.getFinalWeight();
        return portion.grams() == null || portion.grams() <= 0 || whole == null || whole <= 0 ? null
                : portion.grams() / whole;
    }

    @Override
    @NoTx
    public List<Portion> portions(Food recipe) {
        return recipe.getPortions().stream().filter(portion -> shareOf(recipe, portion) != null).toList();
    }

    @Override
    @NoTx
    public double share(Food recipe, Double amount, String portion) {
        double count = amount == null ? 1 : amount;
        Double one = 1.0;
        if (portion != null && !portion.isBlank()) {
            Portion found = recipe.getPortion(portion);
            one = found == null ? null : shareOf(recipe, found);
            if (one == null) {
                throw new IllegalArgumentException("How much of the recipe the portion is, is not known");
            }
        }
        double share = count * one;
        if (!(share > 0) || share > MAX_SHARE) {
            throw new IllegalArgumentException("Not an amount to cook: " + amount);
        }
        return share;
    }

    // --- what it takes ---

    @Override
    @CommonTxReadOnly
    public Plan plan(Food recipe, double share, LocalDate day) throws Exception {
        return plan(recipe, share, day, Map.of());
    }

    @Override
    @CommonTxReadOnly
    public Plan plan(Food recipe, double share, LocalDate day, Map<String, Double> held) throws Exception {
        Food current = own(recipe);
        List<Line> lines = new ArrayList<>();
        // two ingredients may take of the same lot: what stands for one of them
        Map<String, Double> left = new HashMap<>();
        for (Ingredient ingredient : advisorService.ingredients(List.of(new StockAdvisorService.Share(current, share)),
                day == null ? stockService.today() : day, held)) {
            lines.add(line(ingredient, left));
        }
        Double weight = current.getFinalWeight();
        return new Plan(current, share, weight == null ? null : Double.valueOf(weight * share), lines);
    }

    private static Line line(Ingredient ingredient, Map<String, Double> left) {
        if (ingredient.stored() != null) {
            Double needed = ingredient.needed();
            return new Line(ingredient, List.of(), needed == null || ingredient.available() == null ? needed
                    : Double.valueOf(Math.min(needed, ingredient.available())), false);
        }
        List<Take> takes = new ArrayList<>();
        double need = ingredient.needed() == null ? 0 : ingredient.needed();
        for (Lot lot : ingredient.lots()) {
            Double one = StockService.measureOfOne(lot.item());
            double there = left.getOrDefault(lot.item().getUuid(), lot.left());
            if (one == null || need <= 1e-6 || there < StockService.NOTHING) {
                // a staple has no amount, and a weight can't be taken off a package of an unknown size
                continue;
            }
            double measure = Math.min(need, there * one);
            if (isRest(lot, there * one, measure)) {
                measure = there * one;
            }
            need -= measure;
            left.put(lot.item().getUuid(), there - measure / one);
            takes.add(new Take(lot, measure / one, measure));
        }
        boolean last = !takes.isEmpty() && ingredient.lots().stream().allMatch(lot -> !lot.item().isStaple()
                && left.getOrDefault(lot.item().getUuid(), lot.left()) < StockService.NOTHING);
        return new Line(ingredient, List.copyOf(takes), null, last);
    }

    /**
     * Whether what would stay of a lot is only a rest: bought in whole grams for a recipe that needs a part of one, or what
     * sticks to the bag. It goes with the rest of the lot, else a third of a gram would be listed as food at home.
     */
    private static boolean isRest(Lot lot, double there, double taken) {
        Food food = lot.item().getFood();
        double rest = there - taken;
        return rest > 0 && rest < 1 && rest <= there / 10 && (food == null || !food.isPerUnit());
    }

    // --- doing it ---

    @Override
    @CommonTx
    public Cooked cook(Food recipe, Request request) throws Exception {
        String key = request.key() == null || request.key().isBlank() ? null : request.key().strip();
        Cooking before = key == null ? null : getRepository().findByKey(currentUser, key);
        if (before != null) {
            // the phone sent again what it did before; one taken back since stays so
            return of(before);
        }
        Food current = own(recipe);
        double share = share(current, request.amount(), request.portion());
        LocalDate today = stockService.today();
        LocalDate day = request.day() == null ? today : request.day();
        if (day.isAfter(today)) {
            throw new IllegalArgumentException("It is not cooked yet on " + day);
        }
        Plan plan = request.takes() == null || request.leftovers() == null ? plan(current, share, day) : null;
        Cooking cooking = new Cooking();
        cooking.setRecipe(current);
        cooking.setName(current.getName());
        cooking.setDay(day);
        cooking.setClientKey(key);
        cooking.setShare(share);
        cooking.setAmount(request.amount() == null ? 1 : request.amount());
        Portion portion = request.portion() == null ? null : current.getPortion(request.portion());
        cooking.setPortion(portion == null ? null : portion.name());
        cooking.setLeftovers(leftovers(request.leftovers() != null ? request.leftovers() : planned(plan)));
        cooking = save(cooking);
        stockService.cook(cooking, request.takes() != null ? request.takes() : takes(plan));
        if (request.store()) {
            Double weight = current.getFinalWeight();
            batchService.storeCooked(cooking, current, weight == null ? null : Double.valueOf(weight * share));
            cooking = save(cooking);
        }
        for (StandIn standIn : request.standIns() == null ? List.<StandIn>of() : request.standIns()) {
            linkService.standFor(standIn.named(), standIn.atHome());
        }
        PlannedRecipe planned = planned(current, request.planned(), day);
        if (planned != null) {
            planned.setCooking(cooking);
            planRepository.save(planned);
        }
        return of(cooking);
    }

    /** The plan of the recipe that this cooking is, {@code null} when it was not planned for about now. */
    private PlannedRecipe planned(Food recipe, String uuid, LocalDate day) throws Exception {
        if (uuid != null) {
            PlannedRecipe planned = planRepository.findByUuid(uuid, currentUser);
            if (planned == null || !planned.isOpen() || !planned.getRecipe().getId().equals(recipe.getId())) {
                throw new IllegalArgumentException("Not a planned recipe of the user to be cooked");
            }
            return planned;
        }
        PlannedRecipe someDay = null;
        PlannedRecipe over = null;
        for (PlannedRecipe planned : planRepository.findByRecipe(currentUser, recipe)) {
            if (!planned.isOpen()) {
                continue;
            }
            LocalDate on = planned.getDay();
            if (day.equals(on)) {
                return planned;
            }
            if (on == null) {
                someDay = someDay == null ? planned : someDay;
            } else if (on.isBefore(day) && !on.isBefore(day.minusDays(OVERDUE)) && (over == null || on.isAfter(over.getDay()))) {
                over = planned;
            }
        }
        return over != null ? over : someDay;
    }

    private static Map<String, Double> takes(Plan plan) {
        Map<String, Double> takes = new LinkedHashMap<>();
        plan.lines().forEach(line -> line.takes()
                .forEach(take -> takes.merge(take.lot().item().getUuid(), take.amount(), Double::sum)));
        return takes;
    }

    private static Map<String, Double> planned(Plan plan) {
        Map<String, Double> leftovers = new LinkedHashMap<>();
        for (Line line : plan.lines()) {
            if (line.ingredient().stored() != null && line.leftover() != null) {
                leftovers.merge(line.ingredient().stored().getUuid(), line.leftover(), Double::sum);
            }
        }
        return leftovers;
    }

    /** What is taken of the user's stored recipes, at most what is left. */
    private List<Cooking.Leftover> leftovers(Map<String, Double> wanted) throws Exception {
        List<Cooking.Leftover> leftovers = new ArrayList<>();
        for (Map.Entry<String, Double> one : wanted.entrySet()) {
            Batch batch = batchService.findForUser(one.getKey());
            if (batch == null || batch.isDeleted()) {
                throw new IllegalArgumentException("Not a stored recipe of the user");
            }
            Double left = batchService.remaining(batch);
            double grams = one.getValue() == null || !(one.getValue() > 0) ? 0
                    : left == null ? one.getValue() : Math.min(left, one.getValue());
            if (grams > 0 && batch.getStatus() == BatchStatus.OPEN) {
                leftovers.add(new Cooking.Leftover(batch.getUuid(), batch.getRecipe().getName(), grams));
            }
        }
        return leftovers;
    }

    @Override
    @CommonTxReadOnly
    public Cooked of(Cooking cooking) throws Exception {
        Cooking current = loaded(cooking);
        List<StockService.Taken> taken = current.isDeleted() ? List.of() : stockService.takenBy(current);
        List<Food> last = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (StockService.Taken one : taken) {
            Food food = one.item().getFood();
            if (food != null && seen.add(food.sameUuid()) && stockService.ofFood(food).isEmpty()) {
                last.add(food);
            }
        }
        Batch batch = current.getBatch();
        return new Cooked(current, taken, last, current.isDeleted() || batch == null || batch.isDeleted()
                || batch.getStatus() != BatchStatus.OPEN ? null : batch);
    }

    /** The cooking with its recipe and storage loaded, to be read outside the transaction. */
    private Cooking loaded(Cooking cooking) throws Exception {
        Cooking current = find(cooking);
        if (current == null || current.getOwner() == null || !current.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a cooking of the user");
        }
        if (current.getRecipe() != null) {
            current.setRecipe((Food) Hibernate.unproxy(current.getRecipe()));
        }
        if (current.getBatch() != null) {
            Batch batch = batchService.find(current.getBatch().getId());
            Hibernate.initialize(batch.getRecipe());
            Hibernate.initialize(batch.getCookware());
            current.setBatch(batch);
        }
        return current;
    }

    @Override
    @CommonTxReadOnly
    public Cooking cooking(String uuid) throws Exception {
        Cooking cooking = uuid == null ? null : findForUser(uuid);
        if (cooking == null || cooking.isDeleted()) {
            throw new IllegalArgumentException("No cooking " + uuid);
        }
        return loaded(cooking);
    }

    @Override
    @CommonTx
    public void undo(Cooking cooking) throws Exception {
        Cooking current = cooking(cooking.getUuid());
        delete(current, false);
        batchService.takeBack(current);
    }

    @Override
    @CommonTxReadOnly
    public List<Cooking> latest(Food recipe, int limit) throws Exception {
        List<Cooking> latest = new ArrayList<>();
        for (Cooking cooking : recipe == null || recipe.getId() == null ? List.<Cooking>of()
                : getRepository().findByRecipe(currentUser, recipe, limit)) {
            latest.add(loaded(cooking));
        }
        return latest;
    }
}
