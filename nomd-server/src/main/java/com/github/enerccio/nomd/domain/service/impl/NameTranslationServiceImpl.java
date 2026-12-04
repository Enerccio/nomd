package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.InferenceService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.github.enerccio.nomd.domain.assistant.TranslationPrompts;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.exercise.ActivityCatalog;
import com.github.enerccio.nomd.domain.model.impl.settings.NomdAppSettings;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NameTranslationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

public class NameTranslationServiceImpl implements NameTranslationService {

    private static final Logger log = LoggerFactory.getLogger(NameTranslationServiceImpl.class);

    /** How long one chunk may take. */
    private static final int CHUNK_MINUTES = 5;
    /** The most requests at once, whatever the AI allows. */
    private static final int MAX_PARALLEL = 8;

    @Autowired
    private ReferenceStore referenceStore;

    @Autowired
    private ActivityCatalog activityCatalog;

    @Autowired
    private FoodService foodService;

    @Autowired
    private AIService aiService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private SettingService settingService;

    @Autowired
    private AdminGuard adminGuard;

    private final AtomicBoolean running = new AtomicBoolean();

    @Override
    public boolean isRunning() {
        return running.get();
    }

    private NomdAppSettings settings() throws Exception {
        return settingService.getOrCreateApp(NomdAppSettings.class);
    }

    @Override
    public AI model() throws Exception {
        String uuid = settings().getTranslationAiUuid();
        Long id = uuid == null ? null : aiService.find(uuid);
        AI ai = id == null ? null : aiService.find(id);
        return ai == null || ai.isDeleted() ? null : ai;
    }

    @Override
    public List<AI> models() throws Exception {
        return aiService.findAllForUser().stream().filter(ai -> !ai.isDeleted()).toList();
    }

    @Override
    public void setModel(AI ai) throws Exception {
        admin();
        NomdAppSettings settings = settings();
        settings.setTranslationAiUuid(ai == null ? null : ai.getUuid());
        settingService.save(settings);
    }

    @Override
    public String language() throws Exception {
        return settings().getTranslationLanguage();
    }

    private void rememberLanguage(String language) throws Exception {
        NomdAppSettings settings = settings();
        if (!language.equals(settings.getTranslationLanguage())) {
            settings.setTranslationLanguage(language);
            settingService.save(settings);
        }
    }

    @Override
    public Map<String, Long> counts(FoodDatabase database) throws Exception {
        return referenceStore.translationCounts(database.getSource());
    }

    @Override
    public int[] activityCounts(String language) throws Exception {
        List<String> texts = activityCatalog.texts();
        Map<String, String> translated = activityCatalog.translations(language);
        int done = 0;
        for (String text : texts) {
            if (translated.containsKey(text)) {
                done++;
            }
        }
        return new int[]{texts.size(), done};
    }

    @Override
    @NoTx
    public Result translateFoods(FoodDatabase database, String language, Progress progress, BooleanSupplier cancelled)
            throws Exception {
        admin();
        if (!database.isTranslatable()) {
            throw new IllegalArgumentException("the names of " + database + " are not translated");
        }
        String source = database.getSource();
        Long count = referenceStore.counts().get(source);
        if (count == null) {
            throw new IllegalArgumentException("the database is not imported");
        }
        String lang = code(language);
        return run(lang, () -> {
            int total = (int) (count - referenceStore.translationCounts(source).getOrDefault(lang, 0L));
            String system = TranslationPrompts.FOODS.formatted(languageName(lang));
            int[] done = {0, 0};
            long after = 0;
            try {
            while (true) {
                List<List<ReferenceStore.Name>> chunks = new ArrayList<>();
                for (int i = 0; i < parallel(); i++) {
                    List<ReferenceStore.Name> chunk = referenceStore.untranslated(source, lang, after, CHUNK);
                    if (chunk.isEmpty()) {
                        break;
                    }
                    chunks.add(chunk);
                    after = chunk.getLast().id();
                }
                if (chunks.isEmpty()) {
                    break;
                }
                cancelIf(cancelled);
                List<Map<Long, String>> answers = translate(system, chunks, ReferenceStore.Name::name);
                for (int i = 0; i < chunks.size(); i++) {
                    Map<Long, String> byRow = new HashMap<>();
                    List<ReferenceStore.Name> chunk = chunks.get(i);
                    answers.get(i).forEach((index, name) -> byRow.put(chunk.get((int) (long) index).id(), name));
                    int written = referenceStore.saveTranslations(source, lang, byRow);
                    done[0] += written;
                    done[1] += chunk.size() - written;
                }
                if (progress != null) {
                    progress.progress(done[0] + done[1], total);
                }
            }
            } finally {
                // the cached copies get what was translated, a stopped run too
                foodService.refreshTranslatedNames(source);
            }
            log.info("Translated {} names of {} into {} ({} without a translation)", done[0], source, lang, done[1]);
            return new Result(done[0], done[1]);
        });
    }

