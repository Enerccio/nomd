package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.repository.NutrientTargetRepository;
import java.util.Map;

public interface NutrientTargetService extends ExtendableService<NutrientTarget, NutrientTargetRepository> {

    /** The user's target of the nutrient, {@code null} when there is none. */
    NutrientTarget findTarget(Nutrient nutrient) throws Exception;

    /** The user's targets, by nutrient in catalog order. */
    Map<Nutrient, NutrientTarget> findTargets() throws Exception;

    /** Sets the user's target of the nutrient; all three {@code null} removes it. */
    NutrientTarget setTarget(Nutrient nutrient, Double minimum, Double maximum, Double upperLimit) throws Exception;

}
