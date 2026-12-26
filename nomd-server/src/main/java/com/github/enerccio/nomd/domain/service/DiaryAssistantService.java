package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.nomd.domain.assistant.DiaryTemplateData;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.collections.ProductPhoto;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.model.ProductDraft;
import com.github.enerccio.nomd.domain.collections.StockState;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.model.Portion;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * The diary's language model: the system prompt with the day as it stands (the user, their body and energy, the food,
 * biometrics and exercise of the day, the rows selected), the tools it may call to look into foods and recipes, and the
 * evaluation of a day the Evaluate button asks for. The prompts are the user's own (Settings → Diary) or the built-in
 * ones ({@link com.github.enerccio.nomd.domain.assistant.DiaryPrompts}).
 */
public interface DiaryAssistantService {

    /**
     * How many rounds of tool calls a request may make (each round may call several tools) before the model has to
     * answer; the platform's own loop stops at 10.
     */
    int MAX_TOOL_ROUNDS = 40;

    /**
     * A row selected in the diary, as the model is told about it.
     *
     * @param kind   what it is: entry, ingredient, group, measurement, exercise
     * @param name   the food's, the group's, the measurement's or the activity's name
     * @param foodId the food's id for the tools ({@link #foodId}), {@code null} when it is not a food
     * @param amount the amount as the diary shows it ("250 g", "2 × slice (60 g)", "30 min", "70.2 kg")
     * @param within what it is part of ("Dinner", "ingredient of Kapustniky"), may be null
     * @param values the amounts of the nutrients it stands for (absolute), empty when not a food
     */
    record Selected(String kind, String name, String foodId, String amount, String within,
                    Map<Nutrient, Double> values) {
    }

    /** Told what the model does while it works. */
    @FunctionalInterface
    interface Progress {

        /** The model called a tool (its name and arguments as JSON). */
        void toolCalled(String name, String arguments);
    }

    /**
     * The tools of the diary's model ({@link com.github.enerccio.nomd.domain.assistant.DiaryTools}) bound for a caller outside
     * the web, an agent on the MCP endpoint: no rows are selected.
     */
    com.github.enerccio.llm.commons.domain.service.function.FunctionSet diaryTools();

    /**
     * The model that does the task: the one the user chose for it, else their default model, else their only one;
     * {@code null} when there is none.
     */
    AI model(AssistantTask task) throws Exception;

    /** The values of the prompts for the day and the rows selected. */
    DiaryTemplateData data(LocalDate day, List<Selected> selection) throws Exception;

    /** The system prompt as the user set it, else the built-in one (not rendered). */
    String systemPromptSource() throws Exception;

    /** The prompt of the evaluation of a day as the user set it, else the built-in one (not rendered). */
    String evaluationPromptSource() throws Exception;

    /** Renders a prompt with the values. */
    String render(String source, DiaryTemplateData data) throws Exception;

    /**
     * Asks the model to evaluate the day: the system prompt and the evaluation prompt as the user's message, the tools
     * offered for up to {@link #MAX_TOOL_ROUNDS} rounds. Waits for the answer (call it off the page's thread), keeps it
     * as the day's AI note and returns it.
     *
     * @param cancelled asked between the rounds: when true the evaluation stops (nothing is kept)
     * @throws java.util.concurrent.CancellationException when it was cancelled
     */
    String evaluate(AI ai, LocalDate day, List<Selected> selection, Progress progress, BooleanSupplier cancelled)
            throws Exception;

    /** The system prompt of the review of a period as the user set it, else the built-in one (not rendered). */
    String reviewSystemPromptSource() throws Exception;

    /** The prompt that asks for the review of a period as the user set it, else the built-in one (not rendered). */
    String reviewPromptSource() throws Exception;

    /** The longest period a review looks at, in days. */
    int MAX_REVIEW_DAYS = 92;

    /**
     * The values of the review's prompts: the user as of the last day, the period day by day with its averages, the
     * question and the latest earlier reviews.
     *
     * @throws IllegalArgumentException when the period is empty or longer than {@link #MAX_REVIEW_DAYS}
     */
    DiaryTemplateData reviewData(ReviewPeriod period, LocalDate from, LocalDate to, String question) throws Exception;

