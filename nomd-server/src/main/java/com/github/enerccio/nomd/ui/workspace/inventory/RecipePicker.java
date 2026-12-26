package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.vaadin.flow.component.combobox.ComboBox;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Set;
import java.util.stream.Stream;

/** Picks one of the user's own recipes by its name, to plan it. */
@Configurable(preConstruction = true)
class RecipePicker extends ComboBox<Food> {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    RecipePicker() {
        setLabel(loc.getValue(NM_L.LABEL_PLAN_COOKING));
        setWidthFull();
        setItemLabelGenerator(food -> food.displayName(loc.getCurrentLanguage().code()));
        setItems(query -> find(query.getFilter().orElse(""), query.getOffset(), query.getLimit()));
    }

    private Stream<Food> find(String text, int offset, int limit) {
        try {
            return foodService.searchOwn(new FoodService.OwnSearch(text, Set.of(FoodKind.RECIPE), null, null, null, null, null,
                    null, false, false, true, offset + limit)).stream().skip(offset);
        } catch (Exception e) {
            return Stream.empty();
        }
    }
}
