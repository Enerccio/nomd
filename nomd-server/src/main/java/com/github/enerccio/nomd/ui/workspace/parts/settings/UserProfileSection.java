package com.github.enerccio.nomd.ui.workspace.parts.settings;

import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.ChartJs;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.Countries;
import com.github.enerccio.nomd.domain.collections.Sex;
import com.github.enerccio.nomd.domain.collections.WeightUnit;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.HeightField;
import com.github.enerccio.nomd.ui.components.WeightField;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.github.enerccio.nomd.ui.components.FormulaField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The "User" section of the general settings: age, sex, height, the units, the latest weight and body fat (read only,
 * entered with a dialog), the target weight, the basal rate equation, the total daily energy and the daily calorie
 * limit, manual or automatic. While it is edited it shows what {@link EnergyProfileService#preview} computes: the
 * rates, the limit, the day the target weight is reached, the weight chart with the way to the target and the basal
 * rate of every equation. {@link #apply()} writes the fields into the settings; the settings part saves them.
 */
@Configurable
@Extendable
public class UserProfileSection {

    /** How far back the weight chart goes. */
    private static final int HISTORY_DAYS = 365;

    /** The longest way to the target the chart draws. */
    private static final int MAX_PROJECTION_DAYS = 3 * 365;

    // the reference categorical palette, dark-surface steps (blue, orange) and a neutral for the target
    private static final String SERIES_1 = "#3987e5";
    private static final String SERIES_2 = "#d95926";
    private static final String NEUTRAL = "#8a8986";

    @Autowired
    private Localization loc;

    @Autowired
    private EnergyProfileService energyProfileService;

    private final Div layout = new Div();

    private IntegerField age;
    private ComboBox<Sex> sex;
    private ComboBox<String> country;
    private HeightField height;
    private Span weightValue;
    private Span bodyFatValue;
    private WeightField targetWeight;
    private WeightField leanMass;
    private Select<BmrFormula> formula;
    private FormulaField customBmr;
    private Checkbox computeTdee;
    private Select<ActivityLevel> activityLevel;
    private Checkbox exerciseNotBudgeted;
    private Span exerciseHint;
    private FormulaField limit;
    private Checkbox automatic;
    private Span automaticHint;
    private FormulaField change;
    private Span bmrValue;
    private Span tdeeValue;
    private Span limitValue;
    private Span targetValue;
    private ChartJs weightChart;
    private ChartJs bmrChart;

    private UserSetting setting;
    private EnergyProfileService.Profile profile;
    // the unit the weight fields show, to convert them when it changes
    private WeightUnit shownWeightUnit = WeightUnit.KG;
    // true while load() fills the fields
    private boolean loading;

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "enterWeight", type = Button.class),
                    @APILocals(name = "weightRow", type = Div.class),
                    @APILocals(name = "bodyFatRow", type = Div.class),
                    @APILocals(name = "body", type = FormLayout.class),
                    @APILocals(name = "energy", type = FormLayout.class),
                    @APILocals(name = "summary", type = Div.class),
                    @APILocals(name = "charts", type = Div.class)})
    public Component create() {
        layout.addClassName(NomdCssStyles.PROFILE_SECTION);

        age = new IntegerField(loc.getValue(NM_L.LABEL_AGE));
        age.setMin(1);
        age.setMax(120);
        age.addValueChangeListener(e -> changed());
        sex = new ComboBox<>(loc.getValue(NM_L.LABEL_SEX), Sex.values());
        sex.setItemLabelGenerator(value -> loc.getValue(value.getLabel()));
        sex.addValueChangeListener(e -> changed());

        height = new HeightField(loc.getValue(NM_L.LABEL_HEIGHT), unit -> loc.getValue(unit.getLabel()),
                loc.getValue(NM_L.LABEL_HEIGHT_FEET), loc.getValue(NM_L.LABEL_HEIGHT_INCHES));
        height.addValueChangeListener(e -> changed());

        weightValue = new Span();
        Button enterWeight = new Button(loc.getValue(NM_L.LABEL_ENTER_WEIGHT), e -> openWeightDialog());
        Div weightRow = valueRow(loc.getValue(NM_L.LABEL_WEIGHT), weightValue, enterWeight);
        bodyFatValue = new Span();
        Div bodyFatRow = valueRow(loc.getValue(NM_L.LABEL_BODY_FAT), bodyFatValue, null);

        targetWeight = new WeightField(loc.getValue(NM_L.LABEL_TARGET_WEIGHT), unit -> loc.getValue(unit.getLabel()));
        targetWeight.addValueChangeListener(e -> changed());
        targetWeight.setUnitListener(unit -> weightUnitChanged());
        leanMass = new WeightField(loc.getValue(NM_L.LABEL_LEAN_BODY_MASS), unit -> loc.getValue(unit.getLabel()));
        leanMass.setHelperText(loc.getValue(NM_L.MSG_HINT_LEAN_BODY_MASS));
        leanMass.addValueChangeListener(e -> changed());
        // one weight unit: the two fields show the same
        leanMass.setUnitListener(unit -> targetWeight.setUnit(unit));

        country = new ComboBox<>(loc.getValue(NM_L.LABEL_COUNTRY), Countries.codes(loc.getLocale()));
        country.setItemLabelGenerator(code -> Countries.name(code, loc.getLocale()));
        country.setClearButtonVisible(true);
        country.setHelperText(loc.getValue(NM_L.MSG_COUNTRY_HINT));
        country.addValueChangeListener(e -> changed());

        FormLayout body = compactForm();
        body.add(age, sex, height, weightRow, bodyFatRow, targetWeight, leanMass, country);

        formula = new Select<>();
        formula.setLabel(loc.getValue(NM_L.LABEL_BMR_FORMULA));
        formula.setItems(BmrFormula.values());
        formula.setItemLabelGenerator(this::formulaLabel);
        formula.addValueChangeListener(e -> changed());
        customBmr = new FormulaField(loc.getValue(NM_L.LABEL_CUSTOM_BMR));
        customBmr.setMin(1);
        customBmr.setSuffixComponent(new Span("kcal"));
        customBmr.addValueChangeListener(e -> changed());

        computeTdee = new Checkbox(loc.getValue(NM_L.LABEL_COMPUTE_TDEE));
        computeTdee.addValueChangeListener(e -> changed());
        activityLevel = new Select<>();
        activityLevel.setLabel(loc.getValue(NM_L.LABEL_ACTIVITY_LEVEL));
        activityLevel.setItems(ActivityLevel.values());
        activityLevel.setItemLabelGenerator(level -> loc.getValue(level.getLabel()) + " (×" + level.getFactor() + ")");
        activityLevel.addValueChangeListener(e -> changed());
        exerciseNotBudgeted = new Checkbox(loc.getValue(NM_L.LABEL_EXERCISE_NOT_BUDGETED));
        exerciseNotBudgeted.addValueChangeListener(e -> changed());
        exerciseHint = hint();

        limit = new FormulaField(loc.getValue(NM_L.LABEL_DAILY_CALORIE_LIMIT));
        limit.setMin(1);
        limit.setSuffixComponent(new Span("kcal"));
        limit.addValueChangeListener(e -> changed());
        automatic = new Checkbox(loc.getValue(L.LABEL_AUTOMATIC));
        automatic.addValueChangeListener(e -> changed());
        automaticHint = hint();
        change = new FormulaField();
        change.setMin(EnergyProfileService.MIN_CHANGE);
        change.setStep(50);
        change.setStepButtonsVisible(true);
        change.setSuffixComponent(new Span("kcal"));
        change.addValueChangeListener(e -> changed());

        FormLayout energy = compactForm();
        energy.add(formula, customBmr, computeTdee, activityLevel, exerciseNotBudgeted, exerciseHint, automatic, limit, change,
                automaticHint);

        bmrValue = new Span();
        tdeeValue = new Span();
        limitValue = new Span();
        targetValue = new Span();
        Div summary = new Div(valueRow(loc.getValue(NM_L.LABEL_BMR), bmrValue, null),
                valueRow(loc.getValue(NM_L.LABEL_TDEE), tdeeValue, null),
                valueRow(loc.getValue(NM_L.LABEL_DAILY_CALORIE_LIMIT), limitValue, null),
                valueRow(loc.getValue(NM_L.LABEL_TARGET_DAY), targetValue, null));
        summary.addClassName(NomdCssStyles.PROFILE_SUMMARY);

        weightChart = new ChartJs();
        weightChart.setHeight("260px");
        bmrChart = new ChartJs();
        bmrChart.setHeight("260px");
        Div charts = new Div(weightChart, bmrChart);
        charts.addClassName(NomdCssStyles.PROFILE_CHARTS);

        layout.add(new H3(loc.getValue(L.LABEL_USER)), body, new H4(loc.getValue(NM_L.LABEL_ENERGY)), energy, summary, charts);
        return layout;
    }

    /** A label, a value and an optional button on one line, for what is shown but not edited here. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "label", type = String.class),
                    @APIParameter(name = "value", type = Span.class),
                    @APIParameter(name = "button", type = Button.class)},
            locals = {@APILocals(name = "caption", type = Span.class),
                    @APILocals(name = "row", type = Div.class)})
    protected Div valueRow(String label, Span value, Button button) {
        Span caption = new Span(label);
        caption.addClassName(NomdCssStyles.PROFILE_VALUE_LABEL);
        value.addClassName(NomdCssStyles.PROFILE_VALUE);
        Div row = new Div(caption, value);
        if (button != null) {
            row.add(button);
        }
        row.addClassName(NomdCssStyles.PROFILE_VALUE_ROW);
        return row;
    }

    /** A form of up to three columns. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = FormLayout.class),
            locals = {@APILocals(name = "form", type = FormLayout.class)})
    private FormLayout compactForm() {
        FormLayout form = new FormLayout();
        form.addClassName(NomdCssStyles.PROFILE_FORM);
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("30em", 2),
                new FormLayout.ResponsiveStep("52em", 3));
        return form;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Span.class),
            locals = {@APILocals(name = "span", type = Span.class)})
    private Span hint() {
        Span span = new Span();
        span.addClassName(NomdCssStyles.PROFILE_HINT);
        return span;
    }

    /** Fills the fields from the settings (the settings part's refresh). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "setting", type = UserSetting.class)},
            locals = {@APILocals(name = "saved", type = EnergyProfileService.Profile.class),
                    @APILocals(name = "e", type = Exception.class)})
    public void load(UserSetting setting) {
        this.setting = setting;
        loading = true;
        try {
            EnergyProfileService.Profile saved = energyProfileService.profile();
            shownWeightUnit = setting.getWeightUnit();
            age.setValue(setting.getAge(LocalDate.now()));
            sex.setValue(setting.getSex());
            country.setValue(setting.getCountry());
            height.setUnit(setting.getHeightUnit());
            height.setValue(setting.getHeight());
            targetWeight.setUnit(setting.getWeightUnit());
            targetWeight.setValue(setting.getTargetWeight());
            leanMass.setUnit(setting.getWeightUnit());
            leanMass.setValue(setting.getLeanMass());
            formula.setValue(setting.getBmrFormula());
            customBmr.setValue(setting.getCustomBmr());
            computeTdee.setValue(setting.isComputeTdee());
            activityLevel.setValue(setting.getActivityLevel());
            exerciseNotBudgeted.setValue(setting.isExerciseNotBudgeted());
            automatic.setValue(setting.isAutomaticCalories());
            change.setValue(setting.getCalorieChange() != null ? setting.getCalorieChange() : EnergyProfileService.DEFAULT_CHANGE);
            // the budget in force, also when it is computed: turning automatic off (or a body that no longer allows it) keeps it
            limit.setValue(saved.limit() == null ? null : (double) Math.round(saved.limit()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        } finally {
            loading = false;
        }
        changed();
    }

    /** Writes the fields into the settings given to {@link #load}. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "today", type = LocalDate.class)})
    public void apply() {
        if (setting == null) {
            return;
        }
        LocalDate today = LocalDate.now();
        if (age.getValue() == null) {
            setting.setAge(null, today);
        } else if (!age.getValue().equals(setting.getAge(today))) {
            setting.setAge(age.getValue(), today);
        }
        setting.setSex(sex.getValue());
        setting.setCountry(country.getValue());
        setting.setHeight(height.getValue());
        setting.setWeightUnit(targetWeight.getUnit());
        setting.setHeightUnit(height.getUnit());
        setting.setTargetWeight(targetWeight.getValue());
        setting.setLeanMass(leanMass.getValue());
        setting.setBmrFormula(formula.getValue());
        setting.setCustomBmr(customBmr.getValue());
        setting.setComputeTdee(computeTdee.getValue());
        setting.setActivityLevel(activityLevel.getValue());
        setting.setExerciseNotBudgeted(exerciseNotBudgeted.getValue());
        // kept while the daily energy is unknown (the box is disabled then): the limit typed in holds meanwhile
        setting.setAutomaticCalories(automatic.getValue());
        setting.setCalorieChange(change.getValue());
    }

    /** The limit typed in, kcal: what a manual limit saves. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class))
    public Double getManualLimit() {
        return limit.getValue();
    }

    /** Applies the fields and shows what they compute to. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void changed() {
        if (loading || setting == null) {
            return;
        }
        apply();
        try {
            profile = energyProfileService.preview(setting, limit.getValue());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        show();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "unit", type = String.class),
                    @APILocals(name = "selected", type = BmrFormula.class)})
    private void show() {
        loading = true;
        try {
            String unit = loc.getValue(shownWeightUnit.getLabel());

            weightValue.setText(profile.weight() == null ? loc.getValue(NM_L.MSG_NO_WEIGHT)
                    : loc.getValue(NM_L.MSG_MEASURED_ON).formatted(number(toShown(profile.weight().getValue()), 1) + " " + unit,
                    date(profile.weight().getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalDate())));
            bodyFatValue.setText(profile.bodyFat() == null ? loc.getValue(NM_L.MSG_NO_BODY_FAT)
                    : loc.getValue(NM_L.MSG_MEASURED_ON).formatted(number(profile.bodyFat().getValue(), 1) + " %",
                    date(profile.bodyFat().getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalDate())));

            // the equations that need body fat can't be picked without it
            BmrFormula selected = formula.getValue();
            formula.setItemEnabledProvider(item -> !item.needsBodyFat() || profile.bodyFat() != null || item == selected);
            formula.setItemLabelGenerator(this::formulaLabel);
            customBmr.setVisible(selected == BmrFormula.CUSTOM);
            activityLevel.setVisible(computeTdee.getValue());
            // a TDEE above sedentary counts the exercise; on top of the BMR or a sedentary TDEE it is extra
            exerciseNotBudgeted.setVisible(!EnergyProfileService.exerciseInDailyEnergy(profile.setting()));
            exerciseHint.setText(loc.getValue(EnergyProfileService.exerciseInDailyEnergy(profile.setting())
                    ? NM_L.MSG_EXERCISE_IN_TDEE
                    : exerciseNotBudgeted.getValue() ? NM_L.MSG_EXERCISE_EXTRA : NM_L.MSG_EXERCISE_ADDED));

            automatic.setEnabled(profile.automaticPossible());
            boolean auto = automatic.getValue() && profile.automaticPossible();
            automaticHint.setText(profile.automaticPossible() ? "" : loc.getValue(NM_L.MSG_AUTOMATIC_NEEDS));
            automaticHint.setVisible(!profile.automaticPossible());
            limit.setVisible(!auto);
            change.setVisible(auto);
            change.setLabel(loc.getValue(profile.gaining() ? NM_L.LABEL_DESIRED_SURPLUS : NM_L.LABEL_DESIRED_DEFICIT));
            if (profile.dailyEnergy() != null) {
                change.setMax(Math.max(EnergyProfileService.MIN_CHANGE, Math.floor(profile.dailyEnergy())));
            }

            bmrValue.setText(kcal(profile.bmr()));
            tdeeValue.setText(profile.tdee() == null || !computeTdee.getValue() ? "–" : kcal(profile.tdee()));
            limitValue.setText(kcal(profile.limit()));
            targetValue.setText(targetText());
        } finally {
            loading = false;
        }
        drawWeightChart();
        drawBmrChart();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    private String targetText() {
        if (profile.setting().getTargetWeight() == null || profile.weight() == null) {
            return "–";
        }
        if (profile.balance() == null) {
            return "–";
        }
        if (profile.daysToTarget() == null) {
            return loc.getValue(NM_L.MSG_TARGET_UNREACHABLE);
        }
        if (profile.daysToTarget() == 0) {
            return loc.getValue(NM_L.MSG_TARGET_REACHED);
        }
        return loc.getValue(NM_L.MSG_TARGET_DAY).formatted(date(profile.targetDay()), profile.daysToTarget());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "item", type = BmrFormula.class)},
            locals = {@APILocals(name = "label", type = String.class),
                    @APILocals(name = "value", type = Double.class)})
    private String formulaLabel(BmrFormula item) {
        String label = loc.getValue(item.getLabel());
        if (profile == null) {
            return label;
        }
        Double value = item.isEquation() ? profile.equations().get(item) : null;
        if (value != null) {
            return label + " – " + kcal(value);
        }
        if (item.needsBodyFat() && profile.bodyFat() == null) {
            return label + " (" + loc.getValue(NM_L.MSG_NEEDS_BODY_FAT) + ")";
        }
        return label;
    }

    /** The weights of the last year, the way to the target weight at the limit, and the target. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "weights", type = List.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "today", type = LocalDate.class),
                    @APILocals(name = "first", type = LocalDate.class),
                    @APILocals(name = "last", type = LocalDate.class),
                    @APILocals(name = "toTarget", type = Long.class),
                    @APILocals(name = "goal", type = Double.class),
                    @APILocals(name = "labels", type = JsonArray.class),
                    @APILocals(name = "history", type = JsonArray.class),
                    @APILocals(name = "projection", type = JsonArray.class),
                    @APILocals(name = "target", type = JsonArray.class),
                    @APILocals(name = "week", type = LocalDate.class),
                    @APILocals(name = "end", type = LocalDate.class),
                    @APILocals(name = "latest", type = Double.class),
                    @APILocals(name = "datasets", type = JsonArray.class)})
    private void drawWeightChart() {
        List<Biometric> weights;
        try {
            weights = energyProfileService.weights(LocalDate.now().minusDays(HISTORY_DAYS));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        // one point a week, so that the axis is time: the last weight of each week, then the way to the target
        LocalDate today = LocalDate.now();
        LocalDate first = weights.isEmpty() ? today : day(weights.getFirst());
        LocalDate last = today;
        Long toTarget = profile.daysToTarget();
        boolean projected = toTarget != null && toTarget > 0 && profile.weight() != null;
        if (projected) {
            last = today.plusDays(Math.min(toTarget, MAX_PROJECTION_DAYS));
        }
        Double goal = toShown(profile.setting().getTargetWeight());
        JsonArray labels = new JsonArray();
        JsonArray history = new JsonArray();
        JsonArray projection = new JsonArray();
        JsonArray target = new JsonArray();
        int next = 0;
        for (LocalDate week = first; !week.isAfter(last.plusDays(6)); week = week.plusDays(7)) {
            LocalDate end = week.plusDays(7);
            Double latest = null;
            while (next < weights.size() && day(weights.get(next)).isBefore(end)) {
                latest = toShown(weights.get(next++).getValue());
            }
            labels.add(date(week));
            history.add(latest == null ? JsonNull.INSTANCE : new JsonPrimitive(round(latest)));
            // from the last weigh-in the way is flat (the weight the profile assumes) until today, then it slopes
            if (projected && !end.minusDays(1).isBefore(day(profile.weight()))) {
                double start = toShown(profile.weight().getValue());
                long d = Math.max(0, ChronoUnit.DAYS.between(today, end.minusDays(1)));
                double share = Math.min(1.0, (double) d / toTarget);
                projection.add(round(start + (goal - start) * share));
            } else {
                projection.add(JsonNull.INSTANCE);
            }
            target.add(goal == null ? JsonNull.INSTANCE : new JsonPrimitive(round(goal)));
        }

        JsonArray datasets = new JsonArray();
        datasets.add(lineDataset(loc.getValue(NM_L.LABEL_WEIGHT), history, SERIES_1, false));
        datasets.add(lineDataset(loc.getValue(NM_L.LABEL_PROJECTION), projection, SERIES_2, true));
        if (goal != null) {
            datasets.add(lineDataset(loc.getValue(NM_L.LABEL_TARGET_WEIGHT), target, NEUTRAL, true));
        }
        weightChart.setChartConfig(chart("line", labels, datasets,
                loc.getValue(NM_L.LABEL_WEIGHT_CHART) + " (" + loc.getValue(shownWeightUnit.getLabel()) + ")", true).toString());
    }

    /** The basal rate by every equation that can be computed, the chosen one marked. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "labels", type = JsonArray.class),
                    @APILocals(name = "values", type = JsonArray.class),
                    @APILocals(name = "colors", type = JsonArray.class),
                    @APILocals(name = "entry", type = Map.Entry.class),
                    @APILocals(name = "dataset", type = JsonObject.class),
                    @APILocals(name = "datasets", type = JsonArray.class)})
    private void drawBmrChart() {
        JsonArray labels = new JsonArray();
        JsonArray values = new JsonArray();
        JsonArray colors = new JsonArray();
        for (Map.Entry<BmrFormula, Double> entry : profile.equations().entrySet()) {
            labels.add(loc.getValue(entry.getKey().getLabel()));
            values.add(Math.round(entry.getValue()));
            colors.add(entry.getKey() == formula.getValue() ? SERIES_2 : SERIES_1);
        }
        JsonObject dataset = new JsonObject();
        dataset.addProperty("label", loc.getValue(NM_L.LABEL_BMR));
        dataset.add("data", values);
        dataset.add("backgroundColor", colors);
        dataset.addProperty("borderRadius", 4);
        dataset.addProperty("maxBarThickness", 28);
        JsonArray datasets = new JsonArray();
        datasets.add(dataset);
        bmrChart.setChartConfig(chart("bar", labels, datasets, loc.getValue(NM_L.LABEL_BMR_CHART), false).toString());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = JsonObject.class),
            parameters = {@APIParameter(name = "label", type = String.class),
                    @APIParameter(name = "data", type = JsonArray.class),
                    @APIParameter(name = "color", type = String.class),
                    @APIParameter(name = "dashed", type = boolean.class)},
            locals = {@APILocals(name = "dataset", type = JsonObject.class),
                    @APILocals(name = "dash", type = JsonArray.class)})
    private JsonObject lineDataset(String label, JsonArray data, String color, boolean dashed) {
        JsonObject dataset = new JsonObject();
        dataset.addProperty("label", label);
        dataset.add("data", data);
        dataset.addProperty("borderColor", color);
        dataset.addProperty("backgroundColor", color);
        dataset.addProperty("borderWidth", 2);
        dataset.addProperty("pointRadius", 0);
        dataset.addProperty("pointHitRadius", 8);
        dataset.addProperty("spanGaps", true);
        dataset.addProperty("tension", 0.2);
        if (dashed) {
            JsonArray dash = new JsonArray();
            dash.add(6);
            dash.add(4);
            dataset.add("borderDash", dash);
        }
        return dataset;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = JsonObject.class),
            parameters = {@APIParameter(name = "type", type = String.class),
                    @APIParameter(name = "labels", type = JsonArray.class),
                    @APIParameter(name = "datasets", type = JsonArray.class),
                    @APIParameter(name = "title", type = String.class),
                    @APIParameter(name = "legend", type = boolean.class)},
            locals = {@APILocals(name = "data", type = JsonObject.class),
                    @APILocals(name = "titleOptions", type = JsonObject.class),
                    @APILocals(name = "legendOptions", type = JsonObject.class),
                    @APILocals(name = "plugins", type = JsonObject.class),
                    @APILocals(name = "interaction", type = JsonObject.class),
                    @APILocals(name = "ticks", type = JsonObject.class),
                    @APILocals(name = "x", type = JsonObject.class),
                    @APILocals(name = "scales", type = JsonObject.class),
                    @APILocals(name = "options", type = JsonObject.class),
                    @APILocals(name = "config", type = JsonObject.class)})
    private JsonObject chart(String type, JsonArray labels, JsonArray datasets, String title, boolean legend) {
        JsonObject data = new JsonObject();
        data.add("labels", labels);
        data.add("datasets", datasets);
        JsonObject titleOptions = new JsonObject();
        titleOptions.addProperty("display", true);
        titleOptions.addProperty("text", title);
        JsonObject legendOptions = new JsonObject();
        legendOptions.addProperty("display", legend);
        JsonObject plugins = new JsonObject();
        plugins.add("title", titleOptions);
        plugins.add("legend", legendOptions);
        JsonObject interaction = new JsonObject();
        interaction.addProperty("mode", "index");
        interaction.addProperty("intersect", false);
        JsonObject ticks = new JsonObject();
        ticks.addProperty("maxTicksLimit", 8);
        ticks.addProperty("autoSkip", true);
        JsonObject x = new JsonObject();
        x.add("ticks", ticks);
        JsonObject scales = new JsonObject();
        scales.add("x", x);
        JsonObject options = new JsonObject();
        options.add("plugins", plugins);
        options.add("interaction", interaction);
        options.add("scales", scales);
        JsonObject config = new JsonObject();
        config.addProperty("type", type);
        config.add("data", data);
        config.add("options", options);
        return config;
    }

    /** A dialog to record the weight (and the body fat) measured now. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "dialog", type = Dialog.class),
                    @APILocals(name = "weight", type = FormulaField.class),
                    @APILocals(name = "bodyFat", type = FormulaField.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "cancel", type = Button.class)})
    private void openWeightDialog() {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(loc.getValue(NM_L.LABEL_ENTER_WEIGHT));
        FormulaField weight = new FormulaField(loc.getValue(NM_L.LABEL_WEIGHT));
        weight.setMin(1);
        weight.setRequiredIndicatorVisible(true);
        weight.setSuffixComponent(new Span(loc.getValue(shownWeightUnit.getLabel())));
        if (profile != null && profile.weight() != null) {
            weight.setValue(round(toShown(profile.weight().getValue())));
        }
        FormulaField bodyFat = new FormulaField(loc.getValue(NM_L.LABEL_BODY_FAT));
        bodyFat.setMin(1);
        bodyFat.setMax(80);
        bodyFat.setSuffixComponent(new Span("%"));
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> saveWeight(dialog, weight.getValue(), bodyFat.getValue()));
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> dialog.close());
        dialog.add(new FormLayout(weight, bodyFat));
        dialog.getFooter().add(cancel, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        dialog.open();
        weight.focus();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "dialog", type = Dialog.class),
                    @APIParameter(name = "weight", type = Double.class),
                    @APIParameter(name = "bodyFat", type = Double.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void saveWeight(Dialog dialog, Double weight, Double bodyFat) {
        if (weight == null || weight <= 0) {
            return;
        }
        try {
            energyProfileService.enterWeight(shownWeightUnit.toKilograms(weight), bodyFat);
            dialog.close();
            changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void weightUnitChanged() {
        if (loading) {
            return;
        }
        shownWeightUnit = targetWeight.getUnit();
        if (leanMass.getUnit() != shownWeightUnit) {
            leanMass.setUnit(shownWeightUnit);
        }
        changed();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Double.class),
            parameters = {@APIParameter(name = "kg", type = Double.class)})
    private Double toShown(Double kg) {
        return kg == null ? null : shownWeightUnit.fromKilograms(kg);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "value", type = Double.class),
                    @APIParameter(name = "decimals", type = int.class)})
    private String number(Double value, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", value);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "value", type = Double.class)})
    private String kcal(Double value) {
        return value == null ? "–" : Math.round(value) + " kcal";
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = LocalDate.class),
            parameters = {@APIParameter(name = "biometric", type = Biometric.class)})
    private LocalDate day(Biometric biometric) {
        return biometric.getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "day", type = LocalDate.class)})
    private String date(LocalDate day) {
        return day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));
    }
}
