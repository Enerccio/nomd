package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.llm.commons.utils.BuildInfo;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.importer.off.OpenFoodFactsValues;
import com.github.enerccio.nomd.domain.label.Carbs;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.NomdAppSettings;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OffSendService;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@NoTx
public class OffSendServiceImpl implements OffSendService {

    private static final Logger log = LoggerFactory.getLogger(OffSendServiceImpl.class);

    /** Their test server; its accounts and products are its own. */
    private static final String SERVER = "https://world.openfoodfacts.net";
    /** The test server's gate, the same for everybody (their documentation gives it); no account of anybody's. */
    private static final String GATE = "Basic " + Base64.getEncoder()
            .encodeToString("off:off".getBytes(StandardCharsets.US_ASCII));
    private static final String APP = "nomd";
    private static final String USER_AGENT = "nomd (product upload)";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final Duration PHOTO_TIMEOUT = Duration.ofSeconds(60);
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    /** A value's source that is the package; one without a source was entered by the user. */
    private static final String LABEL_VALUE_SOURCE = "label";
    /** Foods whose numbers are not a package's, whoever entered them. */
    private static final Set<Provenance> NOT_THE_PACKAGE = EnumSet.of(Provenance.ESTIMATE, Provenance.WEBSITE,
            Provenance.IMPORT);

    @Autowired
    private FoodService foodService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private AdminGuard adminGuard;

    @Autowired
    private Configuration configuration;

    @Autowired
    private User currentUser;

    private String server = SERVER;
    private volatile HttpClient client;

    /** For tests: where the products are sent. */
    public void setServer(String server) {
        this.server = server == null ? SERVER : server;
    }

    private NomdAppSettings app() throws Exception {
        return settingService.find(NomdAppSettings.class, null);
    }