    @Override
    @NoTx
    public Result translateActivities(String language, Progress progress, BooleanSupplier cancelled) throws Exception {
        admin();
        String lang = code(language);
        return run(lang, () -> {
            Map<String, String> known = activityCatalog.translations(lang);
            List<String> todo = activityCatalog.texts().stream().filter(text -> !known.containsKey(text)).toList();
            String system = TranslationPrompts.ACTIVITIES.formatted(languageName(lang));
            int[] done = {0, 0};
            for (int start = 0; start < todo.size(); start += CHUNK * parallel()) {
                cancelIf(cancelled);
                List<List<String>> chunks = new ArrayList<>();
                for (int from = start; from < Math.min(todo.size(), start + CHUNK * parallel()); from += CHUNK) {
                    chunks.add(todo.subList(from, Math.min(todo.size(), from + CHUNK)));
                }
                List<Map<Long, String>> answers = translate(system, chunks, text -> text);
                Map<String, String> translated = new LinkedHashMap<>();
                for (int i = 0; i < chunks.size(); i++) {
                    List<String> chunk = chunks.get(i);
                    answers.get(i).forEach((index, name) -> translated.put(chunk.get((int) (long) index), name));
                    done[1] += chunk.size();
                }
                activityCatalog.saveTranslations(lang, translated);
                done[0] += translated.size();
                done[1] -= translated.size();
                if (progress != null) {
                    progress.progress(done[0] + done[1], todo.size());
                }
            }
            log.info("Translated {} texts of the activities into {} ({} without a translation)", done[0], lang, done[1]);
            return new Result(done[0], done[1]);
        });
    }

    private interface Work {
        Result run() throws Exception;
    }

    private Result run(String language, Work work) throws Exception {
        if (model() == null) {
            throw new IllegalStateException("No model is chosen for translating names");
        }
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("A translation is already running");
        }
        try {
            rememberLanguage(language);
            return work.run();
        } finally {
            running.set(false);
        }
    }

    private int parallel() throws Exception {
        AI ai = model();
        return ai == null ? 1 : Math.max(1, Math.min(MAX_PARALLEL, ai.getConnections()));
    }

    /**
     * Sends the chunks at once, each its names numbered from 0; the answer of each is number → translation, empty when
     * its request failed (logged, the names stay untranslated). Numbers the chunk does not have are dropped.
     */
    private <T> List<Map<Long, String>> translate(String system, List<List<T>> chunks,
                                                  java.util.function.Function<T, String> text) throws Exception {
        InferenceService service = inferenceServices.forAIOrThrow(model());
        List<CompletableFuture<TranslationPrompts.Translated>> futures = new ArrayList<>();
        for (List<T> chunk : chunks) {
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < chunk.size(); i++) {
                names.append(i).append(". ").append(text.apply(chunk.get(i)).replace('\n', ' ')).append('\n');
            }
            List<LLMChatMessage> payload = new ArrayList<>();
            payload.add(LLMChatMessage.of(LLMRole.SYSTEM, system.strip()));
            payload.add(LLMChatMessage.of(LLMRole.USER, names.toString().strip()));
            CompletableFuture<TranslationPrompts.Translated> future = new CompletableFuture<>();
            service.infer(payload, TranslationPrompts.Translated.class, new InferenceService.TypedInferenceCallback<>() {
                @Override
                public void onResult(TranslationPrompts.Translated result, String answer) {
                    future.complete(result);
                }

                @Override
                public void onCancel() {
                    future.completeExceptionally(new CancellationException());
                }

                @Override
                public void onError(Throwable exception) {
                    future.completeExceptionally(exception);
                }
            });
            futures.add(future);
        }
        List<Map<Long, String>> answers = new ArrayList<>();
        for (int c = 0; c < chunks.size(); c++) {
            Map<Long, String> answer = new HashMap<>();
            try {
                TranslationPrompts.Translated result = futures.get(c).get(CHUNK_MINUTES, TimeUnit.MINUTES);
                if (result != null && result.names() != null) {
                    for (TranslationPrompts.Translated.Item item : result.names()) {
                        if (item != null && item.number() >= 0 && item.number() < chunks.get(c).size()
                                && item.name() != null && !item.name().isBlank()) {
                            answer.put((long) item.number(), item.name().strip());
                        }
                    }
                }
            } catch (ExecutionException | java.util.concurrent.TimeoutException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                log.warn("A chunk of names was not translated: {}", cause.getMessage());
            }
            answers.add(answer);
        }
        return answers;
    }

    private void admin() throws Exception {
        if (!adminGuard.isAdmin()) {
            throw new SecurityException("Only administrators translate names");
        }
    }

    private static void cancelIf(BooleanSupplier cancelled) {
        if (cancelled != null && cancelled.getAsBoolean()) {
            throw new CancellationException();
        }
    }

    /** The language's code, checked: two or three letters, maybe a region ({@code pt-br}). */
    private static String code(String language) {
        String code = language == null ? "" : language.strip().toLowerCase(Locale.ROOT);
        if (!code.matches("[a-z]{2,3}(-[a-z0-9]{2,8})?")) {
            throw new IllegalArgumentException("not a language code: " + language);
        }
        return code;
    }

    /** The language's English name for the prompt ("Czech"), the code when Java does not know it. */
    static String languageName(String code) {
        String name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
        return name == null || name.isBlank() || name.equalsIgnoreCase(code) ? code : name;
    }
}
