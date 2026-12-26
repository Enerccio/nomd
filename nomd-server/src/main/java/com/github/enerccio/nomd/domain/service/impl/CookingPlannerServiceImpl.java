package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.planner.DishStandIn;
import com.github.enerccio.nomd.domain.planner.DishState;
import com.github.enerccio.nomd.domain.planner.PlannedDish;
import com.github.enerccio.nomd.domain.service.CookingPlannerService;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.DishService;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import com.github.enerccio.nomd.loc.NM_L;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.function.UnaryOperator;

/** Outside a transaction: the services it calls have their own, and a turn lasts minutes. */
public class CookingPlannerServiceImpl implements CookingPlannerService {

    private static final Logger log = LoggerFactory.getLogger(CookingPlannerServiceImpl.class);
    private static final int MAX_TITLE = 80;
    private static final int MAX_ERROR = 500;

    /** An answer being made. */
    private static final class Run {
        private volatile boolean cancelled;
        private volatile String progress;
    }

    @Autowired
    private User currentUser;

    @Autowired
    private Localization loc;

    @Autowired
    private RecipeChatService chatService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private DishService dishService;

    /** By the user's id and the conversation's. */
    private final Map<String, Run> runs = new ConcurrentHashMap<>();
    private final Map<String, Set<Runnable>> watchers = new ConcurrentHashMap<>();
    /** One change of a user's conversations at a time: a confirmation pressed twice, an answer that comes meanwhile. */
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();

    private Object lock() {
        return locks.computeIfAbsent(currentUser.getId(), key -> new Object());
    }

    private String key(String id) {
        return currentUser.getId() + ":" + id;
    }

    private State state(RecipeChat chat) {
        return state(chat, runs);
    }

    private State state(RecipeChat chat, Map<String, Run> running) {
        Run run = running.get(key(chat.getRecipeKey().substring(RecipeChat.PLANNER.length())));
        return new State(chat, run != null, run == null ? null : run.progress);
    }

    @Override
    public List<State> chats() throws Exception {
        // asked before the conversations are read: one whose answer is saved meanwhile is not one without an answer
        Map<String, Run> running = Map.copyOf(runs);
        return chatService.planners().stream().map(chat -> state(chat, running)).toList();
    }

    @Override
    public State chat(String id) throws Exception {
        Map<String, Run> running = Map.copyOf(runs);
        return state(chatService.planner(id), running);
    }

    private static String uuid(String id) {
        try {
            return UUID.fromString(id).toString();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("A conversation's id is a uuid");
        }
    }

