package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;

import java.util.List;

public interface ShoppingTripRepository extends ExtendableRepository<ShoppingTrip> {

    /** The user's trip that goes on, {@code null} for none. */
    ShoppingTrip findOpen(User user) throws Exception;

    /** The user's trips, the latest first. */
    List<ShoppingTrip> findLatest(User user, int limit) throws Exception;

}
