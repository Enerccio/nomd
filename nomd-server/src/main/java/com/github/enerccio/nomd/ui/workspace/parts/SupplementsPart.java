package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.nomd.ui.components.food.OffPhotos;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The user's supplement stacks: a list of them, and the one picked (or a new one) in an editor beside it with its
 * name, items and doses, days, time, dates and whether it logs itself. Single supplements are foods (Custom foods).
 */
@Configurable
@Extendable
public class SupplementsPart implements WorkspaceComponent {

    /** An item as edited: a food with the amount in grams, units or a number of one of its portions. */
    public static final class Line {
        private final Food food;
        private Double amount;
        private String portion;

        Line(Food food, Double amount, String portion) {
            this.food = food;
            this.amount = amount;
            this.portion = portion;
        }

        public Food getFood() {
            return food;
        }

        public Double getAmount() {
            return amount;
        }

        public String getPortion() {
            return portion;
        }
    }

    @Autowired
    private Localization loc;

    @Autowired
    private SupplementStackService stackService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private OffPhotoService offPhotos;

    private final Workspace workspace;
    private final Grid<SupplementStack> stacks = new Grid<>();
    private final Span empty = new Span();
    private final Div editor = new Div();
    private final H3 title = new H3();
    private final TextField name = new TextField();
    private final TimePicker time = new TimePicker();
    private final CheckboxGroup<DayOfWeek> days = new CheckboxGroup<>();
    private final DatePicker from = new DatePicker();
    private final DatePicker to = new DatePicker();
    private final Checkbox autoLog = new Checkbox();
    private final Grid<Line> items = new Grid<>();
    private final Span itemsEmpty = new Span();
    private final ComboBox<Food> add = new ComboBox<>();
    private final Button delete = new Button();
    private final List<Line> lines = new ArrayList<>();
    private SupplementStack edited;

