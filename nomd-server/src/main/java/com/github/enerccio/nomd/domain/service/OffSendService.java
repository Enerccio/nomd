package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * Sends a product to Open Food Facts: the name, brand, package size, values and photos the user picked, with the account
 * an administrator set. It goes to their <b>test server</b>, whose data is apart from the public database's.
 * <p>
 * Only what is on the package is sent: values the user entered or had read from a label, never one estimated, copied from
 * another food or imported. Nothing else of the food goes (notes, portions, the diary). A photo that
 * still says where and when it was taken (EXIF) is not taken: the caller writes it anew.
 */
public interface OffSendService {

    /** What a photo shows. */
    enum Photo {
        FRONT("front"),
        NUTRITION("nutrition"),
        INGREDIENTS("ingredients");

        private final String field;

        Photo(String field) {
            this.field = field;
        }

        /** Their name of it. */
        public String getField() {
            return field;
        }
    }

    /**
     * What they have of a product.
     *
     * @param values     per 100 g
     * @param perServing whether its values were entered per serving: ones per 100 g cannot be added to them
     * @param photos     the photos it has
     */
    record Product(String name, String brand, String quantity, Map<Nutrient, Double> values, boolean perServing,
                   Set<Photo> photos) {
    }

    /**
     * What to send; an empty text is not sent.
     *
     * @param added    whether they do not have the product yet
     * @param language the code of the package's language
     * @param values   which of {@link #values} to send
     */
    record Shipment(boolean added, String language, String name, String brand, String quantity, Set<Nutrient> values,
                    boolean withoutFiber, Map<Photo, byte[]> photos) {
    }

    /** They answered and did not take it; {@link #isLogin()}: because of the account. */
    class RefusedException extends IOException {
        private final boolean login;

        public RefusedException(boolean login, String message) {
            super(message);
            this.login = login;
        }

        public boolean isLogin() {
            return login;
        }
    }

    /** Whether an administrator set an account. */
    boolean isEnabled();

    /** The account's user name, {@code null} without one (administrators only). */
    String getUser() throws Exception;

    /**
     * Sets the account (administrators only).
     *
     * @param user     blank: none, nothing is sent
     * @param password blank: the one kept stays (for the same user name)
     */
    void setAccount(String user, String password) throws Exception;

    /**
     * The barcode the food can be sent with: a food of the user's own or a product of Open Food Facts, with the code of a
     * product; {@code null} when it can't be, or when sending is off.
     */
    String barcode(Food food);

    /**
     * The food's values per 100 g that may be sent, in the catalog's units.
     *
     * @param withoutFiber whether the carbohydrates are given without fiber, as a European label prints them
     */
    Map<Nutrient, Double> values(Food food, boolean withoutFiber) throws Exception;

    /**
     * What they have of the food's product, {@code null} when they do not have it.
     *
     * @throws IOException when they could not be asked
     */
    Product ask(Food food) throws Exception;

    /**
     * Sends it: the texts and values first, then each photo.
     *
     * @return the photos they did not take, with their reason
     * @throws IOException when the texts and values did not arrive, so nothing was sent
     */
    Map<Photo, String> send(Food food, Shipment shipment) throws Exception;

    /** The product's page there. */
    String page(Food food);
}
