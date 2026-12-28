package com.github.enerccio.nomd.ui.workspace.parts.admin;

import com.github.enerccio.nomd.domain.reference.OffPhotoCache;
import com.github.enerccio.nomd.domain.service.OffPhotoService;
import com.github.enerccio.nomd.domain.service.OffProductService;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.UIPushGuard;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.FoodDatabase;
import com.github.enerccio.nomd.domain.exercise.ActivityCatalog;
import com.github.enerccio.nomd.domain.service.FoodDatabaseImportService;
import com.github.enerccio.nomd.domain.service.FoodDatabaseSyncService;
import com.github.enerccio.llm.commons.domain.components.CronSchedule;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.stream.Collectors;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.NameTranslationService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.loc.Language;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.select.Select;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.UploadHandler;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import com.github.enerccio.nomd.domain.service.OffSendService;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.Autocomplete;
import java.util.Objects;
import java.io.File;
import java.util.EnumMap;
import java.util.Map;

/**
 * The admin panel of the shared food databases: one card per supported database ({@link FoodDatabase}) with what it
 * is, where to download it, how many of its foods the server has, and the upload of its file. The import runs on its
 * own thread (SR Legacy takes a minute) and reports back to the card while the page is open.
 */
@Configurable
@Extendable
public class FoodDatabasePanel {

    private static final Logger log = LoggerFactory.getLogger(FoodDatabasePanel.class);

    /** The largest upload: SR Legacy's JSON unpacked is about 200 MB, the ZIP 12 MB; BLS's XLSX is smaller. */
    /** Open Food Facts' export is about 1.5 GB. */
    private static final long MAX_UPLOAD = Integer.MAX_VALUE;

    @Autowired
    private Localization loc;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodDatabaseImportService importService;

    @Autowired
    private OffSendService offSend;

    /** The parts of a database's card that change; {@code translation} and {@code translate} are null for a database whose names are not translated. */
    private record Card(Span count, Span status, UnorderedList warnings, Span translation, Button translate) {
    }

    @Autowired
    private NameTranslationService translationService;

    /** The language the names are translated into. */
    private final Select<Language> translationLanguage = new Select<>();
    private final Span activitiesTranslation = new Span();
    private final Button activitiesTranslate = new Button();
    /** Set to stop the running translation started from this page. */
    private final AtomicBoolean stopTranslation = new AtomicBoolean();
    /** The button of the translation running from this page, {@code null} when none runs. */
    private Button translating;

    private final Map<FoodDatabase, Card> cards = new EnumMap<>(FoodDatabase.class);
    private final Span activitiesCount = new Span();

    /** Where the Compendium's PDF is downloaded. */
    private static final String COMPENDIUM_URL = "https://pacompendium.com/adult-compendium/";

    @Autowired
    private ActivityCatalog activityCatalog;

    @Autowired
    private FoodDatabaseSyncService syncService;

    @Autowired
    private OffPhotoService offPhotos;

    @Autowired
    private OffProductService offProducts;

    /** The scheduled update of Open Food Facts, on its card. */
    private final Checkbox syncEnabled = new Checkbox();
    private final TextField syncSchedule = new TextField();
    private final Div syncPreview = new Div();
    private final Div syncStatus = new Div();
    private final Button syncNow = new Button();