    @Override
    public boolean isEnabled() {
        try {
            NomdAppSettings app = app();
            return app != null && StringUtils.isNoneBlank(app.getOffSendUser(), app.getOffSendPassword());
        } catch (Exception e) {
            log.warn("Whether products are sent to Open Food Facts could not be read: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public String getUser() throws Exception {
        adminGuard.requireAdmin();
        NomdAppSettings app = app();
        return app == null ? null : app.getOffSendUser();
    }

    @Override
    public void setAccount(String user, String password) throws Exception {
        adminGuard.requireAdmin();
        NomdAppSettings app = settingService.getOrCreateApp(NomdAppSettings.class);
        String name = StringUtils.trimToNull(user);
        if (StringUtils.isNotBlank(password)) {
            app.setOffSendPassword(configuration.encrypt(password));
        } else if (name == null || !name.equals(app.getOffSendUser())) {
            // a password belongs to its user name
            app.setOffSendPassword(null);
        }
        app.setOffSendUser(name);
        if (name == null) {
            app.setOffSendPassword(null);
        }
        settingService.save(app);
    }

    @Override
    public String barcode(Food food) {
        if (food == null || food.getKind() != FoodKind.FOOD || food.isDeleted()
                || !food.isTransient() && food.getId() == null || !own(food) && !theirs(food) || !isEnabled()) {
            return null;
        }
        for (String code : food.getBarcodes()) {
            // a code starting with 2 is a shop's own: another shop has another product under it
            if (!code.startsWith("2") && DiaryAssistantServiceImpl.validGtin(code)) {
                return code;
            }
        }
        return null;
    }

    private boolean own(Food food) {
        return !food.isShared() && food.getOwner() != null && food.getOwner().getId().equals(currentUser.getId());
    }

    private static boolean theirs(Food food) {
        return (food.isShared() || food.isTransient()) && FoodSources.OPEN_FOOD_FACTS.equals(food.getSource());
    }

    private String required(Food food) {
        String code = barcode(food);
        if (code == null) {
            throw new IllegalArgumentException("Not a product that can be sent");
        }
        return code;
    }

    @Override
    public Map<Nutrient, Double> values(Food food, boolean withoutFiber) throws Exception {
        Map<Nutrient, Double> sendable = new EnumMap<>(Nutrient.class);
        if (!own(food) || !FoodSources.CUSTOM.equals(food.getSource())
                || food.getProvenance() != null && NOT_THE_PACKAGE.contains(food.getProvenance())) {
            return sendable;
        }
        Map<Nutrient, Double> all = foodService.getNutrients(food);
        Map<Nutrient, String> sources = foodService.getValueSources(food);
        all.forEach((nutrient, amount) -> {
            String source = sources.get(nutrient);
            if (source == null || LABEL_VALUE_SOURCE.equals(source)) {
                sendable.put(nutrient, amount);
            }
        });
        if (sendable.containsKey(Nutrient.CARBS)) {
            boolean fiberIsTheirs = all.containsKey(Nutrient.FIBER) && !sendable.containsKey(Nutrient.FIBER);
            if (withoutFiber) {
                // the total holds the fiber, also an estimated one: without it they are the label's again
                sendable.put(Nutrient.CARBS, Carbs.available(all));
            } else if (food.isCarbsWithoutFiber() || fiberIsTheirs) {
                // the total is not known from the package
                sendable.remove(Nutrient.CARBS);
            }
        }
        sendable.entrySet().removeIf(value -> !OpenFoodFactsValues.sendable(value.getKey(), value.getValue()));
        return sendable;
    }

    @Override
    public Product ask(Food food) throws Exception {
        String code = required(food);
        HttpResponse<InputStream> response = exchange(request("/api/v2/product/" + code + "?fields=code,product_name,"
                + "brands,quantity,nutrition_data_per,nutriments,image_front_url,image_nutrition_url,image_ingredients_url")
                .timeout(TIMEOUT).GET().build());
        String answer = body(response);
        if (response.statusCode() == 404) {
            return null;
        }
        if (response.statusCode() != 200) {
            throw new IOException("Open Food Facts answered HTTP " + response.statusCode());
        }
        if (!(json(answer).get("product") instanceof JsonObject product)) {
            return null;
        }
        Map<Nutrient, Double> values = product.get("nutriments") instanceof JsonObject nutriments
                ? OpenFoodFactsValues.read(nutriments) : Map.of();
        Set<Photo> photos = EnumSet.noneOf(Photo.class);
        for (Photo photo : Photo.values()) {
            if (text(product, "image_" + photo.getField() + "_url") != null) {
                photos.add(photo);
            }
        }
        return new Product(text(product, "product_name"), text(product, "brands"), text(product, "quantity"), values,
                !values.isEmpty() && "serving".equals(text(product, "nutrition_data_per")), photos);
    }

    @Override
    public Map<Photo, String> send(Food food, Shipment shipment) throws Exception {
        String code = required(food);
        if (!shipment.language().matches("[a-z]{2}")) {
            throw new IllegalArgumentException("Not a language: " + shipment.language());
        }
        Map<String, String> login = login(code);
        Map<String, String> fields = new LinkedHashMap<>();
        put(fields, "product_name", shipment.name());
        put(fields, "brands", shipment.brand());
        put(fields, "quantity", shipment.quantity());
        if (!shipment.values().isEmpty()) {
            Map<Nutrient, Double> values = values(food, shipment.withoutFiber());
            if (!values.keySet().containsAll(shipment.values())) {
                throw new IllegalArgumentException("Values that are not the package's");
            }
            values.keySet().retainAll(shipment.values());
            fields.put("nutrition_data_per", "100g");
            fields.putAll(OpenFoodFactsValues.fields(values));
        }
        // a product is there only once its texts are: photos alone go to one they have
        if (!fields.isEmpty() || shipment.added()) {
            Map<String, String> form = new LinkedHashMap<>(login);
            // the language the texts are in; a new product's main one
            form.put("lc", shipment.language());
            if (shipment.added()) {
                form.put("lang", shipment.language());
            }
            form.putAll(fields);
            HttpResponse<InputStream> response = exchange(request("/cgi/product_jqm2.pl").timeout(TIMEOUT)
                    .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(form.entrySet().stream()
                            .map(field -> encode(field.getKey()) + "=" + encode(field.getValue()))
                            .collect(Collectors.joining("&")))).build());
            JsonObject answer = accepted(response);
            if (!"1".equals(text(answer, "status"))) {
                throw new RefusedException(false, reason(answer));
            }
        }
        Map<Photo, String> refused = new EnumMap<>(Photo.class);
        boolean arrived = !fields.isEmpty() || shipment.added();
        for (Map.Entry<Photo, byte[]> photo : shipment.photos().entrySet()) {
            try {
                sendPhoto(login, photo.getKey(), shipment.language(), photo.getValue());
                arrived = true;
            } catch (IOException e) {
                if (!arrived && e instanceof RefusedException denied && denied.isLogin()) {
                    throw e;
                }
                log.warn("Open Food Facts did not take a photo: {}", e.getMessage());
                refused.put(photo.getKey(), e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
        }
        return refused;
    }

    private void sendPhoto(Map<String, String> login, Photo photo, String language, byte[] data) throws Exception {
        if (new String(data, 0, Math.min(data.length, 1 << 16), StandardCharsets.ISO_8859_1).contains("Exif\0\0")) {
            throw new IllegalArgumentException("A photo as the phone took it, with its place and time");
        }
        String field = photo.getField() + "_" + language;
        String boundary = "nomd-" + UUID.randomUUID();
        ByteArrayOutputStream form = new ByteArrayOutputStream();
        Map<String, String> fields = new LinkedHashMap<>(login);
        fields.put("imagefield", field);
        for (Map.Entry<String, String> part : fields.entrySet()) {
            form.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + part.getKey()
                    + "\"\r\n\r\n" + part.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        form.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"imgupload_" + field
                + "\"; filename=\"" + field + ".jpg\"\r\nContent-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        form.writeBytes(data);
        form.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        JsonObject answer = accepted(exchange(request("/cgi/product_image_upload.pl").timeout(PHOTO_TIMEOUT)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(form.toByteArray())).build()));
        if (!"status ok".equals(text(answer, "status"))) {
            throw new RefusedException(false, reason(answer));
        }
    }

    /** What every write starts with: the product, the account and who sends it (a random id, no name). */
    private Map<String, String> login(String code) throws Exception {
        NomdAppSettings app = app();
        String password = app == null ? null : configuration.decrypt(app.getOffSendPassword());
        if (password == null) {
            throw new RefusedException(true, "The account's password cannot be read");
        }
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        if (setting.getOffContributor() == null) {
            setting.setOffContributor(UUID.randomUUID().toString());
            settingService.save(setting);
        }
        Map<String, String> login = new LinkedHashMap<>();
        login.put("code", code);
        login.put("user_id", app.getOffSendUser());
        login.put("password", password);
        login.put("app_name", APP);
        login.put("app_version", BuildInfo.current().getVersion());
        login.put("app_uuid", setting.getOffContributor());
        return login;
    }

    @Override
    public String page(Food food) {
        return server + "/product/" + required(food);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(server + path)).header("User-Agent", USER_AGENT)
                .header("Accept", "application/json").header("Authorization", GATE);
    }

    private HttpResponse<InputStream> exchange(HttpRequest request) throws IOException {
        HttpClient c = client;
        if (c == null) {
            // no redirects: the account goes to this server only
            c = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(TIMEOUT).build();
            client = c;
        }
        try {
            return c.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }

    /** The answer to a write. */
    private static JsonObject accepted(HttpResponse<InputStream> response) throws IOException {
        String answer = body(response);
        if (response.statusCode() == 401 || response.statusCode() == 403) {
            throw new RefusedException(true, "HTTP " + response.statusCode());
        }
        if (response.statusCode() != 200) {
            throw new IOException("Open Food Facts answered HTTP " + response.statusCode());
        }
        return json(answer);
    }

    private static String body(HttpResponse<InputStream> response) throws IOException {
        try (InputStream body = response.body()) {
            byte[] data = body.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) {
                throw new IOException("Open Food Facts' answer is too long");
            }
            return new String(data, StandardCharsets.UTF_8);
        }
    }

    private static JsonObject json(String answer) throws IOException {
        try {
            return JsonParser.parseString(answer).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException("Open Food Facts' answer is no JSON", e);
        }
    }

    private static String reason(JsonObject answer) {
        for (String field : new String[]{"error", "status_verbose", "status"}) {
            String text = text(answer, field);
            if (text != null) {
                return StringUtils.abbreviate(text, 200);
            }
        }
        return "?";
    }

    private static String text(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value == null || !value.isJsonPrimitive() ? null : StringUtils.trimToNull(value.getAsString());
    }

    private static void put(Map<String, String> fields, String name, String value) {
        if (StringUtils.isNotBlank(value)) {
            fields.put(name, value.strip());
        }
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
