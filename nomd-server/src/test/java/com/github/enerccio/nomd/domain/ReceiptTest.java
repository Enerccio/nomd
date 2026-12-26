package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.assistant.ReceiptPictures;
import com.github.enerccio.nomd.domain.collections.ReceiptEffect;
import com.github.enerccio.nomd.domain.collections.ReceiptLineKind;
import com.github.enerccio.nomd.domain.collections.ReceiptMatch;
import com.github.enerccio.nomd.domain.collections.ReceiptStatus;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.ShopTexts;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.ReceiptReadingService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.ReceiptService.Head;
import com.github.enerccio.nomd.domain.service.ReceiptService.LineChange;
import com.github.enerccio.nomd.domain.service.ReceiptService.NewFile;
import com.github.enerccio.nomd.domain.service.ReceiptService.Plan;
import com.github.enerccio.nomd.domain.service.ReceiptService.Planned;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Receipts: read into a draft, matched with what was scanned and remembered, confirmed once. */
class ReceiptTest extends NomdTestBase {

    private static final LocalTime AFTERNOON = LocalTime.of(17, 42);

    @Autowired
    private AIService aiService;
    @Autowired
    private StockPlaceService placeService;
    @Autowired
    private ReceiptService receiptService;
    @Autowired
    private ReceiptReadingService readingService;
    @Autowired
    private StockLinkService linkService;
    @Autowired
    private StockService stockService;
    @Autowired
    private StockScanService scanService;
    @Autowired
    private ShoppingTripService tripService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private SettingService settingService;
    @Autowired
    private DataTransferService transferService;

