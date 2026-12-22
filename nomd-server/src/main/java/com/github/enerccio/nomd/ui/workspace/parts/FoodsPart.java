package com.github.enerccio.nomd.ui.workspace.parts;

import java.util.Arrays;
import java.util.LinkedHashMap;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.TabDock;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.nomd.ui.workspace.foods.FoodListView;
import com.github.enerccio.nomd.ui.workspace.foods.FoodSection;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.vaadin.flow.component.Component;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Recipes, custom foods and the food database: one dock whose tabs are the sections, each in a column of its own.
 * Picking a section shows it alone (the others are minimized, keeping what they show); opening one beside shows it next
 * to those on screen. A section on screen with others has the dock's button that minimizes it, the last one has none.
 * The workspace's navigation stands for the dock's bar of minimized tabs, which is hidden.
 */
@Configurable
@Extendable
public class FoodsPart implements WorkspaceComponent {

    @Autowired
    private Localization loc;

    private final Workspace workspace;
    private final Map<FoodSection, FoodListView> views = new EnumMap<>(FoodSection.class);
    private static final String FOOD = "food";
    private static final String LIST = "list";

    private TabDock dock;
    private Runnable onChange;
    private boolean adjusting;

    public FoodsPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "columns", type = JsonArray.class),
                    @APILocals(name = "minimized", type = JsonArray.class),
                    @APILocals(name = "section", type = FoodSection.class),
                    @APILocals(name = "tabs", type = JsonArray.class),
                    @APILocals(name = "group", type = JsonObject.class),
                    @APILocals(name = "groups", type = JsonArray.class),
                    @APILocals(name = "column", type = JsonObject.class),
                    @APILocals(name = "layout", type = JsonObject.class),
                    @APILocals(name = "view", type = FoodListView.class)})
    @Override
    public Component create() throws Exception {
        dock = new TabDock();
        dock.addClassName(NomdCssStyles.FOOD_SECTIONS);
        dock.setSizeFull();
        dock.setMinimizedBarVisible(false);
        // a column for each section, so that one opened beside another is next to it
        JsonArray columns = new JsonArray();
        JsonArray minimized = new JsonArray();
        for (FoodSection section : FoodSection.values()) {
            JsonArray tabs = new JsonArray();
            tabs.add(section.getId());
            JsonObject group = new JsonObject();
            group.add("tabs", tabs);
            JsonArray groups = new JsonArray();
            groups.add(group);
            JsonObject column = new JsonObject();
            column.add("groups", groups);
            columns.add(column);
            if (section != FoodSection.values()[0]) {
                minimized.add(section.getId());
            }
        }
        JsonObject layout = new JsonObject();
        layout.add("columns", columns);
        layout.add("minimized", minimized);
        dock.setLayout(layout);
        for (FoodSection section : FoodSection.values()) {
            FoodListView view = new FoodListView(section);
            view.setSectionOnScreen(other -> isShown(other) ? views.get(other) : null);
            views.put(section, view);
            dock.add(section.getId(), loc.getValue(section.getLabel()), view.create());
        }
        dock.setOnLayoutChange(this::changed);
        fixMinimizable();
        return dock;
    }

    /** Called when the sections on screen change (the user minimized one, or one was shown). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** Shows the section alone: the others are minimized and keep what they show. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "section", type = FoodSection.class)},
            locals = {@APILocals(name = "other", type = FoodSection.class)})
    public void showOnly(FoodSection section) {
        adjusting = true;
        try {
            allMinimizable();
            dock.restore(section.getId());
            for (FoodSection other : FoodSection.values()) {
                if (other != section) {
                    dock.minimize(other.getId());
                }
            }
            dock.select(section.getId());
        } finally {
            adjusting = false;
        }
        changed();
    }

    /** Shows the section beside those on screen. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "section", type = FoodSection.class)})
    public void openBeside(FoodSection section) {
        adjusting = true;
        try {
            allMinimizable();
            dock.restore(section.getId());
            dock.select(section.getId());
        } finally {
            adjusting = false;
        }
        changed();
    }

    /**
     * Shows the food on its page in its section; a section with a food changed and not saved keeps it (the user is
     * told).
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "food", type = Food.class)},
            locals = {@APILocals(name = "section", type = FoodSection.class),
                    @APILocals(name = "view", type = FoodListView.class)})
    public void open(Food food) {
        FoodSection section = FoodSection.of(food);
        FoodListView view = views.get(section);
        if (view == null) {
            return;
        }
        if (view.hasUnsavedFood()) {
            Notification.warning(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SECTION_HAS_UNSAVED),
                    loc.getValue(section.getLabel())));
            return;
        }
        view.open(food);
    }

    /** Whether the section is on screen (not minimized). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class),
            parameters = {@APIParameter(name = "section", type = FoodSection.class)})
    public boolean isShown(FoodSection section) {
        return dock != null && !dock.isMinimized(section.getId());
    }

    /** The sections on screen, in their order. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class),
            locals = {@APILocals(name = "shown", type = List.class),
                    @APILocals(name = "section", type = FoodSection.class)})
    public List<FoodSection> getShown() {
        List<FoodSection> shown = new ArrayList<>();
        for (FoodSection section : FoodSection.values()) {
            if (isShown(section)) {
                shown.add(section);
            }
        }
        return shown;
    }

    /** The dock itself, which the workspace moves under the section the user picked. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class))
    public Component getComponent() {
        return dock;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "shown", type = List.class)})
    private void changed() {
        if (adjusting) {
            return;
        }
        fixMinimizable();
        // a sheet left without its selected tab shows (and enables) none: show the first section on screen
        List<FoodSection> shown = getShown();
        if (!shown.isEmpty() && (dock.getCurrentId() == null || dock.isMinimized(dock.getCurrentId()))) {
            adjusting = true;
            try {
                dock.select(shown.get(0).getId());
            } finally {
                adjusting = false;
            }
        }
        if (onChange != null) {
            onChange.run();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "section", type = FoodSection.class)})
    private void allMinimizable() {
        for (FoodSection section : FoodSection.values()) {
            dock.setMinimizable(section.getId(), true);
        }
    }

    /** The last section on screen has no minimize button, so something is always shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "shown", type = List.class),
                    @APILocals(name = "section", type = FoodSection.class)})
    private void fixMinimizable() {
        boolean before = adjusting;
        adjusting = true;
        try {
            List<FoodSection> shown = getShown();
            for (FoodSection section : FoodSection.values()) {
                dock.setMinimizable(section.getId(), shown.size() > 1 || !shown.contains(section));
            }
        } finally {
            adjusting = before;
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "view", type = FoodListView.class)})
    @Override
    public void refresh() throws Exception {
        for (FoodListView view : views.values()) {
            view.refresh();
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabSwitched() throws Exception {
        refresh();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabClosed() throws Exception {
    }

    /** What the section shows ({@code food}), and each section beside it under its id. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Map.class),
            parameters = {@APIParameter(name = "section", type = FoodSection.class)},
            locals = {@APILocals(name = "place", type = Map.class),
                      @APILocals(name = "shown", type = FoodSection.class),
                      @APILocals(name = "food", type = String.class)})
    public Map<String, String> location(FoodSection section) {
        Map<String, String> place = new LinkedHashMap<>();
        for (FoodSection shown : getShown()) {
            String food = views.get(shown).getAddress();
            if (shown != section) {
                place.put(shown.getId(), food == null ? LIST : food);
            } else if (food != null) {
                place.put(FOOD, food);
            }
        }
        return place;
    }

    /** Runs {@code then} once no food with unsaved changes stands in the way of the place, see {@link #show}. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "section", type = FoodSection.class),
                          @APIParameter(name = "location", type = Map.class),
                          @APIParameter(name = "then", type = Runnable.class)},
            locals = {@APILocals(name = "next", type = Runnable.class),
                      @APILocals(name = "other", type = FoodSection.class),
                      @APILocals(name = "view", type = FoodListView.class),
                      @APILocals(name = "food", type = String.class),
                      @APILocals(name = "after", type = Runnable.class)})
    public void leave(FoodSection section, Map<String, String> location, Runnable then) {
        Runnable next = then;
        for (FoodSection other : FoodSection.values()) {
            if (other == section || location.containsKey(other.getId())) {
                FoodListView view = views.get(other);
                String food = foodOf(other, section, location);
                Runnable after = next;
                next = () -> view.leaveFor(food, after);
            }
        }
        next.run();
    }

    /** Shows the section, with the sections beside it, each with its food or its list. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "section", type = FoodSection.class),
                          @APIParameter(name = "location", type = Map.class)},
            locals = {@APILocals(name = "wanted", type = List.class),
                      @APILocals(name = "other", type = FoodSection.class)})
    public void show(FoodSection section, Map<String, String> location) {
        List<FoodSection> wanted = Arrays.stream(FoodSection.values())
                .filter(other -> other == section || location.containsKey(other.getId())).toList();
        if (!getShown().equals(wanted)) {
            showOnly(section);
            for (FoodSection other : wanted) {
                if (other != section) {
                    openBeside(other);
                }
            }
        }
        for (FoodSection other : wanted) {
            views.get(other).show(foodOf(other, section, location));
        }
    }

    /** The food a section shows in the place, {@code null} for its list. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "of", type = FoodSection.class),
                          @APIParameter(name = "section", type = FoodSection.class),
                          @APIParameter(name = "location", type = Map.class)},
            locals = {@APILocals(name = "food", type = String.class)})
    private String foodOf(FoodSection of, FoodSection section, Map<String, String> location) {
        String food = location.get(of == section ? FOOD : of.getId());
        return LIST.equals(food) ? null : food;
    }

}
