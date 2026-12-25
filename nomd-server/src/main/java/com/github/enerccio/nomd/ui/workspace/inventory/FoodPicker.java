package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.components.food.OffPhotos;
import com.github.enerccio.nomd.ui.workspace.diary.FoodSearchLabel;
import com.vaadin.flow.component.combobox.ComboBox;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.stream.Stream;

/** Picks a food by name or barcode, as the diary's Add food does; what is typed without picking a food is kept. */
@Configurable(preConstruction = true)
public class FoodPicker extends ComboBox<Food> {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private OffPhotoService offPhotos;

    /** @param recipes whether recipes are found too */
    public FoodPicker(boolean recipes) {
        setLabel(loc.getValue(NM_L.LABEL_FOOD));
        setPlaceholder(loc.getValue(NM_L.MSG_NAME_OR_BARCODE));
        setWidthFull();
        setItemLabelGenerator(food -> String.join(" · ", FoodSearchLabel.parts(food, loc, foodService)));
        setRenderer(OffPhotos.renderer(offPhotos,
                food -> String.join(" · ", FoodSearchLabel.parts(food, loc, foodService))));
        setItems(query -> find(query.getFilter().orElse(""), query.getOffset(), query.getLimit(), recipes));
    }

    private Stream<Food> find(String text, int offset, int limit, boolean recipes) {
        try {
            return foodService.search(text, offset + limit + (recipes ? 0 : 50)).stream()
                    .filter(food -> !food.isDeleted() && (recipes || !food.isRecipe())).skip(offset).limit(limit);
        } catch (Exception e) {
            return Stream.empty();
        }
    }
}
