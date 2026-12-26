package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.ProductReading;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService.DateRead;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.nomd.domain.service.ReceiptReadingService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.RecipePlanService.Reservation;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.DataChangesOnPage;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.components.food.OffPhotos;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.nomd.ui.workspace.inventory.CookDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.EatDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.ProductConfirmDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.PlannerDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.ReceiptDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.ReceiptsDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.ShoppingListDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.StockAddDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.StockDatesDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.StockItemDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.StockNotices;
import com.github.enerccio.nomd.ui.workspace.inventory.StockPhotos;
import com.github.enerccio.nomd.ui.workspace.inventory.StockPlacesDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.StockSettingsDialog;
import com.github.enerccio.nomd.ui.workspace.inventory.StockTexts;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.shared.Registration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The inventory: what waits to be put away (each with its place and date, unknown products with what was read from their
 * photos), and the food at home by place or by date, filtered and searched, the stored recipes among it. A click on a
 * food opens it ({@link StockItemDialog}).
 */
@Configurable
public class InventoryPart implements WorkspaceComponent {

    /** What the list shows. */
    enum Filter {
        ALL(NM_L.LABEL_ALL_FOOD), EXPIRING(NM_L.LABEL_EXPIRING), OPENED(NM_L.ENUM_STOCK_MOVE_OPENED),
        STAPLES(NM_L.LABEL_STAPLES),
        /** What the user had and has no more. */
        USED_UP(NM_L.LABEL_USED_UP);

        private final NM_L label;

        Filter(NM_L label) {
            this.label = label;
        }
    }

    /** The user's choice for a waiting food, kept while the page is drawn again. */
    private static final class Choice {
        private StockPlace place;
        private LocalDate until;
        private StockDateKind kind = StockDateKind.BEST_BEFORE;
        private Double amount;
        private boolean frozen;
        /** Dates read from photos for further packages of it, taken one by one. */
        private final Deque<DateRead> more = new ArrayDeque<>();
    }

    private static final int USED_UP = 100;

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockPlaceService placeService;

    @Autowired
    private StockScanService scanService;

    @Autowired
    private ShoppingTripService tripService;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private ReceiptReadingService readingService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private OffPhotoService offPhotos;

    @Autowired
    private RecipePlanService planService;

    @Autowired
    private ShoppingListService listService;

    private final Workspace workspace;
    private final Button shopping = new Button(VaadinIcon.CART.create());
    private final Div trip = new Div();
    private final Div receipts = new Div();
    private final Div waiting = new Div();
    private final Div list = new Div();
    private final Select<Boolean> byDate = new Select<>();
    private final Select<Filter> filter = new Select<>();
    private final TextField search = new TextField();
    private final Map<String, Choice> choices = new HashMap<>();
    private List<StockPlace> places = List.of();
    private Map<String, List<Reservation>> reservations = Map.of();
    private Registration dataChanges;

