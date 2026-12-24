package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;

/**
 * The photos Open Food Facts has of its products: the package and its nutrition table. The import keeps where they are;
 * a photo is fetched the first time it is shown and kept ({@link OffPhotoCache}). They are under CC BY-SA, so what shows
 * one names Open Food Facts.
 */
public interface OffPhotoService {

    /** Whether photos are fetched and shown (administrators switch it). */
    boolean isEnabled();

    /** Switches the photos on or off (administrators only); off also forgets the ones kept. */
    void setEnabled(boolean enabled) throws Exception;

    /**
     * Where the photos of the food are: of a product of Open Food Facts, or a food of the user's made from one (its page
     * is the food's link). {@code null} without any, or when they are switched off.
     */
    ReferenceStore.Photos find(Food food);

    /**
     * A photo (JPEG), kept or fetched now, {@code null} when it can't be had (offline, removed there); it is tried again
     * later.
     *
     * @param path a path of {@link #find}
     */
    byte[] load(String path, OffPhotoCache.Size size);

    /** What is kept of a size. */
    OffPhotoCache.Usage usage(OffPhotoCache.Size size) throws Exception;
}
