package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService.Found;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Searches the diary's food: words of the food's name, a range of days, a meal, a macronutrient's amount, back or
 * forward from a day; the entries found with their days, by the day closest to today or by name. A click on one shows
 * its day.
 */
@Configurable(preConstruction = true)
public class DiarySearchDialog extends Dialog {

    /** The most entries a search shows. */
    static final int LIMIT = 200;

    /** The nutrients searched by their amount: the macronutrients. */
    public static final List<Nutrient> NUTRIENTS = List.of(Nutrient.ENERGY, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT,
            Nutrient.FIBER, Nutrient.SUGARS);

    /** The meal of the select that stands for any meal. */
    private static final String ANY = "\u0000any";

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private TrackingStartService trackingStart;

    private final LocalDate today;
    private final List<MealGroup> groups;
    private final Consumer<LocalDate> onOpen;

    private final TextField text = new TextField();
    private final DatePicker from = new DatePicker();
    private final DatePicker to = new DatePicker();
    private final Select<String> meal = new Select<>();
    private final Select<Nutrient> nutrient = new Select<>();
    private final NumberField min = new NumberField();
    private final NumberField max = new NumberField();
    private final Checkbox forward = new Checkbox();
    private final Select<Boolean> sort = new Select<>();
    private final Span summary = new Span();
    private final Grid<Found> results = new Grid<>();

