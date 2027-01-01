package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.StatisticsService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.assistant.CookTools;
import com.github.enerccio.nomd.domain.assistant.MealTools;
import com.github.enerccio.nomd.domain.assistant.InventoryChangeTools;
import com.github.enerccio.nomd.domain.assistant.InventoryTools;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import com.github.enerccio.nomd.domain.assistant.KeepTools;
import com.github.enerccio.nomd.domain.assistant.DateTools;
import com.github.enerccio.nomd.domain.assistant.ProductTools;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.PackageSizes;
import com.github.enerccio.nomd.domain.model.ProductDraft;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.model.MacroTargets;
import com.github.enerccio.nomd.domain.model.ShopTexts;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.assistant.StorageTools;
import com.github.enerccio.nomd.domain.assistant.FryingTools;
import com.github.enerccio.nomd.domain.assistant.WebResearchTools;
import com.github.enerccio.nomd.domain.assistant.WebTools;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.InferenceService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.service.inference.LLMToolCall;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.assistant.CookwareTools;
import com.github.enerccio.nomd.domain.assistant.FoodFinderTools;
import com.github.enerccio.nomd.domain.assistant.DiaryPrompts;
import com.github.enerccio.nomd.domain.assistant.LabTools;
import com.github.enerccio.nomd.domain.assistant.DiaryTemplateData;
import com.github.enerccio.nomd.domain.assistant.DiaryTools;
import com.github.enerccio.nomd.domain.assistant.LabelTools;
import com.github.enerccio.nomd.domain.assistant.LabelUnits;
import com.github.enerccio.nomd.domain.assistant.MicroTools;
import com.github.enerccio.nomd.domain.assistant.PhotoTools;
import com.github.enerccio.nomd.domain.assistant.PlannerTools;
import com.github.enerccio.nomd.domain.assistant.RecipeSaveTools;
import com.github.enerccio.nomd.domain.assistant.RecipeTools;
import com.github.enerccio.nomd.domain.assistant.EstimateTools;
import com.github.enerccio.nomd.domain.assistant.ReceiptTools;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.ReceiptLineKind;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.collections.ReceiptMatch;
import com.github.enerccio.nomd.domain.assistant.ReviewTools;
import com.github.enerccio.nomd.domain.Countries;
import com.github.enerccio.nomd.domain.collections.ActivityLevel;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.NutrientParts;
import com.github.enerccio.nomd.domain.collections.NutrientUnit;
import com.github.enerccio.nomd.domain.label.Carbs;
import com.github.enerccio.nomd.domain.model.DiaryOrder;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.SkippedMeal;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.LabResult;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.service.LabReportService;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.model.impl.OwnNutrient;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.domain.planner.DishLine;
import com.github.enerccio.nomd.domain.planner.DishOrigin;
import com.github.enerccio.nomd.domain.planner.DishStandIn;
import com.github.enerccio.nomd.domain.planner.DishState;
import com.github.enerccio.nomd.domain.planner.PlannedDish;
import com.github.enerccio.nomd.domain.planner.PlannerQuestion;
import com.github.enerccio.nomd.domain.service.DishService;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import com.github.enerccio.nomd.domain.service.ReviewService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.WaterEstimateService;
import com.github.enerccio.nomd.domain.service.NutrientEstimateService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodDescriptionService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.HashMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * The diary's language model. The tool loop is nomd's own (the platform's {@code round}, one request at a time) so that
 * the model may make {@link #MAX_TOOL_ROUNDS} rounds of calls instead of the platform's ten; the tools run on the
 * calling thread, in its request scope (the user, the language).
 */
public class DiaryAssistantServiceImpl implements DiaryAssistantService {

    private static final Logger log = LoggerFactory.getLogger(DiaryAssistantServiceImpl.class);
    private static final String UNKNOWN = "unknown";
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    /** How long one round may take. */
    private static final long ROUND_MINUTES = 10;

    /** How many food photos get_photo shows in one conversation turn at most. */
    private static final int MAX_SHOWN_PHOTOS = 6;

    /**
     * The photos get_photo asked for in the round running on this thread (the tools run on the thread of
     * {@link #converse}), sent to the model as one message after the tools' answers; {@code null} outside a round.
     */
    private static final ThreadLocal<ShownPhotos> SHOWN_PHOTOS = new ThreadLocal<>();

    private static final class ShownPhotos {
        private final boolean sees;
        private final List<LLMAttachment> pending = new ArrayList<>();
        private int shown;

        ShownPhotos(boolean sees) {
            this.sees = sees;
        }
    }

    @Autowired
    private com.github.enerccio.llm.commons.domain.service.ResourceService resourceService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.OffPhotoService offPhotoService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.OwnNutrientService ownNutrientService;

    @Autowired
    private NutrientEstimateService nutrientEstimateService;

    @Autowired
    private User currentUser;

    @Autowired
    private Localization loc;

    @Autowired
    private FoodDescriptionService foodDescriptionService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private LabReportService labReportService;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Autowired
    private BiometricService biometricService;

    @Autowired
    private ExerciseService exerciseService;

    @Autowired
    private EnergyProfileService energyProfileService;

    @Autowired
    private NutrientTargetService nutrientTargetService;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private StockService stockService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private StockAdvisorService stockAdvisorService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private RecipeChatService recipeChatService;

    @Autowired
    private DishService dishService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.WebSearchService webSearchService;

    @Autowired
    private AIService aiService;

    @Autowired
    private WaterEstimateService waterEstimateService;

    @Autowired
    private ReviewService reviewService;

    @Override
    public AI model(AssistantTask task) throws Exception {
        UserSetting setting = setting();
        List<AI> all = aiService.findAllForUser().stream().filter(ai -> !ai.isDeleted()).toList();
        // a chosen model that is gone (deleted, no longer shared) leaves its place to the next
        for (Long id : Arrays.asList(setting.getTaskModel(task), setting.getDefaultModel())) {
            for (AI ai : all) {
                if (ai.getId().equals(id)) {
                    return ai;
                }
            }
        }
        return all.size() == 1 ? all.getFirst() : null;
    }

    // --- the prompts ---

    private UserSetting setting() throws Exception {
        return settingService.findOrBlank(UserSetting.class, currentUser);
    }

    @Override
    public String systemPromptSource() throws Exception {
        String own = setting().getDiarySystemPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.SYSTEM : own;
    }

    @Override
    public String evaluationPromptSource() throws Exception {
        String own = setting().getDiaryEvaluationPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.EVALUATION : own;
    }

    @Override
    public String photoPromptSource() throws Exception {
        String own = setting().getDiaryPhotoPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.PHOTO : own;
    }

    @Override
    public String foodPhotoPromptSource() throws Exception {
        String own = setting().getFoodPhotoPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.FOOD_PHOTO : own;
    }

    @Override
    public String reviewSystemPromptSource() throws Exception {
        String own = setting().getReviewSystemPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.REVIEW_SYSTEM : own;
    }

    @Override
    public String reviewPromptSource() throws Exception {
        String own = setting().getReviewPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.REVIEW : own;
    }

    @Override
    public String mealsPromptSource() throws Exception {
        String own = setting().getMealsPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.MEALS : own;
    }

    @Override
    public String cookingPromptSource() throws Exception {
        String own = setting().getCookingPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.COOKING : own;
    }

    @Override
    public String render(String source, DiaryTemplateData data) throws Exception {
        return templateService.processTemplate(source, "diary-prompt", data).strip();
    }

    @Override
    public DiaryTemplateData data(LocalDate day, List<Selected> selection) throws Exception {
        UserSetting setting = setting();
        // the user's day (it starts at their hour) and the time now, as the diary's times are
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = setting.dayOf(now);
        DiaryTemplateData data = new DiaryTemplateData();
        String fullName = currentUser.getFullName();
        data.setUsername(fullName == null || fullName.isBlank() ? currentUser.getLogin() : fullName);
        data.setLanguage(loc.getLocale().getDisplayLanguage(Locale.ENGLISH));
        data.setToday(today.toString());
        data.setNow(now.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")));
        data.setDay(day.toString());
        data.setDayOfWeek(day.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH));
        data.setDayFinished(diaryEntryService.isCompleted(day) ? "yes" : "no");
        data.setSex(setting.getSex() == null ? UNKNOWN : setting.getSex().name().toLowerCase(Locale.ROOT));
        Integer age = setting.getAge(today);
        data.setAge(age == null ? UNKNOWN : String.valueOf(age));
        data.setHeight(unit(setting.getHeight(), "cm"));
        data.setWeight(unit(biometricService.weightOn(day), "kg"));
        data.setTargetWeight(unit(setting.getTargetWeight(), "kg"));

        EnergyProfileService.Profile profile = energyProfileService.profile();
        data.setBodyFat(profile.bodyFat() == null ? UNKNOWN : unit(profile.bodyFat().getValue(), "%"));
        Double own = setting.getLeanMass();
        Double lean = own != null ? own : profile.body().leanMassOrEstimate();
        data.setLeanMass(lean == null ? UNKNOWN : unit(lean, "kg") + (own != null ? " (the user's own)"
                : profile.body().leanMass() != null ? " (from the body fat)" : " (estimated from sex, height and weight)"));
        Double reference = profile.body().referenceWeight(lean);
        data.setReferenceWeight(reference == null ? UNKNOWN : unit(reference, "kg")
                + (reference.equals(profile.body().weightKg()) ? " (the weight)"
                : " (obesity: the lean body mass at a healthy share of fat)"));
        data.setBmr(kcal(profile.bmr()));
        data.setTdee(kcal(profile.tdee()));
        data.setDailyLimit(kcal(profile.limit()));
        data.setEnergySetup(energySetup(profile));
        data.setCountry(countryText(setting.getCountry(), diaryDayService.countryOn(day)));

        List<Exercise> exercises = exerciseService.findDays(day, day);
        double burned = exercises.stream().mapToDouble(Exercise::getEnergy).sum();
        Map<Nutrient, Double> totals = new EnumMap<>(Nutrient.class);
        Map<Nutrient, Double> planned = new EnumMap<>(Nutrient.class);
        data.setDayOverview(overview(day, setting.getMealGroups(), totals, planned));
        double withPlan = totals.getOrDefault(Nutrient.ENERGY, 0.0);
        double plannedEnergy = planned.getOrDefault(Nutrient.ENERGY, 0.0);
        boolean anyPlanned = !planned.isEmpty();
        Double budget = diaryDayService.budget(day, burned, profile);
        data.setCheat(cheatText(day, budget));
        // the totals include the plan: say what is eaten and what is planned apart, so the plan is never added twice
        data.setEaten(!anyPlanned ? kcal(withPlan) : kcal(withPlan - plannedEnergy) + "; planned on top of it, not eaten yet: "
                + kcal(plannedEnergy) + " (" + kcal(withPlan) + " with the plan)");
        data.setBurned(kcal(burned));
        data.setBudget(budget == null ? "no limit set" : kcal(budget) + holidayText(diaryDayService.limitOn(day, burned, profile))
                + savingText(day));
        data.setLeft(budget == null ? UNKNOWN : !anyPlanned ? kcal(budget - withPlan)
                : kcal(budget - withPlan) + " after the plan (" + kcal(budget - withPlan + plannedEnergy)
                + " before it)");
        data.setProtein(withPlan(totals, planned, Nutrient.PROTEIN));
        data.setCarbs(withPlan(totals, planned, Nutrient.CARBS));
        data.setFat(withPlan(totals, planned, Nutrient.FAT));
        data.setFiber(withPlan(totals, planned, Nutrient.FIBER));
        data.setMacroSplit(split(totals));
        data.setWater(waterText(diaryDayService.water(day), totals.getOrDefault(Nutrient.WATER, 0.0),
                waterEstimateService.missingWater(diaryEntryService.findDay(day))));
        data.setBiometrics(biometrics(day));
        data.setExercise(exercises(exercises));
        data.setNutrients((anyPlanned ? "(The amounts include the planned food.)\n" : "") + nutrients(totals, budget)
                + ownNutrients(day));
        data.setSelection(selection(selection));
        data.setMaxToolCalls(String.valueOf(MAX_TOOL_ROUNDS));
        data.setCustomInstructions(setting.getCustomInstructions() == null ? "" : setting.getCustomInstructions());
        return data;
    }

    // --- the evaluation ---

    @Override
    @NoTx
    public String evaluate(AI ai, LocalDate day, List<Selected> selection, Progress progress, BooleanSupplier cancelled)
            throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("The evaluation needs a model");
        }
        DiaryTemplateData data = data(day, selection);
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(systemPromptSource(), data)));
        payload.add(LLMChatMessage.of(LLMRole.USER, render(evaluationPromptSource(), data) + opinionText(day)));
        String answer = converse(ai, payload, diaryTools(selection).and(inventoryTools()), progress, cancelled);
        diaryDayService.setAiNote(day, answer);
        return answer;
    }

    /**
     * What the user told the evaluator about the day, put after the evaluation prompt (the user's own prompt too), with
     * the evaluation before, which it may answer; empty when they said nothing.
     */
    private String opinionText(LocalDate day) throws Exception {
        DiaryDay row = diaryDayService.findDay(day);
        if (row == null || row.getOpinion() == null || row.getOpinion().isBlank()) {
            return "";
        }
        StringBuilder text = new StringBuilder("\n\n");
        if (row.getAiNote() != null && !row.getAiNote().isBlank()) {
            text.append("Your evaluation of this day before, which my message may be about (the diary may have changed since):\n")
                    .append("<previous_evaluation>\n").append(row.getAiNote().strip()).append("\n</previous_evaluation>\n\n");
        }
        return text.append("My message to you about this day:\n<my_message>\n").append(row.getOpinion().strip())
                .append("\n</my_message>\nTake it into account and answer it: where I explain something, do not repeat the ")
                .append("criticism it settles; where the diary's numbers say otherwise, tell me so plainly.").toString();
    }

    @Override
    @NoTx
    public ChatAnswer chat(AI ai, LocalDate day, List<Selected> selection, List<LLMChatMessage> conversation,
                       Progress progress, BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("The chat needs a model");
        }
        List<LLMChatMessage> recent = new ArrayList<>();
        for (LLMChatMessage message : conversation) {
            if (message.getRole() == LLMRole.USER || message.getRole() == LLMRole.ASSISTANT) {
                recent.add(message);
            }
        }
        recent = new ArrayList<>(recent.subList(Math.max(0, recent.size() - MAX_CHAT_HISTORY), recent.size()));
        // the conversation starts with a question
        while (!recent.isEmpty() && recent.getFirst().getRole() != LLMRole.USER) {
            recent.removeFirst();
        }
        if (recent.isEmpty() || recent.getLast().getRole() != LLMRole.USER) {
            throw new IllegalArgumentException("The chat ends with the user's question");
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(systemPromptSource(), data(day, selection))));
        payload.addAll(recent);
        payload.getFirst().setContent(payload.getFirst().getContent() + "\n" + DiaryPrompts.INVENTORY_CHANGES);
        InventoryChanges changes = new InventoryChanges(false);
        String text = converse(ai, payload, diaryTools(selection).and(inventoryTools()).and(bound(changes)), progress,
                cancelled);
        return new ChatAnswer(text, List.copyOf(changes.proposed));
    }

    // --- the inventory ---

    @Override
    @NoTx
    public FunctionSet inventoryTools() {
        return inferenceServices.getFunctionRegistry().bind(InventoryTools.class, new InventoryLookups());
    }

    @Override
    @NoTx
    public FunctionSet inventoryChangeTools() {
        return bound(new InventoryChanges(true));
    }

    private FunctionSet bound(InventoryChanges changes) {
        return inferenceServices.getFunctionRegistry().bind(InventoryChangeTools.class, changes);
    }

    private final class InventoryLookups implements InventoryTools {

        private final Tools lookups = new Tools(List.of());

        @Override
        public void inventory(FunctionContinuation continuation, String part, String place, String words) {
            lookups.run(continuation, "inventory", () -> {
                StockAdvisorService.Part asked;
                try {
                    asked = StringUtils.isBlank(part) ? null
                            : StockAdvisorService.Part.valueOf(part.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("the part is all, expiring, waiting, leftovers or used_up");
                }
                return stockAdvisorService.inventoryText(new StockAdvisorService.Query(asked, place, words),
                        stockService.today(), false);
            });
        }

        @Override
        public void shoppingList(FunctionContinuation continuation) {
            lookups.run(continuation, "shopping_list", stockAdvisorService::shoppingText);
        }

        @Override
        public void cookableRecipes(FunctionContinuation continuation, Integer limit) {
            lookups.run(continuation, "cookable_recipes", () -> {
                LocalDate today = stockService.today();
                String nothing = stockAdvisorService.stateText(stockAdvisorService.state(today));
                return nothing != null ? nothing : stockAdvisorService.cookableText(stockAdvisorService.cookable(today),
                        limit == null || limit <= 0 ? 10 : Math.min(limit, 40));
            });
        }
    }

    /** Changes of the inventory: done at once for an agent, else only proposed. */
    private final class InventoryChanges implements InventoryChangeTools {

        private final boolean atOnce;
        private final List<StockProposal> proposed = new ArrayList<>();

        InventoryChanges(boolean atOnce) {
            this.atOnce = atOnce;
        }

        private void change(FunctionContinuation continuation, String name, Callable<StockProposal> change) {
            try {
                StockProposal proposal = change.call();
                if (atOnce) {
                    stockAdvisorService.apply(List.of(proposal));
                    continuation.complete("Done: " + stockAdvisorService.proposalText(proposal) + ".");
                } else {
                    boolean instead = proposed.removeIf(proposal::excludes);
                    proposed.add(proposal);
                    continuation.complete("Proposed, not done yet, the user confirms it below your answer"
                            + (instead ? " (in place of the earlier proposal for this food): " : ": ")
                            + stockAdvisorService.proposalText(proposal) + ".");
                }
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was " + (atOnce ? "changed" : "proposed") + ": " + e.getMessage());
            } catch (Exception e) {
                log.warn("{} failed", name, e);
                continuation.fail(e);
            }
        }

        @Override
        public void inventoryAdd(FunctionContinuation continuation, String food, String name, Double amount, String unit,
                                 Double packageGrams, String place, String until, String dateKind) {
            change(continuation, "inventory_add", () -> {
                Food found = StringUtils.isBlank(food) ? null : lookUp(food);
                if (found == null && !StringUtils.isBlank(food)) {
                    throw new IllegalArgumentException("there is no food " + food);
                }
                return stockAdvisorService.proposeAdd(found, name, amount, unit, packageGrams, place, until, dateKind);
            });
        }

        @Override
        public void inventoryTake(FunctionContinuation continuation, String item, String reason, Double amount) {
            change(continuation, "inventory_take", () -> stockAdvisorService.proposeTake(item, amount, reason));
        }

        @Override
        public void recipeCooked(FunctionContinuation continuation, String recipe, Double amount, String portion,
                                 Boolean store) {
            change(continuation, "recipe_cooked", () -> stockAdvisorService.proposeCooked(lookUp(recipe), amount, portion,
                    store));
        }

        @Override
        public void shoppingAdd(FunctionContinuation continuation, String food, String name, Double amount, String unit,
                                Double packageGrams) {
            change(continuation, "shopping_add", () -> {
                Food found = StringUtils.isBlank(food) ? null : lookUp(food);
                if (found == null && !StringUtils.isBlank(food)) {
                    throw new IllegalArgumentException("there is no food " + food);
                }
                return stockAdvisorService.proposeBuy(found, name, amount, unit, packageGrams);
            });
        }

        @Override
        public void planRecipe(FunctionContinuation continuation, String recipe, String day, Double amount, String portion,
                               Boolean shopping) {
            change(continuation, "plan_recipe", () -> stockAdvisorService.proposePlan(lookUp(recipe), amount, portion, day,
                    shopping));
        }

        @Override
        public void inventoryMove(FunctionContinuation continuation, String item, String place, Double amount,
                                  Boolean frozen, String until, String dateKind) {
            change(continuation, "inventory_move", () -> stockAdvisorService.proposeMove(item, place, amount, frozen, until,
                    dateKind));
        }
    }

    // --- what to eat and what to cook ---

    /** How many days back what the user usually eats and the gaps look. */
    private static final int USUAL_MEALS_DAYS = 28;
    private static final int GAP_DAYS = 7;
    private static final int GAPS = 8;
    private static final int MAX_IDEAS = 6;
    /** How many of the recipes the model picks from. */
    private static final int COOKABLE = 30;

    private static String wishText(String wish) {
        return StringUtils.isBlank(wish) ? "" : " I would like: " + StringUtils.left(wish.strip(), MAX_WISH);
    }

    private String gapsText(LocalDate today) throws Exception {
        StatisticsService.Gaps gaps = statisticsService.gaps(today, GAP_DAYS);
        if (gaps.finishedDays() < StatisticsService.GAP_MIN_DAYS) {
            return "Not known: too few finished days in the last week.";
        }
        List<String> lines = new ArrayList<>();
        for (StatisticsService.Gap gap : gaps.gaps().subList(0, Math.min(GAPS, gaps.gaps().size()))) {
            lines.add(name(gap.nutrient()) + " " + num(gap.average()) + " of " + num(gap.minimum()) + " "
                    + gap.nutrient().getUnit().getSymbol());
        }
        return lines.isEmpty() ? "None." : "On average over the last week: " + String.join(", ", lines) + ".";
    }

    @Override
    @NoTx
    public MealsAnswer suggestMeals(AI ai, LocalDate day, String wish, List<String> without, Progress progress,
                                    BooleanSupplier cancelled) throws Exception {
        LocalDate today = stockService.today();
        LocalDate asked = day == null || day.isBefore(today) ? today : day;
        double burned = exerciseService.findDays(asked, asked).stream().mapToDouble(Exercise::getEnergy).sum();
        Double budget = diaryDayService.budget(asked, burned, energyProfileService.profile());
        Double left = budget == null ? null
                : budget - diaryEntryService.totals(asked, asked).getOrDefault(Nutrient.ENERGY, 0.0);
        StockState state = stockAdvisorService.state(asked);
        if (state != StockState.FOOD) {
            return new MealsAnswer(state, null, List.of(), left);
        }
        if (ai == null) {
            throw new IllegalArgumentException("The suggestions need a model");
        }
        DiaryTemplateData data = data(asked, List.of());
        data.setInventory(stockAdvisorService.inventoryText(StockAdvisorService.Query.EVERYTHING, asked, true));
        data.setNutrientGaps(gapsText(today));
        data.setUsualMeals(usualMealsText(today.minusDays(USUAL_MEALS_DAYS), today.minusDays(1)));
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(mealsPromptSource(), data)));
        payload.add(LLMChatMessage.of(LLMRole.USER, "What should I eat?" + wishText(wish)
                + (without == null || without.isEmpty() ? "" : "\nI have seen these and want something else: "
                + String.join("; ", without))));
        MealToolsImpl tools = new MealToolsImpl(asked, left);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(MealTools.class, tools), progress,
                cancelled);
        return new MealsAnswer(state, text, tools.ideas, left);
    }

    private final class MealToolsImpl implements MealTools {

        private final Tools lookups = new Tools(List.of());
        private final LocalDate day;
        private final Double left;
        private List<MealIdea> ideas = List.of();

        MealToolsImpl(LocalDate day, Double left) {
            this.day = day;
            this.left = left;
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void suggestMeals(FunctionContinuation continuation, List<MealRequest> meals) {
            lookups.run(continuation, "suggest_meals", () -> suggest(meals == null ? List.of() : meals));
        }

        private String suggest(List<MealRequest> requests) throws Exception {
            List<MealGroup> groups = setting().getMealGroups();
            List<MealIdea> made = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            for (MealRequest request : requests) {
                String title = StringUtils.isBlank(request.title()) ? "Suggestion " + (made.size() + 1)
                        : request.title().strip();
                try {
                    List<MealFood> foods = new ArrayList<>();
                    for (MealTools.FoodRequest food : request.foods() == null ? List.<MealTools.FoodRequest>of() : request.foods()) {
                        foods.add(mealFood(food));
                    }
                    if (foods.isEmpty()) {
                        throw new IllegalArgumentException("it has no food");
                    }
                    made.add(new MealIdea(title, blankToNull(request.why()), MealGroup.resolve(groups, request.meal()),
                            List.copyOf(foods)));
                } catch (IllegalArgumentException e) {
                    errors.add("\"" + title + "\": " + e.getMessage());
                }
            }
            if (!errors.isEmpty()) {
                return "Nothing was shown, correct these and give all the suggestions again.\n" + String.join("\n", errors);
            }
            ideas = List.copyOf(made.subList(0, Math.min(MAX_IDEAS, made.size())));
            if (ideas.isEmpty()) {
                return "No suggestions are shown now.";
            }
            StringBuilder text = new StringBuilder("Shown to the user:\n");
            for (MealIdea idea : ideas) {
                Map<Nutrient, Double> sum = new EnumMap<>(Nutrient.class);
                idea.entries().forEach(entry -> entry.values().forEach((nutrient, value) ->
                        sum.merge(nutrient, value, Double::sum)));
                text.append("- ").append(idea.title()).append(": ").append(macros(sum));
                if (left != null) {
                    double after = left - idea.value(Nutrient.ENERGY);
                    text.append("; ").append(after >= 0 ? kcal(after) + " of the budget left after it"
                            : "goes " + kcal(-after) + " OVER the day's budget: make it smaller, or say so");
                }
                for (MealFood food : idea.foods()) {
                    if (food.past()) {
                        text.append("; ").append(food.entry().food().getName())
                                .append(" is past its best before: say so");
                    }
                }
                text.append('\n');
            }
            return text.toString();
        }

        /** The food of a suggestion, which has to be at home, and enough of it. */
        private MealFood mealFood(MealTools.FoodRequest request) throws Exception {
            Food asked = lookUp(request.food());
            if (asked == null) {
                throw new IllegalArgumentException("there is no food " + request.food());
            }
            if (asked.isRecipe()) {
                Batch stored = stockAdvisorService.leftover(asked, day);
                if (stored == null) {
                    throw new IllegalArgumentException(asked.getName() + " is not stored at home (or past its day)");
                }
                double grams = amountOf(request, null, asked);
                Double there = batchService.remaining(stored);
                enough(asked, grams, there);
                return new MealFood(proposed(asked, grams, null, null), null, stored, stored.getUseBy(), false);
            }
            List<StockService.Lot> lots = stockAdvisorService.edible(asked, day);
            if (lots.isEmpty()) {
                throw new IllegalArgumentException(asked.getName() + " is not in the inventory, or spoiled");
            }
            StockService.Lot first = lots.getFirst();
            // the food as the inventory has it: the user's version of a database's one
            Food food = first.item().getFood();
            Double one = first.item().isStaple() || first.item().getUnit() == StockUnit.GRAMS ? null
                    : StockService.measureOfOne(first.item());
            double amount = amountOf(request, one, food);
            Double there = 0.0;
            for (StockService.Lot lot : lots) {
                Double measure = lot.measure();
                there = there == null || measure == null ? null : Double.valueOf(there + measure);
            }
            enough(food, amount, there);
            LocalDate until = first.item().getUntil();
            return new MealFood(proposed(food, amount, one != null && request.packages() != null ? request.packages() : null,
                    one), first, null, until, first.item().isPast(day));
        }

        private double amountOf(MealTools.FoodRequest request, Double one, Food food) {
            Double amount = request.packages() != null && request.packages() > 0 && one != null ? Double.valueOf(
                    request.packages() * one) : request.grams();
            if (amount == null || !(amount > 0)) {
                throw new IllegalArgumentException("give the grams of " + food.getName() + (one == null
                        ? " (it is not counted in packages of a known size)" : ", or its packages"));
            }
            return Math.round(amount * 10) / 10.0;
        }

        private void enough(Food food, double amount, Double there) {
            // a little more than the rounded number the model read is all of it
            if (there != null && amount > there * 1.02 + 0.5) {
                throw new IllegalArgumentException("there is only " + num(there) + " " + (food.isPerUnit() ? unitOf(food)
                        : "g") + " of " + food.getName());
            }
        }

        private Proposed proposed(Food food, double amount, Double packages, Double one) throws Exception {
            Amounts.Resolved resolved = Amounts.resolve(food, amount, null);
            Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
            foodService.getNutrients(food).forEach((nutrient, value) -> values.put(nutrient, value * resolved.factor()));
            java.text.NumberFormat format = java.text.NumberFormat.getNumberInstance(loc.getLocale());
            format.setMaximumFractionDigits(1);
            String unit = " " + (food.isPerUnit() ? unitOf(food) : "g");
            String all = format.format(amount) + unit;
            java.text.NumberFormat count = java.text.NumberFormat.getNumberInstance(loc.getLocale());
            count.setMaximumFractionDigits(2);
            String text = packages == null ? all : count.format(packages) + " × " + format.format(one) + unit
                    + (packages == 1 ? "" : " (" + all + ")");
            return new Proposed(food, amount, null, text, resolved.grams(), values, null);
        }
    }

    @Override
    @NoTx
    public CookAnswer suggestCooking(AI ai, String wish, Progress progress, BooleanSupplier cancelled) throws Exception {
        LocalDate today = stockService.today();
        StockState state = stockAdvisorService.state(today);
        List<StockAdvisorService.RecipeMatch> matches = state != StockState.FOOD ? List.of()
                : stockAdvisorService.cookable(today);
        if (matches.isEmpty()) {
            return new CookAnswer(state, null, List.of());
        }
        if (ai == null) {
            throw new IllegalArgumentException("The suggestions need a model");
        }
        DiaryTemplateData data = data(today, List.of());
        data.setInventory(stockAdvisorService.inventoryText(StockAdvisorService.Query.EVERYTHING, today, false));
        data.setCookable(stockAdvisorService.cookableText(matches, COOKABLE));
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(cookingPromptSource(), data)));
        payload.add(LLMChatMessage.of(LLMRole.USER, "What can I cook?" + wishText(wish)));
        CookToolsImpl tools = new CookToolsImpl(matches, today);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(CookTools.class, tools), progress,
                cancelled);
        return new CookAnswer(state, text, tools.ideas);
    }

    private final class CookToolsImpl implements CookTools {

        private final Tools lookups = new Tools(List.of());
        private final List<StockAdvisorService.RecipeMatch> matches;
        private final LocalDate day;
        private List<CookIdea> ideas = List.of();

        CookToolsImpl(List<StockAdvisorService.RecipeMatch> matches, LocalDate day) {
            this.matches = matches;
            this.day = day;
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void pickRecipes(FunctionContinuation continuation, List<CookRequest> recipes) {
            lookups.run(continuation, "pick_recipes", () -> pick(recipes == null ? List.of() : recipes));
        }

        private String pick(List<CookRequest> requests) throws Exception {
            List<CookIdea> made = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            for (CookRequest request : requests) {
                try {
                    CookIdea idea = idea(request);
                    if (made.stream().noneMatch(one -> one.match() == idea.match())) {
                        made.add(idea);
                    }
                } catch (IllegalArgumentException e) {
                    errors.add("Recipe " + request.recipe() + ": " + e.getMessage());
                }
            }
            if (!errors.isEmpty()) {
                return "Nothing was shown, correct these and give all the recipes again.\n" + String.join("\n", errors);
            }
            ideas = List.copyOf(made.subList(0, Math.min(MAX_IDEAS, made.size())));
            StringBuilder text = new StringBuilder(ideas.isEmpty() ? "No recipes are shown now." : "Shown to the user:\n");
            for (CookIdea idea : ideas) {
                List<String> missing = idea.match().ingredients().stream()
                        .filter(one -> one.have() != StockAdvisorService.Have.HAVE && idea.covers().stream()
                                .noneMatch(cover -> cover.ingredient() == one.food()))
                        .map(one -> one.food().getName() + (one.have() == StockAdvisorService.Have.PARTLY ? " (partly there)"
                                : "")).toList();
                text.append("- ").append(idea.match().recipe().getName()).append(": ")
                        .append(missing.isEmpty() ? "nothing is missing" : "still missing " + String.join(", ", missing))
                        .append('\n');
            }
            return text.toString();
        }

        private CookIdea idea(CookRequest request) throws Exception {
            Food recipe = lookUp(request.recipe());
            StockAdvisorService.RecipeMatch match = recipe == null ? null : matches.stream()
                    .filter(one -> one.recipe().getId().equals(recipe.getId())).findFirst().orElse(null);
            if (match == null) {
                throw new IllegalArgumentException("it is not one of the recipes of the list");
            }
            List<Cover> covers = new ArrayList<>();
            for (CoverRequest cover : request.covers() == null ? List.<CoverRequest>of() : request.covers()) {
                Food ingredient = lookUp(cover.ingredient());
                StockAdvisorService.Ingredient lacking = ingredient == null ? null : match.ingredients().stream()
                        .filter(one -> one.food().getId().equals(ingredient.getId())).findFirst().orElse(null);
                if (lacking == null) {
                    throw new IllegalArgumentException(cover.ingredient() + " is not one of its ingredients");
                }
                if (lacking.have() == StockAdvisorService.Have.HAVE) {
                    // it is there: nothing to cover
                    continue;
                }
                StockService.Lot lot = StringUtils.isBlank(cover.item()) ? null : stockAdvisorService.lotOf(cover.item());
                if (lot != null && (lot.item().isSpoiled(day) || lot.isEmpty() || lot.item().isStaple()
                        && lot.item().getLevel() == com.github.enerccio.nomd.domain.collections.StapleLevel.OUT)) {
                    throw new IllegalArgumentException(cover.item() + " is spoiled or used up");
                }
                boolean guess = "same_kind".equalsIgnoreCase(StringUtils.strip(cover.kind()));
                if (guess && lot == null) {
                    throw new IllegalArgumentException("same_kind names the item at home it is");
                }
                covers.add(new Cover(lacking.food(), lot, guess, blankToNull(cover.note())));
            }
            return new CookIdea(match, blankToNull(request.why()), List.copyOf(covers));
        }
    }

    // --- the cooking planner ---

    private static final int FOUND_FOODS = 4;
    private static final int SEARCHED_FOODS = 60;
    private static final int MAX_NAMES = 40;
    private static final int MAX_QUESTIONS = 3;
    private static final int MAX_CHOICES = 8;
    private static final int MAX_DISHES = 20;
    private static final java.util.regex.Pattern ADDRESS = java.util.regex.Pattern.compile("https?://[^\\s<>\"'\\])]+");

    @Override
    public String plannerPromptSource() throws Exception {
        String own = setting().getPlannerPrompt();
        return own == null || own.isBlank() ? DiaryPrompts.PLANNER : own;
    }

    @Override
    @NoTx
    public PlannerAnswer plannerTurn(AI ai, PlannerTurn turn, Progress progress, BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("The cooking planner needs a model");
        }
        List<RecipeChat.Message> messages = turn.messages();
        if (messages.isEmpty() || !"user".equals(messages.getLast().role())) {
            throw new IllegalArgumentException("The conversation ends with the user's message");
        }
        LocalDate today = stockService.today();
        List<LLMChatMessage> payload = new ArrayList<>();
        // what changes from turn to turn goes with the user's messages, which keep it: each request starts with the one before
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(plannerPromptSource(), data(today, List.of()))));
        String told = plannerContext(today, turn);
        for (int i = 0; i < messages.size(); i++) {
            RecipeChat.Message message = messages.get(i);
            LLMChatMessage said = LLMChatMessage.of("user".equals(message.role()) ? LLMRole.USER : LLMRole.ASSISTANT,
                    message.text());
            payload.add(withRecipe(said, i == messages.size() - 1 ? told : message.recipe()));
        }
        WebPages pages = new WebPages(turn.pages());
        messages.forEach(message -> pages.foundIn(message.text() + " " + message.recipe()));
        PlannerToolsImpl tools = new PlannerToolsImpl(turn.dishes(), pages);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(PlannerTools.class, tools)
                .and(inventoryTools()), progress, cancelled, pages);
        String asked = tools.questions.isEmpty() ? null : "(You asked with answers to tap: " + String.join("; ",
                tools.questions.stream().map(question -> question.question() + " [" + String.join(" / ",
                        question.choices().stream().map(choice -> choice.text() + (choice.url() == null ? ""
                                : " " + choice.url())).toList()) + "]").toList()) + ")";
        return new PlannerAnswer(text, told, asked, List.copyOf(tools.questions), List.copyOf(tools.dishes),
                List.copyOf(pages.read));
    }

    /** The day and the dishes; a dish the conversation was told the same way before is only named. */
    private String plannerContext(LocalDate today, PlannerTurn turn) throws Exception {
        StringBuilder text = new StringBuilder("## Now (added by nomd)\nToday is ").append(today.getDayOfWeek()
                .getDisplayName(TextStyle.FULL, Locale.ENGLISH)).append(' ').append(today).append('.');
        if (turn.dishes().isEmpty()) {
            return text.append(" No dishes on the screen yet.").toString();
        }
        for (PlannedDish dish : turn.dishes()) {
            String lines = dishText(dish);
            String title = "\n### Dish " + dish.number() + "\n";
            String before = null;
            for (RecipeChat.Message message : turn.messages()) {
                int at = message.recipe() == null ? -1 : message.recipe().indexOf(title);
                if (at >= 0 && !message.recipe().startsWith("As told before", at + title.length())) {
                    before = message.recipe().substring(at);
                }
            }
            text.append(title).append(before != null && before.startsWith(title + lines) ? "As told before." : lines);
        }
        return text.toString();
    }

    private String dishText(PlannedDish dish) throws Exception {
        StringBuilder text = new StringBuilder(dish.name()).append(switch (dish.state()) {
            case PROPOSED -> ": on a card, not confirmed.";
            case CONFIRMED -> ": confirmed and saved.";
            case DROPPED -> ": dropped.";
        });
        if (dish.saved() != null) {
            Food saved = dishService.food(dish.saved());
            text.append(saved == null ? " Its recipe was deleted since." : " Its recipe is " + label(saved) + ".");
        }
        if (!dish.isProposed()) {
            return text.append('\n').toString();
        }
        text.append("\nCooked: ").append(num(dish.portions())).append(dish.servings() == null ? " × the whole recipe"
                : " portions (the recipe makes " + num(dish.servings()) + ")").append(", ")
                .append(dish.day() == null ? "some day" : dish.day());
        if (dish.recipe() != null) {
            Food own = dishService.food(dish.recipe());
            text.append("\nThe user's recipe").append(dish.isAsItIs() ? " as it is" : ", changed").append(": ")
                    .append(own == null ? "deleted since" : label(own));
        }
        if (dish.source() != null) {
            text.append("\nSource: ").append(dish.source());
        }
        for (DishLine line : dish.ingredients() == null ? List.<DishLine>of() : dish.ingredients()) {
            Food food = dishService.food(line.food());
            Portion portion = food == null || line.portion() == null ? null : food.getPortion(line.portion());
            text.append("\n- ").append(food == null ? line.name() + " (no food)" : food.getName() + " [food "
                    + DiaryAssistantService.foodId(food) + "]").append(", ").append(num(line.amount()))
                    .append(portion == null ? " g" : " × " + portion.name());
            if (line.insteadOf() != null) {
                text.append(", instead of ").append(line.insteadOf());
            }
        }
        if (dish.ingredients() != null && dish.steps() != null) {
            text.append("\nSteps:\n").append(dish.steps());
        }
        return text.append('\n').toString();
    }

    /** The pages of the web of one conversation: those read, and every address the model may show the user. */
    private static final class WebPages {

        private final LinkedHashSet<String> read = new LinkedHashSet<>();
        private final Set<String> known = new HashSet<>();

        WebPages(List<String> before) {
            before.forEach(this::read);
        }

        synchronized void read(String url) {
            read.add(url);
            known.add(plain(url));
        }

        synchronized void foundIn(String text) {
            java.util.regex.Matcher matcher = ADDRESS.matcher(text);
            while (matcher.find()) {
                known.add(plain(matcher.group()));
            }
        }

        synchronized boolean isKnown(String url) {
            return known.contains(plain(url));
        }

        synchronized boolean isRead(String url) {
            return read.stream().anyMatch(one -> plain(one).equals(plain(url)));
        }

        /** An address without what does not tell pages apart. */
        private static String plain(String url) {
            String plain = url.strip().replaceFirst("(?i)^https?://", "").replaceFirst("(?i)^www\\.", "")
                    .replaceFirst("#.*$", "").replaceFirst("[?&]utm_.*$", "").replaceFirst("[/.,;:]+$", "");
            int path = plain.indexOf('/');
            return path < 0 ? plain.toLowerCase(Locale.ROOT)
                    : plain.substring(0, path).toLowerCase(Locale.ROOT) + plain.substring(path);
        }
    }

    /** Only an address of the web is ever shown as a link. */
    private static String address(String url) {
        String text = blankToNull(url);
        if (text != null && !text.matches("(?i)https?://[^\\s<>\"']+")) {
            throw new IllegalArgumentException("not an address of a page: " + url);
        }
        return text;
    }

    /** The ingredients of a request, their foods looked up. */
    private List<DishLine> dishLines(List<PlannerTools.IngredientRequest> requests) throws Exception {
        List<DishLine> lines = new ArrayList<>();
        for (PlannerTools.IngredientRequest request : requests) {
            Food food = StringUtils.isBlank(request.food()) ? null : lookUp(request.food());
            if (food == null && !StringUtils.isBlank(request.food())) {
                throw new IllegalArgumentException("there is no food " + request.food());
            }
            if (food == null && StringUtils.isBlank(request.name())) {
                throw new IllegalArgumentException("an ingredient has a food, or a name when no food fits");
            }
            if (request.amount() == null || !(request.amount() > 0)) {
                throw new IllegalArgumentException("the amount of " + (food == null ? request.name() : food.getName())
                        + " is missing");
            }
            if (food == null && !StringUtils.isBlank(request.portion())) {
                throw new IllegalArgumentException("give " + request.name() + " in grams: it has no portions");
            }
            Portion portion = food == null ? null : portionOf(food, request.portion());
            String insteadOf = blankToNull(request.insteadOf());
            lines.add(new DishLine(food == null ? null : DishService.idOf(food), food == null ? plainName(request.name())
                    : null, request.amount(), portion == null ? null : portion.key(), insteadOf,
                    insteadOf == null ? null : blankToNull(request.effect())));
        }
        return lines;
    }

    /** The name of an ingredient without a food; given as to find_ingredients (sour cream|kyslá smotana), the user's of them. */
    private String plainName(String name) {
        String[] names = name.split("\\|");
        return names.length < 2 ? name.strip() : names["en".equals(loc.getCurrentLanguage().code()) ? 0 : names.length - 1].strip();
    }

    private static DishOrigin writtenBy(String text) {
        return switch (StringUtils.defaultString(text).strip().toLowerCase(Locale.ROOT)) {
            case "user" -> DishOrigin.USER;
            case "model" -> DishOrigin.MODEL;
            default -> throw new IllegalArgumentException("say where the recipe comes from: source (the page you read), recipe "
                    + "(the user's own), or writtenBy user or model");
        };
    }

    private final class PlannerToolsImpl implements PlannerTools {

        private final Tools lookups = new Tools(List.of());
        private final List<PlannedDish> dishes;
        private final WebPages pages;
        private final List<PlannerQuestion> questions = new ArrayList<>();

        PlannerToolsImpl(List<PlannedDish> dishes, WebPages pages) {
            this.dishes = new ArrayList<>(dishes);
            this.pages = pages;
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void findIngredients(FunctionContinuation continuation, List<String> names) {
            lookups.run(continuation, "find_ingredients", () -> find(names == null ? List.of() : names));
        }

        private String find(List<String> names) throws Exception {
            if (names.isEmpty() || names.size() > MAX_NAMES) {
                throw new IllegalArgumentException("give 1 to " + MAX_NAMES + " names");
            }
            LocalDate today = stockService.today();
            List<StockService.Lot> home = stockService.stock().stream().filter(lot -> !lot.item().isSpoiled(today)).toList();
            StringBuilder text = new StringBuilder();
            for (String asked : names) {
                Map<String, Food> found = new LinkedHashMap<>();
                Map<String, String> atHome = new LinkedHashMap<>();
                String[] words = StringUtils.defaultString(asked).split("\\|");
                for (String name : words) {
                    if (name.isBlank()) {
                        continue;
                    }
                    for (StockService.Lot lot : home) {
                        Food food = lot.item().getFood();
                        if (food == null) {
                            if (isLike(name, lot.item().getName())) {
                                atHome.put("#" + lot.item().getId(), "\"" + lot.item().getName() + "\" (only a name)");
                            }
                        } else if (isLike(name, food.getName() + " " + String.join(" ", food.getTranslatedNames().values())
                                + " " + String.join(" ", food.getAliases()))) {
                            found.putIfAbsent(food.sameUuid(), food);
                        }
                    }
                }
                for (int i = 0; i < words.length; i++) {
                    // the databases are searched in their language: another one's word is something else there (soľ, sole)
                    boolean first = i == 0;
                    for (Food food : words[i].isBlank() ? List.<Food>of() : plainFirst(words[i].strip()).stream()
                            .filter(food -> first || found.isEmpty() || food.getId() != null).limit(FOUND_FOODS).toList()) {
                        found.putIfAbsent(food.sameUuid() == null ? DishService.idOf(food) : food.sameUuid(), food);
                    }
                }
                text.append("## ").append(asked).append('\n');
                atHome.forEach((number, name) -> text.append("- AT HOME ").append(number).append(' ').append(name).append('\n'));
                found.values().stream().limit(FOUND_FOODS * 2).forEach(food -> text.append(foundLine(food, home)));
                if (found.isEmpty() && atHome.isEmpty()) {
                    text.append("No food matches: try another name, or give only the name.\n");
                }
            }
            return text.toString();
        }

        /** The foods of the name, those that are it and nothing more first: "Salt, table" before "Celery salt". */
        private List<Food> plainFirst(String name) throws Exception {
            String wanted = ShopTexts.text(name.split(",")[0]);
            return foodService.search(name, SEARCHED_FOODS).stream().sorted(Comparator.comparingInt(food ->
                    food.getId() != null ? 0 : ShopTexts.text(food.getName().split(",")[0]).equals(wanted) ? 1 : 2)).toList();
        }

        /** Whether every word is in the text, case and accents aside. */
        private static boolean isLike(String words, String text) {
            String in = " " + ShopTexts.text(text);
            String[] wanted = ShopTexts.text(words).split(" ");
            return ShopTexts.text(words).length() > 2 && Arrays.stream(wanted).allMatch(word -> in.contains(" " + word));
        }

        private String foundLine(Food food, List<StockService.Lot> home) {
            Double energy;
            try {
                energy = foodService.getNutrients(food).get(Nutrient.ENERGY);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            StringBuilder text = new StringBuilder("- ").append(describe(food)).append(": ").append(energy == null
                    ? "energy unknown" : kcal(energy) + " per " + (food.isPerUnit() ? unitOf(food) : "100 g"));
            List<String> portions = food.getPortions().stream().filter(portion -> portion.grams() != null).limit(4)
                    .map(portion -> portion.name() + " = " + num(portion.grams()) + " g").toList();
            if (!portions.isEmpty()) {
                text.append("; portions: ").append(String.join(", ", portions));
            }
            for (StockService.Lot lot : home) {
                if (food.sameUuid() != null && lot.item().getFood() != null
                        && food.sameUuid().equals(lot.item().getFood().sameUuid())) {
                    text.append("; AT HOME #").append(lot.item().getId());
                    if (lot.measure() != null) {
                        text.append(' ').append(num(lot.measure())).append(" g");
                    }
                }
            }
            return text.append('\n').toString();
        }

        @Override
        public void askUser(FunctionContinuation continuation, List<QuestionRequest> requests) {
            lookups.run(continuation, "ask_user", () -> ask(requests == null ? List.of() : requests));
        }

        private String ask(List<QuestionRequest> requests) {
            if (requests.isEmpty() || requests.size() > MAX_QUESTIONS) {
                throw new IllegalArgumentException("ask one to " + MAX_QUESTIONS + " questions");
            }
            List<PlannerQuestion> made = new ArrayList<>();
            for (QuestionRequest request : requests) {
                if (StringUtils.isBlank(request.question())) {
                    throw new IllegalArgumentException("a question is empty");
                }
                List<PlannerQuestion.Choice> choices = new ArrayList<>();
                for (ChoiceRequest choice : request.choices() == null ? List.<ChoiceRequest>of() : request.choices()) {
                    if (StringUtils.isBlank(choice.text()) || choices.size() >= MAX_CHOICES) {
                        continue;
                    }
                    String url = address(choice.url());
                    if (url != null && !pages.isKnown(url)) {
                        throw new IllegalArgumentException("the web search did not give the address " + url
                                + ": show only pages it found");
                    }
                    choices.add(new PlannerQuestion.Choice(StringUtils.left(choice.text().strip(), 200),
                            StringUtils.left(blankToNull(choice.detail()), 300), url));
                }
                made.add(new PlannerQuestion(StringUtils.left(request.question().strip(), 300), choices,
                        Boolean.TRUE.equals(request.several())));
            }
            questions.clear();
            questions.addAll(made);
            return "Shown to the user, who answers in the next message. End your turn now, with at most a sentence.";
        }

        @Override
        public void proposeDish(FunctionContinuation continuation, Integer dish, String name, String recipe,
                                List<IngredientRequest> ingredients, Double servings, String steps, String source,
                                String writtenBy, Double portions, String day, List<StandInRequest> atHome) {
            lookups.run(continuation, "propose_dish", () -> {
                try {
                    return propose(dish, name, recipe, ingredients, servings, steps, source, writtenBy, portions, day, atHome);
                } catch (IllegalArgumentException e) {
                    return "The card did not change: " + e.getMessage();
                }
            });
        }

        private String propose(Integer number, String name, String recipe, List<IngredientRequest> ingredients,
                               Double servings, String steps, String source, String writtenBy, Double portions, String day,
                               List<StandInRequest> atHome) throws Exception {
            int at = -1;
            for (int i = 0; i < dishes.size(); i++) {
                PlannedDish one = dishes.get(i);
                // the same dish without its number is that dish
                if (number != null ? one.number() == number : one.isProposed() && one.name().equalsIgnoreCase(
                        StringUtils.defaultString(name).strip())) {
                    at = i;
                }
            }
            if (number != null && at < 0) {
                throw new IllegalArgumentException("there is no dish " + number + " (leave the number out for a new one)");
            }
            PlannedDish before = at < 0 ? null : dishes.get(at);
            if (before != null && before.state() == DishState.CONFIRMED) {
                throw new IllegalArgumentException("dish " + before.number() + " is saved already: the user changes it on the "
                        + "recipe's page; leave the number out for another dish");
            }
            if (before == null && dishes.size() >= MAX_DISHES) {
                throw new IllegalArgumentException("this conversation has enough dishes: the user starts a new one");
            }
            Food own = StringUtils.isBlank(recipe) ? null : lookUp(recipe);
            if (own == null && !StringUtils.isBlank(recipe) || own != null && (!own.isRecipe() || own.isShared())) {
                throw new IllegalArgumentException(recipe + " is not a recipe of the user's");
            }
            String page = address(source);
            if (page != null && !pages.isRead(page)) {
                throw new IllegalArgumentException("the page " + page + " was not read in this conversation: read it with "
                        + "read_web_page first and take the recipe from it");
            }
            // where it comes from: said now, else as it was
            boolean said = own != null || page != null || !StringUtils.isBlank(writtenBy);
            DishOrigin origin = page != null ? DishOrigin.WEB : own != null ? DishOrigin.RECIPE
                    : said || before == null ? writtenBy(writtenBy) : before.origin();
            String base = own != null ? own.getUuid() : said || before == null ? null : before.recipe();
            String from = page != null ? page : said || before == null ? null : before.source();
            List<DishLine> lines = ingredients != null && !ingredients.isEmpty() ? dishLines(ingredients)
                    : before == null || own != null && !own.getUuid().equals(before.recipe()) ? null : before.ingredients();
            List<DishStandIn> standIns = before == null ? List.of() : before.standIns();
            if (atHome != null) {
                standIns = new ArrayList<>();
                for (StandInRequest one : atHome) {
                    Food ingredient = lookUp(one.ingredient());
                    if (ingredient == null) {
                        throw new IllegalArgumentException("there is no food " + one.ingredient());
                    }
                    StockItem item = stockAdvisorService.lotOf(one.item()).item();
                    if (item.getFood() != null) {
                        // what is only a name at home is asked about on the card
                        standIns.add(new DishStandIn(DishService.idOf(ingredient), item.getUuid(), true));
                    }
                }
            } else if (ingredients != null) {
                standIns = List.of();
            }
            String on = StringUtils.isBlank(day) ? before == null ? null : before.day()
                    : day.strip().matches("(?i)none|null|some day") ? null : day.strip();
            Double makes = servings != null ? servings : before == null ? null : before.servings();
            PlannedDish dish = dishService.check(new PlannedDish(before != null ? before.number()
                    : dishes.stream().mapToInt(PlannedDish::number).max().orElse(0) + 1,
                    before != null ? before.key() : UUID.randomUUID().toString(), DishState.PROPOSED,
                    !StringUtils.isBlank(name) ? name : before == null || own != null ? null : before.name(), base, lines, makes,
                    !StringUtils.isBlank(steps) ? steps : before == null ? null : before.steps(), from, origin,
                    portions != null ? portions : before == null || servings != null ? null : before.portions(), on, standIns,
                    null, null));
            String answer = dishService.text(dishService.card(dish));
            if (at < 0) {
                dishes.add(dish);
            } else {
                dishes.set(at, dish);
            }
            return "On the user's card, not saved yet.\n" + answer;
        }

        @Override
        public void dropDish(FunctionContinuation continuation, Integer dish) {
            lookups.run(continuation, "drop_dish", () -> {
                for (int i = 0; i < dishes.size(); i++) {
                    if (dish != null && dishes.get(i).number() == dish && dishes.get(i).isProposed()) {
                        dishes.set(i, dishes.get(i).in(DishState.DROPPED));
                        return "Dropped.";
                    }
                }
                throw new IllegalArgumentException("there is no dish " + dish + " to drop");
            });
        }
    }

    @Override
    @NoTx
    public FunctionSet recipeSaveTools() {
        Tools lookups = new Tools(List.of());
        RecipeSaveTools tools = (continuation, name, ingredients, servings, steps, source, recipe, writtenBy) ->
                lookups.run(continuation, "save_recipe", () -> {
                    if (ingredients == null || ingredients.isEmpty()) {
                        throw new IllegalArgumentException("the ingredients are missing");
                    }
                    Food own = StringUtils.isBlank(recipe) ? null : lookUp(recipe);
                    if (own == null && !StringUtils.isBlank(recipe)) {
                        throw new IllegalArgumentException(recipe + " is not a recipe of the user's");
                    }
                    String page = address(source);
                    PlannedDish dish = new PlannedDish(1, null, DishState.PROPOSED, name, own == null ? null : own.getUuid(),
                            dishLines(ingredients), servings, steps, page, page != null ? DishOrigin.WEB
                            : own != null ? DishOrigin.RECIPE : writtenBy(writtenBy), null, null, List.of(), null, null);
                    String card = dishService.text(dishService.card(dishService.check(dish)));
                    Food saved = dishService.save(dish);
                    return "Saved " + label(saved) + ".\n" + card.substring(card.indexOf('\n') + 1);
                });
        return inferenceServices.getFunctionRegistry().bind(RecipeSaveTools.class, tools);
    }

    // --- the review of a period ---

    /** How many earlier reviews the review's system prompt lists. */
    private static final int PAST_REVIEWS = 5;

    @Override
    public DiaryTemplateData reviewData(ReviewPeriod period, LocalDate from, LocalDate to, String question)
            throws Exception {
        checkRange(from, to);
        LocalDate today = setting().dayOf(LocalDateTime.now());
        DiaryTemplateData data = data(to.isAfter(today) ? today : to, List.of());
        data.setReviewPeriod(periodName(period));
        data.setReviewFrom(from.toString());
        data.setReviewTo(to.toString());
        String days = rangeText(from, to);
        if (to.isAfter(today)) {
            days += "\n\nThe period is not over: today is " + today + ", the days after it are still to come.";
        }
        data.setReviewDays(days + abroadText(from, to));
        data.setCountry(countryText(setting().getCountry(), setting().getCountry()));
        data.setReviewQuestion(question == null || question.isBlank() ? "" : "I also ask: " + question.strip());
        data.setPastReviews(pastReviewsText());
        return data;
    }

    @Override
    @NoTx
    public Review review(AI ai, ReviewPeriod period, LocalDate from, LocalDate to, String question, Progress progress,
                         BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("The review needs a model");
        }
        ReviewPeriod kind = period == null ? ReviewPeriod.DAYS : period;
        DiaryTemplateData data = reviewData(kind, from, to, question);
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(reviewSystemPromptSource(), data)));
        payload.add(LLMChatMessage.of(LLMRole.USER, render(reviewPromptSource(), data)));
        FunctionSet tools = diaryTools(List.of()).and(inferenceServices.getFunctionRegistry()
                .bind(ReviewTools.class, new ReviewToolsImpl()));
        String answer = converse(ai, payload, tools, progress, cancelled);
        return reviewService.store(kind, from, to, question, answer, ai.getName());
    }

    /** The period as the prompts name it: week, month, days. */
    private static String periodName(ReviewPeriod period) {
        return period == null ? "days" : switch (period) {
            case WEEK -> "week";
            case MONTH -> "month";
            case DAYS -> "days";
        };
    }

    @Override
    @NoTx
    public FunctionSet diaryTools() {
        return diaryTools(List.of());
    }

    private FunctionSet diaryTools(List<Selected> selection) {
        return inferenceServices.getFunctionRegistry().bind(DiaryTools.class, new Tools(selection));
    }

    // --- logging from photos ---

    @Override
    @NoTx
    public PhotoAnswer logFromPhotos(AI ai, LocalDate day, List<LLMChatMessage> conversation, List<Proposed> proposal,
                                     Progress progress, BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Logging from photos needs a model");
        }
        List<LLMChatMessage> turns = turns(conversation);
        String system = render(photoPromptSource(), data(day, List.of()));
        if (!proposal.isEmpty()) {
            system += "\n\n## Proposed so far\n" + proposalText(proposal);
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, system));
        payload.addAll(numbered(turns));
        PhotoToolsImpl tools = new PhotoToolsImpl(proposal, images(turns));
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(PhotoTools.class, tools),
                progress, cancelled);
        return new PhotoAnswer(text, tools.proposal, tools.created);
    }

    @Override
    @NoTx
    public PhotoAnswer foodsFromPhotos(AI ai, List<LLMChatMessage> conversation, Progress progress,
                                       BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Reading foods from photos needs a model");
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(foodPhotoPromptSource(), data(setting().dayOf(LocalDateTime.now()), List.of()))));
        List<LLMChatMessage> turns = turns(conversation);
        payload.addAll(numbered(turns));
        PhotoToolsImpl tools = new PhotoToolsImpl(List.of(), images(turns));
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(LabelTools.class, tools),
                progress, cancelled);
        return new PhotoAnswer(text, List.of(), tools.created);
    }

    @Override
    @NoTx
    public CookwareAnswer cookwareFromPhotos(AI ai, LLMChatMessage message, java.util.LinkedHashMap<String, byte[]> photos,
                                            Progress progress, BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Reading cookware from photos needs a model");
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(DiaryPrompts.COOKWARE, data(setting().dayOf(LocalDateTime.now()), List.of()))));
        payload.add(message);
        List<Cookware> saved = new ArrayList<>();
        List<Map.Entry<String, byte[]>> sent = new ArrayList<>(photos.entrySet());
        CookwareTools tools = (continuation, name, withoutLid, withLid, lid, which) -> {
            try {
                List<Map.Entry<String, byte[]>> kept = photosOf(sent, which);
                Cookware piece = cookwareService.savePiece(cookwareService.fromWeights(name, withoutLid, withLid, lid),
                        kept.isEmpty() ? null : kept.getFirst().getKey(), kept.isEmpty() ? null : kept.getFirst().getValue());
                for (Map.Entry<String, byte[]> photo : kept.subList(Math.min(1, kept.size()), kept.size())) {
                    piece = cookwareService.savePiece(piece, photo.getKey(), photo.getValue());
                }
                saved.add(piece);
                continuation.complete("Saved \"" + piece.getName() + "\": empty weight "
                        + unit(piece.getEmptyWeight(), "g")
                        + ", lid " + unit(piece.getLidWeight(), "g") + ".");
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was saved: " + e.getMessage());
            } catch (Exception e) {
                log.warn("save_cookware failed", e);
                continuation.fail(e);
            }
        };
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(CookwareTools.class, tools),
                progress, cancelled);
        return new CookwareAnswer(text, saved);
    }

    @Override
    @NoTx
    public FindAnswer findFoods(AI ai, Set<FoodKind> kinds, List<LLMChatMessage> conversation, Progress progress,
                                BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Finding foods needs a model");
        }
        Set<FoodKind> searched = kinds == null || kinds.isEmpty() ? EnumSet.allOf(FoodKind.class) : EnumSet.copyOf(kinds);
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(DiaryPrompts.FOOD_FINDER,
                data(setting().dayOf(LocalDateTime.now()), List.of())) + "\n\nThe user searches their own "
                + searched.stream().map(kind -> switch (kind) {
                    case FOOD -> "foods";
                    case SUPPLEMENT -> "supplements";
                    case RECIPE -> "recipes";
                }).collect(java.util.stream.Collectors.joining(" and ")) + "."));
        payload.addAll(turns(conversation));
        FinderTools tools = new FinderTools(searched);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(FoodFinderTools.class, tools),
                progress, cancelled);
        return new FindAnswer(text, List.copyOf(tools.shown));
    }

    /** The food finder's tools: the search of the user's own foods of the kinds searched, and the list shown. */
    private final class FinderTools implements FoodFinderTools {

        private final Set<FoodKind> kinds;
        private final Tools lookups = new Tools(List.of());
        private final List<Food> shown = new ArrayList<>();

        private FinderTools(Set<FoodKind> kinds) {
            this.kinds = kinds;
        }

        @Override
        public void searchMyFoods(FunctionContinuation continuation, String words, String kind, String category,
                                  String from, String to, String nutrient, Double min, Double max, Boolean hasNote,
                                  Boolean forward, String sort, Integer limit) {
            lookups.run(continuation, "search_my_foods", () -> {
                Set<FoodKind> searched = kinds;
                if (kind != null && !kind.isBlank()) {
                    FoodKind one = FoodKind.valueOf(kind.strip().toUpperCase(Locale.ROOT));
                    if (!kinds.contains(one)) {
                        return "Error: the search is not about " + kind.strip() + "s.";
                    }
                    searched = EnumSet.of(one);
                }
                int most = limit == null || limit <= 0 ? 50 : Math.min(limit, 200);
                List<Food> found = foodService.searchOwn(new FoodService.OwnSearch(words, searched, category,
                        blankDay(from), blankDay(to), nutrient == null || nutrient.isBlank() ? null : nutrientOf(nutrient),
                        min, max, Boolean.TRUE.equals(hasNote), Boolean.TRUE.equals(forward),
                        sort != null && sort.strip().equalsIgnoreCase("name"), most));
                if (found.isEmpty()) {
                    return "No food matches.";
                }
                StringBuilder text = new StringBuilder(found.size() >= most ? "The first " + most + " found"
                        : found.size() + " found").append(":\n");
                for (Food food : found) {
                    text.append(finderLine(food)).append('\n');
                }
                return text.toString().strip();
            });
        }

        @Override
        public void categories(FunctionContinuation continuation) {
            lookups.run(continuation, "categories", () -> {
                Map<String, Integer> counts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for (Food food : foodService.searchOwn(new FoodService.OwnSearch(null, kinds, null, null, null, null,
                        null, null, false, false, false, 0))) {
                    String name = food.getCategory() == null || food.getCategory().isBlank() ? "(none)"
                            : food.getCategory().strip();
                    counts.merge(name, 1, Integer::sum);
                }
                return counts.isEmpty() ? "No foods." : counts.entrySet().stream()
                        .map(e -> e.getKey() + ": " + e.getValue()).collect(java.util.stream.Collectors.joining("\n"));
            });
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void getPhoto(FunctionContinuation continuation, String food, Integer number) {
            lookups.getPhoto(continuation, food, number);
        }

        @Override
        public void showFoods(FunctionContinuation continuation, String ids) {
            lookups.run(continuation, "show_foods", () -> {
                List<Food> foods = new ArrayList<>();
                List<String> unknown = new ArrayList<>();
                for (String id : ids == null ? new String[0] : ids.split("[,;\\s]+")) {
                    if (id.isBlank()) {
                        continue;
                    }
                    Food food = lookUp(id);
                    // only the user's own foods of the kinds searched
                    if (food == null || food.isShared() || food.isDeleted() || !kinds.contains(food.getKind())) {
                        unknown.add(id.strip());
                    } else if (!foods.contains(food)) {
                        foods.add(food);
                    }
                }
                shown.clear();
                shown.addAll(foods);
                return "Shown " + foods.size() + " foods." + (unknown.isEmpty() ? ""
                        : " Not the user's foods searched, left out: " + String.join(", ", unknown) + ".");
            });
        }
    }

    /** A food in a line of the finder's search: id, name, brand, category, day made, main values, notes. */
    private String finderLine(Food food) throws Exception {
        StringBuilder text = new StringBuilder("- ").append(label(food));
        if (food.getCreation() != null) {
            text.append(", made ").append(food.getCreation().toInstant().atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate());
        }
        Map<Nutrient, Double> values = foodService.getNutrients(food);
        String basis = food.isPerUnit() ? "per unit" : "per 100 g";
        List<String> main = new ArrayList<>();
        for (Nutrient nutrient : List.of(Nutrient.ENERGY, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT)) {
            Double value = values.get(nutrient);
            if (value != null) {
                main.add(num(value) + (nutrient == Nutrient.ENERGY ? " kcal" : " g " + nutrient.getCode()));
            }
        }
        if (!main.isEmpty()) {
            text.append("; ").append(basis).append(": ").append(String.join(", ", main));
        }
        if (food.getNotes() != null && !food.getNotes().isBlank()) {
            text.append("; notes: ").append(StringUtils.abbreviate(food.getNotes().strip().replace('\n', ' '), 160));
        }
        return text.toString();
    }

    /** The photos the model named ("1,3", counted from 1), all of them when it named none it has. */
    static List<Map.Entry<String, byte[]>> photosOf(List<Map.Entry<String, byte[]>> sent, String which) {
        List<Map.Entry<String, byte[]>> named = new ArrayList<>();
        if (which != null) {
            for (String number : which.split("[,;\\s]+")) {
                try {
                    int index = Integer.parseInt(number.strip()) - 1;
                    if (index >= 0 && index < sent.size() && !named.contains(sent.get(index))) {
                        named.add(sent.get(index));
                    }
                } catch (NumberFormatException e) {
                    // not a number: left out
                }
            }
        }
        return named.isEmpty() ? sent : named;
    }

    @Override
    @NoTx
    public StorageAnswer gaugeStorage(AI ai, Food recipe, List<LLMChatMessage> conversation, Progress progress,
                                      BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Gauging the storage needs a model");
        }
        List<LLMChatMessage> recent = new ArrayList<>();
        for (LLMChatMessage message : conversation) {
            if (message.getRole() == LLMRole.USER || message.getRole() == LLMRole.ASSISTANT) {
                recent.add(message);
            }
        }
        recent = new ArrayList<>(recent.subList(Math.max(0, recent.size() - MAX_CHAT_HISTORY), recent.size()));
        while (!recent.isEmpty() && recent.getFirst().getRole() != LLMRole.USER) {
            recent.removeFirst();
        }
        if (recent.isEmpty() || recent.getLast().getRole() != LLMRole.USER) {
            throw new IllegalArgumentException("The conversation ends with the user's message");
        }
        Food current = recipe == null || recipe.getId() == null ? null : foodService.find(recipe.getId());
        if (current == null || !current.isRecipe()) {
            throw new IllegalArgumentException("Only a recipe is stored");
        }
        Batch[] storage = {batchService.store(current, null)};
        LocalDate today = setting().dayOf(LocalDateTime.now());
        StringBuilder system = new StringBuilder(render(DiaryPrompts.STORAGE, data(today, List.of())).strip());
        system.append("\n\n").append(details(current).strip()).append("\n\n").append(storageText(storage[0]));
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, system.toString()));
        payload.addAll(recent);
        StorageTools tools = (continuation, days, place, reason) -> {
            try {
                if (days == null || days < 0) {
                    continuation.complete("Nothing was set: give the days as a whole number, 0 or more.");
                    return;
                }
                StoragePlace where = null;
                if (place != null && !place.isBlank()) {
                    try {
                        where = StoragePlace.valueOf(place.strip().toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        continuation.complete("Nothing was set: the place is fridge, freezer or room, not " + place + ".");
                        return;
                    }
                }
                storage[0] = batchService.keepFor(storage[0], days, where, reason);
                continuation.complete("Set: keeps " + days + " days from " + storage[0].getCookedOn() + " in the "
                        + storage[0].getPlace().name().toLowerCase(Locale.ROOT) + ", use by " + storage[0].getUseBy()
                        + (storage[0].isExpired(today) ? ", which has passed" : "") + ".");
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was set: " + e.getMessage());
            } catch (Exception e) {
                log.warn("set_keeps_for failed", e);
                continuation.fail(e);
            }
        };
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(StorageTools.class, tools),
                progress, cancelled);
        Batch now = batchService.storage(current);
        return new StorageAnswer(text, now == null ? storage[0] : now);
    }

    // --- the inventory ---

    /** The days a date of food may lie from today: read wrong otherwise. */
    private static final int DATE_PAST = 400;
    private static final int DATE_AHEAD = 365 * 12;

    /** A date the model read, checked. */
    private static LocalDate readDate(String date, LocalDate today) {
        LocalDate day;
        try {
            day = LocalDate.parse(date == null ? "" : date.strip());
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("the date is yyyy-MM-dd, not " + date);
        }
        if (day.isBefore(today.minusDays(DATE_PAST)) || day.isAfter(today.plusDays(DATE_AHEAD))) {
            throw new IllegalArgumentException(day + " is no date of food bought now: read it again, or leave it out");
        }
        return day;
    }

    private static StockDateKind readKind(String kind) {
        return kind != null && kind.strip().toLowerCase(Locale.ROOT).startsWith("use") ? StockDateKind.USE_BY
                : StockDateKind.BEST_BEFORE;
    }

    private static Integer readDays(Integer days) {
        if (days != null && (days < 0 || days > 3650)) {
            throw new IllegalArgumentException("the days are a whole number, 0 or more");
        }
        return days;
    }

    @Override
    @NoTx
    public ProductDraft readProduct(AI ai, String barcode, java.util.LinkedHashMap<ProductPhoto, byte[]> photos,
                                    Progress progress, BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Reading the photos needs a model");
        }
        if (photos.isEmpty()) {
            throw new IllegalArgumentException("There is no photo to read");
        }
        LocalDate today = setting().dayOf(LocalDateTime.now());
        StringBuilder words = new StringBuilder(barcode == null ? "The product has no barcode." : "The barcode: " + barcode + ".");
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "");
        int number = 0;
        for (Map.Entry<ProductPhoto, byte[]> photo : photos.entrySet()) {
            words.append(" Photo ").append(++number).append(": ").append(switch (photo.getKey()) {
                case FRONT -> "the front of the package.";
                case LABEL -> "the nutrition label.";
                case DATE -> "the date.";
            });
            message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", photoName(photo.getKey()),
                    photo.getValue()));
        }
        message.setContent(words.toString());
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(DiaryPrompts.PRODUCT, data(today, List.of()))));
        payload.add(message);
        ProductToolsImpl tools = new ProductToolsImpl(barcode, today);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(ProductTools.class, tools),
                progress, cancelled);
        return tools.draft(text);
    }

    private static String photoName(ProductPhoto photo) {
        return photo.name().toLowerCase(Locale.ROOT) + ".jpg";
    }

    /** The tools of reading a product: what it finds is kept here until the turn ends. */
    private final class ProductToolsImpl implements ProductTools {

        private final PhotoToolsImpl lookups = new PhotoToolsImpl(List.of(), List.of());
        private final String barcode;
        private final LocalDate today;
        private Food known;
        private LabelTools.NewFood label;
        private Map<String, Double> values = Map.of();
        private String name;
        private Double size;
        private LocalDate until;
        private StockDateKind kind;
        private Integer openDays;
        private StoragePlace place;

        ProductToolsImpl(String barcode, LocalDate today) {
            this.barcode = barcode;
            this.today = today;
        }

        private ProductDraft draft(String text) {
            return new ProductDraft(known == null ? null : known.getUuid(),
                    known != null ? known.getName() : label != null ? label.name().strip() : name,
                    known != null ? known.getBrand() : label != null ? blankToNull(label.brand()) : null, label, values,
                    size, until == null ? null : until.toString(), kind == null ? null : kind.name(), openDays,
                    place == null ? null : place.name(), text);
        }

        @Override
        public void searchFoods(FunctionContinuation continuation, String query, Integer limit) {
            lookups.searchFoods(continuation, query, limit);
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void getPhoto(FunctionContinuation continuation, String food, Integer number) {
            lookups.getPhoto(continuation, food, number);
        }

        @Override
        public void findBarcode(FunctionContinuation continuation, String barcode) {
            lookups.findBarcode(continuation, barcode);
        }

        @Override
        public void nutrientCodes(FunctionContinuation continuation) {
            lookups.nutrientCodes(continuation);
        }

        /** Does it, or answers what was wrong. */
        private void tell(FunctionContinuation continuation, java.util.concurrent.Callable<String> work) {
            try {
                continuation.complete(work.call());
            } catch (IllegalArgumentException e) {
                continuation.complete("Not taken: " + e.getMessage());
            } catch (Exception e) {
                log.warn("Reading a product failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void proposeKnown(FunctionContinuation continuation, String id) {
            tell(continuation, () -> {
                Food food = lookUp(id);
                if (food == null || food.isRecipe()) {
                    throw new IllegalArgumentException("no food " + id + ": give the id search_foods or find_barcode "
                            + "answered with");
                }
                known = food.getId() == null ? foodService.cache(food) : food;
                label = null;
                values = Map.of();
                size = PackageSizes.of(known);
                return "Proposed: " + describe(known) + ".";
            });
        }

        @Override
        public void proposeFood(FunctionContinuation continuation, LabelTools.NewFood food) {
            tell(continuation, () -> {
                LabelTools.NewFood request = withBarcode(food, barcode, null, null, null);
                LabelFood read = fromLabel(request);
                known = null;
                label = request;
                values = new java.util.LinkedHashMap<>();
                read.values().forEach((nutrient, value) -> values.put(nutrient.getCode(), value));
                values.putAll(read.ownValues());
                size = PackageSizes.of(read.food());
                StringBuilder text = new StringBuilder("Proposed: ").append(read.food().getName()).append(", ")
                        .append(read.food().isPerUnit() ? "per unit" : "per 100 g").append(":");
                values.forEach((code, value) -> text.append(' ').append(code).append(' ').append(number(value)).append(';'));
                return text.append(" the user confirms it.").toString();
            });
        }

        @Override
        public void proposeName(FunctionContinuation continuation, String name, Double grams) {
            tell(continuation, () -> {
                if (name == null || name.isBlank()) {
                    throw new IllegalArgumentException("the name is missing");
                }
                known = null;
                label = null;
                values = Map.of();
                this.name = StringUtils.abbreviate(name.strip(), 200);
                size = grams != null && grams > 0 ? grams : null;
                return "Named.";
            });
        }

        @Override
        public void setDate(FunctionContinuation continuation, String date, String dateKind) {
            tell(continuation, () -> {
                until = readDate(date, today);
                kind = readKind(dateKind);
                return "Date: " + until + ".";
            });
        }

        @Override
        public void setKeeping(FunctionContinuation continuation, String where, Integer daysOpened) {
            tell(continuation, () -> {
                openDays = readDays(daysOpened);
                if (where != null && !where.isBlank()) {
                    place = StoragePlace.valueOf(where.strip().toUpperCase(Locale.ROOT));
                }
                return "Noted.";
            });
        }
    }

    /** The label's food with the product's barcode, and the user's words where they gave some. */
    private static LabelTools.NewFood withBarcode(LabelTools.NewFood food, String barcode, String name, String brand,
                                                  Double size) {
        if (food == null) {
            throw new IllegalArgumentException("the food is missing");
        }
        List<LabelTools.PortionRequest> portions = new ArrayList<>(food.portions() == null ? List.of() : food.portions());
        if (size != null) {
            boolean supplement = Boolean.TRUE.equals(food.supplement());
            portions.removeIf(portion -> portion != null && portion.name() != null
                    && PackageSizes.isPackage(portion.name()));
            portions.add(new LabelTools.PortionRequest("1 package", supplement ? null : size, supplement ? size : null));
        }
        // a shop's own code (part of one, without the weight) is no barcode of a food
        String code = barcode != null && validGtin(barcode) ? barcode : null;
        return new LabelTools.NewFood(name == null || name.isBlank() ? food.name() : name,
                brand == null ? food.brand() : brand, food.category(), code, food.perGrams(), food.supplement(),
                food.unitName(), food.unitGrams(), food.perUnits(), food.values(), food.carbsIncludeFiber(), portions,
                food.photo(), food.morePhotos(), food.override());
    }

    @Override
    @NoTx
    public Food createProduct(ProductDraft draft, String barcode, String name, String brand, Double size,
                              java.util.LinkedHashMap<ProductPhoto, byte[]> photos) throws Exception {
        if (draft == null || !draft.hasFood()) {
            throw new IllegalArgumentException("No food was read from the photos");
        }
        if (draft.food() != null) {
            Food known = foodService.findVisible(draft.food());
            if (known == null || known.isDeleted()) {
                throw new IllegalArgumentException("The food " + draft.name() + " is gone");
            }
            return known;
        }
        Food food = createFromLabel(withBarcode(draft.label(), barcode, name, brand, size));
        for (Map.Entry<ProductPhoto, byte[]> photo : photos.entrySet()) {
            // the date's photo says nothing about the next package
            if (photo.getKey() != ProductPhoto.DATE) {
                food = foodService.addPhoto(food, photoName(photo.getKey()), photo.getValue());
            }
        }
        return food;
    }

    @Override
    @NoTx
    public DatesAnswer readDates(AI ai, List<StockService.Lot> lots, List<byte[]> photos, Progress progress,
                                 BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Reading the dates needs a model");
        }
        if (lots.isEmpty() || photos.isEmpty()) {
            throw new IllegalArgumentException(lots.isEmpty() ? "Nothing waits to be put away" : "There is no photo to read");
        }
        LocalDate today = setting().dayOf(LocalDateTime.now());
        StringBuilder system = new StringBuilder(render(DiaryPrompts.PACKAGE_DATES, data(today, List.of())).strip())
                .append("\n\n## The items\n");
        for (int i = 0; i < lots.size(); i++) {
            system.append(i + 1).append(". ").append(lotText(lots.get(i))).append('\n');
        }
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "The packages.");
        for (int i = 0; i < photos.size(); i++) {
            message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg", "photo-" + (i + 1) + ".jpg",
                    photos.get(i)));
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, system.toString()));
        payload.add(message);
        List<DateRead> dates = new ArrayList<>();
        DateTools tools = (continuation, item, date, kind, packages, daysOpened) -> {
            try {
                if (item == null || item < 1 || item > lots.size()) {
                    throw new IllegalArgumentException("the items are numbered 1 to " + lots.size());
                }
                StockItem read = lots.get(item - 1).item();
                LocalDate until = readDate(date, today);
                Integer count = packages == null || packages < 1 ? null : packages;
                Integer days = readDays(daysOpened);
                // said again for the whole item: it was corrected
                dates.removeIf(d -> d.item() == read && (count == null || d.packages() == null || d.until().equals(until)));
                dates.add(new DateRead(read, count, until, readKind(kind), days));
                continuation.complete("Read: item " + item + ", " + until + ".");
            } catch (IllegalArgumentException e) {
                continuation.complete("Not taken: " + e.getMessage());
            }
        };
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(DateTools.class, tools), progress,
                cancelled);
        return new DatesAnswer(text, List.copyOf(dates));
    }

    @Override
    @NoTx
    public ReceiptAnswer readReceipt(AI ai, LLMChatMessage message, ReceiptMemory memory, Progress progress,
                                     BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Reading a receipt needs a model");
        }
        LocalDate today = setting().dayOf(LocalDateTime.now());
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(DiaryPrompts.RECEIPT, data(today, List.of())).strip()));
        payload.add(message);
        ReceiptToolsImpl tools = new ReceiptToolsImpl(memory);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(ReceiptTools.class, tools),
                progress, cancelled);
        return new ReceiptAnswer(text, tools.head, List.copyOf(tools.lines));
    }

    /** The tools of reading a receipt: what it filled is kept here until the turn ends. */
    private final class ReceiptToolsImpl implements ReceiptTools {

        /** The most lines of one receipt. */
        private static final int MAX_LINES = 300;
        /** How many foods are proposed for a line. */
        private static final int PROPOSED = 6;
        private static final int MAX_PRINTED = 200;

        private final PhotoToolsImpl lookups = new PhotoToolsImpl(List.of(), List.of());
        private final ReceiptMemory memory;
        private ReceiptService.Head head;
        private List<ReceiptLine> lines = new ArrayList<>();
        private List<ReceiptService.Scanned> scanned = List.of();

        ReceiptToolsImpl(ReceiptMemory memory) {
            this.memory = memory;
        }

        @Override
        public void searchFoods(FunctionContinuation continuation, String query, Integer limit) {
            lookups.searchFoods(continuation, query, limit);
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void getPhoto(FunctionContinuation continuation, String food, Integer number) {
            lookups.getPhoto(continuation, food, number);
        }

        @Override
        public void findBarcode(FunctionContinuation continuation, String barcode) {
            lookups.findBarcode(continuation, barcode);
        }

        @Override
        public void nutrientCodes(FunctionContinuation continuation) {
            lookups.nutrientCodes(continuation);
        }

        @Override
        public void fillReceipt(FunctionContinuation continuation, String shop, String date, String time, Double total,
                                Double discount, String currency, List<LineRequest> requests) {
            try {
                continuation.complete(fill(shop, date, time, total, discount, currency,
                        requests == null ? List.of() : requests));
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was filled: " + e.getMessage());
            } catch (Exception e) {
                log.warn("fill_receipt failed", e);
                continuation.fail(e);
            }
        }

        private String fill(String shop, String date, String time, Double total, Double discount, String currency,
                            List<LineRequest> requests) throws Exception {
            if (requests.size() > MAX_LINES) {
                throw new IllegalArgumentException("a receipt has at most " + MAX_LINES + " lines");
            }
            StringBuilder text = new StringBuilder();
            LocalDate day = null;
            if (date != null && !date.isBlank()) {
                try {
                    day = LocalDate.parse(date.strip());
                } catch (DateTimeParseException e) {
                    throw new IllegalArgumentException("the date is YYYY-MM-DD, not " + date + "; leave it out when it "
                            + "cannot be read");
                }
                if (day.isAfter(LocalDate.now().plusDays(1))) {
                    throw new IllegalArgumentException(day + " is still to come: read the date again (the day is printed "
                            + "first), or leave it out");
                }
            }
            LocalTime at = null;
            if (time != null && time.strip().matches("\\d{1,2}:\\d{2}(:\\d{2})?")) {
                try {
                    at = LocalTime.parse(time.strip().indexOf(':') == 1 ? "0" + time.strip() : time.strip());
                } catch (DateTimeParseException e) {
                    // a receipt without a time is one too
                }
            }
            List<ReceiptLine> read = new ArrayList<>();
            for (LineRequest request : requests) {
                if (request == null) {
                    continue;
                }
                ReceiptLineKind kind = lineKind(request.kind());
                String printed = StringUtils.abbreviate(blankToNull(request.text()), MAX_PRINTED);
                String name = StringUtils.abbreviate(blankToNull(request.name()), MAX_PRINTED);
                if (printed == null && name == null) {
                    kind = ReceiptLineKind.UNREADABLE;
                }
                read.add(ReceiptLine.read(read.size() + 1, printed, name, kind, lineUnit(request.unit()), request.amount(),
                        request.packageGrams(), request.price(), request.discount() == null || request.discount() == 0
                                ? null : Double.valueOf(Math.abs(request.discount()))));
            }
            if (read.isEmpty()) {
                throw new IllegalArgumentException("the receipt has no lines");
            }
            head = new ReceiptService.Head(blankToNull(shop), day, at, total,
                    discount == null || discount == 0 ? null : Double.valueOf(Math.abs(discount)), blankToNull(currency));
            lines = new ArrayList<>(memory.remember(shop, read));
            scanned = memory.scanned(day, at);
            text.append("Filled ").append(lines.size()).append(" lines.\n");
            Set<Integer> known = new HashSet<>();
            for (ReceiptLine line : lines) {
                if (line.food() != null && scanned.stream().anyMatch(one -> one.food() != null
                        && one.food().getUuid().equals(line.food()))) {
                    known.add(line.number());
                }
            }
            if (!scanned.isEmpty()) {
                text.append("\nThe user scanned these when shopping that day:\n");
                for (int i = 0; i < scanned.size(); i++) {
                    text.append(i + 1).append(". ").append(scannedText(scanned.get(i))).append('\n');
                }
            }
            text.append("\nThe lines still open:\n");
            int open = 0;
            for (ReceiptLine line : lines) {
                if (line.kind() != ReceiptLineKind.FOOD || known.contains(line.number())) {
                    continue;
                }
                if (line.food() != null) {
                    if (!scanned.isEmpty()) {
                        Food before = foodService.findVisible(line.food());
                        text.append("- line ").append(line.number()).append(" \"").append(line.text())
                                .append("\": remembered as ").append(before == null ? line.name() : before.getName())
                                .append("; only when it is one of the scanned items, say which\n");
                        open++;
                    }
                    continue;
                }
                open++;
                text.append("- line ").append(line.number()).append(" \"").append(line.label()).append("\"");
                LineRequest request = requests.stream().filter(java.util.Objects::nonNull).skip(line.number() - 1L)
                        .findFirst().orElse(null);
                List<Food> proposed = proposed(line, request);
                text.append(proposed.isEmpty() ? ": no food found\n" : ":\n");
                for (Food food : proposed) {
                    text.append("  - ").append(food.isShared() ? "" : "the user's own: ").append(describe(food)).append('\n');
                }
            }
            if (open == 0) {
                text.append("none: every food is known. Answer now.\n");
            }
            return text.toString().strip();
        }

        /** Foods the line may be: by its name, then by what it is in English. */
        private List<Food> proposed(ReceiptLine line, LineRequest request) throws Exception {
            Map<String, Food> found = new java.util.LinkedHashMap<>();
            for (String words : Arrays.asList(line.name(), request == null ? null : request.search())) {
                if (words == null || words.isBlank()) {
                    continue;
                }
                int taken = 0;
                for (Food food : foodService.search(words, PROPOSED)) {
                    if (!food.isRecipe() && taken++ < PROPOSED / 2 + (found.isEmpty() ? 1 : 0)) {
                        found.putIfAbsent(DiaryAssistantService.foodId(food), food);
                    }
                }
            }
            return found.values().stream().limit(PROPOSED).toList();
        }

        private String scannedText(ReceiptService.Scanned one) {
            StringBuilder text = new StringBuilder(one.food() == null ? Objects.toString(one.label(), "an unknown product")
                    : one.food().getName());
            if (one.food() != null && one.food().getBrand() != null) {
                text.append(" (").append(one.food().getBrand()).append(')');
            }
            switch (one.unit()) {
                case STAPLE -> { }
                case GRAMS -> text.append(", ").append(num(one.amount())).append(" g");
                case PIECE -> text.append(", ").append(num(one.amount())).append(" pieces");
                case PACKAGE -> text.append(", ").append(num(one.amount())).append(" packages");
            }
            if (one.size() != null) {
                text.append(" of ").append(num(one.size())).append(" g");
            }
            return text.toString();
        }

        @Override
        public void matchLines(FunctionContinuation continuation, List<MatchRequest> matches) {
            try {
                List<String> wrong = new ArrayList<>();
                int taken = 0;
                for (MatchRequest match : matches == null ? List.<MatchRequest>of() : matches) {
                    if (match == null || match.scanned() == null && (match.food() == null || match.food().isBlank())) {
                        continue;
                    }
                    if (match.line() == null || match.line() < 1 || match.line() > lines.size()) {
                        wrong.add("there is no line " + match.line());
                        continue;
                    }
                    ReceiptLine line = lines.get(match.line() - 1);
                    if (line.kind() != ReceiptLineKind.FOOD) {
                        wrong.add("line " + match.line() + " is no food");
                        continue;
                    }
                    Double size = line.size() != null ? line.size() : match.packageGrams();
                    if (match.scanned() != null) {
                        if (match.scanned() < 1 || match.scanned() > scanned.size()) {
                            wrong.add("there is no scanned item " + match.scanned());
                            continue;
                        }
                        ReceiptService.Scanned one = scanned.get(match.scanned() - 1);
                        lines.set(match.line() - 1, one.food() == null ? line.withItem(one.item())
                                : line.withFood(one.food().getUuid(), ReceiptMatch.SCANNED, size));
                        taken++;
                        continue;
                    }
                    Food food = lookUp(match.food());
                    if (food == null || food.isRecipe()) {
                        wrong.add("line " + match.line() + ": no food " + match.food());
                        continue;
                    }
                    if (line.match() == ReceiptMatch.REMEMBERED) {
                        // the user said it: only what was scanned knows better
                        continue;
                    }
                    Food stored = food.getId() == null ? foodService.cache(food) : food;
                    lines.set(match.line() - 1, line.withFood(stored.getUuid(), ReceiptMatch.PROPOSED,
                            size != null || line.unit() != StockUnit.PACKAGE ? size : PackageSizes.of(stored)));
                    taken++;
                }
                continuation.complete("Taken: " + taken + (wrong.isEmpty() ? "." : "; not taken: "
                        + String.join("; ", wrong) + "."));
            } catch (Exception e) {
                log.warn("match_lines failed", e);
                continuation.fail(e);
            }
        }
    }

    private static ReceiptLineKind lineKind(String kind) {
        String text = kind == null ? "" : kind.strip().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        return switch (text) {
            case "deposit" -> ReceiptLineKind.DEPOSIT;
            case "not_food", "nonfood", "non_food", "other" -> ReceiptLineKind.NOT_FOOD;
            case "unreadable" -> ReceiptLineKind.UNREADABLE;
            default -> ReceiptLineKind.FOOD;
        };
    }

    private static StockUnit lineUnit(String unit) {
        String text = unit == null ? "" : unit.strip().toLowerCase(Locale.ROOT);
        return text.startsWith("g") ? StockUnit.GRAMS : text.startsWith("pi") ? StockUnit.PIECE : StockUnit.PACKAGE;
    }

    /** A lot in a line for the model: what it is, how much, where, since when and its date. */
    private String lotText(StockService.Lot lot) throws Exception {
        StockItem item = lot.item();
        StringBuilder text = new StringBuilder(item.getFood() == null
                ? Objects.toString(item.getLabel(), "an unknown product") : item.getFood().getName());
        if (item.getFood() != null && item.getFood().getBrand() != null) {
            text.append(" (").append(item.getFood().getBrand()).append(')');
        }
        if (item.getBarcode() != null) {
            text.append(", barcode ").append(item.getBarcode());
        }
        switch (item.getUnit()) {
            case STAPLE -> text.append(", a staple");
            case GRAMS -> text.append(", ").append(num(lot.left())).append(" g");
            case PIECE -> text.append(", ").append(num(lot.left())).append(" pieces");
            case PACKAGE -> text.append(", ").append(num(lot.left())).append(" packages");
        }
        if (item.getSize() != null) {
            text.append(" of ").append(num(item.getSize()))
                    .append(item.getFood() != null && item.getFood().isPerUnit() ? " units" : " g");
        }
        if (item.getPlace() != null && item.getPlace().getKind() != null) {
            text.append(", kept in the ").append(item.getPlace().getKind().name().toLowerCase(Locale.ROOT));
        }
        if (item.getBoughtOn() != null) {
            text.append(", bought ").append(item.getBoughtOn());
        }
        if (item.getFrozenOn() != null) {
            text.append(", frozen ").append(item.getFrozenOn());
        }
        if (item.getOpenedOn() != null) {
            text.append(", opened ").append(item.getOpenedOn());
        }
        if (item.getUntilDay() != null) {
            text.append(", ").append(item.getDateKind() == StockDateKind.USE_BY ? "use by "
                    : item.getDateKind() == StockDateKind.ESTIMATED ? "estimated until " : "best before ")
                    .append(item.getUntilDay());
        }
        return text.toString();
    }

    @Override
    @NoTx
    public KeepingAnswer estimateKeeping(AI ai, StockItem item, List<LLMChatMessage> conversation, Progress progress,
                                         BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("The estimate needs a model");
        }
        StockService.Lot[] lot = {stockService.lot(item.getUuid())};
        LocalDate today = setting().dayOf(LocalDateTime.now());
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(DiaryPrompts.KEEPING, data(today, List.of())).strip()
                + "\n\nThe food: " + lotText(lot[0]) + "."));
        payload.addAll(turns(conversation));
        KeepTools tools = (continuation, days, reason) -> {
            try {
                if (days == null || days < 0) {
                    continuation.complete("Nothing was set: give the days as a whole number, 0 or more.");
                    return;
                }
                lot[0] = stockService.estimate(lot[0].item(), days, reason);
                continuation.complete("Set: until " + lot[0].item().getUntilDay() + ".");
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was set: " + e.getMessage());
            } catch (Exception e) {
                log.warn("set_good_for failed", e);
                continuation.fail(e);
            }
        };
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(KeepTools.class, tools), progress,
                cancelled);
        return new KeepingAnswer(text, lot[0]);
    }

    @Override
    @NoTx
    public FryingEstimate estimateFrying(AI ai, RecipeDraft draft, FryingDraft frying, LLMChatMessage message,
                                         Progress progress, BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Estimating the frying needs a model");
        }
        if (frying == null || frying.before() == null || frying.after() == null) {
            throw new IllegalArgumentException("Weigh the oil before and after frying first");
        }
        if (message == null || message.getRole() != LLMRole.USER) {
            throw new IllegalArgumentException("The estimate needs the user's message");
        }
        List<RecipeIngredient> food = new ArrayList<>();
        for (RecipeIngredient ingredient : draft.ingredients()) {
            if (!ingredient.isFrying()) {
                food.add(ingredient);
            }
        }
        RecipeToolsImpl recipe = new RecipeToolsImpl(null, new RecipeDraft(draft.name(), food, draft.cookedWeight(),
                draft.portions()), List.of());
        StringBuilder system = new StringBuilder(render(DiaryPrompts.FRYING,
                data(setting().dayOf(LocalDateTime.now()), List.of())).strip());
        system.append("\n\n").append(recipe.recipeText().strip()).append("\n\n## The frying\n");
        system.append("Oil: ").append(frying.oil() == null ? "not chosen" : describe(frying.oil())).append('\n');
        system.append("Oil before frying: ").append(num(frying.before())).append(" g\n");
        system.append("Oil after frying: ").append(num(frying.after())).append(" g\n");
        system.append("Crumbs now: ").append(frying.crumbs() == null ? "not set" : num(frying.crumbs()) + " g").append('\n');
        system.append("Loss now: ").append(frying.loss() == null ? "not set" : num(frying.loss()) + " g").append('\n');
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, system.toString()));
        payload.add(message);
        FryingEstimate[] estimate = {null};
        FryingTools tools = (continuation, crumbs, loss, reason) -> {
            if (crumbs == null || loss == null || crumbs < 0 || loss < 0) {
                continuation.complete("Nothing was set: give the crumbs and the loss in grams, 0 or more.");
                return;
            }
            estimate[0] = new FryingEstimate(null, crumbs, loss, reason);
            continuation.complete("Set: the food took in " + num(Food.fryingUptake(frying.before(), frying.after(),
                    crumbs, loss)) + " g of oil.");
        };
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(FryingTools.class, tools),
                progress, cancelled);
        FryingEstimate set = estimate[0];
        return set == null ? new FryingEstimate(text, null, null, null)
                : new FryingEstimate(text, set.crumbs(), set.loss(), set.reason());
    }

    /** The storage of a recipe for the gauge's system prompt. */
    private String storageText(Batch batch) throws Exception {
        StringBuilder text = new StringBuilder("Storage:\n");
        text.append("- Made on ").append(batch.getCookedOn()).append('\n');
        text.append("- Kept in the ").append(batch.getPlace() == null ? "fridge"
                : batch.getPlace().name().toLowerCase(Locale.ROOT)).append('\n');
        if (batch.getCookware() != null) {
            text.append("- In ").append(batch.getCookware().getName()).append('\n');
        }
        Double left = batchService.remaining(batch);
        if (left != null) {
            text.append("- Left: ").append(num(left)).append(" g\n");
        }
        text.append(batch.getKeepForDays() == null ? "- How long it keeps: not set yet\n"
                : "- Set to keep " + batch.getKeepForDays() + " days, use by " + batch.getUseBy() + "\n");
        return text.toString();
    }

    @Override
    @NoTx
    public LabReportAnswer labReportFromDocuments(AI ai, LLMChatMessage message, Progress progress,
                                                  BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Reading a report needs a model");
        }
        StringBuilder system = new StringBuilder(render(DiaryPrompts.LAB_REPORT,
                data(setting().dayOf(LocalDateTime.now()), List.of())).strip());
        system.append("\n\nThe markers (code: unit, group):\n");
        for (LabReportService.Marker marker : labReportService.markers()) {
            system.append("- ").append(marker.code()).append(": ");
            if (marker.own() != null) {
                system.append("\"").append(marker.own().name()).append("\" ");
            }
            system.append(marker.unit() == null ? "" : marker.unit()).append(", ")
                    .append(marker.category().name().toLowerCase(Locale.ROOT)).append("\n");
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, system.toString().strip()));
        payload.add(message);
        LabReport[] filled = new LabReport[1];
        LabTools tools = (continuation, day, time, lab, results) -> {
            try {
                LabReport report = new LabReport();
                try {
                    report.setDay(LocalDate.parse(day == null ? "" : day.strip()));
                } catch (DateTimeParseException e) {
                    continuation.complete("Nothing was filled: the day must be YYYY-MM-DD, not " + day + ".");
                    return;
                }
                if (time != null && !time.isBlank()) {
                    try {
                        report.setTime(LocalTime.parse(time.strip().length() == 4 ? "0" + time.strip() : time.strip()));
                    } catch (DateTimeParseException e) {
                        // the time is not needed
                    }
                }
                report.setLab(lab);
                List<LabResult> kept = new ArrayList<>();
                List<String> unmatched = new ArrayList<>();
                for (LabTools.ResultRequest result : results == null ? List.<LabTools.ResultRequest>of() : results) {
                    if (result == null || result.value() == null && (result.text() == null || result.text().isBlank())) {
                        continue;
                    }
                    String code = result.marker() == null || result.marker().isBlank() ? null : result.marker().strip();
                    if (code != null && labReportService.marker(code) == null) {
                        code = null;
                    }
                    if (code == null) {
                        unmatched.add(result.name());
                    }
                    kept.add(new LabResult(code, result.name() == null ? null : result.name().strip(), result.value(),
                            result.text() == null || result.text().isBlank() ? null : result.text().strip(),
                            result.unit() == null || result.unit().isBlank() ? null : result.unit().strip(),
                            result.low(), result.high()));
                }
                if (kept.isEmpty()) {
                    continuation.complete("Nothing was filled: no result has a value.");
                    return;
                }
                report.setResults(kept);
                filled[0] = report;
                continuation.complete("Filled the report of " + report.getDay() + " with " + kept.size()
                        + " results" + (unmatched.isEmpty() ? "." : "; without a marker (kept by their names): "
                        + String.join(", ", unmatched) + "."));
            } catch (Exception e) {
                log.warn("fill_report failed", e);
                continuation.fail(e);
            }
        };
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(LabTools.class, tools),
                progress, cancelled);
        return new LabReportAnswer(text, filled[0]);
    }

    /** The images the user sent in a conversation, in their order (photo 1 first). */
    private static List<LLMAttachment> images(List<LLMChatMessage> conversation) {
        List<LLMAttachment> images = new ArrayList<>();
        for (LLMChatMessage message : conversation) {
            if (message.getRole() == LLMRole.USER && message.getAttachments() != null) {
                message.getAttachments().stream().filter(a -> a.getKind() == LLMAttachment.Kind.IMAGE)
                        .forEach(images::add);
            }
        }
        return images;
    }

    /**
     * The conversation with the numbers of its photos told in the messages that have them: they are counted over the
     * whole conversation ({@link #images}), and a model that has to count itself starts again with each message. A
     * message's numbers never change later, so a prompt cache still reads it. The messages themselves stay as they are.
     */
    private static List<LLMChatMessage> numbered(List<LLMChatMessage> conversation) {
        List<LLMChatMessage> told = new ArrayList<>();
        int before = 0;
        for (LLMChatMessage message : conversation) {
            int count = images(List.of(message)).size();
            if (count == 0) {
                told.add(message);
                continue;
            }
            LLMChatMessage copy = message.copy();
            copy.setContent((message.getContent() == null ? "" : message.getContent()) + "\n\n" + (count == 1
                    ? "(Added by nomd: the photo of this message is photo " + (before + 1) + ".)"
                    : "(Added by nomd: the photos of this message are, in their order, photos " + (before + 1) + " to "
                            + (before + count) + ".)"));
            told.add(copy);
            before += count;
        }
        return told;
    }

    // --- the missing values of foods ---

    @Override
    @NoTx
    public Map<Long, Map<Nutrient, Guess>> estimateNutrients(AI ai, List<NutrientEstimateService.Candidate> foods,
                                                             Map<Long, String> notes, Progress progress,
                                                             BooleanSupplier cancelled)
            throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Estimating values needs a model");
        }
        if (foods.size() > ESTIMATE_CHUNK) {
            throw new IllegalArgumentException("At most " + ESTIMATE_CHUNK + " foods at once");
        }
        StringBuilder asked = new StringBuilder("Estimate the missing values of these foods:\n\n");
        Map<Long, NutrientEstimateService.Candidate> byId = new HashMap<>();
        for (NutrientEstimateService.Candidate candidate : foods) {
            byId.put(candidate.food().getId(), candidate);
            asked.append(details(candidate.food()));
            if (candidate.food().isCarbsWithoutFiber()) {
                asked.append("Its carbohydrates are without fiber (a European label without a fiber line).\n");
            }
            // a description typed in the dialog and not saved yet
            String note = notes == null ? null : notes.get(candidate.food().getId());
            if (note != null && !note.isBlank()
                    && !note.strip().equals(foodDescriptionService.describe(candidate.food()))) {
                asked.append("The user now describes it: ").append(note.strip().replace('\n', ' ')).append("\n");
            }
            asked.append("Missing: ")
                    .append(String.join(", ", candidate.missing().stream().map(Nutrient::getCode).toList()))
                    .append("\n\n");
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, DiaryPrompts.ESTIMATE.strip()));
        payload.add(LLMChatMessage.of(LLMRole.USER, asked.toString().strip()));
        EstimateToolsImpl tools = new EstimateToolsImpl(byId);
        converse(ai, payload, inferenceServices.getFunctionRegistry().bind(EstimateTools.class, tools), progress,
                cancelled);
        return tools.guesses;
    }

    /** The estimate tools of one request: the lookups of the diary's tools, the proposals kept for the values asked. */
    private final class EstimateToolsImpl implements EstimateTools {

        private final Map<Long, NutrientEstimateService.Candidate> asked;
        private final Map<Long, Map<Nutrient, Guess>> guesses = new LinkedHashMap<>();
        private final Tools lookups = new Tools(List.of());

        EstimateToolsImpl(Map<Long, NutrientEstimateService.Candidate> asked) {
            this.asked = asked;
        }

        @Override
        public void searchFoods(FunctionContinuation continuation, String query, Integer limit) {
            lookups.searchFoods(continuation, query, limit);
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void getPhoto(FunctionContinuation continuation, String food, Integer number) {
            lookups.getPhoto(continuation, food, number);
        }

        @Override
        public void proposeValue(FunctionContinuation continuation, String food, String nutrient, Double grams,
                                 String reason) {
            try {
                Food found = lookUp(food);
                NutrientEstimateService.Candidate candidate = found == null ? null : asked.get(found.getId());
                if (candidate == null) {
                    continuation.complete("Food " + food + " is not one of the foods asked about.");
                    return;
                }
                Nutrient code = nutrient == null ? null : Nutrient.ofCode(nutrient.strip().toLowerCase(Locale.ROOT));
                if (code == null || !candidate.missing().contains(code)) {
                    continuation.complete("The food " + found.getName() + " is missing only "
                            + String.join(", ", candidate.missing().stream().map(Nutrient::getCode).toList())
                            + "; propose one of these.");
                    return;
                }
                String problem = NutrientEstimateService.check(code, grams, candidate.values());
                if (problem != null) {
                    continuation.complete("Not proposed: " + problem + ".");
                    return;
                }
                guesses.computeIfAbsent(found.getId(), id -> new EnumMap<>(Nutrient.class))
                        .put(code, new Guess(grams, reason == null ? "" : reason.strip()));
                continuation.complete("Proposed " + num(grams) + " g of " + code.getCode() + " per 100 g for "
                        + found.getName() + ".");
            } catch (Exception e) {
                log.warn("propose_value failed", e);
                continuation.fail(e);
            }
        }
    }

    // --- vitamins and minerals copied from measured foods ---

    @Override
    @NoTx
    public MicroAnswer microTurn(AI ai, Food food, MicroProposal proposal, List<LLMChatMessage> conversation,
                                 Progress progress, BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Copying vitamins and minerals needs a model");
        }
        if (food == null || food.getId() == null || food.isRecipe() || food.isPerUnit()) {
            throw new IllegalArgumentException("Only a stored food per 100 g has references");
        }
        List<Nutrient> missing = nutrientEstimateService.microMissing(food);
        StringBuilder system = new StringBuilder(render(DiaryPrompts.MICRO,
                data(setting().dayOf(LocalDateTime.now()), List.of())));
        system.append("\n\n## The food\n").append(details(food).strip());
        system.append("\n\nIt lacks (codes): ").append(missing.isEmpty() ? "nothing"
                : String.join(", ", missing.stream().map(Nutrient::getCode).toList()));
        if (proposal != null && !proposal.parts().isEmpty()) {
            system.append("\n\n## Proposed now\n").append(proposalText(proposal));
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, system.toString()));
        payload.addAll(turns(conversation));
        MicroToolsImpl tools = new MicroToolsImpl(food);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(MicroTools.class, tools),
                progress, cancelled);
        try {
            recipeChatService.store(DiaryAssistantService.microChatKey(food), conversation, text);
        } catch (Exception e) {
            log.warn("The conversation about a food's vitamins and minerals was not kept", e);
        }
        return new MicroAnswer(text, tools.proposal);
    }

    /** The references and the values they give, as the model is told them. */
    private String proposalText(MicroProposal proposal) {
        StringBuilder text = new StringBuilder("References: ")
                .append(NutrientEstimateService.describe(proposal.parts())).append('\n');
        if (proposal.values().isEmpty()) {
            text.append("They give none of the missing values.\n");
        }
        proposal.values().forEach((nutrient, amount) -> text.append("- ").append(nutrient.getCode()).append(": ")
                .append(num(amount)).append(' ').append(nutrient.getUnit().getSymbol()).append(" per 100 g\n"));
        return text.toString().strip();
    }

    /** The tools of a turn about one food's vitamins and minerals: the lookups, the proposal kept. */
    private final class MicroToolsImpl implements MicroTools {

        private final Food food;
        private final Tools lookups = new Tools(List.of());
        private MicroProposal proposal;

        MicroToolsImpl(Food food) {
            this.food = food;
        }

        @Override
        public void searchFoods(FunctionContinuation continuation, String query, Integer limit) {
            lookups.searchFoods(continuation, query, limit);
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void getPhoto(FunctionContinuation continuation, String food, Integer number) {
            lookups.getPhoto(continuation, food, number);
        }

        @Override
        public void proposeReferences(FunctionContinuation continuation, List<Reference> references,
                                      List<String> skip) {
            try {
                List<NutrientEstimateService.ReferencePart> parts = new ArrayList<>();
                for (Reference reference : references == null ? List.<Reference>of() : references) {
                    if (reference == null) {
                        continue;
                    }
                    Food found = lookUp(reference.food());
                    if (found == null) {
                        continuation.complete("Nothing proposed: no food " + reference.food() + ".");
                        return;
                    }
                    double share = reference.share() == null && references.size() == 1 ? 100
                            : reference.share() == null ? Double.NaN : reference.share();
                    parts.add(new NutrientEstimateService.ReferencePart(found, share));
                }
                List<Nutrient> skipped = new ArrayList<>();
                for (String code : skip == null ? List.<String>of() : skip) {
                    Nutrient nutrient = code == null ? null : Nutrient.ofCode(code.strip().toLowerCase(Locale.ROOT));
                    if (nutrient != null) {
                        skipped.add(nutrient);
                    }
                }
                Map<Nutrient, Double> values;
                try {
                    values = nutrientEstimateService.referenceValues(food, parts, skipped);
                } catch (IllegalArgumentException e) {
                    continuation.complete("Nothing proposed: " + e.getMessage() + ".");
                    return;
                }
                proposal = new MicroProposal(List.copyOf(parts), values);
                continuation.complete("Proposed. " + proposalText(proposal)
                        + "\nThe user sees these and saves the ones they check.");
            } catch (Exception e) {
                log.warn("propose_references failed", e);
                continuation.fail(e);
            }
        }
    }

    // --- the recipe assistant ---

    @Override
    @NoTx
    public RecipeAnswer recipeTurn(AI ai, Food recipe, RecipeDraft draft, List<LLMChatMessage> conversation,
                                   Progress progress, BooleanSupplier cancelled) throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("The recipe assistant needs a model");
        }
        String key = RecipeChatService.keyOf(recipe);
        List<LLMChatMessage> turns = withKeptPhotos(ai, key, turns(conversation));
        RecipeToolsImpl tools = new RecipeToolsImpl(recipe, draft, images(turns));
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, render(DiaryPrompts.RECIPE, data(setting().dayOf(LocalDateTime.now()), List.of()))
                + "\n\n" + containersText() + "\n" + DiaryPrompts.INVENTORY_CHANGES));
        // the recipe changes with every turn: it goes with the user's message, and the messages before keep the recipe
        // they were sent with, so that each request starts with the one before and a prompt cache reads it
        List<String> recipes = recipesBefore(key, turns);
        recipes.set(turns.size() - 1, tools.recipeText("## The recipe with this message (added by nomd)"));
        List<LLMChatMessage> told = numbered(turns);
        for (int i = 0; i < told.size(); i++) {
            payload.add(withRecipe(told.get(i), recipes.get(i)));
        }
        InventoryChanges changes = new InventoryChanges(false);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(RecipeTools.class, tools)
                .and(inventoryTools()).and(bound(changes)), progress, cancelled);
        try {
            // kept for the next time the assistant is opened (the page or the app may be gone by then)
            recipeChatService.store(key, turns, recipes, text);
        } catch (Exception e) {
            log.warn("The recipe assistant's conversation was not kept", e);
        }
        return new RecipeAnswer(text, tools.draft(), tools.photos.created, List.copyOf(changes.proposed));
    }

    /** The conversation with the photos kept with it, when the model takes images; as it is when they can't be read. */
    private List<LLMChatMessage> withKeptPhotos(AI ai, String key, List<LLMChatMessage> turns) {
        if (!ai.isMultimodal()) {
            return turns;
        }
        try {
            return recipeChatService.withPhotos(key, turns);
        } catch (Exception e) {
            log.warn("The photos of the conversation before were not read", e);
            return turns;
        }
    }

    /** The recipes the messages were sent with before, to change; none when what is kept can't be read. */
    private List<String> recipesBefore(String key, List<LLMChatMessage> turns) {
        try {
            return new ArrayList<>(recipeChatService.recipes(key, turns));
        } catch (Exception e) {
            log.warn("The recipes of the conversation before were not read", e);
            return new ArrayList<>(Collections.nCopies(turns.size(), null));
        }
    }

    /** The message with the recipe after the user's words; the message itself stays as it is. */
    private static LLMChatMessage withRecipe(LLMChatMessage message, String recipe) {
        if (recipe == null) {
            return message;
        }
        LLMChatMessage told = message.copy();
        told.setContent((message.getContent() == null ? "" : message.getContent()) + "\n\n" + recipe);
        return told;
    }

    /** The user's kitchenware as the recipe assistant is told it. */
    private String containersText() throws Exception {
        List<Cookware> pieces = cookwareService.findPieces();
        if (pieces.isEmpty()) {
            return "## The user's containers\nNone saved (Kitchenware).";
        }
        StringBuilder text = new StringBuilder("## The user's containers (only for what a photo shows on the scale"
                + " or the user names; not a default)\n");
        for (Cookware piece : pieces) {
            text.append("- ").append(piece.getName()).append(": empty ").append(unit(piece.getEmptyWeight(), "g"));
            if (piece.getLidWeight() != null) {
                text.append(", lid ").append(unit(piece.getLidWeight(), "g"));
            }
            text.append('\n');
        }
        return text.toString().strip();
    }

    /** The recipe assistant's tools, changing a copy of the recipe in the editor. */
    private final class RecipeToolsImpl implements RecipeTools {

        private final PhotoToolsImpl photos;
        private final Food recipe;
        private final List<RecipeIngredient> ingredients = new ArrayList<>();
        private final List<Portion> portions = new ArrayList<>();
        private String name;
        private Double cookedWeight;

        RecipeToolsImpl(Food recipe, RecipeDraft draft, List<LLMAttachment> images) {
            this.photos = new PhotoToolsImpl(List.of(), images);
            this.recipe = recipe;
            this.name = draft.name();
            this.cookedWeight = draft.cookedWeight();
            for (RecipeIngredient ingredient : draft.ingredients()) {
                ingredients.add(line(ingredient.getFood(), ingredient.getAmount() != null ? ingredient.getAmount()
                        : ingredient.getGrams() == null ? 0 : ingredient.getGrams(), ingredient.getPortion()));
            }
            portions.addAll(draft.portions());
        }

        RecipeDraft draft() {
            List<RecipeIngredient> list = new ArrayList<>();
            for (int i = 0; i < ingredients.size(); i++) {
                RecipeIngredient source = ingredients.get(i);
                RecipeIngredient copy = line(source.getFood(), source.getAmount(), source.getPortion());
                copy.setPosition(i);
                list.add(copy);
            }
            return new RecipeDraft(name, list, cookedWeight, List.copyOf(portions));
        }

        @Override
        public void searchFoods(FunctionContinuation continuation, String query, Integer limit) {
            photos.searchFoods(continuation, query, limit);
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            photos.food(continuation, id);
        }

        @Override
        public void getPhoto(FunctionContinuation continuation, String food, Integer number) {
            photos.getPhoto(continuation, food, number);
        }

        @Override
        public void findBarcode(FunctionContinuation continuation, String barcode) {
            photos.findBarcode(continuation, barcode);
        }

        @Override
        public void createFood(FunctionContinuation continuation, NewFood food) {
            photos.createFood(continuation, food);
        }

        @Override
        public void correctFood(FunctionContinuation continuation, LabelTools.FoodCorrection correction) {
            photos.correctFood(continuation, correction);
        }

        @Override
        public void renameFood(FunctionContinuation continuation, String id, String name, String brand) {
            photos.renameFood(continuation, id, name, brand);
        }

        @Override
        public void keepPhotos(FunctionContinuation continuation, String id, List<Integer> numbers) {
            photos.keepPhotos(continuation, id, numbers);
        }

        @Override
        public void nutrientCodes(FunctionContinuation continuation) {
            photos.nutrientCodes(continuation);
        }

        @Override
        public void addIngredient(FunctionContinuation continuation, String food, Double amount, String portion,
                                  String container, Boolean withLid) {
            change(continuation, "add_ingredient", () -> ingredients.add(ingredient(food, amount, portion, container,
                    withLid)));
        }

        @Override
        public void changeIngredient(FunctionContinuation continuation, Integer number, Double amount, String portion,
                                     String food, String container, Boolean withLid) {
            change(continuation, "change_ingredient", () -> {
                int index = index(number);
                String foodId = food == null || food.isBlank()
                        ? DiaryAssistantService.foodId(ingredients.get(index).getFood()) : food;
                ingredients.set(index, ingredient(foodId, amount, portion, container, withLid));
            });
        }

        @Override
        public void removeIngredient(FunctionContinuation continuation, Integer number) {
            change(continuation, "remove_ingredient", () -> ingredients.remove(index(number)));
        }

        @Override
        public void setFinalWeight(FunctionContinuation continuation, Double grams, String container, Boolean withLid) {
            change(continuation, "set_final_weight", () -> {
                if (grams == null) {
                    cookedWeight = null;
                } else {
                    cookedWeight = net(grams, container, withLid);
                }
                refreshPortions();
            });
        }

        @Override
        public void setPortion(FunctionContinuation continuation, String portionName, Double count, Double grams) {
            change(continuation, "set_portion", () -> {
                if (portionName == null || portionName.isBlank()) {
                    throw new IllegalArgumentException("the portion's name is missing");
                }
                String wanted = portionName.strip();
                int at = -1;
                for (int i = 0; i < portions.size(); i++) {
                    if (portions.get(i).name() != null && portions.get(i).name().equalsIgnoreCase(wanted)) {
                        at = i;
                    }
                }
                if (count == null && grams == null) {
                    if (at < 0) {
                        throw new IllegalArgumentException("the recipe has no portion \"" + wanted + "\"");
                    }
                    portions.remove(at);
                    return;
                }
                if (count != null && !(count > 0) || grams != null && !(grams > 0)) {
                    throw new IllegalArgumentException("a portion's count and grams are more than 0");
                }
                String key = at >= 0 ? portions.get(at).key() : "p-" + UUID.randomUUID().toString().substring(0, 8);
                Portion portion = count != null ? new Portion(key, wanted, null, count).forFinalWeight(finalWeight())
                        : new Portion(key, wanted, grams);
                if (at >= 0) {
                    portions.set(at, portion);
                } else {
                    portions.add(portion);
                }
            });
        }

        @Override
        public void setRecipeName(FunctionContinuation continuation, String recipeName) {
            change(continuation, "set_recipe_name", () -> {
                if (recipeName == null || recipeName.isBlank()) {
                    throw new IllegalArgumentException("the name is empty");
                }
                name = recipeName.strip();
            });
        }

        /** Runs a change and answers with the recipe after it, or with why nothing changed. */
        private void change(FunctionContinuation continuation, String tool, ThrowingRunnable change) {
            try {
                change.run();
                refreshPortions();
                continuation.complete("Done. " + recipeText());
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing changed: " + e.getMessage());
            } catch (Exception e) {
                log.warn("{} failed", tool, e);
                continuation.fail(e);
            }
        }

        private int index(Integer number) {
            if (number == null || number < 1 || number > ingredients.size()) {
                throw new IllegalArgumentException("there is no ingredient " + number + " (the recipe has "
                        + ingredients.size() + ")");
            }
            return number - 1;
        }

        /** An ingredient of the model's request, or why it is not one. */
        private RecipeIngredient ingredient(String foodId, Double amount, String portionName, String container,
                                           Boolean withLid) throws Exception {
            Food food = lookUp(foodId);
            if (food == null) {
                throw new IllegalArgumentException("there is no food " + foodId);
            }
            if (recipe != null && recipe.getId() != null && recipe.getId().equals(food.getId())) {
                throw new IllegalArgumentException("a recipe can't be its own ingredient");
            }
            if (amount == null || !(amount > 0)) {
                throw new IllegalArgumentException("the amount of " + food.getName() + " is missing");
            }
            Portion portion = portionOf(food, portionName);
            double value = amount;
            if (container != null && !container.isBlank()) {
                if (portion != null) {
                    throw new IllegalArgumentException("a container goes with grams on the scale, not a portion");
                }
                value = net(amount, container, withLid);
            }
            Amounts.resolve(food, value, portion == null ? null : portion.key());
            return line(food, value, portion == null ? null : portion.key());
        }

        /** What the scale shows less the container (and its lid), or the grams when no container is given. */
        private double net(double gross, String container, Boolean withLid) throws Exception {
            if (container == null || container.isBlank()) {
                if (!(gross > 0)) {
                    throw new IllegalArgumentException("the weight is more than 0");
                }
                return gross;
            }
            Cookware piece = piece(container);
            double net = piece.netWeight(gross, Boolean.TRUE.equals(withLid));
            if (!(net > 0)) {
                throw new IllegalArgumentException(num(gross) + " g is not more than " + piece.getName()
                        + " weighs empty");
            }
            return net;
        }

        private Cookware piece(String container) throws Exception {
            String wanted = container.strip().toLowerCase(Locale.ROOT);
            List<Cookware> pieces = cookwareService.findPieces();
            for (Cookware piece : pieces) {
                if (piece.getName().toLowerCase(Locale.ROOT).equals(wanted)) {
                    return piece;
                }
            }
            List<Cookware> partly = pieces.stream()
                    .filter(piece -> piece.getName().toLowerCase(Locale.ROOT).contains(wanted)).toList();
            if (partly.size() == 1) {
                return partly.getFirst();
            }
            throw new IllegalArgumentException("the user has no container \"" + container + "\"; their containers: "
                    + (pieces.isEmpty() ? "none" : String.join(", ", pieces.stream().map(Cookware::getName).toList())));
        }

        /** The weight the portions by count divide: the final weight, else what the ingredients weigh. */
        private Double finalWeight() throws Exception {
            return cookedWeight != null ? cookedWeight : rawWeight();
        }

        private double rawWeight() throws Exception {
            double total = 0;
            for (RecipeIngredient ingredient : ingredients) {
                Double grams = grams(ingredient);
                total += grams == null ? 0 : grams;
            }
            return total;
        }

        private void refreshPortions() throws Exception {
            Double weight = finalWeight();
            portions.replaceAll(portion -> portion.forFinalWeight(weight));
        }

        private Double grams(RecipeIngredient ingredient) {
            try {
                return Amounts.resolve(ingredient.getFood(), ingredient.getAmount(), ingredient.getPortion()).grams();
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        /** The recipe as the model is told it: name, numbered ingredients, weights and portions. */
        String recipeText() throws Exception {
            return recipeText("## The recipe now");
        }

        String recipeText(String title) throws Exception {
            StringBuilder text = new StringBuilder(title).append('\n');
            text.append("Name: ").append(name == null || name.isBlank() ? "(none yet)" : name).append('\n');
            if (ingredients.isEmpty()) {
                text.append("No ingredients yet.\n");
            }
            double kcalTotal = 0;
            for (int i = 0; i < ingredients.size(); i++) {
                RecipeIngredient ingredient = ingredients.get(i);
                Food food = ingredient.getFood();
                Double grams = grams(ingredient);
                Portion portion = ingredient.getPortion() == null ? null : food.getPortion(ingredient.getPortion());
                Double energy = foodService.getNutrients(food).get(Nutrient.ENERGY);
                double factor;
                try {
                    factor = Amounts.resolve(food, ingredient.getAmount(), ingredient.getPortion()).factor();
                } catch (IllegalArgumentException e) {
                    factor = 0;
                }
                double kcal = energy == null ? 0 : energy * factor;
                kcalTotal += kcal;
                text.append(i + 1).append(". ").append(describe(food)).append(", ")
                        .append(portion != null ? num(ingredient.getAmount()) + " × " + portion.name()
                                + (grams == null ? "" : " (" + num(grams) + " g)")
                                : num(ingredient.getAmount()) + (food.isPerUnit() ? " " + unitOf(food) : " g"))
                        .append(": ").append(kcal(kcal)).append('\n');
            }
            text.append("The ingredients weigh ").append(num(rawWeight())).append(" g, ").append(kcal(kcalTotal))
                    .append(" in all.\n");
            text.append("Final weight: ").append(cookedWeight == null ? "not weighed" : num(cookedWeight) + " g")
                    .append('\n');
            if (portions.isEmpty()) {
                text.append("Portions: none");
            } else {
                List<String> list = new ArrayList<>();
                for (Portion portion : portions) {
                    list.add(portion.name() + (portion.isByCount() ? " (1/" + num(portion.servings()) + " of the dish)"
                            : "") + (portion.grams() == null ? "" : " = " + num(portion.grams()) + " g"));
                }
                text.append("Portions: ").append(String.join("; ", list));
            }
            return text.toString();
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static RecipeIngredient line(Food food, double amount, String portion) {
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(food);
        ingredient.setAmount(amount);
        ingredient.setPortion(portion);
        return ingredient;
    }

    /** The user's and the model's messages of a conversation, which ends with the user's. */
    private static List<LLMChatMessage> turns(List<LLMChatMessage> conversation) {
        List<LLMChatMessage> turns = conversation.stream()
                .filter(m -> m.getRole() == LLMRole.USER || m.getRole() == LLMRole.ASSISTANT).toList();
        if (turns.isEmpty() || turns.getLast().getRole() != LLMRole.USER) {
            throw new IllegalArgumentException("The conversation ends with the user's message");
        }
        return turns;
    }

    @Override
    @CommonTx
    public List<DiaryEntry> logProposal(LocalDate day, String mealGroup, List<Proposed> proposal) throws Exception {
        return logProposal(day, mealGroup, proposal, false, null);
    }

    @Override
    @CommonTx
    public List<DiaryEntry> logProposal(LocalDate day, String mealGroup, List<Proposed> proposal, boolean planned,
                                        String time) throws Exception {
        List<DiaryEntry> logged = new ArrayList<>();
        for (Proposed entry : proposal) {
            logged.add(diaryEntryService.add(day, entry.food(), entry.amount(), entry.portionKey(), mealGroup, time,
                    MatchMethod.LLM, planned));
        }
        return logged;
    }

    /** The entries in lines with their amounts, calories and macronutrients, and the total. */
    private String proposalText(List<Proposed> proposal) {
        StringBuilder text = new StringBuilder();
        double total = 0;
        for (int i = 0; i < proposal.size(); i++) {
            Proposed entry = proposal.get(i);
            text.append(i + 1).append(". ").append(describe(entry.food())).append(", ").append(entry.amountText())
                    .append(": ").append(macros(entry.values()));
            if (entry.note() != null && !entry.note().isBlank()) {
                text.append(" (").append(entry.note().strip()).append(')');
            }
            text.append('\n');
            total += entry.value(Nutrient.ENERGY);
        }
        return text.append("Total: ").append(kcal(total)).toString();
    }

    /** The entry of a request of the model, or why it is not one. */
    private Proposed propose(PhotoTools.EntryRequest request) throws Exception {
        Food food = lookUp(request.food());
        if (food == null) {
            throw new IllegalArgumentException("there is no food " + request.food());
        }
        if (request.amount() == null || !(request.amount() > 0)) {
            throw new IllegalArgumentException("the amount of " + food.getName() + " is missing");
        }
        Portion portion = portionOf(food, request.portion());
        Amounts.Resolved resolved = Amounts.resolve(food, request.amount(), portion == null ? null : portion.key());
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        foodService.getNutrients(food).forEach((nutrient, value) -> values.put(nutrient, value * resolved.factor()));
        String amountText = portion != null
                ? num(request.amount()) + " × " + portion.name()
                + (resolved.grams() == null ? "" : " (" + num(resolved.grams()) + " g)")
                : food.isPerUnit() ? num(request.amount()) + " " + unitOf(food) : num(request.amount()) + " g";
        return new Proposed(food, request.amount(), portion == null ? null : portion.key(), amountText,
                resolved.grams(), values, request.note());
    }

    /** The food's portion of the name (or key) the model gave, {@code null} for none given, or why there is none. */
    private static Portion portionOf(Food food, String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String wanted = name.strip();
        for (Portion candidate : food.getPortions()) {
            if (wanted.equalsIgnoreCase(candidate.name()) || wanted.equalsIgnoreCase(candidate.key())) {
                return candidate;
            }
        }
        List<String> names = food.getPortions().stream().map(Portion::name).toList();
        throw new IllegalArgumentException(food.getName() + " has no portion \"" + wanted + "\""
                + (names.isEmpty() ? " (it has none: give grams)" : "; its portions: " + String.join(", ", names)));
    }

    /** kcal per 100 g below which a label's values do not tell its product from another (zero foods are alike). */
    private static final double MIN_MATCHING_ENERGY = 10;

    /** Grams of salt in a milligram of sodium: labels give salt, nomd keeps sodium. */
    private static final double SALT_PER_SODIUM = 2.5;
    private static final double KJ_PER_KCAL = 4.184;

    /** A food of the user's from what the model read on a label, or why it is not one. */
    /** A label's values per 100 g (per unit), the catalog's and the user's own nutrients'. */
    private record LabelReading(Map<Nutrient, Double> values, Map<String, Double> ownValues) {
    }

    /**
     * Reads a label's values given for {@code per} grams (units) into values per {@code basis}: energy from kJ where
     * kcal is missing, sodium from salt where sodium is.
     *
     * @throws IllegalArgumentException for a negative value or an unknown code
     */
    private LabelReading readLabel(List<LabelTools.LabelValue> given, double basis, double per) throws Exception {
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        Double kj = null;
        Double salt = null;
        List<String> unknown = new ArrayList<>();
        Map<String, Double> ownValues = new HashMap<>();
        Map<String, NutrientUnit> ownUnits = new HashMap<>();
        for (OwnNutrient nutrient : ownNutrientService.findOwn()) {
            ownUnits.put(nutrient.getCode(), nutrient.getUnit());
        }
        for (LabelTools.LabelValue value : given == null ? List.<LabelTools.LabelValue>of() : given) {
            if (value == null || value.nutrient() == null || value.value() == null) {
                continue;
            }
            if (value.value() < 0) {
                throw new IllegalArgumentException(value.nutrient() + " is negative");
            }
            String code = value.nutrient().strip().toLowerCase(Locale.ROOT);
            double scale = basis / per;
            // the value in the unit the label prints, turned into the one nomd keeps
            switch (code) {
                case "energy_kj", "kj" -> kj = LabelUnits.kilojoules(value.value(), value.unit()) * scale;
                case "salt" -> salt = LabelUnits.saltGrams(value.value(), value.unit()) * scale;
                default -> {
                    Nutrient nutrient = Nutrient.ofCode(code);
                    if (nutrient == null && ownUnits.containsKey(code)) {
                        ownValues.put(code, LabelUnits.toStored(code, ownUnits.get(code), value.value(),
                                value.unit()) * scale);
                    } else if (nutrient == null) {
                        unknown.add(value.nutrient());
                    } else {
                        values.put(nutrient, LabelUnits.toStored(code, nutrient.getUnit(), value.value(),
                                value.unit()) * scale);
                    }
                }
            }
        }
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("unknown nutrient codes: " + String.join(", ", unknown)
                    + " (nutrient_codes lists them)");
        }
        if (!values.containsKey(Nutrient.ENERGY) && kj != null) {
            values.put(Nutrient.ENERGY, kj / KJ_PER_KCAL);
        }
        if (!values.containsKey(Nutrient.SODIUM) && salt != null) {
            values.put(Nutrient.SODIUM, salt * 1000 / SALT_PER_SODIUM);
        }
        return new LabelReading(values, ownValues);
    }

    /** The catalog's nutrients with their codes and units, then the user's own, for the model reading a label. */
    private String nutrientCodesText() throws Exception {
        StringBuilder text = new StringBuilder("Give each value with the number and the unit the label prints "
                + "(µg, mg, g, IU): never convert, nomd turns it into the unit below. A vitamin or mineral counts by its "
                + "elemental amount when the label prints it. energy_kj (kJ) and salt (g) are taken as well.\n");
        for (Nutrient nutrient : Nutrient.values()) {
            text.append("- ").append(nutrient.getCode()).append(": ").append(name(nutrient)).append(", ")
                    .append(nutrient.getUnit().getSymbol()).append('\n');
        }
        List<OwnNutrient> own = ownNutrientService.findOwn();
        if (!own.isEmpty()) {
            text.append("\nThe user's own nutrients (they track them themselves):\n");
            for (OwnNutrient nutrient : own) {
                text.append("- ").append(nutrient.getCode()).append(": ").append(nutrient.getName()).append(", ")
                        .append(nutrient.getUnit().getSymbol()).append('\n');
            }
        }
        return text.toString().strip();
    }

    /** A food as a label gives it, checked but not saved. */
    private record LabelFood(Food food, Map<Nutrient, Double> values, Map<String, Double> ownValues) {
    }

    private Food createFromLabel(LabelTools.NewFood request) throws Exception {
        LabelFood read = fromLabel(request);
        Food saved = foodEditService.save(read.food(), read.values()).food();
        if (!read.ownValues().isEmpty()) {
            ownNutrientService.setValues(saved, read.ownValues());
        }
        return saved;
    }

    /** @throws IllegalArgumentException when the label's food is not complete, or a food like it exists */
    private LabelFood fromLabel(LabelTools.NewFood request) throws Exception {
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new IllegalArgumentException("the food's name is missing");
        }
        String name = request.name().strip();
        // the user asked for this food expressly: no duplicate check, no values required (none is filled in)
        boolean override = Boolean.TRUE.equals(request.override());
        boolean supplement = Boolean.TRUE.equals(request.supplement());
        String barcode = request.barcode() == null ? null : Food.normalizeBarcode(request.barcode());
        if (barcode != null && !barcode.isBlank()) {
            if (!validGtin(barcode)) {
                throw new IllegalArgumentException("the barcode " + barcode + " is not a valid EAN (its check digit "
                        + "does not fit): read it again, or leave it out");
            }
            List<Food> known = foodService.findByBarcode(barcode);
            if (!known.isEmpty() && !override) {
                throw new IllegalArgumentException("the barcode " + barcode + " is already the food "
                        + describe(known.getFirst()) + ": use it");
            }
        }
        // a supplement's values are per unit, a food's per 100 g
        double per = supplement ? (request.perUnits() == null ? 1 : request.perUnits())
                : request.perGrams() == null ? 100 : request.perGrams();
        if (!(per > 0)) {
            throw new IllegalArgumentException((supplement ? "perUnits" : "perGrams") + " must be more than 0");
        }
        double basis = supplement ? 1 : 100;
        LabelReading reading = readLabel(request.values(), basis, per);
        Map<Nutrient, Double> values = reading.values();
        Map<String, Double> ownValues = reading.ownValues();
        // nomd's carbohydrates are the total: a European label's get the fiber (marked when it has none)
        boolean carbsWithoutFiber = !Boolean.TRUE.equals(request.carbsIncludeFiber())
                && values.containsKey(Nutrient.CARBS) && Carbs.storeAvailable(values, values.get(Nutrient.CARBS));
        List<String> missing = new ArrayList<>();
        for (Nutrient needed : List.of(Nutrient.ENERGY, Nutrient.FAT, Nutrient.CARBS, Nutrient.PROTEIN)) {
            if (!values.containsKey(needed)) {
                missing.add(needed.getCode());
            }
        }
        if (!missing.isEmpty() && !supplement && !override) {
            throw new IllegalArgumentException("the label's " + String.join(", ", missing) + " are missing (a "
                    + "supplement taken by the piece: supplement true; the user's own values count as printed; when "
                    + "the user asks for the food as it is: override true)");
        }
        Food same = override ? null : sameFood(name, request.brand(), values, supplement);
        if (same != null) {
            throw new IllegalArgumentException((same.isShared() ? "the food databases have " : "the user already has ")
                    + "the food " + describe(same) + " (the same name or the same values): use it, unless the user "
                    + "asks for a new one (then override true)");
        }
        Double unitGrams = supplement && request.unitGrams() != null && request.unitGrams() > 0
                ? request.unitGrams() : null;
        List<LabelTools.PortionRequest> requested = new ArrayList<>();
        for (LabelTools.PortionRequest portion : request.portions() == null ? List.<LabelTools.PortionRequest>of()
                : request.portions()) {
            if (portion != null && portion.name() != null && !portion.name().isBlank()) {
                requested.add(portion);
            }
        }
        if (supplement && unitGrams == null) {
            // a portion of units with its weight tells what one weighs (the package's net weight over its count)
            for (LabelTools.PortionRequest portion : requested) {
                if (portion.units() != null && portion.units() > 0 && portion.grams() != null && portion.grams() > 0) {
                    unitGrams = portion.grams() / portion.units();
                    break;
                }
            }
        }
        List<Portion> portions = new ArrayList<>();
        for (LabelTools.PortionRequest portion : requested) {
            String key = "p-" + UUID.randomUUID().toString().substring(0, 8);
            if (supplement) {
                if (portion.units() == null || !(portion.units() > 0)) {
                    throw new IllegalArgumentException("the supplement's portion " + portion.name() + " needs its "
                            + "units (how many " + (request.unitName() == null ? "units" : request.unitName() + "s")
                            + " it is); what one weighs is unitGrams (the package's net weight over its count)");
                }
                portions.add(Portion.ofUnits(key, portion.name().strip(), portion.units(), unitGrams));
                continue;
            }
            if (portion.grams() == null || !(portion.grams() > 0)) {
                throw new IllegalArgumentException("the portion " + portion.name() + " needs its grams");
            }
            portions.add(new Portion(key, portion.name().strip(), portion.grams()));
        }
        Food food = new Food();
        food.setName(name);
        if (supplement) {
            food.setKind(FoodKind.SUPPLEMENT);
            food.setUnitName(blankToNull(request.unitName()));
            food.setUnitGrams(unitGrams);
        }
        food.setBrand(blankToNull(request.brand()));
        food.setCategory(blankToNull(request.category()));
        if (barcode != null && !barcode.isBlank()) {
            food.setBarcodes(List.of(barcode));
        }
        food.setPortions(portions);
        food.setProvenance(Provenance.LABEL_PHOTO);
        food.setCarbsWithoutFiber(carbsWithoutFiber);
        food.setNotes("Read from a label photo by the language model on " + LocalDate.now() + "; check it against "
                + "the package.");
        return new LabelFood(food, values, ownValues);
    }

    /** A value as the model reads it: at most 3 decimals, no trailing zeros. */
    private static String number(double value) {
        return java.math.BigDecimal.valueOf(Math.round(value * 1000) / 1000.0).stripTrailingZeros().toPlainString();
    }

    /** A food corrected from a label, and what the model is told about it. */
    private record Correction(Food food, String text) {
    }

    /**
     * Corrects a found food from a label: the values the label gives replace the food's (the others stay), a missing
     * barcode is added. A database's food gets the user's own version, which takes the change; the user's own food
     * changes. Nothing changes when the label agrees with the food.
     *
     * @throws IllegalArgumentException when the food is not there, is a recipe, or the values are wrong
     */
    private Correction correctFromLabel(LabelTools.FoodCorrection request) throws Exception {
        Food food = request == null ? null : lookUp(request.id());
        if (food == null) {
            throw new IllegalArgumentException("no food " + (request == null ? "" : request.id())
                    + ": give the id search_foods or find_barcode answered with");
        }
        if (food.isRecipe()) {
            throw new IllegalArgumentException("a recipe's values come from its ingredients: correct the ingredient");
        }
        if (food.getId() == null) {
            // a database's food nobody used yet: stored first, as logging it would
            food = foodService.cache(food);
        }
        boolean perUnit = food.isPerUnit();
        double per = perUnit ? (request.perUnits() == null ? 1 : request.perUnits())
                : request.perGrams() == null ? 100 : request.perGrams();
        if (!(per > 0)) {
            throw new IllegalArgumentException((perUnit ? "perUnits" : "perGrams") + " must be more than 0");
        }
        LabelReading reading = readLabel(request.values(), perUnit ? 1 : 100, per);
        String barcode = request.barcode() == null ? null : Food.normalizeBarcode(request.barcode());
        if (barcode != null && !validGtin(barcode)) {
            throw new IllegalArgumentException("the barcode " + barcode + " is not a valid EAN (its check digit does "
                    + "not fit): read it again, or leave it out");
        }
        boolean newBarcode = barcode != null && !food.getBarcodes().contains(barcode);
        if (reading.values().isEmpty() && reading.ownValues().isEmpty() && !newBarcode) {
            throw new IllegalArgumentException("no values given");
        }
        Map<Nutrient, Double> stored = foodService.getNutrients(food);
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        values.putAll(stored);
        values.putAll(reading.values());
        // nomd's carbohydrates are the total: a European label's get the fiber (the label's, else the food's)
        boolean withoutFiber = food.isCarbsWithoutFiber();
        Double carbs = reading.values().get(Nutrient.CARBS);
        if (carbs != null) {
            withoutFiber = !Boolean.TRUE.equals(request.carbsIncludeFiber()) && Carbs.storeAvailable(values, carbs);
        } else if (reading.values().containsKey(Nutrient.FIBER)) {
            withoutFiber = Carbs.fiberKnown(values, withoutFiber);
        }
        List<String> changes = new ArrayList<>();
        for (Map.Entry<Nutrient, Double> value : values.entrySet()) {
            Double before = stored.get(value.getKey());
            double after = value.getValue();
            if (before == null || Math.abs(before - after) > Math.max(0.005, Math.abs(after) * 0.005)) {
                changes.add(value.getKey().getCode() + ": " + (before == null ? "none" : number(before)) + " → "
                        + number(after) + " "
                        + value.getKey().getUnit().getSymbol());
            }
        }
        Map<String, Double> own = new HashMap<>(ownNutrientService.values(food));
        for (Map.Entry<String, Double> value : reading.ownValues().entrySet()) {
            Double before = own.get(value.getKey());
            if (before == null || Math.abs(before - value.getValue()) > 1e-9) {
                changes.add(value.getKey() + ": " + (before == null ? "none" : number(before)) + " → "
                        + number(value.getValue()));
            }
        }
        if (changes.isEmpty() && !newBarcode) {
            return new Correction(null, "Nothing changed: the food " + describe(food) + " already has the label's "
                    + "values.");
        }
        boolean version = food.isShared();
        Food target = version ? foodEditService.personalize(food) : food;
        target.setCarbsWithoutFiber(withoutFiber);
        if (newBarcode) {
            List<String> codes = new ArrayList<>(target.getBarcodes());
            codes.add(barcode);
            target.setBarcodes(codes);
            changes.add("barcode " + barcode + " added");
        }
        String note = "Values corrected from a label by the language model on " + LocalDate.now() + ": "
                + String.join("; ", changes) + ".";
        target.setNotes(target.getNotes() == null || target.getNotes().isBlank() ? note
                : target.getNotes().strip() + "\n" + note);
        Food saved = foodEditService.save(target, values).food();
        if (!reading.ownValues().isEmpty()) {
            own.putAll(reading.ownValues());
            ownNutrientService.setValues(saved, own);
        }
        StringBuilder text = new StringBuilder("Corrected ");
        text.append(version ? "the user's own version of the database food (the database stays as it is; the "
                + "user's diary and recipes use the version) " : "the user's food ").append(describe(saved))
                .append(":\n- ").append(String.join("\n- ", changes));
        return new Correction(saved, text.toString());
    }

    /**
     * Renames a found food (and gives it a brand) whose name the model finds too short or poor: a shared food gets the
     * user's own version, named so; the user's own food is renamed. A note says what the name was.
     */
    private Correction renameFromModel(String id, String name, String brand) throws Exception {
        Food food = lookUp(id);
        if (food == null) {
            throw new IllegalArgumentException("no food " + id + ": give the id search_foods or find_barcode answered with");
        }
        if (food.isRecipe()) {
            throw new IllegalArgumentException("a recipe is not renamed here");
        }
        String newName = name == null ? "" : name.strip().replaceAll("\\s+", " ");
        if (newName.isEmpty()) {
            throw new IllegalArgumentException("the new name is empty");
        }
        String newBrand = brand == null || brand.isBlank() ? null : brand.strip();
        boolean sameName = newName.equals(food.getName());
        boolean sameBrand = newBrand == null || newBrand.equals(food.getBrand());
        if (sameName && sameBrand) {
            return new Correction(null, "Nothing changed: the food " + describe(food) + " already has that name.");
        }
        if (food.getId() == null) {
            // a database's food nobody used yet: stored first, as logging it would
            food = foodService.cache(food);
        }
        String before = food.getName() + (food.getBrand() == null ? "" : " (" + food.getBrand() + ")");
        boolean version = food.isShared();
        Food target = version ? foodEditService.personalize(food) : food;
        target.setName(newName);
        if (newBrand != null) {
            target.setBrand(newBrand);
        }
        String note = "Renamed by the language model on " + LocalDate.now() + "; it was " + before + ".";
        target.setNotes(target.getNotes() == null || target.getNotes().isBlank() ? note
                : target.getNotes().strip() + "\n" + note);
        Food saved = foodEditService.save(target, foodService.getNutrients(target)).food();
        return new Correction(saved, "Renamed " + (version ? "the user's own version of the database food (the "
                + "database stays as it is; the user's diary and recipes use the version) " : "the user's food ")
                + "from " + before + " to " + describe(saved) + ".");
    }

    /**
     * Keeps the user's photos of a found food that show more than its own: a shared food gets the user's own version,
     * which has them; they are added to those of the user's own food.
     */
    private Correction keepPhotosOf(String id, List<Integer> numbers, List<LLMAttachment> images) throws Exception {
        Food food = lookUp(id);
        if (food == null) {
            throw new IllegalArgumentException("no food " + id + ": give the id search_foods or find_barcode answered with");
        }
        if (food.isRecipe()) {
            throw new IllegalArgumentException("a recipe's photos are not kept here");
        }
        // checked before a database's food gets a version of the user's
        if (numbers == null || numbers.stream().noneMatch(number -> isPhoto(number, images))) {
            throw new IllegalArgumentException("none of the numbers is a photo of this conversation");
        }
        boolean version = food.isShared();
        Food target = version ? foodEditService.personalize(food) : food;
        int before = target.getPhotos().size();
        Food saved = withPhotos(target, null, numbers, images);
        int added = saved.getPhotos().size() - before;
        return new Correction(saved, (added == 0 ? "No photo was added (the food has them already): "
                : "Kept " + added + (added == 1 ? " photo" : " photos") + " with ")
                + (version ? "the user's own version of the database food (the database stays as it is; the user's "
                + "diary and recipes use the version) " : "the user's food ") + describe(saved) + ".");
    }

    /**
     * A food that is the product of the label: one of the user's own named the same but for spaces, case and accents
     * ("kus kus" is "kuskus"), or one of the user's or the databases' (sharing a word of the name, or the brand) whose
     * energy, fat, carbs and protein are those of the label. The model searched, but a name read from a package is
     * often spelled differently from the stored one, or in another language. The values say nothing of a supplement
     * or a food with next to no energy (every zero food has the same values), so only the name counts then.
     */
    private Food sameFood(String name, String brand, Map<Nutrient, Double> values, boolean supplement)
            throws Exception {
        String key = compact(name);
        List<Food> candidates = new ArrayList<>(foodService.findOwnCandidates(name, 50));
        for (Food own : candidates) {
            if (!own.isRecipe() && compact(own.getName()).equals(key)) {
                return own;
            }
        }
        if (supplement || values.getOrDefault(Nutrient.ENERGY, 0.0) < MIN_MATCHING_ENERGY
                || !values.keySet().containsAll(List.of(Nutrient.FAT, Nutrient.CARBS, Nutrient.PROTEIN))) {
            return null;
        }
        candidates.addAll(foodService.findSharedCandidates(name, 30));
        if (brand != null && !brand.isBlank()) {
            candidates.addAll(foodService.findSharedCandidates(brand, 30));
        }
        for (Food candidate : candidates) {
            if (candidate.isRecipe()) {
                continue;
            }
            Map<Nutrient, Double> stored = foodService.getNutrients(candidate);
            boolean equal = true;
            for (Nutrient nutrient : List.of(Nutrient.ENERGY, Nutrient.FAT, Nutrient.CARBS, Nutrient.PROTEIN)) {
                Double a = stored.get(nutrient);
                double b = values.get(nutrient);
                equal &= a != null && Math.abs(a - b) <= Math.max(0.05, b * 0.005);
            }
            if (equal) {
                return candidate;
            }
        }
        return null;
    }

    /** The letters and digits of a name, lower case, without accents. */
    private static String compact(String name) {
        return java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** What the model is told about a food it created: its values, and a doubt when the energy does not add up. */
    private String createdText(Food food) throws Exception {
        StringBuilder text = new StringBuilder("Created the user's food ").append(details(food))
                .append("\nCompare each value above with the label, number and unit; correct_food fixes one read "
                        + "wrong.");
        Map<Nutrient, Double> values = foodService.getNutrients(food);
        // the carbohydrates are the total: without the fiber 4 kcal/g, the fiber 2
        Double available = Carbs.available(values);
        double fromMacros = 4 * (available == null ? 0 : available) + 4 * values.getOrDefault(Nutrient.PROTEIN, 0.0)
                + 9 * values.getOrDefault(Nutrient.FAT, 0.0) + 2 * values.getOrDefault(Nutrient.FIBER, 0.0)
                + 7 * values.getOrDefault(Nutrient.ALCOHOL, 0.0);
        double energy = values.getOrDefault(Nutrient.ENERGY, 0.0);
        if (energy > 0 && Math.abs(fromMacros - energy) > Math.max(20, energy * 0.15)) {
            text.append("\nCheck the reading: fat, carbs and protein give ").append(kcal(fromMacros))
                    .append(" but the energy is ").append(kcal(energy)).append(".");
        }
        return text.toString();
    }

    /** Whether the digits are an EAN-8, UPC-A, EAN-13 or GTIN-14 whose check digit fits. */
    static boolean validGtin(String digits) {
        int length = digits.length();
        if (length != 8 && length != 12 && length != 13 && length != 14) {
            return false;
        }
        int sum = 0;
        for (int i = length - 2, weight = 3; i >= 0; i--, weight = 4 - weight) {
            sum += (digits.charAt(i) - '0') * weight;
        }
        return (10 - sum % 10) % 10 == digits.charAt(length - 1) - '0';
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    /** The tools of a turn of reading photos: searching, looking into and creating foods, and the proposal. */
    private final class PhotoToolsImpl implements PhotoTools {

        private final Tools lookups = new Tools(List.of());
        private List<Proposed> proposal;
        private final List<Food> created = new ArrayList<>();
        private final List<LLMAttachment> images;

        PhotoToolsImpl(List<Proposed> proposal, List<LLMAttachment> images) {
            this.proposal = List.copyOf(proposal);
            this.images = images;
        }

        @Override
        public void searchFoods(FunctionContinuation continuation, String query, Integer limit) {
            lookups.searchFoods(continuation, query, limit);
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            lookups.food(continuation, id);
        }

        @Override
        public void getPhoto(FunctionContinuation continuation, String food, Integer number) {
            lookups.getPhoto(continuation, food, number);
        }

        @Override
        public void findBarcode(FunctionContinuation continuation, String barcode) {
            try {
                String code = barcode == null ? "" : Food.normalizeBarcode(barcode);
                List<Food> foods = code == null || code.isBlank() ? List.of() : foodService.findByBarcode(code);
                if (foods.isEmpty()) {
                    continuation.complete("No food has the barcode " + barcode + ".");
                    return;
                }
                StringBuilder text = new StringBuilder();
                for (Food food : foods) {
                    text.append("- ").append(describe(food)).append('\n');
                }
                continuation.complete(text.toString());
            } catch (Exception e) {
                log.warn("find_barcode failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void nutrientCodes(FunctionContinuation continuation) {
            try {
                continuation.complete(nutrientCodesText());
            } catch (Exception e) {
                log.warn("nutrient_codes failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void createFood(FunctionContinuation continuation, NewFood food) {
            try {
                Food saved = createFromLabel(food);
                saved = withPhotos(saved, food.photo(), food.morePhotos(), images);
                created.add(saved);
                List<Integer> named = new ArrayList<>(food.morePhotos() == null ? List.of() : food.morePhotos());
                named.addFirst(food.photo());
                continuation.complete(createdText(saved) + missingPhotos(named, images));
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was created: " + e.getMessage());
            } catch (Exception e) {
                log.warn("create_food failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void correctFood(FunctionContinuation continuation, LabelTools.FoodCorrection correction) {
            try {
                Correction corrected = correctFromLabel(correction);
                Food kept = corrected.food() == null || corrected.food().isShared() ? corrected.food()
                        : withPhotos(corrected.food(), null, correction.photos(), images);
                Correction done = new Correction(kept, corrected.text());
                if (done.food() != null) {
                    created.removeIf(food -> Objects.equals(food.getId(), done.food().getId()));
                    created.add(done.food());
                }
                continuation.complete(done.text() + (kept == null || kept.isShared() ? ""
                        : missingPhotos(correction.photos(), images)));
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was changed: " + e.getMessage());
            } catch (Exception e) {
                log.warn("correct_food failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void renameFood(FunctionContinuation continuation, String id, String name, String brand) {
            try {
                Correction done = renameFromModel(id, name, brand);
                if (done.food() != null) {
                    created.removeIf(food -> Objects.equals(food.getId(), done.food().getId()));
                    created.add(done.food());
                }
                continuation.complete(done.text());
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was changed: " + e.getMessage());
            } catch (Exception e) {
                log.warn("rename_food failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void keepPhotos(FunctionContinuation continuation, String id, List<Integer> numbers) {
            try {
                Correction done = keepPhotosOf(id, numbers, images);
                created.removeIf(food -> Objects.equals(food.getId(), done.food().getId()));
                created.add(done.food());
                continuation.complete(done.text() + missingPhotos(numbers, images));
            } catch (IllegalArgumentException e) {
                continuation.complete("Nothing was changed: " + e.getMessage());
            } catch (Exception e) {
                log.warn("keep_photos failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void proposeEntries(FunctionContinuation continuation, List<EntryRequest> entries) {
            try {
                List<Proposed> made = new ArrayList<>();
                List<String> errors = new ArrayList<>();
                List<EntryRequest> requests = entries == null ? List.of() : entries;
                for (int i = 0; i < requests.size(); i++) {
                    try {
                        made.add(propose(requests.get(i)));
                    } catch (IllegalArgumentException e) {
                        errors.add("Entry " + (i + 1) + ": " + e.getMessage());
                    }
                }
                if (!errors.isEmpty()) {
                    continuation.complete("Nothing was proposed, the proposal stays as it was.\n"
                            + String.join("\n", errors));
                    return;
                }
                proposal = List.copyOf(made);
                continuation.complete(made.isEmpty() ? "The proposal is empty now."
                        : "Proposed to the user:\n" + proposalText(made));
            } catch (Exception e) {
                log.warn("propose_entries failed", e);
                continuation.fail(e);
            }
        }
    }

    /**
     * The food with the user's photos of the numbers given (1 the first) added to its photos: the main one first (it
     * becomes the food's main photo when the food has none), then the others (its label, the ingredients); a number
     * that is no photo of the user's is passed over, and so is a photo the food has already (kept in an earlier turn).
     */
    private Food withPhotos(Food food, Integer main, List<Integer> more, List<LLMAttachment> images) {
        Set<Integer> numbers = new java.util.LinkedHashSet<>();
        if (main != null) {
            numbers.add(main);
        }
        if (more != null) {
            numbers.addAll(more);
        }
        for (Integer number : numbers) {
            if (!isPhoto(number, images)) {
                continue;
            }
            LLMAttachment image = images.get(number - 1);
            try {
                if (hasPhoto(food, image)) {
                    continue;
                }
                food = foodService.addPhoto(food, image.getName(), image.getData());
            } catch (Exception e) {
                log.warn("Keeping a photo of {} failed", food.getName(), e);
            }
        }
        return food;
    }

    private static boolean isPhoto(Integer number, List<LLMAttachment> images) {
        return number != null && number >= 1 && number <= images.size()
                && images.get(number - 1).getKind() == LLMAttachment.Kind.IMAGE;
    }

    /** Whether the food has this very photo: the same file by its name (but for the type) and its bytes. */
    private boolean hasPhoto(Food food, LLMAttachment image) throws Exception {
        for (Resource photo : foodService.photos(food)) {
            if (Objects.equals(baseName(photo.getOriginalName()), baseName(image.getName()))
                    && java.util.Arrays.equals(resourceService.getResourceData(photo), image.getData())) {
                return true;
            }
        }
        return false;
    }

    private static String baseName(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }

    /** What the model is told about the numbers it gave that are no photo of the conversation; empty when all are. */
    private static String missingPhotos(List<Integer> numbers, List<LLMAttachment> images) {
        List<String> missing = numbers == null ? List.of() : numbers.stream()
                .filter(number -> number != null && (number < 1 || number > images.size()))
                .distinct().map(String::valueOf).toList();
        return missing.isEmpty() ? "" : "\nNot kept, there is no photo " + String.join(", ", missing)
                + " in this conversation.";
    }

    /** What get_photo answers: the food's photo goes into the pending ones of the round, the text says so. */
    private String showPhoto(String id, Integer number) throws Exception {
        ShownPhotos shown = SHOWN_PHOTOS.get();
        if (shown == null || !shown.sees) {
            return "This model does not take images, so it cannot see the food's photos.";
        }
        Food food = lookUp(id);
        if (food == null) {
            return "There is no food " + id + " (or it is not yours).";
        }
        List<Resource> photos = foodService.photos(food);
        if (photos.isEmpty()) {
            return showOffPhoto(food, number, shown);
        }
        int which = number == null ? 1 : number;
        if (which < 1 || which > photos.size()) {
            return describe(food) + " has " + photos.size() + (photos.size() == 1 ? " photo" : " photos")
                    + ": ask for 1" + (photos.size() == 1 ? "" : " to " + photos.size()) + ".";
        }
        if (shown.shown >= MAX_SHOWN_PHOTOS) {
            return "No more photos in this turn: " + MAX_SHOWN_PHOTOS + " were shown already.";
        }
        Resource photo = photos.get(which - 1);
        byte[] data = resourceService.getResourceData(photo);
        shown.pending.add(LLMAttachment.of(LLMAttachment.Kind.IMAGE,
                photo.getMimeType() == null ? "image/jpeg" : photo.getMimeType(),
                "food-" + food.getId() + "-" + which + ".jpg", data));
        shown.shown++;
        return "Photo " + which + " of " + photos.size() + " of " + describe(food) + " follows in the next message.";
    }

    /** Where Open Food Facts' photos of the food are, with what each shows: the package first, then its nutrition table. */
    private Map<String, String> offPhotos(Food food) {
        ReferenceStore.Photos photos = offPhotoService.find(food);
        Map<String, String> paths = new LinkedHashMap<>();
        if (photos != null && photos.photo() != null) {
            paths.put(photos.photo(), "the package");
        }
        if (photos != null && photos.labelPhoto() != null) {
            paths.putIfAbsent(photos.labelPhoto(), "the nutrition table");
        }
        return paths;
    }

    /** As {@link #showPhoto}, of Open Food Facts' photos of a food that has none of its own. */
    private String showOffPhoto(Food food, Integer number, ShownPhotos shown) throws Exception {
        List<Map.Entry<String, String>> photos = List.copyOf(offPhotos(food).entrySet());
        if (photos.isEmpty()) {
            return describe(food) + " has no photo.";
        }
        int which = number == null ? 1 : number;
        if (which < 1 || which > photos.size()) {
            return "Open Food Facts has " + photos.size() + (photos.size() == 1 ? " photo of " : " photos of ")
                    + describe(food) + ": ask for 1" + (photos.size() == 1 ? "" : " to " + photos.size()) + ".";
        }
        if (shown.shown >= MAX_SHOWN_PHOTOS) {
            return "No more photos in this turn: " + MAX_SHOWN_PHOTOS + " were shown already.";
        }
        byte[] data = offPhotoService.load(photos.get(which - 1).getKey(), OffPhotoCache.Size.FULL);
        if (data == null) {
            return "Open Food Facts' photo of " + describe(food) + " can't be had now.";
        }
        shown.pending.add(LLMAttachment.of(LLMAttachment.Kind.IMAGE, "image/jpeg",
                "openfoodfacts-" + which + ".jpg", data));
        shown.shown++;
        return "Photo " + which + " of " + photos.size() + " (" + photos.get(which - 1).getValue()
                + ") Open Food Facts has of " + describe(food) + " follows in the next message, made small.";
    }

    /** Asks the model, runs the tools it calls and asks again, until it answers or the rounds run out. */
    private String converse(AI ai, List<LLMChatMessage> payload, FunctionSet functions, Progress progress,
                            BooleanSupplier cancelled) throws Exception {
        return converse(ai, payload, functions, progress, cancelled, new WebPages(List.of()));
    }

    /** @param pages told of the pages of the web read on the way */
    private String converse(AI ai, List<LLMChatMessage> payload, FunctionSet functions, Progress progress,
                            BooleanSupplier cancelled, WebPages pages) throws Exception {
        InferenceService service = inferenceServices.forAIOrThrow(ai);
        ShownPhotos outer = SHOWN_PHOTOS.get();
        ShownPhotos shown = new ShownPhotos(ai.isMultimodal());
        SHOWN_PHOTOS.set(shown);
        try {
            return converse(service, payload, withWeb(ai, functions, progress, cancelled, pages), progress, cancelled, shown,
                    MAX_TOOL_ROUNDS);
        } finally {
            if (outer == null) {
                SHOWN_PHOTOS.remove();
            } else {
                SHOWN_PHOTOS.set(outer);
            }
        }
    }

    private String converse(InferenceService service, List<LLMChatMessage> payload, FunctionSet functions,
                            Progress progress, BooleanSupplier cancelled, ShownPhotos shown, int rounds)
            throws Exception {
        for (int round = 0; ; round++) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            boolean last = round >= rounds;
            Round answer = ask(service, payload, functions, last);
            if (answer.calls().isEmpty() || last) {
                return answer.text() == null ? "" : answer.text().strip();
            }
            payload.add(LLMChatMessage.ofToolCalls(answer.text(), answer.calls()));
            for (LLMToolCall call : answer.calls()) {
                log.debug("Diary tool call {} {}", call.getName(), call.getArguments());
                progress.toolCalled(call.getName(), call.getArguments());
                String result;
                try {
                    // on this thread: the tools need its request scope
                    result = functions.call(call.getName(), call.getArguments(), Runnable::run, cancelled).get();
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    result = "Error: " + cause.getMessage();
                }
                log.debug("Diary tool answer {}: {}", call.getName(), StringUtils.abbreviate(result, 300));
                payload.add(LLMChatMessage.ofToolResult(call.getId(), result));
            }
            if (!shown.pending.isEmpty()) {
                // a tool's answer is text only: the photos come as the next message
                LLMChatMessage photos = LLMChatMessage.of(LLMRole.USER, shown.pending.size() == 1
                        ? "The photo get_photo showed." : "The photos get_photo showed, in the order asked.");
                shown.pending.forEach(photos::addAttachment);
                shown.pending.clear();
                payload.add(photos);
            }
        }
    }

    private record Round(String text, List<LLMToolCall> calls) {
    }

    // --- the web ---

    /**
     * The tools with {@link WebTools} when the user may use the web and a search source is set up; as they are
     * otherwise.
     */
    private FunctionSet withWeb(AI ai, FunctionSet functions, Progress progress, BooleanSupplier cancelled,
                                WebPages pages) {
        try {
            if (functions.contains("web_search") || !webSearchService.allowed() || !webSearchService.searchable()) {
                return functions;
            }
        } catch (Exception e) {
            log.warn("Whether the web may be used is not known: {}", e.getMessage(), e);
            return functions;
        }
        return functions.and(inferenceServices.getFunctionRegistry().bind(WebTools.class,
                new WebLookups(ai, progress, cancelled, pages)));
    }

    /** {@link WebTools} of one conversation: the question goes to the user's model for the web, which this waits for. */
    private final class WebLookups implements WebTools {

        private final AI ai;
        private final Progress progress;
        private final BooleanSupplier cancelled;
        private final WebPages pages;

        WebLookups(AI ai, Progress progress, BooleanSupplier cancelled, WebPages pages) {
            this.pages = pages;
            this.ai = ai;
            this.progress = progress;
            this.cancelled = cancelled;
        }

        @Override
        public void webSearch(FunctionContinuation continuation, String question) {
            if (StringUtils.isBlank(question)) {
                continuation.fail("Give the question");
                return;
            }
            answer(continuation, question.strip(), true);
        }

        @Override
        public void readWebPage(FunctionContinuation continuation, String url, String question) {
            if (StringUtils.isBlank(url)) {
                continuation.fail("Give the address of the page");
                return;
            }
            answer(continuation, "Read " + url.strip() + " and " + (StringUtils.isBlank(question)
                    ? "say in short what it says." : "answer: " + question.strip()), false);
        }

        private void answer(FunctionContinuation continuation, String question, boolean withSearch) {
            try {
                String answer = research(ai, question, withSearch, progress, cancelled, pages);
                pages.foundIn(answer);
                continuation.complete(answer.isBlank() ? "The web search gave no answer." : answer);
            } catch (CancellationException e) {
                throw e;
            } catch (Exception e) {
                log.debug("The web search failed: {}", e.getMessage(), e);
                continuation.fail("The web search failed: " + e.getMessage());
            }
        }
    }

    /**
     * Looks something up: the user's model for the web (else the model of the conversation) gets the question and
     * {@link WebResearchTools}, with {@code search} only when {@code withSearch}, and its answer is the result.
     */
    private String research(AI conversation, String question, boolean withSearch, Progress progress,
                            BooleanSupplier cancelled, WebPages seen) throws Exception {
        AI model = webSearchService.model(conversation);
        if (model == null) {
            throw new IllegalStateException("there is no model to search the web with");
        }
        com.github.enerccio.nomd.domain.web.WebSearchConfig config = webSearchService.searchConfig();
        int maxSearches = withSearch ? config.maxSearches() : 0;
        int maxPages = config.maxPages();
        List<LLMChatMessage> payload = new ArrayList<>();
        UserSetting setting = setting();
        LocalDate today = setting.dayOf(LocalDateTime.now());
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, DiaryPrompts.WEB_RESEARCH.formatted(maxSearches, maxPages,
                withSearch ? String.join(", ", webSearchService.sourceNames()) : "none, read the page given",
                today, countryText(setting.getCountry(), diaryDayService.countryOn(today)))));
        payload.add(LLMChatMessage.of(LLMRole.USER, question));
        Research research = new Research(maxSearches, maxPages, seen);
        FunctionSet tools = inferenceServices.getFunctionRegistry().bind(WebResearchTools.class, research);
        if (!withSearch) {
            // a page only: no search is offered
            tools = FunctionSet.bind(tools.getDefinitions().stream()
                    .filter(definition -> definition.getName().equals("read_page")).toList(), research);
        }
        log.debug("Web research with {}: {}", model.getName(), question);
        return converse(inferenceServices.forAIOrThrow(model), payload, tools, progress, cancelled,
                new ShownPhotos(false), Math.min(maxSearches + maxPages + 2, 30));
    }

    /** The searches and pages of one research, counted against the limits. */
    private final class Research implements WebResearchTools {

        private final int maxSearches;
        private final int maxPages;
        private int searches;
        private final WebPages seen;
        private int pages;

        Research(int maxSearches, int maxPages, WebPages seen) {
            this.seen = seen;
            this.maxSearches = maxSearches;
            this.maxPages = maxPages;
        }

        @Override
        public void search(FunctionContinuation continuation, String query, String source) {
            if (StringUtils.isBlank(query)) {
                continuation.fail("Give the words to search for");
                return;
            }
            if (++searches > maxSearches) {
                continuation.fail("The limit of " + maxSearches + " searches is reached. Answer with what you have.");
                return;
            }
            try {
                continuation.complete(webSearchService.search(query.strip(), source));
            } catch (Exception e) {
                continuation.fail(e.getMessage());
            }
        }

        @Override
        public void readPage(FunctionContinuation continuation, String url, String find, Integer part) {
            if (StringUtils.isBlank(url)) {
                continuation.fail("Give the address of the page");
                return;
            }
            if (++pages > maxPages) {
                continuation.fail("The limit of " + maxPages + " pages is reached. Answer with what you have.");
                return;
            }
            try {
                String page = webSearchService.page(url.strip(), find, part);
                seen.read(url.strip());
                continuation.complete(page);
            } catch (Exception e) {
                continuation.fail(e.getMessage());
            }
        }
    }

    private Round ask(InferenceService service, List<LLMChatMessage> payload, FunctionSet functions, boolean last)
            throws Exception {
        CompletableFuture<Round> done = new CompletableFuture<>();
        service.round(new ArrayList<>(payload), null, functions, last, new InferenceService.InferenceRoundCallback() {
            @Override
            public void onRound(String text, List<LLMToolCall> calls, InferenceService.RoundUsage usage) {
                done.complete(new Round(text, calls == null ? List.of() : calls));
            }

            @Override
            public void onCancel() {
                done.completeExceptionally(new CancellationException());
            }

            @Override
            public void onError(Throwable exception) {
                done.completeExceptionally(exception);
            }
        });
        try {
            return done.get(ROUND_MINUTES, TimeUnit.MINUTES);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        }
    }

    /** The tools of one request: the selection it was asked with. */
    private final class Tools implements DiaryTools {

        private final List<Selected> selection;

        Tools(List<Selected> selection) {
            this.selection = selection;
        }

        @Override
        public void searchFoods(FunctionContinuation continuation, String query, Integer limit) {
            try {
                int count = limit == null || limit <= 0 ? 10 : Math.min(limit, 30);
                List<Food> foods = foodService.search(query, count);
                if (foods.isEmpty()) {
                    continuation.complete("No food matches \"" + query + "\".");
                    return;
                }
                StringBuilder text = new StringBuilder();
                for (Food food : foods) {
                    Double energy = foodService.getNutrients(food).get(Nutrient.ENERGY);
                    text.append("- ").append(describe(food)).append(": ")
                            .append(energy == null ? "energy unknown" : kcal(energy) + " per "
                                    + (food.isPerUnit() ? unitOf(food) : "100 g")).append('\n');
                }
                continuation.complete(text.toString());
            } catch (Exception e) {
                log.warn("search_foods failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void selectedItems(FunctionContinuation continuation) {
            continuation.complete(selection(selection));
        }

        @Override
        public void food(FunctionContinuation continuation, String id) {
            try {
                Food food = lookUp(id);
                continuation.complete(food == null ? "There is no food " + id + " (or it is not yours)." : details(food));
            } catch (Exception e) {
                log.warn("food failed", e);
                continuation.fail(e);
            }
        }

        @Override
        public void getPhoto(FunctionContinuation continuation, String id, Integer number) {
            run(continuation, "get_photo", () -> showPhoto(id, number));
        }
        @Override
        public void day(FunctionContinuation continuation, String date) {
            run(continuation, "day", () -> dayText(parseDay(date)));
        }

        @Override
        public void week(FunctionContinuation continuation, String date) {
            run(continuation, "week", () -> {
                LocalDate monday = parseDay(date).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                return rangeText(monday, monday.plusDays(6));
            });
        }

        @Override
        public void days(FunctionContinuation continuation, String from, String to) {
            run(continuation, "days", () -> rangeText(parseDay(from), parseDay(to)));
        }

        @Override
        public void biometrics(FunctionContinuation continuation, String metric, String from, String to) {
            run(continuation, "biometrics", () -> biometricText(metric, parseDay(from), parseDay(to)));
        }

        @Override
        public void topFoods(FunctionContinuation continuation, String nutrient, String from, String to,
                             Integer limit) {
            run(continuation, "top_foods", () -> topFoodsText(nutrient, parseDay(from), parseDay(to),
                    limit == null || limit <= 0 ? 10 : Math.min(limit, 30)));
        }

        @Override
        public void searchDiary(FunctionContinuation continuation, String query, String from, String to, String meal,
                                String nutrient, Double min, Double max, Boolean forward, String sort, Integer limit) {
            run(continuation, "search_diary", () -> searchDiaryText(query, blankDay(from), blankDay(to), meal,
                    nutrient == null || nutrient.isBlank() ? null : nutrientOf(nutrient), min, max,
                    Boolean.TRUE.equals(forward), sort != null && sort.strip().equalsIgnoreCase("name"),
                    limit == null || limit <= 0 ? 30 : Math.min(limit, 100)));
        }

        @Override
        public void evaluations(FunctionContinuation continuation, String from, String to) {
            run(continuation, "evaluations", () -> evaluationsText(parseDay(from), parseDay(to)));
        }

        /** Answers with the text, or with what was wrong with the call (the model may correct it). */
        private void run(FunctionContinuation continuation, String name, Callable<String> text) {
            try {
                continuation.complete(text.call());
            } catch (IllegalArgumentException | DateTimeParseException e) {
                continuation.complete("Error: " + e.getMessage());
            } catch (Exception e) {
                log.warn("{} failed", name, e);
                continuation.fail(e);
            }
        }
    }

    /** The review's own tools. */
    private final class ReviewToolsImpl implements ReviewTools {

        private final Tools lookups = new Tools(List.of());

        @Override
        public void usualMeals(FunctionContinuation continuation, String from, String to) {
            lookups.run(continuation, "usual_meals", () -> usualMealsText(parseDay(from), parseDay(to)));
        }

        @Override
        public void periods(FunctionContinuation continuation, String kind, String until, Integer count) {
            lookups.run(continuation, "periods", () -> periodsText(kind, parseDay(until), count));
        }

        @Override
        public void reviews(FunctionContinuation continuation, Integer limit) {
            lookups.run(continuation, "reviews", () -> reviewsText(limit == null || limit <= 0 ? 10
                    : Math.min(limit, 50)));
        }

        @Override
        public void review(FunctionContinuation continuation, String id) {
            lookups.run(continuation, "review", () -> reviewText(id));
        }
    }

    /** The food of an id the model gives: a number, or source:id. */
    private Food lookUp(String id) throws Exception {
        if (id == null || id.isBlank()) {
            return null;
        }
        String text = id.strip();
        if (text.startsWith("[") || text.startsWith("food ")) {
            text = text.replaceAll("[^0-9A-Za-z:_.-]", " ").replace("food", "").strip();
        }
        if (text.matches("\\d+")) {
            return foodService.findVisible(Long.parseLong(text));
        }
        if (text.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) {
            // a food's id in the HTTP API
            return foodService.findVisible(text);
        }
        int colon = text.indexOf(':');
        Food food = colon <= 0 ? null : foodService.findReference(text.substring(0, colon), text.substring(colon + 1));
        // a database's food the user has their own version of is that version
        Food version = foodService.versionOf(food);
        return version != null ? version : food;
    }

    // --- other days ---

    /** The longest range the tools look at. */
    private static final int MAX_RANGE_DAYS = 92;

    private static LocalDate parseDay(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("a day is needed, an ISO date like 2026-11-17");
        }
        return LocalDate.parse(text.strip());
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("the last day " + to + " is before the first " + from);
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_RANGE_DAYS) {
            throw new IllegalArgumentException("at most " + MAX_RANGE_DAYS + " days at once");
        }
    }

    /**
     * The day's cheat meal for the prompts: the day's own (what it ate over its budget and what that takes off the days
     * after it), the one before it that lowers its budget (the budget given counts it already), or none.
     */
    private String cheatText(LocalDate day, Double budget) throws Exception {
        DiaryDayService.Cheat cheat = diaryDayService.cheatFor(day);
        if (cheat == null) {
            return "no";
        }
        if (cheat.day().equals(day)) {
            return "yes: the user planned a cheat meal on this day. Eating over the budget is meant, not a lapse: what "
                    + "the day eats over its budget (" + kcal(cheat.over()) + " so far) is taken off the budgets of the "
                    + DiaryDayService.Cheat.DAYS + " days after it in equal parts (" + kcal(cheat.perDay())
                    + " a day, until " + cheat.until() + ", sooner when the user repays more early)";
        }
        if (budget == null) {
            return "no; there is a cheat meal on " + cheat.day() + ", but with no daily limit set it lowers no budget";
        }
        double deficit = cheat.deficit(day);
        if (deficit < 0.5 && cheat.remaining(day) > 0) {
            return "no; the cheat meal of " + cheat.day() + " went " + kcal(cheat.over()) + " over its budget, but this "
                    + "day is a holiday and pays nothing of it";
        }
        if (deficit < 0.5) {
            return "no; the cheat meal of " + cheat.day() + " (" + kcal(cheat.over()) + " over its budget) is paid off "
                    + "before this day, so this day's budget is not lowered";
        }
        String repaid = cheat.repaid(day) < 0.5 ? "" : ", " + kcal(cheat.repaid(day)) + " of it repaid early by the "
                + "user's choice";
        double left = cheat.remaining(day);
        return "no; the cheat meal of " + cheat.day() + " went " + kcal(cheat.over()) + " over its budget, so this "
                + "day's budget is " + kcal(deficit) + " lower to make up for it" + repaid + " (the budget above counts "
                + "it already; " + (left < 0.5 ? "this day pays it off" : kcal(left) + " left to pay after this day, "
                + "until " + cheat.until()) + ")";
    }

    /** That the day is a holiday, after its budget in the prompts, and what that adds to it; empty when it is none. */
    private static String holidayText(DiaryDayService.DayLimit limit) {
        if (!limit.holiday()) {
            return "";
        }
        return limit.holidayRaises() ? " (holiday: the user raised this day's limit by " + kcal(limit.raise())
                + " to what they burn, their TDEE, to maintain their weight on it)"
                : " (holiday: the user means to maintain their weight on this day; its limit is not raised)";
    }

    /**
     * The calories saved around the day, after its budget in the prompts: that the budget is raised by what the day
     * before saved, and what the day itself moved on; empty when neither.
     */
    private String savingText(LocalDate day) throws Exception {
        DiaryDayService.Saving saving = diaryDayService.savingFor(day);
        String text = "";
        if (saving.received() >= 0.5) {
            text += " (raised: " + kcal(saving.received()) + " of it were saved by the user on " + day.minusDays(1)
                    + " and moved to this day)";
        }
        if (saving.moved() >= 0.5) {
            text += " (the user saved " + kcal(saving.moved()) + " of what this day left and moved them to the budget of "
                    + day.plusDays(1) + ")";
        }
        return text;
    }

    /** A day as the system prompt shows the current one. */
    private String dayText(LocalDate day) throws Exception {
        DiaryTemplateData data = data(day, List.of());
        return "# " + data.getDayOfWeek() + " " + data.getDay() + " (finished: " + data.getDayFinished() + ")\n"
                + "- Weight: " + data.getWeight() + "\n"
                + "- Eaten: " + data.getEaten() + " of a budget of " + data.getBudget() + "; burned by exercise: "
                + data.getBurned() + "; left: " + data.getLeft() + "\n"
                + "- Cheat meal: " + data.getCheat() + "\n"
                + "- Protein " + data.getProtein() + ", carbohydrates " + data.getCarbs() + ", fat " + data.getFat()
                + ", fiber " + data.getFiber() + "\n"
                + "- Energy split: " + data.getMacroSplit() + "\n"
                + "- Water: " + data.getWater() + "\n\n"
                + "## Food\n" + data.getDayOverview() + "\n\n"
                + "## Biometrics\n" + data.getBiometrics() + "\n\n"
                + "## Exercise\n" + data.getExercise() + "\n\n"
                + "## Nutrients (with the targets)\n" + data.getNutrients();
    }

    /**
     * The day's water against its goal, for the prompts, as the diary's water bar counts it: what the user logged, the
     * water in the food and drinks (its known values, and by difference for foods without one) and the whole against
     * the goal.
     */
    private static String waterText(DiaryDayService.Water water, double food, double estimated) {
        double inFood = Math.max(0, food) + Math.max(0, estimated);
        double total = water.amount() + inFood;
        double goal = water.goal().amount();
        return String.format(Locale.ROOT, "%,.0f ml in all of a goal of %,.0f ml (%d %%, the goal is %s): %,.0f ml "
                        + "drunk as water + %,.0f ml in food and drinks%s", total, goal,
                goal > 0 ? Math.round(total / goal * 100) : 0,
                water.goal().automatic() ? "recommended from the user's body" : "the user's own", water.amount(),
                inFood, estimated >= 1 ? String.format(Locale.ROOT, " (%,.0f ml of it estimated by difference for "
                        + "foods without a water value)", estimated) : "");
    }

    /** A day's water in a line of a range: "water 2,500 ml drunk + 800 ml in food". */
    private static String waterLine(Double drunk, double food, double estimated) {
        double inFood = Math.max(0, food) + Math.max(0, estimated);
        return String.format(Locale.ROOT, "water %,.0f ml drunk + %,.0f ml in food%s", drunk == null ? 0 : drunk, inFood,
                estimated >= 1 ? String.format(Locale.ROOT, " (%,.0f ml estimated)", estimated) : "");
    }

    /** The nutrients eaten on each day of the range, and the entries' foods with what each gave. */
    private record Eaten(Map<LocalDate, Map<Nutrient, Double>> byDay, Map<Long, Map<Nutrient, Double>> byFood,
                         Map<Long, Food> foods) {
    }

    private Eaten eaten(LocalDate from, LocalDate to) throws Exception {
        Map<LocalDate, Map<Nutrient, Double>> byDay = new TreeMap<>();
        Map<Long, Map<Nutrient, Double>> byFood = new LinkedHashMap<>();
        Map<Long, Food> foods = new LinkedHashMap<>();
        Map<Long, Map<Nutrient, Double>> per100 = new LinkedHashMap<>();
        for (DiaryEntry entry : diaryEntryService.findDays(from, to)) {
            Food food = entry.getFood();
            // a supplement's entry counts the values it kept when it was logged
            Map<Nutrient, Double> values = entry.getKeptValues() != null ? entry.getKeptValues() : per100.get(food.getId());
            if (values == null) {
                values = foodService.getNutrients(food);
                per100.put(food.getId(), values);
            }
            // a total the food lacks counts from its parts
            values = NutrientParts.withTotals(values);
            Map<Nutrient, Double> day = byDay.computeIfAbsent(entry.getDay(), k -> new EnumMap<>(Nutrient.class));
            Map<Nutrient, Double> ofFood = byFood.computeIfAbsent(food.getId(), k -> new EnumMap<>(Nutrient.class));
            foods.put(food.getId(), food);
            for (Map.Entry<Nutrient, Double> value : values.entrySet()) {
                double amount = value.getValue() * entry.getFactor();
                day.merge(value.getKey(), amount, Double::sum);
                ofFood.merge(value.getKey(), amount, Double::sum);
            }
        }
        return new Eaten(byDay, byFood, foods);
    }

    /** Each day of the range in a line, then the averages of the days logged. */
    private String rangeText(LocalDate from, LocalDate to) throws Exception {
        checkRange(from, to);
        Eaten eaten = eaten(from, to);
        Map<LocalDate, Double> burned = new TreeMap<>();
        for (Exercise exercise : exerciseService.findDays(from, to)) {
            burned.merge(exercise.getDay(), exercise.getEnergy(), Double::sum);
        }
        Map<LocalDate, Double> weights = new TreeMap<>();
        for (Biometric weight : biometricService.findRange(Biometric.WEIGHT, start(from), start(to.plusDays(1)))) {
            weights.put(weight.getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalDate(),
                    weight.getValue());
        }
        Set<LocalDate> finished = new HashSet<>(diaryDayService.findCompletedDays(from, to));
        Set<LocalDate> cheats = new HashSet<>();
        for (DiaryDay row : diaryDayService.findRows(from, to)) {
            if (row.isCheat()) {
                cheats.add(row.getDay());
            }
        }
        Map<LocalDate, List<SkippedMeal>> skipped = diaryDayService.findSkippedMeals(from, to);
        List<MealGroup> groups = setting().getMealGroups();
        Map<LocalDate, Double> water = diaryDayService.findWater(from, to);
        Map<LocalDate, Double> estimatedWater = waterEstimateService.missingWaterByDay(diaryEntryService.findDays(from, to));
        EnergyProfileService.Profile profile = energyProfileService.profile();
        StringBuilder text = new StringBuilder("# ").append(from).append(" to ").append(to).append('\n');
        text.append("Daily calorie limit now: ").append(kcal(profile.limit())).append('\n');
        Map<Nutrient, Double> sum = new EnumMap<>(Nutrient.class);
        double burnedSum = 0;
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            text.append("- ").append(day.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)).append(' ')
                    .append(day).append(": ");
            Map<Nutrient, Double> values = eaten.byDay().get(day);
            if (values == null) {
                text.append("nothing logged");
            } else {
                text.append(macros(values));
                values.forEach((nutrient, amount) -> sum.merge(nutrient, amount, Double::sum));
                burnedSum += burned.getOrDefault(day, 0.0);
            }
            text.append(skippedText(groups, skipped.getOrDefault(day, List.of())));
            if (burned.containsKey(day)) {
                text.append("; burned ").append(kcal(burned.get(day)));
            }
            if (weights.containsKey(day)) {
                text.append("; weight ").append(unit(weights.get(day), "kg"));
            }
            double foodWater = values == null ? 0 : values.getOrDefault(Nutrient.WATER, 0.0);
            if (water.containsKey(day) || values != null) {
                text.append("; ").append(waterLine(water.get(day), foodWater, estimatedWater.getOrDefault(day, 0.0)));
            }
            if (cheats.contains(day)) {
                text.append("; cheat meal (eating over the budget meant; what it went over comes off the next ")
                        .append(DiaryDayService.Cheat.DAYS).append(" days)");
            } else {
                double deficit = diaryDayService.cheatDeficit(day);
                if (deficit > 0) {
                    text.append("; budget ").append(kcal(deficit)).append(" lower for the cheat meal before");
                }
            }
            DiaryDayService.DayLimit limit = diaryDayService.limitOn(day, burned.getOrDefault(day, 0.0), profile);
            if (limit.holiday()) {
                text.append("; holiday (maintaining, not losing, is meant").append(limit.holidayRaises()
                        ? "; budget " + kcal(limit.raise()) + " higher, up to the TDEE)" : ")");
            }
            DiaryDayService.Saving saving = diaryDayService.savingFor(day);
            if (saving.received() >= 0.5) {
                text.append("; budget ").append(kcal(saving.received())).append(" higher, saved on the day before");
            }
            if (saving.moved() >= 0.5) {
                text.append("; saved ").append(kcal(saving.moved())).append(" for the next day");
            }
            if (finished.contains(day)) {
                text.append("; finished");
            }
            text.append('\n');
        }
        int logged = eaten.byDay().size();
        if (logged == 0) {
            return text.append("\nNothing is logged in these days.").toString();
        }
        Map<Nutrient, Double> average = new EnumMap<>(Nutrient.class);
        sum.forEach((nutrient, amount) -> average.put(nutrient, amount / logged));
        text.append("\n## Average of the ").append(logged).append(" days logged\n- ").append(macros(average))
                .append(", fiber ").append(unit(average.getOrDefault(Nutrient.FIBER, 0.0), "g"))
                .append("; burned ").append(kcal(burnedSum / logged)).append("\n- Energy split: ")
                .append(split(average)).append("\n\n## Average nutrients per day logged (with the targets)\n")
                .append(nutrients(average, energyProfileService.profile().limit()));
        return text.toString();
    }

    /** The meals skipped and planned to be, for a day's line of a range: "; skipped: Breakfast; plans to skip: Dinner". */
    private static String skippedText(List<MealGroup> groups, List<SkippedMeal> meals) {
        StringBuilder text = new StringBuilder();
        for (boolean planned : new boolean[]{false, true}) {
            List<String> names = groups.stream()
                    .filter(group -> meals.contains(new SkippedMeal(group.key(), planned))).map(MealGroup::name).toList();
            if (!names.isEmpty()) {
                text.append(planned ? "; plans to skip: " : "; skipped: ").append(String.join(", ", names));
            }
        }
        return text.toString();
    }

    private static Date start(LocalDate day) {
        return Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    /** A measurement's values in the range, then its first, last, lowest and highest. */
    private String biometricText(String metric, LocalDate from, LocalDate to) throws Exception {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("the last day " + to + " is before the first " + from);
        }
        String code = metric == null || metric.isBlank() ? Biometric.WEIGHT
                : metric.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (Biometric.BODY_PHOTO.equals(code)) {
            return "Photos are not shown to you.";
        }
        List<Biometric> values = biometricService.findRange(code, start(from), start(to.plusDays(1)));
        if (values.isEmpty()) {
            return "No " + code.replace('_', ' ') + " measured from " + from + " to " + to + ".";
        }
        StringBuilder text = new StringBuilder("# ").append(code.replace('_', ' ')).append(", ").append(from)
                .append(" to ").append(to).append('\n');
        // a long history is thinned to about 120 values, the first and the last kept
        int step = Math.max(1, (int) Math.ceil(values.size() / 120.0));
        String unit = values.getFirst().getUnit() == null ? "" : " " + values.getFirst().getUnit();
        for (int i = 0; i < values.size(); i++) {
            if (i % step != 0 && i != values.size() - 1) {
                continue;
            }
            Biometric value = values.get(i);
            LocalDateTime at = value.getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
            text.append("- ").append(at.toLocalDate())
                    .append(at.toLocalTime().equals(LocalTime.MIDNIGHT) ? "" : " " + at.toLocalTime().format(HH_MM))
                    .append(": ").append(num(value.getValue())).append(unit).append('\n');
        }
        if (step > 1) {
            text.append("(every ").append(step).append(". of ").append(values.size()).append(" values)\n");
        }
        double low = values.stream().mapToDouble(Biometric::getValue).min().orElse(0);
        double high = values.stream().mapToDouble(Biometric::getValue).max().orElse(0);
        text.append("\nFirst ").append(num(values.getFirst().getValue())).append(unit).append(", last ")
                .append(num(values.getLast().getValue())).append(unit).append(" (change ")
                .append(num(values.getLast().getValue() - values.getFirst().getValue())).append(unit)
                .append("), lowest ").append(num(low)).append(unit).append(", highest ").append(num(high)).append(unit);
        return text.toString();
    }

    /** The nutrient of a code or a name the model gives. */
    private Nutrient nutrientOf(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("a nutrient is needed, e.g. sodium");
        }
        String key = text.strip().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        Nutrient nutrient = Nutrient.ofCode(key);
        if (nutrient != null) {
            return nutrient;
        }
        for (Nutrient candidate : Nutrient.values()) {
            if (candidate.name().equalsIgnoreCase(key) || name(candidate).equalsIgnoreCase(text.strip())) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("unknown nutrient \"" + text + "\"");
    }

    /** The foods that gave the most of the nutrient in the range. */
    private LocalDate blankDay(String text) {
        return text == null || text.isBlank() ? null : parseDay(text);
    }

    /** The entries a search of the diary finds, one line each. */
    private String searchDiaryText(String query, LocalDate from, LocalDate to, String meal, Nutrient nutrient, Double min,
                                   Double max, boolean forward, boolean byName, int limit) throws Exception {
        LocalDate today = setting().dayOf(LocalDateTime.now());
        List<MealGroup> groups = setting().getMealGroups();
        List<DiaryEntryService.Found> found = diaryEntryService.search(new DiaryEntryService.Search(query, from, to,
                meal == null || meal.isBlank() ? null : meal, nutrient, nutrient == null ? null : min,
                nutrient == null ? null : max, forward, byName, limit, today));
        StringBuilder text = new StringBuilder("# Entries found (today is ").append(today).append(", searched ")
                .append(forward ? "forward" : "back").append(")\n");
        if (found.isEmpty()) {
            return text.append("No entry matches.").toString();
        }
        for (DiaryEntryService.Found f : found) {
            DiaryEntry entry = f.entry();
            String group = MealGroup.resolve(groups, entry.getMealGroup());
            String groupName = group == null ? "Other" : groups.stream().filter(g -> g.key().equals(group))
                    .map(MealGroup::name).findFirst().orElse(group);
            text.append("- ").append(entry.getDay()).append(' ').append(entry.getDay().getDayOfWeek().toString(), 0, 3)
                    .append(entry.getTime() == null ? "" : " " + entry.getTime()).append(", ").append(groupName)
                    .append(entry.isPlanned() ? " (planned)" : "").append(": ").append(describe(entry.getFood()))
                    .append(", ").append(amountOf(entry)).append(", ").append(kcal(f.values().get(Nutrient.ENERGY)))
                    .append(", P ").append(grams(f.values().get(Nutrient.PROTEIN)))
                    .append(" C ").append(grams(f.values().get(Nutrient.CARBS)))
                    .append(" F ").append(grams(f.values().get(Nutrient.FAT)));
            if (nutrient != null && nutrient != Nutrient.ENERGY && nutrient != Nutrient.PROTEIN
                    && nutrient != Nutrient.CARBS && nutrient != Nutrient.FAT) {
                Double value = f.values().get(nutrient);
                text.append(", ").append(name(nutrient)).append(' ')
                        .append(value == null ? "unknown" : num(value) + " " + nutrient.getUnit().getSymbol());
            }
            text.append('\n');
        }
        if (found.size() >= limit) {
            text.append("(the first ").append(limit).append(" found; narrow the search or raise the limit for more)\n");
        }
        return text.toString().strip();
    }

    private static String grams(Double value) {
        return value == null ? "?" : num(value) + " g";
    }

    private String topFoodsText(String nutrientText, LocalDate from, LocalDate to, int limit) throws Exception {
        Nutrient nutrient = nutrientOf(nutrientText);
        checkRange(from, to);
        Eaten eaten = eaten(from, to);
        String symbol = nutrient.getUnit().getSymbol();
        double total = eaten.byFood().values().stream().mapToDouble(v -> v.getOrDefault(nutrient, 0.0)).sum();
        List<Map.Entry<Long, Map<Nutrient, Double>>> ranked = new ArrayList<>(eaten.byFood().entrySet());
        ranked.removeIf(e -> e.getValue().getOrDefault(nutrient, 0.0) <= 0);
        ranked.sort((a, b) -> Double.compare(b.getValue().get(nutrient), a.getValue().get(nutrient)));
        StringBuilder text = new StringBuilder("# ").append(name(nutrient)).append(", ").append(from).append(" to ")
                .append(to).append(": ").append(num(total)).append(' ').append(symbol).append(" in all, ")
                .append(num(total / Math.max(1, eaten.byDay().size()))).append(' ').append(symbol)
                .append(" per day logged\n");
        if (ranked.isEmpty()) {
            return text.append("No food logged in these days has a known value of it.").toString();
        }
        for (Map.Entry<Long, Map<Nutrient, Double>> entry : ranked.subList(0, Math.min(limit, ranked.size()))) {
            double amount = entry.getValue().get(nutrient);
            text.append("- ").append(describe(eaten.foods().get(entry.getKey()))).append(": ").append(num(amount))
                    .append(' ').append(symbol).append(" (").append(Math.round(amount * 100 / total)).append(" %)\n");
        }
        long unknown = eaten.byFood().values().stream().filter(v -> !v.containsKey(nutrient)).count();
        if (unknown > 0) {
            text.append("(").append(unknown).append(" of the foods eaten have no value of it)\n");
        }
        return text.toString().strip();
    }

    // --- the review's texts ---

    /** How many foods of a meal {@code usual_meals} lists. */
    private static final int USUAL_FOODS = 10;

    /** A food in a meal group: the days it was in it, how often, its energy and its amounts as the diary shows them. */
    private static final class Usual {
        final Set<LocalDate> days = new HashSet<>();
        int count;
        double energy;
        final Map<String, Integer> amounts = new HashMap<>();

        String usualAmount() {
            return amounts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
        }
    }

    /** Each meal group's days, average values and the foods most often in it. */
    private String usualMealsText(LocalDate from, LocalDate to) throws Exception {
        checkRange(from, to);
        List<MealGroup> groups = setting().getMealGroups();
        Map<String, Map<LocalDate, Map<Nutrient, Double>>> byDay = new LinkedHashMap<>();
        Map<String, Map<Long, Usual>> usual = new LinkedHashMap<>();
        for (MealGroup group : groups) {
            byDay.put(group.key(), new TreeMap<>());
            usual.put(group.key(), new LinkedHashMap<>());
        }
        byDay.put(null, new TreeMap<>());
        usual.put(null, new LinkedHashMap<>());
        Map<Long, Map<Nutrient, Double>> per100 = new HashMap<>();
        Map<Long, Food> foods = new HashMap<>();
        Set<LocalDate> logged = new HashSet<>();
        for (DiaryEntry entry : diaryEntryService.findDays(from, to)) {
            Food food = entry.getFood();
            // a supplement's entry counts the values it kept when it was logged
            Map<Nutrient, Double> values = entry.getKeptValues() != null ? entry.getKeptValues() : per100.get(food.getId());
            if (values == null) {
                values = foodService.getNutrients(food);
                per100.put(food.getId(), values);
            }
            foods.put(food.getId(), food);
            logged.add(entry.getDay());
            String key = MealGroup.resolve(groups, entry.getMealGroup());
            Map<Nutrient, Double> day = byDay.get(key).computeIfAbsent(entry.getDay(),
                    k -> new EnumMap<>(Nutrient.class));
            values.forEach((nutrient, amount) -> day.merge(nutrient, amount * entry.getFactor(), Double::sum));
            Usual use = usual.get(key).computeIfAbsent(food.getId(), k -> new Usual());
            use.days.add(entry.getDay());
            use.count++;
            use.energy += values.getOrDefault(Nutrient.ENERGY, 0.0) * entry.getFactor();
            use.amounts.merge(amountOf(entry), 1, Integer::sum);
        }
        StringBuilder text = new StringBuilder("# Usual meals, ").append(from).append(" to ").append(to).append(" (")
                .append(logged.size()).append(" days logged)\n");
        if (logged.isEmpty()) {
            return text.append("Nothing is logged in these days.").toString();
        }
        Map<String, Integer> skipped = new HashMap<>();
        diaryDayService.findSkippedMeals(from, to).values().forEach(meals -> meals.stream()
                .filter(meal -> !meal.planned()).forEach(meal -> skipped.merge(meal.group(), 1, Integer::sum)));
        for (Map.Entry<String, Map<LocalDate, Map<Nutrient, Double>>> group : byDay.entrySet()) {
            Map<LocalDate, Map<Nutrient, Double>> days = group.getValue();
            String name = group.getKey() == null ? "Other" : groups.stream()
                    .filter(g -> g.key().equals(group.getKey())).findFirst().map(MealGroup::name).orElse("Other");
            if (days.isEmpty()) {
                if (group.getKey() != null) {
                    text.append("\n## ").append(name).append(": never logged").append(skippedDays(skipped.get(group.getKey())))
                            .append('\n');
                }
                continue;
            }
            Map<Nutrient, Double> average = new EnumMap<>(Nutrient.class);
            days.values().forEach(values -> values.forEach((nutrient, amount) ->
                    average.merge(nutrient, amount / days.size(), Double::sum)));
            text.append("\n## ").append(name).append(": logged on ").append(days.size()).append(" of ")
                    .append(logged.size()).append(" days, on average ").append(macros(average))
                    .append(skippedDays(skipped.get(group.getKey()))).append('\n');
            List<Map.Entry<Long, Usual>> ranked = new ArrayList<>(usual.get(group.getKey()).entrySet());
            ranked.sort((a, b) -> a.getValue().days.size() != b.getValue().days.size()
                    ? Integer.compare(b.getValue().days.size(), a.getValue().days.size())
                    : Double.compare(b.getValue().energy, a.getValue().energy));
            for (Map.Entry<Long, Usual> food : ranked.subList(0, Math.min(USUAL_FOODS, ranked.size()))) {
                Usual use = food.getValue();
                text.append("- ").append(describe(foods.get(food.getKey()))).append(": on ").append(use.days.size())
                        .append(use.days.size() == 1 ? " day" : " days").append(", usually ").append(use.usualAmount())
                        .append(", ").append(kcal(use.energy / use.count)).append(" a time\n");
            }
            if (ranked.size() > USUAL_FOODS) {
                text.append("(and ").append(ranked.size() - USUAL_FOODS).append(" other foods)\n");
            }
        }
        return text.toString().strip();
    }

    private static String skippedDays(Integer days) {
        return days == null ? "" : "; skipped on purpose on " + days + (days == 1 ? " day" : " days");
    }

    /** The most periods {@code periods} shows. */
    private static final int MAX_WEEKS = 26;
    private static final int MAX_MONTHS = 12;

    /** The averages of consecutive weeks or months, the latest the one that holds {@code until}. */
    private String periodsText(String kindText, LocalDate until, Integer count) throws Exception {
        ReviewPeriod kind = ReviewPeriod.ofCode(kindText);
        if (kind == null || kind == ReviewPeriod.DAYS) {
            throw new IllegalArgumentException("the kind is week or month");
        }
        int max = kind == ReviewPeriod.WEEK ? MAX_WEEKS : MAX_MONTHS;
        int n = count == null || count <= 0 ? 8 : Math.min(count, max);
        LocalDate last = kind.start(until);
        LocalDate first = kind == ReviewPeriod.WEEK ? last.minusWeeks(n - 1) : last.minusMonths(n - 1);
        LocalDate end = kind.end(last);
        Eaten eaten = eaten(first, end);
        Map<LocalDate, Double> burned = new HashMap<>();
        for (Exercise exercise : exerciseService.findDays(first, end)) {
            burned.merge(exercise.getDay(), exercise.getEnergy(), Double::sum);
        }
        TreeMap<LocalDate, Double> weights = new TreeMap<>();
        for (Biometric weight : biometricService.findRange(Biometric.WEIGHT, start(first), start(end.plusDays(1)))) {
            weights.put(weight.getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalDate(),
                    weight.getValue());
        }
        Set<LocalDate> finished = new HashSet<>(diaryDayService.findCompletedDays(first, end));
        Map<LocalDate, Double> water = diaryDayService.findWater(first, end);
        StringBuilder text = new StringBuilder("# ").append(n).append(kind == ReviewPeriod.WEEK ? " weeks" : " months")
                .append(", ").append(first).append(" to ").append(end).append(" (averages per day logged)\n");
        for (LocalDate from = first; !from.isAfter(last);
             from = kind == ReviewPeriod.WEEK ? from.plusWeeks(1) : from.plusMonths(1)) {
            LocalDate to = kind.end(from);
            text.append("- ").append(kind == ReviewPeriod.WEEK ? "Week " : "Month ").append(from).append(" to ")
                    .append(to).append(": ");
            Map<Nutrient, Double> sum = new EnumMap<>(Nutrient.class);
            int logged = 0;
            int done = 0;
            double burnedSum = 0;
            double waterSum = 0;
            for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
                Map<Nutrient, Double> values = eaten.byDay().get(day);
                if (finished.contains(day)) {
                    done++;
                }
                if (values == null) {
                    continue;
                }
                logged++;
                values.forEach((nutrient, amount) -> sum.merge(nutrient, amount, Double::sum));
                burnedSum += burned.getOrDefault(day, 0.0);
                waterSum += water.getOrDefault(day, 0.0);
            }
            if (logged == 0) {
                text.append("nothing logged");
            } else {
                Map<Nutrient, Double> average = new EnumMap<>(Nutrient.class);
                int days = logged;
                sum.forEach((nutrient, amount) -> average.put(nutrient, amount / days));
                text.append(logged).append(logged == 1 ? " day" : " days").append(" logged, ").append(done)
                        .append(" finished; ").append(macros(average)).append(", fiber ")
                        .append(unit(average.getOrDefault(Nutrient.FIBER, 0.0), "g")).append("; burned ")
                        .append(kcal(burnedSum / logged)).append("; water drunk ")
                        .append(String.format(Locale.ROOT, "%,.0f ml", waterSum / logged));
            }
            java.util.NavigableMap<LocalDate, Double> measured = weights.subMap(from, true, to, true);
            if (!measured.isEmpty()) {
                double start = measured.firstEntry().getValue();
                double finish = measured.lastEntry().getValue();
                text.append("; weight ").append(num(start)).append(" → ").append(unit(finish, "kg"));
            }
            text.append('\n');
        }
        return text.toString().strip();
    }

    /** The latest earlier reviews for the review's system prompt. */
    private String pastReviewsText() throws Exception {
        List<Review> reviews = reviewService.latest(PAST_REVIEWS);
        if (reviews.isEmpty()) {
            return "None yet.";
        }
        StringBuilder text = new StringBuilder();
        for (Review review : reviews) {
            text.append("- ").append(reviewTitle(review)).append('\n');
        }
        return text.append("(show one with `review`, more with `reviews`)").toString();
    }

    /** "[review 1b2c...] week 2026-11-16 to 2026-11-22, written 2026-11-23". */
    private static String reviewTitle(Review review) {
        return "[review " + review.getUuid() + "] " + periodName(review.getPeriod()) + " " + review.getFromDay()
                + " to " + review.getToDay() + (review.getCreation() == null ? "" : ", written "
                + review.getCreation().toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
    }

    private String reviewsText(int limit) throws Exception {
        List<Review> reviews = reviewService.latest(limit);
        if (reviews.isEmpty()) {
            return "There are no reviews yet.";
        }
        StringBuilder text = new StringBuilder();
        for (Review review : reviews) {
            String body = review.getText() == null ? "" : review.getText().strip().replaceAll("\\s+", " ");
            text.append("- ").append(reviewTitle(review)).append(": ").append(StringUtils.abbreviate(body, 240))
                    .append('\n');
        }
        return text.toString().strip();
    }

    private String reviewText(String id) throws Exception {
        String key = id == null ? "" : id.strip().replace("[", "").replace("]", "").replace("review", "").strip();
        Review review = key.isEmpty() ? null : reviewService.findForUser(key);
        if (review == null) {
            return "There is no review " + id + ".";
        }
        return "# " + reviewTitle(review) + "\n"
                + (review.getQuestion() == null ? "" : "The user asked: " + review.getQuestion() + "\n")
                + "\n" + (review.getText() == null ? "" : review.getText().strip());
    }

    /** Each day's evaluation and note in the range. */
    private String evaluationsText(LocalDate from, LocalDate to) throws Exception {
        checkRange(from, to);
        StringBuilder text = new StringBuilder();
        for (DiaryDay row : diaryDayService.findRows(from, to)) {
            boolean note = row.getNote() != null && !row.getNote().isBlank();
            boolean evaluation = row.getAiNote() != null && !row.getAiNote().isBlank();
            boolean opinion = row.getOpinion() != null && !row.getOpinion().isBlank();
            if (!note && !evaluation && !opinion) {
                continue;
            }
            LocalDate day = row.getDay();
            text.append("# ").append(day.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH)).append(' ')
                    .append(day).append('\n');
            if (note) {
                text.append("The user's note: ").append(row.getNote().strip()).append('\n');
            }
            if (opinion) {
                text.append("The user's message to the evaluator: ").append(row.getOpinion().strip()).append('\n');
            }
            if (evaluation) {
                text.append("Evaluation").append(row.getAiNoteAt() == null ? "" : " (written " + row.getAiNoteAt() + ")")
                        .append(":\n").append(row.getAiNote().strip()).append('\n');
            }
            text.append('\n');
        }
        return text.isEmpty() ? "No day from " + from + " to " + to + " has an evaluation or a note."
                : text.toString().strip();
    }

    // --- the texts ---

    /**
     * "Kapustniky [food 260411] (brand, category)", then the user's own description of the food when they wrote one:
     * "; the user describes it: dried onion flakes".
     */
    private String describe(Food food) {
        String description = null;
        try {
            description = foodDescriptionService.describe(food);
        } catch (Exception e) {
            log.warn("The description of a food was not read", e);
        }
        String text = label(food);
        return description == null ? text
                : text + "; the user describes it: " + description.strip().replace('\n', ' ');
    }

    /** "Kapustniky [food 260411] (brand, category)". */
    private String label(Food food) {
        StringBuilder text = new StringBuilder(food.getName()).append(" [food ")
                .append(DiaryAssistantService.foodId(food)).append(']');
        List<String> more = new ArrayList<>();
        if (food.isRecipe()) {
            more.add("recipe");
        }
        if (food.getBrand() != null && !food.getBrand().isBlank()) {
            more.add(food.getBrand());
        }
        if (food.getCategory() != null && !food.getCategory().isBlank()) {
            more.add(food.getCategory());
        }
        if (!more.isEmpty()) {
            text.append(" (").append(String.join(", ", more)).append(')');
        }
        return text.toString();
    }

    /**
     * What the carbohydrates are, for comparing with a label: nomd's are the total, a European label prints them without
     * the fiber.
     */
    private static String carbsNote(Food food, Map<Nutrient, Double> values) {
        if (food.isCarbsWithoutFiber()) {
            return " (without the fiber, which is unknown)";
        }
        Double fiber = values.get(Nutrient.FIBER);
        if (fiber == null) {
            return " (the total with the fiber, but the fiber is unknown: if this equals a European label's "
                    + "carbohydrates, which are without the fiber, the fiber is missing here)";
        }
        return " (the total with the fiber; without it " + num(Math.max(0, values.get(Nutrient.CARBS) - fiber))
                + " g, as a European label prints them)";
    }

    private String details(Food food) throws Exception {
        StringBuilder text = new StringBuilder("# ").append(describe(food)).append('\n');
        text.append("Kind: ").append(food.isRecipe() ? "recipe" : food.getKind() == null ? "food"
                : food.getKind().name().toLowerCase(Locale.ROOT));
        text.append(food.isShared() ? ", from a food database" : ", the user's own").append('\n');
        if (food.getSource() != null && food.getSourceId() != null) {
            text.append("Source: ").append(food.getSource()).append(' ').append(food.getSourceId()).append('\n');
        }
        if (!food.getPortions().isEmpty()) {
            List<String> portions = new ArrayList<>();
            for (Portion portion : food.getPortions()) {
                portions.add(portion.name() + (food.isPerUnit() && portion.isOfUnits() ? " = " + num(portion.units())
                        + " units" : "") + (portion.grams() == null ? "" : " = " + num(portion.grams()) + " g"));
            }
            text.append("Portions: ").append(String.join("; ", portions)).append('\n');
        }
        if (food.isPerUnit() && food.getUnitGrams() != null) {
            text.append("One ").append(unitOf(food)).append(" weighs ").append(num(food.getUnitGrams())).append(" g\n");
        }
        if (food.getNotes() != null && !food.getNotes().isBlank()) {
            text.append("Note: ").append(food.getNotes().strip()).append('\n');
        }
        int photos = food.getPhotos().size();
        if (photos > 0) {
            text.append("Photos: ").append(photos).append(" (get_photo shows them)\n");
        } else {
            Collection<String> of = offPhotos(food).values();
            if (!of.isEmpty()) {
                text.append("Photos: none of its own; Open Food Facts has ").append(of.size()).append(" of it: ")
                        .append(String.join(", ", of)).append(" (get_photo shows them)\n");
            }
        }
        String basis = food.isPerUnit() ? unitOf(food) : "100 g";
        Map<Nutrient, Double> values = foodService.getNutrients(food);
        text.append("\nPer ").append(basis).append(":\n");
        if (values.isEmpty()) {
            text.append("(no values known)\n");
        }
        for (Nutrient nutrient : Nutrient.values()) {
            Double amount = values.get(nutrient);
            if (amount != null) {
                text.append("- ").append(name(nutrient)).append(": ").append(num(amount)).append(' ')
                        .append(nutrient.getUnit().getSymbol()).append(nutrient == Nutrient.CARBS
                                ? carbsNote(food, values) : "").append('\n');
            }
        }
        if (food.isRecipe() && food.getId() != null) {
            text.append("\nRecipe: raw weight ").append(unit(food.getRawWeight(), "g")).append(", final weight ")
                    .append(unit(food.getFinalWeight(), "g")).append(" (the values above are per 100 g of the final "
                            + "weight; a difference from the raw weight is water)\nIngredients of the whole recipe:\n");
            for (RecipeIngredient ingredient : foodService.getIngredients(food)) {
                Food part = ingredient.getFood();
                Portion portion = part.getPortion(ingredient.getPortion());
                String amount = portion != null && ingredient.getAmount() != null
                        ? num(ingredient.getAmount()) + " × " + portion.name()
                        + (ingredient.getGrams() == null ? "" : " (" + num(ingredient.getGrams()) + " g)")
                        : part.isPerUnit() && ingredient.getAmount() != null ? num(ingredient.getAmount()) + " "
                        + unitOf(part) : ingredient.getGrams() == null ? "amount unknown" : num(ingredient.getGrams()) + " g";
                text.append("- ").append(describe(part)).append(": ").append(amount).append('\n');
            }
        }
        return text.toString();
    }

    /** The day's food by group, with each entry's values; adds the entries' values to the totals. */
    /** A macronutrient's grams, with the part of them planned when food is. */
    private static String withPlan(Map<Nutrient, Double> totals, Map<Nutrient, Double> planned, Nutrient nutrient) {
        String all = unit(totals.getOrDefault(nutrient, 0.0), "g");
        return planned.isEmpty() ? all : all + " with the plan (" + unit(planned.getOrDefault(nutrient, 0.0), "g")
                + " of it planned)";
    }

    /**
     * The day's food by group for the prompts; adds the day's values to {@code totals} (planned food too) and the
     * planned entries' values to {@code plannedTotals}.
     */
    private String overview(LocalDate day, List<MealGroup> groups, Map<Nutrient, Double> totals,
                            Map<Nutrient, Double> plannedTotals) throws Exception {
        Map<String, List<DiaryEntry>> byGroup = new LinkedHashMap<>();
        for (MealGroup group : groups) {
            byGroup.put(group.key(), new ArrayList<>());
        }
        byGroup.put(null, new ArrayList<>());
        Map<String, Boolean> skipped = new HashMap<>();
        diaryDayService.findSkippedMeals(day).forEach(meal -> skipped.put(meal.group(), meal.planned()));
        for (DiaryEntry entry : diaryEntryService.findDay(day)) {
            byGroup.get(MealGroup.resolve(groups, entry.getMealGroup())).add(entry);
        }
        Map<Long, Map<Nutrient, Double>> values = new LinkedHashMap<>();
        StringBuilder text = new StringBuilder();
        Map<Nutrient, Double> planned = new EnumMap<>(Nutrient.class);
        int plannedCount = 0;
        for (Map.Entry<String, List<DiaryEntry>> group : byGroup.entrySet()) {
            String name = group.getKey() == null ? "Other" : groups.stream()
                    .filter(g -> g.key().equals(group.getKey())).findFirst().map(MealGroup::name).orElse("Other");
            Map<Nutrient, Double> sum = new EnumMap<>(Nutrient.class);
            StringBuilder lines = new StringBuilder();
            List<DiaryEntry> sorted = DiaryOrder.sort(group.getValue());
            Map<DiaryEntry, Map<Nutrient, Double>> eatenOf = new HashMap<>();
            Map<String, Map<Nutrient, Double>> bundles = new HashMap<>();
            for (DiaryEntry entry : sorted) {
                Food food = entry.getFood();
                Map<Nutrient, Double> per = entry.getKeptValues() != null ? entry.getKeptValues() : values.get(food.getId());
                if (per == null) {
                    per = foodService.getNutrients(food);
                    values.put(food.getId(), per);
                }
                Map<Nutrient, Double> eaten = new EnumMap<>(Nutrient.class);
                per.forEach((nutrient, amount) -> eaten.put(nutrient, amount * entry.getFactor()));
                eatenOf.put(entry, eaten);
                eaten.forEach((nutrient, amount) -> sum.merge(nutrient, amount, Double::sum));
                if (entry.getBundle() != null) {
                    Map<Nutrient, Double> bundle = bundles.computeIfAbsent(entry.getBundle(),
                            key -> new EnumMap<>(Nutrient.class));
                    eaten.forEach((nutrient, amount) -> bundle.merge(nutrient, amount, Double::sum));
                }
                if (entry.isPlanned()) {
                    plannedCount++;
                    eaten.forEach((nutrient, amount) -> planned.merge(nutrient, amount, Double::sum));
                }
            }
            Set<String> named = new HashSet<>();
            for (DiaryEntry entry : sorted) {
                // the user's group of foods eaten as one dish ("salad"): its line, then its foods under it
                if (entry.getBundle() != null && named.add(entry.getBundle())) {
                    lines.append("- Group ").append(entry.getBundleName() == null ? "(no name)"
                            : "\"" + entry.getBundleName() + "\"").append(" (eaten together as one dish; ")
                            .append(macros(bundles.get(entry.getBundle()))).append("):\n");
                }
                lines.append(entry.getBundle() != null ? "  - " : "- ").append(entry.isPlanned() ? "[planned] " : "")
                        .append(entry.getTime() == null ? "" : entry.getTime() + " ").append(describe(entry.getFood()))
                        .append(", ").append(amountOf(entry)).append(": ").append(macros(eatenOf.get(entry)))
                        .append('\n');
            }
            sum.forEach((nutrient, amount) -> totals.merge(nutrient, amount, Double::sum));
            if (group.getValue().isEmpty()) {
                if (group.getKey() != null) {
                    Boolean plan = skipped.get(group.getKey());
                    text.append("**").append(name).append("**: ").append(plan == null ? "nothing logged"
                            : plan ? "[plan to skip] the user means to skip this meal"
                            : "[skipped] the user skipped this meal, nothing was eaten").append('\n');
                }
            } else {
                text.append("**").append(name).append("** (").append(macros(sum)).append(")\n").append(lines);
            }
        }
        if (plannedCount > 0) {
            text.append("\nPlanned, not eaten yet: ").append(plannedCount).append(plannedCount == 1 ? " entry" : " entries")
                    .append(" (").append(macros(planned)).append("). Every total of the day already includes them: ")
                    .append("never add them to a total again.\n");
            plannedTotals.putAll(planned);
        }
        return text.isEmpty() ? "Nothing is logged on this day." : text.toString().strip();
    }

    private String amountOf(DiaryEntry entry) {
        Food food = entry.getFood();
        Portion portion = food.getPortion(entry.getPortion());
        if (portion != null && entry.getAmount() != null) {
            return num(entry.getAmount()) + " × " + portion.name()
                    + (entry.getGrams() == null ? "" : " (" + num(entry.getGrams()) + " g)");
        }
        if (food.isPerUnit()) {
            return num(entry.getAmount() == null ? entry.getFactor() : entry.getAmount()) + " " + unitOf(food);
        }
        return entry.getGrams() == null ? "amount unknown" : num(entry.getGrams()) + " g";
    }

    private String biometrics(LocalDate day) throws Exception {
        StringBuilder text = new StringBuilder();
        for (Biometric biometric : biometricService.findDay(day)) {
            LocalTime time = biometric.getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalTime();
            text.append("- ").append(LocalTime.MIDNIGHT.equals(time) ? "" : time.format(HH_MM) + " ")
                    .append(biometric.getMetric().replace('_', ' ')).append(": ");
            if (Biometric.BODY_PHOTO.equals(biometric.getMetric())) {
                text.append("a photo (not shown to you)");
            } else {
                text.append(num(biometric.getValue())).append(biometric.getUnit() == null ? "" : " " + biometric.getUnit());
            }
            text.append('\n');
        }
        return text.isEmpty() ? "None measured." : text.toString().strip();
    }

    private String exercises(List<Exercise> exercises) {
        StringBuilder text = new StringBuilder();
        for (Exercise exercise : exercises) {
            text.append("- ").append(exercise.getTime() == null ? "" : exercise.getTime() + " ")
                    .append(exercise.getName()).append(exercise.getMinutes() == null ? ""
                            : ", " + num(exercise.getMinutes()) + " min").append(": ").append(kcal(exercise.getEnergy()))
                    .append(exercise.getMet() == null ? "" : " (MET " + num(exercise.getMet()) + ")").append('\n');
        }
        return text.isEmpty() ? "None logged." : text.toString().strip();
    }

    /**
     * The nutrients with their targets; energy's maximum is the budget given (the daily calorie limit in force, computed
     * when it is automatic), never the energy target stored with the others, which an automatic limit leaves behind.
     */
    private String nutrients(Map<Nutrient, Double> totals, Double energyBudget) throws Exception {
        Map<Nutrient, NutrientTarget> targets = new EnumMap<>(Nutrient.class);
        for (NutrientTarget target : nutrientTargetService.findAllForUser()) {
            if (target.getNutrient() != null && !target.isDeleted()) {
                targets.put(target.getNutrient(), target);
            }
        }
        // protein, carbohydrates, fat and fiber have the targets of the diary's bars beside those the user entered
        Map<Nutrient, MacroTargets.Target> macros = MacroTargets.of(setting(), energyBudget);
        StringBuilder text = new StringBuilder();
        for (Nutrient nutrient : Nutrient.values()) {
            Double amount = totals.get(nutrient);
            NutrientTarget target = targets.get(nutrient);
            List<String> limits = macroLimits(macros.get(nutrient));
            if (amount == null && target == null && limits.isEmpty()) {
                continue;
            }
            if (nutrient == Nutrient.ENERGY) {
                target = budgetTarget(target, energyBudget);
            }
            String symbol = nutrient.getUnit().getSymbol();
            text.append("- ").append(name(nutrient)).append(": ")
                    .append(amount == null ? "unknown" : num(amount) + " " + symbol);
            if (target != null) {
                if (target.getMinimum() != null) {
                    limits.add("min " + num(target.getMinimum()) + " " + symbol);
                }
                if (target.getMaximum() != null) {
                    limits.add("max " + num(target.getMaximum()) + " " + symbol);
                }
                if (target.getUpperLimit() != null) {
                    limits.add("upper limit " + num(target.getUpperLimit()) + " " + symbol);
                }
            }
            if (!limits.isEmpty()) {
                text.append(" (target: ").append(String.join(", ", limits)).append(')');
            }
            text.append('\n');
        }
        return text.isEmpty() ? "Nothing is known yet." : text.toString().strip();
    }

    /**
     * A macronutrient's target as the diary's bar shows it: the grams from the budget with the range that is fine, or the
     * limits the user set by hand; empty for another nutrient and when there is none.
     */
    private static List<String> macroLimits(MacroTargets.Target macro) {
        List<String> limits = new ArrayList<>();
        if (macro == null) {
            return limits;
        }
        String symbol = " " + macro.nutrient().getUnit().getSymbol();
        if (macro.target() != null) {
            limits.add(num((double) Math.round(macro.target())) + symbol + " for the day's budget");
        }
        if (macro.below() != null) {
            limits.add("low below " + num((double) Math.round(macro.below())) + symbol);
        }
        if (macro.above() != null) {
            limits.add("high above " + num((double) Math.round(macro.above())) + symbol);
        }
        return limits;
    }

    /** The user's own nutrients (they track them for themselves) of the day, with their targets; empty without any. */
    private String ownNutrients(LocalDate day) throws Exception {
        List<OwnNutrient> own = ownNutrientService.findOwn();
        if (own.isEmpty()) {
            return "";
        }
        Map<String, Double> totals = ownNutrientService.totals(day, day);
        StringBuilder text = new StringBuilder("\n\nThe user's own nutrients (tracked by them; not in the catalog):");
        for (OwnNutrient nutrient : own) {
            Double amount = totals.get(nutrient.getCode());
            String symbol = nutrient.getUnit().getSymbol();
            text.append("\n- ").append(nutrient.getName()).append(": ")
                    .append(amount == null ? "none" : num(amount) + " " + symbol);
            List<String> limits = new ArrayList<>();
            if (nutrient.getMinimum() != null) {
                limits.add("min " + num(nutrient.getMinimum()) + " " + symbol);
            }
            if (nutrient.getMaximum() != null) {
                limits.add("max " + num(nutrient.getMaximum()) + " " + symbol);
            }
            if (nutrient.getUpperLimit() != null) {
                limits.add("upper limit " + num(nutrient.getUpperLimit()) + " " + symbol);
            }
            if (!limits.isEmpty()) {
                text.append(" (target: ").append(String.join(", ", limits)).append(')');
            }
        }
        return text.toString();
    }

    /** Energy's target with the budget as its maximum; {@code null} when there is neither. */
    private static NutrientTarget budgetTarget(NutrientTarget stored, Double budget) {
        if (stored == null && budget == null) {
            return null;
        }
        NutrientTarget energy = new NutrientTarget();
        energy.setNutrient(Nutrient.ENERGY);
        energy.setMinimum(stored == null ? null : stored.getMinimum());
        energy.setMaximum(budget);
        energy.setUpperLimit(stored == null ? null : stored.getUpperLimit());
        return energy;
    }

    private String selection(List<Selected> selection) {
        if (selection == null || selection.isEmpty()) {
            return "Nothing is selected: the user looks at the whole day.";
        }
        StringBuilder text = new StringBuilder();
        for (Selected item : selection) {
            text.append("- ").append(item.kind()).append(": ").append(item.name());
            if (item.foodId() != null) {
                text.append(" [food ").append(item.foodId()).append(']');
            }
            if (item.amount() != null && !item.amount().isBlank()) {
                text.append(", ").append(item.amount());
            }
            if (item.within() != null && !item.within().isBlank()) {
                text.append(" (in ").append(item.within()).append(')');
            }
            if (item.values() != null && !item.values().isEmpty()) {
                text.append(": ").append(macros(item.values()));
            }
            text.append('\n');
        }
        return text.toString().strip();
    }

    /** "420 kcal; protein 20 g, carbohydrates 50 g, fat 12 g". */
    private String macros(Map<Nutrient, Double> values) {
        return kcal(values.getOrDefault(Nutrient.ENERGY, 0.0)) + "; protein "
                + unit(values.getOrDefault(Nutrient.PROTEIN, 0.0), "g") + ", carbohydrates "
                + unit(values.getOrDefault(Nutrient.CARBS, 0.0), "g") + ", fat "
                + unit(values.getOrDefault(Nutrient.FAT, 0.0), "g");
    }

    private static String split(Map<Nutrient, Double> totals) {
        double protein = totals.getOrDefault(Nutrient.PROTEIN, 0.0) * 4;
        double carbs = totals.getOrDefault(Nutrient.CARBS, 0.0) * 4;
        double fat = totals.getOrDefault(Nutrient.FAT, 0.0) * 9;
        double alcohol = totals.getOrDefault(Nutrient.ALCOHOL, 0.0) * 7;
        double total = protein + carbs + fat + alcohol;
        if (total <= 0) {
            return "nothing eaten";
        }
        return "protein " + Math.round(protein * 100 / total) + " %, carbohydrates " + Math.round(carbs * 100 / total)
                + " %, fat " + Math.round(fat * 100 / total) + " %, alcohol " + Math.round(alcohol * 100 / total) + " %";
    }

    private String name(Nutrient nutrient) {
        return loc.getValue(nutrient.getLabel());
    }

    private String unitOf(Food food) {
        return food.getUnitName() == null ? "unit" : food.getUnitName();
    }

    /**
     * The country for the model: "Slovakia (where the user lives)", "Japan on this day (the user lives in Slovakia)",
     * or unknown.
     */
    static String countryText(String home, String day) {
        if (day == null) {
            return UNKNOWN;
        }
        String name = Countries.name(day, Locale.ENGLISH);
        if (day.equals(home)) {
            return name + " (where the user lives)";
        }
        return name + " on this day (the user lives in " + (home == null ? UNKNOWN : Countries.name(home, Locale.ENGLISH))
                + ")";
    }

    /** The days of the range spent in another country than the user lives in, as a paragraph; "" for none. */
    private String abroadText(LocalDate from, LocalDate to) throws Exception {
        List<String> days = new ArrayList<>();
        for (DiaryDay row : diaryDayService.findRows(from, to)) {
            if (row.getCountry() != null) {
                days.add(row.getDay() + " " + Countries.name(row.getCountry(), Locale.ENGLISH));
            }
        }
        return days.isEmpty() ? "" : "\n\nDays spent in another country: " + String.join(", ", days) + ".";
    }

    /**
     * How the daily energy and the limit are set up, for the model: which daily energy the limit starts from, how the
     * limit is set, and what logged exercise does to the day's budget (counted in the TDEE already, eaten back, or
     * extra burn).
     */
    static String energySetup(EnergyProfileService.Profile profile) {
        UserSetting setting = profile.setting();
        StringBuilder text = new StringBuilder();
        ActivityLevel level = setting.getActivityLevel();
        if (setting.isComputeTdee()) {
            text.append("the daily energy is the TDEE (BMR \u00d7 ").append(level.getFactor()).append(", activity level ")
                    .append(level.name().toLowerCase(Locale.ROOT).replace('_', ' ')).append(")");
        } else {
            text.append("the daily energy is the BMR alone (no activity level)");
        }
        if (setting.isAutomaticCalories() && profile.automaticPossible()) {
            text.append("; the limit is automatic: ").append(kcal(profile.change()))
                    .append(profile.gaining() ? " a day above" : " a day below").append(" the daily energy");
        } else {
            text.append("; the limit is set by hand");
        }
        if (EnergyProfileService.exerciseInDailyEnergy(setting)) {
            text.append("; logged exercise is already counted in the TDEE's activity level, so it does not add to the "
                    + "day's budget (it is shown apart; do not tell the user to eat it back)");
        } else if (profile.exerciseAddsToBudget()) {
            text.append("; logged exercise adds to the day's budget: the user may eat it back");
        } else {
            text.append("; logged exercise is extra burn: it does not raise the day's budget, it only adds to the "
                    + "deficit (do not tell the user to eat it back)");
        }
        return text.toString();
    }

    private static String kcal(Double value) {
        return value == null ? UNKNOWN : Math.round(value) + " kcal";
    }

    private static String unit(Double value, String unit) {
        return value == null ? UNKNOWN : num(value) + " " + unit;
    }

    /** A number with a precision that fits it: 1234, 12.3, 0.45. */
    static String num(double value) {
        double abs = Math.abs(value);
        int scale = abs >= 100 ? 0 : abs >= 1 ? 1 : 2;
        return new BigDecimal(value).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
