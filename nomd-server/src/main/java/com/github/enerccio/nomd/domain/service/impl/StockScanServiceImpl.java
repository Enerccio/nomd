package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.collections.ProductReading;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ProductDraft;
import com.github.enerccio.nomd.domain.model.ShopCode;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.repository.StockItemRepository;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OffProductService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nothing here holds a transaction: a barcode may be asked for online and photos are read for minutes; each write is one
 * of {@link StockService}'s.
 */
@NoTx
public class StockScanServiceImpl implements StockScanService {

    private static final Logger log = LoggerFactory.getLogger(StockScanServiceImpl.class);

    /** The photos of a product come one after another: they are read when none came for so long. */
    private static final Duration QUIET = Duration.ofSeconds(20);
    private static final int MAX_ERROR = 500;

    @Autowired
    private User currentUser;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockItemRepository itemRepository;

    @Autowired
    private ShoppingTripService tripService;

    @Autowired
    private ShoppingListService shoppingListService;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private OffProductService offProductService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private Localization loc;

    private volatile long quietMillis = QUIET.toMillis();

    /** The lots of a user whose photos are to be read, by their uuid with the time they may be; one worker each. */
    private static final class Queue {
        private final Map<String, Long> due = new LinkedHashMap<>();
        private boolean working;
    }

    private final Map<Long, Queue> queues = new ConcurrentHashMap<>();
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();

    /** For tests: how long the photos wait for others before they are read. */
    public void setQuietMillis(long quietMillis) {
        this.quietMillis = quietMillis;
    }

    private Object lock() {
        return locks.computeIfAbsent(currentUser.getId(), _ -> new Object());
    }

    // --- barcodes ---

    @Override
    public Found identify(String barcode) throws Exception {
        ShopCode code = ShopCode.of(barcode);
        if (!code.own()) {
            for (String same : sameCodes(code.code())) {
                List<Food> foods = foodService.findByBarcode(same);
                if (!foods.isEmpty()) {
                    // stored, as anything the user has at home
                    return new Found(Lookup.FOUND, foodService.cache(foods.getFirst()));
                }
            }
        }
        Food remembered = stockService.rememberedFood(code.code());
        if (remembered != null) {
            return new Found(Lookup.FOUND, remembered);
        }
        if (code.own()) {
            return new Found(Lookup.NOT_FOUND, null);
        }
        try {
            Food online = offProductService.find(code.code());
            return new Found(online == null ? Lookup.NOT_FOUND : Lookup.FOUND, online);
        } catch (IOException e) {
            log.debug("Open Food Facts could not be asked: {}", e.toString());
            return new Found(Lookup.UNREACHABLE, null);
        }
    }

    /** A UPC is an EAN with a leading zero: cameras and databases write it either way. */
    private static List<String> sameCodes(String code) {
        if (code.length() == 13 && code.startsWith("0")) {
            return List.of(code, code.substring(1));
        }
        return code.length() == 12 ? List.of(code, "0" + code) : List.of(code);
    }

    @Override
    public Scanned scan(ShoppingTrip trip, String barcode, String key) throws Exception {
        StockService.Lot before = stockService.byKey(key);
        if (before != null) {
            return new Scanned(before, lookupOf(before), false, null);
        }
        ShopCode code = ShopCode.of(barcode);
        Scanned more = more(trip, code, key);
        if (more != null) {
            return more;
        }
        Found found = identify(barcode);
        synchronized (lock()) {
            // the same code may have come from elsewhere while this one was looked up
            more = more(trip, code, key);
            if (more != null) {
                return more;
            }
            ShoppingTrip basket = trip == null ? tripService.begin() : tripService.trip(trip.getUuid());
            StockService.Lot lot = stockService.add(new StockService.NewLot(found.food(), null, code.code(),
                    code.grams() != null ? StockUnit.GRAMS : null, code.grams(), null, null, null, null, null, null, null,
                    null, null, null, null, basket, key));
            return new Scanned(lot, found.lookup(), false, ticks(lot));
        }
    }

    /** Ticks what the lot is on the shopping list; the uuid of the row, {@code null} for none. */
    private String ticks(StockService.Lot lot) throws Exception {
        ShoppingItem row = shoppingListService.scanned(lot.item());
        return row == null ? null : row.getUuid();
    }

    private static Lookup lookupOf(StockService.Lot lot) {
        return lot.item().getFood() == null ? Lookup.NOT_FOUND : Lookup.FOUND;
    }

    /** One more of what is in the basket already, {@code null} when the code is new there. */
    private Scanned more(ShoppingTrip trip, ShopCode code, String key) throws Exception {
        synchronized (lock()) {
            ShoppingTrip basket = trip == null ? tripService.current() : trip;
            for (StockService.Lot lot : stockService.ofTrip(basket)) {
                StockItem item = lot.item();
                if (code.code().equals(item.getBarcode()) && item.isInBasket() | item.isWaiting()
                        && (item.getUnit() == StockUnit.GRAMS) == (code.grams() != null)) {
                    StockService.Lot now = stockService.addMore(item, code.grams() == null ? 1 : code.grams(), key);
                    return new Scanned(now, lookupOf(now), true, ticks(now));
                }
            }
            return null;
        }
    }

