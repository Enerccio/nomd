package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.repository.RecipeChatRepository;

import java.util.List;

/**
 * The user's conversations with the recipe assistant, kept per recipe so that closing the page or the app does not lose
 * them. Only text is kept (the photos only as a count), at most {@link #MAX_MESSAGES} messages of a conversation. The
 * conversation about a recipe that is not saved yet is kept under {@link RecipeChat#NEW} and is forgotten after
 * {@link #NEW_HOURS} hours, so another new recipe does not start in it.
 */
public interface RecipeChatService extends ExtendableService<RecipeChat, RecipeChatRepository> {

    int MAX_MESSAGES = 200;

    /** How long the conversation about an unsaved recipe is kept. */
    int NEW_HOURS = 24;

    /** The key of the conversation about the recipe: its uuid, or {@link RecipeChat#NEW} while it has none. */
    static String keyOf(Food recipe) {
        return recipe == null || recipe.getUuid() == null ? RecipeChat.NEW : recipe.getUuid();
    }

    /** The conversation about the recipe, oldest message first; empty when there is none. */
    List<RecipeChat.Message> load(String key) throws Exception;

    /** Keeps the conversation (and the assistant's last answer) as the conversation about the recipe. */
    void store(String key, List<LLMChatMessage> conversation, String answer) throws Exception;

    /** Forgets the conversation about the recipe. */
    void clear(String key) throws Exception;

    /** The conversation of the unsaved recipe becomes the one of the recipe saved now (a recipe with its own one keeps it). */
    void adopt(String recipeUuid) throws Exception;
}
