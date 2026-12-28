package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.OffSendService;
import com.github.enerccio.nomd.domain.service.OffSendService.Photo;
import com.github.enerccio.nomd.domain.service.OffSendService.Shipment;
import com.github.enerccio.nomd.domain.service.impl.OffSendServiceImpl;
import com.github.mvysny.kaributesting.v10.MockVaadin;
import com.sun.net.httpserver.HttpServer;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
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
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.github.mvysny.kaributesting.v10.LocatorJ._find;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Products sent to Open Food Facts: what may go, what is sent, what they refuse. Their server is a local one. */
class OffSendTest extends PlatformUITestBase {

    private static final String CODE = "0099000000103";

    @Autowired
    private OffSendService sending;

    @Autowired
    private FoodService foodService;

    private record Request(String path, String body) {
        Map<String, String> form() {
            Map<String, String> form = new LinkedHashMap<>();
            for (String field : body.split("&")) {
                String[] parts = field.split("=", 2);
                form.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
            }
            return form;
        }
    }

    private HttpServer server;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private volatile String product;
    private volatile int writeStatus = 200;
    private volatile String photoAnswer = "{\"status\":\"status ok\",\"imgid\":1}";

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            requests.add(new Request(path, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1)));
            boolean read = path.startsWith("/api/");
            int status = read ? product == null ? 404 : 200 : writeStatus;
            String answer = read ? product == null ? "{\"status\":0}" : "{\"status\":1,\"product\":" + product + "}"
                    : path.endsWith("product_jqm2.pl") ? "{\"status\":1,\"status_verbose\":\"fields saved\"}" : photoAnswer;
            byte[] data = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        server.start();
        ((OffSendServiceImpl) AopTestUtils.getUltimateTargetObject(sending))
                .setServer("http://127.0.0.1:" + server.getAddress().getPort());
        loginAdmin();
        sending.setAccount("tester", "a made-up password");
    }

    @AfterEach
    void stopServer() throws Exception {
        loginAdmin();
        sending.setAccount(null, null);
        ((OffSendServiceImpl) AopTestUtils.getUltimateTargetObject(sending)).setServer(null);
        server.stop(0);
    }

    private Food muesli() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("Oat muesli"));
        food.setBrand("Mill & Co");
        food.setNotes("a private note");
        food.setBarcodes(List.of("2012345678903", CODE));
        food.setPortions(List.of(new Portion("package", "1 package", 500.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 372.0, Nutrient.CARBS, 68.0, Nutrient.FIBER, 8.0,
                Nutrient.SODIUM, 120.0, Nutrient.VITAMIN_D, 100.0, Nutrient.VITAMIN_B12, 2.5), null);
        foodService.setNutrient(food, Nutrient.IRON, 4.0, NutrientEstimateService.AI_VALUE_SOURCE);
        foodService.setNutrient(food, Nutrient.ZINC, 2.0, "usda-sr-legacy");
        return foodService.find(food.getId());
    }

    private static Shipment shipment(boolean added, String name, Set<Nutrient> values, Map<Photo, byte[]> photos) {
        return new Shipment(added, "cs", name, "Mill & Co", "500 g", values, true, photos);
    }

    @Test
    void onlyWhatIsOnThePackageMayGo() throws Exception {
        login();
        Food food = muesli();
        assertThat(sending.barcode(food)).as("not the shop's own code").isEqualTo(CODE);
        assertThat(sending.values(food, true)).containsOnlyKeys(Nutrient.ENERGY, Nutrient.CARBS, Nutrient.FIBER,
                Nutrient.SODIUM, Nutrient.VITAMIN_D, Nutrient.VITAMIN_B12).containsEntry(Nutrient.CARBS, 60.0);
        assertThat(sending.values(food, false)).containsEntry(Nutrient.CARBS, 68.0);

        // an estimated fiber is in the total, not in a European label's carbohydrates
        foodService.setNutrient(food, Nutrient.FIBER, 8.0, NutrientEstimateService.AI_VALUE_SOURCE);
        assertThat(sending.values(food, true)).containsEntry(Nutrient.CARBS, 60.0).doesNotContainKey(Nutrient.FIBER);
        assertThat(sending.values(food, false)).doesNotContainKeys(Nutrient.CARBS, Nutrient.FIBER);

        food.setProvenance(Provenance.ESTIMATE);
        assertThat(sending.values(food, true)).isEmpty();

        Food imported = muesli();
        imported.setSource(FoodSources.CRONOMETER);
        assertThat(sending.values(imported, true)).isEmpty();

        Food other = muesli();
        login();
        assertThat(sending.barcode(other)).as("another user's food").isNull();
    }

    @Test
    void theTextsAndValuesGoWithTheirUnitsAndNothingElse() throws Exception {
        login();
        Food food = muesli();
        Map<Photo, String> refused = sending.send(food, shipment(true, "Ovesné müsli",
                sending.values(food, true).keySet(), Map.of()));

        assertThat(refused).isEmpty();
        assertThat(requests).hasSize(1);
        assertThat(requests.getFirst().path()).isEqualTo("/cgi/product_jqm2.pl");
        Map<String, String> form = requests.getFirst().form();
        assertThat(form).containsEntry("code", CODE).containsEntry("user_id", "tester")
                .containsEntry("password", "a made-up password").containsEntry("lang", "cs").containsEntry("lc", "cs")
                .containsEntry("product_name", "Ovesné müsli").containsEntry("brands", "Mill & Co")
                .containsEntry("quantity", "500 g").containsEntry("nutrition_data_per", "100g")
                .containsEntry("nutriment_energy-kcal", "372").containsEntry("nutriment_energy-kcal_unit", "kcal")
                .containsEntry("nutriment_carbohydrates", "60").containsEntry("nutriment_carbohydrates_unit", "g")
                .containsEntry("nutriment_sodium", "120").containsEntry("nutriment_sodium_unit", "mg")
                // 100 IU are 2.5 µg
                .containsEntry("nutriment_vitamin-d", "0.0025").containsEntry("nutriment_vitamin-d_unit", "mg")
                .containsEntry("nutriment_vitamin-b12", "0.0025");
        assertThat(form.keySet()).noneMatch(field -> field.contains("iron") || field.contains("zinc"));
        assertThat(form.values()).noneMatch(value -> value.contains("private"));

        // the same user has the same random id, another one another
        sending.send(food, shipment(false, "", Set.of(), Map.of()));
        login();
        Food others = muesli();
        sending.send(others, shipment(false, "", Set.of(), Map.of()));
        assertThat(requests.get(1).form()).containsEntry("app_uuid", form.get("app_uuid")).doesNotContainKey("lang");
        assertThat(requests.get(2).form().get("app_uuid")).isNotEqualTo(form.get("app_uuid"));

        assertThatThrownBy(() -> sending.send(others, shipment(false, "", Set.of(Nutrient.IRON), Map.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(requests).hasSize(3);
    }

    @Test
    void aPhotoGoesAsWhatItShowsAndARefusedOneIsNamed() throws Exception {
        login();
        Food food = muesli();
        byte[] photo = "a small JPEG".getBytes(StandardCharsets.US_ASCII);
        assertThat(sending.send(food, shipment(true, "Muesli", Set.of(), Map.of(Photo.FRONT, photo)))).isEmpty();
        assertThat(requests.getLast().path()).isEqualTo("/cgi/product_image_upload.pl");
        assertThat(requests.getLast().body()).contains("name=\"imagefield\"\r\n\r\nfront_cs\r\n",
                "name=\"imgupload_front_cs\"; filename=\"front_cs.jpg\"", "a small JPEG");

        photoAnswer = "{\"status\":\"status not ok\",\"error\":\"too blurred\"}";
        assertThat(sending.send(food, shipment(false, "", Set.of(), Map.of(Photo.NUTRITION, photo))))
                .containsExactly(Map.entry(Photo.NUTRITION, "too blurred"));

        byte[] located = "xxExif\0\0xx".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> sending.send(food, shipment(false, "", Set.of(), Map.of(Photo.FRONT, located))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aRefusedAccountSaysSoAndOnlyAnAdministratorSetsIt() throws Exception {
        login();
        Food food = muesli();
        writeStatus = 403;
        assertThatThrownBy(() -> sending.send(food, shipment(true, "Muesli", Set.of(), Map.of())))
                .isInstanceOfSatisfying(OffSendService.RefusedException.class, e -> assertThat(e.isLogin()).isTrue());
        assertThatThrownBy(() -> sending.setAccount("me", "x")).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> sending.getUser()).isInstanceOf(SecurityException.class);

        loginAdmin();
        // the password stays with its user name only
        sending.setAccount("tester", "");
        assertThat(sending.isEnabled()).isTrue();
        sending.setAccount("somebody", "");
        assertThat(sending.isEnabled()).isFalse();
    }

    private OffSendDialog open(Food food) throws Exception {
        OffSendDialog dialog = new OffSendDialog(food);
        dialog.open();
        waitFor(dialog);
        return dialog;
    }

    private void waitFor(OffSendDialog dialog) throws Exception {
        for (int i = 0; i < 1000 && dialog.isWaitingForTest(); i++) {
            Thread.sleep(10);
            MockVaadin.clientRoundtrip();
        }
        assertThat(dialog.isWaitingForTest()).isFalse();
    }

    @Test
    void theDialogPicksWhatTheyLackAndSendsOnlyWhenConfirmed() throws Exception {
        login();
        Food food = muesli();
        product = "{\"product_name\":\"Muesli\",\"nutrition_data_per\":\"100g\",\"nutriments\":"
                + "{\"energy-kcal_100g\":380,\"sodium_100g\":0.12}}";
        OffSendDialog dialog = open(food);
        assertThat(dialog.statusForTest()).contains(CODE);
        assertThat(dialog.pickedForTest()).containsExactlyInAnyOrder(Nutrient.CARBS, Nutrient.FIBER,
                Nutrient.VITAMIN_D, Nutrient.VITAMIN_B12);
        assertThat(dialog.canSendForTest()).isFalse();
        dialog.confirmForTest();
        assertThat(dialog.canSendForTest()).isTrue();

        dialog.sendForTest();
        waitFor(dialog);
        assertThat(requests.getLast().form()).doesNotContainKeys("product_name", "nutriment_energy-kcal", "lang")
                .containsEntry("brands", "Mill & Co").containsEntry("quantity", "500 g");
        assertThat(dialog.statusForTest()).contains("/product/" + CODE);
    }

    private static byte[] png(int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void aPhotoOfTheFoodGoesOnlyOnceTheUserSaysWhatItShows() throws Exception {
        login();
        Food food = foodService.addPhoto(muesli(), "front.png", png(800, 600));
        food = foodService.addPhoto(food, "small.png", png(300, 100));
        product = "{\"product_name\":\"Muesli\",\"brands\":\"Mill\",\"quantity\":\"500 g\","
                + "\"nutrition_data_per\":\"serving\",\"nutriments\":{\"energy-kcal_100g\":380}}";
        OffSendDialog dialog = open(food);
        dialog.addPhotoForTest("label.png", png(700, 700));
        dialog.addPhotoForTest("tiny.png", png(100, 100));
        assertThat(dialog.photosForTest()).as("the ones too small are left out").isEqualTo(2);
        dialog.confirmForTest();
        assertThat(dialog.canSendForTest()).isFalse();

        dialog.showsForTest(0, Photo.FRONT);
        dialog.showsForTest(1, Photo.FRONT);
        dialog.sendForTest();
        waitFor(dialog);
        // they have the product and nothing else goes: only the photo, the one picked last
        assertThat(requests).filteredOn(request -> request.path().startsWith("/cgi/")).singleElement()
                .satisfies(request -> assertThat(request.path()).isEqualTo("/cgi/product_image_upload.pl"));
    }

    @Test
    void theButtonIsThereForAFoodWithABarcodeWhileAnAccountIsSet() throws Exception {
        login();
        Food food = muesli();
        String text = "Open Food Facts";
        FoodItemView view = new FoodItemView(food, () -> { }, f -> { });
        UI.getCurrent().add(view.create());
        assertThat(_find(Button.class)).filteredOn(b -> b.isVisible() && b.getText().contains(text)).hasSize(1);
        UI.getCurrent().removeAll();
        food.setBarcodes(List.of());
        food = foodService.save(food);
        UI.getCurrent().add(new FoodItemView(food, () -> { }, f -> { }).create());
        assertThat(_find(Button.class)).filteredOn(b -> b.isVisible() && b.getText().contains(text)).isEmpty();
    }

    @Test
    void valuesPerServingAreNotMixedWithOnesPer100G() throws Exception {
        login();
        product = "{\"product_name\":\"Muesli\",\"nutrition_data_per\":\"serving\",\"nutriments\":{\"energy-kcal_100g\":380}}";
        assertThat(open(muesli()).pickedForTest()).isEmpty();
    }
}