    /** Builds the component of the panel. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = VerticalLayout.class),
                    @APILocals(name = "hint", type = Paragraph.class),
                    @APILocals(name = "database", type = FoodDatabase.class)})
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.setWidthFull();
        layout.add(new H3(loc.getValue(NM_L.LABEL_FOOD_DATABASES)));
        Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_FOOD_DATABASE_IMPORT_HINT));
        hint.addClassName(CssStyles.TEXT_SECONDARY);
        layout.add(hint, translationSettings());
        cards.clear();
        for (FoodDatabase database : FoodDatabase.values()) {
            layout.add(card(database));
        }
        layout.add(new H3(loc.getValue(NM_L.LABEL_EXERCISE_ACTIVITIES)), activitiesCard());
        refresh();
        return layout;
    }

    /** The card of one database: its name and food count, what it is, the download link and the upload. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "database", type = FoodDatabase.class)},
            locals = {@APILocals(name = "card", type = Div.class),
                    @APILocals(name = "head", type = Div.class),
                    @APILocals(name = "count", type = Span.class),
                    @APILocals(name = "description", type = Paragraph.class),
                    @APILocals(name = "download", type = Anchor.class),
                    @APILocals(name = "upload", type = Upload.class),
                    @APILocals(name = "actions", type = Div.class),
                    @APILocals(name = "status", type = Span.class),
                    @APILocals(name = "warnings", type = UnorderedList.class),
                    @APILocals(name = "translation", type = Span.class),
                    @APILocals(name = "translate", type = Button.class),
                    @APILocals(name = "translationStatus", type = Span.class),
                    @APILocals(name = "translateButton", type = Button.class),
                    @APILocals(name = "translationRow", type = Div.class)})
    protected Component card(FoodDatabase database) {
        Div card = new Div();
        card.addClassName(NomdCssStyles.FOOD_DATABASE);

        Div head = new Div();
        head.addClassName(NomdCssStyles.FOOD_DATABASE_HEAD);
        Span count = new Span();
        count.addClassName(NomdCssStyles.FOOD_DATABASE_COUNT);
        head.add(new H4(loc.getValue(database.getLabel())), count);

        Paragraph description = new Paragraph(loc.getValue(database.getDescription()));
        description.addClassName(CssStyles.TEXT_SECONDARY);

        Anchor download = new Anchor(database.getDownloadUrl(), loc.getValue(L.LABEL_DOWNLOAD), AnchorTarget.BLANK);
        download.getElement().setAttribute("rel", "noopener noreferrer");
        Upload upload = new Upload(UploadHandler.toTempFile((metadata, file) -> startImport(database, file)));
        upload.setAcceptedFileExtensions(switch (database.getFormat()) {
            case USDA_JSON -> new String[]{".zip", ".json"};
            case BLS_XLSX -> new String[]{".xlsx"};
            case NUTRIDATABAZE_CSV -> new String[]{".csv"};
            case CNF_CSV -> new String[]{".zip"};
            case SWISS_XLSX -> new String[]{".xlsx"};
            case SWEDISH_XLSX -> new String[]{".xlsx"};
            case JAPAN_XLSX -> new String[]{".xlsx"};
            case CIQUAL_XML -> new String[]{".zip"};
            case COFID_XLSX -> new String[]{".xlsx"};
            case FINELI_CSV -> new String[]{".zip"};
            case OFF_CSV -> new String[]{".gz", ".csv"};
        });
        upload.setMaxFileSize((int) Math.min(Integer.MAX_VALUE, MAX_UPLOAD));
        upload.setUploadButton(new Button(loc.getValue(L.LABEL_UPLOAD_FILE), Solid.UPLOAD.create()));
        upload.setDropLabel(new Span());
        upload.setDropLabelIcon(new Span());
        Div actions = new Div(download, upload);
        actions.addClassName(NomdCssStyles.FOOD_DATABASE_ACTIONS);

        Span status = new Span();
        UnorderedList warnings = new UnorderedList();
        warnings.setVisible(false);
        card.add(head, description, actions, status, warnings);
        Span translation = null;
        Button translate = null;
        if (database.isTranslatable()) {
            translation = new Span();
            translation.addClassName(CssStyles.TEXT_SECONDARY);
            translate = new Button(loc.getValue(NM_L.LABEL_TRANSLATE_NAMES), Solid.LANGUAGE.create());
            Span translationStatus = translation;
            Button translateButton = translate;
            translate.addClickListener(e -> startTranslation(database, translationStatus, translateButton));
            Div translationRow = new Div(translate, translation);
            translationRow.addClassName(NomdCssStyles.FOOD_DATABASE_ACTIONS);
            card.add(translationRow);
        }
        if (database == FoodDatabase.OPEN_FOOD_FACTS) {
            card.add(syncSettings());
            card.add(photoSettings());
        }
        cards.put(database, new Card(count, status, warnings, translation, translate));
        return card;
    }

    /**
     * The card of the exercise activities (the Compendium of Physical Activities): what it is, how many activities the
     * server has, the download link and the upload of its PDF, imported at once (it is small).
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "card", type = Div.class),
                    @APILocals(name = "head", type = Div.class),
                    @APILocals(name = "description", type = Paragraph.class),
                    @APILocals(name = "download", type = Anchor.class),
                    @APILocals(name = "status", type = Span.class),
                    @APILocals(name = "upload", type = Upload.class),
                    @APILocals(name = "actions", type = Div.class),
                    @APILocals(name = "translationRow", type = Div.class)})
    protected Component activitiesCard() {
        Div card = new Div();
        card.addClassName(NomdCssStyles.FOOD_DATABASE);
        Div head = new Div();
        head.addClassName(NomdCssStyles.FOOD_DATABASE_HEAD);
        activitiesCount.addClassName(NomdCssStyles.FOOD_DATABASE_COUNT);
        head.add(new H4(loc.getValue(NM_L.LABEL_COMPENDIUM)), activitiesCount);
        Paragraph description = new Paragraph(loc.getValue(NM_L.MSG_ACTIVITIES_DESCRIPTION));
        description.addClassName(CssStyles.TEXT_SECONDARY);
        Anchor download = new Anchor(COMPENDIUM_URL, loc.getValue(L.LABEL_DOWNLOAD), AnchorTarget.BLANK);
        download.getElement().setAttribute("rel", "noopener noreferrer");
        Span status = new Span();
        Upload upload = new Upload(UploadHandler.toTempFile((metadata, file) -> {
            try {
                int count = activityCatalog.importCompendium(file.toPath());
                String text = loc.getValue(NM_L.MSG_ACTIVITIES_IMPORTED).formatted(count);
                status.setText(text);
                Notification.success(text);
                refresh();
            } catch (IllegalArgumentException e) {
                String text = loc.getValue(NM_L.ERROR_FOOD_DATABASE_IMPORT).formatted(e.getMessage());
                status.setText(text);
                Notification.error(text);
            } catch (Exception e) {
                log.error("Import of the activities failed", e);
                UIUtils.internalServerError(loc, e);
            } finally {
                FileUtils.deleteQuietly(file);
            }
        }));
        upload.setAcceptedFileExtensions(".pdf");
        upload.setMaxFileSize(50 * 1024 * 1024);
        upload.setUploadButton(new Button(loc.getValue(L.LABEL_UPLOAD_FILE), Solid.UPLOAD.create()));
        upload.setDropLabel(new Span());
        upload.setDropLabelIcon(new Span());
        Div actions = new Div(download, upload);
        actions.addClassName(NomdCssStyles.FOOD_DATABASE_ACTIONS);
        activitiesTranslation.addClassName(CssStyles.TEXT_SECONDARY);
        activitiesTranslate.setText(loc.getValue(NM_L.LABEL_TRANSLATE_NAMES));
        activitiesTranslate.setIcon(Solid.LANGUAGE.create());
        activitiesTranslate.addClickListener(e -> startTranslation(null, activitiesTranslation, activitiesTranslate));
        Div translationRow = new Div(activitiesTranslate, activitiesTranslation);
        translationRow.addClassName(NomdCssStyles.FOOD_DATABASE_ACTIONS);
        card.add(head, description, actions, status, translationRow);
        return card;
    }

    /** Shows the number of shared foods of each database again. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "bySource", type = Map.class),
                    @APILocals(name = "language", type = Language.class),
                    @APILocals(name = "name", type = String.class),
                    @APILocals(name = "entry", type = Map.Entry.class),
                    @APILocals(name = "card", type = FoodDatabasePanel.Card.class),
                    @APILocals(name = "counts", type = int[].class),
                    @APILocals(name = "e", type = Exception.class)})
    public void refresh() {
        if (cards.isEmpty()) {
            return;
        }
        try {
            Map<String, Long> bySource = foodService.countSharedBySource();
            activitiesCount.setText(loc.getValue(NM_L.MSG_ACTIVITIES_COUNT).formatted(activityCatalog.all().size()));
            cards.forEach((database, card) -> card.count().setText(loc.getValue(NM_L.MSG_FOOD_DATABASE_COUNT)
                    .formatted(bySource.getOrDefault(database.getSource(), 0L))));
            Language language = translationLanguage.getValue();
            if (language != null) {
                String name = loc.getDisplayName(language);
                for (Map.Entry<FoodDatabase, Card> entry : cards.entrySet()) {
                    Card card = entry.getValue();
                    if (card.translation() != null && card.translate() != translating) {
                        long foods = bySource.getOrDefault(entry.getKey().getSource(), 0L);
                        long translated = translationService.counts(entry.getKey()).getOrDefault(language.code(), 0L);
                        card.translation().setText(loc.getValue(NM_L.MSG_TRANSLATION_COUNT).formatted(name, translated, foods));
                        card.translate().setEnabled(foods > 0);
                    }
                }
                if (activitiesTranslate != translating) {
                    int[] counts = translationService.activityCounts(language.code());
                    activitiesTranslation.setText(loc.getValue(NM_L.MSG_TRANSLATION_COUNT).formatted(name, counts[1], counts[0]));
                    activitiesTranslate.setEnabled(counts[0] > 0);
                }
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * The choice of the model that translates the names and of the language, with what translating does.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "box", type = Div.class),
                    @APILocals(name = "model", type = ComboBox.class),
                    @APILocals(name = "languages", type = List.class),
                    @APILocals(name = "last", type = String.class),
                    @APILocals(name = "current", type = Language.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "fields", type = Div.class),
                    @APILocals(name = "hint", type = Paragraph.class)})
    protected Component translationSettings() {
        Div box = new Div();
        ComboBox<AI> model = new ComboBox<>(loc.getValue(L.LABEL_MODEL));
        model.setItemLabelGenerator(AI::getName);
        model.setClearButtonVisible(true);
        translationLanguage.setLabel(loc.getValue(L.LABEL_LANGUAGE));
        translationLanguage.setItemLabelGenerator(loc::getDisplayName);
        try {
            model.setItems(translationService.models());
            model.setValue(translationService.model());
            List<Language> languages = loc.getAvailableLanguages().stream()
                    .filter(language -> !language.equals(Language.EN)).toList();
            translationLanguage.setItems(languages);
            String last = translationService.language();
            Language current = loc.getCurrentLanguage();
            translationLanguage.setValue(languages.stream().filter(l -> l.code().equals(last)).findFirst()
                    .orElse(languages.contains(current) ? current : languages.isEmpty() ? null : languages.getFirst()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        model.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            try {
                translationService.setModel(e.getValue());
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        translationLanguage.addValueChangeListener(e -> refresh());
        Div fields = new Div(model, translationLanguage);
        fields.addClassName(NomdCssStyles.FOOD_DATABASE_TRANSLATION);
        Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_TRANSLATED_NAMES_HINT));
        hint.addClassName(CssStyles.TEXT_SECONDARY);
        box.add(new H4(loc.getValue(NM_L.LABEL_TRANSLATED_NAMES)), hint, fields);
        return box;
    }

    /**
     * Starts translating the names of the database ({@code null}: the exercise activities) into the chosen language
     * on its own thread, as the administrator of this page; the button stops it while it runs.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "database", type = FoodDatabase.class),
                    @APIParameter(name = "status", type = Span.class),
                    @APIParameter(name = "button", type = Button.class)},
            locals = {@APILocals(name = "language", type = Language.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class)})
    protected void startTranslation(FoodDatabase database, Span status, Button button) {
        if (translating == button) {
            stopTranslation.set(true);
            button.setEnabled(false);
            return;
        }
        Language language = translationLanguage.getValue();
        if (language == null) {
            return;
        }
        try {
            if (translationService.model() == null) {
                Notification.warning(loc.getValue(NM_L.ERROR_TRANSLATION_NO_MODEL));
                return;
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        if (translating != null || translationService.isRunning()) {
            Notification.warning(loc.getValue(NM_L.ERROR_TRANSLATION_RUNNING));
            return;
        }
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        stopTranslation.set(false);
        translating = button;
        button.setText(loc.getValue(L.LABEL_STOP));
        status.setText(loc.getValue(NM_L.MSG_TRANSLATION_PROGRESS).formatted(0, 0));
        Thread.ofVirtual().name("name-translation").start(() -> runTranslation(database, language.code(), status, button, ui, request));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "database", type = FoodDatabase.class),
                    @APIParameter(name = "language", type = String.class),
                    @APIParameter(name = "status", type = Span.class),
                    @APIParameter(name = "button", type = Button.class),
                    @APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "request", type = RequestAttributes.class)},
            locals = {@APILocals(name = "_", type = ThreadCopyRequestAttributes.InRequestScope.class),
                    @APILocals(name = "progress", type = NameTranslationService.Progress.class),
                    @APILocals(name = "result", type = NameTranslationService.Result.class),
                    @APILocals(name = "e", type = CancellationException.class),
                    @APILocals(name = "e", type = RuntimeException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void runTranslation(FoodDatabase database, String language, Span status, Button button, UI ui,
                                RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            NameTranslationService.Progress progress = (done, total) -> onPage(ui, () -> status.setText(
                    loc.getValue(NM_L.MSG_TRANSLATION_PROGRESS).formatted(done, total)));
            NameTranslationService.Result result = database == null
                    ? translationService.translateActivities(language, progress, stopTranslation::get)
                    : translationService.translateFoods(database, language, progress, stopTranslation::get);
            onPage(ui, () -> Notification.success(loc.getValue(NM_L.MSG_TRANSLATION_DONE)
                    .formatted(result.translated(), result.failed()), Notification.DURATION_LONGER));
        } catch (CancellationException e) {
            onPage(ui, () -> Notification.success(loc.getValue(NM_L.MSG_TRANSLATION_STOPPED)));
        } catch (IllegalStateException | IllegalArgumentException e) {
            onPage(ui, () -> Notification.error(loc.getValue(NM_L.ERROR_TRANSLATION_FAILED).formatted(e.getMessage())));
        } catch (Exception e) {
            log.error("Translating names failed", e);
            onPage(ui, () -> Notification.error(loc.getValue(NM_L.ERROR_TRANSLATION_FAILED).formatted(e.getMessage())));
        } finally {
            onPage(ui, () -> {
                translating = null;
                button.setText(loc.getValue(NM_L.LABEL_TRANSLATE_NAMES));
                button.setEnabled(true);
                refresh();
            });
        }
    }

    /**
     * Starts the import of the uploaded file into the database on its own thread, which works as the administrator of
     * this page (a copy of the request) and deletes the file when done.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "database", type = FoodDatabase.class),
                    @APIParameter(name = "file", type = File.class)},
            locals = {@APILocals(name = "card", type = Card.class),
                    @APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "request", type = RequestAttributes.class)})
    protected void startImport(FoodDatabase database, File file) {
        if (importService.isRunning()) {
            FileUtils.deleteQuietly(file);
            Notification.warning(loc.getValue(NM_L.ERROR_FOOD_DATABASE_IMPORT_RUNNING));
            return;
        }
        Card card = cards.get(database);
        UI ui = UI.getCurrent();
        RequestAttributes request = ThreadCopyRequestAttributes.create();
        card.warnings().removeAll();
        card.warnings().setVisible(false);
        card.status().setText(loc.getValue(NM_L.MSG_FOOD_DATABASE_IMPORT_STARTED));
        Thread.ofVirtual().name("food-database-import").start(() -> runImport(database, card, file, ui, request));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "database", type = FoodDatabase.class),
                    @APIParameter(name = "card", type = Card.class),
                    @APIParameter(name = "file", type = File.class),
                    @APIParameter(name = "ui", type = UI.class),
                    @APIParameter(name = "request", type = RequestAttributes.class)},
            locals = {@APILocals(name = "_", type = ThreadCopyRequestAttributes.InRequestScope.class),
                    @APILocals(name = "result", type = FoodDatabaseImportService.Result.class),
                    @APILocals(name = "e", type = FoodDatabaseImportService.WrongFileException.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class),
                    @APILocals(name = "e", type = IllegalStateException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void runImport(FoodDatabase database, Card card, File file, UI ui, RequestAttributes request) {
        try (ThreadCopyRequestAttributes.InRequestScope _ = new ThreadCopyRequestAttributes.InRequestScope(request)) {
            FoodDatabaseImportService.Result result = importService.importFile(database, file.toPath(),
                    read -> onPage(ui, () -> card.status().setText(loc.getValue(NM_L.MSG_FOOD_DATABASE_IMPORT_PROGRESS).formatted(read))));
            onPage(ui, () -> showResult(card, result));
        } catch (FoodDatabaseImportService.WrongFileException e) {
            onPage(ui, () -> failed(card, e.getFound() == null
                    ? loc.getValue(NM_L.ERROR_FOOD_DATABASE_UNKNOWN_FILE).formatted(loc.getValue(database.getLabel()))
                    : loc.getValue(NM_L.ERROR_FOOD_DATABASE_WRONG_FILE).formatted(loc.getValue(database.getLabel()),
                    loc.getValue(e.getFound()))));
        } catch (IllegalArgumentException e) {
            onPage(ui, () -> failed(card, loc.getValue(NM_L.ERROR_FOOD_DATABASE_IMPORT).formatted(e.getMessage())));
        } catch (IllegalStateException e) {
            onPage(ui, () -> {
                card.status().setText("");
                Notification.warning(loc.getValue(NM_L.ERROR_FOOD_DATABASE_IMPORT_RUNNING));
            });
        } catch (Exception e) {
            log.error("Food database import failed", e);
            onPage(ui, () -> {
                card.status().setText("");
                UIUtils.internalServerError(loc, e);
            });
        } finally {
            FileUtils.deleteQuietly(file);
        }
    }

    /**
     * The scheduled update of Open Food Facts: whether it is on, its schedule (cron, Mondays at 2:00 at first), what the
     * schedule means, the last update and a button that updates now.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "box", type = Div.class),
                    @APILocals(name = "hint", type = Paragraph.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "fields", type = Div.class),
                    @APILocals(name = "status", type = FoodDatabaseSyncService.Status.class),
                    @APILocals(name = "e", type = Exception.class)})
    protected Component syncSettings() {
        Div box = new Div();
        box.addClassName(NomdCssStyles.FOOD_DATABASE_SYNC);
        Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_OFF_SYNC_HINT));
        hint.addClassName(CssStyles.TEXT_SECONDARY);
        syncEnabled.setLabel(loc.getValue(NM_L.LABEL_OFF_SYNC_ENABLED));
        syncSchedule.setLabel(loc.getValue(L.LABEL_BACKUP_SCHEDULE));
        syncSchedule.setHelperText(loc.getValue(L.HELP_BACKUP_SCHEDULE));
        syncSchedule.setPlaceholder(FoodDatabaseSyncService.DEFAULT_SCHEDULE);
        syncSchedule.setValueChangeMode(ValueChangeMode.LAZY);
        syncSchedule.addValueChangeListener(e -> previewSync());
        syncEnabled.addValueChangeListener(e -> previewSync());
        Button save = new Button(loc.getValue(L.LABEL_SAVE_SCHEDULE), Solid.SAVE.create(), e -> saveSync());
        syncNow.setText(loc.getValue(NM_L.LABEL_UPDATE_NOW));
        syncNow.setIcon(Solid.SYNC.create());
        syncNow.addClickListener(e -> startSync());
        Div fields = new Div(syncEnabled, syncSchedule, save, syncNow);
        fields.addClassName(NomdCssStyles.FOOD_DATABASE_ACTIONS);
        syncPreview.addClassName(CssStyles.TEXT_SECONDARY);
        box.add(hint, fields, syncPreview, syncStatus);
        try {
            FoodDatabaseSyncService.Status status = syncService.getStatus();
            syncEnabled.setValue(status.enabled());
            syncSchedule.setValue(status.schedule());
            showSync(status);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        return box;
    }

    /** Whether Open Food Facts' photos of products are fetched and shown, and what is kept of them. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "box", type = Div.class),
                    @APILocals(name = "hint", type = Paragraph.class),
                    @APILocals(name = "kept", type = Div.class),
                    @APILocals(name = "photos", type = Checkbox.class),
                    @APILocals(name = "lookup", type = Checkbox.class),
                    @APILocals(name = "lookupHint", type = Paragraph.class)})
    protected Component photoSettings() {
        Div box = new Div();
        box.addClassName(NomdCssStyles.FOOD_DATABASE_SYNC);
        Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_OFF_PHOTOS_HINT));
        hint.addClassName(CssStyles.TEXT_SECONDARY);
        Div kept = new Div();
        Checkbox photos = new Checkbox(loc.getValue(NM_L.LABEL_OFF_PHOTOS), offPhotos.isEnabled());
        photos.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            try {
                offPhotos.setEnabled(e.getValue());
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
            showKept(kept);
        });
        showKept(kept);
        Checkbox lookup = new Checkbox(loc.getValue(NM_L.LABEL_OFF_LOOKUP), offProducts.isEnabled());
        lookup.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            try {
                offProducts.setEnabled(e.getValue());
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        Paragraph lookupHint = new Paragraph(loc.getValue(NM_L.MSG_OFF_LOOKUP_HINT));
        lookupHint.addClassName(CssStyles.TEXT_SECONDARY);
        box.add(photos, hint, kept, lookup, lookupHint, sendSettings());
        return box;
    }

    /** The account that products are sent to Open Food Facts with. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "hint", type = Paragraph.class),
                    @APILocals(name = "user", type = TextField.class),
                    @APILocals(name = "password", type = PasswordField.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "fields", type = Div.class)})
    protected Component sendSettings() {
        Paragraph hint = new Paragraph(loc.getValue(NM_L.MSG_OFF_ACCOUNT_HINT));
        hint.addClassName(CssStyles.TEXT_SECONDARY);
        TextField user = new TextField(loc.getValue(NM_L.LABEL_OFF_SEND_USER));
        user.setAutocomplete(Autocomplete.OFF);
        PasswordField password = new PasswordField(loc.getValue(L.LABEL_PASSWORD));
        password.setAutocomplete(Autocomplete.NEW_PASSWORD);
        try {
            user.setValue(Objects.requireNonNullElse(offSend.getUser(), ""));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        password.setPlaceholder(offSend.isEnabled() ? loc.getValue(NM_L.MSG_OFF_PASSWORD_KEPT) : "");
        Button save = new Button(loc.getValue(L.LABEL_SAVE), Solid.SAVE.create(), event -> {
            try {
                offSend.setAccount(user.getValue(), password.getValue());
                password.clear();
                password.setPlaceholder(offSend.isEnabled() ? loc.getValue(NM_L.MSG_OFF_PASSWORD_KEPT) : "");
                Notification.success(loc.getValue(NM_L.MSG_OFF_ACCOUNT_SAVED));
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        Div fields = new Div(user, password, save);
        fields.addClassName(NomdCssStyles.FOOD_DATABASE_ACTIONS);
        return new Div(hint, fields);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "kept", type = Div.class)},
            locals = {@APILocals(name = "small", type = OffPhotoCache.Usage.class),
                    @APILocals(name = "full", type = OffPhotoCache.Usage.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void showKept(Div kept) {
        try {
            OffPhotoCache.Usage small = offPhotos.usage(OffPhotoCache.Size.THUMBNAIL);
            OffPhotoCache.Usage full = offPhotos.usage(OffPhotoCache.Size.FULL);
            kept.setText(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_OFF_PHOTOS_KEPT), small.photos(),
                    small.bytes() >> 20, full.photos(), full.bytes() >> 20));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Checks the typed schedule and shows its next times; {@code false} when it is not valid. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = boolean.class),
            locals = {@APILocals(name = "schedule", type = CronSchedule.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class)})
    private boolean previewSync() {
        try {
            CronSchedule schedule = CronSchedule.parse(syncSchedule.getValue().isBlank()
                    ? FoodDatabaseSyncService.DEFAULT_SCHEDULE : syncSchedule.getValue());
            syncSchedule.setInvalid(false);
            syncPreview.setText(!syncEnabled.getValue() ? "" : loc.getValue(NM_L.MSG_OFF_SYNC_NEXT).formatted(
                    schedule.next(ZonedDateTime.now(schedule.getZone()), 3).stream()
                            .map(t -> loc.getDateHourFormat().format(Date.from(t.toInstant())))
                            .collect(Collectors.joining(", "))));
            return true;
        } catch (IllegalArgumentException e) {
            syncSchedule.setErrorMessage(loc.getValue(L.MSG_BACKUP_SCHEDULE_INVALID).formatted(e.getMessage()));
            syncSchedule.setInvalid(true);
            syncPreview.setText("");
            return false;
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void saveSync() {
        if (!previewSync()) {
            return;
        }
        try {
            showSync(syncService.updateSchedule(syncEnabled.getValue(), syncSchedule.getValue()));
            Notification.success(loc.getValue(NM_L.MSG_OFF_SYNC_SAVED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The last update and whether the schedule is on. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "status", type = FoodDatabaseSyncService.Status.class)},
            locals = {@APILocals(name = "last", type = String.class),
                    @APILocals(name = "when", type = String.class)})
    private void showSync(FoodDatabaseSyncService.Status status) {
        String last;
        if (status.lastRun() == null || status.lastOutcome() == null) {
            last = loc.getValue(NM_L.MSG_OFF_SYNC_NOT_YET);
        } else {
            String when = loc.getDateHourFormat().format(status.lastRun());
            last = switch (status.lastOutcome()) {
                case IMPORTED -> loc.getValue(NM_L.MSG_OFF_SYNC_IMPORTED).formatted(when, foodCount(status.lastDetail()));
                case UNCHANGED -> loc.getValue(NM_L.MSG_OFF_SYNC_UNCHANGED).formatted(when);
                case FAILED -> loc.getValue(NM_L.MSG_OFF_SYNC_FAILED).formatted(when, status.lastDetail());
            };
        }
        syncStatus.setText(status.enabled() ? last : last + " " + loc.getValue(NM_L.MSG_OFF_SYNC_OFF));
        syncNow.setEnabled(!status.running());
        previewSync();
    }

    /** "3,513,338": the number of foods in the user's language; the text as it is when it is not a number. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "detail", type = String.class)},
            locals = {@APILocals(name = "e", type = NumberFormatException.class)})
    private String foodCount(String detail) {
        try {
            return java.text.NumberFormat.getIntegerInstance(loc.getLocale()).format(Long.parseLong(detail));
        } catch (NumberFormatException e) {
            return detail;
        }
    }

    /** Updates Open Food Facts now, showing the download's and the import's progress on the card. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "ui", type = UI.class),
                    @APILocals(name = "progress", type = FoodDatabaseSyncService.Progress.class),
                    @APILocals(name = "e", type = IllegalStateException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void startSync() {
        UI ui = UI.getCurrent();
        FoodDatabaseSyncService.Progress progress = new FoodDatabaseSyncService.Progress() {
            @Override
            public void downloaded(long bytes, long total) {
                onPage(ui, () -> syncStatus.setText(loc.getValue(NM_L.MSG_OFF_SYNC_DOWNLOADING)
                        .formatted(bytes >> 20, total < 0 ? 0 : total >> 20)));
            }

            @Override
            public void imported(int foods) {
                onPage(ui, () -> syncStatus.setText(loc.getValue(NM_L.MSG_FOOD_DATABASE_IMPORT_PROGRESS).formatted(foods)));
            }
        };
        try {
            syncService.startNow(progress).whenComplete((status, error) -> onPage(ui, () -> {
                if (error != null) {
                    log.error("Open Food Facts update failed", error);
                    UIUtils.internalServerError(loc, error);
                    syncNow.setEnabled(true);
                    return;
                }
                showSync(status);
                refresh();
            }));
            syncNow.setEnabled(false);
            syncStatus.setText(loc.getValue(NM_L.MSG_OFF_SYNC_STARTED));
        } catch (IllegalStateException e) {
            Notification.warning(loc.getValue(NM_L.ERROR_FOOD_DATABASE_IMPORT_RUNNING));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** A refused file: the reason on the card and as a notification. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "card", type = Card.class),
                    @APIParameter(name = "text", type = String.class)})
    private void failed(Card card, String text) {
        card.status().setText(text);
        Notification.error(text);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "card", type = Card.class),
                    @APIParameter(name = "result", type = FoodDatabaseImportService.Result.class)},
            locals = {@APILocals(name = "text", type = String.class)})
    private void showResult(Card card, FoodDatabaseImportService.Result result) {
        String text = loc.getValue(NM_L.MSG_FOOD_DATABASE_IMPORTED).formatted(result.foods(), result.refreshed(), result.skipped(),
                result.warnings().size());
        card.status().setText(text);
        Notification.success(text, Notification.DURATION_LONGER);
        card.warnings().removeAll();
        result.warnings().forEach(w -> card.warnings().add(new ListItem(w)));
        card.warnings().setVisible(!result.warnings().isEmpty());
        refresh();
    }

    /** Runs the change on the page while it is open; a closed page is left alone (the import goes on). */
    private static void onPage(UI ui, Runnable change) {
        if (ui == null) {
            return;
        }
        try {
            ui.access(() -> {
                change.run();
                UIPushGuard.push(ui);
            });
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }
}
