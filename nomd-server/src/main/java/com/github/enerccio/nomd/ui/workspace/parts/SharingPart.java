package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.ShareStatus;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.FoodShareService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.nomd.ui.workspace.sharing.OfferDialog;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;

/**
 * What the users of the server share: the foods, recipes and meals offered to the user, to look at and accept, and
 * those they offered, with what became of them and Send update for a food somebody has.
 */
@Configurable(preConstruction = true)
public class SharingPart implements WorkspaceComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodShareService shareService;

    @Autowired
    private FoodService foodService;

    private final Span badge = new Span();
    private final Div received = new Div();
    private final Div sent = new Div();

    /** How many offers wait, for the part's tab; hidden for none. */
    public Component getBadge() {
        return badge;
    }

    @Override
    public Component create() throws Exception {
        badge.getElement().getThemeList().add("badge pill small primary");
        Span hint = new Span(loc.getValue(NM_L.MSG_SHARING_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        received.addClassName(NomdCssStyles.SHARE_LIST);
        sent.addClassName(NomdCssStyles.SHARE_LIST);
        Div layout = new Div(hint, title(NM_L.LABEL_OFFERED_TO_YOU), received, title(NM_L.LABEL_SHARED_BY_YOU), sent);
        layout.addClassNames(NomdCssStyles.SHARING_PART, CssStyles.OVERFLOW_AUTO);
        refresh();
        return layout;
    }

    private Span title(NM_L label) {
        Span title = new Span(loc.getValue(label));
        title.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        return title;
    }

    @Override
    public void refresh() throws Exception {
        List<FoodShare> offers = shareService.received();
        badge.setText(String.valueOf(offers.size()));
        badge.setVisible(!offers.isEmpty());
        received.removeAll();
        for (FoodShare share : offers) {
            received.add(offer(share));
        }
        if (offers.isEmpty()) {
            received.add(note(loc.getValue(NM_L.MSG_NOTHING_OFFERED)));
        }
        sent.removeAll();
        for (FoodShare share : shareService.sent()) {
            sent.add(sent(share));
        }
        if (sent.getComponentCount() == 0) {
            sent.add(note(loc.getValue(NM_L.MSG_NOTHING_SHARED)));
        }
    }

    private void reload() {
        try {
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private static Span note(String text) {
        Span note = new Span(text);
        note.addClassName(NomdCssStyles.SHARE_NOTE);
        return note;
    }

    private String date(Long millis) {
        return millis == null ? "" : DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale())
                .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    private Div row(FoodShare share, String about, Button... buttons) {
        Div text = new Div(new Span(share.getName()), note(about));
        if (share.getMessage() != null) {
            Span message = note(share.getMessage());
            message.addClassName(NomdCssStyles.SHARE_MESSAGE);
            text.add(message);
        }
        text.addClassName(NomdCssStyles.SHARE_TEXT);
        Div row = new Div(text);
        row.add(buttons);
        row.addClassName(NomdCssStyles.SHARE_ROW);
        return row;
    }

    private Div offer(FoodShare share) {
        List<String> about = new ArrayList<>(List.of(loc.getValue(share.getKind().getLabel())));
        if (share.isUpdate()) {
            about.add(loc.getValue(NM_L.LABEL_SHARE_UPDATE));
        }
        about.add(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_OFFER_FROM),
                FoodShareService.Person.of(share.getOwner()).name()));
        about.add(date(share.getSentAt()));
        Button look = new Button(loc.getValue(NM_L.LABEL_LOOK_AT_OFFER), e -> look(share));
        look.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_PRIMARY);
        Button decline = small(NM_L.LABEL_DECLINE, () -> shareService.decline(share));
        return row(share, String.join(" · ", about), look, decline);
    }

    private void look(FoodShare share) {
        try {
            if (shareService.findReceived(share.getUuid()) == null) {
                // answered on another device, or taken back meanwhile
                Notification.warning(loc.getValue(NM_L.ERROR_OFFER_GONE));
                refresh();
                return;
            }
            new OfferDialog(share, this::reload).open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private interface Work {
        void run() throws Exception;
    }

    private Button small(LocalizationKey label, Work work) {
        Button button = new Button(loc.getValue(label), e -> {
            try {
                work.run();
            } catch (IllegalArgumentException ex) {
                Notification.warning(loc.getValue(NM_L.ERROR_OFFER_GONE));
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
            reload();
        });
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        button.setDisableOnClick(true);
        return button;
    }

    private Div sent(FoodShare share) throws Exception {
        List<String> about = new ArrayList<>(List.of(loc.getValue(share.getKind().getLabel()), String.format(loc.getLocale(),
                loc.getValue(NM_L.MSG_OFFER_TO), FoodShareService.Person.of(share.getRecipient()).name()),
                loc.getValue(share.getStatus().getLabel())
                        + " " + date(share.getAnsweredAt() == null ? share.getSentAt() : share.getAnsweredAt())));
        List<Button> buttons = new ArrayList<>();
        Food food = share.getSourceUuid() == null ? null : foodService.findForUser(share.getSourceUuid());
        if (food != null && !food.isDeleted()) {
            boolean changed = shareService.isChanged(share);
            if (changed) {
                about.add(loc.getValue(NM_L.MSG_CHANGED_SINCE_SHARED));
            }
            if (changed || share.getStatus() == ShareStatus.DECLINED) {
                String login = share.getRecipient().getLogin();
                buttons.add(small(share.getStatus() == ShareStatus.DECLINED ? NM_L.LABEL_OFFER : NM_L.LABEL_SEND_UPDATE,
                        () -> shareService.offer(food, login, null)));
            }
        }
        buttons.add(small(share.isPending() ? NM_L.LABEL_WITHDRAW : L.LABEL_REMOVE,
                () -> shareService.withdraw(share)));
        return row(share, String.join(" · ", about), buttons.toArray(new Button[0]));
    }

    @Override
    public void onTabSwitched() throws Exception {
        refresh();
    }

    @Override
    public void onTabClosed() {
    }
}
