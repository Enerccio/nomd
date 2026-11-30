package com.github.enerccio.nomd.ui.workspace;

import com.github.enerccio.llm.commons.ui.workspace.BaseWorkspace;
import com.google.gson.JsonObject;

/**
 * The top-level layout shown after login, the platform's {@link BaseWorkspace}. It hosts the parts (diary, settings,
 * models, ...) and the account actions (admin, change password, logout). nomd keeps no state of the workspace
 * between visits yet, so the autosave does nothing.
 */
public interface Workspace extends BaseWorkspace {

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

}
