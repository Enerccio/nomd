package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Food;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Whether a food bought is kept cold, by the words of its category and name: only to put away first what must not stand
 * in the bag, and to remind of it. The user's shelves decide once the food was put on one.
 */
public final class ColdFoods {

    private static final Pattern FROZEN = Pattern.compile("\\b(frozen|ice creams?|sorbets?|mražen\\w*|zmrzlin\\w*|tiefk[üu]hl\\w*"
            + "|gefror\\w*|eiscreme|surgel\\w*|congelad\\w*|helados?|gelat[oi]|glaces?)\\b", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SHELF = Pattern.compile("\\b(canned|tinned|dried|powder\\w*|uht|long[- ]life|instant|chocolates?"
            + "|biscuits?|cookies|crackers|cereals?|konzerv\\w*|sušen\\w*|trvanliv\\w*)\\b", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern CHILLED = Pattern.compile("\\b(milks?|yogh?urts?|kefirs?|cheeses?|butters?|creams?|quarks?|skyrs?"
            + "|meats?|poultry|chicken|beef|pork|turkey|minced?|sausages?|hams?|bacon|fish(es)?|salmon|seafood|tofu|fresh pasta"
            + "|mléko|jogurty?|kefír\\w*|sýry?|másl[oa]|smetan\\w*|tvaroh\\w*|maso|kuřecí|hovězí|vepřové|šunk\\w*|párky|klobás\\w*|ryby?|losos"
            + "|milch|joghurts?|käse|butter|sahne|fleisch|wurst|schinken|fisch|lait|yaourts?|fromages?|beurre|viandes?|poissons?"
            + "|jambon|leche|yogures?|quesos?|mantequilla|carnes?|pescados?|jamón|latte|formaggi\\w*|burro|carne|pesce|prosciutto"
            + "|mlieko|syry|maslo|mäso|šunka)\\b", Pattern.UNICODE_CHARACTER_CLASS);

    private ColdFoods() {
    }

    /** {@code FRIDGE} or {@code FREEZER}; {@code null} when it is not known to need either. */
    public static StoragePlace of(Food food) {
        if (food == null || food.isPerUnit()) {
            return null;
        }
        String text = ((food.getCategory() == null ? "" : food.getCategory() + " ") + food.getName()).toLowerCase(Locale.ROOT);
        if (FROZEN.matcher(text).find()) {
            return StoragePlace.FREEZER;
        }
        return CHILLED.matcher(text).find() && !SHELF.matcher(text).find() ? StoragePlace.FRIDGE : null;
    }
}
