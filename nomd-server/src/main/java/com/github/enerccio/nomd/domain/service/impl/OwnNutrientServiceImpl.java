package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.repository.OwnNutrientRepository;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OwnNutrientService;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class OwnNutrientServiceImpl extends ExtendableServiceImpl<OwnNutrient, OwnNutrientRepository>
        implements OwnNutrientService {

    /** The longest name of an own nutrient. */
    static final int MAX_NAME = 80;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryRepository diaryEntryRepository;

    @Autowired
    private TrackingStartService trackingStart;

    @Override
    @CommonTxReadOnly
    public List<OwnNutrient> findOwn() throws Exception {
        return getRepository().findAllOf(currentUser);
    }

    @Override
    @CommonTxReadOnly
    public OwnNutrient findByCode(String code) throws Exception {
        if (!OwnNutrient.isOwnCode(code)) {
            return null;
        }
        for (OwnNutrient nutrient : findOwn()) {
            if (nutrient.getCode().equals(code)) {
                return nutrient;
            }
        }
        return null;
    }

    @Override
    @CommonTx
    public OwnNutrient saveOwn(OwnNutrient nutrient) throws Exception {
        String name = nutrient.getName() == null ? "" : nutrient.getName().strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("An own nutrient needs a name");
        }
        NutrientUnit unit = nutrient.getUnit();
        if (unit == NutrientUnit.KCAL) {
            throw new IllegalArgumentException("An own nutrient is in g, mg, µg or IU");
        }
        nutrient.setName(name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name);
        nutrient.setMinimum(positive(nutrient.getMinimum()));
        nutrient.setMaximum(positive(nutrient.getMaximum()));
        nutrient.setUpperLimit(positive(nutrient.getUpperLimit()));
        if (nutrient.getId() != null) {
            OwnNutrient stored = findForUser(nutrient.getUuid());
            if (stored == null) {
                throw new SecurityException("Not a nutrient of the user");
            }
            // the code stays: the values have it
            nutrient.setCode(stored.getCode());
        } else {
            nutrient.setCode(OwnNutrient.PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        }
        return save(nutrient);
    }

    private static Double positive(Double value) {
        return value == null || value.isNaN() || value < 0 ? null : value;
    }

    @Override
    @CommonTx
    public void remove(OwnNutrient nutrient) throws Exception {
        OwnNutrient stored = nutrient == null || nutrient.getUuid() == null ? null : findForUser(nutrient.getUuid());
        if (stored == null) {
            throw new SecurityException("Not a nutrient of the user");
        }
        delete(stored, false);
    }

    @Override
    @CommonTxReadOnly
    public Map<String, Double> values(Food food) throws Exception {
        Map<String, Double> values = new LinkedHashMap<>();
        if (food == null || food.getId() == null) {
            return values;
        }
        Map<String, Double> stored = foodService.getOwnValues(food);
        for (OwnNutrient nutrient : findOwn()) {
            Double amount = stored.get(nutrient.getCode());
            if (amount != null) {
                values.put(nutrient.getCode(), amount);
            }
        }
        return values;
    }

    @Override
    @CommonTx
    public void setValues(Food food, Map<String, Double> values) throws Exception {
        Map<String, Double> all = new HashMap<>();
        for (OwnNutrient nutrient : findOwn()) {
            Double amount = values == null ? null : values.get(nutrient.getCode());
            all.put(nutrient.getCode(), amount == null || amount.isNaN() || amount < 0 ? null : amount);
        }
        if (!all.isEmpty()) {
            foodService.setOwnValues(food, all);
        }
    }

    @Override
    @CommonTxReadOnly
    public Map<String, Double> totals(LocalDate from, LocalDate to) throws Exception {
        Map<String, Double> totals = new LinkedHashMap<>();
        List<OwnNutrient> own = findOwn();
        if (own.isEmpty()) {
            return totals;
        }
        Map<String, Double> sums = diaryEntryRepository.sumNutrients(currentUser, trackingStart.clamp(from), to);
        for (OwnNutrient nutrient : own) {
            Double sum = sums.get(nutrient.getCode());
            if (sum != null) {
                totals.put(nutrient.getCode(), sum);
            }
        }
        return totals;
    }
}