    /**
     * Asks the model to review a period: the review's system prompt and its request as the user's message, the diary's
     * tools and the review's ({@link com.github.enerccio.nomd.domain.assistant.ReviewTools}) offered for up to
     * {@link #MAX_TOOL_ROUNDS} rounds. Waits for the answer (call it off the page's thread) and keeps it as a review.
     *
     * @param question what the user asks to look at besides, {@code null} for nothing
     * @param cancelled asked between the rounds: when true the review stops (nothing is kept)
     * @throws java.util.concurrent.CancellationException when it was cancelled
     */
    Review review(AI ai, ReviewPeriod period, LocalDate from, LocalDate to, String question, Progress progress,
                  BooleanSupplier cancelled) throws Exception;

    /**
     * An entry proposed by the model logging food from photos: the food, the amount as the diary takes it (grams, or a
     * number of the portion), its weight and the values it gives, and the model's note.
     */
    record Proposed(Food food, double amount, String portionKey, String amountText, Double grams,
                    Map<Nutrient, Double> values, String note) {

        public double value(Nutrient nutrient) {
            return values.getOrDefault(nutrient, 0.0);
        }
    }

    /**
     * The model's answer to a turn of reading photos, the proposal as it stands after it (empty in the Foods section),
     * and the foods it created in the turn from labels.
     */
    record PhotoAnswer(String text, List<Proposed> proposal, List<Food> created) {
    }

    /** The system prompt of logging from photos as the user set it, else the built-in one (not rendered). */
    String photoPromptSource() throws Exception;

    /**
     * A turn of logging food from photos: the photo prompt with the day, the conversation (the first message the user's
     * photos as image attachments with the description, the last one the user's), the proposal so far, and the tools
     * to search foods (by name or barcode), look into one, create one from a label and propose the entries, for up to
     * {@link #MAX_TOOL_ROUNDS} rounds. Waits for the answer (call it off the page's thread); nothing is logged, but
     * the foods created stay.
     *
     * @param proposal the entries proposed before, empty at first; the answer keeps them unless the model proposes again
     */
    PhotoAnswer logFromPhotos(AI ai, LocalDate day, List<LLMChatMessage> conversation, List<Proposed> proposal,
                              Progress progress, BooleanSupplier cancelled) throws Exception;

    /** The system prompt of reading foods from photos (the Foods section) as the user set it, else the built-in one. */
    String foodPhotoPromptSource() throws Exception;

    /**
     * A turn of reading foods from photos in the Foods section: as {@link #logFromPhotos} without a day or a proposal,
     * the model only finding foods and creating the missing ones from their labels.
     */
    PhotoAnswer foodsFromPhotos(AI ai, List<LLMChatMessage> conversation, Progress progress, BooleanSupplier cancelled)
            throws Exception;

    /** What reading a blood test report gave: the model's answer and the report it filled, {@code null} for none. */
    record LabReportAnswer(String text, LabReport report) {
    }

    /**
     * Reads a blood test report from documents or photos: the message has the photos and the pages of scanned PDFs as
     * image attachments, the text of other PDFs and the user's words; the model fills the report (day, time, lab and
     * results with their markers), which is not saved: the user checks it first. Waits for the answer (call it off the
     * page's thread).
     */
    LabReportAnswer labReportFromDocuments(AI ai, LLMChatMessage message, Progress progress, BooleanSupplier cancelled)
            throws Exception;

    /** The gauge of a stored recipe: the model's answer and the storage as it left it. */
    record StorageAnswer(String text, Batch storage) {
    }

    /**
     * Gauges how long a stored recipe keeps: a conversation (the last {@link #MAX_CHAT_HISTORY} messages, the last one
     * the user's) with the recipe's name, ingredients and storage in the system prompt; the model sets the days (and the
     * place) with {@code set_keeps_for}. The recipe is stored first when it is not. Waits for the answer.
     *
     * @throws java.util.concurrent.CancellationException when it was cancelled
     */
    StorageAnswer gaugeStorage(AI ai, Food recipe, List<LLMChatMessage> conversation, Progress progress,
                               BooleanSupplier cancelled) throws Exception;

