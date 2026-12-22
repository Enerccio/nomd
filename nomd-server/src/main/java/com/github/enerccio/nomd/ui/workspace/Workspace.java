package com.github.enerccio.nomd.ui.workspace;

import java.util.LinkedHashMap;
import java.util.Map;
import com.github.enerccio.llm.commons.ui.navigation.PageHistory;
import com.github.enerccio.llm.commons.ui.workspace.BaseWorkspace;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.google.gson.JsonObject;

/**
 * The top-level layout shown after login, the platform's {@link BaseWorkspace}. It hosts the parts (diary, settings,
 * models, ...) and the account actions (admin, change password, logout). nomd keeps no state of the workspace
 * between visits yet, so the autosave does nothing. The parts, and the places inside them, are steps of the browser's
 * history ({@link PageHistory}).
 */
public interface Workspace extends BaseWorkspace, PageHistory.View {

    /** The address' parameter with the part shown. */
    String VIEW = "view";

    /**
     * The address of a place in a part.
     *
     * @param id    the part's id
     * @param first whether the workspace starts with the part: its start has an empty address
     * @param place where the user is inside the part
     */
    static Map<String, String> address(String id, boolean first, Map<String, String> place) {
        if (first && place.isEmpty()) {
            return Map.of();
        }
        Map<String, String> address = new LinkedHashMap<>();
        address.put(VIEW, id);
        address.putAll(place);
        return address;
    }

    @Override
    default JsonObject storeState() {
        return new JsonObject();
    }

    @Override
    default void restoreState(JsonObject self) {
    }

    @Override
    default void autosave() {
    }

    @Override
    default void restoreAutosaved() {
    }

    /** Whether the workspace has the food sections, so that {@link #openFood} shows a food. */
    default boolean opensFoods() {
        return false;
    }

    /** Shows the food (or recipe) on its page in its section; nothing without the food sections. */
    default void openFood(Food food) {
    }

}
