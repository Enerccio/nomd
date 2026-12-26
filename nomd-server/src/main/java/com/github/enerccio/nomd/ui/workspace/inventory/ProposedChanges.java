package com.github.enerccio.nomd.ui.workspace.inventory;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.StockProposal;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The changes of the inventory the language model proposes in a chat, each to be left out by its check box: nothing is
 * done until the user confirms them. Hidden while there are none. A change the model proposes again (of the same lot, or
 * the same food added) takes the place of the earlier one.
 */
@Configurable(preConstruction = true)
public class ProposedChanges extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private StockAdvisorService advisorService;

    private final Map<StockProposal, Checkbox> changes = new LinkedHashMap<>();
    private final Div rows = new Div();

    public ProposedChanges() {
        addClassName(NomdCssStyles.STOCK_PROPOSALS);
        Span title = new Span(loc.getValue(NM_L.LABEL_PROPOSED_CHANGES));
        title.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        rows.addClassName(NomdCssStyles.STOCK_ROWS);
        Button confirm = new Button(loc.getValue(NM_L.LABEL_CONFIRM_PRODUCT), e -> confirm());
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        Button discard = new Button(loc.getValue(NM_L.LABEL_DISCARD), e -> clear());
        discard.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div buttons = new Div(confirm, discard);
        buttons.addClassName(NomdCssStyles.STOCK_PUT);
        add(title, rows, buttons);
        setVisible(false);
    }

    /** Shows the changes an answer proposes besides those that wait. */
    public void propose(List<StockProposal> proposals) {
        changes.keySet().removeIf(earlier -> proposals.stream().anyMatch(proposal -> proposal.replaces(earlier)));
        for (StockProposal proposal : proposals) {
            Checkbox box = new Checkbox(StockTexts.proposal(loc, proposal), true);
            changes.put(proposal, box);
        }
        show();
    }

    public void clear() {
        changes.clear();
        show();
    }

    private void show() {
        rows.removeAll();
        rows.add(new ArrayList<>(changes.values()));
        setVisible(!changes.isEmpty());
    }

    private void confirm() {
        List<StockProposal> wanted = changes.entrySet().stream().filter(change -> change.getValue().getValue())
                .map(Map.Entry::getKey).toList();
        try {
            if (!wanted.isEmpty()) {
                advisorService.apply(wanted);
                Notification.success(loc.getValue(NM_L.MSG_INVENTORY_CHANGED));
            }
            clear();
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: the lines shown. */
    public List<String> linesForTest() {
        return changes.values().stream().map(Checkbox::getLabel).toList();
    }

    /** For tests: confirms what is ticked. */
    public void confirmForTest() {
        confirm();
    }
}
