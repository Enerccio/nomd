package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.repository.PlannedRecipeRepository;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockService;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RecipePlanServiceImpl extends ExtendableServiceImpl<PlannedRecipe, PlannedRecipeRepository>
        implements RecipePlanService {

    /** How far ahead the diary's planned entries hold food, days. */
    private static final int ENTRIES_AHEAD = 60;

    @Autowired
    private CookingService cookingService;

    @Autowired
    private StockService stockService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryRepository entryRepository;

    /** The plan with its recipe loaded, to be read outside the transaction. */
    private static PlannedRecipe loaded(PlannedRecipe planned) {
        planned.setRecipe((Food) Hibernate.unproxy(planned.getRecipe()));
        if (planned.getCooking() != null) {
            planned.setCooking((Cooking) Hibernate.unproxy(planned.getCooking()));
        }
        return planned;
    }

    @Override
    @CommonTxReadOnly
    public List<PlannedRecipe> open() throws Exception {
        return getRepository().findOpen(currentUser).stream().map(RecipePlanServiceImpl::loaded).toList();
    }

    @Override
    @CommonTxReadOnly
    public List<PlannedRecipe> ofDays(LocalDate from, LocalDate to) throws Exception {
        return getRepository().findByDays(currentUser, from, to).stream().map(RecipePlanServiceImpl::loaded)
                .filter(PlannedRecipe::isOpen).toList();
    }

    @Override
    @CommonTxReadOnly
    public PlannedRecipe planned(String uuid) throws Exception {
        PlannedRecipe planned = uuid == null ? null : findForUser(uuid);
        if (planned == null || planned.isDeleted()) {
            throw new IllegalArgumentException("No planned recipe " + uuid);
        }
        return loaded(planned);
    }

    /** The user's own recipe as stored now. */
    private Food own(Food recipe) throws Exception {
        Food current = recipe == null || recipe.getId() == null ? null : foodService.find(recipe.getId());
        if (current == null || !current.isRecipe() || current.isShared() || current.isDeleted()
                || !current.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Only the user's own recipes are planned");
        }
        return current;
    }

    private void set(PlannedRecipe planned, Wish wish) throws Exception {
        Food recipe = own(planned.getRecipe());
        LocalDate today = stockService.today();
        LocalDate day = wish.day();
        if (day != null && (day.isBefore(today) && !day.equals(planned.getDay()) || day.isAfter(today.plusDays(MAX_AHEAD)))) {
            throw new IllegalArgumentException("Not a day to cook on: " + day);
        }
        String portion = wish.portion() == null || wish.portion().isBlank() ? null : wish.portion();
        planned.setShare(cookingService.share(recipe, wish.amount(), portion));
        planned.setAmount(wish.amount() == null ? 1 : wish.amount());
        planned.setPortion(portion);
        planned.setDay(day);
        planned.setShopping(wish.shopping());
        planned.setName(recipe.getName());
    }

    @Override
    @CommonTx
    public PlannedRecipe plan(Food recipe, Wish wish, String key) throws Exception {
        String sent = key == null || key.isBlank() ? null : key.strip();
        PlannedRecipe before = sent == null ? null : getRepository().findByKey(currentUser, sent);
        if (before != null) {
            // the phone sent it again; one cancelled since stays so
            return loaded(before);
        }
        PlannedRecipe planned = new PlannedRecipe();
        planned.setRecipe(own(recipe));
        planned.setClientKey(sent);
        set(planned, wish);
        return loaded(save(planned));
    }

    @Override
    @CommonTx
    public PlannedRecipe change(PlannedRecipe planned, Wish wish) throws Exception {
        PlannedRecipe current = planned(planned.getUuid());
        if (!current.isOpen()) {
            throw new IllegalArgumentException("It is cooked already");
        }
        set(current, wish);
        return loaded(save(current));
    }

    @Override
    @CommonTx
    public void cancel(PlannedRecipe planned) throws Exception {
        delete(planned(planned.getUuid()), false);
    }

    @Override
    @NoTx
    public double share(PlannedRecipe planned) {
        try {
            return cookingService.share(planned.getRecipe(), planned.getAmount(), planned.getPortion());
        } catch (IllegalArgumentException e) {
            // the recipe has the portion no more
            return planned.getShare() == null ? 1 : planned.getShare();
        }
    }

    @Override
    @CommonTx
    public CookingService.Cooked cooked(PlannedRecipe planned, String key, Boolean store) throws Exception {
        PlannedRecipe current = planned(planned.getUuid());
        if (!current.isOpen()) {
            // the phone sent it again, or it was cooked elsewhere: once is enough
            return cookingService.of(current.getCooking());
        }
        List<Cooking> before = store != null ? List.of() : cookingService.latest(current.getRecipe(), 1);
        boolean stored = store != null ? store : !before.isEmpty() && before.getFirst().getStored() != null;
        boolean known = current.getPortion() == null || current.getRecipe().getPortion(current.getPortion()) != null;
        return cookingService.cook(current.getRecipe(), new CookingService.Request(key,
                known ? current.getAmount() : Double.valueOf(share(current)), known ? current.getPortion() : null, null, null,
                null, List.of(), stored, current.getUuid()));
    }

    // --- what is spoken for ---

    @Override
    @CommonTxReadOnly
    public List<Held> held() throws Exception {
        LocalDate today = stockService.today();
        List<Object> plans = new ArrayList<>();
        for (DiaryEntry entry : entryRepository.findByDays(currentUser, today, today.plusDays(ENTRIES_AHEAD))) {
            if (entry.isPlanned() && !entry.isDeleted() && !entry.isNotFromStock() && entry.getFood() != null
                    && !entry.getFood().isRecipe()) {
                plans.add(entry);
            }
        }
        open().stream().filter(planned -> !planned.isPast(today)).forEach(plans::add);
        // by day; what is eaten on a day comes before what is cooked on it
        plans.sort(Comparator.comparing(RecipePlanServiceImpl::dayOf, Comparator.nullsLast(Comparator.naturalOrder())));
        List<Held> held = new ArrayList<>();
        Map<String, Double> taken = new HashMap<>();
        for (Object one : plans) {
            Held holds = one instanceof DiaryEntry entry ? held(entry, taken) : held((PlannedRecipe) one, today, taken);
            holds.lots().forEach((lot, amount) -> taken.merge(lot, amount, Double::sum));
            held.add(holds);
        }
        return held;
    }

    private static LocalDate dayOf(Object plan) {
        return plan instanceof DiaryEntry entry ? entry.getDay() : ((PlannedRecipe) plan).getDay();
    }

    private Held held(DiaryEntry entry, Map<String, Double> taken) throws Exception {
        Food food = (Food) Hibernate.unproxy(entry.getFood());
        entry.setFood(food);
        Double wanted = food.isPerUnit() ? Double.valueOf(entry.getFactor()) : entry.getGrams();
        double need = wanted == null ? 0 : wanted;
        Map<String, Double> lots = new LinkedHashMap<>();
        for (StockService.Lot lot : stockService.ofFood(food)) {
            StockItem item = lot.item();
            Double one = StockService.measureOfOne(item);
            double there = lot.left() - taken.getOrDefault(item.getUuid(), 0.0);
            if (one == null || need <= 1e-6 || there < StockService.NOTHING || item.isSpoiled(entry.getDay())) {
                continue;
            }
            double measure = Math.min(need, there * one);
            need -= measure;
            lots.put(item.getUuid(), measure / one);
        }
        return new Held(null, entry, entry.getDay(), lots, null);
    }

    private Held held(PlannedRecipe planned, LocalDate today, Map<String, Double> taken) throws Exception {
        CookingService.Plan plan = cookingService.plan(planned.getRecipe(), share(planned),
                planned.getDay() == null ? today : planned.getDay(), taken);
        Map<String, Double> lots = new LinkedHashMap<>();
        for (CookingService.Line line : plan.lines()) {
            line.takes().forEach(take -> lots.merge(take.lot().item().getUuid(), take.amount(), Double::sum));
            if (line.leftover() != null) {
                lots.merge(line.ingredient().stored().getUuid(), line.leftover(), Double::sum);
            }
        }
        return new Held(planned, null, planned.getDay(), lots, plan);
    }

    @Override
    @CommonTxReadOnly
    public Map<String, List<StockAdvisorService.Ingredient>> missing() throws Exception {
        Map<String, List<StockAdvisorService.Ingredient>> missing = new HashMap<>();
        for (Held held : held()) {
            if (held.planned() != null) {
                missing.put(held.planned().getUuid(), held.plan().lines().stream().map(CookingService.Line::ingredient)
                        .filter(one -> one.have() != StockAdvisorService.Have.HAVE).toList());
            }
        }
        return missing;
    }

    @Override
    @CommonTxReadOnly
    public Map<String, List<Reservation>> reservations() throws Exception {
        Map<String, List<Reservation>> reservations = new HashMap<>();
        for (Held held : held()) {
            held.lots().forEach((lot, amount) -> reservations.computeIfAbsent(lot, key -> new ArrayList<>())
                    .add(new Reservation(held, amount)));
        }
        return reservations;
    }
}
