package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.repository.StockLinkRepository;

import java.util.List;
import java.util.Map;

/**
 * What the user confirmed once and is not asked again: the food a shop means by the text on its receipts, and the food at
 * home that stands for a food of a recipe. Case, accents and punctuation of the shop and the text do not matter, nor one
 * letter read otherwise in a longer text.
 */
public interface StockLinkService extends ExtendableService<StockLink, StockLinkRepository> {

    /** The food the user confirmed for the text of the shop, {@code null} when they never did or the food is gone. */
    StockLink remembered(String shop, String printed) throws Exception;

    /** Remembers the food (and the size of its package, when known) of the shop's text, over what was remembered before. */
    void learn(String shop, String printed, Food food, Double size) throws Exception;

    /**
     * The foods at home that stand for another one, as the user said: the uuid of the food a recipe names (of the database's
     * food when it is the user's version of one) to the foods, the latest said first.
     */
    Map<String, List<Food>> standIns() throws Exception;

    /** Remembers that the food at home stands for the food recipes name. */
    StockLink standFor(Food named, Food atHome) throws Exception;

    /** The texts of receipts remembered, by shop and text. */
    List<StockLink> links() throws Exception;

    /**
     * The foods at home that stand for another one, by its name: its uuid is the link's text, its name the printed one.
     */
    List<StockLink> standInLinks() throws Exception;

    /** Forgets a link. @throws IllegalArgumentException when it is not the user's or gone */
    void forget(String uuid) throws Exception;
}