    @Override
    public State say(String asked, String text) throws Exception {
        String said = text == null ? null : StringUtils.left(text.strip(), MAX_TEXT);
        if (said != null && said.isEmpty()) {
            throw new IllegalArgumentException("The message is empty");
        }
        String id = asked == null ? UUID.randomUUID().toString() : uuid(asked);
        AI ai = assistantService.model(AssistantTask.PLANNER);
        if (ai == null) {
            throw new IllegalArgumentException(loc.getValue(NM_L.ERROR_NO_MODEL));
        }
        synchronized (lock()) {
            List<RecipeChat> all = chatService.planners();
            RecipeChat chat = all.stream().filter(one -> one.getRecipeKey().equals(RecipeChat.PLANNER + id)).findFirst()
                    .orElse(null);
            if (chat == null && said == null) {
                throw new IllegalArgumentException("No conversation " + id);
            }
            List<RecipeChat.Message> messages = chat == null ? new ArrayList<>() : chat.getMessages();
            boolean unanswered = !messages.isEmpty() && "user".equals(messages.getLast().role());
            if (runs.containsKey(key(id))) {
                if (unanswered && (said == null || messages.getLast().text().endsWith(said))) {
                    // the phone sent it again
                    return state(chat);
                }
                throw new IllegalArgumentException(loc.getValue(NM_L.ERROR_PLANNER_WORKING));
            }
            if (said == null && !unanswered) {
                return state(chat);
            }
            if (chat == null) {
                for (RecipeChat old : all.subList(Math.min(all.size(), MAX_CHATS - 1), all.size())) {
                    chatService.delete(old, true);
                }
                chat = new RecipeChat();
                chat.setRecipeKey(RecipeChat.PLANNER + id);
                chat.setTitle(StringUtils.abbreviate(said.replaceAll("\\s+", " "), MAX_TITLE));
            }
            if (said != null) {
                // a message without an answer and the next one are one question
                String whole = unanswered && !messages.getLast().text().equals(said)
                        ? messages.removeLast().text() + "\n\n" + said : unanswered ? messages.removeLast().text() : said;
                messages.add(new RecipeChat.Message("user", whole, 0, Instant.now().toString()));
                chat.setMessages(messages);
            }
            chat.setQuestions(List.of());
            chat.setError(null);
            chat = chatService.save(chat);
            Run run = new Run();
            run.progress = loc.getValue(NM_L.MSG_CHAT_THINKING);
            runs.put(key(id), run);
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            String key = key(id);
            Thread.ofVirtual().name("cooking-planner").start(() -> {
                try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
                    // the pages are told while the user is known here: they read the conversation
                    try {
                        answer(ai, id, key, run);
                    } finally {
                        runs.remove(key, run);
                        tell(key);
                    }
                }
            });
            return state(chat);
        }
    }

    private void answer(AI ai, String id, String key, Run run) {
        String error = null;
        try {
            RecipeChat chat = chatService.planner(id);
            List<PlannedDish> before = chat.getDishes();
            DiaryAssistantService.PlannerAnswer answer = assistantService.plannerTurn(ai,
                    new DiaryAssistantService.PlannerTurn(chat.getMessages(), before, chat.getPages()), (name, arguments) -> {
                        run.progress = progress(name, arguments);
                        tell(key);
                    }, () -> run.cancelled);
            keep(id, before, answer, run);
            return;
        } catch (CancellationException e) {
            // the message stays, to be asked again or changed
        } catch (Exception e) {
            log.warn("The cooking planner failed", e);
            error = StringUtils.abbreviate(loc.getValue(NM_L.ERROR_CHAT_FAILED).formatted(InferenceErrors.messageOf(loc, e)),
                    MAX_ERROR);
        }
        if (error != null) {
            try {
                synchronized (lock()) {
                    if (run.cancelled) {
                        return;
                    }
                    RecipeChat chat = chatService.planner(id);
                    chat.setError(error);
                    chatService.save(chat);
                }
            } catch (Exception e) {
                log.debug("The failure was not kept: {}", e.toString());
            }
        }
    }

    /** Keeps the answer; a dish the user confirmed, changed or dropped meanwhile stays as they left it. */
    private void keep(String id, List<PlannedDish> before, DiaryAssistantService.PlannerAnswer answer, Run run)
            throws Exception {
        synchronized (lock()) {
            if (run.cancelled) {
                return;
            }
            RecipeChat chat;
            try {
                chat = chatService.planner(id);
            } catch (IllegalArgumentException e) {
                // removed meanwhile
                return;
            }
            List<RecipeChat.Message> messages = chat.getMessages();
            RecipeChat.Message last = messages.removeLast();
            messages.add(new RecipeChat.Message(last.role(), last.text(), last.photos(), last.at(), answer.told()));
            messages.add(new RecipeChat.Message("assistant", answer.text(), 0, Instant.now().toString(), answer.asked()));
            chat.setMessages(messages);
            chat.setQuestions(answer.questions());
            chat.setPages(answer.pages());
            List<PlannedDish> dishes = new ArrayList<>();
            for (PlannedDish dish : answer.dishes()) {
                PlannedDish was = before.stream().filter(one -> one.number() == dish.number()).findFirst().orElse(null);
                PlannedDish now = chat.getDishes().stream().filter(one -> one.number() == dish.number()).findFirst().orElse(null);
                dishes.add(now != null && (!now.isProposed() || dish.equals(was)) ? now : dish);
            }
            chat.setDishes(dishes);
            if (!dishes.isEmpty()) {
                List<String> names = dishes.stream().filter(dish -> dish.state() != DishState.DROPPED).map(PlannedDish::name)
                        .distinct().toList();
                if (!names.isEmpty()) {
                    chat.setTitle(StringUtils.abbreviate(String.join(", ", names), MAX_TITLE));
                }
            }
            chatService.save(chat);
        }
    }

    /** What the model does, for the user: a tool's name says nothing to them. */
    private String progress(String tool, String arguments) {
        return loc.getValue(switch (tool) {
            case "web_search", "read_web_page", "search", "read_page" -> NM_L.MSG_PLANNER_WEB;
            case "inventory", "cookable_recipes", "shopping_list" -> NM_L.MSG_PLANNER_HOME;
            case "find_ingredients", "food" -> NM_L.MSG_PLANNER_FOODS;
            case "propose_dish" -> NM_L.MSG_PLANNER_DISH;
            default -> NM_L.MSG_CHAT_THINKING;
        });
    }

    private void tell(String key) {
        for (Runnable watcher : watchers.getOrDefault(key, Set.of())) {
            try {
                watcher.run();
            } catch (RuntimeException e) {
                log.debug("Nobody watches the planner any more: {}", e.toString());
            }
        }
    }

    @Override
    public Runnable watch(String id, Runnable changed) {
        String key = key(id);
        watchers.compute(key, (_, set) -> {
            Set<Runnable> all = set == null ? new CopyOnWriteArraySet<>() : set;
            all.add(changed);
            return all;
        });
        return () -> watchers.computeIfPresent(key, (_, set) -> {
            set.remove(changed);
            return set.isEmpty() ? null : set;
        });
    }

    @Override
    public State stop(String id) throws Exception {
        synchronized (lock()) {
            RecipeChat chat = chatService.planner(id);
            Run run = runs.remove(key(id));
            if (run != null) {
                // it stops at its next step; what it still says is not kept
                run.cancelled = true;
                tell(key(id));
            }
            return state(chat);
        }
    }

    @Override
    public void remove(String id) throws Exception {
        stop(id);
        synchronized (lock()) {
            chatService.delete(chatService.planner(id), true);
        }
    }

    private State update(String id, int number, UnaryOperator<PlannedDish> change) throws Exception {
        synchronized (lock()) {
            RecipeChat chat = chatService.planner(id);
            List<PlannedDish> dishes = chat.getDishes();
            int at = -1;
            for (int i = 0; i < dishes.size(); i++) {
                at = dishes.get(i).number() == number ? i : at;
            }
            if (at < 0 || !dishes.get(at).isProposed()) {
                throw new IllegalArgumentException("No dish " + number + " to change");
            }
            PlannedDish changed = change.apply(dishes.get(at));
            dishes.set(at, changed.isProposed() ? dishService.check(changed) : changed);
            chat.setDishes(dishes);
            return state(chatService.save(chat));
        }
    }

    @Override
    public State change(String id, int dish, Double portions, LocalDate day, Set<String> standIns) throws Exception {
        return update(id, dish, one -> one.cookedAs(portions == null ? one.portions() : portions,
                day == null ? null : day.toString()).with(standIns == null ? one.standIns() : one.standIns().stream()
                .map(each -> new DishStandIn(each.food(), each.item(), standIns.contains(each.item()))).toList()));
    }

    @Override
    public State drop(String id, int dish) throws Exception {
        return update(id, dish, one -> one.in(DishState.DROPPED));
    }

    @Override
    public PlannedDish confirm(String id, int dish, boolean plan, boolean shopping) throws Exception {
        synchronized (lock()) {
            return dishService.confirm(id, dish, plan, shopping);
        }
    }
}
