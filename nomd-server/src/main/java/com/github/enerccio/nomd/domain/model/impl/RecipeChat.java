package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.nomd.domain.model.JsonLists;
import com.github.enerccio.nomd.domain.planner.PlannedDish;
import com.github.enerccio.nomd.domain.planner.PlannerQuestion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.util.List;

/**
 * A conversation about cooking: with the recipe assistant about one recipe, or with the cooking planner, whose key starts
 * with {@link #PLANNER} and which also keeps the dishes it proposed. It is kept
 * so that it survives the page or the app being closed. The photos are resources of the user linked to this class, which go to
 * the trash after a while; the messages have their uuids. A recipe that is not saved yet has the key {@link #NEW}.
 */
@Entity
@Table(name = "recipe_chats")
public class RecipeChat extends ExtendableEntity {

    /** The key of the conversation about a recipe that has no uuid yet (one per user). */
    public static final String NEW = "new";

    /** The keys of the cooking planner's conversations start with it, a uuid follows. */
    public static final String PLANNER = "plan:";

    /**
     * A message of the conversation.
     *
     * @param recipe the recipe (the planner: the day and the dishes) as the model was told it with this message of the user,
     *               {@code null} when it was not: the next turn sends the message with the same text again, so that a model's
     *               prompt cache still holds the conversation; with an answer of the planner the questions it asked
     * @param images the uuids of the photos' resources in their order (those in the trash too), {@code null} for none
     */
    public record Message(String role, String text, int photos, String at, String recipe, List<String> images) {

        public Message(String role, String text, int photos, String at, String recipe) {
            this(role, text, photos, at, recipe, null);
        }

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

    // --- the cooking planner's ---

    /** What the conversation is called in the list. */
    @ExtendedAttribute
    @Transient
    private String title;

    /** The dishes proposed, a JSON array of {@link PlannedDish}. */
    @ExtendedAttribute
    @Transient
    private String dishes;

    /** The questions of the last answer, a JSON array of {@link PlannerQuestion}. */
    @ExtendedAttribute
    @Transient
    private String questions;

    /** The addresses of the pages read for the user, a JSON array: a recipe's source is one of them. */
    @ExtendedAttribute
    @Transient
    private String pages;

    /** Why the last message has no answer, {@code null} when it has one, or waits for it. */
    @ExtendedAttribute
    @Transient
    private String error;

    public String getRecipeKey() {
        return recipeKey;
    }

    public void setRecipeKey(String recipeKey) {
        this.recipeKey = recipeKey;
    }

    public boolean isPlanner() {
        return recipeKey != null && recipeKey.startsWith(PLANNER);
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public List<PlannedDish> getDishes() {
        return JsonLists.read(dishes, PlannedDish.class);
    }

    public void setDishes(List<PlannedDish> list) {
        this.dishes = JsonLists.write(list);
    }

    public List<PlannerQuestion> getQuestions() {
        return JsonLists.read(questions, PlannerQuestion.class);
    }

    public void setQuestions(List<PlannerQuestion> list) {
        this.questions = JsonLists.write(list);
    }

    public List<String> getPages() {
        return JsonLists.read(pages, String.class);
    }

    public void setPages(List<String> list) {
        this.pages = JsonLists.write(list);
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public List<Message> getMessages() {
        return JsonLists.read(messages, Message.class);
    }

    public void setMessages(List<Message> list) {
        this.messages = JsonLists.write(list);
    }
}
