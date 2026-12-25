package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.importer.off.OpenFoodFactsProduct;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.NomdAppSettings;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OffProductService;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

@NoTx
public class OffProductServiceImpl implements OffProductService {

    private static final Logger log = LoggerFactory.getLogger(OffProductServiceImpl.class);

    private static final String PRODUCTS_URL = "https://world.openfoodfacts.org/api/v2/product/";
    private static final String USER_AGENT = "nomd (barcode lookup)";
    private static final Duration TIMEOUT = Duration.ofSeconds(8);
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    /** Requests at one time: their server is run by volunteers. */
    private static final int PARALLEL = 2;
    private static final long UNKNOWN_MILLIS = Duration.ofDays(1).toMillis();
    private static final int REMEMBERED = 5000;

    @Autowired
    private FoodService foodService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private AdminGuard adminGuard;

    private String productsUrl = PRODUCTS_URL;
    private volatile Boolean enabled;
    private volatile HttpClient client;
    private final Semaphore requests = new Semaphore(PARALLEL, true);
    /** The barcodes being asked for: a second request of one waits for the first. */
    private final Map<String, CompletableFuture<ImportedFood>> running = new ConcurrentHashMap<>();
    /** Until when a barcode they do not have is not asked for again. */
    private final Map<String, Long> unknown = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > REMEMBERED;
        }
    });

    /** For tests: where the products are asked for. */
    public void setProductsUrl(String productsUrl) {
        this.productsUrl = productsUrl;
        unknown.clear();
    }

    @Override
    public boolean isEnabled() {
        Boolean known = enabled;
        if (known == null) {
            try {
                NomdAppSettings settings = settingService.find(NomdAppSettings.class, null);
                known = settings == null || !Boolean.TRUE.equals(settings.getOffLookupOff());
                enabled = known;
            } catch (Exception e) {
                log.warn("Whether Open Food Facts is asked could not be read: {}", e.getMessage());
                return false;
            }
        }
        return known;
    }

    @Override
    public synchronized void setEnabled(boolean enabled) throws Exception {
        adminGuard.requireAdmin();
        NomdAppSettings settings = settingService.getOrCreateApp(NomdAppSettings.class);
        settings.setOffLookupOff(enabled ? null : true);
        settingService.save(settings);
        this.enabled = enabled;
    }

    @Override
    public Food find(String barcode) throws Exception {
        String code = Food.normalizeBarcode(barcode);
        if (code == null || !DiaryAssistantServiceImpl.validGtin(code) || !isEnabled()) {
            return null;
        }
        Long again = unknown.get(code);
        if (again != null && System.currentTimeMillis() < again) {
            return null;
        }
        CompletableFuture<ImportedFood> mine = new CompletableFuture<>();
        CompletableFuture<ImportedFood> other = running.putIfAbsent(code, mine);
        ImportedFood product;
        if (other != null) {
            try {
                product = other.join();
            } catch (CompletionException e) {
                throw new IOException("Open Food Facts did not answer", e.getCause());
            }
        } else {
            try {
                product = ask(code);
                mine.complete(product);
            } catch (Exception e) {
                mine.completeExceptionally(e);
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw e instanceof IOException ? e : new IOException("Open Food Facts did not answer", e);
            } finally {
                running.remove(code);
            }
        }
        if (product == null) {
            unknown.put(code, System.currentTimeMillis() + UNKNOWN_MILLIS);
            return null;
        }
        return foodService.storeFound(product);
    }

    private ImportedFood ask(String code) throws Exception {
        if (!requests.tryAcquire(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
            throw new IOException("too many products are being asked for");
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(productsUrl + code + "?fields="
                            + OpenFoodFactsProduct.FIELDS))
                    .header("User-Agent", USER_AGENT).header("Accept", "application/json").timeout(TIMEOUT).GET().build();
            HttpResponse<InputStream> response = client().send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() == 404) {
                    return null;
                }
                if (response.statusCode() != 200) {
                    throw new IOException("Open Food Facts answered HTTP " + response.statusCode());
                }
                byte[] data = body.readNBytes(MAX_BYTES + 1);
                if (data.length > MAX_BYTES) {
                    throw new IOException("Open Food Facts' answer is too long");
                }
                return product(code, new String(data, StandardCharsets.UTF_8));
            }
        } finally {
            requests.release();
        }
    }

    private static ImportedFood product(String code, String answer) throws IOException {
        try {
            JsonObject json = JsonParser.parseString(answer).getAsJsonObject();
            if (!(json.get("product") instanceof JsonObject product)) {
                return null;
            }
            product.addProperty("code", product.has("code") && product.get("code").isJsonPrimitive()
                    ? product.get("code").getAsString() : code);
            ImportedFood food = OpenFoodFactsProduct.read(product);
            if (food == null || food.barcodes().contains(code)) {
                return food;
            }
            // they write a UPC with a leading zero: it is found by the code scanned too
            List<String> codes = new java.util.ArrayList<>(food.barcodes());
            codes.add(code);
            return new ImportedFood(food.source(), food.sourceId(), food.name(), food.aliases(), food.category(),
                    food.sourceUrl(), food.portions(), food.values(), food.brand(), codes, food.names(), food.photo(),
                    food.labelPhoto());
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException("Open Food Facts' answer is no JSON", e);
        }
    }

    private HttpClient client() {
        HttpClient c = client;
        if (c == null) {
            c = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(TIMEOUT).build();
            client = c;
        }
        return c;
    }
}
