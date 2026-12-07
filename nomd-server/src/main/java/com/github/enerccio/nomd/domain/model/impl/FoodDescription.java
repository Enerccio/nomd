package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * The user's own description of a food for the language model: what the food is when its name does not say enough
 * (dried, unsweetened, the brand's recipe...). One per user and food, of any food the user sees (their own or a shared
 * one of a database); other users never see it. Keyed by the food's uuid.
 */
@Entity
@Table(name = "food_descriptions")
public class FoodDescription extends ExtendableEntity {

    /** The uuid of the food. */
    @Column(nullable = false, length = 36)
    private String foodUuid;

    @ExtendedAttribute
    @Transient
    private String text;

    public String getFoodUuid() {
        return foodUuid;
    }

    public void setFoodUuid(String foodUuid) {
        this.foodUuid = foodUuid;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
