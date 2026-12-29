package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.repository.RecipeChatRepository;
import com.github.enerccio.nomd.domain.service.RecipeChatService;

import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public class RecipeChatServiceImpl extends ExtendableServiceImpl<RecipeChat, RecipeChatRepository>
        implements RecipeChatService {

    /** What a message of photos alone says to the model; kept as no text. */
    private static final String PHOTOS_ONLY = "(Photos only";

    @Autowired
    private ResourceService resourceService;

    @Override
    @CommonTx
    public List<RecipeChat.Message> load(String key) throws Exception {
        RecipeChat chat = getRepository().findByKey(currentUser, key);
        if (chat == null) {
            return List.of();
        }
        if (isForgotten(chat)) {
            delete(chat, true);
            return List.of();
        }
        return chat.getMessages();
    }

    /** Whether it is about an unsaved recipe of more than {@link #NEW_HOURS} hours ago. */
    private static boolean isForgotten(RecipeChat chat) {
        return RecipeChat.NEW.equals(chat.getRecipeKey()) && chat.getModification() != null
                && chat.getModification().toInstant().isBefore(Instant.now().minus(Duration.ofHours(NEW_HOURS)));
    }

    @Override
    @CommonTx
    public void store(String key, List<LLMChatMessage> conversation, String answer) throws Exception {
        store(key, conversation, Collections.nCopies(conversation.size(), null), answer);
    }

    @Override
    @CommonTxReadOnly
    public List<String> recipes(String key, List<LLMChatMessage> conversation) throws Exception {
        return Arrays.stream(aligned(getRepository().findByKey(currentUser, key), conversation))
                .map(message -> message == null ? null : message.recipe()).toList();
    }

    /** For each message of the conversation the kept one it is, {@code null} for none. */
    private static RecipeChat.Message[] aligned(RecipeChat chat, List<LLMChatMessage> conversation) {
        RecipeChat.Message[] aligned = new RecipeChat.Message[conversation.size()];
        List<RecipeChat.Message> kept = chat == null ? List.of() : chat.getMessages();
        // what is kept ends with the last answer, the conversation with the question after it
        for (int i = conversation.size() - 2, k = kept.size() - 1; i >= 0 && k >= 0; i--, k--) {
            RecipeChat.Message before = kept.get(k);
            RecipeChat.Message now = of(conversation.get(i), null, null);
            if (!before.role().equals(now.role()) || !before.text().strip().equals(now.text().strip())
                    && !withoutItsPhotos(before, now)) {
                break;
            }
            aligned[i] = before;
        }
        return aligned;
    }

    /** Whether the message is the kept one as a phone sends it when opened again: without photos, a note about them after the text. */
    private static boolean withoutItsPhotos(RecipeChat.Message before, RecipeChat.Message now) {
        return "user".equals(before.role()) && before.photos() > 0 && now.photos() == 0
                && now.text().strip().startsWith(before.text().strip());
    }

    @Override
    @CommonTxReadOnly
    public List<LLMChatMessage> withPhotos(String key, List<LLMChatMessage> conversation) throws Exception {
        RecipeChat.Message[] kept = aligned(getRepository().findByKey(currentUser, key), conversation);
        List<LLMChatMessage> told = new ArrayList<>(conversation);
        int photos = conversation.stream().mapToInt(message -> of(message, null, null).photos()).sum();
        for (int i = told.size() - 1; i >= 0; i--) {
            RecipeChat.Message before = kept[i];
            if (before == null || before.images() == null || of(told.get(i), null, null).photos() > 0) {
                continue;
            }
            List<Resource> images = new ArrayList<>();
            for (String uuid : before.images()) {
                Resource image = resourceService.findImage(uuid);
                if (image != null) {
                    images.add(image);
                }
            }
            if (images.isEmpty()) {
                continue;
            }
            photos += images.size();
            if (photos > MAX_PHOTOS) {
                break;
            }
            LLMChatMessage message = told.get(i).copy();
            message.setAttachments(new ArrayList<>(message.getAttachments()));
            if (!before.text().strip().equals(of(message, null, null).text().strip())) {
                message.setContent(before.text().isBlank() ? PHOTOS_ONLY + ".)" : before.text());
            }
            for (Resource image : images) {
                message.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, image.getMimeType(),
                        image.getOriginalName(), resourceService.getResourceData(image)));
            }
            told.set(i, message);
        }
        return told;
    }

    @Override
    @CommonTx
    public int trashPhotos(Instant before) throws Exception {
        return getRepository().trashPhotos(Date.from(before));
    }

    @Override
    @CommonTx
    public void store(String key, List<LLMChatMessage> conversation, List<String> recipes, String answer)
            throws Exception {
        RecipeChat chat = getRepository().findByKey(currentUser, key);
        RecipeChat.Message[] kept = aligned(chat, conversation);
        if (chat == null) {
            chat = new RecipeChat();
            chat.setRecipeKey(key);
            // the photos are linked to it
            chat = save(chat);
        }
        List<RecipeChat.Message> messages = new ArrayList<>();
        String now = Instant.now().toString();
        for (int i = 0; i < conversation.size(); i++) {
            LLMChatMessage message = conversation.get(i);
            if (message.getRole() == LLMRole.USER || message.getRole() == LLMRole.ASSISTANT) {
                messages.add(withImages(of(message, now, recipes.get(i)), kept[i], message, chat));
            }
        }
        if (answer != null) {
            messages.add(of("assistant", answer, 0, now, null));
        }
        if (messages.size() > MAX_MESSAGES) {
            messages = new ArrayList<>(messages.subList(messages.size() - MAX_MESSAGES, messages.size()));
        }
        chat.setMessages(messages);
        save(chat);
    }

    /** The message with its photos: those kept with it before, else the ones it was sent with, stored now. */
    private RecipeChat.Message withImages(RecipeChat.Message message, RecipeChat.Message before, LLMChatMessage sent,
                                          RecipeChat chat) throws Exception {
        if (before != null && before.images() != null) {
            return new RecipeChat.Message(message.role(), before.text(), before.photos(), message.at(), message.recipe(),
                    before.images());
        }
        if (message.photos() == 0) {
            return message;
        }
        List<String> images = new ArrayList<>();
        for (LLMAttachment photo : sent.getAttachments()) {
            if (photo.getKind() == LLMAttachment.Kind.IMAGE && photo.getData() != null && !Documents.isPage(photo)) {
                images.add(resourceService.uploadImage(photo.getName() == null ? "photo.jpg" : photo.getName(),
                        photo.getData(), RecipeChat.class, chat.getId()).getUuid());
            }
        }
        return new RecipeChat.Message(message.role(), message.text(), message.photos(), message.at(), message.recipe(),
                images.isEmpty() ? null : images);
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
        if (isForgotten(unsaved) || getRepository().findByKey(currentUser, recipeUuid) != null) {
            // it is an old one's, or the recipe has its own: the unsaved one would come back with the next new recipe
            delete(unsaved, true);
            return;
        }
        unsaved.setRecipeKey(recipeUuid);
        save(unsaved);
    }
}
