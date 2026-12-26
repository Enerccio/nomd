package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.ReceiptLineKind;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.ShoppingItemStatus;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockMoveKind;
import com.github.enerccio.nomd.domain.collections.StockStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.repository.CookingRepository;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.repository.PlannedRecipeRepository;
import com.github.enerccio.nomd.domain.repository.ReceiptRepository;
import com.github.enerccio.nomd.domain.repository.ShoppingItemRepository;
import com.github.enerccio.nomd.domain.repository.StockItemRepository;
import com.github.enerccio.nomd.domain.repository.StockMoveRepository;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockTransferService;
import com.github.enerccio.nomd.domain.transfer.NomdFile;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

public class StockTransferServiceImpl implements StockTransferService {

    @Autowired
    private User currentUser;

    @Autowired
    private StockPlaceService placeService;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockItemRepository itemRepository;

    @Autowired
    private StockMoveRepository moveRepository;

    @Autowired
    private CookingRepository cookingRepository;

    @Autowired
    private DiaryEntryRepository entryRepository;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private ReceiptRepository receiptRepository;

    @Autowired
    private StockLinkService linkService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private CookingService cookingService;

    @Autowired
    private PlannedRecipeRepository planRepository;

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private ShoppingItemRepository shoppingRepository;

    @Autowired
    private ShoppingListService listService;

    @Override
    @CommonTxReadOnly
    public NomdFile.Inventory export(Function<Food, NomdFile.FoodRef> ref) throws Exception {
        List<StockItem> items = itemRepository.findAll(currentUser);
        List<NomdFile.ReceiptEntry> receipts = exportReceipts(ref);
        List<NomdFile.ReceiptTextEntry> texts = new ArrayList<>();
        for (StockLink link : linkService.links()) {
            texts.add(new NomdFile.ReceiptTextEntry(link.getShopName(), link.getPrinted(), ref.apply(link.getFood()),
                    link.getSize()));
        }
        List<NomdFile.StandInEntry> standIns = new ArrayList<>();
        for (StockLink link : linkService.standInLinks()) {
            Food named = foodService.findVisible(link.getText());
            if (named != null && !named.isDeleted()) {
                standIns.add(new NomdFile.StandInEntry(ref.apply(named), ref.apply(link.getFood())));
            }
        }
        List<NomdFile.CookingEntry> cookings = new ArrayList<>();
        for (Cooking cooking : cookingRepository.findMine(currentUser)) {
            Food recipe = cooking.getRecipe() == null ? null : foodService.find(cooking.getRecipe().getId());
            cookings.add(new NomdFile.CookingEntry(cooking.getUuid(), recipe == null || recipe.isDeleted() ? null
                    : ref.apply(recipe), cooking.getName(), text(cooking.getDay()), cooking.getShare(), cooking.getAmount(),
                    cooking.getPortion(), taken(moveRepository.findByCooking(cooking))));
        }
        List<NomdFile.PlannedEntry> planned = new ArrayList<>();
        for (PlannedRecipe plan : planRepository.findAll(currentUser)) {
            Food recipe = foodService.find(plan.getRecipe().getId());
            if (!recipe.isDeleted()) {
                planned.add(new NomdFile.PlannedEntry(plan.getUuid(), ref.apply(recipe), text(plan.getDay()), plan.getShare(),
                        plan.getAmount(), plan.getPortion(), plan.isShopping() ? true : null,
                        plan.isOpen() ? null : plan.getCooking().getUuid()));
            }
        }
        List<NomdFile.ShoppingEntry> shopping = new ArrayList<>();
        for (ShoppingItem row : shoppingRepository.findByStatus(currentUser, List.of(ShoppingItemStatus.OPEN,
                ShoppingItemStatus.DISMISSED))) {
            Food food = row.getFood() == null ? null : foodService.find(row.getFood().getId());
            Food need = row.getNeed() == null ? null : foodService.findVisible(row.getNeed());
            shopping.add(new NomdFile.ShoppingEntry(row.getUuid(), food == null ? null : ref.apply(food), row.getText(),
                    lower(row.getUnit()), row.getAmount(), row.getSize(), lower(row.getOrigin()), row.isOwn() ? true : null,
                    row.isNotFood() ? true : null, row.getStatus() == ShoppingItemStatus.DISMISSED ? true : null,
                    row.getPlans().isEmpty() ? null : row.getPlans(), need == null ? null : ref.apply(need)));
        }
        if (items.isEmpty() && receipts.isEmpty() && texts.isEmpty() && standIns.isEmpty() && cookings.isEmpty()
                && planned.isEmpty() && shopping.isEmpty()) {
            return null;
        }
        List<NomdFile.PlaceEntry> places = new ArrayList<>();
        for (StockPlace place : placeService.findAllForUser()) {
            if (!place.isDeleted()) {
                places.add(new NomdFile.PlaceEntry(place.getUuid(), place.getName(), lower(place.getKind()),
                        place.isWaiting() ? true : null));
            }
        }
        List<NomdFile.StockEntry> entries = new ArrayList<>();
        for (StockItem item : items) {
            List<NomdFile.StockMoveEntry> moves = new ArrayList<>();
            for (StockMove move : moveRepository.findByItem(item)) {
                // what an entry ate or a cooking took is written with it
                if (!isTaking(move)) {
                    moves.add(new NomdFile.StockMoveEntry(lower(move.getKind()), move.getAmount(), text(move.getDay()),
                            move.getGrams()));
                }
            }
            StockPlace place = item.isInBasket() || item.getPlace() == null || item.getPlace().isDeleted() ? null
                    : item.getPlace();
            entries.add(new NomdFile.StockEntry(item.getUuid(), item.getFood() == null ? null : ref.apply(item.getFood()),
                    item.getName(), item.getBarcode(), place == null ? null : place.getUuid(), lower(item.getUnit()),
                    item.getSize(), lower(item.getLevel()), text(item.getUntilDay()), lower(item.getDateKind()),
                    text(item.getOpenedOn()), item.getOpenDays(), text(item.getBoughtOn()), text(item.getFrozenOn()),
                    item.getEstimatedDays(), text(item.getEstimatedFrom()), item.getEstimateNote(), item.getPrice(),
                    item.getCurrency(), item.getNote(), item.getStatus() == StockStatus.THROWN_AWAY ? true : null, moves,
                    item.getReceipt(), item.getReceiptLine()));
        }
        return new NomdFile.Inventory(places, entries, receipts.isEmpty() ? null : receipts,
                texts.isEmpty() ? null : texts, standIns.isEmpty() ? null : standIns, cookings.isEmpty() ? null : cookings,
                planned.isEmpty() ? null : planned, shopping.isEmpty() ? null : shopping);
    }

