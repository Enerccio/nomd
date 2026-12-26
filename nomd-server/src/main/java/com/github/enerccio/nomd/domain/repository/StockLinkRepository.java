package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.StockLinkKind;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockLink;

import java.util.List;

public interface StockLinkRepository extends ExtendableRepository<StockLink> {

    /** The user's links of the kind in the shop (as compared), the latest changed first. */
    List<StockLink> findByShop(User user, StockLinkKind kind, String shop) throws Exception;

    /** The user's links of the kind, by shop and text. */
    List<StockLink> findByKind(User user, StockLinkKind kind) throws Exception;

    /** The user's links to the food. */
    List<StockLink> findByFood(User user, Food food) throws Exception;
}
