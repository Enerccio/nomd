package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.exercise.Activity;
import com.github.enerccio.nomd.domain.exercise.ActivityCatalog;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.timepicker.TimePicker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Logs exercise on the day, or changes it: the activity (a family of the Compendium, searched by any word), its effort
 * (the family's variants, each with its MET value), the minutes and the start. The calories are computed from the
 * MET value and the user's weight of the day, shown as they are typed; a watch's number can be entered instead.
 */
@Configurable(preConstruction = true)
@Extendable
public class ExerciseDialog extends Dialog {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired
    private Localization loc;

    @Autowired
    private ActivityCatalog activityCatalog;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private BiometricService biometricService;

    private final LocalDate day;
    private final Exercise exercise;
    private final Runnable onSaved;
    private final ComboBox<ActivityCatalog.Family> family = new ComboBox<>();
    private final Select<Activity> effort = new Select<>();
    private final FormulaField minutes = new FormulaField();
    private final TimePicker time = new TimePicker();
    private final FormulaField energy = new FormulaField();
    private final Span estimate = new Span();
    private Double weight;

    /**
     * @param exercise the exercise to change, {@code null} for a new one
     */
    public ExerciseDialog(LocalDate day, Exercise exercise, Runnable onSaved) {
        this.day = day;
        this.exercise = exercise;
        this.onSaved = onSaved;
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "families", type = List.class),
                    @APILocals(name = "current", type = Activity.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "activity", type = Activity.class),
                    @APILocals(name = "none", type = Paragraph.class),
                    @APILocals(name = "first", type = Div.class),
                    @APILocals(name = "second", type = Div.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "cancel", type = Button.class)})
    private void create() {
        setHeaderTitle(loc.getValue(exercise == null ? NM_L.LABEL_ADD_EXERCISE : NM_L.LABEL_EDIT_EXERCISE));
        addClassNames(NomdCssStyles.DIARY_DIALOG, NomdCssStyles.EXERCISE_DIALOG);
        List<ActivityCatalog.Family> families;
        Activity current = null;
        try {
            families = activityCatalog.families();
            weight = biometricService.weightOn(day);
            current = exercise == null ? null : activityCatalog.find(exercise.getActivity());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            families = List.of();
        }
        family.setLabel(loc.getValue(NM_L.LABEL_ACTIVITY));
        // the names are shown (and found) in the user's language when an administrator translated them
        family.setItems((f, typed) -> activityCatalog.matches(f, typed, loc.getCurrentLanguage().code()), families);
        family.setItemLabelGenerator(f -> f.name().equals(f.heading())
                ? activityCatalog.translate(f.name(), loc.getCurrentLanguage().code())
                : activityCatalog.translate(f.name(), loc.getCurrentLanguage().code()) + " · " + activityCatalog.translate(f.heading(), loc.getCurrentLanguage().code()));
        family.setRenderer(new com.vaadin.flow.data.renderer.ComponentRenderer<>(this::familyItem));
        family.setClearButtonVisible(true);
        family.addClassName(NomdCssStyles.EXERCISE_ACTIVITY);
        effort.setLabel(loc.getValue(NM_L.LABEL_EFFORT));
        effort.setItemLabelGenerator(a -> a == null ? "" : activityCatalog.translate(a.variant(), loc.getCurrentLanguage().code()) + " · MET "
                + NutrientFormat.format(a.met(), loc.getLocale()));
        effort.addClassName(NomdCssStyles.EXERCISE_EFFORT);
        family.addValueChangeListener(e -> {
            ActivityCatalog.Family picked = e.getValue();
            effort.setItems(picked == null ? List.of() : picked.variants());
            effort.setEnabled(picked != null && picked.variants().size() > 1);
            if (picked != null && e.isFromClient()) {
                effort.setValue(picked.usual());
            }
            showEstimate();
        });
        effort.addValueChangeListener(e -> showEstimate());
        minutes.setLabel(loc.getValue(NM_L.LABEL_DURATION));
        minutes.setSuffixComponent(new Span("min"));
        minutes.setMin(1);
        minutes.setStepButtonsVisible(true);
        minutes.setValueChangeMode(com.vaadin.flow.data.value.ValueChangeMode.EAGER);
        minutes.addValueChangeListener(e -> showEstimate());
        time.setLabel(loc.getValue(NM_L.LABEL_TIME));
        time.setStep(Duration.ofMinutes(5));
        energy.setLabel(loc.getValue(NM_L.LABEL_CALORIES_FROM_WATCH));
        energy.setSuffixComponent(new Span("kcal"));
        energy.setMin(0);
        energy.setClearButtonVisible(true);
        estimate.addClassName(NomdCssStyles.EXERCISE_ESTIMATE);

        if (exercise == null) {
            minutes.setValue(30.0);
            time.setValue(LocalDate.now().equals(day) ? LocalTime.now().withSecond(0).withNano(0) : null);
        } else {
            minutes.setValue(exercise.getMinutes());
            time.setValue(exercise.getTime() == null ? null : LocalTime.parse(exercise.getTime(), HH_MM));
            // an energy that was entered stays entered; a computed one is computed again
            if (exercise.getWeight() == null) {
                energy.setValue(exercise.getEnergy());
            }
        }
        if (current != null) {
            Activity activity = current;
            families.stream().filter(f -> f.variants().contains(activity)).findFirst().ifPresent(f -> {
                family.setValue(f);
                effort.setValue(activity);
            });
        } else if (exercise != null) {
            family.setPlaceholder(exercise.getName());
        }
        if (families.isEmpty()) {
            Paragraph none = new Paragraph(loc.getValue(NM_L.MSG_NO_ACTIVITIES));
            none.addClassName(NomdCssStyles.PROFILE_HINT);
            add(none);
        }
        Div first = new Div(family, effort);
        first.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        Div second = new Div(minutes, time, energy);
        second.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        add(first, second, estimate);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        showEstimate();
        if (exercise == null) {
            family.focus();
        }
    }

    /** A family in the list: its name, heading and how many efforts it has. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "f", type = ActivityCatalog.Family.class)},
            locals = {@APILocals(name = "name", type = Span.class),
                    @APILocals(name = "detail", type = Span.class),
                    @APILocals(name = "item", type = Div.class)})
    private Div familyItem(ActivityCatalog.Family f) {
        Span name = new Span(activityCatalog.translate(f.name(), loc.getCurrentLanguage().code()));
        Span detail = new Span(activityCatalog.translate(f.heading(), loc.getCurrentLanguage().code()) + (f.variants().size() > 1
                ? " · " + String.format(loc.getLocale(), loc.getValue(NM_L.MSG_EXERCISE_VARIANTS), f.variants().size())
                : ""));
        detail.addClassName(NomdCssStyles.EXERCISE_ITEM_DETAIL);
        Div item = new Div(name, detail);
        item.addClassName(NomdCssStyles.EXERCISE_ITEM);
        return item;
    }

    /** The calories the activity burns with the weight of the day, as it is typed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "activity", type = Activity.class)})
    private void showEstimate() {
        Activity activity = effort.getValue();
        if (activity == null || minutes.getValue() == null) {
            estimate.setText("");
            return;
        }
        if (weight == null) {
            estimate.setText(loc.getValue(NM_L.MSG_EXERCISE_NO_WEIGHT));
            return;
        }
        double kcal = Activity.netEnergy(activity.met(), weight, minutes.getValue());
        estimate.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_EXERCISE_ESTIMATE),
                NutrientFormat.format((double) Math.round(kcal), loc.getLocale()),
                NutrientFormat.format(activity.met(), loc.getLocale()), NutrientFormat.format(weight, loc.getLocale())));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "activity", type = Activity.class),
                    @APILocals(name = "start", type = String.class),
                    @APILocals(name = "e", type = ExerciseService.NoWeightException.class),
                    @APILocals(name = "e", type = DiaryEntryService.DayCompletedException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        Activity activity = effort.getValue();
        if (activity == null && (exercise == null || exercise.getActivity() != null || family.getValue() != null)) {
            Notification.warning(loc.getValue(NM_L.ERROR_PICK_ACTIVITY));
            return;
        }
        if (minutes.getValue() == null || minutes.getValue() <= 0) {
            minutes.setInvalid(true);
            return;
        }
        String start = time.getValue() == null ? null : time.getValue().format(HH_MM);
        try {
            if (exercise == null) {
                exerciseService.log(day, activity.code(), minutes.getValue(), start, energy.getValue());
            } else {
                exerciseService.change(exercise, activity == null ? null : activity.code(), minutes.getValue(), start,
                        energy.getValue());
            }
            close();
            onSaved.run();
        } catch (ExerciseService.NoWeightException e) {
            Notification.warning(loc.getValue(NM_L.ERROR_NO_WEIGHT));
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(loc.getValue(NM_L.MSG_DAY_COMPLETED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
