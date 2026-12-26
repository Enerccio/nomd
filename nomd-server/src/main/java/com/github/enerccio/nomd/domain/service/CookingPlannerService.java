package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.planner.PlannedDish;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * The user's conversations with the cooking planner: what they want to cook becomes a recipe with its plan and its shopping
 * list. The model answers in the background, so a closed page or app loses nothing: the answer is there when the conversation
 * is opened again. A message stays in the conversation also when its answer failed or was stopped, and can be asked again.
 */
public interface CookingPlannerService {

    /** The conversations kept; an older one goes when a new one begins. */
    int MAX_CHATS = 30;

    /** The longest message, in characters: a recipe pasted fits. */
    int MAX_TEXT = 12000;

    /**
     * A conversation as it stands.
     *
     * @param working  the model answers now
     * @param progress what it does, in the user's language; {@code null} when it does nothing
     */
    record State(RecipeChat chat, boolean working, String progress) {

        /** The conversation's id. */
        public String id() {
            return chat.getRecipeKey().substring(RecipeChat.PLANNER.length());
        }

        /** The last message has no answer, and none comes. */
        public boolean isUnanswered() {
            List<RecipeChat.Message> messages = chat.getMessages();
            return !working && !messages.isEmpty() && "user".equals(messages.getLast().role());
        }
    }

    /** The user's conversations, the latest first. */
    List<State> chats() throws Exception;

    /** @throws IllegalArgumentException when it is not the user's or gone */
    State chat(String id) throws Exception;

    /**
     * Says something in a conversation, which begins with it when there is none of the id. The model answers in the background.
     *
     * @param id   the conversation's id, a uuid made by who begins it; {@code null}: a new conversation
     * @param text {@code null}: the last message is asked again
     * @throws IllegalArgumentException when the model still answers, or there is none
     */
    State say(String id, String text) throws Exception;

    /** Stops the answer; the message stays, without one. */
    State stop(String id) throws Exception;

    /** Forgets the conversation; what was confirmed in it stays. */
    void remove(String id) throws Exception;

    /**
     * Changes how much of a dish that is not confirmed is cooked, when, and what stands for its ingredients.
     *
     * @param portions {@code null}: as it is
     * @param day      {@code null}: some day
     * @param standIns the items at home that stand for an ingredient; {@code null}: as it is
     */
    State change(String id, int dish, Double portions, LocalDate day, Set<String> standIns) throws Exception;

    /** Takes a dish that is not confirmed off the cards. */
    State drop(String id, int dish) throws Exception;

    /** As {@link DishService#confirm}. */
    PlannedDish confirm(String id, int dish, boolean plan, boolean shopping) throws Exception;

    /**
     * Tells when the model does something else in the conversation, or has answered: on its thread, quickly.
     *
     * @return stops telling
     */
    Runnable watch(String id, Runnable changed);
}
