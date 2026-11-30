package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.repository.NutrientTargetRepository;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import java.util.EnumMap;
import java.util.Map;

public class NutrientTargetServiceImpl extends ExtendableServiceImpl<NutrientTarget, NutrientTargetRepository> implements NutrientTargetService {

    @Override
    @CommonTxReadOnly
    public NutrientTarget findTarget(Nutrient nutrient) throws Exception {
        return getRepository().findByNutrient(currentUser, nutrient);
    }

    @Override
    @CommonTxReadOnly
    public Map<Nutrient, NutrientTarget> findTargets() throws Exception {
        Map<Nutrient, NutrientTarget> targets = new EnumMap<>(Nutrient.class);
        for (NutrientTarget target : findAllForUser()) {
            if (target.getNutrient() != null && !target.isDeleted()) {
                targets.put(target.getNutrient(), target);
            }
        }
        return targets;
    }

    @Override
    @CommonTx
    public NutrientTarget setTarget(Nutrient nutrient, Double minimum, Double maximum, Double upperLimit) throws Exception {
        NutrientTarget target = getRepository().findByNutrient(currentUser, nutrient);
        if (minimum == null && maximum == null && upperLimit == null) {
            if (target != null) {
                delete(target, true);
            }
            return null;
        }
        if (target == null) {
            target = new NutrientTarget();
            target.setNutrient(nutrient);
        }
        target.setMinimum(minimum);
        target.setMaximum(maximum);
        target.setUpperLimit(upperLimit);
        return save(target);
    }
}
