package com.github.enerccio.nomd.ui.workspace.parts.settings;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.UIConstants;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.nomd.domain.collections.DeliveryStatus;
import com.github.enerccio.nomd.domain.collections.WebhookEvent;
import com.github.enerccio.nomd.domain.model.impl.Webhook;
import com.github.enerccio.nomd.domain.model.impl.WebhookDelivery;
import com.github.enerccio.nomd.domain.service.WebhookService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.checkbox.CheckboxGroupVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.text.DateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The user's webhooks in the settings (a tab of its own): the list, a new one (its secret shown once), changing one, a new
 * secret, the test, deleting, and the latest deliveries of the selected one. Stored at once, not by the settings' Save. A
 * user without the permission sees why.
 */
@Configurable
public class WebhooksView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(WebhooksView.class);
    private static final int DELIVERIES = 50;

    @Autowired
    private WebhookService webhookService;

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    private final Grid<Webhook> grid = new Grid<>(Webhook.class, false);
    private final Grid<WebhookDelivery> deliveries = new Grid<>(WebhookDelivery.class, false);
    private final Span deliveriesTitle = new Span();
    private boolean built;

    public WebhooksView() {
        setSizeFull();
        setPadding(false);
        addClassName(NomdCssStyles.WEBHOOKS);
        // the texts need the injected localization, there only after the constructor
        addAttachListener(e -> {
            if (!built) {
                built = true;
                build();
            }
            refresh();
        });
    }

    private void build() {
        add(new Span(loc.getValue(NM_L.MSG_WEBHOOKS_HINT)));
        if (!mayUse()) {
            add(new Span(loc.getValue(NM_L.MSG_WEBHOOKS_NOT_ALLOWED)));
            return;
        }
        add(new Button(loc.getValue(NM_L.LABEL_ADD_WEBHOOK), Solid.PLUS.create(), e -> openDialog(null)));

        grid.setWidthFull();
        grid.setAllRowsVisible(true);
        grid.addColumn(Webhook::getName).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1);
        grid.addColumn(Webhook::getUrl).setHeader(loc.getValue(NM_L.LABEL_WEBHOOK_URL)).setFlexGrow(2);
        grid.addColumn(w -> w.isEnabled() ? "✓" : "").setHeader(loc.getValue(NM_L.LABEL_WEBHOOK_ENABLED))
                .setFlexGrow(0).setWidth(UIConstants.TOOL_COLUMN_SIZE_GIANT);
        grid.addColumn(w -> w.getEvents().stream().map(event -> loc.getValue(event.getLabel())).collect(Collectors.joining(", ")))
                .setHeader(loc.getValue(NM_L.LABEL_WEBHOOK_EVENTS)).setFlexGrow(3);
        grid.addComponentColumn(this::actions).setFlexGrow(0).setAutoWidth(true);
        grid.asSingleSelect().addValueChangeListener(e -> showDeliveries(e.getValue()));
        add(grid);

        HorizontalLayout title = new HorizontalLayout(deliveriesTitle, refreshButton());
        title.setAlignItems(Alignment.CENTER);
        add(title);
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM, loc.getLocale());
        deliveries.setSizeFull();
        deliveries.addColumn(d -> d.getLastAttempt() == null ? format.format(d.getCreation()) : format.format(new Date(d.getLastAttempt())))
                .setHeader(loc.getValue(NM_L.LABEL_DELIVERY_TIME)).setFlexGrow(0).setAutoWidth(true);
        deliveries.addColumn(d -> {
                    WebhookEvent event = WebhookEvent.ofCode(d.getType());
                    return event == null ? d.getType() : loc.getValue(event.getLabel());
                })
                .setHeader(loc.getValue(NM_L.LABEL_DELIVERY_EVENT)).setFlexGrow(1);
        deliveries.addColumn(d -> loc.getValue(d.getStatus().getLabel()))
                .setHeader(loc.getValue(L.LABEL_STATUS)).setFlexGrow(0).setAutoWidth(true);
        deliveries.addColumn(d -> d.getStatusCode() == null ? "" : d.getStatusCode().toString())
                .setHeader(loc.getValue(NM_L.LABEL_DELIVERY_CODE)).setFlexGrow(0).setAutoWidth(true);
        deliveries.addColumn(WebhookDelivery::getAttempts)
                .setHeader(loc.getValue(NM_L.LABEL_DELIVERY_ATTEMPTS)).setFlexGrow(0).setAutoWidth(true);
        deliveries.addColumn(d -> d.getStatus() == DeliveryStatus.DELIVERED || d.getError() == null ? "" : d.getError())
                .setHeader(loc.getValue(NM_L.LABEL_DELIVERY_ERROR)).setFlexGrow(2);
        add(deliveries);
        setFlexGrow(1, deliveries);
    }

    private Button refreshButton() {
        Button refresh = new Button(Solid.ARROWS_ROTATE.create(), e -> showDeliveries(grid.asSingleSelect().getValue()));
        refresh.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        refresh.setTooltipText(loc.getValue(L.LABEL_REFRESH));
        refresh.setAriaLabel(loc.getValue(L.LABEL_REFRESH));
        return refresh;
    }

    private HorizontalLayout actions(Webhook webhook) {
        Button test = icon(Solid.PAPER_PLANE, NM_L.LABEL_SEND_TEST, () -> sendTest(webhook));
        Button edit = icon(Solid.PEN, null, () -> openDialog(webhook));
        edit.setTooltipText(loc.getValue(L.LABEL_EDIT));
        edit.setAriaLabel(loc.getValue(L.LABEL_EDIT));
        Button secret = icon(Solid.KEY, NM_L.LABEL_NEW_SECRET, () -> confirmNewSecret(webhook));
        Button delete = icon(Solid.TRASH, null, () -> confirmDelete(webhook));
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR);
        delete.setTooltipText(loc.getValue(L.LABEL_DELETE));
        delete.setAriaLabel(loc.getValue(L.LABEL_DELETE));
        HorizontalLayout layout = new HorizontalLayout(test, edit, secret, delete);
        layout.setSpacing(false);
        return layout;
    }

    private Button icon(Solid icon, NM_L label, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        if (label != null) {
            button.setTooltipText(loc.getValue(label));
            button.setAriaLabel(loc.getValue(label));
        }
        return button;
    }

    /** Loads the webhooks again, keeping the selected one. */
    public void refresh() {
        if (!built || grid.getParent().isEmpty()) {
            return;
        }
        try {
            Webhook selected = grid.asSingleSelect().getValue();
            List<Webhook> all = webhookService.findAllForUser().stream().filter(w -> !w.isDeleted())
                    .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName())).toList();
            grid.setItems(all);
            Webhook keep = selected == null ? null
                    : all.stream().filter(w -> w.getId().equals(selected.getId())).findFirst().orElse(null);
            if (keep == null && !all.isEmpty()) {
                keep = all.getFirst();
            }
            grid.asSingleSelect().setValue(keep);
            showDeliveries(keep);
        } catch (Exception e) {
            log.error("Cannot load the webhooks", e);
            Notification.error(e.getMessage());
        }
    }

    private void showDeliveries(Webhook webhook) {
        deliveriesTitle.setText(loc.getValue(NM_L.LABEL_RECENT_DELIVERIES) + (webhook == null ? "" : ": " + webhook.getName()));
        try {
            deliveries.setItems(webhook == null ? List.of() : webhookService.recentDeliveries(webhook, DELIVERIES));
        } catch (Exception e) {
            log.error("Cannot load the deliveries", e);
            deliveries.setItems(List.of());
        }
    }

    private void openDialog(Webhook existing) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(existing == null ? loc.getValue(NM_L.LABEL_ADD_WEBHOOK) : existing.getName());
        dialog.setWidth("40em");

        TextField name = new TextField(loc.getValue(L.LABEL_NAME));
        name.setWidthFull();
        name.setRequired(true);
        name.setMaxLength(100);
        TextField url = new TextField(loc.getValue(NM_L.LABEL_WEBHOOK_URL));
        url.setWidthFull();
        url.setRequired(true);
        url.setPlaceholder("https://");
        Checkbox enabled = new Checkbox(loc.getValue(NM_L.LABEL_WEBHOOK_ENABLED));
        CheckboxGroup<WebhookEvent> events = new CheckboxGroup<>(loc.getValue(NM_L.LABEL_WEBHOOK_EVENTS));
        events.addThemeVariants(CheckboxGroupVariant.LUMO_VERTICAL);
        events.setItems(Arrays.stream(WebhookEvent.values()).filter(e -> e != WebhookEvent.PING).toList());
        events.setItemLabelGenerator(event -> loc.getValue(event.getLabel()) + " (" + event.getCode() + ")");
        IntegerField targetsHour = hourField(NM_L.LABEL_TARGETS_HOUR);
        IntegerField nothingHour = hourField(NM_L.LABEL_NOTHING_LOGGED_HOUR);
        HorizontalLayout hours = new HorizontalLayout(targetsHour, nothingHour);
        hours.setWidthFull();
        Span hoursHint = new Span(loc.getValue(NM_L.MSG_WEBHOOK_HOURS_HINT));
        hoursHint.addClassName(NomdCssStyles.WEBHOOK_HINT);

        if (existing == null) {
            enabled.setValue(true);
            events.setValue(Set.of(WebhookEvent.values()).stream().filter(e -> e != WebhookEvent.PING).collect(Collectors.toSet()));
            targetsHour.setValue(Webhook.DEFAULT_TARGETS_HOUR);
            nothingHour.setValue(Webhook.DEFAULT_NOTHING_LOGGED_HOUR);
        } else {
            name.setValue(existing.getName());
            url.setValue(existing.getUrl() == null ? "" : existing.getUrl());
            enabled.setValue(existing.isEnabled());
            events.setValue(existing.getEvents());
            targetsHour.setValue(existing.getTargetsHour());
            nothingHour.setValue(existing.getNothingLoggedHour());
        }

        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> {
            try {
                if (existing == null) {
                    WebhookService.Created created = webhookService.create(name.getValue(), url.getValue(), enabled.getValue(),
                            events.getValue(), targetsHour.getValue(), nothingHour.getValue());
                    dialog.close();
                    refresh();
                    grid.asSingleSelect().setValue(grid.getListDataView().getItems()
                            .filter(w -> w.getId().equals(created.webhook().getId())).findFirst().orElse(null));
                    showSecret(created.webhook().getName(), created.secret());
                } else {
                    webhookService.update(existing, name.getValue(), url.getValue(), enabled.getValue(), events.getValue(),
                            targetsHour.getValue(), nothingHour.getValue());
                    dialog.close();
                    refresh();
                }
            } catch (Exception ex) {
                Notification.warning(String.format(loc.getValue(NM_L.ERROR_WEBHOOK_SAVE), ex.getMessage()));
            }
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> dialog.close());

        VerticalLayout content = new VerticalLayout(name, url, enabled, events, hours, hoursHint);
        content.setPadding(false);
        dialog.add(content);
        dialog.getFooter().add(cancel, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        DialogFocus.onOpen(dialog, name);
        dialog.open();
    }

    private IntegerField hourField(NM_L label) {
        IntegerField field = new IntegerField(loc.getValue(label));
        field.setMin(0);
        field.setMax(23);
        field.setStepButtonsVisible(true);
        return field;
    }

    private void showSecret(String title, String secret) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(title);
        dialog.setCloseOnOutsideClick(false);
        TextField field = new TextField(loc.getValue(NM_L.LABEL_WEBHOOK_SECRET));
        field.setValue(secret);
        field.setReadOnly(true);
        field.setWidthFull();
        Button copy = new Button(loc.getValue(L.LABEL_COPY), Solid.COPY.create(),
                e -> JavascriptLibrary.copyToClipboard(e.getSource().getUI().orElseThrow().getPage(), secret));
        Button close = new Button(loc.getValue(L.LABEL_CLOSE), e -> dialog.close());
        close.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        VerticalLayout content = new VerticalLayout(new Span(loc.getValue(NM_L.MSG_WEBHOOK_SECRET_ONCE)), field);
        content.setPadding(false);
        dialog.add(content);
        dialog.getFooter().add(copy, close);
        dialog.open();
    }

    private void sendTest(Webhook webhook) {
        try {
            WebhookDelivery delivery = webhookService.sendTest(webhook);
            if (delivery != null && delivery.getStatus() == DeliveryStatus.DELIVERED) {
                Notification.success(String.format(loc.getValue(NM_L.MSG_WEBHOOK_TEST_DELIVERED), delivery.getStatusCode()));
            } else {
                Notification.warning(String.format(loc.getValue(NM_L.MSG_WEBHOOK_TEST_FAILED),
                        delivery == null ? "" : delivery.getError()));
            }
        } catch (Exception e) {
            Notification.warning(String.format(loc.getValue(NM_L.MSG_WEBHOOK_TEST_FAILED), e.getMessage()));
        }
        grid.asSingleSelect().setValue(webhook);
        showDeliveries(webhook);
    }

    private void confirmNewSecret(Webhook webhook) {
        ConfirmDialog.show(String.format(loc.getValue(NM_L.MSG_NEW_SECRET_CONFIRM), webhook.getName()), () -> {
            try {
                showSecret(webhook.getName(), webhookService.newSecret(webhook));
            } catch (Exception e) {
                Notification.warning(String.format(loc.getValue(NM_L.ERROR_WEBHOOK_SAVE), e.getMessage()));
            }
        });
    }

    private void confirmDelete(Webhook webhook) {
        ConfirmDialog.show(String.format(loc.getValue(NM_L.MSG_DELETE_WEBHOOK), webhook.getName()), () -> {
            try {
                webhookService.remove(webhook);
            } catch (Exception e) {
                log.error("Cannot delete the webhook", e);
                Notification.error(e.getMessage());
            }
            refresh();
        });
    }

    private boolean mayUse() {
        try {
            return webhookService.mayUse(currentUser);
        } catch (Exception e) {
            log.error("Cannot check the permission of the webhooks", e);
            return false;
        }
    }
}
