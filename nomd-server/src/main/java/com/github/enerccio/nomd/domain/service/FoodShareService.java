package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.repository.FoodShareRepository;
import com.github.enerccio.nomd.domain.transfer.SharedFoods;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Foods, recipes and meals the users of the server offer each other. The user offers a snapshot; the other user accepts
 * it, which makes a copy of their own, or declines it. Of a recipe's (a meal's) foods, those the recipient has already
 * are used, the others are copied with it: a database's food is everybody's; an own one is the same when it was copied
 * from the same food before, has the same id of the same source or a barcode in common, or the same name, brand and main
 * values. Nothing follows the original afterwards; its owner may offer it again, which the recipient may accept onto
 * their copy, found by {@link Food#getSharedFrom()}.
 */
public interface FoodShareService extends ExtendableService<FoodShare, FoodShareRepository> {

    /** The most offers {@link #sent} gives. */
    int MAX_LIST = 200;

    /** Nobody can be offered anything under that login: there is no such user, or it is the user themselves. */
    class NoSuchUserException extends IllegalArgumentException {
        public NoSuchUserException(String login) {
            super("There is no other user with the login \"" + login + "\"");
        }
    }

    /** What others see of a user. */
    record Person(String login, String name) {
        public static Person of(User user) {
            return new Person(user.getLogin(), user.getFullName() == null || user.getFullName().isBlank()
                    ? user.getLogin() : user.getFullName().strip());
        }
    }

    /**
     * A food of the recipe or the meal offered.
     *
     * @param line the amount
     * @param item the food offered
     * @param mine the recipient's food (or a database's) that is the same and will be used, {@code null} when it will
     *             be copied
     */
    record Part(SharedFoods.Line line, SharedFoods.Item item, Food mine) {
    }

    /**
     * What accepting an offer would do.
     *
     * @param item    the food offered, {@code null} for a meal
     * @param parts   a recipe's ingredients or a meal's foods
     * @param values  the values per 100 g (per unit) of a food, of all of a meal
     * @param target  the recipient's copy an update would change, {@code null} when they have none
     * @param same    another food of the recipient's that looks the same as the one offered, {@code null} for none
     * @param created how many foods will be copied besides the one offered
     */
    record Look(SharedFoods.Item item, List<Part> parts, Map<Nutrient, Double> values, Food target, Food same,
                int created) {
    }

    /**
     * @param food    the user's food made or changed, {@code null} for a meal
     * @param entries a meal's diary entries, else empty
     * @param created how many foods were copied besides the one offered
     */
    record Accepted(Food food, List<DiaryEntry> entries, int created) {
    }

    /** The users the user shared with before, by name. Other users of the server are not listed: their login is typed. */
    List<Person> people() throws Exception;

    /**
     * Offers the user's own food (a recipe with its foods) to the user of the login. A food offered to them before is
     * offered again as it is now: an offer still waiting is replaced, an accepted one becomes an update.
     *
     * @param message what to write to them, {@code null} for nothing
     * @throws NoSuchUserException when there is no other user with the login
     */
    FoodShare offer(Food food, String login, String message) throws Exception;

    /**
     * Offers the food of diary entries as a meal.
     *
     * @param name what the meal is called; {@code null} or blank for the name of its group of foods, else of its meal
     */
    FoodShare offerMeal(List<DiaryEntry> entries, String name, String login, String message) throws Exception;

    /** The offers to the user waiting for their answer, the newest first. */
    List<FoodShare> received() throws Exception;

    /** How many offers wait for the user's answer. */
    long countReceived() throws Exception;

    /** What the user offered, the newest first. */
    List<FoodShare> sent() throws Exception;

    /** The user's offers of their food, one per user it was offered to. */
    List<FoodShare> sentOf(Food food) throws Exception;

    /** Whether the user's food changed since it was offered; false for a meal or a food that is gone. */
    boolean isChanged(FoodShare share) throws Exception;

    /** The offer to the user waiting for their answer, {@code null} when there is no such one. */
    FoodShare findReceived(String uuid) throws Exception;

    /** What accepting the offer would do, without doing it. */
    Look look(FoodShare share) throws Exception;

    /**
     * Accepts a food or a recipe offered to the user.
     *
     * @param update onto the user's copy from before ({@link Look#target}), whose changes it replaces; a new food when
     *               false or when they have none
     */
    Accepted accept(FoodShare share, boolean update) throws Exception;

    /**
     * Accepts a meal offered to the user into their diary.
     *
     * @param mealGroup the key of a group of theirs, {@code null} for Other
     * @param planned   as food they mean to eat (always on a day ahead)
     */
    Accepted acceptMeal(FoodShare share, LocalDate day, String mealGroup, boolean planned) throws Exception;

    /** Declines an offer to the user. */
    void decline(FoodShare share) throws Exception;

    /** Takes back an offer of the user's, or takes an answered one off their list; copies made of it stay. */
    void withdraw(FoodShare share) throws Exception;
}
