package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.ReviewService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CancellationException;

/**
 * The Reviews tab of the statistics: asks the language model to review a week, a month or a range of days, and lists
 * the reviews written, the one picked shown in full.
 */
@Configurable(preConstruction = true)
@Extendable
public class ReviewsPanel extends Div {

    private static final Logger log = LoggerFactory.getLogger(ReviewsPanel.class);

    /** How many reviews the list shows. */
    private static final int LISTED = 100;

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private ReviewService reviewService;

    private final Select<ReviewPeriod> period = new Select<>();
    private final DatePicker from = new DatePicker();
    private final DatePicker to = new DatePicker();
    private final TextField question = new TextField();
    private final Button review = new Button();
    private final Button cancel = new Button();
    private final Span progress = new Span();
    private final Div list = new Div();
    private final Div shown = new Div();
    private String shownUuid;
    private volatile boolean running;
    private volatile boolean cancelled;

    public ReviewsPanel() {
        addClassName(NomdCssStyles.REVIEWS_PANEL);
        period.setLabel(loc.getValue(NM_L.LABEL_REVIEW_PERIOD));
        period.setItems(ReviewPeriod.values());
        period.setItemLabelGenerator(p -> loc.getValue(p.getLabel()));
        period.setValue(ReviewPeriod.WEEK);
        period.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                fitPeriod(shownDay());
            }
        });
        from.setLabel(loc.getValue(NM_L.LABEL_FROM));
        to.setLabel(loc.getValue(NM_L.LABEL_TO));
        from.setLocale(loc.getLocale());
        to.setLocale(loc.getLocale());
        from.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                fitPeriod(e.getValue());
            }
        });
        to.addValueChangeListener(e -> {
            if (e.isFromClient() && period.getValue() != ReviewPeriod.DAYS && e.getValue() != null) {
                fitPeriod(e.getValue());
            }
        });
        question.setLabel(loc.getValue(NM_L.LABEL_REVIEW_QUESTION));
        question.setPlaceholder(loc.getValue(NM_L.MSG_REVIEW_QUESTION_PLACEHOLDER));
        question.setClearButtonVisible(true);
        question.addClassName(NomdCssStyles.REVIEW_QUESTION);
        review.setText(loc.getValue(NM_L.LABEL_REVIEW));
        review.setIcon(VaadinIcon.MAGIC.create());
        review.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        review.addClickListener(e -> startReview());
        cancel.setText(loc.getValue(L.LABEL_CANCEL));
        cancel.addClickListener(e -> cancelled = true);
        cancel.setVisible(false);
        progress.addClassName(NomdCssStyles.REVIEW_PROGRESS);

        Span title = new Span(loc.getValue(NM_L.LABEL_ASK_FOR_REVIEW));
        title.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_REVIEW_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Div fields = new Div(period, from, to, question);
        fields.addClassName(NomdCssStyles.REVIEW_FIELDS);
        Div buttons = new Div(review, cancel, progress);
        buttons.addClassName(NomdCssStyles.REVIEW_BUTTONS);
        Div form = new Div(title, hint, fields, buttons);
        form.addClassName(NomdCssStyles.STAT_CARD);

        Span listTitle = new Span(loc.getValue(NM_L.LABEL_PAST_REVIEWS));
        listTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        list.addClassName(NomdCssStyles.REVIEW_LIST);
        Div listCard = new Div(listTitle, list);
        listCard.addClassNames(NomdCssStyles.STAT_CARD, NomdCssStyles.REVIEW_LIST_CARD);
        shown.addClassNames(NomdCssStyles.STAT_CARD, NomdCssStyles.REVIEW_SHOWN);
        Div body = new Div(listCard, shown);
        body.addClassName(NomdCssStyles.REVIEW_BODY);
        add(form, body);
    }

    /** The user's today. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = LocalDate.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    protected LocalDate today() {
        try {
            return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
        } catch (Exception e) {
            return LocalDate.now();
        }
    }

    /** The day another period is fitted around: today when the days shown hold it, else the first of them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = LocalDate.class),
            locals = {@APILocals(name = "today", type = LocalDate.class)})
    protected LocalDate shownDay() {
        LocalDate today = today();
        if (from.getValue() == null || to.getValue() == null
                || !today.isBefore(from.getValue()) && !today.isAfter(to.getValue())) {
            return today;
        }
        return from.getValue();
    }

    /** Fits the days to the period that holds the day: the week or the month; a range of days keeps them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "day", type = LocalDate.class)},
            locals = {@APILocals(name = "kind", type = ReviewPeriod.class),
                    @APILocals(name = "base", type = LocalDate.class)})
    protected void fitPeriod(LocalDate day) {
        ReviewPeriod kind = period.getValue() == null ? ReviewPeriod.WEEK : period.getValue();
        LocalDate base = day == null ? today() : day;
        if (kind == ReviewPeriod.DAYS) {
            if (from.getValue() == null) {
                from.setValue(base.minusDays(13));
            }
            if (to.getValue() == null || to.getValue().isBefore(from.getValue())) {
                to.setValue(today());
            }
            return;
        }
        from.setValue(kind.start(base));
        to.setValue(kind.end(base));
    }

    /** Shows the reviews; the latest is shown in full unless another one is. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void load() throws Exception {
        if (from.getValue() == null) {
            fitPeriod(today());
        }
        showList(reviewService.latest(LISTED));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "reviews", type = List.class)},
            locals = {@APILocals(name = "empty", type = Span.class),
                    @APILocals(name = "current", type = Review.class),
                    @APILocals(name = "item", type = Review.class),
                    @APILocals(name = "name", type = Span.class),
                    @APILocals(name = "when", type = Span.class),
                    @APILocals(name = "row", type = Div.class)})
    private void showList(List<Review> reviews) {
        list.removeAll();
        if (reviews.isEmpty()) {
            Span empty = new Span(loc.getValue(NM_L.MSG_NO_REVIEWS));
            empty.addClassName(NomdCssStyles.STAT_EMPTY);
            list.add(empty);
            shownUuid = null;
            shown.setVisible(false);
            return;
        }
        Review current = reviews.stream().filter(r -> r.getUuid().equals(shownUuid)).findFirst()
                .orElse(reviews.getFirst());
        for (Review item : reviews) {
            Span name = new Span(title(item));
            Span when = new Span(written(item));
            when.addClassName(NomdCssStyles.REVIEW_ITEM_WHEN);
            Div row = new Div(name, when);
            row.addClassName(NomdCssStyles.REVIEW_ITEM);
            row.getElement().setAttribute("role", "button");
            row.getElement().setAttribute("tabindex", "0");
            if (item == current) {
                row.addClassName(NomdCssStyles.REVIEW_ITEM_SELECTED);
            }
            row.addClickListener(e -> {
                list.getChildren().forEach(c -> c.removeClassName(NomdCssStyles.REVIEW_ITEM_SELECTED));
                row.addClassName(NomdCssStyles.REVIEW_ITEM_SELECTED);
                show(item);
            });
            list.add(row);
        }
        show(current);
    }

    /** "Week: 16 Nov 2026 – 22 Nov 2026". */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "item", type = Review.class)},
            locals = {@APILocals(name = "format", type = DateTimeFormatter.class)})
    protected String title(Review item) {
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale());
        return loc.getValue(NM_L.MSG_REVIEW_TITLE).formatted(loc.getValue(item.getPeriod().getLabel()),
                item.getFromDay().format(format), item.getToDay().format(format));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "item", type = Review.class)})
    protected String written(Review item) {
        return item.getCreation() == null ? "" : item.getCreation().toInstant().atZone(ZoneId.systemDefault())
                .toLocalDateTime().format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                        .withLocale(loc.getLocale()));
    }

    /** Shows the review in full, with when and by which model it was written, the question and Delete. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "item", type = Review.class)},
            locals = {@APILocals(name = "heading", type = Span.class),
                    @APILocals(name = "meta", type = Span.class),
                    @APILocals(name = "delete", type = Button.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "asked", type = Paragraph.class),
                    @APILocals(name = "text", type = Markdown.class)})
    private void show(Review item) {
        shownUuid = item.getUuid();
        shown.removeAll();
        shown.setVisible(true);
        Span heading = new Span(title(item));
        heading.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        Span meta = new Span(loc.getValue(NM_L.MSG_REVIEW_WRITTEN).formatted(written(item),
                item.getModel() == null ? "?" : item.getModel()));
        meta.addClassName(NomdCssStyles.REVIEW_META);
        Button delete = new Button(loc.getValue(L.LABEL_DELETE), VaadinIcon.TRASH.create());
        delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        delete.addClickListener(e -> delete(item));
        Div header = new Div(heading, delete);
        header.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        shown.add(header, meta);
        if (item.getQuestion() != null) {
            Paragraph asked = new Paragraph(loc.getValue(NM_L.MSG_REVIEW_ASKED).formatted(item.getQuestion()));
            asked.addClassName(NomdCssStyles.REVIEW_META);
            shown.add(asked);
        }
        Markdown text = new Markdown(item.getText() == null ? "" : item.getText());
        text.addClassName(NomdCssStyles.REVIEW_TEXT);
        shown.add(text);
    }

    /** Moves the review to the trash. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "item", type = Review.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void delete(Review item) {
        try {
            reviewService.delete(item, false);
            shownUuid = null;
            Notification.success(loc.getValue(NM_L.MSG_REVIEW_DELETED));
            load();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Asks the model for the review in the background; it shows when the model answers. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "ai", type = AI.class),
                    @APILocals(name = "kind", type = ReviewPeriod.class),
                    @APILocals(name = "first", type = LocalDate.class),
                    @APILocals(name = "last", type = LocalDate.class),
                    @APILocals(name = "asked", type = String.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class),
                    @APILocals(name = "e", type = Exception.class)})
    protected void startReview() {
        if (running) {
            return;
        }
        try {
            AI ai = assistantService.model(AssistantTask.REVIEW);
            if (ai == null) {
                Notification.warning(loc.getValue(NM_L.ERROR_NO_MODEL));
                return;
            }
            ReviewPeriod kind = period.getValue() == null ? ReviewPeriod.DAYS : period.getValue();
            LocalDate first = from.getValue();
            LocalDate last = to.getValue();
            if (first == null || last == null || last.isBefore(first)) {
                Notification.warning(loc.getValue(NM_L.ERROR_REVIEW_DAYS));
                return;
            }
            if (ChronoUnit.DAYS.between(first, last) >= DiaryAssistantService.MAX_REVIEW_DAYS) {
                Notification.warning(loc.getValue(NM_L.ERROR_REVIEW_TOO_LONG)
                        .formatted(DiaryAssistantService.MAX_REVIEW_DAYS));
                return;
            }
            String asked = question.getValue() == null || question.getValue().isBlank() ? null
                    : question.getValue().strip();
            UI ui = UI.getCurrent();
            RequestAttributes request = ThreadCopyRequestAttributes.create();
            running = true;
            cancelled = false;
            showRunning(loc.getValue(NM_L.MSG_REVIEWING));
            Thread.ofVirtual().name("diary-review").start(() -> runReview(ai, kind, first, last, asked, ui, request));
        } catch (Exception e) {
            running = false;
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "text", type = String.class)})
    private void showRunning(String text) {
        boolean on = text != null;
        review.setEnabled(!on);
        cancel.setVisible(on);
        cancel.setEnabled(on);
        progress.setText(on ? text : "");
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ai", type = AI.class),
                    @APIParameter(name = "kind", type = ReviewPeriod.class),
                    @APIParameter(name = "first", type = LocalDate.class),
                    @APIParameter(name = "last", type = LocalDate.class),
                    @APIParameter(name = "asked", type = String.class),
                    @APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "request", type = RequestAttributes.class)},
            locals = {@APILocals(name = "_", type = ThreadCopyRequestAttributes.InRequestScope.class),
                    @APILocals(name = "written", type = Review.class),
                    @APILocals(name = "e", type = CancellationException.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "message", type = String.class)})
    private void runReview(AI ai, ReviewPeriod kind, LocalDate first, LocalDate last, String asked, UI ui,
                           RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            Review written = assistantService.review(ai, kind, first, last, asked,
                    (name, arguments) -> onPage(ui, () -> progress.setText(loc.getValue(NM_L.MSG_REVIEWING_TOOL)
                            .formatted(DiaryAssistantService.describeCall(name, arguments)))),
                    () -> cancelled || ui.isClosing());
            running = false;
            onPage(ui, () -> {
                showRunning(null);
                question.clear();
                shownUuid = written.getUuid();
                try {
                    load();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (CancellationException e) {
            running = false;
            onPage(ui, () -> showRunning(null));
        } catch (Exception e) {
            running = false;
            log.warn("The review of {} to {} failed", first, last, e);
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            onPage(ui, () -> {
                showRunning(null);
                Notification.error(loc.getValue(NM_L.ERROR_REVIEW_FAILED).formatted(message));
            });
        }
    }

    /** Runs the change on the page while it is open. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "change", type = Runnable.class)})
    private void onPage(UI ui, Runnable change) {
        try {
            ui.access(() -> {
                change.run();
                UIPushGuard.push(ui);
            });
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }

    /** For tests: the period, the days and the question. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Select.class))
    public Select<ReviewPeriod> getPeriod() {
        return period;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DatePicker.class))
    public DatePicker getFrom() {
        return from;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DatePicker.class))
    public DatePicker getTo() {
        return to;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class))
    public Div getList() {
        return list;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class))
    public Div getShown() {
        return shown;
    }
}