    @Override
    public Scanned addLoose(ShoppingTrip trip, Food food, String name, String key) throws Exception {
        synchronized (lock()) {
            StockService.Lot before = stockService.byKey(key);
            if (before != null) {
                return new Scanned(before, Lookup.FOUND, false, null);
            }
            ShoppingTrip basket = trip == null ? tripService.begin() : tripService.trip(trip.getUuid());
            StockService.Lot lot = stockService.add(new StockService.NewLot(food, name, null, StockUnit.PACKAGE, 1.0, null,
                    null, null, null, null, null, null, null, null, null, null, basket, key));
            return new Scanned(lot, Lookup.FOUND, false, ticks(lot));
        }
    }

    @Override
    public StockService.Lot identifyAgain(StockItem item) throws Exception {
        StockItem current = stockService.lot(item.getUuid()).item();
        if (current.getFood() != null || current.getBarcode() == null || current.getBarcode().length() < 8) {
            return stockService.lot(item.getUuid());
        }
        Found found = identify(current.getBarcode());
        return found.food() == null ? stockService.lot(item.getUuid()) : setFood(current, found.food());
    }

    // --- photos ---

    @Override
    public StockService.Lot addPhoto(StockItem item, ProductPhoto kind, byte[] photo) throws Exception {
        if (photo == null || photo.length == 0) {
            throw new IllegalArgumentException("The photo is missing");
        }
        StockItem current = stockService.lot(item.getUuid()).item();
        String before = current.getPhoto(kind);
        Resource image = resourceService.uploadImage(kind.name().toLowerCase(java.util.Locale.ROOT) + ".jpg", photo,
                StockItem.class, current.getId());
        boolean read = current.getFood() == null
                && settingService.findOrBlank(UserSetting.class, currentUser).isStockPhotosRead() && model() != null;
        StockService.Lot lot = stockService.update(current, i -> {
            i.setPhoto(kind, image.getUuid());
            if (read) {
                i.setReading(ProductReading.WAITING);
                i.setReadingError(null);
            }
        });
        if (before != null && !before.equals(image.getUuid())) {
            Resource old = resourceService.findImage(before);
            if (old != null) {
                resourceService.unlink(old);
            }
        }
        if (read) {
            schedule(current.getUuid(), quietMillis);
        }
        return lot;
    }

    @Override
    public byte[] photo(StockItem item, ProductPhoto kind) throws Exception {
        Resource image = item.getPhoto(kind) == null ? null : resourceService.findImage(item.getPhoto(kind));
        return image == null ? null : resourceService.getResourceData(image);
    }

    private LinkedHashMap<ProductPhoto, byte[]> photos(StockItem item) throws Exception {
        LinkedHashMap<ProductPhoto, byte[]> photos = new LinkedHashMap<>();
        for (ProductPhoto kind : ProductPhoto.values()) {
            byte[] data = photo(item, kind);
            if (data != null) {
                photos.put(kind, data);
            }
        }
        return photos;
    }

    private AI model() throws Exception {
        return assistantService.model(AssistantTask.FOOD_LABELS);
    }

    @Override
    public void read(StockItem item) throws Exception {
        if (model() == null) {
            throw new IllegalArgumentException(loc.getValue(NM_L.ERROR_NO_MODEL));
        }
        for (StockItem unknown : item == null ? itemRepository.findUnknown(currentUser)
                : List.of(stockService.lot(item.getUuid()).item())) {
            if (unknown.getFood() == null && unknown.hasPhotos()
                    && (item != null || unknown.getReading() != ProductReading.DRAFT)) {
                stockService.update(unknown, i -> {
                    i.setReading(ProductReading.WAITING);
                    i.setReadingError(null);
                });
                schedule(unknown.getUuid(), 0);
            }
        }
    }

    @Override
    public void resume() throws Exception {
        Queue queue = queues.get(currentUser.getId());
        for (StockItem item : itemRepository.findUnknown(currentUser)) {
            if (item.getReading() != ProductReading.WAITING && item.getReading() != ProductReading.RUNNING) {
                continue;
            }
            boolean known = false;
            if (queue != null) {
                synchronized (queue) {
                    known = queue.working;
                }
            }
            if (!known) {
                schedule(item.getUuid(), 0);
            }
        }
    }

