package com.github.enerccio.nomd.ui.workspace;

import com.vaadin.flow.component.Component;

import java.util.Map;

public interface WorkspaceComponent {

    Component create() throws Exception;
    void refresh() throws Exception;
    void onTabSwitched() throws Exception;
    void onTabClosed() throws Exception;

    /**
     * Where the user is inside the part, as the parameters of the address (the diary's day, the tab): empty for where
     * the part starts. {@code view} is the workspace's.
     */
    default Map<String, String> location() {
        return Map.of();
    }

    /** Goes to a place inside the part, by the parameters {@link #location} gave (or the user typed). */
    default void show(Map<String, String> location) {
    }

}
