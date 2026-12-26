package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.repository.RecipeChatRepository;
import com.github.enerccio.nomd.domain.service.RecipeChatService;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class RecipeChatServiceImpl extends ExtendableServiceImpl<RecipeChat, RecipeChatRepository>
        implements RecipeChatService {

    /** What a message of photos alone says to the model; kept as no text. */
    private static final String PHOTOS_ONLY = "(Photos only";

    @Override
    @CommonTx
    public List<RecipeChat.Message> load(String key) throws Exception {
        RecipeChat chat = getRepository().findByKey(currentUser, key);
        if (chat == null) {
            return List.of();
        }
        if (RecipeChat.NEW.equals(key) && chat.getModification() != null
                && chat.getModification().toInstant().isBefore(Instant.now().minus(Duration.ofHours(NEW_HOURS)))) {
            delete(chat, true);
            return List.of();
        }
        return chat.getMessages();
    }

    @Override
    @CommonTx
    public void store(String key, List<LLMChatMessage> conversation, String answer) throws Exception {
        store(key, conversation, Collections.nCopies(conversation.size(), null), answer);
    }

    @Override
    @CommonTxReadOnly
    public List<String> recipes(String key, List<LLMChatMessage> conversation) throws Exception {
        String[] recipes = new String[conversation.size()];
        RecipeChat chat = getRepository().findByKey(currentUser, key);
        List<RecipeChat.Message> kept = chat == null ? List.of() : chat.getMessages();
        // what is kept ends with the last answer, the conversation with the question after it
        for (int i = conversation.size() - 2, k = kept.size() - 1; i >= 0 && k >= 0; i--, k--) {
            RecipeChat.Message before = kept.get(k);
            RecipeChat.Message now = of(conversation.get(i), null, null);
            if (!before.role().equals(now.role()) || !before.text().strip().equals(now.text().strip())) {
                break;
            }
            recipes[i] = before.recipe();
        }
        return Arrays.asList(recipes);
    }

    @Override
    @CommonTx
    public void store(String key, List<LLMChatMessage> conversation, List<String> recipes, String answer)
            throws Exception {
        List<RecipeChat.Message> messages = new ArrayList<>();
        String now = Instant.now().toString();
        for (int i = 0; i < conversation.size(); i++) {
            LLMChatMessage message = conversation.get(i);
            if (message.getRole() == LLMRole.USER || message.getRole() == LLMRole.ASSISTANT) {
                messages.add(of(message, now, recipes.get(i)));
            }
        }
        if (answer != null) {
            messages.add(of("assistant", answer, 0, now, null));
        }
        if (messages.size() > MAX_MESSAGES) {
            messages = new ArrayList<>(messages.subList(messages.size() - MAX_MESSAGES, messages.size()));
        }
        RecipeChat chat = getRepository().findByKey(currentUser, key);
        if (chat == null) {
            chat = new RecipeChat();
            chat.setRecipeKey(key);
        }
        chat.setMessages(messages);
        save(chat);
    }

    private static RecipeChat.Message of(LLMChatMessage message, String at, String recipe) {
        // a document's text is not kept, only its name; the pictures of a scanned one are no photos
        int photos = message.getAttachments() == null ? 0 : (int) message.getAttachments().stream()
                .filter(attachment -> !Documents.isPage(attachment)).count();
        return of(message.getRole() == LLMRole.USER ? "user" : "assistant",
                Documents.withoutTexts(message.getContent()), photos, at, recipe);
    }

    private static RecipeChat.Message of(String role, String text, int photos, String at, String recipe) {
        String said = text == null ? "" : text;
        if (said.startsWith(Documents.ONLY)) {
            said = said.substring(Documents.ONLY.length()).strip();
        }
        return new RecipeChat.Message(role, photos > 0 && said.startsWith(PHOTOS_ONLY) ? "" : said, photos, at,
                recipe);
    }

    @Override
    @CommonTx
    public void clear(String key) throws Exception {
        RecipeChat chat = getRepository().findByKey(currentUser, key);
        if (chat != null) {
            delete(chat, true);
        }
    }

    @Override
    @CommonTxReadOnly
    public RecipeChat planner(String id) throws Exception {
        RecipeChat chat = id == null ? null : getRepository().findByKey(currentUser, RecipeChat.PLANNER + id);
        if (chat == null) {
            throw new IllegalArgumentException("No conversation " + id);
        }
        return chat;
    }

    @Override
    @CommonTxReadOnly
    public List<RecipeChat> planners() throws Exception {
        return getRepository().findPlanners(currentUser);
    }

    @Override
    @CommonTx
    public void adopt(String recipeUuid) throws Exception {
        RecipeChat unsaved = getRepository().findByKey(currentUser, RecipeChat.NEW);
        if (unsaved == null || recipeUuid == null) {
            return;
        }
        if (getRepository().findByKey(currentUser, recipeUuid) != null) {
            // the recipe has its own: the unsaved one would come back with the next new recipe
            delete(unsaved, true);
            return;
        }
        unsaved.setRecipeKey(recipeUuid);
        save(unsaved);
    }
}