    /** Has the lot's photos read after a while, on the user's worker, which is started when there is none. */
    private void schedule(String uuid, long delay) {
        Queue queue = queues.computeIfAbsent(currentUser.getId(), _ -> new Queue());
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        synchronized (queue) {
            queue.due.put(uuid, System.currentTimeMillis() + delay);
            queue.notifyAll();
            if (!queue.working) {
                queue.working = true;
                Thread.ofVirtual().name("product-photos-" + currentUser.getId()).start(() -> {
                    try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                        work(queue);
                    } finally {
                        synchronized (queue) {
                            queue.working = false;
                        }
                    }
                });
            }
        }
    }

    private void work(Queue queue) {
        while (true) {
            String next;
            synchronized (queue) {
                Map.Entry<String, Long> first = queue.due.entrySet().stream().min(Map.Entry.comparingByValue()).orElse(null);
                if (first == null) {
                    queue.working = false;
                    return;
                }
                long wait = first.getValue() - System.currentTimeMillis();
                if (wait > 0) {
                    try {
                        queue.wait(wait);
                    } catch (InterruptedException e) {
                        return;
                    }
                    continue;
                }
                next = first.getKey();
                queue.due.remove(next);
            }
            readPhotos(next);
        }
    }

    private void readPhotos(String uuid) {
        try {
            StockItem item = stockService.findForUser(uuid);
            if (item == null || item.isDeleted() || item.getFood() != null || !item.hasPhotos()) {
                return;
            }
            Map<ProductPhoto, String> read = photoIds(item);
            stockService.update(item, i -> i.setReading(ProductReading.RUNNING));
            ProductDraft draft = assistantService.readProduct(model(), item.getBarcode(), photos(item),
                    (name, arguments) -> { }, () -> false);
            stockService.update(item, i -> {
                // the user may have said what it is meanwhile, or taken another photo, which is read next
                if (i.getFood() == null) {
                    i.setReading(photoIds(i).equals(read) ? ProductReading.DRAFT : ProductReading.WAITING);
                    i.setDraft(draft.toJson());
                }
            });
        } catch (Exception e) {
            log.warn("The photos of a product could not be read", e);
            String message = StringUtils.abbreviate(InferenceErrors.messageOf(loc, e), MAX_ERROR);
            try {
                StockItem item = stockService.findForUser(uuid);
                if (item != null && !item.isDeleted()) {
                    stockService.update(item, i -> {
                        i.setReading(ProductReading.FAILED);
                        i.setReadingError(message);
                    });
                }
            } catch (Exception gone) {
                log.warn("The failure could not be kept: {}", gone.toString());
            }
        }
    }

    private static Map<ProductPhoto, String> photoIds(StockItem item) {
        Map<ProductPhoto, String> ids = new HashMap<>();
        for (ProductPhoto kind : ProductPhoto.values()) {
            if (item.getPhoto(kind) != null) {
                ids.put(kind, item.getPhoto(kind));
            }
        }
        return ids;
    }

    // --- what it is ---

    @Override
    public StockService.Lot confirm(StockItem item, String name, String brand, Double size, LocalDate until)
            throws Exception {
        StockItem current = stockService.lot(item.getUuid()).item();
        ProductDraft draft = ProductDraft.of(current.getDraft());
        if (draft == null || current.getFood() != null) {
            throw new IllegalArgumentException("Nothing read from the photos waits to be confirmed");
        }
        if (draft.hasFood()) {
            Food food = assistantService.createProduct(draft, current.getBarcode(), name, brand, size, photos(current));
            setFood(current, food);
        }
        Double weight = size != null ? size : draft.size();
        stockService.change(current, null, draft.hasFood() ? null : StringUtils.defaultIfBlank(name, draft.name()), null,
                null, stockService.lot(current.getUuid()).item().getUnit() == StockUnit.GRAMS ? null : weight, null);
        LocalDate day = until != null ? until : draft.until() == null ? null : LocalDate.parse(draft.until());
        if (day != null || draft.openDays() != null) {
            stockService.setDate(current, day, draft.dateKind() == null ? StockDateKind.BEST_BEFORE
                    : StockDateKind.valueOf(draft.dateKind()), draft.openDays());
        }
        return dropDraft(current);
    }

    @Override
    public StockService.Lot dropDraft(StockItem item) throws Exception {
        return stockService.update(item, i -> {
            i.setDraft(null);
            i.setReading(null);
            i.setReadingError(null);
        });
    }

    @Override
    public StockService.Lot setFood(StockItem item, Food food) throws Exception {
        StockService.Lot lot = stockService.change(item, food, null, null, null, null, null);
        StockItem current = lot.item();
        dropReading(current);
        if (current.getReceipt() != null) {
            // the shop's text means this food from now on
            receiptService.identified(current.getReceipt(), current.getReceiptLine(), current.getFood(), current.getSize());
        }
        if (current.getBarcode() != null) {
            // the other packages of the same unknown product
            for (StockItem other : itemRepository.findUnknown(currentUser)) {
                if (current.getBarcode().equals(other.getBarcode())) {
                    stockService.change(other, current.getFood(), null, null, null, null, null);
                    dropReading(other);
                }
            }
        }
        // known only now: it may be on the shopping list
        shoppingListService.scanned(current);
        return stockService.lot(current.getUuid());
    }

    private void dropReading(StockItem item) throws Exception {
        if (item.getReading() != null || item.getReadingError() != null) {
            stockService.update(item, i -> {
                i.setReading(null);
                i.setReadingError(null);
            });
        }
    }
}
