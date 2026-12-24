package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.nomd.ui.components.food.OffPhotos;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Picks the food that replaces the food of diary entries (each keeps its weight): a search of the user's foods and the
 * databases, labelled as when adding a food (name, brand, the database or Recipe).
 */
@Configurable(preConstruction = true)
public class ReplaceFoodDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private OffPhotoService offPhotos;

    private final ComboBox<Food> search = new ComboBox<>();
    private final Consumer<Food> onPicked;

    /**
     * @param count    how many entries get the food
     * @param onPicked called with the food picked, then the dialog closes
     */
    public ReplaceFoodDialog(int count, Consumer<Food> onPicked) {
        this.onPicked = onPicked;
        // the menu's item without its ellipsis
        setHeaderTitle(loc.getValue(NM_L.LABEL_REPLACE_FOOD).replaceAll("[….]+$", ""));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        search.setLabel(loc.getValue(NM_L.LABEL_FOOD));
        search.setWidthFull();
        search.setItemLabelGenerator(this::label);
        search.setRenderer(OffPhotos.renderer(offPhotos, this::label));
        search.setItems(query -> find(query.getFilter().orElse(""), query.getOffset(), query.getLimit()));
        add(new Paragraph(count == 1 ? loc.getValue(NM_L.MSG_REPLACE_FOOD_HINT_ONE)
                : String.format(loc.getLocale(), loc.getValue(NM_L.MSG_REPLACE_FOOD_HINT), count)), search);
        Button replace = new Button(loc.getValue(NM_L.LABEL_REPLACE), e -> pick());
        replace.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), replace);
        DialogShortcuts.submitWith(replace);
        setWidth("32em");
        search.focus();
    }

    private void pick() {
        if (search.getValue() == null) {
            search.setInvalid(true);
            search.setErrorMessage(loc.getValue(NM_L.ERROR_PICK_FOOD));
            return;
        }
        close();
        onPicked.accept(search.getValue());
    }

    private Stream<Food> find(String text, int offset, int limit) {
        try {
            return foodService.search(text, offset + limit).stream().filter(f -> !f.isDeleted()).skip(offset)
                    .limit(limit);
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    private String label(Food f) {
        return FoodSearchLabel.label(f, loc, foodService);
    }
}
