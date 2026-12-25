package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.model.impl.Food;

import java.io.IOException;

/**
 * Asks Open Food Facts for a product whose barcode neither the user's foods nor the imported databases have: one newer
 * than the import, or a server without it. Only the barcode is sent. The product found is stored as a shared food, as an
 * imported one that is used; a barcode they do not have is not asked for again for a day.
 */
public interface OffProductService {

    /** Whether Open Food Facts is asked (administrators switch it). */
    boolean isEnabled();

    /** Switches the asking on or off (administrators only). */
    void setEnabled(boolean enabled) throws Exception;

    /**
     * The product of the barcode, stored; {@code null} when they do not have it (or not its name and energy), when the
     * asking is off and when the code is none of a product.
     *
     * @throws IOException when they could not be asked now
     */
    Food find(String barcode) throws Exception;
}
