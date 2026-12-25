package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;

import java.util.List;

public interface StockPlaceRepository extends ExtendableRepository<StockPlace> {

    /** The user's places, the waiting one first, then in the user's order. */
    List<StockPlace> findPlaces(User user) throws Exception;

}
