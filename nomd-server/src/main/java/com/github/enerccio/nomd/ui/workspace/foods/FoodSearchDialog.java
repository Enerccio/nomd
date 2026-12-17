package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.diary.DiarySearchDialog;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Searches the user's own foods and supplements (Custom foods) or recipes: words of the name, brand, category, aliases
 * or notes, the kind, the category, the days made, a macronutrient's amount per 100 g, with notes only, back or forward;
 * the foods found by the day made (the newest first) or by name. A click opens one.
 */
@Configurable(preConstruction = true)
public class FoodSearchDialog extends Dialog {

    /** The most foods a search shows. */
    static final int LIMIT = 300;

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    private final FoodSection section;
    private final Consumer<Food> onOpen;

    private final TextField text = new TextField();
    private final Select<FoodKind> kind = new Select<>();
    private final ComboBox<String> category = new ComboBox<>();
    private final DatePicker from = new DatePicker();
    private final DatePicker to = new DatePicker();
    private final Select<Nutrient> nutrient = new Select<>();
    private final NumberField min = new NumberField();
    private final NumberField max = new NumberField();
    private final Checkbox hasNote = new Checkbox();
    private final Checkbox forward = new Checkbox();
    private final Select<Boolean> sort = new Select<>();
    private final Span summary = new Span();
    private final Grid<Food> results = new Grid<>();
    private final Map<Long, Map<Nutrient, Double>> values = new HashMap<>();

