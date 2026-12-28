package com.github.enerccio.nomd.domain.model.impl.settings;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.llm.commons.domain.model.impl.settings.BaseUserSetting;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.BmrFormula;
import com.github.enerccio.nomd.domain.collections.HeightUnit;
import com.github.enerccio.nomd.domain.collections.Sex;
import com.github.enerccio.nomd.domain.collections.WeightUnit;
import com.github.enerccio.nomd.domain.label.LabelTemplate;
import com.github.enerccio.nomd.domain.label.LabelTemplates;
import com.github.enerccio.nomd.domain.model.JsonLists;
import com.github.enerccio.nomd.domain.model.OwnLabMarker;
import com.github.enerccio.nomd.domain.model.MacroTargets;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.NutrientWarning;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Transient;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import java.util.List;

/**
 * The settings of a nomd user, on top of the platform's ({@link BaseUserSetting}: default model and protocol, theme,
 * language of the interface). {@code SettingService} creates it ({@code userSettingClass} in
 * {@code services-config.xml}). New fields are extended attributes, so adding one needs no migration.
 * <p>
 * The discriminator must be the simple class name: {@code Setting} writes {@code getClass().getSimpleName()} into
 * {@code DTYPE}.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@DiscriminatorValue("UserSetting")
public class UserSetting extends BaseUserSetting {

    /**
     * The random id Open Food Facts gets with a product the user sends (they may block a user, not the whole server); it
     * says nothing about who the user is. {@code null} until something is sent.
     */
    @Transient
    @ExtendedAttribute
    private String offContributor;


    /** When the user's day starts, if none is set: a snack at 01:30 still belongs to the evening before. */
    public static final LocalTime DEFAULT_DAY_START = LocalTime.of(4, 0);

    /** {@code HH:mm}. */
    @ExtendedAttribute
    @Transient
    private String dayStart;

    /**
     * {@code yyyy-MM-dd}: the day the user's tracking starts (again); nothing dated before it is shown anywhere, but it
     * stays stored. {@code null}: everything is shown.
     */
    @ExtendedAttribute
    @Transient
    private String trackingStart;

    /**
     * The sort of each food table, {@code <table>=<column>:asc|desc} joined by {@code ;} (the table's id, the column's
     * key); a table not in it is in its own order.
     */
    @ExtendedAttribute
    @Transient
    private String foodSorts;

    /** JSON array of the user's diary groups ({@link MealGroup}), {@code null} for the default ones. */
    @ExtendedAttribute
    @Transient
    private String mealGroups;

    /** The diary warns when the day's energy is below this percentage of the budget; {@code null}: never. */
    @ExtendedAttribute
    @Transient
    private Double energyWarnBelow;

    /** The diary warns when the day's energy is above this percentage of the budget; {@code null}: 100 %. */
    @ExtendedAttribute
    @Transient
    private Double energyWarnAbove;

    /** JSON array of the diary's warnings of the macronutrients ({@link NutrientWarning}). */
    @ExtendedAttribute
    @Transient
    private String nutrientWarnings;

    /** Whether the macronutrients' targets come from the energy budget ({@link MacroTargets}); {@code null}: when no warning in grams is set. */
    @ExtendedAttribute
    @Transient
    private Boolean macrosAutomatic;

    /** The shares of the energy budget, percent; {@code null}: the defaults of {@link MacroTargets}. */
    @ExtendedAttribute
    @Transient
    private Double proteinPercent;

    @ExtendedAttribute
    @Transient
    private Double carbsPercent;

    @ExtendedAttribute
    @Transient
    private Double fatPercent;

    /** How many percentage points a share may be off before its bar warns; {@code null}: {@link MacroTargets#DEFAULT_TOLERANCE}. */
    @ExtendedAttribute
    @Transient
    private Double macroTolerance;

    /** The water a day aims at, ml; {@code null}: recommended from the body ({@link com.github.enerccio.nomd.domain.model.WaterTargets}). */
    @ExtendedAttribute
    @Transient
    private Double waterGoal;

    /** What the quick button of the water bar adds, ml; {@code null}: {@link com.github.enerccio.nomd.domain.model.WaterTargets#DEFAULT_GLASS}. */
    @ExtendedAttribute
    @Transient
    private Double waterGlass;

    // --- the body and the energy (EnergyProfileService) ---

    /** The age the user entered, in years, on {@link #ageSetOn}; it grows with the time since. */
    @ExtendedAttribute
    @Transient
    private Integer age;

    /** ISO day the age was entered. */
    @ExtendedAttribute
    @Transient
    private String ageSetOn;

    @ExtendedAttribute
    @Transient
    private String sex;

    /** Centimetres. */
    @ExtendedAttribute
    @Transient
    private Double height;

    @ExtendedAttribute
    @Transient
    private String weightUnit;

    @ExtendedAttribute
    @Transient
    private String heightUnit;

    @ExtendedAttribute
    @Transient
    private String bmrFormula;

    /** kcal a day, the rate of {@link BmrFormula#CUSTOM}. */
    @ExtendedAttribute
    @Transient
    private Double customBmr;

    /**
     * Whether the daily energy is the total expenditure (the basal rate times the activity level), which already
     * counts the usual exercise, so logged exercise is not added; otherwise it is the basal rate and logged exercise
     * adds to the day.
     */
    @ExtendedAttribute
    @Transient
    private Boolean computeTdee;

    @ExtendedAttribute
    @Transient
    private String activityLevel;

    /**
     * Without the TDEE: whether logged exercise is extra burn that does not raise the day's limit (it only adds to the
     * deficit), instead of energy the user may eat back.
     */
    @ExtendedAttribute
    @Transient
    private Boolean exerciseNotBudgeted;

    /** Whether the daily energy limit is computed from the daily energy and {@link #calorieChange}. */
    @ExtendedAttribute
    @Transient
    private Boolean automaticCalories;

    /** kcal a day below (towards a lower target weight) or above (towards a higher one) the daily energy. */
    @ExtendedAttribute
    @Transient
    private Double calorieChange;

    /** Kilograms. */
    @ExtendedAttribute
    @Transient
    private Double targetWeight;

    /** The country the user lives in, ISO 3166-1 alpha-2 ({@code domain.Countries}); {@code null}: not set. */
    @ExtendedAttribute
    @Transient
    private String country;

    /** The user's own lean body mass in kilograms (a DEXA scan...), {@code null}: from the body fat or estimated. */
    @ExtendedAttribute
    @Transient
    private Double leanMass;

    /** The user's own system prompt of the diary's language model, {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String diarySystemPrompt;

    /** The user's own prompt that asks for the evaluation of the day, {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String diaryEvaluationPrompt;

    /** The user's own system prompt of logging food from photos, {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String diaryPhotoPrompt;

    /** The user's own system prompt of reading foods from photos in the Foods section, {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String foodPhotoPrompt;

    /** The user's own system prompt of the review of a period, {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String reviewSystemPrompt;

    /** The user's own system prompt of "What should I eat?", {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String mealsPrompt;

    /** The user's own system prompt of "What can I cook?", {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String cookingPrompt;

    /** The user's own system prompt of the cooking planner, {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String plannerPrompt;

    /** The user's own prompt that asks for the review of a period, {@code null} for the built-in one. */
    @ExtendedAttribute
    @Transient
    private String reviewPrompt;

    /**
     * The user's own instructions to the language model of the diary ({@code {{customInstructions}}} of the system
     * prompts), {@code null} for none. They are apart from the prompts, so a prompt's update keeps them.
     */
    @ExtendedAttribute
    @Transient
    private String customInstructions;

    /** JSON array of the user's own markers of blood tests ({@link OwnLabMarker}). */
    @ExtendedAttribute
    @Transient
    private String labMarkers;

    // --- nutrition labels (LabelTemplates) ---

    /** JSON of the user's labels; built-in ones as they ship are not stored. */
    @ExtendedAttribute
    @Transient
    private String labelTemplates;

    /** The units the user types and reads nutrients in, other than the stored ones: {@code code=key} pairs, comma-separated. */
    @ExtendedAttribute
    @Transient
    private String inputUnits;

    /** The key of the label the user picked last. */
    @ExtendedAttribute
    @Transient
    private String labelTemplate;

    /** Whether a food without a default portion of its own is offered in its first portion rather than in grams. */
    @ExtendedAttribute
    @Transient
    private Boolean portionsFirst;

    /** Whether a food's values are entered per the selected portion rather than per 100 g. */
    @ExtendedAttribute
    @Transient
    private Boolean labelEntryPerPortion;

    /** How many days before its day food at home counts as expiring; {@code null}: {@code StockService.WARN_DAYS}. */
    @ExtendedAttribute
    @Transient
    private Integer stockWarnDays;

    /** Whether the photos of unknown products wait for the user to have them read; {@code null}: read as they arrive. */
    @ExtendedAttribute
    @Transient
    private Boolean stockPhotosByHand;

    /**
     * The id of the AI that looks things up on the web for the user's models (searches, reads the pages and answers);
     * {@code null}: the model of the conversation does it.
     */
    @ExtendedAttribute
    @Transient
    private Long webSearchAiId;

    /**
     * The ids of the AIs of the single tasks ({@code <task>=<id>}, separated by commas); a task without one asks the
     * default model.
     */
    @ExtendedAttribute
    @Transient
    private String taskModels;

    /** The id of the AI that does the task, {@code null}: the default model. */
    public Long getTaskModel(AssistantTask task) {
        return taskModelMap().get(task.name());
    }

    public void setTaskModel(AssistantTask task, Long aiId) {
        java.util.Map<String, Long> models = taskModelMap();
        if (aiId == null) {
            models.remove(task.name());
        } else {
            models.put(task.name(), aiId);
        }
        taskModels = models.isEmpty() ? null : models.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue())
                .collect(java.util.stream.Collectors.joining(","));
    }

    private java.util.Map<String, Long> taskModelMap() {
        java.util.Map<String, Long> models = new java.util.TreeMap<>();
        if (taskModels != null) {
            for (String pair : taskModels.split(",")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    models.put(pair.substring(0, eq), Long.valueOf(pair.substring(eq + 1)));
                }
            }
        }
        return models;
    }

    public Long getWebSearchAiId() {
        return webSearchAiId;
    }

    public void setWebSearchAiId(Long webSearchAiId) {
        this.webSearchAiId = webSearchAiId;
    }

    public LocalTime getDayStart() {
        return dayStart == null || dayStart.isBlank() ? DEFAULT_DAY_START : LocalTime.parse(dayStart);
    }

    public void setDayStart(LocalTime dayStart) {
        this.dayStart = dayStart == null ? null : dayStart.toString();
    }

    /** The table's sort, {@code <column>:asc|desc}, {@code null} when it is in its own order. */
    public String getFoodSort(String table) {
        return foodSortMap().get(table);
    }

    /** Sets the table's sort ({@code null}: its own order). */
    public void setFoodSort(String table, String sort) {
        java.util.Map<String, String> sorts = foodSortMap();
        if (sort == null || sort.isBlank()) {
            sorts.remove(table);
        } else {
            sorts.put(table, sort);
        }
        StringBuilder text = new StringBuilder();
        sorts.forEach((key, value) -> text.append(text.isEmpty() ? "" : ";").append(key).append('=').append(value));
        foodSorts = text.isEmpty() ? null : text.toString();
    }

    private java.util.Map<String, String> foodSortMap() {
        java.util.Map<String, String> sorts = new java.util.TreeMap<>();
        if (foodSorts != null) {
            for (String part : foodSorts.split(";")) {
                int at = part.indexOf('=');
                if (at > 0 && at < part.length() - 1) {
                    sorts.put(part.substring(0, at), part.substring(at + 1));
                }
            }
        }
        return sorts;
    }

    /** The day the user's tracking starts, {@code null} when everything is shown. */
    public LocalDate getTrackingStart() {
        return trackingStart == null || trackingStart.isBlank() ? null : LocalDate.parse(trackingStart);
    }

    public void setTrackingStart(LocalDate trackingStart) {
        this.trackingStart = trackingStart == null ? null : trackingStart.toString();
    }

    /** The user's day of the moment: before the day start it is still the day before. */
    public LocalDate dayOf(LocalDateTime time) {
        LocalDate day = time.toLocalDate();
        return time.toLocalTime().isBefore(getDayStart()) ? day.minusDays(1) : day;
    }

    /** The user's diary groups in their order, the default ones when the user has not changed them. */
    public List<MealGroup> getMealGroups() {
        return mealGroups == null ? MealGroup.DEFAULTS : JsonLists.read(mealGroups, MealGroup.class);
    }

    public void setMealGroups(List<MealGroup> groups) {
        this.mealGroups = groups == null ? null : groups.isEmpty() ? "[]" : JsonLists.write(groups);
    }

    /** Percent of the day's energy budget, {@code null}: no warning. */
    public Double getEnergyWarnBelow() {
        return energyWarnBelow;
    }

    public void setEnergyWarnBelow(Double energyWarnBelow) {
        this.energyWarnBelow = energyWarnBelow;
    }

    /** Percent of the day's energy budget, 100 unless set. */
    public double getEnergyWarnAbove() {
        return energyWarnAbove == null ? 100 : energyWarnAbove;
    }

    public void setEnergyWarnAbove(Double energyWarnAbove) {
        this.energyWarnAbove = energyWarnAbove;
    }

    /** The warnings of the macronutrients set, by nutrient code. */
    public List<NutrientWarning> getNutrientWarnings() {
        return JsonLists.read(nutrientWarnings, NutrientWarning.class);
    }

    public void setNutrientWarnings(List<NutrientWarning> warnings) {
        this.nutrientWarnings = warnings == null || warnings.isEmpty() ? null : JsonLists.write(warnings);
    }

    /** Whether the macronutrients' targets are shares of the budget; by default when no warning in grams is set. */
    public boolean isMacrosAutomatic() {
        return macrosAutomatic != null ? macrosAutomatic : nutrientWarnings == null;
    }

    public void setMacrosAutomatic(boolean macrosAutomatic) {
        this.macrosAutomatic = macrosAutomatic;
    }

    /** Protein's share of the energy budget, percent. */
    public double getProteinPercent() {
        return proteinPercent == null ? MacroTargets.DEFAULT_PROTEIN : proteinPercent;
    }

    public void setProteinPercent(Double proteinPercent) {
        this.proteinPercent = proteinPercent;
    }

    /** The carbohydrates' share of the energy budget, percent. */
    public double getCarbsPercent() {
        return carbsPercent == null ? MacroTargets.DEFAULT_CARBS : carbsPercent;
    }

    public void setCarbsPercent(Double carbsPercent) {
        this.carbsPercent = carbsPercent;
    }

    /** Fat's share of the energy budget, percent. */
    public double getFatPercent() {
        return fatPercent == null ? MacroTargets.DEFAULT_FAT : fatPercent;
    }

    public void setFatPercent(Double fatPercent) {
        this.fatPercent = fatPercent;
    }

    /** Percentage points a share may be off before its bar warns. */
    public double getMacroTolerance() {
        return macroTolerance == null ? MacroTargets.DEFAULT_TOLERANCE : macroTolerance;
    }

    public void setMacroTolerance(Double macroTolerance) {
        this.macroTolerance = macroTolerance;
    }

    /** The water goal the user set, ml; {@code null} when the goal is recommended from the body. */
    public Double getWaterGoal() {
        return waterGoal;
    }

    public void setWaterGoal(Double waterGoal) {
        this.waterGoal = waterGoal == null || waterGoal <= 0 ? null : waterGoal;
    }

    /** The size of a glass, ml. */
    public double getWaterGlass() {
        return waterGlass == null || waterGlass <= 0
                ? com.github.enerccio.nomd.domain.model.WaterTargets.DEFAULT_GLASS : waterGlass;
    }

    public void setWaterGlass(Double waterGlass) {
        this.waterGlass = waterGlass == null || waterGlass <= 0 ? null : waterGlass;
    }

    /** The age today: the age entered plus the full years since, {@code null} when none was entered. */
    public Integer getAge(LocalDate today) {
        if (age == null) {
            return null;
        }
        LocalDate setOn = ageSetOn == null ? today : LocalDate.parse(ageSetOn);
        return age + Math.max(0, Period.between(setOn, today).getYears());
    }

    /** Sets the age as of today. */
    public void setAge(Integer age, LocalDate today) {
        this.age = age;
        this.ageSetOn = age == null ? null : today.toString();
    }

    public Sex getSex() {
        return sex == null ? null : Sex.valueOf(sex);
    }

    public void setSex(Sex sex) {
        this.sex = sex == null ? null : sex.name();
    }

    public Double getHeight() {
        return height;
    }

    public void setHeight(Double height) {
        this.height = height;
    }

    public WeightUnit getWeightUnit() {
        return weightUnit == null ? WeightUnit.KG : WeightUnit.valueOf(weightUnit);
    }

    public void setWeightUnit(WeightUnit unit) {
        this.weightUnit = unit == null ? null : unit.name();
    }

    public HeightUnit getHeightUnit() {
        return heightUnit == null ? HeightUnit.CM : HeightUnit.valueOf(heightUnit);
    }

    public void setHeightUnit(HeightUnit unit) {
        this.heightUnit = unit == null ? null : unit.name();
    }

    public BmrFormula getBmrFormula() {
        return bmrFormula == null ? BmrFormula.MIFFLIN_ST_JEOR : BmrFormula.valueOf(bmrFormula);
    }

    public void setBmrFormula(BmrFormula formula) {
        this.bmrFormula = formula == null ? null : formula.name();
    }

    public Double getCustomBmr() {
        return customBmr;
    }

    public void setCustomBmr(Double customBmr) {
        this.customBmr = customBmr;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public boolean isComputeTdee() {
        return Boolean.TRUE.equals(computeTdee);
    }

    public void setComputeTdee(boolean computeTdee) {
        this.computeTdee = computeTdee;
    }

    public ActivityLevel getActivityLevel() {
        return activityLevel == null ? ActivityLevel.SEDENTARY : ActivityLevel.valueOf(activityLevel);
    }

    public void setActivityLevel(ActivityLevel level) {
        this.activityLevel = level == null ? null : level.name();
    }

    public boolean isExerciseNotBudgeted() {
        return Boolean.TRUE.equals(exerciseNotBudgeted);
    }

    public void setExerciseNotBudgeted(boolean exerciseNotBudgeted) {
        this.exerciseNotBudgeted = exerciseNotBudgeted;
    }

    public boolean isAutomaticCalories() {
        return Boolean.TRUE.equals(automaticCalories);
    }

    public void setAutomaticCalories(boolean automaticCalories) {
        this.automaticCalories = automaticCalories;
    }

    public Double getCalorieChange() {
        return calorieChange;
    }

    public void setCalorieChange(Double calorieChange) {
        this.calorieChange = calorieChange;
    }

    public Double getTargetWeight() {
        return targetWeight;
    }

    public void setTargetWeight(Double targetWeight) {
        this.targetWeight = targetWeight;
    }

    public Double getLeanMass() {
        return leanMass;
    }

    public void setLeanMass(Double leanMass) {
        this.leanMass = leanMass == null || leanMass <= 0 ? null : leanMass;
    }

    public String getDiarySystemPrompt() {
        return diarySystemPrompt;
    }

    public void setDiarySystemPrompt(String diarySystemPrompt) {
        this.diarySystemPrompt = diarySystemPrompt;
    }

    public String getDiaryEvaluationPrompt() {
        return diaryEvaluationPrompt;
    }

    public void setDiaryEvaluationPrompt(String diaryEvaluationPrompt) {
        this.diaryEvaluationPrompt = diaryEvaluationPrompt;
    }

    public String getDiaryPhotoPrompt() {
        return diaryPhotoPrompt;
    }

    public void setDiaryPhotoPrompt(String diaryPhotoPrompt) {
        this.diaryPhotoPrompt = diaryPhotoPrompt;
    }

    public String getFoodPhotoPrompt() {
        return foodPhotoPrompt;
    }

    public void setFoodPhotoPrompt(String foodPhotoPrompt) {
        this.foodPhotoPrompt = foodPhotoPrompt;
    }

    public String getReviewSystemPrompt() {
        return reviewSystemPrompt;
    }

    public void setReviewSystemPrompt(String reviewSystemPrompt) {
        this.reviewSystemPrompt = reviewSystemPrompt;
    }

    public String getMealsPrompt() {
        return mealsPrompt;
    }

    public void setMealsPrompt(String mealsPrompt) {
        this.mealsPrompt = mealsPrompt;
    }

    public String getCookingPrompt() {
        return cookingPrompt;
    }

    public void setCookingPrompt(String cookingPrompt) {
        this.cookingPrompt = cookingPrompt;
    }

    public String getPlannerPrompt() {
        return plannerPrompt;
    }

    public void setPlannerPrompt(String plannerPrompt) {
        this.plannerPrompt = plannerPrompt;
    }

    public String getReviewPrompt() {
        return reviewPrompt;
    }

    public void setReviewPrompt(String reviewPrompt) {
        this.reviewPrompt = reviewPrompt;
    }

    public String getCustomInstructions() {
        return customInstructions;
    }

    public void setCustomInstructions(String customInstructions) {
        this.customInstructions = customInstructions == null || customInstructions.isBlank() ? null
                : customInstructions.strip();
    }

    /** The user's own markers of blood tests, in the order added. */
    public List<OwnLabMarker> getLabMarkers() {
        return JsonLists.read(labMarkers, OwnLabMarker.class);
    }

    public void setLabMarkers(List<OwnLabMarker> markers) {
        this.labMarkers = JsonLists.write(markers);
    }

    /** The key of the unit the user types and reads the nutrient of the code in ({@code InputUnit}), {@code null}: the stored one. */
    public String getInputUnit(String code) {
        return inputUnitMap().get(code);
    }

    /** Remembers the unit of a nutrient ({@code null}: the stored one). */
    public void setInputUnit(String code, String key) {
        java.util.Map<String, String> units = inputUnitMap();
        if (key == null) {
            units.remove(code);
        } else {
            units.put(code, key);
        }
        StringBuilder text = new StringBuilder();
        units.forEach((c, k) -> text.append(text.isEmpty() ? "" : ",").append(c).append('=').append(k));
        inputUnits = text.isEmpty() ? null : text.toString();
    }

    private java.util.Map<String, String> inputUnitMap() {
        java.util.Map<String, String> units = new java.util.TreeMap<>();
        if (inputUnits != null) {
            for (String pair : inputUnits.split(",")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    units.put(pair.substring(0, eq), pair.substring(eq + 1));
                }
            }
        }
        return units;
    }

    /** The user's labels: the built-in ones first, then their own. */
    public List<LabelTemplate> getLabelTemplates() {
        return LabelTemplates.read(labelTemplates);
    }

    public void setLabelTemplates(List<LabelTemplate> templates) {
        this.labelTemplates = LabelTemplates.write(templates);
    }

    /** The label the user picked last, else the first one. */
    public LabelTemplate getLabelTemplate() {
        return LabelTemplates.pick(getLabelTemplates(), labelTemplate);
    }

    public void setLabelTemplate(String key) {
        this.labelTemplate = key;
    }

    public boolean isLabelEntryPerPortion() {
        return Boolean.TRUE.equals(labelEntryPerPortion);
    }

    public void setLabelEntryPerPortion(boolean perPortion) {
        this.labelEntryPerPortion = perPortion;
    }

    /** Whether a food without a default portion of its own is offered in its first portion rather than in grams. */
    public boolean isPortionsFirst() {
        return Boolean.TRUE.equals(portionsFirst);
    }

    public void setPortionsFirst(boolean portionsFirst) {
        this.portionsFirst = portionsFirst;
    }

    public Integer getStockWarnDays() {
        return stockWarnDays;
    }

    public void setStockWarnDays(Integer stockWarnDays) {
        this.stockWarnDays = stockWarnDays;
    }

    /** Whether the photos of unknown products are read by the language model as they arrive. */
    public boolean isStockPhotosRead() {
        return !Boolean.TRUE.equals(stockPhotosByHand);
    }

    public void setStockPhotosRead(boolean read) {
        this.stockPhotosByHand = read ? null : true;
    }

    public String getOffContributor() {
        return offContributor;
    }

    public void setOffContributor(String offContributor) {
        this.offContributor = offContributor;
    }
}
