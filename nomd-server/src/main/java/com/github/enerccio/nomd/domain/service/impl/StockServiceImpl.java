package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockLinkKind;
import com.github.enerccio.nomd.domain.collections.StockMoveKind;
import com.github.enerccio.nomd.domain.collections.StockStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.ColdFoods;
import com.github.enerccio.nomd.domain.model.PackageSizes;
import com.github.enerccio.nomd.domain.model.ProductDraft;
import com.github.enerccio.nomd.domain.model.ShopTexts;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.repository.PlannedRecipeRepository;
import com.github.enerccio.nomd.domain.repository.ShoppingItemRepository;
import com.github.enerccio.nomd.domain.repository.StockItemRepository;
import com.github.enerccio.nomd.domain.repository.StockLinkRepository;
import com.github.enerccio.nomd.domain.repository.StockMoveRepository;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockService;
import org.apache.commons.lang3.StringUtils;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public class StockServiceImpl extends ExtendableServiceImpl<StockItem, StockItemRepository> implements StockService {

    /** The longest a date or an estimate reaches, days: ten years. */
    private static final int MAX_DAYS = 3650;
    private static final double MAX_AMOUNT = 1_000_000;
    /** How many of the latest lots are looked at for those bought on a day. */
    private static final int BOUGHT_WINDOW = 1000;

    @Autowired
    private StockMoveRepository moveRepository;

    @Autowired
    private DiaryEntryRepository entryRepository;

    @Autowired
    private StockLinkRepository linkRepository;

    @Autowired
    private ShoppingItemRepository shoppingRepository;

    @Autowired
    private PlannedRecipeRepository planRepository;

    @Autowired
    private StockPlaceService placeService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private SettingService settingService;

    // --- reading ---

    @Override
    @CommonTxReadOnly
    public LocalDate today() throws Exception {
        return settingService.findOrBlank(UserSetting.class, currentUser).dayOf(LocalDateTime.now());
    }

    @Override
    @CommonTxReadOnly
    public int warnDays() throws Exception {
        Integer days = settingService.findOrBlank(UserSetting.class, currentUser).getStockWarnDays();
        return days == null ? WARN_DAYS : days;
    }

    @Override
    @CommonTxReadOnly
    public List<Lot> stock() throws Exception {
        List<Lot> lots = new ArrayList<>();
        for (Lot lot : lots(getRepository().findOpen(currentUser))) {
            if (!lot.isEmpty() && !lot.item().isInBasket()) {
                lots.add(lot);
            }
        }
        lots.sort(Comparator.comparing((Lot lot) -> lot.item().getUntil(), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(lot -> Objects.toString(lot.item().getLabel(), ""), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(lot -> lot.item().getId()));
        return lots;
    }

    @Override
    @CommonTxReadOnly
    public List<Lot> expiring() throws Exception {
        LocalDate last = today().plusDays(warnDays());
        return stock().stream().filter(lot -> lot.item().getUntil() != null && !lot.item().getUntil().isAfter(last)
                && !(lot.item().isStaple() && lot.item().getLevel() == StapleLevel.OUT)).toList();
    }

    /** The lots with what is left of them, loaded to be read outside the transaction. */
    private List<Lot> lots(List<StockItem> items) throws Exception {
        Map<Long, Double> sums = moveRepository.sums(items.stream().map(StockItem::getId).toList());
        List<Lot> lots = new ArrayList<>();
        for (StockItem item : items) {
            lots.add(new Lot(loaded(item), left(sums.getOrDefault(item.getId(), 0.0))));
        }
        return lots;
    }

    private Lot lot(StockItem item) throws Exception {
        return lots(List.of(item)).getFirst();
    }

    private static double left(double sum) {
        return sum < NOTHING ? 0 : sum;
    }

    private double sum(StockItem item) throws Exception {
        return moveRepository.sums(List.of(item.getId())).getOrDefault(item.getId(), 0.0);
    }

    private StockItem loaded(StockItem item) throws Exception {
        if (item.getFood() != null) {
            item.setFood((Food) Hibernate.unproxy(item.getFood()));
        }
        if (item.getPlace() != null) {
            item.setPlace((StockPlace) Hibernate.unproxy(item.getPlace()));
        }
        if (item.getTrip() != null) {
            item.setTrip((ShoppingTrip) Hibernate.unproxy(item.getTrip()));
        }
        return item;
    }

    @Override
    @CommonTxReadOnly
    public List<Lot> ofFood(Food food) throws Exception {
        if (food == null || food.getId() == null) {
            return List.of();
        }
        List<Lot> lots = new ArrayList<>();
        for (Lot lot : lots(getRepository().findByFoods(currentUser, sameFood(food)))) {
            if (!lot.isEmpty() && lot.item().getStatus() == StockStatus.OPEN && !lot.item().isInBasket()) {
                lots.add(lot);
            }
        }
        lots.sort(TAKING);
        return lots;
    }

    /** The ids of the food, of the database's food it is the user's version of, and of the user's version of it. */
    private Set<Long> sameFood(Food food) throws Exception {
        Set<Long> ids = new HashSet<>();
        ids.add(food.getId());
        Food original = foodService.original(food);
        if (original != null && original.getId() != null) {
            ids.add(original.getId());
        }
        Food version = foodService.versionOf(food);
        if (version != null) {
            ids.add(version.getId());
        }
        return ids;
    }

    @Override
    @CommonTxReadOnly
    public List<Lot> ofTrip(ShoppingTrip trip) throws Exception {
        if (trip == null || trip.getOwner() == null || !trip.getOwner().getId().equals(currentUser.getId())) {
            return List.of();
        }
        return lots(getRepository().findByTrip(trip)).stream()
                .filter(lot -> !lot.isEmpty() && lot.item().getStatus() == StockStatus.OPEN).toList();
    }

    @Override
    @CommonTxReadOnly
    public List<StockItem> itemsOf(ShoppingTrip trip) throws Exception {
        return getRepository().findByTrip(trip);
    }

    @Override
    @CommonTxReadOnly
    public Lot lot(String uuid) throws Exception {
        StockItem item = findForUser(uuid);
        if (item == null || item.isDeleted()) {
            throw new IllegalArgumentException("No food " + uuid + " in the inventory");
        }
        return lot(item);
    }

    @Override
    @CommonTxReadOnly
    public List<StockMove> moves(StockItem item) throws Exception {
        List<StockMove> moves = new ArrayList<>(moveRepository.findByItem(own(item)));
        moves.forEach(move -> {
            Hibernate.initialize(move.getEntry());
            Hibernate.initialize(move.getCooking());
        });
        return moves.reversed();
    }

    @Override
    @CommonTxReadOnly
    public Lot byKey(String key) throws Exception {
        StockMove move = key == null ? null : moveRepository.findByKey(currentUser, key);
        // a lot removed since stays removed: the phone sent again what it did before
        return move == null ? null : lot((StockItem) Hibernate.unproxy(find(move.getItem().getId())));
    }

    // --- what was before ---

    @Override
    @CommonTxReadOnly
    public Remembered remembered(Food food) throws Exception {
        StockPlace place = null;
        StockUnit unit = null;
        Double size = null;
        Integer openDays = null;
        if (food != null && food.getId() != null) {
            for (StockItem item : getRepository().findByFoods(currentUser, sameFood(food))) {
                if (place == null && item.getPlace() != null && !item.getPlace().isWaiting() && !item.getPlace().isDeleted()) {
                    place = (StockPlace) Hibernate.unproxy(item.getPlace());
                }
                unit = unit == null ? item.getUnit() : unit;
                size = size == null && item.getUnit() != StockUnit.GRAMS ? item.getSize() : size;
                openDays = openDays == null ? item.getOpenDays() : openDays;
            }
        }
        return new Remembered(place, unit, size, openDays);
    }

    @Override
    @CommonTxReadOnly
    public Food rememberedFood(String barcode) throws Exception {
        if (barcode == null) {
            return null;
        }
        for (StockItem item : getRepository().findByBarcode(currentUser, barcode)) {
            if (item.getFood() != null && !item.getFood().isDeleted()) {
                return (Food) Hibernate.unproxy(item.getFood());
            }
        }
        return null;
    }

    /** How many of the latest lots say what the usual loose goods are. */
    private static final int LOOSE_WINDOW = 500;

    @Override
    @CommonTxReadOnly
    public List<Food> loose(int limit) throws Exception {
        Map<Long, Integer> counts = new LinkedHashMap<>();
        Map<Long, Food> foods = new HashMap<>();
        for (StockItem item : getRepository().findLatest(currentUser, LOOSE_WINDOW)) {
            Food food = item.getFood();
            if (food != null && item.getBarcode() == null && !food.isDeleted() && food.getBarcodes().isEmpty()) {
                counts.merge(food.getId(), 1, Integer::sum);
                foods.putIfAbsent(food.getId(), (Food) Hibernate.unproxy(food));
            }
        }
        return counts.entrySet().stream().sorted(Map.Entry.<Long, Integer>comparingByValue().reversed()).limit(limit)
                .map(entry -> foods.get(entry.getKey())).toList();
    }

    @Override
    @CommonTxReadOnly
    public Estimate rememberedEstimate(Food food, StoragePlace kind) throws Exception {
        if (food == null || food.getId() == null || kind == null) {
            return null;
        }
        for (StockItem item : getRepository().findByFoods(currentUser, sameFood(food))) {
            Map.Entry<Integer, String> made = item.madeEstimate(kind);
            if (made != null) {
                return new Estimate(made.getKey(), blankToNull(made.getValue()));
            }
        }
        return null;
    }

    // --- adding ---

    @Override
    @CommonTx
    public Lot add(NewLot lot) throws Exception {
        Lot before = byKey(lot.key());
        if (before != null) {
            return before;
        }
        Food food = lot.food() == null ? null : usable(lot.food());
        String name = blankToNull(lot.name());
        String barcode = Food.normalizeBarcode(lot.barcode());
        if (food == null && name == null && barcode == null) {
            throw new IllegalArgumentException("What it is is missing: a food, a name or a barcode");
        }
        Remembered remembered = remembered(food);
        StockItem item = new StockItem();
        item.setFood(food);
        item.setName(food != null ? food.getName() : name);
        item.setBarcode(barcode);
        StockUnit unit = lot.unit() != null ? lot.unit()
                : remembered.unit() != null && (lot.trip() == null || remembered.unit() != StockUnit.STAPLE)
                && !(remembered.unit() == StockUnit.GRAMS && lot.amount() == null) ? remembered.unit() : StockUnit.PACKAGE;
        item.setUnit(unit);
        Double size = lot.size() != null ? Double.valueOf(checkedSize(lot.size())) : remembered.size();
        item.setSize(unit == StockUnit.GRAMS || unit == StockUnit.STAPLE ? null
                : size != null || unit == StockUnit.PIECE ? size : PackageSizes.of(food));
        item.setLevel(unit == StockUnit.STAPLE ? lot.level() == null ? StapleLevel.HAVE : lot.level() : null);
        item.setPlace(lot.place() == null ? placeService.waiting() : placeService.place(lot.place().getUuid()));
        item.setTrip(lot.trip());
        LocalDate today = today();
        item.setBoughtOn(lot.boughtOn() == null ? today : lot.boughtOn());
        item.setOpenedOn(lot.openedOn());
        item.setOpenDays(lot.openDays() != null ? Integer.valueOf(checkedDays(lot.openDays())) : remembered.openDays());
        date(item, lot.until(), lot.dateKind());
        item.setPrice(lot.price() != null && lot.price() >= 0 ? lot.price() : null);
        item.setCurrency(blankToNull(lot.currency()));
        item.setNote(blankToNull(lot.note()));
        double amount = unit == StockUnit.STAPLE ? 0 : checkedAmount(lot.amount() == null ? 1 : lot.amount());
        if (unit != StockUnit.STAPLE && amount < NOTHING) {
            throw new IllegalArgumentException("The amount must be more than 0");
        }
        item = save(item);
        move(item, StockMoveKind.BOUGHT, amount, item.getBoughtOn(), null, lot.key(), null, null);
        return lot(item);
    }

    /** The food as it is logged: stored, the user's version of a database's one; not a recipe. */
    private Food usable(Food food) throws Exception {
        Food current = foodService.find(foodService.cache(food));
        if (current == null || current.isDeleted()
                || !current.isShared() && !current.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a food of the user");
        }
        if (current.isRecipe()) {
            throw new IllegalArgumentException("A cooked recipe is stored on its page, not added to the inventory");
        }
        Food version = foodService.versionOf(current);
        return version == null ? current : version;
    }

    @Override
    @CommonTx
    public Lot addMore(StockItem item, double amount, String key) throws Exception {
        Lot before = byKey(key);
        if (before != null) {
            return before;
        }
        StockItem current = open(item);
        if (current.isStaple()) {
            return setLevel(current, StapleLevel.HAVE);
        }
        double sum = sum(current);
        double change = amount < 0 ? Math.max(amount, -Math.max(0, sum)) : checkedAmount(amount);
        touch(current);
        move(current, StockMoveKind.BOUGHT, change, today(), null, key, null, null);
        return lot(save(current));
    }

    // --- changing ---

    /** The user's lot as stored now. */
    private StockItem own(StockItem item) throws Exception {
        StockItem current = item == null || item.getUuid() == null ? null : findForUser(item.getUuid());
        if (current == null || current.isDeleted()) {
            throw new IllegalArgumentException("Not in the user's inventory");
        }
        return current;
    }

    /** The user's lot as stored, not thrown away. */
    private StockItem open(StockItem item) throws Exception {
        StockItem current = own(item);
        if (current.getStatus() != StockStatus.OPEN) {
            throw new IllegalArgumentException("It was thrown away");
        }
        return current;
    }

    private StockMove move(StockItem item, StockMoveKind kind, double amount, LocalDate day, DiaryEntry entry, String key,
                           Double grams, String other) throws Exception {
        StockMove move = new StockMove();
        move.setOwner(item.getOwner());
        move.setItem(item);
        move.setKind(kind);
        move.setAmount(amount);
        move.setDay(day);
        move.setEntry(entry);
        move.setClientKey(key == null || key.isBlank() ? null : key);
        move.setGrams(grams);
        move.setOtherItem(other);
        return moveRepository.save(move);
    }

    /**
     * Something else happens to the lot: when a diary entry or a cooking opened it, the opening stays from now on, whatever
     * becomes of the entry or the cooking.
     *
     * @param opened only when the opening made this lot, not when it was taken from it
     */
    private void touch(StockItem item, boolean opened) throws Exception {
        for (StockMove move : moveRepository.findByItem(item)) {
            if (move.getKind() != StockMoveKind.OPENED || move.getEntry() == null && move.getCooking() == null
                    || opened && move.getAmount() < 0) {
                continue;
            }
            for (StockMove other : move.getEntry() != null ? moveRepository.findByEntry(move.getEntry())
                    : moveRepository.findByCooking(move.getCooking())) {
                if (other.getKind() == StockMoveKind.OPENED
                        && (other.getId().equals(move.getId()) || item.getUuid().equals(other.getOtherItem()))) {
                    other.setEntry(null);
                    other.setCooking(null);
                    moveRepository.save(other);
                }
            }
        }
    }

    private void touch(StockItem item) throws Exception {
        touch(item, false);
    }

    @Override
    @CommonTx
    public Lot change(StockItem item, Food food, String name, StockUnit unit, Double left, Double size, String note)
            throws Exception {
        StockItem current = open(item);
        touch(current);
        if (food != null) {
            Food usable = usable(food);
            current.setFood(usable);
            current.setName(usable.getName());
            if (current.getSize() == null && current.getUnit() == StockUnit.PACKAGE && size == null) {
                Remembered remembered = remembered(usable);
                current.setSize(remembered.size() != null ? remembered.size() : PackageSizes.of(usable));
            }
        } else if (name != null && !name.isBlank() && current.getFood() == null) {
            current.setName(name.strip());
        }
        if (note != null) {
            current.setNote(blankToNull(note));
        }
        StockUnit before = current.getUnit();
        if (size != null) {
            current.setSize(checkedSize(size));
        }
        if (unit != null && unit != before) {
            if (unit == StockUnit.STAPLE) {
                return setLevel(save(current), current.getLevel() == null ? StapleLevel.HAVE : current.getLevel());
            }
            if (left == null) {
                throw new IllegalArgumentException("How much there is in the new unit is missing");
            }
            changeUnit(current, unit, checkedAmount(left));
        } else {
            if (size != null) {
                reweigh(current);
            }
            if (left != null && !current.isStaple()) {
                correct(save(current), left);
            }
        }
        return lot(save(current));
    }

    @Override
    @CommonTx
    public Lot update(StockItem item, Change change) throws Exception {
        StockItem current = open(item);
        change.apply(current);
        return lot(save(current));
    }

    @Override
    @CommonTxReadOnly
    public StoragePlace coldPlace(StockItem item) throws Exception {
        StockPlace place = remembered(item.getFood()).place();
        if (place != null) {
            return place.getKind() == StoragePlace.ROOM ? null : place.getKind();
        }
        ProductDraft draft = item.getFood() == null ? ProductDraft.of(item.getDraft()) : null;
        if (draft != null && draft.place() != null) {
            StoragePlace printed = StoragePlace.valueOf(draft.place());
            return printed == StoragePlace.ROOM ? null : printed;
        }
        return ColdFoods.of(item.getFood());
    }

    /** What was taken by weight is worked out again for the size of the package. */
    private void reweigh(StockItem item) throws Exception {
        Double one = StockService.measureOfOne(item);
        if (one == null || item.getUnit() == StockUnit.GRAMS) {
            return;
        }
        for (StockMove move : moveRepository.findByItem(item)) {
            if ((move.getKind() == StockMoveKind.EATEN || move.getKind() == StockMoveKind.COOKED)
                    && move.getGrams() != null) {
                move.setAmount(-move.getGrams() / one);
                moveRepository.save(move);
            }
        }
    }

    /** The lot counted in another unit: every move keeps its share, so that what is left is what the user says. */
    private void changeUnit(StockItem item, StockUnit unit, double left) throws Exception {
        double sum = left(sum(item));
        boolean staple = item.isStaple();
        item.setUnit(unit);
        item.setLevel(null);
        if (unit == StockUnit.GRAMS) {
            item.setSize(null);
        }
        if (staple || sum <= 0) {
            move(item, staple ? StockMoveKind.BOUGHT : StockMoveKind.CORRECTED, left - sum(item), today(), null, null,
                    null, null);
            return;
        }
        double factor = left / sum;
        for (StockMove move : moveRepository.findByItem(item)) {
            move.setAmount(move.getAmount() * factor);
            moveRepository.save(move);
        }
        if (item.getPrice() != null) {
            item.setPrice(item.getPrice() / factor);
        }
        if (item.getReceiptAmount() != null) {
            item.setReceiptAmount(item.getReceiptAmount() * factor);
        }
    }

    @Override
    @CommonTx
    public Lot paid(StockItem item, Double price, String currency, String receipt, Integer line, Double amount)
            throws Exception {
        // also of food eaten or thrown away since: the statistics say what it cost
        StockItem current = own(item);
        if (price != null && price >= 0) {
            current.setPrice(price);
            current.setCurrency(blankToNull(currency));
        }
        current.setReceipt(receipt);
        current.setReceiptLine(line);
        current.setReceiptAmount(amount);
        return lot(save(current));
    }

    @Override
    @CommonTxReadOnly
    public List<Bought> bought(LocalDate day) throws Exception {
        List<Bought> bought = new ArrayList<>();
        for (StockItem item : getRepository().findLatest(currentUser, BOUGHT_WINDOW)) {
            if (day.equals(item.getBoughtOn())) {
                double amount = 0;
                for (StockMove move : moveRepository.findByItem(item)) {
                    amount += move.getKind() == StockMoveKind.BOUGHT ? move.getAmount() : 0;
                }
                bought.add(new Bought(lot(item), amount));
            }
        }
        return bought.reversed();
    }

    @Override
    @CommonTx
    public Lot setLevel(StockItem item, StapleLevel level) throws Exception {
        StockItem current = open(item);
        current.setUnit(StockUnit.STAPLE);
        current.setLevel(level == null ? StapleLevel.HAVE : level);
        current.setSize(null);
        return lot(save(current));
    }

    /** Sets the date as printed or typed. An estimate's days are kept, so that it is remembered. */
    private void date(StockItem item, LocalDate until, StockDateKind kind) {
        if (until != null && (until.isBefore(LocalDate.of(2000, 1, 1)) || until.isAfter(LocalDate.of(2100, 1, 1)))) {
            throw new IllegalArgumentException("Not a date of food: " + until);
        }
        item.setUntilDay(until);
        item.setDateKind(until == null ? null : kind == null ? StockDateKind.BEST_BEFORE : kind);
        if (until == null || kind != StockDateKind.ESTIMATED) {
            forgetEstimate(item);
        }
    }

    private static void forgetEstimate(StockItem item) {
        item.setEstimatedDays(null);
        item.setEstimatedFrom(null);
        item.setEstimateNote(null);
    }

    @Override
    @CommonTx
    public Lot setDate(StockItem item, LocalDate until, StockDateKind kind, Integer openDays) throws Exception {
        StockItem current = open(item);
        touch(current);
        date(current, until, kind);
        current.setOpenDays(openDays == null ? null : checkedDays(openDays));
        return lot(save(current));
    }

    @Override
    @CommonTx
    public Lot estimate(StockItem item, int days, String note) throws Exception {
        StockItem current = open(item);
        touch(current);
        applyEstimate(current, new Estimate(checkedDays(days), blankToNull(note)));
        // an opened package keeps for less than the next closed one will
        if (current.getPlace() != null && current.getPlace().getKind() != null && current.getOpenedOn() == null) {
            current.rememberEstimate(current.getPlace().getKind(), days, note);
        }
        return lot(save(current));
    }

    private void applyEstimate(StockItem item, Estimate estimate) throws Exception {
        LocalDate today = today();
        item.setEstimatedDays(estimate.days());
        item.setEstimatedFrom(today);
        item.setEstimateNote(estimate.note());
        item.setUntilDay(today.plusDays(estimate.days()));
        item.setDateKind(StockDateKind.ESTIMATED);
    }

    @Override
    @CommonTx
    public Lot open(StockItem item, LocalDate day) throws Exception {
        StockItem current = open(item);
        LocalDate opened = day == null ? today() : day;
        if (current.isStaple()) {
            throw new IllegalArgumentException("A staple is not opened");
        }
        touch(current);
        double left = left(sum(current));
        if (current.getUnit() != StockUnit.PACKAGE || left <= 1 + NOTHING) {
            current.setOpenedOn(opened);
            return lot(save(current));
        }
        return lot(split(current, 1, StockMoveKind.OPENED, opened, null, null));
    }

    @Override
    @CommonTx
    public Lot close(StockItem item) throws Exception {
        StockItem current = open(item);
        touch(current);
        current.setOpenedOn(null);
        return lot(save(current));
    }

    /**
     * Makes so much of the lot a lot of its own, alike but for what the caller changes; opened when it is an opening.
     *
     * @param entry   the diary entry that does it, {@code null} for the user's hand
     * @param cooking the cooking that does it
     */
    private StockItem split(StockItem from, double amount, StockMoveKind kind, LocalDate day, DiaryEntry entry,
                            Cooking cooking) throws Exception {
        StockItem part = new StockItem();
        part.setOwner(from.getOwner());
        part.setFood(from.getFood());
        part.setPlace(from.getPlace());
        part.setTrip(from.getTrip());
        part.setUnit(from.getUnit());
        part.setBarcode(from.getBarcode());
        part.setUntilDay(from.getUntilDay());
        part.setDateKind(from.getDateKind());
        part.setName(from.getName());
        part.setSize(from.getSize());
        part.setOpenedOn(kind == StockMoveKind.OPENED ? day : from.getOpenedOn());
        part.setOpenDays(from.getOpenDays());
        part.setBoughtOn(from.getBoughtOn());
        part.setFrozenOn(from.getFrozenOn());
        part.setEstimatedDays(from.getEstimatedDays());
        part.setEstimatedFrom(from.getEstimatedFrom());
        part.setEstimateNote(from.getEstimateNote());
        part.setPrice(from.getPrice());
        part.setCurrency(from.getCurrency());
        part.setReceipt(from.getReceipt());
        part.setReceiptLine(from.getReceiptLine());
        part.setNote(from.getNote());
        part = save(part);
        for (StockMove move : List.of(move(from, kind, -amount, day, entry, null, null, part.getUuid()),
                move(part, kind, amount, day, entry, null, null, from.getUuid()))) {
            if (cooking != null) {
                move.setCooking(cooking);
                moveRepository.save(move);
            }
        }
        return part;
    }

    @Override
    @CommonTx
    public Lot take(StockItem item, double amount) throws Exception {
        StockItem current = open(item);
        double taken = Math.min(checkedAmount(amount), left(sum(current)));
        if (taken > 0) {
            touch(current);
            move(current, StockMoveKind.EATEN, -taken, today(), null, null, null, null);
        }
        return lot(save(current));
    }

    @Override
    @CommonTx
    public Lot correct(StockItem item, double left) throws Exception {
        StockItem current = open(item);
        if (current.isStaple()) {
            throw new IllegalArgumentException("A staple has no amount");
        }
        double change = checkedAmount(left) - sum(current);
        if (Math.abs(change) >= 1e-9) {
            touch(current);
            move(current, StockMoveKind.CORRECTED, change, today(), null, null, null, null);
        }
        return lot(save(current));
    }

    @Override
    @CommonTx
    public Lot throwAway(StockItem item, Double amount) throws Exception {
        StockItem current = open(item);
        double left = left(sum(current));
        double thrown = amount == null || current.isStaple() ? left : Math.min(checkedAmount(amount), left);
        touch(current);
        move(current, StockMoveKind.THROWN_AWAY, -thrown, today(), null, null, null, null);
        if (left - thrown < NOTHING) {
            current.setStatus(StockStatus.THROWN_AWAY);
        }
        return lot(save(current));
    }

    @Override
    @CommonTx
    public Lot ranOut(StockItem item) throws Exception {
        StockItem current = open(item);
        if (current.isInBasket()) {
            throw new IllegalArgumentException("It is not at home yet");
        }
        String all = UUID.randomUUID().toString();
        for (Lot lot : current.getFood() == null ? List.of(lot(current)) : ofFood((Food) Hibernate.unproxy(current.getFood()))) {
            StockItem one = open(lot.item());
            if (lot.isEmpty() || one.isStaple() && one.getLevel() == StapleLevel.OUT) {
                continue;
            }
            StockMove move;
            if (one.isStaple()) {
                move = move(one, StockMoveKind.CORRECTED, 0, today(), null, null, null, null);
                move.setLevelBefore(one.getLevel());
                one.setLevel(StapleLevel.OUT);
                save(one);
            } else {
                touch(one);
                move = move(one, StockMoveKind.CORRECTED, -sum(one), today(), null, null, null, null);
            }
            move.setRanOut(all);
            moveRepository.save(move);
        }
        return lot(save(current));
    }

    @Override
    @CommonTx
    public Lot undoRanOut(StockItem item) throws Exception {
        StockItem current = own(item);
        String all = moveRepository.findByItem(current).reversed().stream().map(StockMove::getRanOut)
                .filter(Objects::nonNull).findFirst().orElse(null);
        if (all != null) {
            for (StockItem one : current.getFood() == null ? List.of(current)
                    : getRepository().findByFoods(currentUser, sameFood((Food) Hibernate.unproxy(current.getFood())))) {
                for (StockMove move : moveRepository.findByItem(one)) {
                    if (all.equals(move.getRanOut())) {
                        if (one.isStaple() && one.getLevel() == StapleLevel.OUT && move.getLevelBefore() != null) {
                            one.setLevel(move.getLevelBefore());
                            save(one);
                        }
                        moveRepository.delete(move, true);
                    }
                }
            }
        }
        return lot(own(item));
    }

    @Override
    @CommonTxReadOnly
    public List<Lot> usedUp(int limit) throws Exception {
        Set<Object> seen = new HashSet<>();
        for (Lot lot : stock()) {
            if (!lot.item().isStaple() || lot.item().getLevel() != StapleLevel.OUT) {
                seen.addAll(whatItIs(lot.item()));
            }
        }
        List<Lot> used = new ArrayList<>();
        for (Lot lot : lots(getRepository().findLatest(currentUser, LOOSE_WINDOW))) {
            StockItem item = lot.item();
            if (used.size() >= limit) {
                break;
            }
            if (item.isInBasket() || item.getFood() != null && seen.contains(item.getFood().getId())) {
                continue;
            }
            Set<?> what = whatItIs(item);
            if (!what.isEmpty() && Collections.disjoint(seen, what)) {
                seen.addAll(what);
                used.add(lot);
            }
        }
        return used;
    }

    /** What two lots of the same have in common: the ids of the food and its versions, else the name. */
    private Set<?> whatItIs(StockItem item) throws Exception {
        return item.getFood() != null ? sameFood((Food) Hibernate.unproxy(item.getFood()))
                : item.getName() == null ? Set.of() : Set.of(item.getName().strip().toLowerCase(Locale.ROOT));
    }

    @Override
    @CommonTxReadOnly
    public List<DiaryEntry> tookLast(Collection<DiaryEntry> logged) throws Exception {
        Map<Long, List<Taken>> taken = takenBy(logged);
        List<DiaryEntry> last = new ArrayList<>();
        Set<Long> told = new HashSet<>();
        for (DiaryEntry entry : logged) {
            if (taken.containsKey(entry.getId()) && ofFood((Food) Hibernate.unproxy(entry.getFood())).isEmpty()
                    && told.add(entry.getFood().getId())) {
                last.add(entry);
            }
        }
        return last;
    }

    @Override
    @CommonTx
    public Lot undoThrowAway(StockItem item) throws Exception {
        StockItem current = own(item);
        List<StockMove> moves = moveRepository.findByItem(current);
        for (StockMove move : moves.reversed()) {
            if (move.getKind() == StockMoveKind.THROWN_AWAY) {
                moveRepository.delete(move, true);
                current.setStatus(StockStatus.OPEN);
                break;
            }
        }
        return lot(save(current));
    }

    @Override
    @CommonTx
    public Lot move(StockItem item, StockPlace place, Double amount, boolean frozen) throws Exception {
        StockItem current = open(item);
        StockPlace target = placeService.place(place == null ? null : place.getUuid());
        StoragePlace before = current.getPlace() == null ? null : current.getPlace().getKind();
        StockItem moved = part(current, amount);
        boolean elsewhere = moved.getPlace() == null || !moved.getPlace().getId().equals(target.getId());
        moved.setPlace(target);
        if (frozen && target.getKind() == StoragePlace.FREEZER) {
            moved.setFrozenOn(today());
            date(moved, null, null);
        } else if (elsewhere && before == StoragePlace.FREEZER && target.getKind() != StoragePlace.FREEZER
                && moved.getFrozenOn() != null) {
            // thawed: neither the freezer's days nor the date printed before say anything now
            moved.setFrozenOn(null);
            date(moved, null, null);
        } else if (elsewhere && before != target.getKind() && moved.getDateKind() == StockDateKind.ESTIMATED) {
            // an estimate is for the place it was made for
            date(moved, null, null);
        }
        if (moved.getUntilDay() == null && moved.getFood() != null) {
            Estimate estimate = rememberedEstimate(moved.getFood(), target.getKind());
            if (estimate != null) {
                applyEstimate(moved, estimate);
            }
        }
        return lot(save(moved));
    }

    /** The lot itself for all of it ({@code null}), else so much of it as a lot of its own. */
    private StockItem part(StockItem item, Double amount) throws Exception {
        touch(item);
        double left = left(sum(item));
        if (amount == null || item.isStaple() || amount >= left - NOTHING) {
            return item;
        }
        if (checkedAmount(amount) < NOTHING) {
            throw new IllegalArgumentException("The amount must be more than 0");
        }
        return split(item, amount, StockMoveKind.MOVED, today(), null, null);
    }

    @Override
    @CommonTx
    public Lot putAway(StockItem item, StockPlace place, Double amount, LocalDate until, StockDateKind kind,
                       boolean frozen) throws Exception {
        StockItem current = open(item);
        StockItem staple = staple(current);
        if (staple != null) {
            // the pantry's salt is there again: nothing to count
            staple.setLevel(StapleLevel.HAVE);
            if (place != null) {
                staple.setPlace(placeService.place(place.getUuid()));
            }
            if (until != null) {
                date(staple, until, kind);
            }
            staple = save(staple);
            delete(current, false);
            return lot(staple);
        }
        StockItem part = part(current, amount);
        if (until != null) {
            date(part, until, kind);
            save(part);
        }
        return move(part, place, null, frozen);
    }

    /** The staple the user keeps of the lot's food, {@code null} when they don't (or it is the lot itself). */
    private StockItem staple(StockItem item) throws Exception {
        if (item.getFood() == null || item.isStaple()) {
            return null;
        }
        for (StockItem other : getRepository().findByFoods(currentUser, sameFood(item.getFood()))) {
            if (other.isStaple() && other.getStatus() == StockStatus.OPEN && !other.isInBasket()) {
                return other;
            }
        }
        return null;
    }

    // --- the diary ---

    @Override
    @CommonTx
    public void follow(DiaryEntry entry, boolean eatenNow) throws Exception {
        if (entry == null || entry.getId() == null) {
            return;
        }
        List<StockMove> moves = moveRepository.findByEntry(entry);
        Food food = entry.getFood() == null ? null : (Food) Hibernate.unproxy(entry.getFood());
        Double wanted = food == null || food.isRecipe() || entry.isDeleted() || entry.isPlanned() || entry.isNotFromStock()
                ? null : food.isPerUnit() ? Double.valueOf(entry.getFactor()) : entry.getGrams();
        if (wanted == null || wanted <= 0) {
            release(moves);
            return;
        }
        if (moves.isEmpty()) {
            // what an imported file says was eaten long ago is not taken off today's stock
            if (eatenNow && entry.getMatchMethod() != MatchMethod.IMPORT) {
                take(entry, food, wanted);
            }
            return;
        }
        Set<Long> same = sameFood(food);
        for (StockMove move : moves) {
            if (move.getKind() == StockMoveKind.EATEN && (move.getItem().getFood() == null
                    || !same.contains(move.getItem().getFood().getId())
                    || move.getWanted() == null || Math.abs(move.getWanted() - wanted) > 0.001)) {
                release(moves);
                take(entry, food, wanted);
                return;
            }
        }
    }

    /** Takes back what an entry did: the food is there again, a package it opened is closed again. */
    private void release(List<StockMove> moves) throws Exception {
        Set<Long> opened = new HashSet<>();
        for (StockMove move : moves) {
            if (move.getKind() == StockMoveKind.OPENED && move.getAmount() > 0) {
                opened.add(move.getItem().getId());
            }
            moveRepository.delete(move, true);
        }
        for (Long id : opened) {
            StockItem item = find(id);
            if (item != null && moveRepository.findByItem(item).isEmpty()) {
                getRepository().delete(item, true);
            }
        }
    }

    private void take(DiaryEntry entry, Food food, double wanted) throws Exception {
        LocalDate day = entry.getDay();
        // the entry as this session holds it
        DiaryEntry taking = entryRepository.find(entry.getId());
        double need = wanted;
        for (Lot lot : ofFood(food)) {
            if (need <= 1e-6) {
                return;
            }
            StockItem item = lot.item();
            Double one = StockService.measureOfOne(item);
            if (one == null || item.getBoughtOn() != null && item.getBoughtOn().isAfter(day)) {
                continue;
            }
            double grams = Math.min(need, lot.left() * one);
            need -= grams;
            takeOff(lot, grams / one, day, taking, wanted, null);
        }
    }

    /** Takes so much of the lot, in its unit, for a diary entry or a cooking. */
    private void takeOff(Lot lot, double amount, LocalDate day, DiaryEntry entry, Double wanted, Cooking cooking)
            throws Exception {
        StockItem item = lot.item();
        touch(item, true);
        double whole = Math.floor(amount + NOTHING);
        double part = amount - whole;
        if (item.getUnit() != StockUnit.PACKAGE || item.getOpenedOn() != null || part < NOTHING
                || lot.left() - amount < NOTHING) {
            use(item, amount, day, entry, wanted, cooking);
            return;
        }
        // whole packages from the lot, the rest from one that is opened for it
        if (whole > 0) {
            use(item, whole, day, entry, wanted, cooking);
        }
        StockItem opened = split(item, Math.min(1, lot.left() - whole), StockMoveKind.OPENED, day, entry, cooking);
        use(opened, part, day, entry, wanted, cooking);
    }

    private void use(StockItem item, double amount, LocalDate day, DiaryEntry entry, Double wanted, Cooking cooking)
            throws Exception {
        Double one = StockService.measureOfOne(item);
        StockMove move = move(item, cooking == null ? StockMoveKind.EATEN : StockMoveKind.COOKED, -amount, day, entry, null,
                one == null ? null : Double.valueOf(amount * one), null);
        move.setWanted(wanted);
        move.setCooking(cooking);
        moveRepository.save(move);
    }

    // --- cooking ---

    @Override
    @CommonTx
    public List<Taken> cook(Cooking cooking, Map<String, Double> takes) throws Exception {
        if (cooking == null || cooking.getId() == null || cooking.getOwner() == null
                || !cooking.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a cooking of the user");
        }
        for (Map.Entry<String, Double> take : takes.entrySet()) {
            Lot lot = lot(take.getKey());
            double amount = Math.min(checkedAmount(take.getValue()), lot.left());
            if (!lot.item().isStaple() && !lot.item().isInBasket() && lot.item().getStatus() == StockStatus.OPEN
                    && amount >= NOTHING) {
                takeOff(lot, amount, cooking.getDay(), null, null, cooking);
            }
        }
        return takenBy(cooking);
    }

    @Override
    @CommonTxReadOnly
    public List<Taken> takenBy(Cooking cooking) throws Exception {
        List<Taken> taken = new ArrayList<>();
        for (StockMove move : cooking == null || cooking.getId() == null ? List.<StockMove>of()
                : moveRepository.findByCooking(cooking)) {
            if (move.getKind() == StockMoveKind.COOKED) {
                taken.add(new Taken(loaded((StockItem) Hibernate.unproxy(find(move.getItem().getId()))), -move.getAmount(),
                        move.getGrams()));
            }
        }
        return taken;
    }

    @Override
    @CommonTx
    public void replaceFood(Food from, Food to) throws Exception {
        for (StockItem item : getRepository().findByFoods(currentUser, List.of(from.getId()))) {
            item.setFood(to);
            item.setName(to.getName());
            save(item);
        }
        for (StockLink link : linkRepository.findByFood(currentUser, from)) {
            link.setFood(to);
            linkRepository.save(link);
        }
        for (ShoppingItem row : shoppingRepository.findByFood(currentUser, from)) {
            row.setFood(to);
            row.setText(to.getName());
            if (from.sameUuid().equals(row.getNeed())) {
                row.setNeed(to.sameUuid());
            }
            shoppingRepository.save(row);
        }
        for (PlannedRecipe planned : to.isRecipe() ? planRepository.findByRecipe(currentUser, from) : List.<PlannedRecipe>of()) {
            planned.setRecipe(to);
            planRepository.save(planned);
        }
        // what stood for the one food in the recipes stands for the other now
        Set<String> said = new HashSet<>();
        for (StockLink link : linkRepository.findByShop(currentUser, StockLinkKind.STANDS_FOR, "")) {
            boolean moved = link.getText().equals(from.sameUuid());
            if (moved) {
                link.setText(to.sameUuid());
                link.setPrinted(StringUtils.abbreviate(to.getName(), ShopTexts.MAX_TEXT));
            }
            if (link.getText().equals(link.getFood().sameUuid()) || !said.add(link.getText() + " " + link.getFood().getId())) {
                // it stands for itself, or was said already
                linkRepository.delete(link, true);
            } else if (moved) {
                linkRepository.save(link);
            }
        }
    }

    @Override
    @CommonTx
    public void setFromStock(DiaryEntry entry, boolean fromStock) throws Exception {
        DiaryEntry current = entry == null || entry.getUuid() == null ? null
                : entryRepository.findByUuid(entry.getUuid(), currentUser);
        if (current == null || current.isDeleted()) {
            throw new IllegalArgumentException("Not an entry of the user");
        }
        current.setNotFromStock(!fromStock);
        current = entryRepository.save(current);
        follow(current, true);
    }

    @Override
    @CommonTxReadOnly
    public Map<Long, List<Taken>> takenBy(Collection<DiaryEntry> entries) throws Exception {
        Map<Long, List<Taken>> taken = new HashMap<>();
        List<Long> ids = entries.stream().map(DiaryEntry::getId).filter(Objects::nonNull).toList();
        for (StockMove move : ids.isEmpty() ? List.<StockMove>of() : moveRepository.findTaken(ids)) {
            taken.computeIfAbsent(move.getEntry().getId(), id -> new ArrayList<>())
                    .add(new Taken(loaded((StockItem) Hibernate.unproxy(find(move.getItem().getId()))), -move.getAmount(),
                            move.getGrams()));
        }
        return taken;
    }

    @Override
    @CommonTxReadOnly
    public List<Thrown> thrownAway(LocalDate from, LocalDate to) throws Exception {
        List<Thrown> thrown = new ArrayList<>();
        for (StockMove move : moveRepository.findByKind(currentUser, StockMoveKind.THROWN_AWAY, from, to)) {
            StockItem item = loaded((StockItem) Hibernate.unproxy(find(move.getItem().getId())));
            double amount = -move.getAmount();
            Double one = item.getFood() != null && item.getFood().isPerUnit() ? null : StockService.measureOfOne(item);
            thrown.add(new Thrown(item, move.getDay(), amount, one == null ? null : amount * one,
                    item.getPrice() == null || item.isStaple() ? null : amount * item.getPrice(), item.getCurrency()));
        }
        return thrown;
    }

    // --- checks ---

    private static double checkedAmount(double amount) {
        if (!(amount >= 0) || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException("Not an amount: " + amount);
        }
        return amount;
    }

    private static double checkedSize(double size) {
        if (!(size > 0) || size > MAX_AMOUNT) {
            throw new IllegalArgumentException("Not a size: " + size);
        }
        return size;
    }

    private static int checkedDays(int days) {
        if (days < 0 || days > MAX_DAYS) {
            throw new IllegalArgumentException("0 to " + MAX_DAYS + " days");
        }
        return days;
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