    /**
     * Reads the photos of a bought product nobody knows ({@link ProductDraft}): finds the food it is or transcribes its
     * label, and reads its date. Nothing is created: the user confirms the draft ({@link #createProduct}). Waits for the
     * answer.
     *
     * @param barcode its code, {@code null} for none
     * @param photos  the photos by what they show, in the order of the numbers the model gives them
     */
    ProductDraft readProduct(AI ai, String barcode, java.util.LinkedHashMap<ProductPhoto, byte[]> photos, Progress progress,
                             BooleanSupplier cancelled) throws Exception;

    /**
     * The food of a draft the user confirmed: the known one, else the new one with the values of its label and the
     * photos, created now.
     *
     * @param name  the name the user gave it, {@code null}: as read
     * @param brand the brand, {@code null}: as read
     * @param size  grams (units) of the package, {@code null}: as read
     * @throws IllegalArgumentException when the draft has no food, or the food exists by now (its message says so)
     */
    Food createProduct(ProductDraft draft, String barcode, String name, String brand, Double size,
                       java.util.LinkedHashMap<ProductPhoto, byte[]> photos) throws Exception;

    /** A date read from a photo: for so many packages of the lot ({@code null}: all). */
    record DateRead(StockItem item, Integer packages, LocalDate until, StockDateKind kind, Integer openDays) {
    }

    /** What reading the dates gave: the model's answer and the dates, which are not set yet. */
    record DatesAnswer(String text, List<DateRead> dates) {
    }

    /**
     * Reads the dates of packages from photos and says which of the lots they are. Nothing is changed. Waits for the
     * answer.
     */
    DatesAnswer readDates(AI ai, List<StockService.Lot> lots, List<byte[]> photos, Progress progress,
                          BooleanSupplier cancelled) throws Exception;

    /** What is known when a receipt is read: the foods confirmed for the shop's texts, and what was scanned that day. */
    interface ReceiptMemory {

        /** The lines, those whose text the user confirmed before with its food. */
        List<ReceiptLine> remember(String shop, List<ReceiptLine> lines) throws Exception;

        /** What was bought and scanned that day and no receipt has yet. */
        List<ReceiptService.Scanned> scanned(LocalDate day, java.time.LocalTime time) throws Exception;
    }

    /** What reading a receipt gave: the model's answer, and the receipt, {@code null} when it could not be read. */
    record ReceiptAnswer(String text, ReceiptService.Head head, List<ReceiptLine> lines) {
    }

    /**
     * Reads a shop's receipt from photos or documents ({@link ReceiptMemory} first, then the user's foods and the
     * databases say what its lines are). Nothing is saved but the database foods it proposes. Waits for the answer.
     */
    ReceiptAnswer readReceipt(AI ai, LLMChatMessage message, ReceiptMemory memory, Progress progress,
                              BooleanSupplier cancelled) throws Exception;

    /** The estimate of how long food at home keeps: the model's answer and the lot as it left it. */
    record KeepingAnswer(String text, StockService.Lot lot) {
    }

    /**
     * Estimates how long a lot of the inventory keeps where it is: a conversation as {@link #gaugeStorage}; the model
     * sets the days with {@code set_good_for}, marked as an estimate. Waits for the answer.
     */
    KeepingAnswer estimateKeeping(AI ai, StockItem item, List<LLMChatMessage> conversation, Progress progress,
                                  BooleanSupplier cancelled) throws Exception;

    /** What reading cookware from photos gave: the model's answer and the pieces it saved. */
    /** A recipe's deep frying as it is edited: the oil and its weights before and after, the crumbs and the loss. */
    record FryingDraft(Food oil, Double before, Double after, Double crumbs, Double loss) {
    }

    /** The model's estimate of a deep frying: its answer, the crumbs and the loss in grams, and why. */
    record FryingEstimate(String text, Double crumbs, Double loss, String reason) {
    }

    /**
     * Estimates the crumbs a deep-fried recipe left in its oil and the oil lost otherwise, from the user's message
     * (photos of the oil and the food, words) and the recipe: one turn, nothing saved (the editor shows the numbers).
     *
     * @throws java.util.concurrent.CancellationException when it was cancelled
     */
    FryingEstimate estimateFrying(AI ai, RecipeDraft draft, FryingDraft frying, LLMChatMessage message, Progress progress,
                                  BooleanSupplier cancelled) throws Exception;

    /** The prompt of "What should I eat?" as the user set it, else the built-in one (not rendered). */
    String mealsPromptSource() throws Exception;