    /** Whether the move is what a diary entry or a cooking took. */
    private static boolean isTaking(StockMove move) {
        return move.getKind() == StockMoveKind.EATEN && move.getEntry() != null
                || move.getKind() == StockMoveKind.COOKED && move.getCooking() != null;
    }

    /** The confirmed receipts, the oldest first. */
    private List<NomdFile.ReceiptEntry> exportReceipts(Function<Food, NomdFile.FoodRef> ref) throws Exception {
        List<NomdFile.ReceiptEntry> receipts = new ArrayList<>();
        for (Receipt receipt : receiptService.latest(Integer.MAX_VALUE).reversed()) {
            if (!receipt.isDone()) {
                continue;
            }
            List<NomdFile.ReceiptLineEntry> lines = new ArrayList<>();
            for (ReceiptLine line : receipt.getLines()) {
                Food food = line.food() == null ? null : foodService.findVisible(line.food());
                lines.add(new NomdFile.ReceiptLineEntry(line.text(), line.name(), lower(line.kind()),
                        food == null ? null : ref.apply(food), lower(line.unit()), line.amount(), line.size(), line.price(),
                        line.discount(), line.out() ? true : null));
            }
            receipts.add(new NomdFile.ReceiptEntry(receipt.getUuid(), receipt.getShop(), text(receipt.getDay()),
                    receipt.getTime() == null ? null : receipt.getTime().toString(), receipt.getTotal(),
                    receipt.getDiscount(), receipt.getCurrency(), lines));
        }
        return receipts;
    }

