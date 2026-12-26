package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.repository.StockLinkRepository;

import java.util.List;

/**
 * What the user confirmed once and is not asked again: the food a shop means by the text on its receipts. Case, accents and
 * punctuation of the shop and the text do not matter, nor one letter read otherwise in a longer text.
 */
public interface StockLinkService extends ExtendableService<StockLink, StockLinkRepository> {

    /** The food the user confirmed for the text of the shop, {@code null} when they never did or the food is gone. */
    StockLink remembered(String shop, String printed) throws Exception;

    /** Remembers the food (and the size of its package, when known) of the shop's text, over what was remembered before. */
    void learn(String shop, String printed, Food food, Double size) throws Exception;

    /** Everything remembered, by shop and text. */
    List<StockLink> links() throws Exception;

    /** Forgets a link. @throws IllegalArgumentException when it is not the user's or gone */
    void forget(String uuid) throws Exception;
}