    public SupplementsPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "create", type = Button.class),
                    @APILocals(name = "list", type = Div.class),
                    @APILocals(name = "layout", type = Div.class)})
    public Component create() throws Exception {
        Span hint = new Span(loc.getValue(NM_L.MSG_STACKS_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Button create = new Button(loc.getValue(NM_L.LABEL_NEW_STACK), VaadinIcon.PLUS.create(),
                e -> edit(new SupplementStack()));
        stacks.addColumn(SupplementStack::getName).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1);
        stacks.addColumn(this::daysText).setHeader(loc.getValue(NM_L.LABEL_DAYS)).setAutoWidth(true).setFlexGrow(0);
        stacks.addColumn(stack -> stack.getTime() == null ? "" : stack.getTime())
                .setHeader(loc.getValue(NM_L.LABEL_TIME)).setAutoWidth(true).setFlexGrow(0);
        stacks.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_WRAP_CELL_CONTENT);
        stacks.setAllRowsVisible(true);
        stacks.addItemClickListener(e -> edit(e.getItem()));
        empty.setText(loc.getValue(NM_L.MSG_NO_STACKS));
        empty.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Div list = new Div(hint, create, stacks, empty);
        list.addClassName(NomdCssStyles.SUPPLEMENTS_LIST);

        createEditor();
        Div layout = new Div(list, editor);
        layout.addClassNames(NomdCssStyles.SUPPLEMENTS_PART, CssStyles.OVERFLOW_AUTO);
        refresh();
        return layout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "schedule", type = Div.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "buttons", type = Div.class)})
    private void createEditor() {
        title.addClassName(NomdCssStyles.SUPPLEMENTS_TITLE);
        name.setLabel(loc.getValue(L.LABEL_NAME));
        name.setRequired(true);
        time.setLabel(loc.getValue(NM_L.LABEL_TIME));
        time.setClearButtonVisible(true);
        days.setLabel(loc.getValue(NM_L.LABEL_DAYS));
        days.setItems(DayOfWeek.values());
        days.setItemLabelGenerator(day -> day.getDisplayName(TextStyle.SHORT, loc.getLocale()));
        days.setHelperText(loc.getValue(NM_L.LABEL_EVERY_DAY));
        days.addValueChangeListener(e -> days.setHelperText(e.getValue().isEmpty()
                || e.getValue().size() == DayOfWeek.values().length ? loc.getValue(NM_L.LABEL_EVERY_DAY) : null));
        from.setLabel(loc.getValue(NM_L.LABEL_FROM));
        from.setClearButtonVisible(true);
        to.setLabel(loc.getValue(NM_L.LABEL_TO));
        to.setClearButtonVisible(true);
        autoLog.setLabel(loc.getValue(NM_L.LABEL_LOG_AUTOMATICALLY));
        Div schedule = new Div(name, time, from, to);
        schedule.addClassName(NomdCssStyles.SUPPLEMENTS_FIELDS);

        items.addColumn(line -> line.getFood().displayName(loc.getCurrentLanguage().code())).setHeader(loc.getValue(NM_L.LABEL_FOOD)).setFlexGrow(1);
        items.addComponentColumn(this::amountField).setHeader(loc.getValue(NM_L.LABEL_AMOUNT)).setWidth("8em")
                .setFlexGrow(0);
        items.addComponentColumn(this::unitSelect).setWidth("10em").setFlexGrow(0);
        items.addComponentColumn(this::removeButton).setWidth("4em").setFlexGrow(0);
        items.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_NO_BORDER, GridVariant.LUMO_WRAP_CELL_CONTENT);
        items.setAllRowsVisible(true);
        itemsEmpty.setText(loc.getValue(NM_L.MSG_STACK_EMPTY));
        itemsEmpty.addClassName(NomdCssStyles.DASHBOARD_HINT);
        add.setPlaceholder(loc.getValue(NM_L.LABEL_ADD_ITEM));
        add.setPrefixComponent(VaadinIcon.PLUS.create());
        add.setItemLabelGenerator(this::searchLabel);
        add.setRenderer(OffPhotos.renderer(offPhotos, this::searchLabel));
        add.setItems(query -> find(query.getFilter().orElse(""), query.getOffset(), query.getLimit()));
        add.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                addFood(e.getValue());
                add.clear();
            }
        });
        add.addClassName(NomdCssStyles.SUPPLEMENTS_ADD);

        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        delete.setText(loc.getValue(L.LABEL_DELETE));
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        delete.addClickListener(e -> confirmDelete());
        Div buttons = new Div(delete, save);
        buttons.addClassName(NomdCssStyles.SUPPLEMENTS_BUTTONS);

        editor.add(title, schedule, days, autoLog, items, itemsEmpty, add, buttons);
        editor.addClassName(NomdCssStyles.SUPPLEMENTS_EDITOR);
        editor.setVisible(false);
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "all", type = List.class)})
    public void refresh() throws Exception {
        List<SupplementStack> all = stackService.findStacks();
        stacks.setItems(all);
        stacks.setVisible(!all.isEmpty());
        empty.setVisible(all.isEmpty());
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void onTabSwitched() throws Exception {
        refresh();
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void onTabClosed() {
    }

    /** "Every day", or the days' short names. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "stack", type = SupplementStack.class)})
    private String daysText(SupplementStack stack) {
        if (stack.isEveryDay()) {
            return loc.getValue(NM_L.LABEL_EVERY_DAY);
        }
        return String.join(" ", stack.getDays().stream()
                .map(day -> day.getDisplayName(TextStyle.SHORT, loc.getLocale())).toList());
    }

    /** Shows the stack in the editor (a new one when it has no id). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "stack", type = SupplementStack.class)},
            locals = {@APILocals(name = "item", type = SupplementStackService.Item.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void edit(SupplementStack stack) {
        try {
            edited = stack;
            title.setText(stack.getId() == null ? loc.getValue(NM_L.LABEL_NEW_STACK) : stack.getName());
            name.setValue(stack.getName() == null ? "" : stack.getName());
            time.setValue(stack.getTime() == null ? null : LocalTime.parse(stack.getTime()));
            days.setValue(stack.isEveryDay() ? Set.of() : stack.getDays());
            from.setValue(stack.getActiveFrom());
            to.setValue(stack.getActiveTo());
            autoLog.setValue(stack.isAutoLog());
            lines.clear();
            if (stack.getId() != null) {
                for (SupplementStackService.Item item : stackService.items(stack)) {
                    if (item.food() != null) {
                        lines.add(new Line(item.food(), item.amount(), item.portion()));
                    }
                }
            }
            showLines();
            delete.setVisible(stack.getId() != null);
            editor.setVisible(true);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void showLines() {
        items.setItems(lines);
        items.setVisible(!lines.isEmpty());
        itemsEmpty.setVisible(lines.isEmpty());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "line", type = SupplementsPart.Line.class)},
            locals = {@APILocals(name = "field", type = FormulaField.class)})
    private Component amountField(Line line) {
        FormulaField field = new FormulaField();
        field.setValue(line.amount);
        field.setMin(0);
        field.setStep(0.5);
        field.setWidthFull();
        field.addValueChangeListener(e -> line.amount = e.getValue());
        return field;
    }

    /** Grams (or the supplement's unit) or one of the food's portions. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "line", type = SupplementsPart.Line.class)},
            locals = {@APILocals(name = "unit", type = Select.class),
                    @APILocals(name = "keys", type = List.class),
                    @APILocals(name = "portion", type = Portion.class)})
    private Component unitSelect(Line line) {
        Select<String> unit = new Select<>();
        List<String> keys = new ArrayList<>();
        keys.add(Food.GRAMS);
        for (Portion portion : line.food.getPortions()) {
            if (portion.grams() != null || line.food.isPerUnit()) {
                keys.add(portion.key());
            }
        }
        unit.setItems(keys);
        unit.setItemLabelGenerator(key -> Food.GRAMS.equals(key) ? unitName(line.food)
                : Objects.requireNonNullElse(line.food.getPortion(key), new Portion(key, key, null, null)).name());
        unit.setValue(line.portion == null || !keys.contains(line.portion) ? Food.GRAMS : line.portion);
        unit.setWidthFull();
        unit.addValueChangeListener(e -> line.portion = Food.GRAMS.equals(e.getValue()) ? null : e.getValue());
        return unit;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)})
    private String unitName(Food food) {
        if (!food.isPerUnit()) {
            return "g";
        }
        return food.getUnitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : food.getUnitName();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "line", type = SupplementsPart.Line.class)},
            locals = {@APILocals(name = "remove", type = Button.class)})
    private Component removeButton(Line line) {
        Button remove = new Button(VaadinIcon.TRASH.create(), e -> {
            lines.remove(line);
            showLines();
        });
        remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        return remove;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Stream.class),
            parameters = {@APIParameter(name = "text", type = String.class),
                    @APIParameter(name = "offset", type = int.class),
                    @APIParameter(name = "limit", type = int.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private Stream<Food> find(String text, int offset, int limit) {
        try {
            return foodService.search(text, offset + limit).stream().filter(food -> !food.isDeleted())
                    .skip(offset).limit(limit);
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "parts", type = List.class)})
    private String searchLabel(Food food) {
        List<String> parts = new ArrayList<>();
        parts.add(food.displayName(loc.getCurrentLanguage().code()));
        if (food.getBrand() != null) {
            parts.add(food.getBrand());
        }
        if (food.isShared()) {
            parts.add(food.getSource());
        } else if (food.isPerUnit()) {
            parts.add(loc.getValue(NM_L.ENUM_FOOD_KIND_SUPPLEMENT));
        }
        return String.join(" · ", parts);
    }

    /** A food added: one unit of a supplement, one of the portion a food is offered in, else 100 g. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "portion", type = String.class)})
    private void addFood(Food food) {
        String portion = food.isPerUnit() ? null : food.offeredPortion(false);
        double amount = food.isPerUnit() || portion != null ? 1 : 100;
        lines.add(new Line(food, amount, portion));
        showLines();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class),
                    @APILocals(name = "picked", type = Set.class),
                    @APILocals(name = "list", type = List.class),
                    @APILocals(name = "line", type = SupplementsPart.Line.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        try {
            String text = name.getValue() == null ? "" : name.getValue().strip();
            if (text.isEmpty()) {
                Notification.show(loc.getValue(NM_L.ERROR_STACK_NAME_EMPTY));
                return;
            }
            edited.setName(text);
            edited.setTime(time.getValue() == null ? null : time.getValue().toString());
            Set<DayOfWeek> picked = days.getValue();
            edited.setDays(picked.isEmpty() ? EnumSet.allOf(DayOfWeek.class) : EnumSet.copyOf(picked));
            edited.setActiveFrom(from.getValue());
            edited.setActiveTo(to.getValue());
            edited.setAutoLog(autoLog.getValue());
            List<SupplementStackService.Item> list = new ArrayList<>();
            for (Line line : lines) {
                if (line.amount != null && line.amount > 0) {
                    list.add(new SupplementStackService.Item(line.food, line.amount, line.portion));
                }
            }
            edited = stackService.saveStack(edited, list);
            Notification.show(loc.getValue(NM_L.MSG_STACK_SAVED));
            refresh();
            edit(edited);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void confirmDelete() {
        if (edited == null || edited.getId() == null) {
            return;
        }
        ConfirmDialog.show(String.format(loc.getValue(NM_L.MSG_STACK_DELETE), edited.getName()), () -> {
            try {
                stackService.delete(edited, false);
                edited = null;
                editor.setVisible(false);
                refresh();
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        });
    }

    /** For tests: the stacks listed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<SupplementStack> stacksForTest() {
        return stacks.getGenericDataView().getItems().toList();
    }

    /** For tests: opens the stack (a new one when it has no id) in the editor. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "stack", type = SupplementStack.class)})
    public void editForTest(SupplementStack stack) {
        edit(stack);
    }

    /** For tests: fills the editor and saves. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "stackName", type = String.class),
                    @APIParameter(name = "at", type = String.class),
                    @APIParameter(name = "on", type = Set.class),
                    @APIParameter(name = "logsItself", type = boolean.class),
                    @APIParameter(name = "foods", type = List.class),
                    @APIParameter(name = "amount", type = double.class)},
            locals = {@APILocals(name = "food", type = Food.class)})
    public void saveForTest(String stackName, String at, Set<DayOfWeek> on, boolean logsItself, List<Food> foods,
                            double amount) {
        name.setValue(stackName);
        time.setValue(at == null ? null : LocalTime.parse(at));
        days.setValue(on);
        autoLog.setValue(logsItself);
        lines.clear();
        for (Food food : foods) {
            lines.add(new Line(food, amount, null));
        }
        save();
    }
}