    /** The prompt of "What can I cook?" as the user set it, else the built-in one (not rendered). */
    String cookingPromptSource() throws Exception;

    /**
     * A food of a suggestion: what would be logged, and the lot or the stored recipe it comes from.
     *
     * @param lot      the one that ends soonest, {@code null} for a stored recipe
     * @param leftover the stored recipe, {@code null} for food of the inventory
     * @param until    the day that lot or recipe ends, {@code null} without one
     * @param past     whether that day is past on the day of the suggestion (its best before: what is past its use by is
     *                 never suggested)
     */
    record MealFood(Proposed entry, StockService.Lot lot, Batch leftover, LocalDate until, boolean past) {
    }

    /** A suggestion of what to eat; {@code mealGroup} is the key of a group of the diary, {@code null} for none. */
    record MealIdea(String title, String why, String mealGroup, List<MealFood> foods) {

        /** What all of it gives of the nutrient. */
        public double value(Nutrient nutrient) {
            return foods.stream().mapToDouble(food -> food.entry().value(nutrient)).sum();
        }

        /** The entries to log. */
        public List<Proposed> entries() {
            return foods.stream().map(MealFood::entry).toList();
        }
    }

    /**
     * The answer to "What should I eat?".
     *
     * @param state what is at home; without food the model is not asked, and there is no text
     * @param left  the calories left of the day's budget with its plan, {@code null} without a budget
     */
    record MealsAnswer(StockState state, String text, List<MealIdea> ideas, Double left) {
    }

    /** The most words of a wish, in characters. */
    int MAX_WISH = 500;

    /**
     * What to eat of the food at home on a day (a past one: today): the model gets the inventory, the day with what is left
     * of its budget, the nutrients that run low and what the user usually eats, and suggests meals of food that is there, whose
     * values nomd computes. Nothing is logged. Waits for the answer.
     *
     * @param wish    what the user would like, {@code null} for nothing
     * @param without the titles of suggestions the user has seen and does not want again
     */
    MealsAnswer suggestMeals(AI ai, LocalDate day, String wish, List<String> without, Progress progress,
                             BooleanSupplier cancelled) throws Exception;

    /**
     * What covers an ingredient a recipe lacks.
     *
     * @param item  the lot at home, {@code null} when the dish does without it
     * @param guess the model takes it for the same kind of food; else it is a replacement
     */
    record Cover(Food ingredient, StockService.Lot item, boolean guess, String note) {
    }

    /** A recipe the model picked, as it matches the stock. */
    record CookIdea(StockAdvisorService.RecipeMatch match, String why, List<Cover> covers) {
    }

    /** The answer to "What can I cook?"; without food at home, or a recipe that uses any, the model is not asked. */
    record CookAnswer(StockState state, String text, List<CookIdea> ideas) {
    }

    /**
     * Picks of the user's recipes that match the food at home ({@link StockAdvisorService#cookable}) those to cook, with
     * what covers their missing ingredients. Nothing is changed. Waits for the answer.
     */
    CookAnswer suggestCooking(AI ai, String wish, Progress progress, BooleanSupplier cancelled) throws Exception;

    /** The prompt of the cooking planner as the user set it, else the built-in one (not rendered). */
    String plannerPromptSource() throws Exception;

    /**
     * A turn of the cooking planner, as it is kept.
     *
     * @param messages the conversation, the last message the user's
     * @param dishes   the dishes proposed so far
     * @param pages    the addresses of the pages read so far: a recipe's source is one of them
     */
    record PlannerTurn(List<com.github.enerccio.nomd.domain.model.impl.RecipeChat.Message> messages,
                       List<com.github.enerccio.nomd.domain.planner.PlannedDish> dishes, List<String> pages) {
    }

    /**
     * The planner's answer.
     *
     * @param told      what the last message was told with (the day and the dishes), kept with it
     * @param asked     the questions in words, kept with the answer; {@code null} without any
     * @param questions what it asks, with answers to tap
     * @param dishes    the dishes as they are after it
     * @param pages     the pages read, those before among them
     */
    record PlannerAnswer(String text, String told, String asked,
                         List<com.github.enerccio.nomd.domain.planner.PlannerQuestion> questions,
                         List<com.github.enerccio.nomd.domain.planner.PlannedDish> dishes, List<String> pages) {
    }

