package com.github.enerccio.nomd.ui.workspace.parts.settings;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.ui.widgets.TemplateHints;
import com.github.enerccio.llm.commons.ui.widgets.TextAreaPopoverComponent;
import com.github.enerccio.nomd.domain.assistant.DiaryPrompts;
import com.github.enerccio.nomd.domain.assistant.DiaryTemplateData;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MacroTargets;
import com.github.enerccio.nomd.domain.model.WaterTargets;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.NutrientWarning;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The diary's settings (Settings → Diary): its groups (renamed, moved, added, removed; Biometrics is always first and
 * Other always last, and an entry of a removed group shows in Other) and when its bars warn: the day's energy below or
 * above a percentage of the budget, each macronutrient below or above an amount; and the prompts of its language model
 * (empty for the built-in ones, whose hints fill the built-in text in to be changed).
 */
@Configurable
@Extendable
public class DiarySettingsSection {

    @Autowired
    private Localization loc;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.BiometricService biometricService;

    private final List<MealGroup> groups = new ArrayList<>();
    private final Div groupRows = new Div();
    private final FormulaField energyBelow = new FormulaField();
    private final FormulaField energyAbove = new FormulaField();
    private final Map<Nutrient, FormulaField> belowFields = new EnumMap<>(Nutrient.class);
    private final Map<Nutrient, FormulaField> aboveFields = new EnumMap<>(Nutrient.class);
    private final Checkbox macrosAutomatic = new Checkbox();
    private final FormulaField proteinPercent = new FormulaField();
    private final FormulaField carbsPercent = new FormulaField();
    private final FormulaField fatPercent = new FormulaField();
    private final FormulaField macroTolerance = new FormulaField();
    private final FormulaField waterGoal = new FormulaField();
    private final FormulaField waterGlass = new FormulaField();
    private final Span sharesSum = new Span();
    private final Div sharesRows = new Div();
    private final Div gramRows = new Div();
    private final TextArea customInstructions = new TextArea();
    private TextAreaPopoverComponent systemPrompt;
    private TextAreaPopoverComponent evaluationPrompt;
    private TextAreaPopoverComponent photoPrompt;
    private TextAreaPopoverComponent foodPhotoPrompt;
    private TextAreaPopoverComponent reviewSystemPrompt;
    private TextAreaPopoverComponent reviewPrompt;
    private TextAreaPopoverComponent mealsPrompt;
    private TextAreaPopoverComponent cookingPrompt;
    private TextAreaPopoverComponent plannerPrompt;
    private Runnable onChange = () -> { };

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "groupsTitle", type = Span.class),
                    @APILocals(name = "groupsHint", type = Span.class),
                    @APILocals(name = "addGroup", type = Button.class),
                    @APILocals(name = "warningsTitle", type = Span.class),
                    @APILocals(name = "warningsHint", type = Span.class),
                    @APILocals(name = "energyRow", type = Div.class),
                    @APILocals(name = "layout", type = Div.class),
                    @APILocals(name = "sharesRow", type = Div.class),
                    @APILocals(name = "fiberHint", type = Span.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "below", type = FormulaField.class),
                    @APILocals(name = "above", type = FormulaField.class),
                    @APILocals(name = "row", type = Div.class),
                    @APILocals(name = "waterTitle", type = Span.class),
                    @APILocals(name = "waterHint", type = Span.class),
                    @APILocals(name = "waterRow", type = Div.class),
                    @APILocals(name = "promptsTitle", type = Span.class),
                    @APILocals(name = "promptsHint", type = Span.class),
                    @APILocals(name = "instructionsHint", type = Span.class)})
    public Component create() {
        Span groupsTitle = new Span(loc.getValue(NM_L.LABEL_DIARY_GROUPS));
        groupsTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Span groupsHint = new Span(loc.getValue(NM_L.MSG_DIARY_GROUPS_HINT));
        groupsHint.addClassName(NomdCssStyles.PROFILE_HINT);
        groupRows.addClassName(NomdCssStyles.DIARY_SETTINGS_GROUPS);
        Button addGroup = new Button(loc.getValue(NM_L.LABEL_ADD_GROUP), VaadinIcon.PLUS.create(), e -> {
            groups.add(new MealGroup(MealGroup.newKey(), loc.getValue(NM_L.LABEL_NEW_GROUP)));
            showGroups();
            onChange.run();
        });

        Span warningsTitle = new Span(loc.getValue(NM_L.LABEL_DIARY_WARNINGS));
        warningsTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Span warningsHint = new Span(loc.getValue(NM_L.MSG_DIARY_WARNINGS_HINT));
        warningsHint.addClassName(NomdCssStyles.PROFILE_HINT);
        limitField(energyBelow, NM_L.LABEL_WARN_BELOW, "%");
        limitField(energyAbove, NM_L.LABEL_WARN_ABOVE, "%");
        Div energyRow = warningRow(loc.getValue(NM_L.LABEL_ENERGY), energyBelow, energyAbove);
        Div layout = new Div(groupsTitle, groupsHint, groupRows, addGroup, warningsTitle, warningsHint, energyRow);

        macrosAutomatic.setLabel(loc.getValue(NM_L.LABEL_MACROS_AUTOMATIC));
        macrosAutomatic.addValueChangeListener(e -> showMacros());
        shareField(proteinPercent, NM_L.LABEL_PROTEIN_SHARE);
        shareField(carbsPercent, NM_L.LABEL_CARBS_SHARE);
        shareField(fatPercent, NM_L.LABEL_FAT_SHARE);
        shareField(macroTolerance, NM_L.LABEL_MACRO_TOLERANCE);
        macroTolerance.setMax(50);
        sharesSum.addClassName(NomdCssStyles.PROFILE_HINT);
        Div sharesRow = new Div(proteinPercent, carbsPercent, fatPercent, macroTolerance);
        sharesRow.addClassName(NomdCssStyles.DIARY_SETTINGS_ROW);
        Span fiberHint = new Span(loc.getValue(NM_L.MSG_MACROS_AUTOMATIC_HINT).formatted(
                Math.round(MacroTargets.FIBER_PER_1000_KCAL)));
        fiberHint.addClassName(NomdCssStyles.PROFILE_HINT);
        sharesRows.add(sharesRow, new Div(sharesSum), new Div(fiberHint));
        layout.add(macrosAutomatic, sharesRows, gramRows);
        for (Nutrient nutrient : NutrientWarning.MACROS) {
            FormulaField below = new FormulaField();
            FormulaField above = new FormulaField();
            limitField(below, NM_L.LABEL_WARN_BELOW, nutrient.getUnit().getSymbol());
            limitField(above, NM_L.LABEL_WARN_ABOVE, nutrient.getUnit().getSymbol());
            belowFields.put(nutrient, below);
            aboveFields.put(nutrient, above);
            Div row = warningRow(loc.getValue(nutrient.getLabel()), below, above);
            gramRows.add(row);
        }
        Span waterTitle = new Span(loc.getValue(NM_L.LABEL_WATER));
        waterTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Span waterHint = new Span(loc.getValue(NM_L.MSG_WATER_GOAL_HINT).formatted(
                Math.round(WaterTargets.ML_PER_KG)));
        waterHint.addClassName(NomdCssStyles.PROFILE_HINT);
        limitField(waterGoal, NM_L.LABEL_WATER_GOAL, "ml");
        limitField(waterGlass, NM_L.LABEL_WATER_GLASS, "ml");
        waterGoal.setMax(WaterTargets.LIMIT);
        waterGlass.setMax(WaterTargets.LIMIT);
        waterGlass.setPlaceholder(String.valueOf(Math.round(WaterTargets.DEFAULT_GLASS)));
        Div waterRow = new Div(waterGoal, waterGlass);
        waterRow.addClassName(NomdCssStyles.DIARY_SETTINGS_ROW);
        layout.add(waterTitle, waterHint, waterRow);
        Span promptsTitle = new Span(loc.getValue(NM_L.LABEL_DIARY_ASSISTANT));
        promptsTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Span promptsHint = new Span(loc.getValue(NM_L.MSG_DIARY_PROMPTS_HINT));
        promptsHint.addClassName(NomdCssStyles.PROFILE_HINT);
        customInstructions.setLabel(loc.getValue(NM_L.LABEL_CUSTOM_INSTRUCTIONS));
        customInstructions.setWidthFull();
        customInstructions.setMinRows(3);
        customInstructions.setValueChangeMode(ValueChangeMode.LAZY);
        customInstructions.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                onChange.run();
            }
        });
        customInstructions.addClassName(NomdCssStyles.DIARY_SETTINGS_PROMPT);
        Span instructionsHint = new Span(loc.getValue(NM_L.MSG_CUSTOM_INSTRUCTIONS_HINT));
        instructionsHint.addClassName(NomdCssStyles.PROFILE_HINT);
        systemPrompt = promptField(NM_L.LABEL_DIARY_SYSTEM_PROMPT, DiaryPrompts.SYSTEM);
        evaluationPrompt = promptField(NM_L.LABEL_DIARY_EVALUATION_PROMPT, DiaryPrompts.EVALUATION);
        photoPrompt = promptField(NM_L.LABEL_DIARY_PHOTO_PROMPT, DiaryPrompts.PHOTO);
        foodPhotoPrompt = promptField(NM_L.LABEL_FOOD_PHOTO_PROMPT, DiaryPrompts.FOOD_PHOTO);
        reviewSystemPrompt = promptField(NM_L.LABEL_REVIEW_SYSTEM_PROMPT, DiaryPrompts.REVIEW_SYSTEM);
        reviewPrompt = promptField(NM_L.LABEL_REVIEW_PROMPT, DiaryPrompts.REVIEW);
        mealsPrompt = promptField(NM_L.LABEL_MEALS_PROMPT, DiaryPrompts.MEALS);
        cookingPrompt = promptField(NM_L.LABEL_COOKING_PROMPT, DiaryPrompts.COOKING);
        plannerPrompt = promptField(NM_L.LABEL_PLANNER_PROMPT, DiaryPrompts.PLANNER);
        layout.add(promptsTitle, customInstructions, instructionsHint, promptsHint, systemPrompt, evaluationPrompt, photoPrompt, foodPhotoPrompt,
                reviewSystemPrompt, reviewPrompt, mealsPrompt, cookingPrompt, plannerPrompt);
        layout.addClassName(NomdCssStyles.DIARY_SETTINGS);
        return layout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** A share of the energy budget, in percent. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "field", type = FormulaField.class),
                    @APIParameter(name = "label", type = NM_L.class)})
    private void shareField(FormulaField field, NM_L label) {
        field.setLabel(loc.getValue(label));
        field.setMin(0);
        field.setMax(100);
        field.setStep(1);
        field.setSuffixComponent(new Span("%"));
        field.setValueChangeMode(ValueChangeMode.EAGER);
        field.addValueChangeListener(e -> showMacros());
        field.addClassName(NomdCssStyles.DIARY_SETTINGS_FIELD);
    }

    /** Shows the shares or the grams, and what the shares add up to. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void showMacros() {
        boolean automatic = Boolean.TRUE.equals(macrosAutomatic.getValue());
        sharesRows.setVisible(automatic);
        gramRows.setVisible(!automatic);
        double sum = value(proteinPercent) + value(carbsPercent) + value(fatPercent);
        boolean complete = MacroTargets.sharesComplete(value(proteinPercent), value(carbsPercent), value(fatPercent));
        sharesSum.setText(loc.getValue(complete ? NM_L.MSG_SHARES_SUM : NM_L.MSG_SHARES_NOT_100)
                .formatted(NutrientFormat.format(sum, loc.getLocale())));
        sharesSum.getElement().getClassList().set(NomdCssStyles.DIARY_SETTINGS_ERROR, !complete);
        if (complete || !automatic) {
            proteinPercent.setInvalid(false);
            carbsPercent.setInvalid(false);
            fatPercent.setInvalid(false);
        }
    }

    private static double value(FormulaField field) {
        return field.getValue() == null ? 0 : field.getValue();
    }

    /**
     * Checks the shares of the macronutrients: with targets from the budget they must add up to 100 %.
     *
     * @return whether they can be saved
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class))
    public boolean validateMacros() {
        boolean complete = !Boolean.TRUE.equals(macrosAutomatic.getValue())
                || MacroTargets.sharesComplete(value(proteinPercent), value(carbsPercent), value(fatPercent));
        proteinPercent.setInvalid(!complete);
        carbsPercent.setInvalid(!complete);
        fatPercent.setInvalid(!complete);
        showMacros();
        return complete;
    }

    /** A prompt's field: empty for the built-in prompt, which it shows as placeholder and its hints fill in. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = TextAreaPopoverComponent.class),
            parameters = {@APIParameter(name = "label", type = NM_L.class),
                    @APIParameter(name = "builtIn", type = String.class)},
            locals = {@APILocals(name = "field", type = TextAreaPopoverComponent.class)})
    private TextAreaPopoverComponent promptField(NM_L label, String builtIn) {
        TextAreaPopoverComponent field = new TextAreaPopoverComponent(loc.getValue(label));
        field.setWidthFull();
        field.setPlaceholder(builtIn);
        field.setPopoverContent(TemplateHints.create(loc, field, field.getPopover(), DiaryTemplateData.class, builtIn));
        ResizableTextArea.install(loc, field, "200px");
        field.setValueChangeMode(ValueChangeMode.LAZY);
        field.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                onChange.run();
            }
        });
        field.addClassName(NomdCssStyles.DIARY_SETTINGS_PROMPT);
        return field;
    }

    /** A prompt as the field says it: {@code null} when it is empty or the built-in one. */
    private static String prompt(TextAreaPopoverComponent field, String builtIn) {
        String text = field.getValue() == null ? "" : field.getValue().strip();
        return text.isEmpty() || text.equals(builtIn.strip()) ? null : text;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "field", type = FormulaField.class),
                    @APIParameter(name = "label", type = NM_L.class),
                    @APIParameter(name = "unit", type = String.class)})
    private void limitField(FormulaField field, NM_L label, String unit) {
        field.setLabel(loc.getValue(label));
        field.setMin(0);
        field.setClearButtonVisible(true);
        field.setSuffixComponent(new Span(unit));
        field.addClassName(NomdCssStyles.DIARY_SETTINGS_FIELD);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "below", type = FormulaField.class),
                    @APIParameter(name = "above", type = FormulaField.class)},
            locals = {@APILocals(name = "label", type = Span.class),
                    @APILocals(name = "row", type = Div.class)})
    private Div warningRow(String name, FormulaField below, FormulaField above) {
        Span label = new Span(name);
        label.addClassName(NomdCssStyles.DIARY_SETTINGS_NAME);
        Div row = new Div(label, below, above);
        row.addClassName(NomdCssStyles.DIARY_SETTINGS_ROW);
        return row;
    }

    /** The water the body is recommended (what an empty goal field means). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = double.class),
            parameters = {@APIParameter(name = "setting", type = UserSetting.class)},
            locals = {@APILocals(name = "weight", type = Double.class)})
    private double recommendedWater(UserSetting setting) {
        Double weight = null;
        try {
            weight = biometricService.weightOn(java.time.LocalDate.now());
        } catch (Exception e) {
            // no weight: the recommendation comes from the height
        }
        return WaterTargets.recommended(weight, setting.getHeight(), setting.getSex()).amount();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "setting", type = UserSetting.class)},
            locals = {@APILocals(name = "warnings", type = List.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "warning", type = NutrientWarning.class)})
    public void load(UserSetting setting) {
        groups.clear();
        groups.addAll(setting.getMealGroups());
        showGroups();
        energyBelow.setValue(setting.getEnergyWarnBelow());
        energyAbove.setValue(setting.getEnergyWarnAbove());
        List<NutrientWarning> warnings = setting.getNutrientWarnings();
        for (Nutrient nutrient : NutrientWarning.MACROS) {
            NutrientWarning warning = NutrientWarning.of(warnings, nutrient);
            belowFields.get(nutrient).setValue(warning.below());
            aboveFields.get(nutrient).setValue(warning.above());
        }
        macrosAutomatic.setValue(setting.isMacrosAutomatic());
        proteinPercent.setValue(setting.getProteinPercent());
        carbsPercent.setValue(setting.getCarbsPercent());
        fatPercent.setValue(setting.getFatPercent());
        macroTolerance.setValue(setting.getMacroTolerance());
        showMacros();
        waterGoal.setValue(setting.getWaterGoal());
        waterGlass.setValue(setting.getWaterGlass() == WaterTargets.DEFAULT_GLASS ? null : setting.getWaterGlass());
        waterGoal.setPlaceholder(String.valueOf(Math.round(recommendedWater(setting))));
        customInstructions.setValue(setting.getCustomInstructions() == null ? "" : setting.getCustomInstructions());
        systemPrompt.setValue(setting.getDiarySystemPrompt() == null ? "" : setting.getDiarySystemPrompt());
        evaluationPrompt.setValue(setting.getDiaryEvaluationPrompt() == null ? "" : setting.getDiaryEvaluationPrompt());
        photoPrompt.setValue(setting.getDiaryPhotoPrompt() == null ? "" : setting.getDiaryPhotoPrompt());
        foodPhotoPrompt.setValue(setting.getFoodPhotoPrompt() == null ? "" : setting.getFoodPhotoPrompt());
        reviewSystemPrompt.setValue(setting.getReviewSystemPrompt() == null ? "" : setting.getReviewSystemPrompt());
        reviewPrompt.setValue(setting.getReviewPrompt() == null ? "" : setting.getReviewPrompt());
        mealsPrompt.setValue(setting.getMealsPrompt() == null ? "" : setting.getMealsPrompt());
        cookingPrompt.setValue(setting.getCookingPrompt() == null ? "" : setting.getCookingPrompt());
        plannerPrompt.setValue(setting.getPlannerPrompt() == null ? "" : setting.getPlannerPrompt());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "setting", type = UserSetting.class)},
            locals = {@APILocals(name = "named", type = List.class),
                    @APILocals(name = "group", type = MealGroup.class),
                    @APILocals(name = "name", type = String.class),
                    @APILocals(name = "warnings", type = List.class),
                    @APILocals(name = "nutrient", type = Nutrient.class),
                    @APILocals(name = "below", type = Double.class),
                    @APILocals(name = "above", type = Double.class)})
    public void apply(UserSetting setting) {
        List<MealGroup> named = new ArrayList<>();
        for (MealGroup group : groups) {
            String name = group.name() == null ? "" : group.name().trim();
            named.add(new MealGroup(group.key(), name.isEmpty() ? group.key() : name));
        }
        setting.setMealGroups(named.equals(MealGroup.DEFAULTS) ? null : named);
        setting.setEnergyWarnBelow(energyBelow.getValue());
        setting.setEnergyWarnAbove(energyAbove.getValue());
        List<NutrientWarning> warnings = new ArrayList<>();
        for (Nutrient nutrient : NutrientWarning.MACROS) {
            Double below = belowFields.get(nutrient).getValue();
            Double above = aboveFields.get(nutrient).getValue();
            if (below != null || above != null) {
                warnings.add(new NutrientWarning(nutrient.getCode(), below, above));
            }
        }
        setting.setNutrientWarnings(warnings);
        setting.setMacrosAutomatic(Boolean.TRUE.equals(macrosAutomatic.getValue()));
        setting.setProteinPercent(proteinPercent.getValue());
        setting.setCarbsPercent(carbsPercent.getValue());
        setting.setFatPercent(fatPercent.getValue());
        setting.setMacroTolerance(macroTolerance.getValue());
        setting.setWaterGoal(waterGoal.getValue());
        setting.setWaterGlass(waterGlass.getValue());
        setting.setCustomInstructions(customInstructions.getValue());
        setting.setDiarySystemPrompt(prompt(systemPrompt, DiaryPrompts.SYSTEM));
        setting.setDiaryEvaluationPrompt(prompt(evaluationPrompt, DiaryPrompts.EVALUATION));
        setting.setDiaryPhotoPrompt(prompt(photoPrompt, DiaryPrompts.PHOTO));
        setting.setFoodPhotoPrompt(prompt(foodPhotoPrompt, DiaryPrompts.FOOD_PHOTO));
        setting.setReviewSystemPrompt(prompt(reviewSystemPrompt, DiaryPrompts.REVIEW_SYSTEM));
        setting.setReviewPrompt(prompt(reviewPrompt, DiaryPrompts.REVIEW));
        setting.setMealsPrompt(prompt(mealsPrompt, DiaryPrompts.MEALS));
        setting.setCookingPrompt(prompt(cookingPrompt, DiaryPrompts.COOKING));
        setting.setPlannerPrompt(prompt(plannerPrompt, DiaryPrompts.PLANNER));
    }

    /**
     * Checks the prompts: a field whose template is not valid is marked with the error, names the template does not
     * know are shown as a warning below it.
     *
     * @return whether both prompts can be saved
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class),
            locals = {@APILocals(name = "field", type = TextAreaPopoverComponent.class),
                    @APILocals(name = "text", type = String.class),
                    @APILocals(name = "result", type = TemplateService.ValidationResult.class)})
    public boolean validatePrompts() throws Exception {
        boolean valid = true;
        for (TextAreaPopoverComponent field : List.of(systemPrompt, evaluationPrompt, photoPrompt, foodPhotoPrompt,
                reviewSystemPrompt, reviewPrompt, mealsPrompt, cookingPrompt, plannerPrompt)) {
            String text = field.getValue() == null ? "" : field.getValue().strip();
            TemplateService.ValidationResult result = text.isEmpty() ? null
                    : templateService.isValidTemplate(text, "diary-prompt", DiaryTemplateData.class);
            boolean ok = result == null || result.isValid();
            field.setInvalid(!ok);
            field.setErrorMessage(ok ? null : loc.getValue(NM_L.ERROR_INVALID_PROMPT).formatted(result.errorMessage()));
            TemplateHints.showWarnings(loc, field, ok ? result : null);
            valid &= ok;
        }
        return valid;
    }

    /** The groups as fields, each with its name and the buttons to move and remove it. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "group", type = MealGroup.class),
                    @APILocals(name = "name", type = TextField.class),
                    @APILocals(name = "up", type = Button.class),
                    @APILocals(name = "down", type = Button.class),
                    @APILocals(name = "remove", type = Button.class),
                    @APILocals(name = "row", type = Div.class)})
    private void showGroups() {
        groupRows.removeAll();
        for (int i = 0; i < groups.size(); i++) {
            int index = i;
            MealGroup group = groups.get(i);
            TextField name = new TextField();
            name.setValue(group.name() == null ? "" : group.name());
            name.setValueChangeMode(ValueChangeMode.LAZY);
            name.setAriaLabel(loc.getValue(L.LABEL_NAME));
            name.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    groups.set(index, new MealGroup(groups.get(index).key(), e.getValue()));
                    onChange.run();
                }
            });
            Button up = iconButton(VaadinIcon.ARROW_UP, L.LABEL_MOVE_UP, () -> move(index, -1));
            up.setEnabled(i > 0);
            Button down = iconButton(VaadinIcon.ARROW_DOWN, L.LABEL_MOVE_DOWN, () -> move(index, 1));
            down.setEnabled(i < groups.size() - 1);
            Button remove = iconButton(VaadinIcon.TRASH, L.LABEL_REMOVE, () -> {
                groups.remove(index);
                showGroups();
                onChange.run();
            });
            remove.addThemeVariants(ButtonVariant.LUMO_ERROR);
            Div row = new Div(name, up, down, remove);
            row.addClassName(NomdCssStyles.DIARY_SETTINGS_GROUP);
            groupRows.add(row);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "index", type = int.class),
                    @APIParameter(name = "by", type = int.class)})
    private void move(int index, int by) {
        int target = index + by;
        if (target < 0 || target >= groups.size()) {
            return;
        }
        groups.add(target, groups.remove(index));
        showGroups();
        onChange.run();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Button.class),
            parameters = {@APIParameter(name = "icon", type = VaadinIcon.class),
                    @APIParameter(name = "label", type = L.class),
                    @APIParameter(name = "action", type = Runnable.class)},
            locals = {@APILocals(name = "button", type = Button.class)})
    private Button iconButton(VaadinIcon icon, L label, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        button.setTooltipText(loc.getValue(label));
        button.setAriaLabel(loc.getValue(label));
        return button;
    }
}
