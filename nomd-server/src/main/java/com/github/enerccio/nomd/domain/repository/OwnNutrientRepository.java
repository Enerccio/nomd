package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;

import java.util.List;

public interface OwnNutrientRepository extends ExtendableRepository<OwnNutrient> {

    /** The user's own nutrients, not deleted, in the order made. */
    List<OwnNutrient> findAllOf(User user) throws Exception;
}
