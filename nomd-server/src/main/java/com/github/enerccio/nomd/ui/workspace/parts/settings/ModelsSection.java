package com.github.enerccio.nomd.ui.workspace.parts.settings;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.WebSearchService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The user's language models (Settings → Language models): the default one, the one that searches the web, and one for
 * each thing the user asks a model for ({@link AssistantTask}); an empty one is the default model.
 */
@Configurable
@Extendable
public class ModelsSection {

    @Autowired
    private Localization loc;

    @Autowired
    private AIService aiService;

    @Autowired
    private WebSearchService webSearchService;

    private ComboBox<AI> defaultModelCombo;
    /** The model that looks things up on the web; shown only to a user who may use the web. */
    private ComboBox<AI> webSearchModelCombo;
    private final Map<AssistantTask, ComboBox<AI>> taskCombos = new EnumMap<>(AssistantTask.class);

    private Runnable onChange;

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "general", type = FormLayout.class),
                    @APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "tasks", type = FormLayout.class),
                    @APILocals(name = "task", type = AssistantTask.class),
                    @APILocals(name = "combo", type = ComboBox.class),
                    @APILocals(name = "layout", type = Div.class)})
    public Component create() {
        defaultModelCombo = combo(NM_L.LABEL_DEFAULT_MODEL);
        defaultModelCombo.addValueChangeListener(e -> showDefault());
        webSearchModelCombo = combo(NM_L.LABEL_WEB_SEARCH_MODEL);
        webSearchModelCombo.setHelperText(loc.getValue(NM_L.MSG_WEB_SEARCH_MODEL_HINT));
        FormLayout general = new FormLayout(defaultModelCombo, webSearchModelCombo);
        general.setWidthFull();

        Span hint = new Span(loc.getValue(NM_L.MSG_TASK_MODELS_HINT));
        hint.addClassName(NomdCssStyles.PROFILE_HINT);
        FormLayout tasks = new FormLayout();
        tasks.setWidthFull();
        for (AssistantTask task : AssistantTask.values()) {
            ComboBox<AI> combo = combo(task.getLabel());
            taskCombos.put(task, combo);
            tasks.add(combo);
        }
        Div layout = new Div(general, hint, tasks);
        layout.addClassName(NomdCssStyles.SETTINGS_GENERAL);
        return layout;
    }

    /** Called after the user changed a model. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "onChange", type = Runnable.class)})
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = ComboBox.class),
            parameters = {@APIParameter(name = "label", type = NM_L.class)},
            locals = {@APILocals(name = "combo", type = ComboBox.class)})
    private ComboBox<AI> combo(NM_L label) {
        ComboBox<AI> combo = new ComboBox<>(loc.getValue(label));
        combo.setWidthFull();
        combo.setItemLabelGenerator(AI::getName);
        combo.setClearButtonVisible(true);
        combo.addValueChangeListener(e -> {
            if (onChange != null) {
                onChange.run();
            }
        });
        return combo;
    }

    /** An empty model of a task says which one answers instead. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "text", type = String.class)})
    private void showDefault() {
        AI ai = defaultModelCombo.getValue();
        String text = ai == null ? loc.getValue(NM_L.LABEL_DEFAULT_MODEL)
                : loc.getValue(NM_L.LABEL_DEFAULT_MODEL) + ": " + ai.getName();
        taskCombos.values().forEach(combo -> combo.setPlaceholder(text));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "setting", type = UserSetting.class)},
            locals = {@APILocals(name = "models", type = List.class)})
    public void load(UserSetting setting) throws Exception {
        List<AI> models = aiService.findAllForUser().stream().filter(ai -> !ai.isDeleted()).toList();
        fill(defaultModelCombo, models, setting.getDefaultModel());
        fill(webSearchModelCombo, models, setting.getWebSearchAiId());
        webSearchModelCombo.setVisible(webSearchService.allowed());
        taskCombos.forEach((task, combo) -> fill(combo, models, setting.getTaskModel(task)));
        showDefault();
    }

    private static void fill(ComboBox<AI> combo, List<AI> models, Long id) {
        combo.setItems(models);
        combo.setValue(models.stream().filter(ai -> ai.getId().equals(id)).findFirst().orElse(null));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "setting", type = UserSetting.class)})
    public void apply(UserSetting setting) {
        setting.setDefaultModel(id(defaultModelCombo));
        setting.setWebSearchAiId(id(webSearchModelCombo));
        taskCombos.forEach((task, combo) -> setting.setTaskModel(task, id(combo)));
    }

    private static Long id(ComboBox<AI> combo) {
        return combo.getValue() == null ? null : combo.getValue().getId();
    }
}
