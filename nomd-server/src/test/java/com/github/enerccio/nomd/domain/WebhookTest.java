package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.api.ApiDispatcher;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.llm.commons.domain.security.permissions.PermissionType;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.model.impl.Webhook;
import com.github.enerccio.llm.commons.domain.model.impl.WebhookDelivery;
import com.github.enerccio.llm.commons.domain.service.WebhookService;
import com.github.enerccio.llm.commons.domain.webhook.WebhookDeliveryStatus;
import com.github.enerccio.llm.commons.domain.webhook.WebhookSender;
import com.github.enerccio.llm.commons.domain.webhook.WebhookWorker;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.WebhookEvent;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.*;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookTest extends NomdTestBase {

    @Autowired
    private WebhookService webhookService;

    @Autowired
    private WebhookWorker worker;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private ApiDispatcher dispatcher;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService dayService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private SettingService settingService;

    /** What the receiver got: the headers it looks at and the body. */
    record Received(Map<String, String> headers, String body) {
        JsonObject json() {
            return JsonParser.parseString(body).getAsJsonObject();
        }

        String type() {
            return json().get("type").getAsString();
        }
    }

    private HttpServer server;
    private final List<Received> received = new CopyOnWriteArrayList<>();
    private volatile int answer = 200;

    @BeforeEach
    void receiver() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/hook", exchange -> {
            Map<String, String> headers = new HashMap<>();
            for (String name : List.of("Content-Type", "X-Nomd-Event", "X-Nomd-Delivery", "X-Nomd-Timestamp", "X-Nomd-Signature")) {
                headers.put(name, exchange.getRequestHeaders().getFirst(name));
            }
            received.add(new Received(headers, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            exchange.sendResponseHeaders(answer, -1);
            exchange.close();
        });
        server.start();
    }

    private static final String BASE = "https://enerccio.github.io/nomd/protocol/";
    private static final SchemaRegistry SCHEMAS = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
            builder -> builder.schemaIdResolvers(r -> r.mapPrefix(BASE, "classpath:nomd-protocol/schemas/")));

    /** Every event the receiver got follows nomd-protocol's WebhookEvent. */
    @AfterEach
    void stop() {
        server.stop(0);
        for (Received r : received) {
            List<Error> errors = SCHEMAS.getSchema(SchemaLocation.of(BASE + "WebhookEvent.schema.json"))
                    .validate(r.body(), InputFormat.JSON);
            assertThat(errors).as(r.body()).isEmpty();
        }
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/hook?token=x";
    }

    /** A user who may have webhooks to addresses on this machine. */
    private User localUser() throws Exception {
        User user = login();
        setPermission(user, PermissionType.NOTIFICATIONS, true);
        updatePermission(user, PermissionType.NOTIFICATIONS, permission -> permission.setNotificationsAllowLocal(true));
        return user;
    }

    private WebhookService.Created hook(Set<WebhookEvent> events) throws Exception {
        return webhookService.create(uniqueName("hook"), url(), true, codes(events), null);
    }

    private static Set<String> codes(Set<WebhookEvent> events) {
        return events.stream().map(WebhookEvent::getCode).collect(java.util.stream.Collectors.toSet());
    }

    private List<Received> of(WebhookEvent event) {
        return received.stream().filter(r -> r.type().equals(event.getCode())).toList();
    }

    private Food food(double energy, double protein) throws Exception {
        Food food = new Food();
        food.setName(uniqueName("food"));
        food.setKind(FoodKind.FOOD);
        food.setPortions(List.of(new Portion("slice", "1 slice", 40.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, energy, Nutrient.PROTEIN, protein, Nutrient.FAT, 1.0,
                Nutrient.CARBS, 10.0), null);
        return food;
    }

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    @Test
    void theSignatureIsTheHmacOfTheTimestampAndTheBody() throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("s3cret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expected = HexFormat.of().formatHex(mac.doFinal("1700000000.{\"a\":1}".getBytes(StandardCharsets.UTF_8)));
        assertThat(WebhookSender.sign("s3cret", 1700000000L, "{\"a\":1}")).isEqualTo("sha256=" + expected);
    }

    @Test
    void theTestIsSignedAndDelivered() throws Exception {
        User user = localUser();
        WebhookService.Created created = hook(Set.of());
        assertThat(created.secret()).hasSizeGreaterThan(40);

        WebhookDelivery delivery = webhookService.sendTest(created.webhook());

        assertThat(delivery.getStatus()).isEqualTo(WebhookDeliveryStatus.DELIVERED);
        assertThat(delivery.getStatusCode()).isEqualTo(200);
        assertThat(received).hasSize(1);
        Received ping = received.getFirst();
        JsonObject envelope = ping.json();
        assertThat(envelope.get("type").getAsString()).isEqualTo("ping");
        assertThat(envelope.get("version").getAsInt()).isEqualTo(1);
        assertThat(envelope.get("user").getAsString()).isEqualTo(user.getLogin());
        assertThat(envelope.has("day")).isFalse();
        assertThat(envelope.get("createdAt").getAsString()).endsWith("Z");
        assertThat(ping.headers().get("Content-Type")).isEqualTo("application/json");
        assertThat(ping.headers().get("X-Nomd-Event")).isEqualTo("ping");
        assertThat(ping.headers().get("X-Nomd-Delivery")).isEqualTo(envelope.get("id").getAsString());
        long timestamp = Long.parseLong(ping.headers().get("X-Nomd-Timestamp"));
        assertThat(ping.headers().get("X-Nomd-Signature")).isEqualTo(WebhookSender.sign(created.secret(), timestamp, ping.body()));

        // the stored secret is encrypted and still signs; a new one replaces it
        String renewed = webhookService.newSecret(created.webhook());
        assertThat(renewed).isNotEqualTo(created.secret());
        webhookService.sendTest(created.webhook());
        Received second = received.get(1);
        assertThat(second.headers().get("X-Nomd-Signature")).isEqualTo(WebhookSender.sign(renewed,
                Long.parseLong(second.headers().get("X-Nomd-Timestamp")), second.body()));
        assertThat(webhookService.recentDeliveries(created.webhook(), 10)).hasSize(2);
    }

    @Test
    void aChangeOfAnApiKeyCarriesTheKeyAsItsActor() throws Exception {
        localUser();
        hook(Set.of(WebhookEvent.ENTRY_ADDED, WebhookEvent.ENTRY_DELETED));
        Food food = food(100, 5);
        ApiKeyService.CreatedKey key = apiKeyService.create("Joi", Set.of(ApiScope.WRITE), null);

        // a change in the web app: no actor
        diaryService.log(LocalDate.of(2026, 3, 1), food, 10, null, null);
        // a call of the API: the key that made it
        ApiResponse response = dispatcher.handle(new ApiRequest("POST", ApiDispatcher.PREFIX + "/days/2026-03-01/entries", Map.of(),
                "Bearer " + key.token(), """
                {"food": "%s", "amount": 1, "portion": "slice"}
                """.formatted(food.getUuid()).getBytes(StandardCharsets.UTF_8)));
        assertThat(response.status()).as(response.bodyText()).isLessThan(300);
        diaryService.log(LocalDate.of(2026, 3, 1), food, 30, null, null);

        assertThat(worker.deliverDue(System.currentTimeMillis() + 1000)).isEqualTo(3);
        List<Received> added = of(WebhookEvent.ENTRY_ADDED);
        assertThat(added).hasSize(3);
        assertThat(added.stream().map(r -> r.json().get("actor")).toList()).filteredOn(Objects::nonNull).hasSize(1);
        JsonObject actor = added.stream().map(r -> r.json()).filter(j -> j.has("actor")).findFirst().orElseThrow()
                .getAsJsonObject("actor");
        assertThat(actor.get("key").getAsString()).isEqualTo(key.key().getUuid());
        assertThat(actor.get("name").getAsString()).isEqualTo("Joi");
        assertThat(actor.get("kind").getAsString()).isEqualTo("key");
    }

    @Test
    void localAddressesNeedThePermission() throws Exception {
        User user = login();
        assertThat(webhookService.mayUse(user)).isFalse();
        assertThatThrownBy(() -> hook(Set.of())).isInstanceOf(SecurityException.class);

        setPermission(user, PermissionType.NOTIFICATIONS, true);
        assertThat(webhookService.mayUse(user)).isTrue();
        assertThat(webhookService.checkUrl(url())).isEqualTo(WebhookSender.ONLY_PUBLIC);
        assertThat(webhookService.checkUrl("http://169.254.169.254/latest")).isEqualTo(WebhookSender.ONLY_PUBLIC);
        assertThat(webhookService.checkUrl("ftp://example.com/x")).isNotNull();
        assertThatThrownBy(() -> hook(Set.of())).isInstanceOf(IllegalArgumentException.class)
                .hasMessage(WebhookSender.ONLY_PUBLIC);

        updatePermission(user, PermissionType.NOTIFICATIONS, permission -> permission.setNotificationsAllowLocal(true));
        WebhookService.Created created = hook(Set.of(WebhookEvent.ENTRY_ADDED));

        // the permission for local addresses taken back: refused when it is called
        updatePermission(user, PermissionType.NOTIFICATIONS, permission -> permission.setNotificationsAllowLocal(false));
        WebhookDelivery delivery = webhookService.sendTest(created.webhook());
        assertThat(delivery.getStatus()).isEqualTo(WebhookDeliveryStatus.FAILED);
        assertThat(delivery.getError()).isEqualTo(WebhookSender.ONLY_PUBLIC);

        // no permission at all: an event waiting is given up, nothing reaches the address
        updatePermission(user, PermissionType.NOTIFICATIONS, permission -> permission.setNotificationsAllowLocal(true));
        diaryService.log(LocalDate.of(2026, 3, 1), food(100, 5), 50, null, null);
        setPermission(user, PermissionType.NOTIFICATIONS, false);
        assertThatThrownBy(() -> webhookService.sendTest(created.webhook())).isInstanceOf(SecurityException.class);
        assertThat(worker.deliverDue(System.currentTimeMillis() + 1000)).isEqualTo(1);
        WebhookDelivery given = webhookService.recentDeliveries(created.webhook(), 1).getFirst();
        assertThat(given.getType()).isEqualTo("diary.entry.added");
        assertThat(given.getStatus()).isEqualTo(WebhookDeliveryStatus.FAILED);
        assertThat(given.getAttempts()).isZero();
        assertThat(received).isEmpty();
    }

    @Test
    void aFailedDeliveryIsTriedAgainWithTheSameIdThenGivenUp() throws Exception {
        localUser();
        hook(Set.of(WebhookEvent.ENTRY_ADDED));
        answer = 500;
        diaryService.log(LocalDate.of(2026, 3, 2), food(100, 5), 50, null, null);

        long now = System.currentTimeMillis() + 1000;
        assertThat(worker.deliverDue(now)).isEqualTo(1);
        WebhookDelivery delivery = webhookService.findDue(Long.MAX_VALUE, 10).getFirst();
        assertThat(delivery.getStatus()).isEqualTo(WebhookDeliveryStatus.PENDING);
        assertThat(delivery.getAttempts()).isEqualTo(1);
        assertThat(delivery.getStatusCode()).isEqualTo(500);
        assertThat(delivery.getNextAttempt()).isEqualTo(now + 60_000);

        // not before its time
        assertThat(worker.deliverDue(now + 59_000)).isZero();
        long at = now;
        for (int minutes : WebhookService.RETRY_MINUTES) {
            at += minutes * 60_000L;
            assertThat(worker.deliverDue(at)).isEqualTo(1);
        }
        WebhookDelivery last = webhookService.findDelivery(delivery.getId());
        assertThat(last.getStatus()).isEqualTo(WebhookDeliveryStatus.FAILED);
        assertThat(last.getAttempts()).isEqualTo(1 + WebhookService.RETRY_MINUTES.length);
        assertThat(received).hasSize(6);
        assertThat(received.stream().map(r -> r.headers().get("X-Nomd-Delivery")).distinct()).hasSize(1);
        assertThat(worker.deliverDue(Long.MAX_VALUE)).isZero();

        // a receiver back up gets the next one at once
        answer = 204;
        diaryService.log(LocalDate.of(2026, 3, 2), food(100, 5), 50, null, null);
        assertThat(worker.deliverDue(System.currentTimeMillis() + 1000)).isEqualTo(1);
        assertThat(received).hasSize(7);
    }

    @Test
    void aCheatMealIsToldToTheWebhooks() throws Exception {
        localUser();
        hook(EnumSet.allOf(WebhookEvent.class));
        energyProfileService.save(settingService.getOrCreate(UserSetting.class), 1000.0);
        LocalDate today = today();
        dayService.setCheat(today, true);
        // 1700 kcal: 700 over, what is meant on a cheat meal's day
        diaryService.log(today, food(100, 5), 1700, null, null);
        dayService.setCheatRepay(today.plusDays(1), 100);
        dayService.setCompleted(today, true);
        worker.deliverDue(System.currentTimeMillis() + 1000);

        List<Received> changed = of(WebhookEvent.CHEAT_CHANGED);
        assertThat(changed).hasSize(2);
        JsonObject set = changed.getFirst().json().getAsJsonObject("data").getAsJsonObject("cheat");
        assertThat(set.get("on").getAsBoolean()).isTrue();
        assertThat(set.get("day").getAsString()).isEqualTo(today.toString());
        JsonObject repaid = changed.get(1).json();
        assertThat(repaid.get("day").getAsString()).isEqualTo(today.plusDays(1).toString());
        assertThat(repaid.getAsJsonObject("data").getAsJsonObject("cheat").get("repay").getAsDouble()).isEqualTo(100);
        assertThat(repaid.getAsJsonObject("data").getAsJsonObject("cheat").get("deficit").getAsDouble()).isEqualTo(200);

        assertThat(of(WebhookEvent.ENTRY_ADDED).getFirst().json().getAsJsonObject("data").get("cheatMeal").getAsBoolean())
                .isTrue();
        JsonObject exceeded = of(WebhookEvent.BUDGET_EXCEEDED).getFirst().json().getAsJsonObject("data");
        assertThat(exceeded.getAsJsonObject("cheat").get("on").getAsBoolean()).isTrue();
        JsonObject finished = of(WebhookEvent.DAY_FINISHED).getFirst().json().getAsJsonObject("data");
        assertThat(finished.getAsJsonObject("cheat").get("over").getAsDouble()).isEqualTo(700);
        assertThat(finished.getAsJsonObject("cheat").get("remaining").getAsDouble()).isEqualTo(700);

        // taken back: on is false, nothing concerns the day any more
        dayService.setCompleted(today, false);
        dayService.setCheat(today, false);
        worker.deliverDue(System.currentTimeMillis() + 1000);
        assertThat(of(WebhookEvent.CHEAT_CHANGED)).last().satisfies(r ->
                assertThat(r.json().getAsJsonObject("data").getAsJsonObject("cheat").get("on").getAsBoolean()).isFalse());
    }

    @Test
    void theDiaryFiresItsEvents() throws Exception {
        localUser();
        hook(EnumSet.allOf(WebhookEvent.class));
        // a webhook that is off gets nothing
        webhookService.create(uniqueName("off"), url(), false, Set.of(WebhookEvent.ENTRY_ADDED.getCode()), null);
        energyProfileService.save(settingService.getOrCreate(UserSetting.class), 1000.0);
        LocalDate today = today();
        Food bread = food(250, 8);

        DiaryEntry entry = diaryService.add(today, bread, 2, "slice", null, "08:30");
        diaryService.change(entry, 3, "slice", "09:00");
        DiaryEntry big = diaryService.log(today, bread, 500, null, null);
        diaryService.log(today, bread, 10, null, null);
        diaryService.remove(List.of(big));
        dayService.setAiNote(today, "A fine day.");
        dayService.addWater(today, 750);
        dayService.setCompleted(today, true);
        dayService.setAiNote(today, "A finished day.");
        biometricService.record(Biometric.WEIGHT, 80.5, "kg", new Date());
        biometricService.recordPhoto("me.png", png(), new Date(), true);
        worker.deliverDue(System.currentTimeMillis() + 1000);

        List<Received> added = of(WebhookEvent.ENTRY_ADDED);
        assertThat(added).hasSize(3);
        JsonObject data = added.getFirst().json().getAsJsonObject("data");
        assertThat(added.getFirst().json().get("day").getAsString()).isEqualTo(today.toString());
        assertThat(data.get("entryId").getAsString()).isEqualTo(entry.getUuid());
        assertThat(data.getAsJsonObject("food").get("id").getAsString()).isEqualTo(bread.getUuid());
        assertThat(data.getAsJsonObject("food").get("name").getAsString()).isEqualTo(bread.getName());
        assertThat(data.get("grams").getAsDouble()).isEqualTo(80);
        assertThat(data.getAsJsonObject("portion").get("name").getAsString()).isEqualTo("1 slice");
        assertThat(data.getAsJsonObject("portion").get("count").getAsDouble()).isEqualTo(2);
        assertThat(data.get("energy").getAsDouble()).isEqualTo(200);
        assertThat(data.get("protein").getAsDouble()).isEqualTo(6.4);
        assertThat(data.getAsJsonObject("mealGroup").get("key").isJsonNull()).isTrue();
        assertThat(data.getAsJsonObject("mealGroup").get("name").getAsString()).isEqualTo("Other");

        JsonObject changed = of(WebhookEvent.ENTRY_CHANGED).getFirst().json().getAsJsonObject("data");
        assertThat(changed.get("grams").getAsDouble()).isEqualTo(120);
        assertThat(changed.get("time").getAsString()).isEqualTo("09:00");
        assertThat(of(WebhookEvent.ENTRY_DELETED).getFirst().json().getAsJsonObject("data").get("entryId").getAsString())
                .isEqualTo(big.getUuid());

        // over the budget of 1000 kcal once: 300 + 1250, then another entry
        List<Received> exceeded = of(WebhookEvent.BUDGET_EXCEEDED);
        assertThat(exceeded).hasSize(1);
        assertThat(exceeded.getFirst().json().getAsJsonObject("data").get("eaten").getAsDouble()).isEqualTo(1550);
        assertThat(exceeded.getFirst().json().getAsJsonObject("data").get("budget").getAsDouble()).isEqualTo(1000);

        // the evaluation of a day not finished yet and of a finished one are events of their own
        assertThat(of(WebhookEvent.EVALUATION_UNFINISHED)).singleElement().satisfies(r ->
                assertThat(r.json().getAsJsonObject("data").get("text").getAsString()).isEqualTo("A fine day."));
        assertThat(of(WebhookEvent.EVALUATION_READY)).singleElement().satisfies(r ->
                assertThat(r.json().getAsJsonObject("data").get("text").getAsString()).isEqualTo("A finished day."));
        JsonObject finished = of(WebhookEvent.DAY_FINISHED).getFirst().json().getAsJsonObject("data");
        assertThat(finished.get("eaten").getAsDouble()).isEqualTo(325);
        assertThat(finished.get("budget").getAsDouble()).isEqualTo(1000);
        assertThat(finished.getAsJsonArray("macros")).isNotEmpty();
        assertThat(finished.get("water").getAsDouble()).isEqualTo(750);
        assertThat(finished.has("waterFood")).isTrue();
        assertThat(finished.has("waterEstimated")).isTrue();
        assertThat(finished.get("waterGoal").getAsDouble()).isEqualTo(2000);
        // finishing a finished day again is no event
        dayService.setCompleted(today, true);

        List<Received> measured = of(WebhookEvent.BIOMETRIC_RECORDED);
        assertThat(measured).hasSize(1);
        assertThat(measured.getFirst().json().getAsJsonObject("data").get("metric").getAsString()).isEqualTo("weight");
        assertThat(measured.getFirst().json().getAsJsonObject("data").get("value").getAsDouble()).isEqualTo(80.5);
        assertThat(measured.getFirst().json().getAsJsonObject("data").get("unit").getAsString()).isEqualTo("kg");
        worker.deliverDue(System.currentTimeMillis() + 1000);
        assertThat(of(WebhookEvent.DAY_FINISHED)).hasSize(1);
    }

    @Test
    void theScheduledEventsComeAtTheirHourOnce() throws Exception {
        localUser();
        WebhookService.Created created = webhookService.create(uniqueName("hook"), url(), true,
                codes(Set.of(WebhookEvent.TARGETS_SHORT, WebhookEvent.NOTHING_LOGGED, WebhookEvent.WEEKLY_SUMMARY)), null);
        energyProfileService.save(settingService.getOrCreate(UserSetting.class), 2000.0);
        LocalDate day = LocalDate.of(2026, 5, 13);

        worker.runScheduled(day.atTime(10, 0));
        worker.deliverDue(System.currentTimeMillis() + 1000);
        // too early for both; the week's summary comes once the week has started
        assertThat(of(WebhookEvent.TARGETS_SHORT)).isEmpty();
        assertThat(of(WebhookEvent.NOTHING_LOGGED)).isEmpty();
        assertThat(of(WebhookEvent.WEEKLY_SUMMARY)).hasSize(1);
        JsonObject weekly = of(WebhookEvent.WEEKLY_SUMMARY).getFirst().json();
        assertThat(weekly.getAsJsonObject("data").get("daysLogged").getAsInt()).isZero();
        assertThat(LocalDate.parse(weekly.getAsJsonObject("data").get("to").getAsString())).isBefore(day);

        worker.runScheduled(day.atTime(14, 5));
        worker.deliverDue(System.currentTimeMillis() + 1000);
        assertThat(of(WebhookEvent.NOTHING_LOGGED)).hasSize(1);
        assertThat(of(WebhookEvent.NOTHING_LOGGED).getFirst().json().get("day").getAsString()).isEqualTo(day.toString());

        diaryService.log(day, food(100, 5), 100, null, null);
        worker.runScheduled(day.atTime(20, 30));
        worker.runScheduled(day.atTime(21, 30));
        worker.deliverDue(System.currentTimeMillis() + 1000);
        assertThat(of(WebhookEvent.NOTHING_LOGGED)).hasSize(1);
        assertThat(of(WebhookEvent.WEEKLY_SUMMARY)).hasSize(1);
        List<Received> shortOf = of(WebhookEvent.TARGETS_SHORT);
        assertThat(shortOf).hasSize(1);
        JsonObject protein = shortOf.getFirst().json().getAsJsonObject("data").getAsJsonArray("macros").asList().stream()
                .map(e -> e.getAsJsonObject()).filter(m -> m.get("nutrient").getAsString().equals(Nutrient.PROTEIN.getCode()))
                .findFirst().orElseThrow();
        assertThat(protein.get("amount").getAsDouble()).isEqualTo(5);
        // 20 % of 2000 kcal at 4 kcal a gram
        assertThat(protein.get("target").getAsDouble()).isEqualTo(100);
        // no water was drunk: the water is short of its goal (recommended: 2000 ml without a body) as well
        JsonObject shortData = shortOf.getFirst().json().getAsJsonObject("data");
        assertThat(shortData.get("water").getAsDouble()).isZero();
        assertThat(shortData.get("waterFood").getAsDouble()).isZero();
        // the food has no water value: 100 - 5 - 1 - 10 g of its 100 g by difference
        assertThat(shortData.get("waterEstimated").getAsDouble()).isEqualTo(84);
        assertThat(shortData.get("waterGoal").getAsDouble()).isEqualTo(2000);

        // the next day: again; a webhook that is off: nothing
        webhookService.update(created.webhook(), created.webhook().getName(), url(), false,
                codes(Set.of(WebhookEvent.TARGETS_SHORT)), java.util.Map.of());
        worker.runScheduled(day.plusDays(1).atTime(22, 0));
        worker.deliverDue(System.currentTimeMillis() + 1000);
        assertThat(of(WebhookEvent.TARGETS_SHORT)).hasSize(1);
    }

    /** A tiny PNG. */
    private static byte[] png() {
        return Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");
    }
}
