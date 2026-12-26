package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.templates.TemplateData;
import com.github.enerccio.nomd.loc.NM_L;

/**
 * The variables of the diary's prompts (the system prompt, the evaluation of a day, the review of a period, what to
 * eat and what to cook; the variables of one are empty in the others): who the user is, their body and energy, and the day or the period as
 * text the model reads. Every value is text, "unknown" when it is not known, so a prompt can say "Weight: {{weight}}"
 * without conditions; only the user's own instructions are empty when there are none. {@code DiaryAssistantService} fills it in.
 */
public class DiaryTemplateData extends TemplateData {

    private String username = "";

    private String language = "";

    private String today = "";

    private String now = "";

    private String day = "";

    private String dayOfWeek = "";

    private String dayFinished = "";

    private String sex = "";

    private String age = "";

    private String height = "";

    private String weight = "";

    private String bodyFat = "";
    private String leanMass = "";
    private String referenceWeight = "";

    private String targetWeight = "";

    private String bmr = "";

    private String tdee = "";

    private String dailyLimit = "";

    private String energySetup = "";

    private String country = "";

    private String budget = "";

    private String eaten = "";

    private String burned = "";

    private String left = "";

    private String protein = "";

    private String carbs = "";

    private String fat = "";

    private String fiber = "";

    private String macroSplit = "";

    private String water = "";

    private String cheat = "";

    private String dayOverview = "";

    private String biometrics = "";

    private String exercise = "";

    private String selection = "";

    private String nutrients = "";

    private String maxToolCalls = "";

    private String reviewPeriod = "";

    private String reviewFrom = "";

    private String reviewTo = "";

    private String reviewDays = "";

    private String reviewQuestion = "";

    private String pastReviews = "";

    private String inventory = "";

    private String nutrientGaps = "";

    private String usualMeals = "";

    private String cookable = "";

    private String customInstructions = "";