    private static byte[] photo(int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "jpg", out);
        return out.toByteArray();
    }

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(name);
        return foodService.save(food);
    }

    private void useAI() throws Exception {
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDefaultModel(ai.getId());
        settingService.save(setting);
    }

    private static ReceiptLine line(int number, String text, StockUnit unit, double amount, Double size, Double price,
                                    Food food) {
        ReceiptLine line = ReceiptLine.read(number, text, text, ReceiptLineKind.FOOD, unit, amount, size, price, null);
        return food == null ? line : line.withFood(food.getUuid(), ReceiptMatch.PROPOSED, size);
    }

    /** A receipt read already. */
    private Receipt draft(String shop, LocalDate day, LocalTime time, Double total, ReceiptLine... lines) throws Exception {
        Receipt receipt = receiptService.add(List.of(new NewFile("receipt.jpg", photo(8, 8))), null);
        return receiptService.keep(receipt, new Head(shop, day, time, total, null, "CZK"), List.of(lines), "");
    }

    private Receipt waitFor(Receipt receipt, ReceiptStatus status) throws Exception {
        for (int i = 0; i < 100; i++) {
            Receipt now = receiptService.receipt(receipt.getUuid());
            if (now.getStatus() == status) {
                return now;
            }
            Thread.sleep(50);
        }
        Receipt now = receiptService.receipt(receipt.getUuid());
        throw new AssertionError("still " + now.getStatus() + " " + now.getReadingError());
    }

    private Lot lotOf(Food food) throws Exception {
        List<Lot> lots = stockService.ofFood(food);
        assertThat(lots).hasSize(1);
        return lots.getFirst();
    }

    @Test
    void aReceiptIsReadInTheBackgroundConfirmedAndItsTextsAreRemembered() throws Exception {
        login();
        useAI();
        LocalDate today = stockService.today();
        String name = uniqueName("Cherrytom");
        Food tomatoes = food(name);
        String lines = "[{\"text\": \"RAJC.CHERRY 250G\", \"name\": \"" + name + "\", \"kind\": \"food\", \"amount\": 2, "
                + "\"unit\": \"package\", \"packageGrams\": 250, \"price\": 59.8, \"discount\": 10}, "
                + "{\"text\": \"Zaloha lahev\", \"kind\": \"deposit\", \"price\": 3}, "
                + "{\"text\": \"TASKA PAPIR\", \"name\": \"Paper bag\", \"kind\": \"not_food\", \"price\": 5}, "
                + "{\"text\": \"KUR.PR\", \"name\": \"Chicken breast\", \"kind\": \"food\", \"amount\": 512, \"unit\": \"gram\", "
                + "\"price\": 102.4}, {\"text\": \"JO??RT\", \"kind\": \"unreadable\", \"price\": 12}]";
        String filled = "{\"shop\": \"Potraviny U Lípy\", \"date\": \"" + today + "\", \"time\": \"17:42\", \"total\": %s, "
                + "\"currency\": \"CZK\", \"lines\": " + lines + "}";
        llm.enqueue(MockLLMResponse.toolCall("fill_receipt", filled.formatted("182")),
                MockLLMResponse.toolCall("match_lines", "{\"matches\": [{\"line\": 1, \"food\": \"" + tomatoes.getId() + "\"}, "
                        + "{\"line\": 2, \"food\": \"" + tomatoes.getId() + "\"}]}"),
                MockLLMResponse.text("One line could not be read."));
        Receipt receipt = readingService.add(List.of(new NewFile("a.jpg", photo(8, 8)), new NewFile("b.jpg", photo(9, 9))),
                "key-1");
        assertThat(readingService.add(List.of(), "key-1").getUuid()).isEqualTo(receipt.getUuid());
        receipt = waitFor(receipt, ReceiptStatus.DRAFT);
        assertThat(llm.getCompletionRequests().getFirst().getRawBody()).contains("data:image/jpeg;base64,", "parts of one receipt");
        // the foods it may be were proposed with the answer of the first tool
        assertThat(llm.getCompletionRequests().get(1).getRawBody()).contains("the user's own: " + name, "Chicken breast");
        assertThat(receipt.getShop()).isEqualTo("Potraviny U Lípy");
        assertThat(receipt.getWords()).isEqualTo("One line could not be read.");
        assertThat(receiptService.files(receipt)).hasSize(2);
        assertThat(stockService.stock()).isEmpty();

        Plan plan = receiptService.plan(receipt);
        assertThat(plan.lines()).extracting(Planned::effect).containsExactly(ReceiptEffect.ADDS, ReceiptEffect.NOTHING,
                ReceiptEffect.NOTHING, ReceiptEffect.ADDS, ReceiptEffect.NOTHING);
        assertThat(plan.lines().getFirst().line().match()).isEqualTo(ReceiptMatch.PROPOSED);
        assertThat(plan.repeats()).isNull();
        // 59.8 + 3 + 5 + 102.4 + 12 is 182.2, rounded in cash
        assertThat(plan.difference()).isNull();
        assertThat(plan.trip()).isNull();

        receipt = receiptService.confirm(receipt, false);
        assertThat(receipt.isDone()).isTrue();
        // sent again by a phone that got no answer
        receiptService.confirm(receipt, false);
        Lot lot = lotOf(tomatoes);
        assertThat(lot.left()).isEqualTo(2);
        assertThat(lot.item().getSize()).isEqualTo(250);
        assertThat(lot.item().getPrice()).isCloseTo(29.9, within(1e-9));
        assertThat(lot.item().getCurrency()).isEqualTo("CZK");
        assertThat(lot.item().getBoughtOn()).isEqualTo(today);
        assertThat(lot.item().isWaiting()).isTrue();
        assertThat(lot.item().getUntil()).isNull();
        assertThat(stockService.stock()).hasSize(2);
        Lot chicken = stockService.stock().stream().filter(one -> one.item().getFood() == null).findFirst().orElseThrow();
        assertThat(chicken.item().getName()).isEqualTo("Chicken breast");
        assertThat(chicken.item().getUnit()).isEqualTo(StockUnit.GRAMS);
        assertThat(chicken.item().getPrice()).isCloseTo(0.2, within(1e-9));
        assertThat(linkService.links()).singleElement().satisfies(link -> {
            assertThat(link.getFood().getId()).isEqualTo(tomatoes.getId());
            assertThat(link.getSize()).isEqualTo(250);
        });

        // said later what it is: the shop's text is known from then on
        Food breast = food(uniqueName("breast"));
        scanService.setFood(chicken.item(), breast);
        assertThat(linkService.remembered("POTRAVINY U LIPY", "Kur.pr").getFood().getId()).isEqualTo(breast.getId());

        // the next receipt asks for nothing the user confirmed before
        llm.enqueue(MockLLMResponse.toolCall("fill_receipt", filled.formatted("999").replace("17:42", "18:00")),
                MockLLMResponse.text("Done."));
        Receipt next = waitFor(readingService.add(List.of(new NewFile("c.jpg", photo(10, 10))), null), ReceiptStatus.DRAFT);
        plan = receiptService.plan(next);
        assertThat(plan.lines().getFirst().food().getId()).isEqualTo(tomatoes.getId());
        assertThat(plan.lines().getFirst().line().match()).isEqualTo(ReceiptMatch.REMEMBERED);
        assertThat(plan.lines().get(3).food().getId()).isEqualTo(breast.getId());
        assertThat(plan.difference()).isCloseTo(-816.8, within(1e-9));
        assertThat(llm.getCompletionRequests().getLast().getRawBody()).contains("every food is known");
        receiptService.delete(next, false);
        assertThat(receiptService.open()).isEmpty();
    }

    @Test
    void whatCannotBeReadSaysSoAndIsReadAgain() throws Exception {
        login();
        Receipt receipt = readingService.add(List.of(new NewFile("a.jpg", photo(8, 8))), null);
        // no model yet: nothing is lost
        receipt = waitFor(receipt, ReceiptStatus.FAILED);
        assertThat(receipt.getReadingError()).isNotBlank();
        assertThat(receiptService.files(receipt)).hasSize(1);
        useAI();
        llm.enqueue(MockLLMResponse.text("This is a photo of a cat."));
        receipt = waitFor(readingService.read(receipt), ReceiptStatus.FAILED);
        for (int i = 0; i < 100 && !"This is a photo of a cat.".equals(receipt.getReadingError()); i++) {
            Thread.sleep(50);
            receipt = receiptService.receipt(receipt.getUuid());
        }
        assertThat(receipt.getReadingError()).isEqualTo("This is a photo of a cat.");
        Receipt failed = receipt;
        assertThatThrownBy(() -> receiptService.confirm(failed, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> receiptService.add(List.of(), null)).isInstanceOf(IllegalArgumentException.class);
        receipt = receiptService.removeFiles(receipt);
        assertThat(receiptService.files(receipt)).isEmpty();
        Receipt without = receipt;
        assertThatThrownBy(() -> readingService.read(without)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aReceiptOfAScannedTripCompletesItAndAddsOnlyWhatIsMissing() throws Exception {
        login();
        LocalDate today = stockService.today();
        Food yogurt = food("Yogurt");
        Food bananas = food("Bananas");
        Food bread = food("Bread");
        Food milk = food("Milk");
        ShoppingTrip trip = tripService.begin();
        stockService.add(new NewLot(yogurt, null, null, StockUnit.PACKAGE, 3.0, 150.0, null, null, null, null, null, null, null,
                null, null, null, trip, null));
        scanService.addLoose(trip, bananas, null, "l1");
        Lot unknown = scanService.addLoose(trip, null, "Mystery sauce", "l2").lot();
        stockService.add(new NewLot(milk, null, null, StockUnit.PACKAGE, 1.0, 1000.0, null, null, null, null, null, null, null,
                null, null, null, trip, null));
        tripService.finish(trip);
        // put away with two dates already, and one eaten
        Lot fridge = stockService.move(lotOf(yogurt).item(), placeService.places().getFirst(), 2.0, false);
        stockService.take(fridge.item(), 1);

        Receipt receipt = draft("Shop", today, AFTERNOON, 200.0,
                line(1, "JOGURT", StockUnit.PACKAGE, 3, null, 30.0, yogurt),
                line(2, "BANANY", StockUnit.GRAMS, 800, null, 24.0, bananas),
                line(3, "OMACKA", StockUnit.PACKAGE, 1, 300.0, 45.0, null).withItem(unknown.item().getUuid()),
                line(4, "CHLEB", StockUnit.PACKAGE, 1, 500.0, 40.0, bread));
        Plan plan = receiptService.plan(receipt);
        assertThat(plan.lines()).extracting(Planned::effect).containsExactly(ReceiptEffect.PRICES, ReceiptEffect.WEIGHS,
                ReceiptEffect.WEIGHS, ReceiptEffect.ADDS);
        assertThat(plan.trip().getId()).isEqualTo(trip.getId());
        assertThat(plan.completed()).isEqualTo(3);
        assertThat(plan.added()).isEqualTo(1);
        assertThat(plan.notPaid()).extracting(ReceiptService.Scanned::label).containsExactly("Milk");

        receiptService.confirm(receipt, false);
        List<Lot> yogurts = stockService.ofFood(yogurt);
        assertThat(yogurts).hasSize(2).allSatisfy(lot -> assertThat(lot.item().getPrice()).isEqualTo(10));
        assertThat(yogurts.stream().mapToDouble(Lot::left).sum()).isEqualTo(2);
        Lot weighed = lotOf(bananas);
        assertThat(weighed.item().getUnit()).isEqualTo(StockUnit.GRAMS);
        assertThat(weighed.left()).isCloseTo(800, within(1e-6));
        assertThat(weighed.item().getPrice()).isCloseTo(0.03, within(1e-9));
        Lot sauce = stockService.lot(unknown.item().getUuid());
        assertThat(sauce.item().getSize()).isEqualTo(300);
        assertThat(sauce.item().getPrice()).isEqualTo(45);
        assertThat(lotOf(bread).left()).isEqualTo(1);
        assertThat(lotOf(milk).item().getPrice()).isNull();
        assertThat(stockService.stock()).hasSize(6);
        assertThat(receiptService.receipt(receipt.getUuid()).getTrip().getId()).isEqualTo(trip.getId());

        // thrown away it costs what the receipt said
        stockService.throwAway(weighed.item(), 200.0);
        assertThat(stockService.thrownAway(today, today)).singleElement()
                .satisfies(thrown -> assertThat(thrown.price()).isCloseTo(6, within(1e-6)));
    }

    @Test
    void looseGoodsGetTheirWeightOverTheOneOfTheLastTime() throws Exception {
        login();
        Food apples = food("Apples");
        stockService.add(NewLot.of(apples, StockUnit.PACKAGE, 1.0, 500.0).at(placeService.places().getFirst()));
        ShoppingTrip trip = tripService.begin();
        Lot loose = scanService.addLoose(trip, apples, null, "a1").lot();
        assertThat(loose.item().getSize()).isEqualTo(500);
        tripService.finish(trip);
        Receipt receipt = draft("Shop", stockService.today(), AFTERNOON, 24.0,
                line(1, "JABLKA", StockUnit.GRAMS, 800, null, 24.0, apples));
        assertThat(receiptService.plan(receipt).lines().getFirst().effect()).isEqualTo(ReceiptEffect.WEIGHS);
        receiptService.confirm(receipt, false);
        Lot weighed = stockService.lot(loose.item().getUuid());
        assertThat(weighed.measure()).isEqualTo(800);
        assertThat(stockService.stock()).hasSize(2);
    }

    @Test
    void aPackageOfAnotherSizeIsNotTheScannedOne() throws Exception {
        login();
        Food yogurt = food("Yogurt");
        Food cola = food("Cola");
        ShoppingTrip trip = tripService.begin();
        stockService.add(new NewLot(yogurt, null, "4000000000013", StockUnit.PACKAGE, 2.0, 150.0, null, null, null, null, null,
                null, null, null, null, null, trip, null));
        stockService.add(new NewLot(cola, null, "4000000000020", StockUnit.PACKAGE, 1.0, 1980.0, null, null, null, null, null,
                null, null, null, null, null, trip, null));
        tripService.finish(trip);
        Receipt receipt = draft("Shop", stockService.today(), AFTERNOON, 9.0,
                line(1, "YOG 500G", StockUnit.PACKAGE, 2, 500.0, 3.0, yogurt),
                line(2, "YOG 150G", StockUnit.PACKAGE, 2, 150.0, 2.0, yogurt),
                line(3, "COLA 6X330", StockUnit.PACKAGE, 6, 330.0, 4.0, cola));
        Plan plan = receiptService.plan(receipt);
        assertThat(plan.lines()).extracting(Planned::effect).startsWith(ReceiptEffect.ADDS, ReceiptEffect.PRICES);
        // six cans, scanned as one package: nothing more is added
        assertThat(plan.lines().get(2).adds()).isZero();
        receiptService.confirm(receipt, false);
        assertThat(lotOf(cola).left()).isEqualTo(1);
        assertThat(lotOf(cola).item().getPrice()).isEqualTo(4);
        assertThat(stockService.ofFood(yogurt)).extracting(lot -> lot.item().getSize()).containsExactlyInAnyOrder(150.0, 500.0);
    }

    @Test
    void aTotalThatHappensToBeCloseDoesNotMakeTheSameGoods() throws Exception {
        login();
        Food yogurt = food("Yogurt");
        ShoppingTrip trip = tripService.begin();
        stockService.add(new NewLot(yogurt, null, "4000000000013", StockUnit.PACKAGE, 7.0, 150.0, null, null, null, null, null,
                null, null, null, null, null, trip, null));
        tripService.finish(trip);
        Receipt receipt = draft("Shop", stockService.today(), AFTERNOON, 3.6,
                line(1, "YOG 500G", StockUnit.PACKAGE, 2, 500.0, 3.6, yogurt));
        assertThat(receiptService.plan(receipt).lines()).extracting(Planned::effect).containsExactly(ReceiptEffect.ADDS);
    }

    @Test
    void moreOrFewerThanScannedIsSaidAndTheRestIsAdded() throws Exception {
        login();
        LocalDate today = stockService.today();
        Food tea = food("Tea");
        Food jam = food("Jam");
        ShoppingTrip trip = tripService.begin();
        for (Food food : List.of(tea, jam)) {
            stockService.add(new NewLot(food, null, null, StockUnit.PACKAGE, 2.0, 100.0, null, null, null, null, null, null, null,
                    null, null, null, trip, null));
        }
        // paid while the trip is still open: the shopping is done
        Receipt first = draft("One", today, AFTERNOON, 80.0, line(1, "CAJ", StockUnit.PACKAGE, 2, null, 20.0, tea),
                line(2, "CAJ", StockUnit.PACKAGE, 3, null, 30.0, tea), line(3, "DZEM", StockUnit.PACKAGE, 1, null, 30.0, jam));
        Plan plan = receiptService.plan(first);
        assertThat(plan.lines()).extracting(Planned::effect).containsExactly(ReceiptEffect.PRICES, ReceiptEffect.ADDS_REST,
                ReceiptEffect.FEWER);
        assertThat(plan.lines().get(1).adds()).isEqualTo(3);
        receiptService.confirm(first, false);
        assertThat(tripService.current()).isNull();
        assertThat(stockService.ofFood(tea).stream().mapToDouble(Lot::left).sum()).isEqualTo(5);
        assertThat(stockService.ofFood(tea)).allSatisfy(lot -> assertThat(lot.item().getPrice()).isEqualTo(10));
        assertThat(lotOf(jam).left()).isEqualTo(2);

        // the other jam was paid in the next shop, with something nobody scanned
        Receipt second = draft("Two", today, LocalTime.of(18, 10), 31.0, line(1, "JAM", StockUnit.PACKAGE, 1, null, 31.0, jam));
        assertThat(receiptService.plan(second).lines().getFirst().effect()).isEqualTo(ReceiptEffect.PRICES);
        receiptService.confirm(second, false);
        assertThat(lotOf(jam).left()).isEqualTo(2);
        // a third one is a new one
        Receipt third = draft("Two", today, LocalTime.of(19, 0), 32.0, line(1, "JAM", StockUnit.PACKAGE, 1, null, 32.0, jam));
        assertThat(receiptService.plan(third).lines().getFirst().effect()).isEqualTo(ReceiptEffect.ADDS);
    }

    @Test
    void twoShopsOnOneDayKeepTheirTrips() throws Exception {
        login();
        LocalDate today = stockService.today();
        Food milk = food("Milk");
        Food rice = food("Rice");
        Food eggs = food("Eggs");
        for (Food with : List.of(rice, eggs)) {
            ShoppingTrip trip = tripService.begin();
            stockService.add(new NewLot(milk, null, null, StockUnit.PACKAGE, 1.0, 1000.0, null, null, null, null, null, null, null,
                    null, null, null, trip, null));
            stockService.add(new NewLot(with, null, null, StockUnit.PACKAGE, 1.0, 500.0, null, null, null, null, null, null, null,
                    null, null, null, trip, null));
            tripService.finish(trip);
        }
        Receipt later = draft("Two", today, AFTERNOON, 50.0, line(1, "MLEKO", StockUnit.PACKAGE, 1, null, 20.0, milk),
                line(2, "VEJCE", StockUnit.PACKAGE, 1, null, 30.0, eggs));
        assertThat(receiptService.plan(later).notPaid()).isEmpty();
        receiptService.confirm(later, false);
        Receipt earlier = draft("One", today, AFTERNOON, 60.0, line(1, "MLEKO", StockUnit.PACKAGE, 1, null, 25.0, milk),
                line(2, "RYZE", StockUnit.PACKAGE, 1, null, 35.0, rice));
        receiptService.confirm(earlier, false);
        assertThat(stockService.stock()).hasSize(4);
        assertThat(stockService.ofFood(milk)).extracting(lot -> lot.item().getPrice()).containsExactlyInAnyOrder(20.0, 25.0);
    }

    @Test
    void theSameReceiptIsNotAddedTwiceUnlessTheUserSaysSo() throws Exception {
        login();
        LocalDate day = stockService.today().minusDays(1);
        Food tea = food("Tea");
        receiptService.confirm(draft("Lípa s.r.o.", day, AFTERNOON, 20.0,
                line(1, "CAJ", StockUnit.PACKAGE, 1, null, 20.0, tea)), false);
        Receipt again = draft("LIPA", day, AFTERNOON, 20.0, line(1, "CAJ", StockUnit.PACKAGE, 1, null, 20.0, tea));
        assertThat(receiptService.plan(again).repeats()).isNotNull();
        assertThatThrownBy(() -> receiptService.confirm(again, false))
                .isInstanceOf(ReceiptService.RepeatedReceiptException.class);
        assertThat(lotOf(tea).item().getBoughtOn()).isEqualTo(day);
        // another time, another total or another shop is another purchase
        for (Head head : List.of(new Head("LIPA", day, LocalTime.of(17, 43), 20.0, null, "CZK"),
                new Head("LIPA", day, AFTERNOON, 21.0, null, "CZK"), new Head("Dub", day, AFTERNOON, 20.0, null, "CZK"))) {
            assertThat(receiptService.plan(receiptService.change(again, head)).repeats()).isNull();
        }
        receiptService.change(again, new Head("Lipa", day, null, 20.0, null, "CZK"));
        receiptService.confirm(again, true);
        assertThat(stockService.ofFood(tea)).hasSize(2);
    }

    @Test
    void aReceiptOfTheNightBelongsToTheEvening() throws Exception {
        login();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDayStart(LocalTime.of(4, 0));
        settingService.save(setting);
        LocalDate evening = stockService.today().minusDays(2);
        Food tea = food("Tea");
        receiptService.confirm(draft("Shop", evening.plusDays(1), LocalTime.of(0, 30), 20.0,
                line(1, "CAJ", StockUnit.PACKAGE, 1, null, 20.0, tea)), false);
        assertThat(lotOf(tea).item().getBoughtOn()).isEqualTo(evening);
    }

    @Test
    void aLineIsCorrectedLeftOutAndNamed() throws Exception {
        login();
        LocalDate today = stockService.today();
        Food tea = food("Tea");
        Receipt receipt = draft("Shop", today, AFTERNOON, 90.0, line(1, "CAJ", StockUnit.PACKAGE, 1, null, 20.0, null),
                line(2, "NECO", StockUnit.PACKAGE, 1, null, 30.0, null),
                ReceiptLine.read(3, "V?T", null, ReceiptLineKind.UNREADABLE, null, null, null, 40.0, null));
        receiptService.changeLine(receipt, 1, new LineChange(tea, null, null, 2.0, 50.0, null, null));
        receiptService.changeLine(receipt, 2, new LineChange(null, null, null, null, null, null, true));
        receipt = receiptService.changeLine(receipt, 3, new LineChange(null, "Vitamin C", StockUnit.PIECE, 60.0, null, null, null));
        assertThat(receipt.getLines().get(2).kind()).isEqualTo(ReceiptLineKind.FOOD);
        assertThat(receipt.getLines().get(2).out()).isFalse();
        Receipt changed = receipt;
        assertThatThrownBy(() -> receiptService.changeLine(changed, 9, new LineChange(tea, null, null, null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> receiptService.changeLine(changed, 1, new LineChange(null, null, null, -1.0, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        Receipt done = receiptService.confirm(receipt, false);
        assertThat(stockService.stock()).extracting(lot -> lot.item().getLabel()).containsExactlyInAnyOrder("Tea", "Vitamin C");
        assertThat(lotOf(tea).item().getPrice()).isEqualTo(10);
        assertThatThrownBy(() -> receiptService.changeLine(done, 1, new LineChange(null, "x", null, null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        // the food is chosen otherwise the next time, and that is remembered
        Food green = food("Green tea");
        linkService.learn("Shop", "ČAJ", green, null);
        assertThat(linkService.links()).singleElement()
                .satisfies(link -> assertThat(link.getFood().getId()).isEqualTo(green.getId()));
        linkService.forget(linkService.links().getFirst().getUuid());
        assertThat(linkService.remembered("Shop", "CAJ")).isNull();
    }

    @Test
    void textsAreComparedByWhatTheySay() throws Exception {
        assertThat(ShopTexts.shop("Lípa, a.s.")).isEqualTo("LIPA");
        assertThat(ShopTexts.shop(null)).isEmpty();
        assertThat(ShopTexts.text(" Rajč.cherry  250g ")).isEqualTo("RAJC CHERRY 250G");
        assertThat(ShopTexts.similar("RAJC CHERRY 250G", "RAIC CHERRY 250G")).isTrue();
        assertThat(ShopTexts.similar("RAJC CHERRY 250G", "RAJC CHERRY 500G")).isFalse();
        assertThat(ShopTexts.similar("CAJ", "KAJ")).isFalse();
        login();
        Food tomatoes = food("Tomatoes");
        linkService.learn("Lípa", "Rajč.cherry 250g", tomatoes, 250.0);
        assertThat(linkService.remembered("LIPA A.S.", "RAIC.CHERRY 250G").getFood().getId()).isEqualTo(tomatoes.getId());
        assertThat(linkService.remembered("Dub", "RAJC.CHERRY 250G")).isNull();
        // merged into another food, the text means that one
        Food other = food("Cherry tomatoes");
        stockService.replaceFood(tomatoes, other);
        assertThat(linkService.remembered("Lípa", "RAJC CHERRY 250G").getFood().getId()).isEqualTo(other.getId());
        foodService.delete(other, false);
        assertThat(linkService.remembered("Lípa", "RAJC CHERRY 250G")).isNull();
        assertThat(linkService.links()).isEmpty();
    }

    @Test
    void nobodyElseSeesAReceiptOrWhatIsRemembered() throws Exception {
        login();
        Food tea = food("Tea");
        LocalDate today = stockService.today();
        Receipt receipt = draft("Shop", today, AFTERNOON, 20.0, line(1, "CAJ", StockUnit.PACKAGE, 1, null, 20.0, tea));
        linkService.learn("Shop", "CAJ", tea, null);
        StockLink link = linkService.links().getFirst();
        login();
        assertThat(receiptService.latest(10)).isEmpty();
        assertThat(receiptService.open()).isEmpty();
        assertThat(linkService.remembered("Shop", "CAJ")).isNull();
        assertThatThrownBy(() -> receiptService.receipt(receipt.getUuid())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> receiptService.confirm(receipt, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> receiptService.files(receipt)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> linkService.forget(link.getUuid())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theDataFileHasTheReceiptsAndTheTexts() throws Exception {
        login();
        Food tea = food("Tea");
        LocalDate today = stockService.today();
        Receipt receipt = receiptService.confirm(draft("Shop", today, AFTERNOON, 20.0,
                line(1, "CAJ 50G", StockUnit.PACKAGE, 1, 50.0, 20.0, tea)), false);
        draft("Shop", today, AFTERNOON, 99.0, line(1, "NOT CONFIRMED", StockUnit.PACKAGE, 1, null, 99.0, null));
        String json = transferService.exportData();
        assertThat(json).contains("receiptTexts", "CAJ 50G").doesNotContain("NOT CONFIRMED");
        assertThat(transferService.importData(json).warnings()).isEmpty();
        assertThat(receiptService.latest(10)).hasSize(2);
        assertThat(linkService.links()).hasSize(1);

        login();
        assertThat(transferService.importData(json).warnings()).isEmpty();
        Receipt loaded = receiptService.latest(10).getFirst();
        assertThat(loaded.isDone()).isTrue();
        assertThat(loaded.getTime()).isEqualTo(AFTERNOON);
        assertThat(loaded.getLines().getFirst().food()).isNotNull().isNotEqualTo(receipt.getLines().getFirst().food());
        assertThat(linkService.remembered("Shop", "CAJ 50G").getSize()).isEqualTo(50);
        // so the same receipt is noticed here too
        assertThat(receiptService.plan(draft("Shop", today, AFTERNOON, 20.0,
                line(1, "CAJ 50G", StockUnit.PACKAGE, 1, 50.0, 20.0, null))).repeats()).isNotNull();
        assertThat(stockService.stock()).singleElement()
                .satisfies(lot -> assertThat(lot.item().getPrice()).isEqualTo(20));
        String again = transferService.exportData();
        transferService.importData(again);
        assertThat(receiptService.latest(10)).hasSize(2);
    }

    @Test
    void aLongPictureGoesToTheModelInPieces() throws Exception {
        assertThat(ReceiptPictures.pieces(photo(400, 1000))).hasSize(1);
        List<byte[]> pieces = ReceiptPictures.pieces(photo(600, 4000));
        assertThat(pieces).hasSize(3);
        assertThat(ImageIO.read(new ByteArrayInputStream(pieces.getFirst())).getHeight()).isEqualTo(ReceiptPictures.PIECE);
        assertThat(ReceiptPictures.longestSide(3024, 4032)).isEqualTo(1568);
        assertThat(ReceiptPictures.longestSide(1000, 6000)).isEqualTo(6000);
    }
}
