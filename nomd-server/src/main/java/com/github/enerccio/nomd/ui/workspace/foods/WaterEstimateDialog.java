package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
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
import com.vaadin.flow.component.textfield.NumberField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

/**
 * The foods without a water value (of a day, a food or recipe, or the whole diary): the language model proposes the
 * water of each (Ask AI, a few foods per request, stoppable), with what it rests on and the estimate by difference
 * beside it; the user corrects the numbers and saves the checked ones, which are kept as estimated by the AI.
 */
@Configurable(preConstruction = true)
public class WaterEstimateDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(WaterEstimateDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private WaterEstimateService waterEstimateService;

    @Autowired
    private DiaryAssistantService assistantService;

    /** A food of the list with its fields. */
    private final class Row {
        final WaterEstimateService.Candidate candidate;
        final Checkbox keep = new Checkbox();
        final NumberField water = new NumberField();
        final Span reason = new Span();
        boolean asked;

        Row(WaterEstimateService.Candidate candidate) {
            this.candidate = candidate;
            water.setMin(0);
            water.setMax(100);
            water.setStep(0.1);
            water.setSuffixComponent(new Span("g"));
            water.addClassName(NomdCssStyles.WATER_ESTIMATE_FIELD);
            water.setAriaLabel(loc.getValue(NM_L.LABEL_WATER_PER_100_G));
            water.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    keep.setValue(e.getValue() != null);
                }
                updateSave();
            });
            keep.addValueChangeListener(e -> updateSave());
            reason.addClassName(NomdCssStyles.WATER_ESTIMATE_REASON);
            if (!candidate.writable()) {
                keep.setEnabled(false);
                water.setEnabled(false);
                reason.setText(loc.getValue(NM_L.MSG_WATER_ESTIMATE_SHARED));
            }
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
     * @param candidates the foods without water to show
     * @param onSaved    called after values were saved (the diary shows them)
     */
    public WaterEstimateDialog(List<WaterEstimateService.Candidate> candidates, Runnable onSaved) {
        this.onSaved = onSaved;
        setHeaderTitle(loc.getValue(NM_L.LABEL_ESTIMATE_WATER));
        addClassName(NomdCssStyles.WATER_ESTIMATE_DIALOG);
        setResizable(true);
        setDraggable(true);
        for (WaterEstimateService.Candidate candidate : candidates) {
            rows.add(new Row(candidate));
        }
        Div intro = new Div(new Span(loc.getValue(rows.isEmpty() ? NM_L.MSG_WATER_ESTIMATE_NONE
                : NM_L.MSG_WATER_ESTIMATE_INTRO)));
        intro.addClassName(NomdCssStyles.WATER_ESTIMATE_INTRO);
        grid.addComponentColumn(row -> row.keep).setFlexGrow(0).setWidth("4em");
        grid.addColumn(row -> row.candidate.food().displayName(loc.getCurrentLanguage().code())
                        + (row.candidate.food().isShared() ? " · " + row.candidate.food().getSource() : ""))
                .setHeader(loc.getValue(NM_L.LABEL_FOOD)).setFlexGrow(3).setResizable(true);
        grid.addColumn(row -> row.candidate.byDifference() == null ? "–"
                        : NutrientFormat.format(row.candidate.byDifference(), "g", loc.getLocale()))
                .setHeader(loc.getValue(NM_L.LABEL_WATER_BY_DIFFERENCE)).setFlexGrow(0).setWidth("9em");
        grid.addComponentColumn(row -> row.water).setHeader(loc.getValue(NM_L.LABEL_WATER_PER_100_G))
                .setFlexGrow(0).setWidth("10em");
        grid.addComponentColumn(row -> row.reason).setHeader(loc.getValue(NM_L.LABEL_WATER_REASON)).setFlexGrow(4);
        grid.setItems(rows);
        grid.addClassName(NomdCssStyles.WATER_ESTIMATE_GRID);
        status.addClassName(NomdCssStyles.WATER_ESTIMATE_STATUS);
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
        addDialogCloseActionListener(e -> {
            cancelled = true;
            close();
        });
        addDetachListener(e -> cancelled = true);
    }

    /** Asks the model about the writable foods it was not asked about yet, a chunk at a time. */
    private void askModel() {
        AI ai;
        try {
            ai = assistantService.model();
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
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        setWorking(true);
        status.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_WATER_ESTIMATE_PROGRESS), 0, todo.size()));
        Thread.ofVirtual().name("water-estimate").start(() -> {
            int done = 0;
            int proposed = 0;
            try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                for (int start = 0; start < todo.size(); start += DiaryAssistantService.WATER_CHUNK) {
                    if (cancelled || ui.isClosing()) {
                        throw new CancellationException();
                    }
                    List<Row> chunk = todo.subList(start, Math.min(todo.size(), start + DiaryAssistantService.WATER_CHUNK));
                    List<Food> foods = chunk.stream().map(row -> row.candidate.food()).toList();
                    Map<Long, DiaryAssistantService.WaterGuess> guesses = assistantService.estimateWater(ai, foods,
                            (name, arguments) -> { }, () -> cancelled || ui.isClosing());
                    done += chunk.size();
                    proposed += guesses.size();
                    int doneNow = done;
                    onPage(ui, () -> {
                        for (Row row : chunk) {
                            row.asked = true;
                            DiaryAssistantService.WaterGuess guess = guesses.get(row.candidate.food().getId());
                            if (guess != null) {
                                row.water.setValue(Math.round(guess.grams() * 10) / 10.0);
                                row.keep.setValue(true);
                                row.reason.setText(guess.reason());
                            } else {
                                row.reason.setText(loc.getValue(NM_L.MSG_WATER_ESTIMATE_NO_GUESS));
                            }
                            grid.getDataProvider().refreshItem(row);
                        }
                        status.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_WATER_ESTIMATE_PROGRESS),
                                doneNow, todo.size()));
                    });
                }
                int proposedAll = proposed;
                int doneAll = done;
                onPage(ui, () -> status.setText(String.format(loc.getLocale(),
                        loc.getValue(NM_L.MSG_WATER_ESTIMATE_DONE), proposedAll, doneAll)));
            } catch (CancellationException e) {
                int proposedNow = proposed;
                int doneNow = done;
                onPage(ui, () -> status.setText(String.format(loc.getLocale(),
                        loc.getValue(NM_L.MSG_WATER_ESTIMATE_DONE), proposedNow, doneNow)));
            } catch (Exception e) {
                log.warn("Estimating water failed", e);
                String error = InferenceErrors.messageOf(loc, e);
                onPage(ui, () -> status.setText(loc.getValue(NM_L.ERROR_WATER_ESTIMATE_FAILED).formatted(error)));
            } finally {
                onPage(ui, () -> setWorking(false));
            }
        });
    }

    /** Saves the checked values as estimated by the AI. */
    private void saveChecked() {
        Map<Food, Double> water = new LinkedHashMap<>();
        for (Row row : rows) {
            if (!row.candidate.writable() || !row.keep.getValue()) {
                continue;
            }
            Double value = row.water.getValue();
            if (value == null || value < 0 || value > 100) {
                row.water.setInvalid(true);
                return;
            }
            water.put(row.candidate.food(), value);
        }
        if (water.isEmpty()) {
            return;
        }
        try {
            int recipes = waterEstimateService.save(water);
            Notification.success(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_WATER_ESTIMATE_SAVED),
                    water.size(), recipes));
            close();
            onSaved.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void updateSave() {
        save.setEnabled(!working && rows.stream().anyMatch(row -> row.candidate.writable() && row.keep.getValue()
                && row.water.getValue() != null));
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

    /** For tests: the water in the food's field, {@code null} when empty. */
    public Double waterForTest(Food food) {
        for (Row row : rows) {
            if (row.candidate.food().getId().equals(food.getId())) {
                return row.water.getValue();
            }
        }
        return null;
    }

    /** For tests: the foods listed. */
    public List<Food> foodsForTest() {
        return rows.stream().map(row -> row.candidate.food()).toList();
    }

    /** For tests: Save checked. */
    public void saveForTest() {
        saveChecked();
    }
}