    /**
     * @param section Custom foods (foods and supplements) or Recipes
     * @param onOpen  opens a food (the dialog closes)
     */
    public FoodSearchDialog(FoodSection section, Consumer<Food> onOpen) {
        this.section = section;
        this.onOpen = onOpen;
        setHeaderTitle(loc.getValue(NM_L.LABEL_ADVANCED_SEARCH) + " · " + loc.getValue(section.getLabel()));
        addClassName(NomdCssStyles.DIARY_SEARCH_DIALOG);
        setWidth("min(68em, 96vw)");

        text.setLabel(loc.getValue(NM_L.LABEL_SEARCH_WORDS));
        text.setPlaceholder(loc.getValue(NM_L.MSG_FOOD_SEARCH_PLACEHOLDER));
        text.setClearButtonVisible(true);
        kind.setLabel(loc.getValue(L.LABEL_TYPE));
        kind.setItems(FoodKind.FOOD, FoodKind.SUPPLEMENT);
        kind.setEmptySelectionAllowed(true);
        kind.setEmptySelectionCaption(loc.getValue(NM_L.LABEL_ALL_KINDS));
        kind.setItemLabelGenerator(k -> k == null ? loc.getValue(NM_L.LABEL_ALL_KINDS) : loc.getValue(k.getLabel()));
        kind.setVisible(section == FoodSection.CUSTOM_FOODS);
        category.setLabel(loc.getValue(NM_L.LABEL_CATEGORY));
        category.setClearButtonVisible(true);
        category.setAllowCustomValue(true);
        category.addCustomValueSetListener(e -> category.setValue(e.getDetail()));
        try {
            category.setItems(foodEditService.categories());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        from.setLabel(loc.getValue(NM_L.LABEL_MADE_FROM));
        from.setClearButtonVisible(true);
        to.setLabel(loc.getValue(NM_L.LABEL_MADE_UNTIL));
        to.setClearButtonVisible(true);
        nutrient.setLabel(loc.getValue(NM_L.LABEL_SEARCH_NUTRIENT));
        nutrient.setItems(DiarySearchDialog.NUTRIENTS);
        nutrient.setEmptySelectionAllowed(true);
        nutrient.setEmptySelectionCaption(loc.getValue(NM_L.LABEL_SEARCH_ANY));
        nutrient.setItemLabelGenerator(n -> n == null ? loc.getValue(NM_L.LABEL_SEARCH_ANY)
                : loc.getValue(n.getLabel()) + " (" + n.getUnit().getSymbol() + ")");
        nutrient.setTooltipText(loc.getValue(NM_L.MSG_FOOD_SEARCH_NUTRIENT_HINT));
        nutrient.addValueChangeListener(e -> {
            min.setEnabled(e.getValue() != null);
            max.setEnabled(e.getValue() != null);
        });
        min.setLabel(loc.getValue(NM_L.LABEL_SEARCH_AT_LEAST));
        min.setMin(0);
        min.setEnabled(false);
        max.setLabel(loc.getValue(NM_L.LABEL_SEARCH_AT_MOST));
        max.setMin(0);
        max.setEnabled(false);
        hasNote.setLabel(loc.getValue(NM_L.LABEL_HAS_NOTE));
        forward.setLabel(loc.getValue(NM_L.LABEL_SEARCH_FORWARD));
        forward.setTooltipText(loc.getValue(NM_L.MSG_FOOD_SEARCH_FORWARD_HINT));
        sort.setLabel(loc.getValue(NM_L.LABEL_SORT_BY));
        sort.setItems(false, true);
        sort.setItemLabelGenerator(byName -> loc.getValue(Boolean.TRUE.equals(byName) ? NM_L.LABEL_SORT_NAME
                : NM_L.LABEL_SORT_NEWEST));
        sort.setValue(false);
        sort.addValueChangeListener(e -> {
            if (e.isFromClient() && results.getListDataView().getItemCount() > 0) {
                search();
            }
        });

        Button searchButton = new Button(loc.getValue(NM_L.LABEL_SEARCH_DIARY_GO), e -> search());
        searchButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        DialogShortcuts.submitWith(searchButton, text, from, to, min, max);
        Div fields = new Div(text, kind, category, from, to, nutrient, min, max, sort, hasNote, forward, searchButton);
        fields.addClassName(NomdCssStyles.DIARY_SEARCH_FIELDS);

        DateTimeFormatter dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale());
        results.addColumn(food -> food.getCreation() == null ? "" : food.getCreation().toInstant()
                        .atZone(ZoneId.systemDefault()).toLocalDate().format(dates))
                .setHeader(loc.getValue(NM_L.LABEL_MADE)).setAutoWidth(true).setFlexGrow(0);
        FoodResults.addColumns(results, loc, this::valuesOf);
        results.addItemClickListener(e -> open(e.getItem()));
        summary.addClassName(NomdCssStyles.DIARY_SEARCH_SUMMARY);
        add(fields, summary, results);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()));
        text.focus();
    }

    /** Runs the search with the fields' values. */
    void search() {
        if (from.getValue() != null && to.getValue() != null && to.getValue().isBefore(from.getValue())) {
            Notification.warning(loc.getValue(NM_L.ERROR_SEARCH_DAYS));
            return;
        }
        try {
            List<Food> found = foodService.searchOwn(query());
            values.clear();
            results.setItems(found);
            summary.setText(found.size() >= LIMIT
                    ? String.format(loc.getLocale(), loc.getValue(NM_L.MSG_FOOD_SEARCH_LIMIT), LIMIT)
                    : String.format(loc.getLocale(), loc.getValue(NM_L.MSG_FOOD_SEARCH_FOUND), found.size()));
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private FoodService.OwnSearch query() {
        Set<FoodKind> kinds = section == FoodSection.RECIPES ? EnumSet.of(FoodKind.RECIPE)
                : kind.getValue() != null ? EnumSet.of(kind.getValue()) : EnumSet.of(FoodKind.FOOD, FoodKind.SUPPLEMENT);
        Nutrient amountOf = nutrient.getValue();
        return new FoodService.OwnSearch(text.getValue(), kinds, category.getValue(), from.getValue(), to.getValue(),
                amountOf, amountOf == null ? null : min.getValue(), amountOf == null ? null : max.getValue(),
                hasNote.getValue(), forward.getValue(), Boolean.TRUE.equals(sort.getValue()), LIMIT);
    }

    private Map<Nutrient, Double> valuesOf(Food food) {
        return values.computeIfAbsent(food.getId(), id -> {
            try {
                return foodService.getNutrients(food);
            } catch (Exception e) {
                return Map.of();
            }
        });
    }

    private void open(Food food) {
        close();
        onOpen.accept(food);
    }

    /** For tests: the fields of a search, then the search. */
    void searchForTest(String words, FoodKind onlyKind, String inCategory, LocalDate first, LocalDate last,
                       Nutrient amountOf, Double least, boolean withNote, boolean onwards, boolean byName) {
        text.setValue(words == null ? "" : words);
        kind.setValue(onlyKind);
        category.setValue(inCategory);
        from.setValue(first);
        to.setValue(last);
        nutrient.setValue(amountOf);
        min.setValue(least);
        hasNote.setValue(withNote);
        forward.setValue(onwards);
        sort.setValue(byName);
        search();
    }

    /** For tests: the foods found, in their order. */
    List<Food> resultsForTest() {
        return results.getListDataView().getItems().toList();
    }

    /** For tests: a click on a result. */
    void openForTest(Food food) {
        open(food);
    }
}
