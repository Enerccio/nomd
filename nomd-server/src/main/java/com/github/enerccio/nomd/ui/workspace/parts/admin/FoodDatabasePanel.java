package com.github.enerccio.nomd.ui.workspace.parts.admin;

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
import com.github.enerccio.nomd.domain.service.FoodService;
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

    /** The parts of a database's card that change. */
    private record Card(Span count, Span status, UnorderedList warnings) {
    }

    private final Map<FoodDatabase, Card> cards = new EnumMap<>(FoodDatabase.class);
    private final Span activitiesCount = new Span();

    /** Where the Compendium's PDF is downloaded. */
    private static final String COMPENDIUM_URL = "https://pacompendium.com/adult-compendium/";

    @Autowired
    private ActivityCatalog activityCatalog;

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
        layout.add(hint);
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
                    @APILocals(name = "warnings", type = UnorderedList.class)})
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
        cards.put(database, new Card(count, status, warnings));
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
                    @APILocals(name = "actions", type = Div.class)})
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
        card.add(head, description, actions, status);
        return card;
    }

    /** Shows the number of shared foods of each database again. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "bySource", type = Map.class),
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
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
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