    public InventoryPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @Override
    public Component create() throws Exception {
        Button add = new Button(loc.getValue(NM_L.LABEL_ADD_TO_INVENTORY), VaadinIcon.PLUS.create(),
                e -> new StockAddDialog(this::refreshQuietly).open());
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button eat = new Button(loc.getValue(NM_L.LABEL_WHAT_TO_EAT), VaadinIcon.CUTLERY.create(),
                e -> new EatDialog(null, this::refreshQuietly).open());
        Button cook = new Button(loc.getValue(NM_L.LABEL_WHAT_TO_COOK), VaadinIcon.FIRE.create(),
                e -> new CookDialog(workspace != null && workspace.opensFoods() ? workspace::openFood : null).open());
        Button planner = new Button(loc.getValue(NM_L.LABEL_COOKING_PLANNER), VaadinIcon.COMMENTS_O.create(),
                e -> new PlannerDialog(workspace != null && workspace.opensFoods() ? workspace::openFood : null,
                        this::refreshQuietly).open());
        shopping.addClickListener(e -> new ShoppingListDialog(workspace != null && workspace.opensFoods()
                ? workspace::openFood : null, this::refreshQuietly).open());
        Button edit = new Button(loc.getValue(NM_L.LABEL_PLACES), VaadinIcon.STORAGE.create(),
                e -> new StockPlacesDialog(this::refreshQuietly).open());
        Button bought = new Button(loc.getValue(NM_L.LABEL_RECEIPTS), VaadinIcon.INVOICE.create(),
                e -> new ReceiptsDialog(this::refreshQuietly).open());
        Button settings = new Button(VaadinIcon.COG.create(), e -> new StockSettingsDialog(this::refreshQuietly).open());
        settings.setTooltipText(loc.getValue(NM_L.LABEL_INVENTORY_SETTINGS));
        settings.setAriaLabel(loc.getValue(NM_L.LABEL_INVENTORY_SETTINGS));
        byDate.setItems(false, true);
        byDate.setItemLabelGenerator(value -> loc.getValue(value ? NM_L.LABEL_BY_DATE : NM_L.LABEL_BY_PLACE));
        byDate.setValue(false);
        byDate.setAriaLabel(loc.getValue(NM_L.LABEL_BY_PLACE));
        byDate.addValueChangeListener(e -> refreshQuietly());
        filter.setItems(Filter.values());
        filter.setItemLabelGenerator(value -> loc.getValue(value.label));
        filter.setValue(Filter.ALL);
        filter.setAriaLabel(loc.getValue(NM_L.LABEL_ALL_FOOD));
        filter.addValueChangeListener(e -> refreshQuietly());
        search.setPlaceholder(loc.getValue(NM_L.MSG_NAME_OR_BARCODE));
        search.setAriaLabel(loc.getValue(NM_L.MSG_NAME_OR_BARCODE));
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setClearButtonVisible(true);
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> refreshQuietly());
        Div tools = new Div(add, eat, cook, planner, shopping, bought, edit, settings, byDate, filter, search);
        tools.addClassName(NomdCssStyles.STOCK_TOOLS);
        trip.addClassName(NomdCssStyles.STOCK_ROW);
        receipts.addClassName(NomdCssStyles.STOCK_ROWS);
        waiting.addClassNames(NomdCssStyles.STOCK_GROUP, NomdCssStyles.STOCK_WAITING);
        list.addClassName(NomdCssStyles.STOCK_LIST);
        Div layout = new Div(tools, trip, receipts, waiting, list);
        layout.addClassNames(NomdCssStyles.STOCK_PART, CssStyles.OVERFLOW_AUTO);
        layout.addAttachListener(e -> {
            stopListening();
            // scanned with the phone, read by the language model, eaten in the diary
            dataChanges = DataChangesOnPage.listen(e.getUI(), currentUser.getId(), this::refreshQuietly);
        });
        layout.addDetachListener(e -> stopListening());
        refresh();
        return layout;
    }

    private void stopListening() {
        if (dataChanges != null) {
            dataChanges.remove();
            dataChanges = null;
        }
    }

    @Override
    public void refresh() throws Exception {
        places = placeService.places();
        reservations = planService.reservations();
        long toBuy = listService.rows().stream().filter(row -> !row.isTicked()).count();
        shopping.setText(loc.getValue(NM_L.LABEL_SHOPPING_LIST) + (toBuy == 0 ? "" : " (" + toBuy + ")"));
        List<Lot> stock = stockService.stock();
        showTrip();
        showReceipts();
        showWaiting(stock.stream().filter(lot -> lot.item().isWaiting()).toList());
        List<Batch> stored = batchService.findOpen().stream().filter(batch -> !batch.getRecipe().isDeleted()).toList();
        List<Lot> shown = filter.getValue() == Filter.USED_UP ? stockService.usedUp(USED_UP) : null;
        showList(shown != null ? shown : stock.stream().filter(lot -> !lot.item().isWaiting()).toList(), stored, stock.isEmpty());
    }

    private void refreshQuietly() {
        try {
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    public void onTabSwitched() throws Exception {
        scanService.resume();
        readingService.resume();
        refresh();
    }

    @Override
    public void onTabClosed() {
    }

    private interface Action {
        void run() throws Exception;
    }

    private void run(Action action) {
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        refreshQuietly();
    }

    // --- the trip that goes on ---

    private void showTrip() throws Exception {
        trip.removeAll();
        ShoppingTrip current = tripService.current();
        trip.setVisible(current != null);
        if (current == null) {
            return;
        }
        int count = stockService.ofTrip(current).size();
        trip.add(new Span((current.getShop() == null ? "" : current.getShop() + ": ")
                        + loc.getValue(NM_L.MSG_TRIP_OPEN).formatted(count)),
                new Button(loc.getValue(NM_L.LABEL_SHOPPING_DONE), e -> run(() -> tripService.finish(current))));
    }

    // --- the receipts not confirmed yet ---

    private void showReceipts() throws Exception {
        receipts.removeAll();
        List<Receipt> open = receiptService.open();
        receipts.setVisible(!open.isEmpty());
        for (Receipt receipt : open) {
            boolean reading = receipt.getStatus().isReading();
            Button look = new Button(loc.getValue(reading ? L.LABEL_OPEN : NM_L.LABEL_CHECK_AND_CONFIRM),
                    e -> new ReceiptDialog(receipt, this::refreshQuietly).open());
            if (receipt.getStatus() == ReceiptStatus.DRAFT) {
                look.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            }
            boolean named = receipt.getShop() != null || receipt.getDay() != null;
            Div row = new Div(new Span(StockTexts.state(loc, receipt)
                    + (named ? ": " + StockTexts.receipt(loc, receipt) : "")), look);
            row.addClassName(NomdCssStyles.STOCK_ROW);
            receipts.add(row);
        }
    }

    // --- to put away ---

    private void showWaiting(List<Lot> lots) throws Exception {
        waiting.removeAll();
        waiting.setVisible(!lots.isEmpty());
        if (lots.isEmpty()) {
            choices.clear();
            return;
        }
        Button dates = new Button(loc.getValue(NM_L.LABEL_READ_DATES), VaadinIcon.CAMERA.create(),
                e -> new StockDatesDialog(lots, this::datesRead).open());
        Button all = new Button(loc.getValue(NM_L.LABEL_PUT_ALL_AWAY), e -> run(() -> {
            for (Lot lot : lots) {
                Choice choice = choices.get(lot.item().getUuid());
                if (choice != null && choice.place != null && choice.more.isEmpty()) {
                    putAway(lot, choice);
                }
            }
        }));
        Div header = new Div(title(loc.getValue(NM_L.LABEL_TO_PUT_AWAY) + " (" + lots.size() + ")"), dates, all);
        header.addClassName(NomdCssStyles.STOCK_HEADER);
        waiting.add(header);
        for (Lot lot : lots) {
            waiting.add(waitingRow(lot));
        }
    }

    private Span title(String text) {
        Span title = new Span(text);
        title.addClassName(NomdCssStyles.SUPPLEMENTS_TITLE);
        return title;
    }

    private Choice choice(Lot lot) throws Exception {
        Choice choice = choices.get(lot.item().getUuid());
        if (choice == null) {
            choice = new Choice();
            choice.place = lot.item().getFood() == null ? null : stockService.remembered(lot.item().getFood()).place();
            if (choice.place != null && choice.place.isWaiting()) {
                choice.place = null;
            }
            choice.until = lot.item().getUntilDay();
            if (lot.item().getDateKind() != null && lot.item().getDateKind() != StockDateKind.ESTIMATED) {
                choice.kind = lot.item().getDateKind();
            }
            choices.put(lot.item().getUuid(), choice);
        } else if (choice.until == null && lot.item().getUntilDay() != null) {
            // dated since (a product confirmed, its dialog saved)
            choice.until = lot.item().getUntilDay();
            if (lot.item().getDateKind() != null && lot.item().getDateKind() != StockDateKind.ESTIMATED) {
                choice.kind = lot.item().getDateKind();
            }
        }
        return choice;
    }

    private Div waitingRow(Lot lot) throws Exception {
        StockItem item = lot.item();
        Choice choice = choice(lot);
        Div about = about(lot);
        StoragePlace cold = stockService.coldPlace(item);
        if (cold == StoragePlace.FRIDGE || cold == StoragePlace.FREEZER) {
            about.add(tag(loc.getValue(cold == StoragePlace.FRIDGE ? NM_L.MSG_COLD_FRIDGE : NM_L.MSG_COLD_FREEZER),
                    NomdCssStyles.STOCK_TAG_COLD));
        }
        Div put = new Div();
        put.addClassName(NomdCssStyles.STOCK_PUT);
        Select<StockPlace> place = new Select<>();
        place.setPlaceholder(loc.getValue(NM_L.LABEL_PLACE));
        place.setAriaLabel(loc.getValue(NM_L.LABEL_PLACE));
        place.setItems(places.stream().filter(one -> !one.isWaiting()).toList());
        place.setItemLabelGenerator(one -> StockTexts.place(loc, one));
        if (choice.place != null) {
            places.stream().filter(one -> one.getId().equals(choice.place.getId())).findFirst().ifPresent(place::setValue);
        }
        Checkbox frozen = new Checkbox(loc.getValue(NM_L.LABEL_FREEZING_NOW), choice.frozen);
        frozen.addValueChangeListener(e -> choice.frozen = e.getValue());
        frozen.setVisible(place.getValue() != null && place.getValue().getKind() == StoragePlace.FREEZER);
        place.addValueChangeListener(e -> {
            choice.place = e.getValue();
            frozen.setVisible(e.getValue() != null && e.getValue().getKind() == StoragePlace.FREEZER);
        });
        DatePicker until = new DatePicker(choice.until);
        until.setPlaceholder(loc.getValue(NM_L.ENUM_PRODUCT_PHOTO_DATE));
        until.setAriaLabel(loc.getValue(NM_L.ENUM_PRODUCT_PHOTO_DATE));
        until.setLocale(loc.getLocale());
        until.setClearButtonVisible(true);
        until.addValueChangeListener(e -> choice.until = e.getValue());
        Select<StockDateKind> kind = new Select<>();
        kind.setItems(StockDateKind.BEST_BEFORE, StockDateKind.USE_BY);
        kind.setItemLabelGenerator(value -> loc.getValue(value.getLabel()));
        kind.setAriaLabel(loc.getValue(NM_L.ENUM_PRODUCT_PHOTO_DATE));
        kind.setValue(choice.kind);
        kind.addValueChangeListener(e -> choice.kind = e.getValue());
        put.add(place, until, kind, frozen);
        if (item.getUnit() == StockUnit.PACKAGE && lot.left() > 1 || item.getUnit() == StockUnit.PIECE && lot.left() > 1) {
            FormulaField amount = new FormulaField();
            amount.setAriaLabel(loc.getValue(NM_L.LABEL_HOW_MANY));
            amount.setPrefixComponent(new Span("×"));
            amount.setMin(0);
            amount.setValue(choice.amount == null ? NutrientFormat.round(lot.left()) : choice.amount);
            amount.addClassName(NomdCssStyles.STOCK_AMOUNT);
            amount.addValueChangeListener(e -> choice.amount = e.getValue());
            put.addComponentAsFirst(amount);
        }
        Button done = new Button(loc.getValue(NM_L.LABEL_PUT_AWAY), e -> {
            if (place.getValue() == null) {
                place.setInvalid(true);
                place.focus();
                return;
            }
            choice.place = place.getValue();
            run(() -> putAway(lot, choice));
        });
        done.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        put.add(done);
        Div row = new Div(about, put);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private void putAway(Lot lot, Choice choice) throws Exception {
        Double amount = choice.amount == null || choice.amount >= lot.left() - 0.01 || choice.amount <= 0 ? null : choice.amount;
        stockService.putAway(lot.item(), choice.place, amount, choice.until,
                choice.until == null ? null : choice.kind, choice.frozen);
        // the rest of it, with the next date read from the photos
        choice.amount = null;
        choice.until = null;
        DateRead next = choice.more.poll();
        if (amount == null) {
            choices.remove(lot.item().getUuid());
        } else if (next != null) {
            use(choice, next);
        }
    }

    private static void use(Choice choice, DateRead read) {
        choice.until = read.until();
        choice.kind = read.kind() == null || read.kind() == StockDateKind.ESTIMATED ? StockDateKind.BEST_BEFORE : read.kind();
        choice.amount = read.packages() == null ? null : read.packages().doubleValue();
    }

    /** The dates read are filled in, to be checked; a second date of the same food waits until the first is put away. */
    private void datesRead(List<DateRead> dates) {
        run(() -> {
            Map<String, Boolean> seen = new HashMap<>();
            for (DateRead read : dates) {
                Choice choice = choice(stockService.lot(read.item().getUuid()));
                if (seen.put(read.item().getUuid(), true) == null) {
                    choice.more.clear();
                    use(choice, read);
                } else {
                    choice.more.add(read);
                }
                if (read.openDays() != null) {
                    stockService.update(read.item(), item -> item.setOpenDays(read.openDays()));
                }
            }
        });
        Notification.success(loc.getValue(NM_L.MSG_DATES_READ).formatted(dates.size()));
    }

    // --- what is at home ---

    private boolean matches(Lot lot, LocalDate soon) {
        StockItem item = lot.item();
        boolean kept = switch (filter.getValue()) {
            case ALL -> true;
            case EXPIRING -> item.getUntil() != null && !item.getUntil().isAfter(soon);
            case OPENED -> item.getOpenedOn() != null;
            case STAPLES -> item.isStaple();
            case USED_UP -> true;
        };
        return kept && (matches(StockTexts.name(loc, item)) || item.getFood() != null && matches(item.getFood().getName())
                || item.getFood() != null && matches(item.getFood().getBrand())
                || item.getFood() != null && item.getFood().getBarcodes().contains(search.getValue().strip())
                || matches(item.getNote()) || matches(item.getBarcode()));
    }

    /** Whether the text has all the words searched. */
    private boolean matches(String text) {
        String found = text == null ? "" : text.toLowerCase(Locale.ROOT);
        for (String word : search.getValue().strip().toLowerCase(Locale.ROOT).split("\\s+")) {
            if (!found.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private void showList(List<Lot> lots, List<Batch> stored, boolean nothing) throws Exception {
        list.removeAll();
        LocalDate today = stockService.today();
        int warn = stockService.warnDays();
        LocalDate soon = today.plusDays(warn);
        Map<String, List<Div>> groups = new LinkedHashMap<>();
        if (byDate.getValue()) {
            for (String group : List.of(loc.getValue(NM_L.LABEL_PAST_DATE), nextDays(warn), loc.getValue(NM_L.LABEL_LATER),
                    loc.getValue(NM_L.LABEL_WITHOUT_DATE))) {
                groups.put(group, new ArrayList<>());
            }
        }
        for (StockPlace place : places) {
            if (!byDate.getValue() && !place.isWaiting()) {
                groups.put(place.getUuid(), new ArrayList<>());
            }
        }
        record Dated(LocalDate until, Div row, String group) {
        }
        List<Dated> rows = new ArrayList<>();
        for (Lot lot : lots) {
            if (matches(lot, soon)) {
                LocalDate until = lot.item().getUntil();
                rows.add(new Dated(until, row(lot), filter.getValue() == Filter.USED_UP
                        ? loc.getValue(NM_L.LABEL_USED_UP) : byDate.getValue() ? group(until, today, warn)
                        : lot.item().getPlace().getUuid()));
            }
        }
        for (Batch batch : stored) {
            LocalDate until = batch.getUseBy();
            boolean kept = switch (filter.getValue()) {
                case ALL -> true;
                case EXPIRING -> until != null && !until.isAfter(soon);
                case OPENED, STAPLES, USED_UP -> false;
            };
            if (kept && matches(batch.getRecipe().displayName(loc.getCurrentLanguage().code()))) {
                StoragePlace kind = batch.getPlace() == null ? StoragePlace.FRIDGE : batch.getPlace();
                String place = places.stream().filter(one -> !one.isWaiting() && one.getKind() == kind).findFirst()
                        .map(StockPlace::getUuid).orElse(loc.getValue(kind.getLabel()));
                rows.add(new Dated(until, storedRow(batch, today), byDate.getValue() ? group(until, today, warn) : place));
            }
        }
        rows.sort(java.util.Comparator.comparing(Dated::until, java.util.Comparator.nullsLast(
                java.util.Comparator.naturalOrder())));
        rows.forEach(row -> groups.computeIfAbsent(row.group(), key -> new ArrayList<>()).add(row.row()));
        Map<String, String> names = new HashMap<>();
        places.forEach(place -> names.put(place.getUuid(), StockTexts.place(loc, place)));
        groups.forEach((key, content) -> {
            if (!content.isEmpty()) {
                Div group = new Div(title(names.getOrDefault(key, key) + " (" + content.size() + ")"));
                content.forEach(group::add);
                group.addClassName(NomdCssStyles.STOCK_GROUP);
                list.add(group);
            }
        });
        if (list.getComponentCount() == 0) {
            Span empty = new Span(loc.getValue(nothing && stored.isEmpty() ? NM_L.MSG_INVENTORY_EMPTY
                    : NM_L.MSG_INVENTORY_NOT_FOUND));
            empty.addClassName(NomdCssStyles.DASHBOARD_HINT);
            list.add(empty);
            // what is at home may all wait to be put away
            list.setVisible(!waiting.isVisible() || !search.isEmpty() || filter.getValue() != Filter.ALL);
        } else {
            list.setVisible(true);
        }
    }

    private String nextDays(int warn) {
        return loc.getValue(NM_L.LABEL_NEXT_DAYS).formatted(warn);
    }

    private String group(LocalDate until, LocalDate today, int warn) {
        return until == null ? loc.getValue(NM_L.LABEL_WITHOUT_DATE)
                : until.isBefore(today) ? loc.getValue(NM_L.LABEL_PAST_DATE)
                : until.isAfter(today.plusDays(warn)) ? loc.getValue(NM_L.LABEL_LATER) : nextDays(warn);
    }

    private Div row(Lot lot) throws Exception {
        Div row = new Div(about(lot));
        if (!lot.isEmpty() && lot.item().getLevel() != StapleLevel.OUT) {
            Button out = new Button(loc.getValue(NM_L.LABEL_RAN_OUT),
                    e -> run(() -> StockNotices.ranOut(loc, stockService, lot, this::refreshQuietly)));
            out.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            row.add(out);
        }
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    private static Span tag(String text, String style) {
        Span tag = new Span(text);
        tag.addClassNames(NomdCssStyles.STOCK_TAG);
        if (style != null) {
            tag.addClassName(style);
        }
        return tag;
    }

    /** What a lot is: its picture, its name (which opens it), how much there is and its marks. */
    private Div about(Lot lot) throws Exception {
        StockItem item = lot.item();
        LocalDate today = stockService.today();
        Div about = new Div();
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        Image picture = item.getFood() == null ? null : OffPhotos.thumbnail(offPhotos, item.getFood());
        if (picture != null) {
            about.add(picture);
        } else if (item.getFood() == null && item.hasPhotos()) {
            about.add(new StockPhotos(item));
        }
        Button name = new Button(StockTexts.name(loc, item), e -> open(item.getUuid()));
        name.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        if (lot.isEmpty()) {
            about.add(name);
            return about;
        }
        Span amount = new Span(StockTexts.amount(loc, lot));
        amount.addClassName(NomdCssStyles.STOCK_LEFT);
        about.add(name, amount);
        if (item.getUntil() != null) {
            boolean soon = !item.getUntil().isAfter(today.plusDays(stockService.warnDays()));
            about.add(tag(StockTexts.until(loc, item), item.isSpoiled(today) ? NomdCssStyles.STOCK_TAG_SPOILED
                    : soon ? NomdCssStyles.STOCK_TAG_SOON : null));
        }
        if (item.getOpenedOn() != null) {
            about.add(tag(loc.getValue(NM_L.MSG_OPENED_ON).formatted(StockTexts.day(loc, item.getOpenedOn())), null));
        }
        if (item.getFrozenOn() != null) {
            about.add(tag(loc.getValue(NM_L.MSG_FROZEN_ON).formatted(StockTexts.day(loc, item.getFrozenOn())), null));
        }
        reserved(about, item.getUuid(), one -> StockTexts.reservation(loc, item, one));
        if (item.getNote() != null) {
            Span note = new Span(item.getNote());
            note.addClassName(NomdCssStyles.DASHBOARD_HINT);
            about.add(note);
        }
        if (item.getFood() == null) {
            unknown(about, item);
        }
        return about;
    }

    /** What of a lot is planned for something: it can be used all the same. */
    private void reserved(Div about, String uuid, java.util.function.Function<Reservation, String> text) {
        for (Reservation one : reservations.getOrDefault(uuid, List.of())) {
            Span tag = tag(text.apply(one), NomdCssStyles.STOCK_TAG_COLD);
            about.add(tag);
        }
    }

    /** An unknown product: what was read of it is confirmed, its photos are read, its barcode is looked up again. */
    private void unknown(Div about, StockItem item) {
        if (item.getDraft() != null) {
            Button confirm = new Button(loc.getValue(NM_L.LABEL_CHECK_AND_CONFIRM), VaadinIcon.CHECK.create(),
                    e -> new ProductConfirmDialog(item, this::refreshQuietly).open());
            confirm.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_PRIMARY);
            about.add(confirm);
        } else if (item.getReading() == ProductReading.WAITING || item.getReading() == ProductReading.RUNNING) {
            about.add(tag(loc.getValue(NM_L.MSG_PHOTOS_ARE_READ), null));
        } else if (item.hasPhotos()) {
            if (item.getReadingError() != null) {
                Span error = new Span(item.getReadingError());
                error.addClassName(CssStyles.TEXT_ERROR);
                about.add(error);
            }
            Button read = new Button(loc.getValue(NM_L.LABEL_READ_PHOTOS), e -> run(() -> scanService.read(item)));
            read.addThemeVariants(ButtonVariant.LUMO_SMALL);
            about.add(read);
        }
        if (item.getBarcode() != null) {
            Button again = new Button(loc.getValue(NM_L.LABEL_LOOK_UP_AGAIN), e -> run(() -> {
                if (scanService.identifyAgain(item).item().getFood() == null) {
                    Notification.warning(loc.getValue(NM_L.MSG_BARCODE_UNKNOWN));
                }
            }));
            again.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            about.add(again);
        }
    }

    private void open(String uuid) {
        try {
            new StockItemDialog(stockService.lot(uuid), this::refreshQuietly).open();
        } catch (IllegalArgumentException e) {
            // gone meanwhile
            refreshQuietly();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** A stored recipe: food at home as well; its page has its storage. */
    private Div storedRow(Batch batch, LocalDate today) throws Exception {
        Div about = new Div();
        about.addClassName(NomdCssStyles.STOCK_ABOUT);
        String text = batch.getRecipe().displayName(loc.getCurrentLanguage().code());
        if (workspace != null && workspace.opensFoods()) {
            Button name = new Button(text, e -> workspace.openFood(batch.getRecipe()));
            name.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            about.add(name);
        } else {
            about.add(new Span(text));
        }
        Double left = batchService.remaining(batch);
        if (left != null) {
            Span amount = new Span(NutrientFormat.format(left, "g", loc.getLocale()));
            amount.addClassName(NomdCssStyles.STOCK_LEFT);
            about.add(amount);
        }
        if (batch.getUseBy() != null) {
            about.add(tag(loc.getValue(NM_L.LABEL_USE_BY) + " " + StockTexts.day(loc, batch.getUseBy()),
                    batch.getUseBy().isBefore(today) ? NomdCssStyles.STOCK_TAG_SPOILED
                            : !batch.getUseBy().isAfter(today.plusDays(stockService.warnDays()))
                                    ? NomdCssStyles.STOCK_TAG_SOON : null));
        }
        about.add(tag(loc.getValue(NM_L.MSG_STORED_RECIPE), null));
        reserved(about, batch.getUuid(), one -> StockTexts.reservationOfStored(loc, one));
        Div row = new Div(about);
        row.addClassName(NomdCssStyles.STOCK_ROW);
        return row;
    }

    /** For tests: the texts of the block of what waits, and of the list. */
    String waitingForTest() {
        return waiting.isVisible() ? text(waiting) : "";
    }

    String listForTest() {
        return text(list);
    }

    private static String text(Component component) {
        StringBuilder text = new StringBuilder();
        if (component instanceof Button button) {
            text.append(button.getText()).append(' ');
        } else if (component.getChildren().findAny().isEmpty()) {
            text.append(component.getElement().getText()).append(' ');
        }
        component.getChildren().forEach(child -> text.append(text(child)));
        return text.toString();
    }

    /** For tests: filters and searches. */
    void showForTest(boolean dates, Filter filtered, String text) {
        byDate.setValue(dates);
        filter.setValue(filtered);
        search.setValue(text);
    }

    /** For tests: puts what waits away as the row's button does. */
    void putAwayForTest(Lot lot, StockPlace place, LocalDate until, Double amount) throws Exception {
        Choice choice = choice(lot);
        choice.place = place;
        choice.until = until;
        choice.amount = amount;
        run(() -> putAway(lot, choice));
    }
}
