package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.model.JsonLists;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.util.List;

/**
 * The conversation of the user with the recipe assistant about one recipe, kept so that it survives the page or the
 * app being closed. Text only: the photos are not kept, only how many there were. A recipe that is not saved yet has
 * the key {@link #NEW}.
 */
@Entity
@Table(name = "recipe_chats")
public class RecipeChat extends ExtendableEntity {

    /** The key of the conversation about a recipe that has no uuid yet (one per user). */
    public static final String NEW = "new";

    /**
     * A message of the conversation.
     *
     * @param recipe the recipe as the model was told it with this message of the user, {@code null} when it was not:
     *               the next turn sends the message with the same text again, so that a model's prompt cache still
     *               holds the conversation
     */
    public record Message(String role, String text, int photos, String at, String recipe) {

        public Message(String role, String text, int photos, String at) {
            this(role, text, photos, at, null);
        }
    }

    /** The uuid of the recipe, or {@link #NEW}. */
    @Column(nullable = false, length = 64)
    private String recipeKey;

    /** The messages, a JSON array of {@link Message}. */
    @ExtendedAttribute
    @Transient
    private String messages;

    public String getRecipeKey() {
        return recipeKey;
    }

    public void setRecipeKey(String recipeKey) {
        this.recipeKey = recipeKey;
    }

    public List<Message> getMessages() {
        return JsonLists.read(messages, Message.class);
    }

    public void setMessages(List<Message> list) {
        this.messages = JsonLists.write(list);
    }
}
