package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiDispatcher;
import java.util.Set;
import java.util.Map;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache.Size;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.nomd.domain.service.impl.OffPhotoServiceImpl;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** Open Food Facts' photos: where the import finds them, what is fetched, kept and dropped. The server is a local one. */
class OffPhotoTest extends NomdTestBase {

    private static final String FOLDER = "009/900/000/0017/";
    private static final String URL = "https://images.openfoodfacts.org/images/products/" + FOLDER;

    @Autowired
    private OffPhotoService photos;
    @Autowired
    private OffPhotoCache cache;
    @Autowired
    private FoodDatabaseImportService importService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private ApiDispatcher dispatcher;
    @Autowired
    private ApiKeyService apiKeyService;

    @TempDir
    Path dir;

    @Autowired
    private DiaryAssistantService assistantService;
    @Autowired
    private AIService aiService;

    private String token;

    private HttpServer server;
    private final List<String> asked = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        cache.setFolder(dir.resolve("cache"));
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath().substring(1);
            asked.add(path);
            byte[] data = photo(100);
            boolean gone = path.contains("gone");
            exchange.sendResponseHeaders(gone ? 404 : 200, gone ? -1 : data.length);
            if (!gone) {
                exchange.getResponseBody().write(data);
            }
            exchange.close();
        });
        server.start();
        ((OffPhotoServiceImpl) AopTestUtils.getUltimateTargetObject(photos))
                .setPhotosUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/");
    }

    @AfterEach
    void tearDown() throws Exception {
        server.stop(0);
        for (Size size : Size.values()) {
            cache.setLimit(size, size.getLimit());
        }
        cache.clear();
    }

    private static byte[] photo(int length) {
        byte[] data = new byte[length];
        Arrays.fill(data, (byte) 7);
        data[0] = (byte) 0xff;
        data[1] = (byte) 0xd8;
        return data;
    }

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void theModelComparesThePhotosAndKeepsTheUsersWithTheirVersionOfTheProduct() throws Exception {
        loginAdmin();
        Path file = Files.writeString(dir.resolve("export.csv"), String.join("\n",
                "code\tproduct_name\tenergy-kcal_100g\timage_url\timage_nutrition_url",
                "0099000000109\tCompared muesli\t400\t" + URL + "front_en.12.400.jpg\t" + URL + "nutrition_en.14.400.jpg")
                + "\n");
        importService.importFile(FoodDatabase.OPEN_FOOD_FACTS, file, null);

        login();
        AI ai = createAI();
        ai.setMultimodal(true);
        aiService.save(ai);
        String id = FoodSources.OPEN_FOOD_FACTS + ":0099000000109";
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "");
        for (String name : List.of("front.png", "ingredients.png")) {
            message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/png", name, png()));
        }
        llm.enqueue(MockLLMResponse.toolCall("food", "{\"id\": \"" + id + "\"}"),
                MockLLMResponse.toolCall("get_photo", "{\"food\": \"" + id + "\", \"number\": 2}"),
                MockLLMResponse.toolCall("keep_photos", "{\"id\": \"" + id + "\", \"photos\": [8]}"),
                MockLLMResponse.toolCall("keep_photos", "{\"id\": \"" + id + "\", \"photos\": [1, 2]}"),
                MockLLMResponse.text("Kept."));

        DiaryAssistantService.PhotoAnswer answer = assistantService.foodsFromPhotos(ai, List.of(message),
                (n, a) -> { }, () -> false);

        assertThat(llm.getCompletionRequests().get(1).getMessages("tool").getLast())
                .contains("Open Food Facts has 2 of it: the package, the nutrition table");
        assertThat(llm.getCompletionRequests().get(2).getMessages("tool").getLast())
                .contains("Photo 2 of 2 (the nutrition table)");
        assertThat(asked).containsExactly(FOLDER + "nutrition_en.14.400.jpg");
        assertThat(llm.getCompletionRequests().get(3).getMessages("tool").getLast()).contains("Nothing was changed");
        Food version = answer.created().getFirst();
        assertThat(version.isShared()).isFalse();
        assertThat(llm.getCompletionRequests().get(4).getMessages("tool").getLast())
                .contains("Kept 2 photos").contains("own version").contains(String.valueOf(version.getId()));
        assertThat(foodService.photos(version)).extracting(photo -> photo.getOriginalName())
                .containsExactly("front.png", "ingredients.png");

        // kept again in a later turn: the food has them already
        llm.reset();
        llm.enqueue(MockLLMResponse.toolCall("keep_photos", "{\"id\": \"" + version.getId() + "\", \"photos\": [2]}"),
                MockLLMResponse.text("There."));
        assistantService.foodsFromPhotos(ai, List.of(message), (n, a) -> { }, () -> false);
        assertThat(llm.getCompletionRequests().get(1).getMessages("tool").getLast()).contains("has them already");
        assertThat(foodService.find(version.getId()).getPhotos()).hasSize(2);
    }

    @Test
    void theImportFindsThePhotosAndAFoodMadeFromTheProductHasThem() throws Exception {
        loginAdmin();
        Path file = Files.writeString(dir.resolve("export.csv"), String.join("\n",
                "code\tproduct_name\tenergy-kcal_100g\timage_url\timage_nutrition_url",
                "0099000000079\tPhoto muesli\t400\t" + URL + "front_en.12.400.jpg\t" + URL + "nutrition_en.14.400.jpg",
                "0099000000086\tPhoto lager\t43\t" + URL + "front_en.3.400.jpg\t",
                "0099000000093\tPhoto bread\t250\thttps://example.com/x.jpg\t") + "\n");
        importService.importFile(FoodDatabase.OPEN_FOOD_FACTS, file, null);

        login();
        Food muesli = foodService.findReference(FoodSources.OPEN_FOOD_FACTS, "0099000000079");
        assertThat(photos.find(muesli)).isEqualTo(new ReferenceStore.Photos(FOLDER + "front_en.12", FOLDER + "nutrition_en.14"));
        assertThat(photos.find(foodService.findReference(FoodSources.OPEN_FOOD_FACTS, "0099000000086")))
                .isEqualTo(new ReferenceStore.Photos(FOLDER + "front_en.3", null));
        assertThat(photos.find(foodService.findReference(FoodSources.OPEN_FOOD_FACTS, "0099000000093"))).isNull();

        Food copy = foodEditService.duplicate(muesli, uniqueName("muesli"));
        assertThat(copy.getSource()).isEqualTo(FoodSources.CUSTOM);
        assertThat(photos.find(copy)).isEqualTo(photos.find(muesli));

        loginAdmin();
        photos.setEnabled(false);
        try {
            assertThat(photos.find(muesli)).isNull();
            assertThat(photos.load(FOLDER + "front_en.12", Size.FULL)).isNull();
        } finally {
            photos.setEnabled(true);
        }
        assertThat(photos.find(muesli)).isNotNull();
    }

    @Test
    void theApiGivesThePhotosAndSaysWhoseTheyAre() throws Exception {
        loginAdmin();
        Path file = Files.writeString(dir.resolve("export.csv"), String.join("\n",
                "code\tproduct_name\tenergy-kcal_100g\timage_url\timage_nutrition_url",
                "0099000000055\tTest crackers\t400\t" + URL + "front_en.21.400.jpg\t" + URL + "nutrition_en.22.400.jpg",
                "0099000000062\tTest rusks\t390\t\t") + "\n");
        importService.importFile(FoodDatabase.OPEN_FOOD_FACTS, file, null);

        JsonObject crackers = JsonParser.parseString(get("/foods/off:0099000000055", Map.of()).bodyText()).getAsJsonObject();
        assertThat(crackers.get("hasPhoto").getAsBoolean()).isTrue();
        assertThat(crackers.get("photoSource").getAsString()).isEqualTo("off");
        assertThat(crackers.get("hasLabelPhoto").getAsBoolean()).isTrue();
        ApiResponse small = get("/foods/off:0099000000055/photo", Map.of("size", "small"));
        assertThat(small.status()).isEqualTo(200);
        assertThat(small.contentType()).isEqualTo("image/jpeg");
        assertThat(get("/foods/off:0099000000055/photo", Map.of()).body()).isEqualTo(photo(100));
        assertThat(get("/foods/off:0099000000055/label-photo", Map.of()).body()).isEqualTo(photo(100));
        assertThat(asked).containsExactly(FOLDER + "front_en.21.200.jpg", FOLDER + "front_en.21.400.jpg",
                FOLDER + "nutrition_en.22.400.jpg");

        JsonObject rusks = JsonParser.parseString(get("/foods/off:0099000000062", Map.of()).bodyText()).getAsJsonObject();
        assertThat(rusks.get("hasPhoto").getAsBoolean()).isFalse();
        assertThat(rusks.has("photoSource")).isFalse();
        assertThat(get("/foods/off:0099000000062/photo", Map.of()).status()).isEqualTo(404);
        assertThat(get("/foods/off:0099000000062/label-photo", Map.of()).status()).isEqualTo(404);
    }

    private ApiResponse get(String path, Map<String, String> query) throws Exception {
        if (token == null) {
            token = apiKeyService.create(uniqueName("key"), Set.of(ApiScope.WRITE), null).token();
        }
        return dispatcher.handle(new ApiRequest("GET", ApiDispatcher.PREFIX + path, query, "Bearer " + token, null));
    }

    @Test
    void aPhotoIsFetchedOnceForEachSize() {
        String path = FOLDER + "front_en.12";
        assertThat(photos.load(path, Size.THUMBNAIL)).isEqualTo(photo(100));
        assertThat(photos.load(path, Size.THUMBNAIL)).isEqualTo(photo(100));
        assertThat(photos.load(path, Size.FULL)).isEqualTo(photo(100));
        assertThat(asked).containsExactly(path + ".200.jpg", path + ".400.jpg");
    }

    @Test
    void aPhotoThatIsGoneIsNotAskedForAgainAndOtherAddressesNever() {
        String path = FOLDER + "gone_en.12";
        assertThat(photos.load(path, Size.FULL)).isNull();
        assertThat(photos.load(path, Size.FULL)).isNull();
        assertThat(photos.load("../../secret", Size.FULL)).isNull();
        assertThat(asked).containsExactly(path + ".400.jpg");
    }

    @Test
    void thePhotosUsedTheLongestAgoGoWhenTheLimitIsReached() throws Exception {
        cache.setLimit(Size.THUMBNAIL, 300);
        cache.put("1/a.1", Size.THUMBNAIL, photo(100));
        cache.put("1/b.1", Size.THUMBNAIL, photo(100));
        cache.put("1/c.1", Size.THUMBNAIL, photo(100));
        cache.put("1/a.1", Size.FULL, photo(1000));
        // shown again: b is now the one used the longest ago
        assertThat(cache.get("1/a.1", Size.THUMBNAIL)).isNotNull();
        cache.put("1/d.1", Size.THUMBNAIL, photo(100));

        assertThat(cache.get("1/b.1", Size.THUMBNAIL)).isNull();
        assertThat(cache.get("1/a.1", Size.THUMBNAIL)).isNotNull();
        assertThat(cache.get("1/c.1", Size.THUMBNAIL)).isNotNull();
        assertThat(cache.get("1/d.1", Size.THUMBNAIL)).isNotNull();
        assertThat(cache.usage(Size.THUMBNAIL)).isEqualTo(new OffPhotoCache.Usage(3, 300));
        // the other size has its own limit
        assertThat(cache.usage(Size.FULL)).isEqualTo(new OffPhotoCache.Usage(1, 1000));

        // a file opened again knows what it holds
        cache.setFolder(dir.resolve("cache"));
        cache.put("1/e.1", Size.THUMBNAIL, photo(200));
        assertThat(cache.usage(Size.THUMBNAIL)).isEqualTo(new OffPhotoCache.Usage(2, 300));
        assertThat(cache.get("1/d.1", Size.THUMBNAIL)).isNotNull();
    }

    @Test
    void aBrokenFileStartsOver() throws Exception {
        Files.createDirectories(dir.resolve("cache"));
        cache.clear();
        Files.writeString(dir.resolve("cache/off-photos.sqlite"), "not a database, but long enough to be read as one".repeat(50));
        cache.put("1/a.1", Size.FULL, photo(10));
        assertThat(cache.get("1/a.1", Size.FULL)).isEqualTo(photo(10));
    }
}