    /**
     * A turn of planning what to cook: the model finds recipes (the user's own, then the web's), asks with answers to tap, and
     * proposes dishes ({@link com.github.enerccio.nomd.domain.assistant.PlannerTools}), computed by {@link DishService}. It
     * saves nothing. Waits for the answer.
     *
     * @throws java.util.concurrent.CancellationException when it was cancelled
     */
    PlannerAnswer plannerTurn(AI ai, PlannerTurn turn, Progress progress, BooleanSupplier cancelled) throws Exception;

    /** The tool that saves a recipe ({@link com.github.enerccio.nomd.domain.assistant.RecipeSaveTools}), for an agent. */
    com.github.enerccio.llm.commons.domain.service.function.FunctionSet recipeSaveTools();

    /** The tools that read the inventory ({@link com.github.enerccio.nomd.domain.assistant.InventoryTools}), for an agent. */
    com.github.enerccio.llm.commons.domain.service.function.FunctionSet inventoryTools();

    /**
     * The tools that change the inventory ({@link com.github.enerccio.nomd.domain.assistant.InventoryChangeTools}) at once,
     * for an agent whose user confirms its calls.
     */
    com.github.enerccio.llm.commons.domain.service.function.FunctionSet inventoryChangeTools();

    /** The model's answer to a search of the user's foods and the foods it shows, in its order. */
    record FindAnswer(String text, List<Food> foods) {
    }

    /**
     * A turn of finding the user's own foods from a description: the model searches them with its tools
     * ({@link com.github.enerccio.nomd.domain.assistant.FoodFinderTools}), asks when the description is unclear and
     * shows the foods that answer it.
     *
     * @param kinds the kinds searched (the custom foods: foods and supplements; the recipes)
     */
    FindAnswer findFoods(AI ai, java.util.Set<com.github.enerccio.nomd.domain.collections.FoodKind> kinds,
                         List<LLMChatMessage> conversation, Progress progress, BooleanSupplier cancelled)
            throws Exception;

    record CookwareAnswer(String text, List<Cookware> saved) {
    }

    /**
     * Reads pieces of cookware from photos: the message has the photos as image attachments and the user's
     * description; the model saves each piece with the weights a scale in a photo shows or the description gives
     * (never estimated), the photos that show it kept as its photos (the model says which, else all). Waits for the
     * answer (call it off the page's thread).
     *
     * @param photos the photos sent, by file name, in the order the message has them (empty for none)
     */
    CookwareAnswer cookwareFromPhotos(AI ai, LLMChatMessage message, java.util.LinkedHashMap<String, byte[]> photos,
                                      Progress progress, BooleanSupplier cancelled) throws Exception;

    /**
     * A recipe as it stands in the editor: its name, its ingredients (food, amount, portion), its final weight
     * ({@code null}: not weighed) and its portions.
     */
    record RecipeDraft(String name, List<RecipeIngredient> ingredients, Double cookedWeight, List<Portion> portions) {
    }

    /**
     * The recipe assistant's answer to a turn: its text, the recipe as the tools left it, the foods it created and the
     * changes of the inventory it proposes.
     */
    record RecipeAnswer(String text, RecipeDraft draft, List<Food> created, List<StockProposal> changes) {
    }

    /**
     * A turn of the recipe assistant: the conversation (the user's messages may have photos), the recipe as it stands
     * in the editor and the tools to find and create foods and change the recipe. Waits for the answer (call it off
     * the page's thread); nothing is saved but the foods created.
     *
     * @param recipe the recipe edited (it can't be its own ingredient), new or saved
     */
    RecipeAnswer recipeTurn(AI ai, Food recipe, RecipeDraft draft, List<LLMChatMessage> conversation, Progress progress,
                            BooleanSupplier cancelled) throws Exception;

    /**
     * A proposal of the vitamins and minerals of a food copied from measured foods: the references with their shares
     * and the values per 100 g they give.
     */
    record MicroProposal(List<NutrientEstimateService.ReferencePart> parts, Map<Nutrient, Double> values) {
    }

    /** The answer of a turn about a food's vitamins and minerals: its text and the proposal, {@code null} when none. */
    record MicroAnswer(String text, MicroProposal proposal) {
    }

