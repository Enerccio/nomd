package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;

public interface NutrientTargetRepository extends ExtendableRepository<NutrientTarget> {

    /** The user's target of the nutrient, {@code null} when there is none. */
    NutrientTarget findByNutrient(User user, Nutrient nutrient) throws Exception;

}