    private void loadReceipts(List<NomdFile.ReceiptEntry> entries, FoodOf foods, Consumer<String> warn) throws Exception {
        for (NomdFile.ReceiptEntry entry : entries == null ? List.<NomdFile.ReceiptEntry>of() : entries) {
            if (entry == null || blank(entry.id())) {
                warn.accept("A receipt without an id was left out");
                continue;
            }
            String what = "Receipt " + (blank(entry.shop()) ? entry.id() : "\"" + entry.shop() + "\"");
            Receipt receipt = receiptRepository.findByUuid(entry.id(), currentUser);
            if (receipt == null) {
                receipt = new Receipt();
                if (!receiptRepository.isTaken(entry.id())) {
                    receipt.setUuid(entry.id());
                }
            }
            receipt.setStatus(ReceiptStatus.DONE);
            receipt.setShop(trim(entry.shop()));
            receipt.setDay(date(warn, what, entry.day()));
            LocalTime time = null;
            if (!blank(entry.time())) {
                try {
                    time = LocalTime.parse(entry.time().strip());
                } catch (DateTimeParseException e) {
                    warn.accept(what + ": the time \"" + entry.time() + "\" is not HH:mm; left out");
                }
            }
            receipt.setTime(time);
            receipt.setTotal(entry.total());
            receipt.setDiscount(entry.discount());
            receipt.setCurrency(trim(entry.currency()));
            List<ReceiptLine> lines = new ArrayList<>();
            for (NomdFile.ReceiptLineEntry line : entry.lines() == null ? List.<NomdFile.ReceiptLineEntry>of()
                    : entry.lines()) {
                if (line == null) {
                    continue;
                }
                Food food = line.food() == null ? null : foods.find(what, line.food());
                lines.add(new ReceiptLine(lines.size() + 1, trim(line.text()), trim(line.name()),
                        parse(warn, what, line.kind(), ReceiptLineKind.class), parse(warn, what, line.unit(), StockUnit.class),
                        line.amount(), line.size(), line.price(), line.discount(), food == null ? null : food.getUuid(), null,
                        null, Boolean.TRUE.equals(line.out())));
            }
            receipt.setLines(lines);
            receiptService.save(receipt);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<NomdFile.StockTaken> taken(DiaryEntry entry) throws Exception {
        return taken(moveRepository.findByEntry(entry));
    }

    private static List<NomdFile.StockTaken> taken(List<StockMove> moves) {
        List<NomdFile.StockTaken> taken = new ArrayList<>();
        for (StockMove move : moves) {
            if (isTaking(move) && !move.getItem().isDeleted()) {
                taken.add(new NomdFile.StockTaken(move.getItem().getUuid(), -move.getAmount(), move.getGrams()));
            }
        }
        return taken.isEmpty() ? null : taken;
    }

    @Override
    @CommonTx
    public Map<String, StockItem> load(NomdFile.Inventory inventory, FoodOf foods, Consumer<String> warn) throws Exception {
        Map<String, StockPlace> places = loadPlaces(inventory.places(), warn);
        StockPlace waiting = placeService.waiting();
        Map<String, StockItem> loaded = new LinkedHashMap<>();
        for (NomdFile.StockEntry entry : inventory.items() == null ? List.<NomdFile.StockEntry>of() : inventory.items()) {
            if (entry == null || blank(entry.id())) {
                warn.accept("A food of the inventory without an id was left out");
                continue;
            }
            String what = "Inventory, " + (blank(entry.name()) ? entry.id() : "\"" + entry.name() + "\"");
            Food food = entry.food() == null ? null : foods.find(what, entry.food());
            if (entry.food() != null && food == null || food == null && blank(entry.name()) && blank(entry.barcode())) {
                if (entry.food() == null) {
                    warn.accept(what + ": neither a food nor a name; left out");
                }
                continue;
            }
            StockItem item = itemRepository.findByUuid(entry.id(), currentUser);
            if (item == null) {
                item = new StockItem();
                // its id stays its id where it can, so that the file is recognised again
                if (!itemRepository.isTaken(entry.id())) {
                    item.setUuid(entry.id());
                }
            }
            item.setFood(food);
            item.setName(food == null ? trim(entry.name()) : food.getName());
            item.setBarcode(Food.normalizeBarcode(entry.barcode()));
            item.setPlace(places.getOrDefault(entry.place() == null ? "" : entry.place(), waiting));
            StockUnit unit = parse(warn, what, entry.unit(), StockUnit.class);
            item.setUnit(unit == null ? StockUnit.PACKAGE : unit);
            item.setSize(entry.size() != null && entry.size() > 0 ? entry.size() : null);
            StapleLevel level = parse(warn, what, entry.level(), StapleLevel.class);
            item.setLevel(item.isStaple() ? level == null ? StapleLevel.HAVE : level : null);
            item.setUntilDay(date(warn, what, entry.until()));
            StockDateKind kind = parse(warn, what, entry.dateKind(), StockDateKind.class);
            item.setDateKind(item.getUntilDay() == null ? null : kind == null ? StockDateKind.BEST_BEFORE : kind);
            item.setOpenedOn(date(warn, what, entry.openedOn()));
            item.setOpenDays(entry.openDays());
            item.setBoughtOn(date(warn, what, entry.boughtOn()));
            item.setFrozenOn(date(warn, what, entry.frozenOn()));
            item.setEstimatedDays(entry.estimatedDays());
            item.setEstimatedFrom(date(warn, what, entry.estimatedFrom()));
            item.setEstimateNote(trim(entry.estimateNote()));
            if (entry.estimatedDays() != null && item.getOpenedOn() == null && item.getPlace().getKind() != null) {
                item.rememberEstimate(item.getPlace().getKind(), entry.estimatedDays(), entry.estimateNote());
            }
            item.setPrice(entry.price());
            item.setCurrency(trim(entry.currency()));
            item.setReceipt(trim(entry.receipt()));
            item.setReceiptLine(entry.receiptLine());
            item.setNote(trim(entry.note()));
            item.setStatus(Boolean.TRUE.equals(entry.thrownAway()) ? StockStatus.THROWN_AWAY : StockStatus.OPEN);
            item = stockService.save(item);
            for (StockMove old : moveRepository.findByItem(item)) {
                // what cookings took is written again with them
                if (old.getEntry() == null || old.getKind() != StockMoveKind.EATEN) {
                    moveRepository.delete(old, true);
                }
            }
            for (NomdFile.StockMoveEntry move : entry.moves() == null ? List.<NomdFile.StockMoveEntry>of() : entry.moves()) {
                StockMoveKind done = move == null ? null : parse(warn, what, move.kind(), StockMoveKind.class);
                if (done == null || !finite(move.amount())) {
                    warn.accept(what + ": a move without a kind or an amount was left out");
                    continue;
                }
                save(item, done, move.amount(), date(warn, what, move.day()), null, move.grams(), null, null);
            }
            loaded.put(entry.id(), item);
        }
        loadReceipts(inventory.receipts(), foods, warn);
        for (NomdFile.ReceiptTextEntry text : inventory.receiptTexts() == null ? List.<NomdFile.ReceiptTextEntry>of()
                : inventory.receiptTexts()) {
            Food food = text == null || blank(text.text()) || text.food() == null ? null
                    : foods.find("Receipt text \"" + text.text() + "\"", text.food());
            if (food != null) {
                linkService.learn(text.shop(), text.text(), food, text.size());
            }
        }
        for (NomdFile.StandInEntry entry : inventory.standIns() == null ? List.<NomdFile.StandInEntry>of()
                : inventory.standIns()) {
            Food named = entry == null || entry.food() == null ? null : foods.find("What stands for a food", entry.food());
            Food atHome = named == null || entry.atHome() == null ? null
                    : foods.find("What stands for \"" + named.getName() + "\"", entry.atHome());
            if (atHome != null && !named.sameUuid().equals(atHome.sameUuid())) {
                linkService.standFor(named, atHome);
            }
        }
        loadCookings(inventory.cookings(), foods, loaded, warn);
        loadShopping(inventory.shopping(), foods, loadPlanned(inventory.planned(), foods, warn), warn);
        return loaded;
    }

    /** The planned recipes of the file, by their id there. */
    private Map<String, String> loadPlanned(List<NomdFile.PlannedEntry> entries, FoodOf foods, Consumer<String> warn)
            throws Exception {
        Map<String, String> loaded = new HashMap<>();
        for (NomdFile.PlannedEntry entry : entries == null ? List.<NomdFile.PlannedEntry>of() : entries) {
            Food recipe = entry == null || blank(entry.id()) || entry.recipe() == null ? null
                    : foods.find("Planned recipe", entry.recipe());
            if (recipe == null || !recipe.isRecipe()) {
                warn.accept("A planned recipe without an id or its recipe was left out");
                continue;
            }
            PlannedRecipe planned = planRepository.findByUuid(entry.id(), currentUser);
            if (planned == null) {
                planned = new PlannedRecipe();
                if (!planRepository.isTaken(entry.id())) {
                    planned.setUuid(entry.id());
                }
            }
            planned.setRecipe(recipe);
            planned.setName(recipe.getName());
            planned.setDay(date(warn, "Planned recipe \"" + recipe.getName() + "\"", entry.day()));
            planned.setShare(entry.share());
            planned.setAmount(entry.amount());
            planned.setPortion(trim(entry.portion()));
            planned.setShopping(Boolean.TRUE.equals(entry.shopping()));
            planned.setCooking(blank(entry.cooking()) ? null : cookingRepository.findByUuid(entry.cooking(), currentUser));
            loaded.put(entry.id(), planService.save(planned).getUuid());
        }
        return loaded;
    }

    private void loadShopping(List<NomdFile.ShoppingEntry> entries, FoodOf foods, Map<String, String> plans,
                              Consumer<String> warn) throws Exception {
        for (NomdFile.ShoppingEntry entry : entries == null ? List.<NomdFile.ShoppingEntry>of() : entries) {
            String what = "Shopping list" + (entry == null || blank(entry.text()) ? "" : ", \"" + entry.text() + "\"");
            Food food = entry == null || entry.food() == null ? null : foods.find(what, entry.food());
            if (entry == null || blank(entry.id()) || food == null && blank(entry.text())) {
                warn.accept(what + ": a row without an id, a food or words was left out");
                continue;
            }
            ShoppingItem row = shoppingRepository.findByUuid(entry.id(), currentUser);
            if (row == null) {
                row = new ShoppingItem();
                if (!shoppingRepository.isTaken(entry.id())) {
                    row.setUuid(entry.id());
                }
            }
            row.open();
            if (Boolean.TRUE.equals(entry.dismissed())) {
                row.setStatus(ShoppingItemStatus.DISMISSED);
            }
            row.setFood(food);
            row.setText(food == null ? trim(entry.text()) : food.getName());
            StockUnit unit = parse(warn, what, entry.unit(), StockUnit.class);
            row.setAmount(finite(entry.amount()) && entry.amount() > 0 ? entry.amount() : null);
            row.setUnit(row.getAmount() == null ? null : unit == null ? StockUnit.PACKAGE : unit);
            row.setSize(finite(entry.size()) && entry.size() > 0 ? entry.size() : null);
            ShoppingItemOrigin origin = parse(warn, what, entry.origin(), ShoppingItemOrigin.class);
            row.setOrigin(origin == null ? ShoppingItemOrigin.HAND : origin);
            row.setOwn(Boolean.TRUE.equals(entry.own()));
            row.setNotFood(Boolean.TRUE.equals(entry.notFood()));
            row.setPlans(entry.plans() == null ? List.of()
                    : entry.plans().stream().map(plans::get).filter(Objects::nonNull).toList());
            Food need = entry.need() == null ? null : foods.find(what, entry.need());
            row.setNeed(need == null ? null : need.sameUuid());
            listService.save(row);
        }
    }

    private void loadCookings(List<NomdFile.CookingEntry> entries, FoodOf foods, Map<String, StockItem> items,
                              Consumer<String> warn) throws Exception {
        for (NomdFile.CookingEntry entry : entries == null ? List.<NomdFile.CookingEntry>of() : entries) {
            if (entry == null || blank(entry.id())) {
                warn.accept("A cooking without an id was left out");
                continue;
            }
            String what = "Cooking" + (blank(entry.name()) ? " " + entry.id() : " \"" + entry.name() + "\"");
            Cooking cooking = cookingRepository.findByUuid(entry.id(), currentUser);
            if (cooking == null) {
                cooking = new Cooking();
                if (!cookingRepository.isTaken(entry.id())) {
                    cooking.setUuid(entry.id());
                }
            }
            LocalDate day = date(warn, what, entry.day());
            cooking.setDay(day == null ? stockService.today() : day);
            cooking.setRecipe(entry.recipe() == null ? null : foods.find(what, entry.recipe()));
            cooking.setName(trim(entry.name()));
            cooking.setShare(entry.share());
            cooking.setAmount(entry.amount());
            cooking.setPortion(trim(entry.portion()));
            cooking = cookingService.save(cooking);
            for (StockMove old : moveRepository.findByCooking(cooking)) {
                if (old.getKind() == StockMoveKind.COOKED) {
                    moveRepository.delete(old, true);
                }
            }
            for (NomdFile.StockTaken part : entry.taken() == null ? List.<NomdFile.StockTaken>of() : entry.taken()) {
                StockItem item = part == null || part.item() == null ? null : items.get(part.item());
                if (item != null && finite(part.amount())) {
                    save(itemRepository.find(item.getId()), StockMoveKind.COOKED, -part.amount(), cooking.getDay(), null,
                            part.grams(), null, cooking);
                }
            }
        }
    }

    /** The places of the file: by their id, else those of the same name and kind, else new ones. */
    private Map<String, StockPlace> loadPlaces(List<NomdFile.PlaceEntry> entries, Consumer<String> warn) throws Exception {
        Map<String, StockPlace> places = new HashMap<>();
        for (NomdFile.PlaceEntry entry : entries == null ? List.<NomdFile.PlaceEntry>of() : entries) {
            if (entry == null || blank(entry.id())) {
                continue;
            }
            if (Boolean.TRUE.equals(entry.waiting())) {
                places.put(entry.id(), placeService.waiting());
                continue;
            }
            if (blank(entry.name())) {
                warn.accept("A place of the inventory without a name was left out");
                continue;
            }
            StoragePlace kind = parse(warn, "\"" + entry.name() + "\"", entry.kind(), StoragePlace.class);
            StockPlace found = null;
            for (StockPlace place : placeService.places()) {
                if (place.getUuid().equals(entry.id()) || found == null && !place.isWaiting()
                        && place.getName().equalsIgnoreCase(entry.name().strip()) && (kind == null || kind == place.getKind())) {
                    found = place;
                }
            }
            places.put(entry.id(), found != null ? found : placeService.add(entry.name(), kind));
        }
        return places;
    }

    @Override
    @CommonTx
    public void loadTaken(DiaryEntry entry, List<NomdFile.StockTaken> taken, Map<String, StockItem> items) throws Exception {
        DiaryEntry current = entryRepository.find(entry.getId());
        Double wanted = current.getFood().isPerUnit() ? Double.valueOf(current.getFactor()) : current.getGrams();
        for (NomdFile.StockTaken part : taken) {
            StockItem item = part == null || part.item() == null ? null : items.get(part.item());
            if (item != null && finite(part.amount())) {
                save(itemRepository.find(item.getId()), StockMoveKind.EATEN, -part.amount(), current.getDay(), current,
                        part.grams(), wanted, null);
            }
        }
    }

    private void save(StockItem item, StockMoveKind kind, double amount, LocalDate day, DiaryEntry entry, Double grams,
                      Double wanted, Cooking cooking) throws Exception {
        StockMove move = new StockMove();
        move.setCooking(cooking);
        move.setOwner(item.getOwner());
        move.setItem(item);
        move.setKind(kind);
        move.setAmount(amount);
        move.setDay(day == null ? stockService.today() : day);
        move.setEntry(entry);
        move.setGrams(grams);
        move.setWanted(wanted);
        moveRepository.save(move);
    }

    private static boolean finite(Double value) {
        return value != null && !value.isNaN() && !value.isInfinite();
    }

    private static <E extends Enum<E>> E parse(Consumer<String> warn, String what, String value, Class<E> type) {
        if (blank(value)) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            warn.accept(what + ": unknown \"" + value + "\"; left out");
            return null;
        }
    }

    private static LocalDate date(Consumer<String> warn, String what, String text) {
        if (blank(text)) {
            return null;
        }
        try {
            return LocalDate.parse(text.strip());
        } catch (DateTimeParseException e) {
            warn.accept(what + ": the date \"" + text + "\" is not YYYY-MM-DD; left out");
            return null;
        }
    }

    private static String lower(Enum<?> value) {
        return value == null ? null : value.name().toLowerCase(Locale.ROOT);
    }

    private static String text(LocalDate day) {
        return day == null ? null : day.toString();
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    private static String trim(String text) {
        return blank(text) ? null : text.strip();
    }
}
