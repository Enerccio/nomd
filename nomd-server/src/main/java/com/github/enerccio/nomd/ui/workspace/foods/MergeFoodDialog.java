package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.nomd.ui.components.food.OffPhotos;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Merges a food of the user's (a duplicate) into another food of the same kind, searched for by name: the diary entries,
 * recipe ingredients and stack items move to it and the food goes to the trash.
 */
@Configurable(preConstruction = true)
public class MergeFoodDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private OffPhotoService offPhotos;

    @Autowired
    private FoodEditService foodEditService;

    private final Food food;
    private final Consumer<Food> onMerged;
    private final ComboBox<Food> target = new ComboBox<>();
    private final Button merge = new Button();

    /** @param onMerged with the food merged into */
    public MergeFoodDialog(Food food, Consumer<Food> onMerged) {
        this.food = food;
        this.onMerged = onMerged;
        String name = food.displayName(loc.getCurrentLanguage().code());
        setHeaderTitle(String.format(loc.getLocale(), loc.getValue(NM_L.LABEL_MERGE_FOOD_TITLE), name));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        add(new Paragraph(loc.getValue(NM_L.MSG_MERGE_FOOD_HINT)));
        target.setLabel(loc.getValue(NM_L.LABEL_MERGE_INTO));
        target.setItems(query -> find(query.getFilter().orElse(""), query.getOffset(), query.getLimit()));
        target.setItemLabelGenerator(this::label);
        target.setRenderer(OffPhotos.renderer(offPhotos, this::label));
        target.setWidthFull();
        target.addValueChangeListener(e -> merge.setEnabled(e.getValue() != null));
        add(target);
        merge.setText(loc.getValue(NM_L.LABEL_MERGE));
        merge.setThemeName("primary");
        merge.setEnabled(false);
        merge.addClickListener(e -> merge());
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, merge);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(merge);
        target.focus();
    }

    /** The foods it may go into: not itself, not a recipe, the same kind (per unit or per 100 g). */
    private Stream<Food> find(String text, int offset, int limit) {
        try {
            if (text.isBlank()) {
                return Stream.empty();
            }
            return foodService.search(text, offset + limit + 20).stream()
                    .filter(f -> !f.isDeleted() && !f.isRecipe() && f.isPerUnit() == food.isPerUnit()
                            && (f.getId() == null || !f.getId().equals(food.getId())))
                    .skip(offset).limit(limit);
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    private String label(Food candidate) {
        List<String> parts = new ArrayList<>();
        parts.add(candidate.displayName(loc.getCurrentLanguage().code()));
        if (candidate.getBrand() != null && !candidate.getBrand().isBlank()) {
            parts.add(candidate.getBrand());
        }
        if (candidate.isShared()) {
            parts.add(candidate.getSource());
        }
        return String.join(" · ", parts);
    }

    private void merge() {
        try {
            Food into = foodEditService.merge(food, target.getValue());
            close();
            onMerged.accept(into);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: merges into the food. */
    public void mergeForTest(Food into) {
        target.setValue(into);
        merge();
    }
}
