package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodDescription;
import com.github.enerccio.nomd.domain.repository.FoodDescriptionRepository;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.LinkedHashMap;
import java.util.Map;

public class FoodDescriptionServiceImpl extends ExtendableServiceImpl<FoodDescription, FoodDescriptionRepository>
        implements FoodDescriptionService {

    @Autowired
    private FoodService foodService;

    @Override
    @CommonTxReadOnly
    public String describe(Food food) throws Exception {
        if (food == null || food.getUuid() == null || food.getId() == null) {
            return null;
        }
        FoodDescription row = getRepository().findByFood(currentUser, food.getUuid());
        return row == null || row.getText() == null || row.getText().isBlank() ? null : row.getText();
    }

    @Override
    @CommonTxReadOnly
    public Map<String, String> all() throws Exception {
        Map<String, String> all = new LinkedHashMap<>();
        for (FoodDescription row : getRepository().findAllOf(currentUser)) {
            if (row.getText() != null && !row.getText().isBlank()) {
                all.putIfAbsent(row.getFoodUuid(), row.getText());
            }
        }
        return all;
    }

    @Override
    @CommonTx
    public void setDescription(Food food, String text) throws Exception {
        if (food == null || food.getUuid() == null || foodService.findVisible(food.getUuid()) == null) {
            throw new SecurityException("Not a food of the user");
        }
        String clean = text == null ? "" : text.strip();
        if (clean.length() > MAX_LENGTH) {
            clean = clean.substring(0, MAX_LENGTH).strip();
        }
        FoodDescription row = getRepository().findByFood(currentUser, food.getUuid());
        if (clean.isEmpty()) {
            if (row != null) {
                delete(row, true);
            }
            return;
        }
        if (row == null) {
            row = new FoodDescription();
            row.setFoodUuid(food.getUuid());
        } else if (clean.equals(row.getText())) {
            return;
        }
        row.setText(clean);
        save(row);
    }
}