    /**
     * @param today  the user's today
     * @param groups the user's meal groups
     * @param onOpen shows a day of the diary (the dialog closes)
     */
    public DiarySearchDialog(LocalDate today, List<MealGroup> groups, Consumer<LocalDate> onOpen) {
        this.today = today;
        this.groups = groups;
        this.onOpen = onOpen;
        setHeaderTitle(loc.getValue(NM_L.LABEL_SEARCH_DIARY));
        addClassName(NomdCssStyles.DIARY_SEARCH_DIALOG);
        setWidth("min(64em, 96vw)");

        text.setLabel(loc.getValue(NM_L.LABEL_FOOD));
        text.setPlaceholder(loc.getValue(NM_L.MSG_SEARCH_DIARY_PLACEHOLDER));
        text.setClearButtonVisible(true);
        from.setLabel(loc.getValue(NM_L.LABEL_FROM));
        from.setClearButtonVisible(true);
        to.setLabel(loc.getValue(NM_L.LABEL_TO));
        to.setClearButtonVisible(true);
        meal.setLabel(loc.getValue(NM_L.LABEL_GROUP));
        List<String> meals = new ArrayList<>();
        meals.add(ANY);
        groups.forEach(group -> meals.add(group.key()));
        meals.add("");
        meal.setItems(meals);
        meal.setItemLabelGenerator(this::mealName);
        meal.setValue(ANY);
        nutrient.setLabel(loc.getValue(NM_L.LABEL_SEARCH_NUTRIENT));
        nutrient.setItems(NUTRIENTS);
        nutrient.setEmptySelectionAllowed(true);
        nutrient.setEmptySelectionCaption(loc.getValue(NM_L.LABEL_SEARCH_ANY));
        nutrient.setItemLabelGenerator(n -> n == null ? loc.getValue(NM_L.LABEL_SEARCH_ANY)
                : loc.getValue(n.getLabel()) + " (" + n.getUnit().getSymbol() + ")");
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
        forward.setLabel(loc.getValue(NM_L.LABEL_SEARCH_FORWARD));
        forward.setTooltipText(loc.getValue(NM_L.MSG_SEARCH_FORWARD_HINT));
        sort.setLabel(loc.getValue(NM_L.LABEL_SORT_BY));
        sort.setItems(false, true);
        sort.setItemLabelGenerator(byName -> loc.getValue(Boolean.TRUE.equals(byName) ? NM_L.LABEL_SORT_NAME
                : NM_L.LABEL_SORT_DATE));
        sort.setValue(false);
        // a new order needs no new search
        sort.addValueChangeListener(e -> {
            if (e.isFromClient() && results.getListDataView().getItemCount() > 0) {
                search();
            }
        });

        Button searchButton = new Button(loc.getValue(NM_L.LABEL_SEARCH_DIARY_GO), e -> search());
        searchButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        DialogShortcuts.submitWith(searchButton, text, from, to, min, max);
        Div fields = new Div(text, from, to, meal, nutrient, min, max, sort, forward, searchButton);
        fields.addClassName(NomdCssStyles.DIARY_SEARCH_FIELDS);

        DateTimeFormatter dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale());
        results.addColumn(f -> f.entry().getDay().format(dates)).setHeader(loc.getValue(NM_L.LABEL_SEARCH_DAY))
                .setAutoWidth(true).setFlexGrow(0);
        results.addColumn(f -> mealName(Objects.toString(MealGroup.resolve(groups, f.entry().getMealGroup()), "")))
                .setHeader(loc.getValue(NM_L.LABEL_GROUP)).setAutoWidth(true).setFlexGrow(0);
        results.addColumn(this::foodName).setHeader(loc.getValue(NM_L.LABEL_FOOD)).setFlexGrow(1);
        results.addColumn(f -> amountText(f.entry())).setHeader(loc.getValue(NM_L.LABEL_AMOUNT)).setAutoWidth(true)
                .setFlexGrow(0);
        results.addColumn(f -> value(f, Nutrient.ENERGY)).setHeader("kcal").setAutoWidth(true).setFlexGrow(0);
        results.addColumn(f -> value(f, Nutrient.PROTEIN) + " · " + value(f, Nutrient.CARBS) + " · "
                        + value(f, Nutrient.FAT)).setHeader(loc.getValue(NM_L.LABEL_MAIN_MACROS)).setAutoWidth(true)
                .setFlexGrow(0);
        results.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        results.addClassName(NomdCssStyles.DIARY_SEARCH_RESULTS);
        results.addItemClickListener(e -> {
            close();
            onOpen.accept(e.getItem().entry().getDay());
        });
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
            // the diary's search reaches before the start of the tracking, as the diary does
            List<Found> found = trackingStart.everything(() -> diaryService.search(query()));
            results.setItems(found);
            summary.setText(found.size() >= LIMIT
                    ? String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SEARCH_DIARY_LIMIT), LIMIT)
                    : String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SEARCH_DIARY_FOUND), found.size()));
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            com.github.enerccio.llm.commons.utils.UIUtils.internalServerError(loc, e);
        }
    }

    private DiaryEntryService.Search query() {
        String group = ANY.equals(meal.getValue()) ? null : meal.getValue();
        return new DiaryEntryService.Search(text.getValue(), from.getValue(), to.getValue(), group, nutrient.getValue(),
                nutrient.getValue() == null ? null : min.getValue(), nutrient.getValue() == null ? null : max.getValue(),
                forward.getValue(), Boolean.TRUE.equals(sort.getValue()), LIMIT, today);
    }

    /** For tests: the fields of a search, then the search. */
    void searchForTest(String words, LocalDate first, LocalDate last, String group, Nutrient amountOf, Double least,
                       boolean onwards, boolean byName) {
        text.setValue(words == null ? "" : words);
        from.setValue(first);
        to.setValue(last);
        meal.setValue(group == null ? ANY : group);
        nutrient.setValue(amountOf);
        min.setValue(least);
        forward.setValue(onwards);
        sort.setValue(byName);
        search();
    }

    /** For tests: the entries found, in their order. */
    List<Found> resultsForTest() {
        return results.getListDataView().getItems().toList();
    }

    /** For tests: a click on a result. */
    void openForTest(Found found) {
        close();
        onOpen.accept(found.entry().getDay());
    }

    private String mealName(String key) {
        if (ANY.equals(key)) {
            return loc.getValue(NM_L.LABEL_SEARCH_ANY);
        }
        if (key == null || key.isEmpty()) {
            return loc.getValue(NM_L.LABEL_OTHER);
        }
        return groups.stream().filter(g -> g.key().equals(key)).map(MealGroup::name).findFirst().orElse(key);
    }

    private String foodName(Found found) {
        Food food = found.entry().getFood();
        String name = food.displayName(loc.getCurrentLanguage().code());
        String brand = food.getBrand() == null || food.getBrand().isBlank() ? "" : " · " + food.getBrand();
        String planned = found.entry().isPlanned() ? " · " + loc.getValue(NM_L.LABEL_PLANNED) : "";
        return name + brand + planned;
    }

    private String value(Found found, Nutrient nutrient) {
        Double value = found.values().get(nutrient);
        return value == null ? "–" : NutrientFormat.format(value, loc.getLocale());
    }

    /** "1.5 × slice (45 g)", "126 g", "2 tablet", as the diary shows the amount. */
    private String amountText(DiaryEntry entry) {
        Food food = entry.getFood();
        Portion portion = food.getPortion(entry.getPortion());
        Double amount = entry.getAmount();
        if (portion != null && amount != null) {
            String text = NutrientFormat.format(amount, loc.getLocale()) + " × " + portion.name();
            return entry.getGrams() == null ? text
                    : text + " (" + NutrientFormat.format(entry.getGrams(), "g", loc.getLocale()) + ")";
        }
        if (food.isPerUnit()) {
            return NutrientFormat.format(amount == null ? entry.getFactor() : amount,
                    food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName(), loc.getLocale());
        }
        return entry.getGrams() == null ? "" : NutrientFormat.format(entry.getGrams(), "g", loc.getLocale());
    }
}
