package com.github.enerccio.nomd.domain.service.impl;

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
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.service.inference.LLMToolCall;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.assistant.DiaryPrompts;
import com.github.enerccio.nomd.domain.assistant.DiaryTemplateData;
import com.github.enerccio.nomd.domain.assistant.DiaryTools;
import com.github.enerccio.nomd.domain.assistant.PhotoTools;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.model.Amounts;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.DiaryOrder;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Exercise;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.NutrientTarget;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.EnergyProfileService;
import com.github.enerccio.nomd.domain.service.ExerciseService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NutrientTargetService;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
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

    @Autowired
    private User currentUser;

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private FoodService foodService;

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
    private AIService aiService;

    @Override
    public AI model() throws Exception {
        Long id = setting().getDefaultModel();
        if (id != null) {
            AI ai = aiService.find(id);
            if (ai != null && !ai.isDeleted()) {
                return ai;
            }
        }
        List<AI> all = aiService.findAllForUser().stream().filter(ai -> !ai.isDeleted()).toList();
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
    public String render(String source, DiaryTemplateData data) throws Exception {
        return templateService.processTemplate(source, "diary-prompt", data).strip();
    }

    @Override
    public DiaryTemplateData data(LocalDate day, List<Selected> selection) throws Exception {
        UserSetting setting = setting();
        LocalDate today = LocalDate.now();
        DiaryTemplateData data = new DiaryTemplateData();
        String fullName = currentUser.getFullName();
        data.setUsername(fullName == null || fullName.isBlank() ? currentUser.getLogin() : fullName);
        data.setLanguage(loc.getLocale().getDisplayLanguage(Locale.ENGLISH));
        data.setToday(today.toString());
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
        data.setBmr(kcal(profile.bmr()));
        data.setTdee(kcal(profile.tdee()));
        data.setDailyLimit(kcal(profile.limit()));

        List<Exercise> exercises = exerciseService.findDays(day, day);
        double burned = exercises.stream().mapToDouble(Exercise::getEnergy).sum();
        Map<Nutrient, Double> totals = new EnumMap<>(Nutrient.class);
        data.setDayOverview(overview(day, setting.getMealGroups(), totals));
        double eaten = totals.getOrDefault(Nutrient.ENERGY, 0.0);
        Double budget = profile.limit() == null ? null
                : profile.limit() + (profile.exerciseAddsToBudget() ? burned : 0);
        data.setEaten(kcal(eaten));
        data.setBurned(kcal(burned));
        data.setBudget(budget == null ? "no limit set" : kcal(budget));
        data.setLeft(budget == null ? UNKNOWN : kcal(budget - eaten));
        data.setProtein(unit(totals.getOrDefault(Nutrient.PROTEIN, 0.0), "g"));
        data.setCarbs(unit(totals.getOrDefault(Nutrient.CARBS, 0.0), "g"));
        data.setFat(unit(totals.getOrDefault(Nutrient.FAT, 0.0), "g"));
        data.setFiber(unit(totals.getOrDefault(Nutrient.FIBER, 0.0), "g"));
        data.setMacroSplit(split(totals));
        data.setBiometrics(biometrics(day));
        data.setExercise(exercises(exercises));
        data.setNutrients(nutrients(totals));
        data.setSelection(selection(selection));
        data.setMaxToolCalls(String.valueOf(MAX_TOOL_ROUNDS));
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
        payload.add(LLMChatMessage.of(LLMRole.USER, render(evaluationPromptSource(), data)));
        String answer = converse(ai, payload, diaryTools(selection), progress, cancelled);
        diaryDayService.setAiNote(day, answer);
        return answer;
    }

    @Override
    @NoTx
    public String chat(AI ai, LocalDate day, List<Selected> selection, List<LLMChatMessage> conversation,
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
        return converse(ai, payload, diaryTools(selection), progress, cancelled);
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
        List<LLMChatMessage> turns = conversation.stream()
                .filter(m -> m.getRole() == LLMRole.USER || m.getRole() == LLMRole.ASSISTANT).toList();
        if (turns.isEmpty() || turns.getLast().getRole() != LLMRole.USER) {
            throw new IllegalArgumentException("The conversation ends with the user's message");
        }
        String system = render(photoPromptSource(), data(day, List.of()));
        if (!proposal.isEmpty()) {
            system += "\n\n## Proposed so far\n" + proposalText(proposal);
        }
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, system));
        payload.addAll(turns);
        PhotoToolsImpl tools = new PhotoToolsImpl(proposal);
        String text = converse(ai, payload, inferenceServices.getFunctionRegistry().bind(PhotoTools.class, tools),
                progress, cancelled);
        return new PhotoAnswer(text, tools.proposal);
    }

    @Override
    @CommonTx
    public List<DiaryEntry> logProposal(LocalDate day, String mealGroup, List<Proposed> proposal) throws Exception {
        List<DiaryEntry> logged = new ArrayList<>();
        for (Proposed entry : proposal) {
            logged.add(diaryEntryService.add(day, entry.food(), entry.amount(), entry.portionKey(), mealGroup, null,
                    MatchMethod.LLM));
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
        Portion portion = null;
        if (request.portion() != null && !request.portion().isBlank()) {
            String wanted = request.portion().strip();
            for (Portion candidate : food.getPortions()) {
                if (wanted.equalsIgnoreCase(candidate.name()) || wanted.equalsIgnoreCase(candidate.key())) {
                    portion = candidate;
                }
            }
            if (portion == null) {
                List<String> names = food.getPortions().stream().map(Portion::name).toList();
                throw new IllegalArgumentException(food.getName() + " has no portion \"" + wanted + "\""
                        + (names.isEmpty() ? " (it has none: give grams)" : "; its portions: " + String.join(", ", names)));
            }
        }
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

    /** The tools of a turn of logging from photos: searching and looking into foods, and the proposal. */
    private final class PhotoToolsImpl implements PhotoTools {

        private final Tools lookups = new Tools(List.of());
        private List<Proposed> proposal;

        PhotoToolsImpl(List<Proposed> proposal) {
            this.proposal = List.copyOf(proposal);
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

    /** Asks the model, runs the tools it calls and asks again, until it answers or the rounds run out. */
    private String converse(AI ai, List<LLMChatMessage> payload, FunctionSet functions, Progress progress,
                            BooleanSupplier cancelled) throws Exception {
        InferenceService service = inferenceServices.forAIOrThrow(ai);
        for (int round = 0; ; round++) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            boolean last = round >= MAX_TOOL_ROUNDS;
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
                payload.add(LLMChatMessage.ofToolResult(call.getId(), result));
            }
        }
    }

    private record Round(String text, List<LLMToolCall> calls) {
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
        int colon = text.indexOf(':');
        return colon <= 0 ? null : foodService.findReference(text.substring(0, colon), text.substring(colon + 1));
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

    /** A day as the system prompt shows the current one. */
    private String dayText(LocalDate day) throws Exception {
        DiaryTemplateData data = data(day, List.of());
        return "# " + data.getDayOfWeek() + " " + data.getDay() + " (finished: " + data.getDayFinished() + ")\n"
                + "- Weight: " + data.getWeight() + "\n"
                + "- Eaten: " + data.getEaten() + " of a budget of " + data.getBudget() + "; burned by exercise: "
                + data.getBurned() + "; left: " + data.getLeft() + "\n"
                + "- Protein " + data.getProtein() + ", carbohydrates " + data.getCarbs() + ", fat " + data.getFat()
                + ", fiber " + data.getFiber() + "\n"
                + "- Energy split: " + data.getMacroSplit() + "\n\n"
                + "## Food\n" + data.getDayOverview() + "\n\n"
                + "## Biometrics\n" + data.getBiometrics() + "\n\n"
                + "## Exercise\n" + data.getExercise() + "\n\n"
                + "## Nutrients (with the targets)\n" + data.getNutrients();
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
            Map<Nutrient, Double> values = per100.get(food.getId());
            if (values == null) {
                values = foodService.getNutrients(food);
                per100.put(food.getId(), values);
            }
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
            if (burned.containsKey(day)) {
                text.append("; burned ").append(kcal(burned.get(day)));
            }
            if (weights.containsKey(day)) {
                text.append("; weight ").append(unit(weights.get(day), "kg"));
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
                .append(nutrients(average));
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

    // --- the texts ---

    /** "Kapustniky [food 260411] (brand, category)". */
    private String describe(Food food) {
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
                portions.add(portion.name() + (portion.grams() == null ? "" : " = " + num(portion.grams()) + " g"));
            }
            text.append("Portions: ").append(String.join("; ", portions)).append('\n');
        }
        if (food.getNotes() != null && !food.getNotes().isBlank()) {
            text.append("Note: ").append(food.getNotes().strip()).append('\n');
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
                        .append(nutrient.getUnit().getSymbol()).append('\n');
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
    private String overview(LocalDate day, List<MealGroup> groups, Map<Nutrient, Double> totals) throws Exception {
        Map<String, List<DiaryEntry>> byGroup = new LinkedHashMap<>();
        for (MealGroup group : groups) {
            byGroup.put(group.key(), new ArrayList<>());
        }
        byGroup.put(null, new ArrayList<>());
        for (DiaryEntry entry : diaryEntryService.findDay(day)) {
            byGroup.get(MealGroup.resolve(groups, entry.getMealGroup())).add(entry);
        }
        Map<Long, Map<Nutrient, Double>> values = new LinkedHashMap<>();
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, List<DiaryEntry>> group : byGroup.entrySet()) {
            String name = group.getKey() == null ? "Other" : groups.stream()
                    .filter(g -> g.key().equals(group.getKey())).findFirst().map(MealGroup::name).orElse("Other");
            Map<Nutrient, Double> sum = new EnumMap<>(Nutrient.class);
            StringBuilder lines = new StringBuilder();
            for (DiaryEntry entry : DiaryOrder.sort(group.getValue())) {
                Food food = entry.getFood();
                Map<Nutrient, Double> per = values.get(food.getId());
                if (per == null) {
                    per = foodService.getNutrients(food);
                    values.put(food.getId(), per);
                }
                Map<Nutrient, Double> eaten = new EnumMap<>(Nutrient.class);
                per.forEach((nutrient, amount) -> eaten.put(nutrient, amount * entry.getFactor()));
                eaten.forEach((nutrient, amount) -> sum.merge(nutrient, amount, Double::sum));
                lines.append("- ").append(entry.getTime() == null ? "" : entry.getTime() + " ").append(describe(food))
                        .append(", ").append(amountOf(entry)).append(": ").append(macros(eaten)).append('\n');
            }
            sum.forEach((nutrient, amount) -> totals.merge(nutrient, amount, Double::sum));
            if (group.getValue().isEmpty()) {
                if (group.getKey() != null) {
                    text.append("**").append(name).append("**: nothing logged\n");
                }
            } else {
                text.append("**").append(name).append("** (").append(macros(sum)).append(")\n").append(lines);
            }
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

    private String nutrients(Map<Nutrient, Double> totals) throws Exception {
        Map<Nutrient, NutrientTarget> targets = new EnumMap<>(Nutrient.class);
        for (NutrientTarget target : nutrientTargetService.findAllForUser()) {
            if (target.getNutrient() != null && !target.isDeleted()) {
                targets.put(target.getNutrient(), target);
            }
        }
        StringBuilder text = new StringBuilder();
        for (Nutrient nutrient : Nutrient.values()) {
            Double amount = totals.get(nutrient);
            NutrientTarget target = targets.get(nutrient);
            if (amount == null && target == null) {
                continue;
            }
            String symbol = nutrient.getUnit().getSymbol();
            text.append("- ").append(name(nutrient)).append(": ")
                    .append(amount == null ? "unknown" : num(amount) + " " + symbol);
            if (target != null) {
                List<String> limits = new ArrayList<>();
                if (target.getMinimum() != null) {
                    limits.add("min " + num(target.getMinimum()) + " " + symbol);
                }
                if (target.getMaximum() != null) {
                    limits.add("max " + num(target.getMaximum()) + " " + symbol);
                }
                if (target.getUpperLimit() != null) {
                    limits.add("upper limit " + num(target.getUpperLimit()) + " " + symbol);
                }
                if (!limits.isEmpty()) {
                    text.append(" (target: ").append(String.join(", ", limits)).append(')');
                }
            }
            text.append('\n');
        }
        return text.isEmpty() ? "Nothing is known yet." : text.toString().strip();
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