    @NomdTemplateDescription(loc = NM_L.DESC_USERNAME)
    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_LANGUAGE)
    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_TODAY)
    public String getToday() {
        return today;
    }

    public void setToday(String today) {
        this.today = today;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_NOW)
    public String getNow() {
        return now;
    }

    public void setNow(String now) {
        this.now = now;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_DAY)
    public String getDay() {
        return day;
    }

    public void setDay(String day) {
        this.day = day;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_DAY_OF_WEEK)
    public String getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(String dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_DAY_FINISHED)
    public String getDayFinished() {
        return dayFinished;
    }

    public void setDayFinished(String dayFinished) {
        this.dayFinished = dayFinished;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_SEX)
    public String getSex() {
        return sex;
    }

    public void setSex(String sex) {
        this.sex = sex;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_AGE)
    public String getAge() {
        return age;
    }

    public void setAge(String age) {
        this.age = age;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_HEIGHT)
    public String getHeight() {
        return height;
    }

    public void setHeight(String height) {
        this.height = height;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_WEIGHT)
    public String getWeight() {
        return weight;
    }

    public void setWeight(String weight) {
        this.weight = weight;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_BODY_FAT)
    public String getBodyFat() {
        return bodyFat;
    }

    public void setBodyFat(String bodyFat) {
        this.bodyFat = bodyFat;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_LEAN_MASS)
    public String getLeanMass() {
        return leanMass;
    }

    public void setLeanMass(String leanMass) {
        this.leanMass = leanMass;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_REFERENCE_WEIGHT)
    public String getReferenceWeight() {
        return referenceWeight;
    }

    public void setReferenceWeight(String referenceWeight) {
        this.referenceWeight = referenceWeight;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_TARGET_WEIGHT)
    public String getTargetWeight() {
        return targetWeight;
    }

    public void setTargetWeight(String targetWeight) {
        this.targetWeight = targetWeight;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_BMR)
    public String getBmr() {
        return bmr;
    }

    public void setBmr(String bmr) {
        this.bmr = bmr;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_TDEE)
    public String getTdee() {
        return tdee;
    }

    public void setTdee(String tdee) {
        this.tdee = tdee;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_DAILY_LIMIT)
    public String getDailyLimit() {
        return dailyLimit;
    }

    public void setDailyLimit(String dailyLimit) {
        this.dailyLimit = dailyLimit;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_ENERGY_SETUP)
    public String getEnergySetup() {
        return energySetup;
    }

    public void setEnergySetup(String energySetup) {
        this.energySetup = energySetup;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_COUNTRY)
    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_BUDGET)
    public String getBudget() {
        return budget;
    }

    public void setBudget(String budget) {
        this.budget = budget;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_EATEN)
    public String getEaten() {
        return eaten;
    }

    public void setEaten(String eaten) {
        this.eaten = eaten;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_BURNED)
    public String getBurned() {
        return burned;
    }

    public void setBurned(String burned) {
        this.burned = burned;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_LEFT)
    public String getLeft() {
        return left;
    }

    public void setLeft(String left) {
        this.left = left;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_PROTEIN)
    public String getProtein() {
        return protein;
    }

    public void setProtein(String protein) {
        this.protein = protein;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_CARBS)
    public String getCarbs() {
        return carbs;
    }

    public void setCarbs(String carbs) {
        this.carbs = carbs;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_FAT)
    public String getFat() {
        return fat;
    }

    public void setFat(String fat) {
        this.fat = fat;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_FIBER)
    public String getFiber() {
        return fiber;
    }

    public void setFiber(String fiber) {
        this.fiber = fiber;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_MACRO_SPLIT)
    public String getMacroSplit() {
        return macroSplit;
    }

    public void setMacroSplit(String macroSplit) {
        this.macroSplit = macroSplit;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_WATER)
    public String getWater() {
        return water;
    }

    public void setWater(String water) {
        this.water = water;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_CHEAT)
    public String getCheat() {
        return cheat;
    }

    public void setCheat(String cheat) {
        this.cheat = cheat;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_DAY_OVERVIEW)
    public String getDayOverview() {
        return dayOverview;
    }

    public void setDayOverview(String dayOverview) {
        this.dayOverview = dayOverview;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_BIOMETRICS)
    public String getBiometrics() {
        return biometrics;
    }

    public void setBiometrics(String biometrics) {
        this.biometrics = biometrics;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_EXERCISE)
    public String getExercise() {
        return exercise;
    }

    public void setExercise(String exercise) {
        this.exercise = exercise;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_SELECTION)
    public String getSelection() {
        return selection;
    }

    public void setSelection(String selection) {
        this.selection = selection;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_NUTRIENTS)
    public String getNutrients() {
        return nutrients;
    }

    public void setNutrients(String nutrients) {
        this.nutrients = nutrients;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_MAX_TOOL_CALLS)
    public String getMaxToolCalls() {
        return maxToolCalls;
    }

    public void setMaxToolCalls(String maxToolCalls) {
        this.maxToolCalls = maxToolCalls;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_REVIEW_PERIOD)
    public String getReviewPeriod() {
        return reviewPeriod;
    }

    public void setReviewPeriod(String reviewPeriod) {
        this.reviewPeriod = reviewPeriod;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_REVIEW_FROM)
    public String getReviewFrom() {
        return reviewFrom;
    }

    public void setReviewFrom(String reviewFrom) {
        this.reviewFrom = reviewFrom;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_REVIEW_TO)
    public String getReviewTo() {
        return reviewTo;
    }

    public void setReviewTo(String reviewTo) {
        this.reviewTo = reviewTo;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_REVIEW_DAYS)
    public String getReviewDays() {
        return reviewDays;
    }

    public void setReviewDays(String reviewDays) {
        this.reviewDays = reviewDays;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_REVIEW_QUESTION)
    public String getReviewQuestion() {
        return reviewQuestion;
    }

    public void setReviewQuestion(String reviewQuestion) {
        this.reviewQuestion = reviewQuestion;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_INVENTORY)
    public String getInventory() {
        return inventory;
    }

    public void setInventory(String inventory) {
        this.inventory = inventory;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_NUTRIENT_GAPS)
    public String getNutrientGaps() {
        return nutrientGaps;
    }

    public void setNutrientGaps(String nutrientGaps) {
        this.nutrientGaps = nutrientGaps;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_USUAL_MEALS)
    public String getUsualMeals() {
        return usualMeals;
    }

    public void setUsualMeals(String usualMeals) {
        this.usualMeals = usualMeals;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_COOKABLE)
    public String getCookable() {
        return cookable;
    }

    public void setCookable(String cookable) {
        this.cookable = cookable;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_PAST_REVIEWS)
    public String getPastReviews() {
        return pastReviews;
    }

    public void setPastReviews(String pastReviews) {
        this.pastReviews = pastReviews;
    }

    @NomdTemplateDescription(loc = NM_L.DESC_CUSTOM_INSTRUCTIONS)
    public String getCustomInstructions() {
        return customInstructions;
    }

    public void setCustomInstructions(String customInstructions) {
        this.customInstructions = customInstructions;
    }

    /** {@code {{user}}} of SillyTavern prompts is the user's name. */
    @Override
    public String user() {
        return username;
    }
}
