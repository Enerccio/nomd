package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.collections.ProductReading;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ProductDraft;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OffProductService;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockScanService;
import com.github.enerccio.nomd.domain.service.StockScanService.Lookup;
import com.github.enerccio.nomd.domain.service.StockScanService.Scanned;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.domain.service.impl.OffProductServiceImpl;
import com.github.enerccio.nomd.domain.service.impl.StockScanServiceImpl;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Shopping: codes scanned, Open Food Facts asked online (a local server here), photos of unknown products read into drafts. */
class StockScanTest extends NomdTestBase {

    @Autowired
    private StockScanService scanService;
    @Autowired
    private StockService stockService;
    @Autowired
    private ShoppingTripService tripService;
    @Autowired
    private OffProductService offProductService;
    @Autowired
    private DiaryAssistantService assistantService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private SettingService settingService;

    private HttpServer server;
    private final List<String> asked = new CopyOnWriteArrayList<>();
    private final List<String> agents = new CopyOnWriteArrayList<>();
    private volatile String answer;
    private volatile int status = 200;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            asked.add(exchange.getRequestURI().getPath().substring(1));
            agents.add(exchange.getRequestHeaders().getFirst("User-Agent"));
            byte[] data = answer == null ? new byte[0] : answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(answer == null ? status == 200 ? 404 : status : 200, data.length == 0 ? -1 : data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        server.start();
        ((OffProductServiceImpl) AopTestUtils.getUltimateTargetObject(offProductService))
                .setProductsUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/");
        ((StockScanServiceImpl) AopTestUtils.getUltimateTargetObject(scanService)).setQuietMillis(0);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    /** A new valid EAN each time (the database is shared by the tests). */
    private static String ean() {
        String digits = "99" + String.format("%010d", java.util.concurrent.ThreadLocalRandom.current().nextLong(9_999_999_999L));
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            sum += (digits.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        }
        return digits + (10 - sum % 10) % 10;
    }

    private static byte[] photo() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "jpg", out);
        return out.toByteArray();
    }

    private Food food(String barcode) throws Exception {
        Food food = new Food();
        food.setName(uniqueName("beans"));
        if (barcode != null) {
            food.setBarcodes(List.of(barcode));
        }
        return foodService.save(food);
    }

    @Test
    void scanningCountsInOneOpenTripAndIsInTheStockWhenItIsDone() throws Exception {
        login();
        String code = ean();
        Food beans = food(code);
        Scanned first = scanService.scan(null, code, "s1");
        assertThat(first.lookup()).isEqualTo(Lookup.FOUND);
        assertThat(first.more()).isFalse();
        // sent again by the phone's outbox
        assertThat(scanService.scan(null, code, "s1").lot().left()).isEqualTo(1);
        Scanned second = scanService.scan(null, code, "s2");
        assertThat(second.more()).isTrue();
        assertThat(second.lot().left()).isEqualTo(2);
        ShoppingTrip trip = tripService.current();
        assertThat(stockService.ofTrip(trip)).hasSize(1);
        assertThat(stockService.stock()).isEmpty();
        assertThat(stockService.ofFood(beans)).isEmpty();

        scanService.addLoose(trip, null, "Bananas", "s3");
        Lot removed = scanService.addLoose(trip, null, "Mistake", "s4").lot();
        stockService.addMore(removed.item(), -1, "s5");
        assertThat(tripService.finish(trip).isOpen()).isFalse();
        assertThat(tripService.current()).isNull();
        assertThat(stockService.stock()).hasSize(2).allSatisfy(lot -> assertThat(lot.item().isWaiting()).isTrue());
        assertThat(asked).isEmpty();
        // a scan that comes after the trip was finished elsewhere waits as well
        String late = ean();
        food(late);
        scanService.scan(trip, late, "s6");
        assertThat(stockService.stock()).hasSize(3);

        ShoppingTrip other = tripService.begin();
        scanService.scan(other, code, "s7");
        tripService.drop(other);
        assertThat(tripService.current()).isNull();
        assertThat(stockService.stock()).hasSize(3);
    }

    @Test
    void anUnknownCodeIsAskedOfOpenFoodFactsOnceAndTheProductIsShared() throws Exception {
        login();
        String code = ean();
        answer = "{\"status\": 1, \"product\": {\"code\": \"" + code + "\", \"product_name\": \"Test spread\", "
                + "\"brands\": \"Example\", \"product_quantity\": 250, \"quantity\": \"250 g\", \"categories_tags\": "
                + "[\"en:spreads\", \"en:nut-spreads\"], \"image_front_url\": "
                + "\"https://images.openfoodfacts.org/images/products/990/000/000/0001/front_en.3.400.jpg\", "
                + "\"nutriments\": {\"energy-kcal_100g\": 600, \"fat_100g\": 50.5, \"proteins_100g\": 9, \"salt_100g\": 0.5}}}";
        Scanned scanned = scanService.scan(null, code, null);
        assertThat(scanned.lookup()).isEqualTo(Lookup.FOUND);
        Food food = scanned.lot().item().getFood();
        assertThat(food.isShared()).isTrue();
        assertThat(food.getSource()).isEqualTo(FoodSources.OPEN_FOOD_FACTS);
        assertThat(food.getCategory()).isEqualTo("Nut spreads");
        assertThat(food.getSourcePhoto()).isEqualTo("990/000/000/0001/front_en.3");
        assertThat(scanned.lot().item().getSize()).isEqualTo(250.0);
        assertThat(foodService.getNutrients(food).get(Nutrient.SODIUM)).isCloseTo(200, within(1e-9));
        scanService.scan(null, code, null);
        login();
        assertThat(scanService.identify(code).food().getId()).isEqualTo(food.getId());
        assertThat(asked).containsExactly(code);
        assertThat(agents).containsExactly("nomd (barcode lookup)");
    }

    @Test
    void aCodeNobodyKnowsIsAskedOnceAndAnUnreachableServerAgain() throws Exception {
        login();
        String code = ean();
        assertThat(scanService.identify(code).lookup()).isEqualTo(Lookup.NOT_FOUND);
        assertThat(scanService.identify(code).lookup()).isEqualTo(Lookup.NOT_FOUND);
        assertThat(asked).hasSize(1);
        status = 503;
        String other = ean();
        assertThat(scanService.identify(other).lookup()).isEqualTo(Lookup.UNREACHABLE);
        assertThat(scanService.identify(other).lookup()).isEqualTo(Lookup.UNREACHABLE);
        assertThat(asked).hasSize(3);
        assertThatThrownBy(() -> offProductService.setEnabled(false)).isInstanceOf(SecurityException.class);
        loginAdmin();
        offProductService.setEnabled(false);
        try {
            assertThat(scanService.identify(other).lookup()).isEqualTo(Lookup.NOT_FOUND);
            assertThat(asked).hasSize(3);
        } finally {
            offProductService.setEnabled(true);
        }
    }

    @Test
    void aShopsOwnCodeIsNotAskedForAndGivesItsWeight() throws Exception {
        login();
        // 28 12345 00750 C: 750 g
        Scanned first = scanService.scan(null, "2812345007501", "w1");
        assertThat(first.lookup()).isEqualTo(Lookup.NOT_FOUND);
        assertThat(first.lot().item().getUnit()).isEqualTo(StockUnit.GRAMS);
        assertThat(first.lot().left()).isEqualTo(750);
        assertThat(scanService.scan(null, "2812345002505", "w2").lot().left()).isEqualTo(1000);
        Food cheese = food(null);
        scanService.setFood(first.lot().item(), cheese);
        // the same goods next time, of another weight
        assertThat(scanService.identify("2812345003007").food().getId()).isEqualTo(cheese.getId());
        assertThat(asked).isEmpty();
    }

    private Lot waitFor(StockItem item, ProductReading reading) throws Exception {
        for (int i = 0; i < 100; i++) {
            Lot lot = stockService.lot(item.getUuid());
            if (lot.item().getReading() == reading) {
                return lot;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("still " + stockService.lot(item.getUuid()).item().getReading() + " "
                + stockService.lot(item.getUuid()).item().getReadingError());
    }

    private void useAI() throws Exception {
        AI ai = createAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDefaultModel(ai.getId());
        settingService.save(setting);
    }

    @Test
    void thePhotosOfAnUnknownProductBecomeADraftTheUserConfirms() throws Exception {
        login();
        useAI();
        String code = ean();
        String name = uniqueName("Oat bar");
        LocalDate until = LocalDate.now().plusDays(100);
        llm.enqueue(MockLLMResponse.toolCall("propose_food", "{\"food\": {\"name\": \"" + name + "\", \"brand\": \"Example\", "
                        + "\"values\": [{\"nutrient\": \"energy\", \"value\": 400}, {\"nutrient\": \"fat\", \"value\": 10}, "
                        + "{\"nutrient\": \"carbs\", \"value\": 60}, {\"nutrient\": \"protein\", \"value\": 8}], "
                        + "\"portions\": [{\"name\": \"1 package\", \"grams\": 45}]}}"),
                MockLLMResponse.toolCall("set_date", "{\"date\": \"" + until + "\", \"kind\": \"best_before\"}"),
                MockLLMResponse.text("An oat bar."));
        Lot lot = scanService.scan(null, code, null).lot();
        scanService.addPhoto(lot.item(), ProductPhoto.LABEL, photo());
        Lot read = waitFor(lot.item(), ProductReading.DRAFT);
        ProductDraft draft = ProductDraft.of(read.item().getDraft());
        assertThat(draft.name()).isEqualTo(name);
        assertThat(draft.size()).isEqualTo(45);
        assertThat(draft.values()).containsEntry("energy", 400.0);
        // a draft: no food was made
        assertThat(read.item().getFood()).isNull();
        assertThat(foodService.findByBarcode(code)).isEmpty();
        assertThat(llm.getCompletionRequests().getFirst().getRawBody()).contains("data:image/jpeg;base64,");

        Lot confirmed = scanService.confirm(read.item(), null, null, 50.0, null);
        assertThat(confirmed.item().getFood().getName()).isEqualTo(name);
        assertThat(confirmed.item().getSize()).isEqualTo(50.0);
        assertThat(confirmed.item().getUntil()).isEqualTo(until);
        assertThat(confirmed.item().getDraft()).isNull();
        Food food = foodService.findByBarcode(code).getFirst();
        assertThat(foodService.getNutrients(food).get(Nutrient.PROTEIN)).isEqualTo(8.0);
        assertThat(foodService.photos(food)).hasSize(1);
    }

    @Test
    void withTheSettingOffPhotosWaitToBeRead() throws Exception {
        login();
        useAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setStockPhotosRead(false);
        settingService.save(setting);
        Lot lot = scanService.scan(null, ean(), null).lot();
        Lot kept = scanService.addPhoto(lot.item(), ProductPhoto.FRONT, photo());
        assertThat(kept.item().getReading()).isNull();
        assertThat(scanService.photo(kept.item(), ProductPhoto.FRONT)).isNotEmpty();
        llm.enqueue(MockLLMResponse.toolCall("propose_name", "{\"name\": \"Mystery jar\", \"grams\": 300}"),
                MockLLMResponse.text("The label is missing."));
        scanService.read(null);
        Lot read = waitFor(lot.item(), ProductReading.DRAFT);
        Lot named = scanService.confirm(read.item(), null, null, null, null);
        assertThat(named.item().getFood()).isNull();
        assertThat(named.item().getLabel()).isEqualTo("Mystery jar");
        assertThat(named.item().getSize()).isEqualTo(300.0);
        // picked by hand: known by its code from now on
        Food jar = food(null);
        scanService.setFood(named.item(), jar);
        assertThat(scanService.identify(named.item().getBarcode()).food().getId()).isEqualTo(jar.getId());
    }

    @Test
    void theModelReadsDatesAndEstimatesWithoutSettingThemItself() throws Exception {
        login();
        AI ai = createAI();
        Lot milk = stockService.add(NewLot.of(food(null), null, 3.0, 1000.0));
        Lot carrots = stockService.add(NewLot.of(food(null), null, 1.0, null));
        LocalDate until = LocalDate.now().plusDays(6);
        llm.enqueue(MockLLMResponse.toolCall("set_date", "{\"item\": 1, \"date\": \"" + until + "\", \"kind\": \"use_by\", "
                        + "\"packages\": 2, \"daysOpened\": 3}"),
                MockLLMResponse.toolCall("set_date", "{\"item\": 1, \"date\": \"1999-01-01\", \"kind\": \"use_by\"}"),
                MockLLMResponse.text("Two cartons."));
        DiaryAssistantService.DatesAnswer dates = assistantService.readDates(ai, List.of(milk, carrots), List.of(photo()),
                (n, a) -> { }, () -> false);
        assertThat(dates.dates()).singleElement().satisfies(date -> {
            assertThat(date.item().getId()).isEqualTo(milk.item().getId());
            assertThat(date.until()).isEqualTo(until);
            assertThat(date.kind()).isEqualTo(StockDateKind.USE_BY);
            assertThat(date.packages()).isEqualTo(2);
            assertThat(date.openDays()).isEqualTo(3);
        });
        assertThat(stockService.lot(milk.item().getUuid()).item().getUntil()).isNull();

        llm.enqueue(MockLLMResponse.toolCall("set_good_for", "{\"days\": 14, \"reason\": \"Root vegetables keep.\"}"),
                MockLLMResponse.text("About two weeks."));
        DiaryAssistantService.KeepingAnswer keeping = assistantService.estimateKeeping(ai, carrots.item(),
                List.of(com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage.of(
                        com.github.enerccio.llm.commons.domain.service.inference.LLMRole.USER, "How long?")),
                (n, a) -> { }, () -> false);
        assertThat(keeping.lot().item().getUntilKind()).isEqualTo(StockDateKind.ESTIMATED);
        assertThat(keeping.lot().item().getEstimateNote()).isEqualTo("Root vegetables keep.");
    }
}
