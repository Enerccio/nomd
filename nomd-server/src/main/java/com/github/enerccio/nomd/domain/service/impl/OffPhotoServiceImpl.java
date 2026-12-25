package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.NomdAppSettings;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache.Size;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@NoTx
public class OffPhotoServiceImpl implements OffPhotoService {

    private static final Logger log = LoggerFactory.getLogger(OffPhotoServiceImpl.class);

    private static final String PHOTOS_URL = "https://images.openfoodfacts.org/images/products/";
    private static final String USER_AGENT = "nomd (food photos)";
    /** The page of a product, the link of a food made from it. */
    private static final Pattern PRODUCT = Pattern.compile("https?://[a-z-]+\\.openfoodfacts\\.org/(?:product|cgi/product\\.pl)/(\\d+)(?:/.*)?");
    private static final Pattern PATH = Pattern.compile("[0-9/]+/[a-z0-9_-]+\\.\\d+");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    /** The photos fetched at one time, a list's worth at most: their server is run by volunteers. */
    private static final int PARALLEL = 6;
    /** A photo that is not there is asked for again after a day, one that could not be fetched after a minute. */
    private static final long GONE_MILLIS = Duration.ofDays(1).toMillis();
    private static final long FAILED_MILLIS = Duration.ofMinutes(1).toMillis();
    private static final int REMEMBERED = 5000;

    @Autowired
    private OffPhotoCache cache;

    @Autowired
    private ReferenceStore referenceStore;

    @Autowired
    private SettingService settingService;

    @Autowired
    private AdminGuard adminGuard;

    private String photosUrl = PHOTOS_URL;
    private volatile Boolean enabled;
    private volatile HttpClient client;
    private final Semaphore fetches = new Semaphore(PARALLEL, true);
    /** The photos being fetched: a second request of one waits for the first. */
    private final Map<String, CompletableFuture<byte[]>> running = new ConcurrentHashMap<>();
    /** When a photo that could not be had is tried again. */
    private final Map<String, Long> missing = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > REMEMBERED;
        }
    });

    /** For tests: where the photos are fetched from. */
    public void setPhotosUrl(String photosUrl) {
        this.photosUrl = photosUrl;
        missing.clear();
    }

    @Override
    public boolean isEnabled() {
        Boolean known = enabled;
        if (known == null) {
            try {
                NomdAppSettings settings = settingService.find(NomdAppSettings.class, null);
                known = settings == null || !Boolean.TRUE.equals(settings.getOffPhotosOff());
                enabled = known;
            } catch (Exception e) {
                log.warn("Whether Open Food Facts' photos are on could not be read: {}", e.getMessage());
                return false;
            }
        }
        return known;
    }

    @Override
    public synchronized void setEnabled(boolean enabled) throws Exception {
        adminGuard.requireAdmin();
        NomdAppSettings settings = settingService.getOrCreateApp(NomdAppSettings.class);
        settings.setOffPhotosOff(enabled ? null : true);
        settingService.save(settings);
        this.enabled = enabled;
        if (!enabled) {
            cache.clear();
        }
    }

    @Override
    public ReferenceStore.Photos find(Food food) {
        String code = code(food);
        if (code == null || !isEnabled()) {
            return null;
        }
        try {
            ReferenceStore.Photos photos = referenceStore.photos(FoodSources.OPEN_FOOD_FACTS, code);
            // a product asked for online is in no import: its food knows its photos
            return photos == null && food.getSourcePhoto() != null
                    ? new ReferenceStore.Photos(food.getSourcePhoto(), food.getSourceLabelPhoto()) : photos;
        } catch (Exception e) {
            log.warn("The photos of a product could not be looked up: {}", e.getMessage());
            return null;
        }
    }

    /** The barcode of the product the food is, or was made from. */
    private static String code(Food food) {
        if (food == null) {
            return null;
        }
        if (FoodSources.OPEN_FOOD_FACTS.equals(food.getSource())) {
            return food.getSourceId();
        }
        Matcher product = food.getSourceUrl() == null ? null : PRODUCT.matcher(food.getSourceUrl());
        return product != null && product.matches() ? product.group(1) : null;
    }

    @Override
    public byte[] load(String path, Size size) {
        if (path == null || !PATH.matcher(path).matches() || !isEnabled()) {
            return null;
        }
        try {
            byte[] kept = cache.get(path, size);
            if (kept != null) {
                return kept;
            }
        } catch (Exception e) {
            log.warn("A kept photo of Open Food Facts could not be read: {}", e.getMessage());
        }
        String key = path + "." + size.getPixels();
        Long again = missing.get(key);
        if (again != null && System.currentTimeMillis() < again) {
            return null;
        }
        CompletableFuture<byte[]> mine = new CompletableFuture<>();
        CompletableFuture<byte[]> other = running.putIfAbsent(key, mine);
        if (other != null) {
            return other.join();
        }
        byte[] data = null;
        try {
            data = fetch(key);
            if (data != null && isEnabled()) {
                cache.put(path, size, data);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("A photo of Open Food Facts could not be fetched or kept: {}", e.toString());
            if (data == null) {
                missing.put(key, System.currentTimeMillis() + FAILED_MILLIS);
            }
        } finally {
            running.remove(key);
            mine.complete(data);
        }
        return data;
    }

    private byte[] fetch(String key) throws Exception {
        if (!fetches.tryAcquire(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
            throw new IOException("too many photos are being fetched");
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(photosUrl + key + ".jpg"))
                    .header("User-Agent", USER_AGENT).timeout(TIMEOUT).GET().build();
            HttpResponse<InputStream> response = client().send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() == 404 || response.statusCode() == 410) {
                    missing.put(key, System.currentTimeMillis() + GONE_MILLIS);
                    return null;
                }
                if (response.statusCode() != 200) {
                    throw new IOException("HTTP " + response.statusCode());
                }
                byte[] data = body.readNBytes(MAX_BYTES + 1);
                if (data.length > MAX_BYTES || data.length < 3 || (data[0] & 0xff) != 0xff || (data[1] & 0xff) != 0xd8) {
                    throw new IOException("not a JPEG photo");
                }
                return data;
            }
        } finally {
            fetches.release();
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

    @Override
    public OffPhotoCache.Usage usage(Size size) throws Exception {
        return cache.usage(size);
    }
}