    /** The key of the conversation about a food's vitamins and minerals, kept with the recipe assistant's. */
    static String microChatKey(Food food) {
        return "micro:" + food.getUuid();
    }

    /**
     * A turn of mapping a food to measured foods of the databases
     * ({@link com.github.enerccio.nomd.domain.assistant.DiaryPrompts#MICRO}): the model may look up foods, ask the user
     * and propose references; the values are copied by {@link NutrientEstimateService#referenceValues}. Nothing is
     * stored but the conversation ({@link #microChatKey}). Waits for the answer (call it off the page's thread).
     *
     * @param proposal the proposal shown now ({@code null}: none), which the model is told
     */
    MicroAnswer microTurn(AI ai, Food food, MicroProposal proposal, List<LLMChatMessage> conversation,
                          Progress progress, BooleanSupplier cancelled) throws Exception;

    /** How many foods one request of {@link #estimateNutrients} asks about. */
    int ESTIMATE_CHUNK = 8;

    /** A value the model proposes for a food: grams per 100 g and what it rests on. */
    record Guess(double grams, String reason) {
    }

    /**
     * Asks the model for the missing values of foods
     * ({@link com.github.enerccio.nomd.domain.assistant.DiaryPrompts#ESTIMATE}, at most {@link #ESTIMATE_CHUNK}
     * foods with their values and what each lacks): it may look up similar foods and proposes each missing value.
     * Nothing is stored; the answer is food id → nutrient → guess, only for the foods and nutrients given, each
     * {@linkplain NutrientEstimateService#check checked}. Waits for the answer (call it off the page's thread).
     *
     * @param notes food id → the user's description of the food (what it is when the name is not enough), which
     *              the model takes over the name; a food without one is left out
     */
    Map<Long, Map<Nutrient, Guess>> estimateNutrients(AI ai, List<NutrientEstimateService.Candidate> foods,
                                                      Map<Long, String> notes, Progress progress,
                                                      BooleanSupplier cancelled) throws Exception;

    /** Logs the accepted proposal on the day in the group ({@code null}: Other), matched by the language model. */
    List<DiaryEntry> logProposal(LocalDate day, String mealGroup, List<Proposed> proposal) throws Exception;

    /**
     * As {@link #logProposal(LocalDate, String, List)}, planned or eaten.
     *
     * @param time {@code HH:mm}, {@code null} for none
     */
    List<DiaryEntry> logProposal(LocalDate day, String mealGroup, List<Proposed> proposal, boolean planned, String time)
            throws Exception;

    /** The answer of the chat, and the changes of the inventory it proposes. */
    record ChatAnswer(String text, List<StockProposal> changes) {
    }

    /** How many of the last messages of a chat are sent with a question. */
    int MAX_CHAT_HISTORY = 20;

    /**
     * Answers the last question of a chat about the diary: the system prompt of the day and the rows selected, then the
     * last {@link #MAX_CHAT_HISTORY} messages of the conversation (user and assistant, the last one the question), the
     * tools offered as for {@link #evaluate}, and those that propose changes of the inventory. Waits for the answer (call
     * it off the page's thread); nothing is kept or changed: the user confirms the changes
     * ({@link StockAdvisorService#apply}).
     *
     * @throws java.util.concurrent.CancellationException when it was cancelled
     */
    ChatAnswer chat(AI ai, LocalDate day, List<Selected> selection, List<LLMChatMessage> conversation, Progress progress,
                BooleanSupplier cancelled) throws Exception;

    /** A tool call as the user is shown it: "food 260411", "week 2026-11-17". */
    static String describeCall(String name, String arguments) {
        String values = arguments == null ? "" : arguments.replaceAll("\"[a-z_]+\"\\s*:", "")
                .replaceAll("[{}\"]", "").replace(",", " ").replaceAll("\\s+", " ").strip();
        return values.isEmpty() ? name : name + " " + values;
    }

    /** The id of a food for the tools: its number when it is stored, else {@code source:sourceId}. */
    static String foodId(com.github.enerccio.nomd.domain.model.impl.Food food) {
        if (food == null) {
            return null;
        }
        return food.getId() != null ? String.valueOf(food.getId()) : food.getSource() + ":" + food.getSourceId();
    }
}
