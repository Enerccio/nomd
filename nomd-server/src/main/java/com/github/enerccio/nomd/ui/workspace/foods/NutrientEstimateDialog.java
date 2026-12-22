package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.textfield.TextFieldVariant;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

/**
 * The foods that lack water, fiber or sugars (of a day, a food or recipe, or the whole diary): the language model
 * proposes each missing value (Ask AI, a few foods per request, stoppable), with what it rests on; the water by difference
 * is shown before it answers. Each row has the user's description of the food for the model (dried, unsweetened...),
 * which the model takes over the name; a row described after it was asked is asked again, and the changed descriptions
 * are saved with the values (of any row: a description is the user's own, a shared food's too). The user corrects the numbers and saves the checked rows: their filled missing values are
 * kept as estimated by the AI. A value the food has is shown, not editable.
 */
@Configurable(preConstruction = true)
public class NutrientEstimateDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(NutrientEstimateDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private NutrientEstimateService estimateService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    /** A food of the list with its fields. */
    private final class Row {
        final NutrientEstimateService.Candidate candidate;
        final Checkbox keep = new Checkbox();
        final Map<Nutrient, FormulaField> fields = new EnumMap<>(Nutrient.class);
        final Span reason = new Span();
        final TextField note = new TextField();
        /** The user's description of the food as saved, "" for none. */
        final String savedNote;
        boolean asked;

        Row(NutrientEstimateService.Candidate candidate) {
            this.candidate = candidate;
            for (Nutrient nutrient : NutrientEstimateService.ESTIMABLE) {
                FormulaField field = new FormulaField();
                field.setMin(0);
                field.setMax(100);
                field.setStep(0.1);
                field.setSuffixComponent(new Span("g"));
                field.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_FIELD);
                field.setAriaLabel(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_ESTIMATE_PER_100_G),
                        loc.getValue(nutrient.getLabel())));
                if (candidate.missing().contains(nutrient)) {
                    field.addValueChangeListener(e -> {
                        if (e.isFromClient() && e.getValue() != null) {
                            keep.setValue(true);
                        }
                        updateSave();
                    });
                    field.setEnabled(candidate.writable());
                } else {
                    // the food's own value, for comparison
                    Double own = candidate.values().get(nutrient);
                    field.setValue(own == null ? null : Math.round(own * 10) / 10.0);
                    field.setReadOnly(true);
                }
                fields.put(nutrient, field);
            }
            keep.addValueChangeListener(e -> updateSave());
            note.setPlaceholder(loc.getValue(NM_L.MSG_AI_DESCRIPTION_PLACEHOLDER));
            note.setAriaLabel(loc.getValue(NM_L.LABEL_AI_DESCRIPTION));
            note.setClearButtonVisible(true);
            note.setValueChangeMode(ValueChangeMode.LAZY);
            note.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_NOTE);
            note.addThemeVariants(TextFieldVariant.LUMO_SMALL);
            note.setMaxLength(FoodDescriptionService.MAX_LENGTH);
            String saved = null;
            try {
                saved = foodDescriptionService.describe(candidate.food());
            } catch (Exception e) {
                log.warn("The description of a food was not read", e);
            }
            savedNote = saved == null ? "" : saved;
            note.setValue(savedNote);
            note.addValueChangeListener(e -> {
                // described anew: Ask AI asks about it again
                asked = false;
                if (!working) {
                    setWorking(false);
                }
                updateSave();
            });
            reason.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_REASON);
            if (!candidate.writable()) {
                keep.setEnabled(false);
                reason.setText(loc.getValue(NM_L.MSG_ESTIMATE_SHARED));
            } else if (candidate.missing().contains(Nutrient.WATER) && candidate.waterByDifference() != null) {
                reason.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_ESTIMATE_WATER_BY_DIFFERENCE),
                        NutrientFormat.format(candidate.waterByDifference(), loc.getLocale())));
            }
        }

        /** Whether the description differs from the saved one. */
        boolean noteChanged() {
            return !note.getValue().strip().equals(savedNote);
        }

        /** The filled values the food lacks. */
        Map<Nutrient, Double> filled() {
            Map<Nutrient, Double> filled = new EnumMap<>(Nutrient.class);
            for (Nutrient nutrient : candidate.missing()) {
                Double value = fields.get(nutrient).getValue();
                if (value != null) {
                    filled.put(nutrient, value);
                }
            }
            return filled;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final Runnable onSaved;
    private final Grid<Row> grid = new Grid<>();
    private final Span status = new Span();
    private final Button ask = new Button();
    private final Button stop = new Button();
    private final Button save = new Button();
    private volatile boolean cancelled;
    private boolean working;

    /**
     * @param candidates the foods lacking values to show
     * @param onSaved    called after values were saved (the caller shows them)
     */
    public NutrientEstimateDialog(List<NutrientEstimateService.Candidate> candidates, Runnable onSaved) {
        this.onSaved = onSaved;
        setHeaderTitle(loc.getValue(NM_L.LABEL_ESTIMATE_VALUES));
        addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_DIALOG);
        setResizable(true);
        setDraggable(true);
        for (NutrientEstimateService.Candidate candidate : candidates) {
            rows.add(new Row(candidate));
        }
        Div intro = new Div(new Span(loc.getValue(rows.isEmpty() ? NM_L.MSG_ESTIMATE_NONE : NM_L.MSG_ESTIMATE_INTRO)));
        intro.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_INTRO);
        grid.addComponentColumn(row -> row.keep).setFlexGrow(0).setWidth("4em");
        // the food's name with its description for the AI under it
        grid.addComponentColumn(this::foodCell).setHeader(loc.getValue(NM_L.LABEL_FOOD)).setWidth("16em")
                .setFlexGrow(3).setResizable(true);
        for (Nutrient nutrient : NutrientEstimateService.ESTIMABLE) {
            // the header wraps: "Water per 100 g" is wider than the field
            Span header = new Span(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_ESTIMATE_PER_100_G),
                    loc.getValue(nutrient.getLabel())));
            header.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_HEADER);
            grid.addComponentColumn(row -> row.fields.get(nutrient)).setHeader(header)
                    .setFlexGrow(0).setWidth("9em").setResizable(true);
        }
        grid.addComponentColumn(row -> row.reason).setHeader(loc.getValue(NM_L.LABEL_ESTIMATE_REASON))
                .setWidth("16em").setFlexGrow(4).setResizable(true);
        grid.setItems(rows);
        grid.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_GRID);
        status.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_STATUS);
        add(intro, grid, status);

        ask.setText(loc.getValue(NM_L.LABEL_ASK_AI));
        ask.setIcon(VaadinIcon.MAGIC.create());
        ask.addClickListener(e -> askModel());
        ask.setEnabled(rows.stream().anyMatch(row -> row.candidate.writable()));
        stop.setText(loc.getValue(L.LABEL_STOP));
        stop.addClickListener(e -> cancelled = true);
        stop.setVisible(false);
        save.setText(loc.getValue(NM_L.LABEL_SAVE_CHECKED));
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        save.addClickListener(e -> saveChecked());
        save.setEnabled(false);
        Button close = new Button(loc.getValue(L.LABEL_CLOSE), e -> close());
        getFooter().add(ask, stop, close, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        addDialogCloseActionListener(e -> {
            cancelled = true;
            close();
        });
        addDetachListener(e -> cancelled = true);
    }

    /** The food's name over the field of its description for the AI. */
    private Div foodCell(Row row) {
        Food food = row.candidate.food();
        Span name = new Span(food.displayName(loc.getCurrentLanguage().code())
                + (food.isShared() ? " · " + food.getSource() : ""));
        Div cell = new Div(name, row.note);
        cell.addClassName(NomdCssStyles.NUTRIENT_ESTIMATE_FOOD);
        return cell;
    }

    /** Asks the model about the writable foods it was not asked about yet, a chunk at a time. */
    private void askModel() {
        AI ai;
        try {
            ai = assistantService.model(AssistantTask.NUTRIENTS);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        if (ai == null) {
            Notification.warning(loc.getValue(NM_L.ERROR_NO_MODEL));
            return;
        }
        List<Row> todo = rows.stream().filter(row -> row.candidate.writable() && !row.asked).toList();
        if (todo.isEmpty()) {
            return;
        }
        Map<Long, String> notes = new HashMap<>();
        for (Row row : todo) {
            if (!row.note.getValue().isBlank()) {
                notes.put(row.candidate.food().getId(), row.note.getValue().strip());
            }
        }
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        setWorking(true);
        status.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_ESTIMATE_PROGRESS), 0, todo.size()));
        Thread.ofVirtual().name("nutrient-estimate").start(() -> {
            int done = 0;
            int proposed = 0;
            try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                for (int start = 0; start < todo.size(); start += DiaryAssistantService.ESTIMATE_CHUNK) {
                    if (cancelled || ui.isClosing()) {
                        throw new CancellationException();
                    }
                    List<Row> chunk = todo.subList(start, Math.min(todo.size(),
                            start + DiaryAssistantService.ESTIMATE_CHUNK));
                    Map<Long, Map<Nutrient, DiaryAssistantService.Guess>> guesses = assistantService.estimateNutrients(
                            ai, chunk.stream().map(row -> row.candidate).toList(), notes, (name, arguments) -> { },
                            () -> cancelled || ui.isClosing());
                    done += chunk.size();
                    proposed += guesses.values().stream().mapToInt(Map::size).sum();
                    int doneNow = done;
                    onPage(ui, () -> {
                        for (Row row : chunk) {
                            show(row, guesses.get(row.candidate.food().getId()));
                        }
                        status.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_ESTIMATE_PROGRESS),
                                doneNow, todo.size()));
                    });
                }
                int proposedAll = proposed;
                int doneAll = done;
                onPage(ui, () -> status.setText(String.format(loc.getLocale(),
                        loc.getValue(NM_L.MSG_ESTIMATE_DONE), proposedAll, doneAll)));
            } catch (CancellationException e) {
                int proposedNow = proposed;
                int doneNow = done;
                onPage(ui, () -> status.setText(String.format(loc.getLocale(),
                        loc.getValue(NM_L.MSG_ESTIMATE_DONE), proposedNow, doneNow)));
            } catch (Exception e) {
                log.warn("Estimating values failed", e);
                String error = InferenceErrors.messageOf(loc, e);
                onPage(ui, () -> status.setText(loc.getValue(NM_L.ERROR_ESTIMATE_FAILED).formatted(error)));
            } finally {
                onPage(ui, () -> setWorking(false));
            }
        });
    }

    /** Fills the row with the model's guesses: the values, the row checked, what they rest on. */
    private void show(Row row, Map<Nutrient, DiaryAssistantService.Guess> guesses) {
        row.asked = true;
        if (guesses == null || guesses.isEmpty()) {
            row.reason.setText(loc.getValue(NM_L.MSG_ESTIMATE_NO_GUESS));
            grid.getDataProvider().refreshItem(row);
            return;
        }
        List<String> reasons = new ArrayList<>();
        guesses.forEach((nutrient, guess) -> {
            row.fields.get(nutrient).setValue(Math.round(guess.grams() * 10) / 10.0);
            if (!guess.reason().isBlank()) {
                reasons.add(loc.getValue(nutrient.getLabel()) + ": " + guess.reason());
            }
        });
        row.keep.setValue(true);
        row.reason.setText(String.join(" ", reasons));
        grid.getDataProvider().refreshItem(row);
    }

    /**
     * Saves the filled missing values of the checked rows as estimated by the AI, and the descriptions changed (the
     * user's own, of any row).
     */
    private void saveChecked() {
        Map<Food, Map<Nutrient, Double>> values = new LinkedHashMap<>();
        List<Row> described = rows.stream().filter(Row::noteChanged).toList();
        for (Row row : rows) {
            if (!row.candidate.writable() || !row.keep.getValue()) {
                continue;
            }
            Map<Nutrient, Double> filled = row.filled();
            for (Map.Entry<Nutrient, Double> value : filled.entrySet()) {
                if (NutrientEstimateService.check(value.getKey(), value.getValue(), row.candidate.values()) != null) {
                    row.fields.get(value.getKey()).setInvalid(true);
                    status.setText(String.format(loc.getLocale(), loc.getValue(NM_L.ERROR_ESTIMATE_OUT_OF_RANGE),
                            row.candidate.food().displayName(loc.getCurrentLanguage().code()),
                            loc.getValue(value.getKey().getLabel()),
                            NutrientFormat.format(NutrientEstimateService.max(value.getKey(),
                                    row.candidate.values()), loc.getLocale())));
                    return;
                }
                row.fields.get(value.getKey()).setInvalid(false);
            }
            if (!filled.isEmpty()) {
                values.put(row.candidate.food(), filled);
            }
        }
        if (values.isEmpty() && described.isEmpty()) {
            return;
        }
        try {
            for (Row row : described) {
                foodDescriptionService.setDescription(row.candidate.food(), row.note.getValue());
            }
            if (values.isEmpty()) {
                Notification.success(loc.getValue(NM_L.MSG_AI_DESCRIPTION_SAVED));
            } else {
                int recipes = estimateService.save(values);
                Notification.success(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_ESTIMATE_SAVED),
                        values.size(), recipes));
            }
            close();
            onSaved.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void updateSave() {
        save.setEnabled(!working && rows.stream().anyMatch(row -> row.noteChanged()
                || row.candidate.writable() && row.keep.getValue() && !row.filled().isEmpty()));
    }

    private void setWorking(boolean value) {
        working = value;
        if (value) {
            cancelled = false;
        }
        stop.setVisible(value);
        ask.setEnabled(!value && rows.stream().anyMatch(row -> row.candidate.writable() && !row.asked));
        updateSave();
    }

    /** Runs the change on the page while it is open. */
    private static void onPage(UI ui, Runnable change) {
        try {
            ui.access(() -> {
                change.run();
                UIPushGuard.push(ui);
            });
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }

    /** Whether the model is being asked. */
    public boolean isWorking() {
        return working;
    }

    /** For tests: Ask AI. */
    public void askForTest() {
        askModel();
    }

    /** For tests: the value in the food's field of the nutrient, {@code null} when empty. */
    public Double valueForTest(Food food, Nutrient nutrient) {
        for (Row row : rows) {
            if (row.candidate.food().getId().equals(food.getId())) {
                return row.fields.get(nutrient).getValue();
            }
        }
        return null;
    }

    /** For tests: types a value into the food's field of the nutrient, as the user does. */
    public void setValueForTest(Food food, Nutrient nutrient, Double value) {
        for (Row row : rows) {
            if (row.candidate.food().getId().equals(food.getId())) {
                row.fields.get(nutrient).setValue(value);
                row.keep.setValue(value != null);
            }
        }
    }

    /** For tests: types the description of the food, as the user does. */
    public void setNoteForTest(Food food, String text) {
        for (Row row : rows) {
            if (row.candidate.food().getId().equals(food.getId())) {
                row.note.setValue(text);
            }
        }
    }

    /** For tests: whether Ask AI can be clicked. */
    public boolean canAskForTest() {
        return ask.isEnabled();
    }

    /** For tests: the foods listed. */
    public List<Food> foodsForTest() {
        return rows.stream().map(row -> row.candidate.food()).toList();
    }

    /** For tests: the status line under the list. */
    public String statusForTest() {
        return status.getText();
    }

    /** For tests: Save checked. */
    public void saveForTest() {
        saveChecked();
    }
}
