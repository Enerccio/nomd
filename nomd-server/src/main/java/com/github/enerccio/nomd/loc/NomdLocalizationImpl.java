package com.github.enerccio.nomd.loc;

import com.github.enerccio.llm.commons.loc.LocalizationImpl;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodNutrient;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.Exercise;

/**
 * The localization of nomd: the platform's {@link LocalizationImpl} with the texts of {@link NM_L} (the {@code texts}
 * of the bean). nomd's entities get their names here ({@code putDomainObject}).
 */
public class NomdLocalizationImpl extends LocalizationImpl {

    public NomdLocalizationImpl() {
        putDomainObject(Food.class, NM_L.ENUM_DOMAIN_FOOD);
        putDomainObject(FoodNutrient.class, NM_L.ENUM_DOMAIN_FOOD_NUTRIENT);
        putDomainObject(RecipeIngredient.class, NM_L.ENUM_DOMAIN_RECIPE_INGREDIENT);
        putDomainObject(Cookware.class, NM_L.ENUM_DOMAIN_COOKWARE);
        putDomainObject(SupplementStack.class, NM_L.ENUM_DOMAIN_SUPPLEMENT_STACK);
        putDomainObject(Batch.class, NM_L.ENUM_DOMAIN_BATCH);
        putDomainObject(DiaryEntry.class, NM_L.ENUM_DOMAIN_DIARY_ENTRY);
        putDomainObject(DiaryDay.class, NM_L.ENUM_DOMAIN_DIARY_DAY);
        putDomainObject(NutrientTarget.class, NM_L.ENUM_DOMAIN_NUTRIENT_TARGET);
        putDomainObject(Biometric.class, NM_L.ENUM_DOMAIN_BIOMETRIC);
        putDomainObject(Exercise.class, NM_L.ENUM_DOMAIN_EXERCISE);
        putDomainObject(Review.class, NM_L.ENUM_DOMAIN_REVIEW);
        putDomainObject(LabReport.class, NM_L.ENUM_DOMAIN_LAB_REPORT);
        putDomainObject(StockPlace.class, NM_L.ENUM_DOMAIN_STOCK_PLACE);
        putDomainObject(Cooking.class, NM_L.ENUM_DOMAIN_COOKING);
        putDomainObject(StockItem.class, NM_L.ENUM_DOMAIN_STOCK_ITEM);
        putDomainObject(StockMove.class, NM_L.ENUM_DOMAIN_STOCK_MOVE);
        putDomainObject(ShoppingTrip.class, NM_L.ENUM_DOMAIN_SHOPPING_TRIP);
        putDomainObject(Receipt.class, NM_L.ENUM_DOMAIN_RECEIPT);
        putDomainObject(StockLink.class, NM_L.ENUM_DOMAIN_STOCK_LINK);
        putDomainObject(PlannedRecipe.class, NM_L.ENUM_DOMAIN_PLANNED_RECIPE);
        putDomainObject(ShoppingItem.class, NM_L.ENUM_DOMAIN_SHOPPING_ITEM);
    }
}
