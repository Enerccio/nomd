package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.collections.ReceiptEffect;
import com.github.enerccio.nomd.domain.collections.ReceiptLineKind;
import com.github.enerccio.nomd.domain.collections.ReceiptMatch;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.collections.StockStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.ShopTexts;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.repository.ReceiptRepository;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.loc.NM_L;
import org.apache.commons.lang3.StringUtils;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public class ReceiptServiceImpl extends ExtendableServiceImpl<Receipt, ReceiptRepository> implements ReceiptService {

    private static final double NOTHING = StockService.NOTHING;
    private static final double MAX_MONEY = 100_000_000;
    private static final int MAX_WORDS = 1000;
    /** Weighed twice, once by the shop and once at home: within this it is the same piece. */
    private static final double SAME_WEIGHT = 1.25;
    /** Packages whose sizes differ by more are other goods of the same food. */
    private static final double SAME_SIZE = 1.25;
    /** The same goods packed otherwise weigh the same, but for the rounding of a package's size. */
    private static final double SAME_TOTAL = 1.05;
    /** Currencies whose cash totals are rounded to whole units or more. */
    private static final Map<String, Double> ROUNDED = Map.of("CZK", 0.51, "SEK", 0.51, "NOK", 0.51, "HUF", 2.51,
            "DKK", 0.26);
    /** Else the total may be rounded to five hundredths. */
    private static final double ROUNDING = 0.03;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockLinkService linkService;

    @Autowired
    private ShoppingTripService tripService;

    @Autowired
    private ShoppingListService listService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private Localization loc;

    // --- keeping ---

    @Override
    @CommonTx
    public Receipt add(List<NewFile> files, String key) throws Exception {
        String request = StringUtils.trimToNull(key);
        Receipt before = request == null ? null : getRepository().findByKey(currentUser, request);
        if (before != null) {
            return before;
        }
        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException("The receipt has no photo and no PDF");
        }
        if (files.size() > MAX_FILES) {
            throw new IllegalArgumentException("At most " + MAX_FILES + " photos of one receipt");
        }
        List<Resource> kept = new ArrayList<>();
        for (NewFile file : files) {
            kept.add(Documents.isPdf(file.content())
                    ? resourceService.upload(file.name(), file.content(), "application/pdf")
                    : resourceService.uploadImage(file.name(), file.content()));
        }
        Receipt receipt = new Receipt();
        receipt.setClientKey(request);
        receipt.setStatus(ReceiptStatus.WAITING);
        receipt.setFiles(kept.stream().map(Resource::getUuid).distinct().toList());
        receipt = save(receipt);
        for (Resource file : kept) {
            resourceService.link(file, Receipt.class, receipt.getId());
        }
        return receipt;
    }

    @Override
    @CommonTxReadOnly
    public Receipt receipt(String uuid) throws Exception {
        Receipt receipt = uuid == null ? null : findForUser(uuid);
        if (receipt == null || receipt.isDeleted()) {
            throw new IllegalArgumentException("No receipt " + uuid);
        }
        return receipt;
    }

    @Override
    @CommonTxReadOnly
    public List<Receipt> latest(int limit) throws Exception {
        return getRepository().findLatest(currentUser, limit);
    }

    @Override
    @CommonTxReadOnly
    public List<Receipt> open() throws Exception {
        return getRepository().findOpen(currentUser);
    }

    @Override
    @CommonTxReadOnly
    public List<Resource> files(Receipt receipt) throws Exception {
        List<Resource> found = new ArrayList<>();
        for (String uuid : receipt(receipt.getUuid()).getFiles()) {
            Resource resource = resourceService.findForUser(uuid);
            if (resource != null) {
                found.add(resource);
            }
        }
        return found;
    }

    @Override
    @CommonTx
    public Receipt removeFiles(Receipt receipt) throws Exception {
        Receipt current = receipt(receipt.getUuid());
        List<String> files = current.getFiles();
        if (files.isEmpty()) {
            return current;
        }
        current.setFiles(List.of());
        current = save(current);
        resourceService.softDelete(files);
        return current;
    }

    @Override
    @CommonTx
    public Receipt reading(Receipt receipt, ReceiptStatus status, String error) throws Exception {
        Receipt current = notDone(receipt);
        current.setStatus(status);
        current.setReadingError(error);
        return save(current);
    }

    private Receipt notDone(Receipt receipt) throws Exception {
        Receipt current = receipt(receipt.getUuid());
        if (current.isDone()) {
            throw new IllegalArgumentException("The receipt is confirmed: its food is in the inventory");
        }
        return current;
    }

    private Receipt draft(Receipt receipt) throws Exception {
        Receipt current = notDone(receipt);
        if (current.getStatus() != ReceiptStatus.DRAFT) {
            throw new IllegalArgumentException("The receipt is not read yet");
        }
        return current;
    }

    @Override
    @CommonTx
    public Receipt keep(Receipt receipt, Head head, List<ReceiptLine> lines, String words) throws Exception {
        Receipt current = notDone(receipt);
        head(current, head);
        current.setLines(lines);
        current.setWords(StringUtils.abbreviate(StringUtils.trimToNull(words), MAX_WORDS));
        current.setStatus(ReceiptStatus.DRAFT);
        current.setReadingError(null);
        return save(current);
    }

    private static void head(Receipt receipt, Head head) {
        receipt.setShop(StringUtils.abbreviate(StringUtils.trimToNull(head.shop()), ShopTexts.MAX_SHOP));
        receipt.setDay(head.day());
        receipt.setTime(head.time());
        receipt.setTotal(money(head.total()));
        receipt.setDiscount(money(head.discount()));
        String currency = StringUtils.trimToNull(head.currency());
        receipt.setCurrency(currency == null ? null : StringUtils.left(currency.toUpperCase(Locale.ROOT), 8));
    }

    private static Double money(Double value) {
        if (value != null && (value.isNaN() || Math.abs(value) > MAX_MONEY)) {
            throw new IllegalArgumentException("Not a price: " + value);
        }
        return value;
    }

    // --- correcting ---

    @Override
    @CommonTx
    public Receipt change(Receipt receipt, Head head) throws Exception {
        Receipt current = draft(receipt);
        head(current, head);
        return save(current);
    }

    @Override
    @CommonTx
    public Receipt changeLine(Receipt receipt, int number, LineChange change) throws Exception {
        Receipt current = draft(receipt);
        List<ReceiptLine> lines = current.getLines();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).number() == number) {
                lines.set(i, changed(lines.get(i), change));
                current.setLines(lines);
                return save(current);
            }
        }
        throw new IllegalArgumentException("The receipt has no line " + number);
    }

    private ReceiptLine changed(ReceiptLine line, LineChange change) throws Exception {
        if (change.amount() != null && !(change.amount() > 0) || change.size() != null && change.size() < 0) {
            throw new IllegalArgumentException("The amount must be more than 0");
        }
        String food = line.food();
        String item = line.item();
        ReceiptMatch match = line.match();
        String name = line.name();
        boolean said = false;
        if (change.food() != null) {
            Food picked = foodService.cache(change.food());
            if (picked.isRecipe()) {
                throw new IllegalArgumentException("A recipe is not bought");
            }
            food = picked.getUuid();
            item = null;
            match = ReceiptMatch.CHOSEN;
            said = true;
        } else if (StringUtils.isNotBlank(change.name())) {
            // a name instead of the food: it is said later which food it is
            name = StringUtils.abbreviate(change.name().strip(), 200);
            food = null;
            item = null;
            match = null;
            said = true;
        }
        Boolean out = change.out() != null ? change.out() : said ? Boolean.FALSE : null;
        ReceiptLineKind kind = Boolean.FALSE.equals(out) ? ReceiptLineKind.FOOD : line.kind();
        return new ReceiptLine(line.number(), line.text(), name, kind, change.unit() == null ? line.unit() : change.unit(),
                change.amount() == null ? line.amount() : change.amount(),
                change.size() == null ? line.size() : change.size(),
                change.price() == null ? line.price() : money(change.price()), line.discount(), food, match, item,
                out == null ? line.out() : out);
    }

    // --- what is known ---

    @Override
    @CommonTxReadOnly
    public ReceiptLine remember(String shop, ReceiptLine line) throws Exception {
        if (line.kind() != ReceiptLineKind.FOOD) {
            return line;
        }
        StockLink link = linkService.remembered(shop, line.text());
        return link == null ? line : line.withFood(link.getFood().getUuid(), ReceiptMatch.REMEMBERED,
                line.size() == null ? link.getSize() : line.size());
    }

    /** The user's day of the purchase: a receipt of half past midnight belongs to the evening before. */
    private LocalDate userDay(LocalDate day, LocalTime time) throws Exception {
        LocalDate today = stockService.today();
        LocalDate bought = day == null ? today : time == null ? day
                : settingService.findOrBlank(UserSetting.class, currentUser).dayOf(day.atTime(time));
        return bought.isAfter(today) ? today : bought;
    }

    @Override
    @CommonTxReadOnly
    public List<Scanned> scanned(LocalDate day, LocalTime time) throws Exception {
        Map<String, List<StockService.Bought>> groups = new LinkedHashMap<>();
        for (StockService.Bought bought : stockService.bought(userDay(day, time))) {
            StockItem item = bought.lot().item();
            if (item.getReceipt() == null || item.getReceiptAmount() != null) {
                groups.computeIfAbsent((item.getTrip() == null ? "" : item.getTrip().getId()) + " " + goods(item),
                        key -> new ArrayList<>()).add(bought);
            }
        }
        List<Scanned> scanned = new ArrayList<>();
        for (List<StockService.Bought> group : groups.values()) {
            // the same food may be counted in packages and by weight: the first says how
            StockItem first = group.getFirst().lot().item();
            double amount = 0;
            Double size = null;
            List<StockService.Lot> lots = new ArrayList<>();
            for (StockService.Bought bought : group) {
                StockItem item = bought.lot().item();
                lots.add(bought.lot());
                amount += item.getUnit() == first.getUnit() ? open(bought) : 0;
                size = size == null ? item.getSize() : size;
            }
            if (amount >= NOTHING || first.isStaple()) {
                scanned.add(new Scanned(first.getFood(), first.getLabel(), first.getUnit(), amount, size, lots, group));
            }
        }
        return scanned;
    }

    /** How much of what was bought no receipt has yet. */
    private static double open(StockService.Bought bought) {
        StockItem item = bought.lot().item();
        return item.getReceipt() == null ? bought.amount() : item.getReceiptAmount() == null ? 0
                : Math.max(0, bought.amount() - item.getReceiptAmount());
    }

    /** What makes lots the same goods: the food, else the barcode, else the name. */
    private static String goods(StockItem item) {
        return item.getFood() != null ? "food " + item.getFood().getId() : item.getBarcode() != null
                ? "code " + item.getBarcode() : "name " + ShopTexts.text(item.getName());
    }

    /** Whether they are one food: the same, or the user's version of a database's one. */
    private boolean same(Food one, Food other) throws Exception {
        if (one == null || other == null) {
            return false;
        }
        if (one.getId().equals(other.getId())) {
            return true;
        }
        Food oneOriginal = foodService.original(one);
        Food otherOriginal = foodService.original(other);
        return oneOriginal != null && other.getId().equals(oneOriginal.getId())
                || otherOriginal != null && one.getId().equals(otherOriginal.getId());
    }

    // --- the plan ---

    /** What is still to be paid for of what was scanned. */
    private static final class Rest {
        private final Scanned scanned;
        private double left;
        private boolean taken;

        private Rest(Scanned scanned) {
            this.scanned = scanned;
            this.left = scanned.amount();
        }
    }

    @Override
    @CommonTxReadOnly
    public Plan plan(Receipt receipt) throws Exception {
        List<ReceiptLine> lines = receipt.getLines();
        List<Rest> rests = receipt.isDone() ? List.of() : rests(receipt);
        List<Planned> planned = new ArrayList<>();
        Map<Rest, Integer> last = new LinkedHashMap<>();
        for (ReceiptLine line : lines) {
            Food food = line.food() == null ? null : foodService.findVisible(line.food());
            if (food != null && food.isDeleted()) {
                food = null;
            }
            if (line.out()) {
                planned.add(new Planned(line, food, null, ReceiptEffect.NOTHING, 0));
                continue;
            }
            Rest rest = find(rests, line, food);
            if (rest == null) {
                planned.add(new Planned(line, food, null, ReceiptEffect.ADDS, line.amount()));
                continue;
            }
            planned.add(complete(line, food == null ? rest.scanned.food() : food, rest));
            last.put(rest, planned.size() - 1);
        }
        last.forEach((rest, index) -> {
            // counted alike, and more was scanned than the receipt has
            Planned line = planned.get(index);
            if (rest.left > NOTHING && line.adds() == 0) {
                planned.set(index, new Planned(line.line(), line.food(), line.scanned(), ReceiptEffect.FEWER, 0));
            }
        });
        ShoppingTrip trip = receipt.isDone() ? receipt(receipt.getUuid()).getTrip() : trip(last.keySet());
        Hibernate.initialize(trip);
        List<Scanned> notPaid = trip == null ? List.of() : rests.stream().filter(rest -> !rest.taken)
                .map(rest -> rest.scanned).filter(one -> one.trip() != null && one.trip().getId().equals(trip.getId()))
                .toList();
        return new Plan(planned, notPaid, trip, receipt.isDone() ? null : repeated(receipt), difference(receipt, lines));
    }

    /** What was scanned that day, the trip first that has the most of the receipt: two shops may have the same goods. */
    private List<Rest> rests(Receipt receipt) throws Exception {
        List<Rest> rests = new ArrayList<>(scanned(receipt.getDay(), receipt.getTime()).stream().map(Rest::new).toList());
        Map<Long, Integer> counts = new HashMap<>();
        for (ReceiptLine line : receipt.getLines()) {
            Food food = line.food() == null ? null : foodService.findVisible(line.food());
            Set<Long> trips = new HashSet<>();
            for (Rest rest : rests) {
                if (!line.out() && rest.scanned.trip() != null && is(line, food, rest.scanned)) {
                    trips.add(rest.scanned.trip().getId());
                }
            }
            trips.forEach(trip -> counts.merge(trip, 1, Integer::sum));
        }
        rests.sort(Comparator.comparing((Rest rest) -> rest.scanned.trip() == null ? 0
                : -counts.getOrDefault(rest.scanned.trip().getId(), 0)));
        return rests;
    }

    /** Whether the line is of what was scanned. */
    private boolean is(ReceiptLine line, Food food, Scanned scanned) throws Exception {
        return food != null ? same(food, scanned.food()) && sameSize(line, scanned)
                : line.item() != null ? scanned.lots().stream().anyMatch(lot -> lot.item().getUuid().equals(line.item()))
                : scanned.food() == null && !ShopTexts.text(line.label()).isEmpty()
                        && ShopTexts.text(line.label()).equals(ShopTexts.text(scanned.label()));
    }

    /** Whether its packages may be the scanned ones: 500 g of a yogurt is not its cup of 150 g. */
    private static boolean sameSize(ReceiptLine line, Scanned scanned) {
        return !sized(line, scanned) || alike(line.size(), scanned.size()) || packed(line, scanned);
    }

    /**
     * Whether they are the same goods packed otherwise: six cans of 330 ml, scanned as one package. A whole number of the
     * small ones makes a big one: two pots of 500 g are not seven cups of 150 g.
     */
    private static boolean packed(ReceiptLine line, Scanned scanned) {
        if (!sized(line, scanned) || alike(line.size(), scanned.size()) || line.amount() <= NOTHING
                || scanned.amount() <= NOTHING) {
            return false;
        }
        double pieces = Math.max(line.amount(), scanned.amount()) / Math.min(line.amount(), scanned.amount());
        double one = line.size() * line.amount();
        double other = scanned.size() * scanned.amount();
        return Math.abs(pieces - Math.rint(pieces)) < 0.01 && Math.max(one, other) <= Math.min(one, other) * SAME_TOTAL;
    }

    /** Whether the size of a package is known of both. */
    private static boolean sized(ReceiptLine line, Scanned scanned) {
        return line.unit() == StockUnit.PACKAGE && scanned.unit() == StockUnit.PACKAGE && line.size() != null
                && scanned.size() != null && !loose(scanned);
    }

    private static boolean alike(double one, double other) {
        return Math.max(one, other) <= Math.min(one, other) * SAME_SIZE;
    }

    private Rest find(List<Rest> rests, ReceiptLine line, Food food) throws Exception {
        Rest used = null;
        for (Rest rest : rests) {
            if (is(line, food, rest.scanned)) {
                if (!rest.taken || rest.left > NOTHING) {
                    return rest;
                }
                used = used == null ? rest : used;
            }
        }
        return used;
    }

    /** What the line does to what was scanned, which it uses up. */
    private static Planned complete(ReceiptLine line, Food food, Rest rest) {
        Scanned scanned = rest.scanned;
        boolean first = !rest.taken;
        double left = rest.left;
        rest.taken = true;
        if (scanned.unit() == StockUnit.STAPLE) {
            return new Planned(line, food, scanned, ReceiptEffect.PRICES, 0);
        }
        if (left <= NOTHING) {
            // another line of the same goods, all scanned ones paid for
            return new Planned(line, food, scanned, ReceiptEffect.ADDS_REST, line.amount());
        }
        boolean weighed = line.unit() == StockUnit.GRAMS;
        if (weighed != (scanned.unit() == StockUnit.GRAMS)) {
            // one counts, the other weighs: they are the same goods
            rest.left = 0;
            boolean weighs = weighed && first && (scanned.size() == null
                    || loose(scanned) && Math.abs(line.amount() / scanned.amount() - scanned.size()) >= 1);
            return new Planned(line, food, scanned, weighs ? ReceiptEffect.WEIGHS : ReceiptEffect.PRICES, 0);
        }
        if (!weighed && line.unit() != scanned.unit() || packed(line, scanned)) {
            // a package of ten eggs, scanned as ten pieces or the other way round
            rest.left = 0;
            return new Planned(line, food, scanned, ReceiptEffect.PRICES, 0);
        }
        double missing = line.amount() - left;
        if (missing <= (weighed ? left * (SAME_WEIGHT - 1) : NOTHING)) {
            rest.left = weighed && line.amount() >= left / SAME_WEIGHT ? 0 : Math.max(0, -missing);
            boolean weighs = !weighed && scanned.size() == null && line.size() != null;
            return new Planned(line, food, scanned, weighs ? ReceiptEffect.WEIGHS : ReceiptEffect.PRICES, 0);
        }
        rest.left = 0;
        return new Planned(line, food, scanned, ReceiptEffect.ADDS_REST, missing);
    }

    /** Whether it was put into the basket without a barcode: its size is only the one it had the last time. */
    private static boolean loose(Scanned scanned) {
        return scanned.unit() == StockUnit.PACKAGE && scanned.amount() >= NOTHING && scanned.trip() != null
                && scanned.lots().stream().allMatch(lot -> lot.item().getBarcode() == null);
    }

    /** The trip most of the lines were scanned on. */
    private static ShoppingTrip trip(Set<Rest> matched) {
        Map<Long, Long> counts = matched.stream().map(rest -> rest.scanned.trip()).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(ShoppingTrip::getId, Collectors.counting()));
        return matched.stream().map(rest -> rest.scanned.trip()).filter(Objects::nonNull)
                .max(Comparator.comparing(trip -> counts.get(trip.getId()))).orElse(null);
    }

    private Receipt repeated(Receipt receipt) throws Exception {
        if (receipt.getDay() == null || receipt.getTotal() == null) {
            return null;
        }
        for (Receipt other : getRepository().findByDay(currentUser, receipt.getDay())) {
            boolean before = other.isDone() || other.getStatus() == ReceiptStatus.DRAFT && other.getId() < receipt.getId();
            if (before && !other.getId().equals(receipt.getId()) && other.getTotal() != null
                    && Math.abs(other.getTotal() - receipt.getTotal()) < 0.005
                    && sameShop(other.getShop(), receipt.getShop())
                    && (other.getTime() == null || receipt.getTime() == null || other.getTime().equals(receipt.getTime()))) {
                return other;
            }
        }
        return null;
    }

    /** A shop not read may be any. */
    private static boolean sameShop(String one, String other) {
        String a = ShopTexts.shop(one);
        String b = ShopTexts.shop(other);
        return a.isEmpty() || b.isEmpty() || a.equals(b) || a.startsWith(b + " ") || b.startsWith(a + " ");
    }

    private static Double difference(Receipt receipt, List<ReceiptLine> lines) {
        if (receipt.getTotal() == null || lines.isEmpty() || lines.stream().anyMatch(line -> line.price() == null)) {
            return null;
        }
        double sum = lines.stream().mapToDouble(ReceiptLine::price).sum()
                - (receipt.getDiscount() == null ? 0 : receipt.getDiscount());
        double difference = sum - receipt.getTotal();
        double rounding = receipt.getCurrency() == null ? 0.51 : ROUNDED.getOrDefault(receipt.getCurrency(), ROUNDING);
        return Math.abs(difference) <= rounding ? null : Double.valueOf(Math.round(difference * 100) / 100.0);
    }

    // --- confirming ---

    @Override
    @CommonTx
    public Receipt confirm(Receipt receipt, boolean again) throws Exception {
        Receipt current = receipt(receipt.getUuid());
        if (current.isDone()) {
            // the phone got no answer and asks again
            return current;
        }
        current = draft(receipt);
        Plan plan = plan(current);
        if (plan.repeats() != null && !again) {
            throw new RepeatedReceiptException(loc.getValue(NM_L.ERROR_RECEIPT_REPEATED));
        }
        Map<Scanned, List<Planned>> completed = new IdentityHashMap<>();
        for (Planned line : plan.lines()) {
            if (line.scanned() != null) {
                completed.computeIfAbsent(line.scanned(), one -> new ArrayList<>()).add(line);
            }
        }
        Map<Scanned, Double> prices = new IdentityHashMap<>();
        for (Map.Entry<Scanned, List<Planned>> one : completed.entrySet()) {
            prices.put(one.getKey(), complete(current, one.getKey(), one.getValue()));
        }
        LocalDate day = userDay(current.getDay(), current.getTime());
        // what was not scanned: the rest ticked the shopping list when it was
        List<StockItem> bought = new ArrayList<>();
        for (Planned planned : plan.lines()) {
            ReceiptLine line = planned.line();
            if (line.out()) {
                continue;
            }
            Food food = planned.food();
            if (planned.adds() > 0) {
                Double price = planned.scanned() != null && prices.get(planned.scanned()) != null
                        ? prices.get(planned.scanned()) : line.price() == null ? null : line.price() / line.amount();
                Double size = line.size() != null || planned.scanned() == null ? line.size() : planned.scanned().size();
                StockService.Lot lot = stockService.add(new StockService.NewLot(food,
                        food == null ? Objects.requireNonNullElse(line.label(), loc.getValue(NM_L.LABEL_UNKNOWN_PRODUCT)) : null,
                        null, line.unit(), planned.adds(), size, null, null, null, null, null, null, day, null, null, null,
                        plan.trip(), "receipt:" + current.getUuid().replace("-", "") + ":" + line.number()));
                bought.add(lot.item());
                stockService.paid(lot.item(), price == null ? null : Math.max(0, price), current.getCurrency(),
                        current.getUuid(), line.number(), null);
            }
            if (food != null) {
                linkService.learn(current.getShop(), line.text(), food, line.size());
            }
        }
        if (plan.trip() != null) {
            current.setTrip(plan.trip());
            if (plan.trip().isOpen()) {
                // it is paid: the shopping is done
                tripService.finish(plan.trip());
            }
        }
        listService.bought(bought);
        // the foods as they were confirmed
        List<ReceiptLine> lines = new ArrayList<>();
        for (Planned planned : plan.lines()) {
            ReceiptLine line = planned.line();
            lines.add(planned.food() == null || line.food() != null || line.out() ? line
                    : line.withFood(planned.food().getUuid(), line.match(), line.size()));
        }
        current.setLines(lines);
        current.setStatus(ReceiptStatus.DONE);
        return save(current);
    }

    /**
     * Fills the price, and the weight when it was not known, of what was scanned.
     *
     * @return what one unit cost, in the unit of the lines when they are counted as scanned; {@code null} when the receipt
     * does not say or it is counted otherwise
     */
    private Double complete(Receipt receipt, Scanned scanned, List<Planned> lines) throws Exception {
        Double paid = lines.stream().anyMatch(line -> line.line().price() == null) ? null
                : Double.valueOf(Math.max(0, lines.stream().mapToDouble(line -> line.line().price()).sum()));
        boolean alike = scanned.unit() != StockUnit.STAPLE
                && lines.stream().allMatch(line -> line.line().unit() == scanned.unit() && !packed(line.line(), scanned));
        double amount = alike ? lines.stream().mapToDouble(line -> line.line().amount()).sum() : scanned.amount();
        // the same piece weighed twice: what was paid is for what is in the inventory
        if (alike && scanned.unit() == StockUnit.GRAMS && lines.stream().allMatch(line -> line.adds() == 0)) {
            amount = scanned.amount();
        }
        Double price = paid == null || amount < NOTHING ? null : Double.valueOf(paid / amount);
        ReceiptLine first = lines.getFirst().line();
        double grams = lines.stream().filter(line -> line.line().unit() == StockUnit.GRAMS)
                .mapToDouble(line -> line.line().amount()).sum();
        boolean weigh = lines.getFirst().effect() == ReceiptEffect.WEIGHS;
        // with fewer on the receipt than scanned, the rest may be on another one
        double covered = lines.getLast().effect() == ReceiptEffect.FEWER ? amount : Double.MAX_VALUE;
        for (StockService.Bought bought : scanned.bought()) {
            StockService.Lot lot = bought.lot();
            StockItem item = lot.item();
            double open = open(bought);
            if (covered < NOTHING && open >= NOTHING) {
                continue;
            }
            Double part = covered < open - NOTHING ? Double.valueOf(bought.amount() - open + covered) : null;
            covered = Math.max(0, covered - open);
            stockService.paid(item, item.getUnit() == scanned.unit() ? price : null, receipt.getCurrency(), receipt.getUuid(),
                    first.number(), part);
            if (item.getStatus() != StockStatus.OPEN || item.isStaple() || item.getUnit() == StockUnit.GRAMS) {
                continue;
            }
            if (item.getSize() != null) {
                if (weigh && first.unit() == StockUnit.GRAMS && loose(scanned)) {
                    stockService.change(item, null, null, null, null, grams / scanned.amount(), null);
                }
                continue;
            }
            if (weigh && first.unit() == StockUnit.GRAMS && scanned.amount() >= NOTHING && lot.left() > NOTHING) {
                // loose goods: from now on by weight, which keeps what one gram cost
                stockService.change(item, null, null, StockUnit.GRAMS, lot.left() * grams / scanned.amount(), null, null);
            } else if (first.unit() != StockUnit.GRAMS && first.size() != null) {
                stockService.change(item, null, null, null, null, first.size(), null);
            }
        }
        return alike ? price : null;
    }

    @Override
    @CommonTx
    public void identified(String receipt, Integer line, Food food, Double size) throws Exception {
        Receipt from = receipt == null || line == null || food == null ? null : findForUser(receipt);
        if (from == null || from.isDeleted()) {
            return;
        }
        for (ReceiptLine one : from.getLines()) {
            if (one.number() == line) {
                linkService.learn(from.getShop(), one.text(), food, one.size() != null ? one.size() : size);
            }
        }
    }
}
