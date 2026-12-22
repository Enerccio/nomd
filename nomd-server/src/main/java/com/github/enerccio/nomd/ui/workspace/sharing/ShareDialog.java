package com.github.enerccio.nomd.ui.workspace.sharing;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.service.FoodShareService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextArea;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;

/**
 * Offers a food or a recipe of the user's, or entries of their diary as a meal, to another user, by their login (those
 * shared with before are picked). A food shows whom it was offered to, with Send update for those who have it.
 */
@Configurable(preConstruction = true)
public class ShareDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private FoodShareService shareService;

    private final Food food;
    private final List<DiaryEntry> entries;
    private final ComboBox<FoodShareService.Person> to = new ComboBox<>();
    private final TextArea message = new TextArea();
    private final Div shared = new Div();
    private final Button offer = new Button();

    /** Shares the user's own food (stored). */
    public ShareDialog(Food food) {
        this(food, null, food.displayName(null));
    }

    /** Shares diary entries as a meal. */
    public ShareDialog(List<DiaryEntry> entries) {
        this(null, entries, null);
    }

    private ShareDialog(Food food, List<DiaryEntry> entries, String title) {
        this.food = food;
        this.entries = entries;
        setHeaderTitle(title == null ? loc.getValue(NM_L.LABEL_SHARE_WITH_USER) : title);
        addClassName(NomdCssStyles.DIARY_DIALOG);
        add(new Paragraph(loc.getValue(food == null ? NM_L.MSG_SHARE_MEAL_HINT : NM_L.MSG_SHARE_HINT)));
        shared.addClassName(NomdCssStyles.SHARE_LIST);
        to.setLabel(loc.getValue(NM_L.LABEL_SHARE_WITH));
        to.setHelperText(loc.getValue(NM_L.MSG_SHARE_LOGIN_HINT));
        to.setItemLabelGenerator(ShareDialog::label);
        // somebody new: the login as typed
        to.setAllowCustomValue(true);
        to.addCustomValueSetListener(e -> to.setValue(new FoodShareService.Person(e.getDetail().strip(), e.getDetail().strip())));
        to.addValueChangeListener(e -> {
            to.setInvalid(false);
            offer.setEnabled(e.getValue() != null);
        });
        to.setWidthFull();
        message.setLabel(loc.getValue(NM_L.LABEL_SHARE_MESSAGE));
        message.setWidthFull();
        add(shared, to, message);
        offer.setText(loc.getValue(NM_L.LABEL_OFFER));
        offer.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        offer.setEnabled(false);
        offer.addClickListener(e -> offer(to.getValue().login()));
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), offer);
        load();
        to.focus();
    }

    private static String label(FoodShareService.Person person) {
        return person.name().equals(person.login()) ? person.login() : person.name() + " (" + person.login() + ")";
    }

    private void load() {
        try {
            to.setItems(shareService.people());
            shared.removeAll();
            for (FoodShare share : food == null ? List.<FoodShare>of() : shareService.sentOf(food)) {
                shared.add(row(share));
            }
            shared.setVisible(shared.getComponentCount() > 0);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Div row(FoodShare share) throws Exception {
        FoodShareService.Person person = FoodShareService.Person.of(share.getRecipient());
        Span name = new Span(label(person));
        String state = loc.getValue(share.getStatus().getLabel());
        if (shareService.isChanged(share)) {
            state += " · " + loc.getValue(NM_L.MSG_CHANGED_SINCE_SHARED);
        }
        Span status = new Span(state);
        status.addClassName(NomdCssStyles.SHARE_NOTE);
        Div text = new Div(name, status);
        text.addClassName(NomdCssStyles.SHARE_TEXT);
        Button update = new Button(loc.getValue(NM_L.LABEL_SEND_UPDATE), e -> offer(person.login()));
        update.addThemeVariants(ButtonVariant.LUMO_SMALL);
        update.setDisableOnClick(true);
        Div row = new Div(text, update);
        row.addClassName(NomdCssStyles.SHARE_ROW);
        return row;
    }

    private void offer(String login) {
        try {
            FoodShare share = food != null ? shareService.offer(food, login, message.getValue())
                    : shareService.offerMeal(entries, null, login, message.getValue());
            close();
            Notification.success(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_SHARE_SENT),
                    FoodShareService.Person.of(share.getRecipient()).name()));
        } catch (FoodShareService.NoSuchUserException e) {
            to.setErrorMessage(loc.getValue(NM_L.ERROR_NO_SUCH_USER));
            to.setInvalid(true);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: offers to the login as typed. */
    public void offerForTest(String login, String text) {
        message.setValue(text);
        to.setValue(new FoodShareService.Person(login, login));
        offer(login);
    }

    /** For tests: whether the login was refused. */
    public boolean isRefusedForTest() {
        return to.isInvalid();
    }
}
