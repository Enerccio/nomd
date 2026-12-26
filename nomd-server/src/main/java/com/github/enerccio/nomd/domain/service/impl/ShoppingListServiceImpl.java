package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.ShoppingItemStatus;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.PackageSizes;
import com.github.enerccio.nomd.domain.model.ShopTexts;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.repository.ShoppingItemRepository;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Have;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import org.apache.commons.lang3.StringUtils;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

public class ShoppingListServiceImpl extends ExtendableServiceImpl<ShoppingItem, ShoppingItemRepository>
        implements ShoppingListService {

    private static final double MAX_AMOUNT = 1_000_000;
    /** So much less than what is lacking is still enough: nobody buys a second package for the last few grams. */
    private static final double ENOUGH = 0.95;
    /** How many bought rows are kept to know the user's words by. */
    private static final int BOUGHT_KEPT = 200;
    private static final int USED_UP = 200;
    private static final Set<ShoppingItemStatus> ON_LIST = EnumSet.of(ShoppingItemStatus.OPEN, ShoppingItemStatus.TICKED);
    private static final Set<ShoppingItemStatus> CURRENT = EnumSet.of(ShoppingItemStatus.OPEN, ShoppingItemStatus.TICKED,
            ShoppingItemStatus.DISMISSED);

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private StockService stockService;

    // the trip that is done tells this list
    @Autowired
    @Lazy
    private ShoppingTripService tripService;

    @Autowired
    private StockLinkService linkService;

    @Autowired
    private FoodService foodService;

    // each writing in a transaction of its own
    @Autowired
    @Lazy
    private ShoppingListService self;

    // --- following the plans ---

    /** A food that planned recipes lack, with how much each of them does ({@code null}: not known). */
    private record Need(Food food, Map<String, Double> plans) {
    }

    /** What the plans that want their shopping on the list lack, by the food's one uuid; the plans one after another. */
    private Map<String, Need> needs(List<RecipePlanService.Held> held) {
        Map<String, Need> needs = new LinkedHashMap<>();
        for (RecipePlanService.Held plan : held) {
            if (plan.planned() == null || !plan.planned().isShopping()) {
                continue;
            }
            for (CookingService.Line line : plan.plan().lines()) {
                Ingredient one = line.ingredient();
                if (one.have() != Have.HAVE) {
                    needs.computeIfAbsent(one.food().sameUuid(), key -> new Need(one.food(), new LinkedHashMap<>())).plans()
                            .put(plan.planned().getUuid(), one.lacking());
                }
            }
        }
        return needs;
    }

    @Override
    @CommonTx
    public void follow() throws Exception {
        List<ShoppingItem> rows = new ArrayList<>(getRepository().findByStatus(currentUser, CURRENT));
        for (ShoppingItem row : rows) {
            if (row.getStatus() == ShoppingItemStatus.TICKED && row.getLot() != null && !isInBasket(row)) {
                // taken out of the basket again
                row.open();
                save(row);
            }
        }
        List<RecipePlanService.Held> held = planService.held();
        Set<String> active = new HashSet<>();
        held.stream().filter(one -> one.planned() != null && one.planned().isShopping())
                .forEach(one -> active.add(one.planned().getUuid()));
        Map<String, Need> needs = needs(held);
        Map<String, List<ShoppingItem>> byNeed = new HashMap<>();
        for (ShoppingItem row : rows) {
            String need = needOf(row);
            if (need != null) {
                byNeed.computeIfAbsent(need, key -> new ArrayList<>()).add(row);
            }
        }
        for (Map.Entry<String, Need> one : needs.entrySet()) {
            follow(one.getValue(), byNeed.getOrDefault(one.getKey(), List.of()), active);
        }
        for (Map.Entry<String, List<ShoppingItem>> one : byNeed.entrySet()) {
            if (!needs.containsKey(one.getKey())) {
                follow(null, one.getValue(), active);
            }
        }
    }

    /** What a row of the list may cover: what the plans lacked it for, else its food. */
    private static String needOf(ShoppingItem row) {
        return row.getNeed() != null ? row.getNeed() : row.getFood() == null ? null : row.getFood().sameUuid();
    }

    /** The rows of one food against what the plans lack of it, {@code null} for nothing. */
    private void follow(Need need, List<ShoppingItem> rows, Set<String> active) throws Exception {
        // what is lacking and on no row yet, plan by plan
        Map<String, Double> open = need == null ? new LinkedHashMap<>() : new LinkedHashMap<>(need.plans());
        ShoppingItem following = null;
        for (ShoppingItem row : rows) {
            if (row.followsPlans()) {
                if (following == null) {
                    following = row;
                } else {
                    getRepository().delete(row, true);
                }
            } else if (row.getOrigin() == ShoppingItemOrigin.PLAN || row.getStatus() == ShoppingItemStatus.DISMISSED) {
                // the user decided it for these plans, or it is in the basket for them
                row.getPlans().forEach(open::remove);
                List<String> still = row.getPlans().stream().filter(active::contains).toList();
                if (row.getStatus() == ShoppingItemStatus.DISMISSED && still.isEmpty()) {
                    getRepository().delete(row, true);
                } else if (row.getStatus() != ShoppingItemStatus.TICKED && !still.equals(row.getPlans())) {
                    row.setPlans(still);
                    save(row);
                }
            }
        }
        for (ShoppingItem row : rows) {
            if (row.getOrigin() != ShoppingItemOrigin.PLAN && row.getStatus() != ShoppingItemStatus.DISMISSED) {
                cover(row, open);
            }
        }
        if (open.isEmpty()) {
            if (following != null) {
                getRepository().delete(following, true);
            }
            return;
        }
        Double lacking = open.containsValue(null) ? null
                : Double.valueOf(open.values().stream().mapToDouble(Double::doubleValue).sum());
        ShoppingItem row = following == null ? new ShoppingItem() : following;
        Amount amount = packages(need.food(), lacking);
        List<String> plans = List.copyOf(open.keySet());
        if (following != null && Objects.equals(row.getUnit(), amount.unit()) && same(row.getAmount(), amount.count())
                && same(row.getSize(), amount.size()) && row.getPlans().equals(plans) && row.getFood() != null
                && row.getFood().getId().equals(need.food().getId())) {
            return;
        }
        row.setOrigin(ShoppingItemOrigin.PLAN);
        row.setFood(need.food());
        row.setText(need.food().getName());
        row.setNeed(need.food().sameUuid());
        row.setUnit(amount.unit());
        row.setAmount(amount.count());
        row.setSize(amount.size());
        row.setPlans(plans);
        save(row);
    }

    /** A row the user typed is for the plans too, as far as its amount goes; without a known amount for all of them. */
    private void cover(ShoppingItem row, Map<String, Double> open) throws Exception {
        Double covers = measure(row);
        List<String> plans = new ArrayList<>();
        for (Map.Entry<String, Double> plan : new LinkedHashMap<>(open).entrySet()) {
            if (covers != null && covers < 1e-6) {
                break;
            }
            plans.add(plan.getKey());
            if (covers == null || plan.getValue() == null || covers >= plan.getValue() * ENOUGH) {
                open.remove(plan.getKey());
                covers = covers == null || plan.getValue() == null ? covers : Double.valueOf(Math.max(0, covers - plan.getValue()));
            } else {
                open.put(plan.getKey(), plan.getValue() - covers);
                covers = 0.0;
            }
        }
        if (!plans.equals(row.getPlans())) {
            row.setPlans(plans);
            save(row);
        }
    }

    private static boolean same(Double one, Double other) {
        return one == null ? other == null : other != null && Math.abs(one - other) < 1e-6;
    }

    /** What the amount of a row is in grams (units of a supplement), {@code null} when that is not known. */
    private static Double measure(ShoppingItem row) {
        if (row.getAmount() == null || row.getUnit() == null) {
            return null;
        }
        return switch (row.getUnit()) {
            case GRAMS -> row.getAmount();
            case STAPLE -> null;
            case PIECE -> row.getFood() != null && row.getFood().isPerUnit() ? row.getAmount()
                    : row.getSize() == null ? null : Double.valueOf(row.getAmount() * row.getSize());
            case PACKAGE -> row.getSize() == null ? null : Double.valueOf(row.getAmount() * row.getSize());
        };
    }

    private record Amount(StockUnit unit, Double count, Double size) {

        private static final Amount NONE = new Amount(null, null, null);
    }

    /** So much of the food as a shop sells it: whole packages of the size it was bought in, or has; else by weight. */
    private Amount packages(Food food, Double lacking) throws Exception {
        StockService.Remembered remembered = stockService.remembered(food);
        if (lacking == null || lacking <= 0 || remembered.unit() == StockUnit.STAPLE) {
            return Amount.NONE;
        }
        StockUnit unit = remembered.unit() == StockUnit.PIECE ? StockUnit.PIECE : StockUnit.PACKAGE;
        Double size = remembered.unit() == StockUnit.GRAMS ? null : sizeOf(food, remembered);
        if (size == null && remembered.unit() == null) {
            // what stands for it is what is bought
            for (Food other : linkService.standIns().getOrDefault(food.sameUuid(), List.of())) {
                StockService.Remembered bought = stockService.remembered(other);
                size = bought.unit() == StockUnit.GRAMS ? null : sizeOf(other, bought);
                if (size != null) {
                    unit = bought.unit() == StockUnit.PIECE ? StockUnit.PIECE : StockUnit.PACKAGE;
                    break;
                }
            }
        }
        if (size != null && size > 0) {
            return new Amount(unit, Math.max(1, Math.ceil(lacking * ENOUGH / size - 1e-9)), size);
        }
        return new Amount(food.isPerUnit() ? StockUnit.PIECE : StockUnit.GRAMS, Math.max(1, Math.ceil(lacking - 1e-6)), null);
    }

    private static Double sizeOf(Food food, StockService.Remembered remembered) {
        return remembered.size() != null ? remembered.size() : PackageSizes.of(food);
    }

    // --- the list ---

    @Override
    @NoTx
    public List<Row> rows() throws Exception {
        self.follow();
        return listed();
    }

    private List<Row> listed() throws Exception {
        List<Row> rows = new ArrayList<>();
        for (ShoppingItem item : getRepository().findByStatus(currentUser, ON_LIST)) {
            rows.add(shown(item));
        }
        rows.sort(Comparator.comparing(Row::isTicked));
        return rows;
    }

    /** The row with what it is for, loaded to be read outside the transaction. */
    private Row shown(ShoppingItem item) throws Exception {
        if (item.getFood() != null) {
            item.setFood(foodService.find(item.getFood().getId()));
        }
        List<PlannedRecipe> plans = new ArrayList<>();
        for (String uuid : item.getPlans()) {
            try {
                PlannedRecipe planned = planService.planned(uuid);
                if (planned.isOpen()) {
                    plans.add(planned);
                }
            } catch (IllegalArgumentException e) {
                // cancelled: the list follows when it is read the next time
            }
        }
        return new Row(item, plans, item.getStatus() == ShoppingItemStatus.TICKED ? lot(item.getLot()) : null);
    }

    private Lot lot(String uuid) throws Exception {
        StockItem item = uuid == null ? null : stockService.findForUser(uuid);
        return item == null || item.isDeleted() ? null : stockService.lot(uuid);
    }

    private boolean isInBasket(ShoppingItem row) throws Exception {
        Lot lot = lot(row.getLot());
        return lot != null && !lot.isEmpty() && lot.item().getStatus() == StockStatus.OPEN;
    }

    /** The user's row, on the list, {@code null} when it is not (any more). */
    private ShoppingItem current(String uuid) throws Exception {
        ShoppingItem item = uuid == null ? null : findForUser(uuid);
        return item == null || item.isDeleted() ? null : item;
    }

    private ShoppingItem required(String uuid) throws Exception {
        ShoppingItem item = current(uuid);
        if (item == null || !ON_LIST.contains(item.getStatus())) {
            throw new IllegalArgumentException("Nothing on the shopping list is " + uuid);
        }
        return item;
    }

    @Override
    @CommonTxReadOnly
    public Row row(String uuid) throws Exception {
        return shown(required(uuid));
    }

    @Override
    @CommonTxReadOnly
    public List<Offer> offers(int limit) throws Exception {
        Set<String> listed = new HashSet<>();
        for (ShoppingItem item : getRepository().findByStatus(currentUser, ON_LIST)) {
            listed.addAll(whatItIs(item.getFood(), item.getText()));
        }
        ShoppingTrip trip = tripService.current();
        for (Lot lot : trip == null ? List.<Lot>of() : stockService.ofTrip(trip)) {
            listed.addAll(whatItIs(lot.item().getFood(), lot.item().getName()));
        }
        List<Offer> offers = new ArrayList<>();
        for (Lot lot : stockService.stock()) {
            if (lot.item().isStaple() && lot.item().getLevel() == StapleLevel.LOW) {
                offers.add(new Offer(lot.item(), true));
            }
        }
        stockService.usedUp(USED_UP).forEach(lot -> offers.add(new Offer(lot.item(), false)));
        return offers.stream().filter(offer -> offer.item().getFood() != null || !StringUtils.isBlank(offer.item().getName()))
                .filter(offer -> {
                    List<String> what = whatItIs(offer.item().getFood(), offer.item().getName());
                    boolean isNew = Collections.disjoint(listed, what);
                    listed.addAll(what);
                    return isNew;
                }).limit(limit).toList();
    }

    private static boolean isSame(ShoppingItem row, Food food, String text) {
        return row.getFood() == null || food == null
                ? row.getFood() == food && ShopTexts.text(row.getText()).equals(ShopTexts.text(text))
                : row.getFood().sameUuid().equals(food.sameUuid());
    }

    /** The food and its name: goods known only by a name are the food of that name here, as nothing is changed by it. */
    private static List<String> whatItIs(Food food, String text) {
        String name = food != null ? food.getName() : text;
        List<String> what = StringUtils.isBlank(name) ? List.of() : List.of(ShopTexts.text(name));
        return food == null ? what : Stream.concat(Stream.of(food.sameUuid()), what.stream()).toList();
    }

    // --- the user's changes ---

    private static Double checked(Double amount, String what) {
        if (amount != null && (!(amount > 0) || amount > MAX_AMOUNT)) {
            throw new IllegalArgumentException("Not " + what + ": " + amount);
        }
        return amount;
    }

    /** The food as it is bought: stored, the user's version of a database's one. */
    private Food usable(Food food) throws Exception {
        Food current = foodService.find(foodService.cache(food));
        if (current == null || current.isDeleted()
                || !current.isShared() && !current.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        if (current.isRecipe()) {
            throw new IllegalArgumentException("A recipe is planned, not bought: plan it, and what it lacks is on the list");
        }
        Food version = foodService.versionOf(current);
        return version == null ? current : version;
    }

    private static void amount(ShoppingItem item, StockUnit unit, Double amount, Double size) {
        if (unit == StockUnit.STAPLE) {
            throw new IllegalArgumentException("What is bought is counted in packages, pieces or grams");
        }
        checked(amount, "an amount");
        checked(size, "a size");
        item.setAmount(amount);
        item.setUnit(amount == null ? null : unit == null ? StockUnit.PACKAGE : unit);
        item.setSize(amount == null || unit == StockUnit.GRAMS ? null : size);
    }

    @Override
    @CommonTx
    public Row add(NewItem wanted) throws Exception {
        String key = StringUtils.trimToNull(wanted.key());
        ShoppingItem before = key == null ? null : getRepository().findByKey(currentUser, key);
        if (before != null) {
            return shown(before);
        }
        Food food = wanted.food() == null ? null : usable(wanted.food());
        String text = food != null ? food.getName() : StringUtils.abbreviate(StringUtils.trimToNull(wanted.text()), MAX_TEXT);
        if (text == null) {
            throw new IllegalArgumentException("What to buy is missing: a food or words");
        }
        Double size = wanted.size() != null || food == null || wanted.unit() == StockUnit.GRAMS ? wanted.size()
                : sizeOf(food, stockService.remembered(food));
        ShoppingItem item = new ShoppingItem();
        item.setFood(food);
        item.setText(text);
        item.setOrigin(wanted.origin() == null || wanted.origin() == ShoppingItemOrigin.PLAN ? ShoppingItemOrigin.HAND
                : wanted.origin());
        item.setClientKey(key);
        amount(item, wanted.unit(), wanted.amount(), size);
        item.setNotFood(food == null && (wanted.notFood() != null ? wanted.notFood() : wasNotFood(text)));
        for (ShoppingItem same : getRepository().findByStatus(currentUser, Set.of(ShoppingItemStatus.OPEN))) {
            // what plans lack stays apart: the row typed is reckoned against it
            if (!same.followsPlans() && isSame(same, food, text)) {
                return shown(together(same, item));
            }
        }
        return shown(save(item));
    }

    /** One row of what is there and what is added to it. */
    private ShoppingItem together(ShoppingItem there, ShoppingItem more) throws Exception {
        if (more.getAmount() != null && there.getAmount() == null) {
            there.setUnit(more.getUnit());
            there.setAmount(more.getAmount());
            there.setSize(more.getSize());
        } else if (more.getAmount() != null && there.getUnit() == more.getUnit() && same(there.getSize(), more.getSize())) {
            there.setAmount(there.getAmount() + more.getAmount());
        } else if (more.getAmount() != null && measure(there) != null && measure(more) != null && more.getFood() != null) {
            double grams = measure(there) + measure(more);
            Double size = there.getUnit() == StockUnit.GRAMS ? null : there.getSize();
            there.setAmount(size == null ? grams : Math.ceil(grams / size - 1e-6));
        }
        if (there.getOrigin() == ShoppingItemOrigin.PLAN) {
            there.setOwn(true);
        }
        if (more.getClientKey() != null) {
            // sent again, it is this row
            there.setClientKey(more.getClientKey());
        }
        return save(there);
    }

    /** Whether the user said the last time that the words are nothing to eat. */
    private boolean wasNotFood(String text) throws Exception {
        String words = ShopTexts.text(text);
        for (ShoppingItem before : getRepository().findByStatus(currentUser, Set.of(ShoppingItemStatus.BOUGHT)).reversed()) {
            if (before.getFood() == null && ShopTexts.text(before.getText()).equals(words)) {
                return before.isNotFood();
            }
        }
        return false;
    }

    @Override
    @CommonTx
    public Row change(ShoppingItem item, Food food, String text, StockUnit unit, Double amount, Double size, Boolean notFood)
            throws Exception {
        ShoppingItem current = required(item.getUuid());
        if (food != null) {
            Food usable = usable(food);
            current.setFood(usable);
            current.setText(usable.getName());
            current.setNotFood(false);
        } else if (!StringUtils.isBlank(text) && current.getFood() == null) {
            current.setText(StringUtils.abbreviate(text.strip(), MAX_TEXT));
        }
        amount(current, unit, amount, size);
        if (notFood != null && current.getFood() == null) {
            current.setNotFood(notFood);
        }
        if (current.getOrigin() == ShoppingItemOrigin.PLAN) {
            current.setOwn(true);
        }
        return shown(save(current));
    }

    @Override
    @CommonTx
    public void remove(ShoppingItem item) throws Exception {
        ShoppingItem current = required(item.getUuid());
        takeOut(current, null);
        if (!current.getPlans().isEmpty() && (current.getNeed() != null || current.getFood() != null)) {
            current.open();
            current.setNeed(needOf(current));
            current.setStatus(ShoppingItemStatus.DISMISSED);
            save(current);
        } else {
            current.open();
            delete(save(current), false);
        }
    }

    // --- in the shop ---

    @Override
    @CommonTx
    public Row tick(Tick tick) throws Exception {
        ShoppingItem row = current(tick.item());
        if (row != null && row.hasKey(tick.key())) {
            return onList(row);
        }
        if (row != null && row.getStatus() != ShoppingItemStatus.OPEN && row.getStatus() != ShoppingItemStatus.DISMISSED) {
            // another device was first
            row.addKey(tick.key());
            return onList(save(row));
        }
        boolean notFood = row != null ? row.isNotFood() : Boolean.TRUE.equals(tick.notFood());
        Lot scanned = tick.scan() == null ? null : stockService.byKey(tick.scan());
        if (scanned == null) {
            scanned = lot(tick.scan());
        }
        Lot lot = scanned;
        ShoppingTrip trip = lot != null ? lot.item().getTrip() : null;
        if (lot == null) {
            trip = tick.trip() == null ? tripService.begin() : tripService.trip(tick.trip());
            Food food = row != null ? row.getFood() : tick.food();
            String text = row != null ? row.getText() : tick.text();
            if (!notFood && (food != null || !StringUtils.isBlank(text))) {
                Double amount = row != null ? row.getAmount() : checked(tick.amount(), "an amount");
                StockUnit unit = amount == null ? null : row != null ? row.getUnit() : tick.unit();
                lot = stockService.add(new StockService.NewLot(food, text, null, unit == null ? StockUnit.PACKAGE : unit,
                        amount == null ? 1.0 : amount, row != null ? row.getSize() : checked(tick.size(), "a size"), null, null,
                        null, null, null, null, null, null, null, null, trip, tick.key()));
            }
        }
        if (row == null) {
            return null;
        }
        if (tick.remember() && scanned != null) {
            remember(row, scanned.item());
        }
        row.addKey(tick.key());
        ticked(row, lot, scanned == null && lot != null, trip);
        if (trip == null || !trip.isOpen()) {
            // the shopping was done before this arrived
            bought(row);
            return null;
        }
        return shown(save(row));
    }

    private Row onList(ShoppingItem row) throws Exception {
        return ON_LIST.contains(row.getStatus()) ? shown(row) : null;
    }

    private static void ticked(ShoppingItem row, Lot lot, boolean made, ShoppingTrip trip) {
        row.setStatus(ShoppingItemStatus.TICKED);
        row.setLot(lot == null ? null : lot.item().getUuid());
        row.setLotMade(made);
        row.setTrip(trip == null ? null : trip.getUuid());
    }

    /** The food scanned is what the row means, the next time too. */
    private void remember(ShoppingItem row, StockItem scanned) throws Exception {
        Food named = row.getFood();
        Food bought = scanned.getFood();
        if (named != null && bought != null && !named.sameUuid().equals(bought.sameUuid())) {
            linkService.standFor((Food) Hibernate.unproxy(named), (Food) Hibernate.unproxy(bought));
        }
    }

    /** What the tick put into the basket goes out of it. */
    private void takeOut(ShoppingItem row, String key) throws Exception {
        Lot lot = row.getStatus() == ShoppingItemStatus.TICKED && row.isLotMade() ? lot(row.getLot()) : null;
        if (lot != null && !lot.isEmpty() && lot.item().isInBasket()) {
            stockService.addMore(lot.item(), -lot.left(), key);
        }
    }

    @Override
    @CommonTx
    public Row untick(String item, String key, String of) throws Exception {
        ShoppingItem row = current(item);
        if (row == null) {
            // the row is gone, what the tick bought is not
            Lot lot = of == null || stockService.byKey(key) != null ? null : stockService.byKey(of);
            if (lot != null && !lot.isEmpty() && lot.item().isInBasket()) {
                stockService.addMore(lot.item(), -lot.left(), key);
            }
            return null;
        }
        if (row.hasKey(key)) {
            return onList(row);
        }
        boolean late = of != null && !row.hasKey(of);
        row.addKey(key);
        row.addKey(of);
        if (row.getStatus() == ShoppingItemStatus.TICKED && !late) {
            takeOut(row, key);
            row.open();
        }
        return onList(save(row));
    }

    /** The open rows a lot may be, the best match first: the food itself, what it stands for, its name. */
    private ShoppingItem rowFor(StockItem item, boolean following) throws Exception {
        Food food = item.getFood() == null ? null : (Food) Hibernate.unproxy(item.getFood());
        Map<String, List<Food>> standIns = food == null ? Map.of() : linkService.standIns();
        ShoppingItem standing = null;
        ShoppingItem named = null;
        for (ShoppingItem row : getRepository().findByStatus(currentUser, Set.of(ShoppingItemStatus.OPEN))) {
            if (!following && row.followsPlans()) {
                continue;
            }
            Food wanted = row.getFood() == null ? null : (Food) Hibernate.unproxy(row.getFood());
            if (food != null && wanted != null) {
                if (wanted.sameUuid().equals(food.sameUuid())) {
                    return row;
                }
                if (standing == null && (standIns.getOrDefault(wanted.sameUuid(), List.of()).stream()
                        .anyMatch(other -> other.sameUuid().equals(food.sameUuid())) || row.getNeed() != null
                        && row.getNeed().equals(food.sameUuid()))) {
                    standing = row;
                }
            } else if (wanted == null && named == null && isCalled(ShopTexts.text(row.getText()), item, food)) {
                named = row;
            }
        }
        return standing != null ? standing : named;
    }

    /** Whether the words are what the lot is called, whole: "milk" is not every milk chocolate. */
    private static boolean isCalled(String words, StockItem item, Food food) {
        if (words.isEmpty()) {
            return false;
        }
        return words.equals(ShopTexts.text(item.getName())) || food != null && (words.equals(ShopTexts.text(food.getName()))
                || food.getAliases().stream().anyMatch(alias -> words.equals(ShopTexts.text(alias)))
                || food.getTranslatedNames().values().stream().anyMatch(name -> words.equals(ShopTexts.text(name))));
    }

    @Override
    @CommonTx
    public ShoppingItem scanned(StockItem item) throws Exception {
        Lot lot = stockService.lot(item.getUuid());
        if (lot.isEmpty() || !lot.item().isInBasket()) {
            return null;
        }
        for (ShoppingItem row : getRepository().findByStatus(currentUser, Set.of(ShoppingItemStatus.TICKED))) {
            if (lot.item().getUuid().equals(row.getLot())) {
                return null;
            }
        }
        // what planned recipes lack since the list was read is on it too
        follow();
        ShoppingItem row = rowFor(lot.item(), true);
        if (row == null) {
            return null;
        }
        ticked(row, lot, false, lot.item().getTrip());
        return save(row);
    }

    /** Off the list; what the user decided for planned recipes stays decided. */
    private void bought(ShoppingItem row) throws Exception {
        boolean decided = row.getOrigin() == ShoppingItemOrigin.PLAN && row.isOwn() && !row.getPlans().isEmpty();
        row.open();
        row.setStatus(decided ? ShoppingItemStatus.DISMISSED : ShoppingItemStatus.BOUGHT);
        save(row);
    }

    /** Forgets what was bought long ago. */
    private void prune() throws Exception {
        List<ShoppingItem> bought = getRepository().findByStatus(currentUser, Set.of(ShoppingItemStatus.BOUGHT));
        for (ShoppingItem old : bought.subList(0, Math.max(0, bought.size() - BOUGHT_KEPT))) {
            getRepository().delete(old, true);
        }
    }

    @Override
    @CommonTx
    public void done(ShoppingTrip trip) throws Exception {
        for (ShoppingItem row : getRepository().findByStatus(currentUser, Set.of(ShoppingItemStatus.TICKED))) {
            if (row.getTrip() == null || row.getTrip().equals(trip.getUuid())) {
                if (row.getLot() != null && !isInBasket(row)) {
                    row.open();
                    save(row);
                } else {
                    bought(row);
                }
            }
        }
        prune();
    }

    @Override
    @CommonTx
    public void dropped(ShoppingTrip trip) throws Exception {
        for (ShoppingItem row : getRepository().findByStatus(currentUser, Set.of(ShoppingItemStatus.TICKED))) {
            if (row.getTrip() == null || row.getTrip().equals(trip.getUuid())) {
                row.open();
                save(row);
            }
        }
    }

    @Override
    @CommonTx
    public void bought(Collection<StockItem> items) throws Exception {
        for (StockItem item : items) {
            // what plans lack goes by itself: the food is at home now
            ShoppingItem row = rowFor(item, false);
            if (row != null) {
                bought(row);
            }
        }
        prune();
    }
}
