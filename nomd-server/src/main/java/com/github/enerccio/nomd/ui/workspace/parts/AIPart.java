package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.nomd.loc.NM_L;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.UIConstants;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.model.impl.Usage;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.UsageService;
import com.github.enerccio.llm.commons.domain.traits.APILocals;
import com.github.enerccio.llm.commons.domain.traits.APIParameter;
import com.github.enerccio.llm.commons.domain.traits.APIReturn;
import com.github.enerccio.llm.commons.domain.traits.Extendable;
import com.github.enerccio.llm.commons.domain.traits.PublicAPI;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.*;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.text.NumberFormat;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Configurable
@Extendable
public class AIPart implements WorkspaceComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private AIService aiService;

    @Autowired
    private UsageService usageService;

    @Autowired
    private User currentUser;

    private final Workspace workspace;
    private Grid<AI> grid;
    private Button addModelButton;
    private final Map<Long, Usage> usages = new HashMap<>();
    private boolean administrator;
    private boolean canCreate;
    private VerticalLayout mainLayout;

    public AIPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String getName() {
        return loc.getValue(NM_L.LABEL_MODELS);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "headerLayout", type = HorizontalLayout.class),
                    @APILocals(name = "titleSpan", type = Span.class),
                    @APILocals(name = "addModelButton", type = Button.class),
                    @APILocals(name = "usagePerUserButton", type = Button.class)})
    @Override
    public Component create() throws Exception {
        mainLayout = new VerticalLayout();
        mainLayout.setSizeFull();
        mainLayout.setPadding(true);
        mainLayout.setSpacing(true);

        HorizontalLayout headerLayout = new HorizontalLayout();
        headerLayout.setWidthFull();
        headerLayout.setAlignItems(FlexComponent.Alignment.CENTER);

        Span titleSpan = new Span(loc.getValue(NM_L.LABEL_MODELS));
        titleSpan.addClassName(CssStyles.SECTION_TITLE);

        Button addModelButton = new Button(loc.getValue(NM_L.LABEL_ADD_MODEL), event -> {
            AIDialog dialog = new AIDialog();
            dialog.setOnSave(this::refreshGrid);
            dialog.create();
            dialog.open();
        });
        addModelButton.setThemeName("primary");
        this.addModelButton = addModelButton;

        // usage of everybody, only for administrators
        Button usagePerUserButton = new Button(loc.getValue(L.LABEL_USAGE_PER_USER), Solid.CHART_BAR.create(),
                event -> UsageDialog.show());
        usagePerUserButton.setVisible(aiService.isAdministrator());

        headerLayout.add(titleSpan, usagePerUserButton, addModelButton);
        headerLayout.setFlexGrow(1, titleSpan);
        headerLayout.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);

        grid = new Grid<>(AI.class, false);
        grid.setSizeFull();

        grid.addColumn(ai -> loc.getValue(loc.getAIType(ai.getAiType())))
                .setHeader(loc.getValue(L.LABEL_TYPE))
                .setFlexGrow(1);

        grid.addColumn(AI::getName)
                .setHeader(loc.getValue(L.LABEL_NAME))
                .setFlexGrow(1);

        grid.addColumn(ai -> loc.getValue(ai.isShared() ? L.LABEL_YES : L.LABEL_NO))
                .setHeader(loc.getValue(NM_L.LABEL_SHARED))
                .setFlexGrow(0)
                .setWidth(UIConstants.TOOL_COLUMN_SIZE_LARGE);

        grid.addColumn(ai -> formatTokens(usages.get(ai.getId()) == null ? 0 : usages.get(ai.getId()).getPrefillTokens()))
                .setHeader(loc.getValue(L.LABEL_TOKENS_SENT))
                .setFlexGrow(0)
                .setWidth(UIConstants.NUMBER_COLUMN_SIZE);

        grid.addColumn(ai -> formatTokens(usages.get(ai.getId()) == null ? 0 : usages.get(ai.getId()).getGeneratedTokens()))
                .setHeader(loc.getValue(L.LABEL_TOKENS_GENERATED))
                .setFlexGrow(0)
                .setWidth(UIConstants.NUMBER_COLUMN_SIZE);

        grid.addComponentColumn(ai -> {
            HorizontalLayout actions = new HorizontalLayout();
            actions.setSpacing(true);

            Button editButton = new Button(Solid.PEN.create(), event -> {
                AIDialog dialog = new AIDialog(ai);
                dialog.setOnSave(this::refreshGrid);
                dialog.create();
                dialog.open();
            });

            Button cloneButton = new Button(Solid.CLONE.create(), event -> cloneProvider(ai));
            cloneButton.setTooltipText(loc.getValue(NM_L.LABEL_CLONE_PROVIDER));

            Button deleteButton = new Button(Solid.TRASH.create(), event ->
                    ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), () -> {
                        try {
                            aiService.delete(ai, false);
                            refreshGrid();
                        } catch (Exception e) {
                            UIUtils.internalServerError(loc, e);
                        }
                    }));
            deleteButton.setThemeName("error tertiary");

            // what the user used of a shared AI and what they are limited to
            Button infoButton = new Button(Solid.INFO_CIRCLE.create(), event -> AILimitInfoDialog.show(ai));
            infoButton.setTooltipText(loc.getValue(L.LABEL_YOUR_LIMITS));
            infoButton.setVisible(ai.isShared());

            // the limits of the users of a shared AI
            Button limitsButton = new Button(Solid.USER_LOCK.create(), event -> AILimitsDialog.show(ai));
            limitsButton.setTooltipText(loc.getValue(L.LABEL_LIMITS));

            // AIs shared by somebody else can be used, not seen or changed
            boolean own = aiService.isOwnedByCurrentUser(ai);
            editButton.setVisible(own);
            deleteButton.setVisible(own);
            cloneButton.setVisible(own && canCreate);
            limitsButton.setVisible(own && ai.isShared() && administrator);

            actions.add(infoButton, limitsButton, editButton, cloneButton, deleteButton);
            return actions;
        }).setHeader("").setFlexGrow(0).setWidth(UIConstants.TOOL_COLUMN_SIZE_FIVE); // info, limits, edit, clone, delete

        mainLayout.add(headerLayout, grid);
        mainLayout.setFlexGrow(1, grid);

        refreshGrid();

        return mainLayout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void refresh() throws Exception {
        refreshGrid();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "connections", type = List.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void refreshGrid() {
        if (grid == null) {
            return;
        }
        try {
            List<AI> connections = aiService.findAllForUser();
            connections.sort(Comparator.comparing(AI::getName));
            administrator = aiService.isAdministrator();
            usages.clear();
            usageService.findAllForUser().forEach(usage -> usages.put(usage.getAi().getId(), usage));
            canCreate = aiService.canCreate();
            addModelButton.setVisible(canCreate);
            grid.setItems(connections);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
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

    private static String formatTokens(long tokens) {
        return NumberFormat.getIntegerInstance().format(tokens);
    }

    /** A copy of the provider under a new name: its API key too, which the provider's site often won't show a second time. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ai", type = AI.class)})
    private void cloneProvider(AI ai) {
        new TextInputDialog.Builder(loc.getValue(NM_L.LABEL_CLONE_PROVIDER), name -> {
            try {
                aiService.cloneAI(ai, name);
                refreshGrid();
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        })
                .showCancel(true)
                .messageRequired()
                .inputMessageLabel(loc.getValue(L.LABEL_NAME))
                .initialValue(ai.getName() + " (" + loc.getValue(L.LABEL_COPY) + ")")
                .build()
                .open();
    }
}
