package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.ChartJs;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.LabResult;
import com.github.enerccio.nomd.domain.model.OwnLabMarker;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.service.LabReportService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.RingChart;
import com.github.enerccio.nomd.ui.components.stats.LineChart;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import com.vaadin.flow.server.streams.InputStreamDownloadCallback;
import com.vaadin.flow.server.streams.InputStreamDownloadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The user's blood tests: a list of the reports (the day the blood was taken, the lab, how many results are out of
 * range), a graph of one marker over the reports, and the report picked (or a new one) in an editor beside them: the
 * day, the time, the lab, a note and the results, each a marker with its value, unit and the lab's reference range. A
 * report can also be read from the lab's PDF or photos by the language model ({@link BloodworkFilesDialog}); the
 * user's own markers are kept in {@link BloodworkMarkersDialog}.
 */
@Configurable
@Extendable
public class BloodworkPart implements WorkspaceComponent {

    /** The color of the reference range's lines. */
    private static final String RANGE_COLOR = "#8a8f98";

    @Autowired
    private Localization loc;

    @Autowired
    private LabReportService labReportService;

    @Autowired
    private ResourceService resourceService;

    private final Workspace workspace;
    private final Grid<LabReport> reports = new Grid<>();
    private final Span empty = new Span();
    private final ComboBox<LabReportService.Marker> plotted = new ComboBox<>();
    private final ChartJs chart = new ChartJs();
    private final Span chartHint = new Span();
    private final Div history = new Div();
    private final Div editor = new Div();
    private final H3 title = new H3();
    private final DatePicker day = new DatePicker();
    private final TimePicker time = new TimePicker();
    private final TextField lab = new TextField();
    private final TextArea note = new TextArea();
    private final Div rows = new Div();
    private final Div files = new Div();
    private final Upload fileUpload = new Upload();
    /** Files added to the report in the editor and not saved yet, by name (a PDF as it is, a photo as a picture). */
    private final Map<String, byte[]> pending = new LinkedHashMap<>();
    private final Button delete = new Button();
    private final List<ResultRow> resultRows = new ArrayList<>();
    private List<LabReportService.Marker> markers = List.of();
    private LabReport edited;

    public BloodworkPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "create", type = Button.class),
                    @APILocals(name = "fromFiles", type = Button.class),
                    @APILocals(name = "own", type = Button.class),
                    @APILocals(name = "buttons", type = Div.class),
                    @APILocals(name = "historyTitle", type = Span.class),
                    @APILocals(name = "header", type = Div.class),
                    @APILocals(name = "list", type = Div.class),
                    @APILocals(name = "layout", type = Div.class)})
    public Component create() throws Exception {
        Span hint = new Span(loc.getValue(NM_L.MSG_BLOODWORK_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Button create = new Button(loc.getValue(NM_L.LABEL_NEW_REPORT), VaadinIcon.PLUS.create(),
                e -> edit(new LabReport()));
        Button fromFiles = new Button(loc.getValue(NM_L.LABEL_REPORT_FROM_FILES), VaadinIcon.FILE_TEXT_O.create(),
                e -> new BloodworkFilesDialog(this::filled).open());
        Button own = new Button(loc.getValue(NM_L.LABEL_OWN_MARKERS), VaadinIcon.LIST.create(),
                e -> new BloodworkMarkersDialog(this::markersChanged).open());
        Div buttons = new Div(create, fromFiles, own);
        buttons.addClassName(NomdCssStyles.KITCHENWARE_BUTTONS);
        reports.addColumn(report -> date(report.getDay())).setHeader(loc.getValue(NM_L.LABEL_BLOOD_TAKEN))
                .setAutoWidth(true).setFlexGrow(0);
        reports.addColumn(report -> report.getLab() == null ? "" : report.getLab())
                .setHeader(loc.getValue(NM_L.LABEL_LAB)).setFlexGrow(1);
        reports.addColumn(report -> report.getResults().size()).setHeader(loc.getValue(NM_L.LABEL_RESULTS))
                .setAutoWidth(true).setFlexGrow(0);
        reports.addComponentColumn(this::outOfRange).setHeader(loc.getValue(NM_L.LABEL_OUT_OF_RANGE))
                .setAutoWidth(true).setFlexGrow(0);
        reports.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_WRAP_CELL_CONTENT);
        reports.setAllRowsVisible(true);
        reports.addItemClickListener(e -> edit(e.getItem()));
        empty.setText(loc.getValue(NM_L.MSG_NO_LAB_REPORTS));
        empty.addClassName(NomdCssStyles.DASHBOARD_HINT);

        Span historyTitle = new Span(loc.getValue(NM_L.LABEL_MARKER_HISTORY));
        historyTitle.addClassName(NomdCssStyles.DIARY_SECTION_TITLE);
        plotted.setPlaceholder(loc.getValue(NM_L.LABEL_MARKER));
        plotted.setItemLabelGenerator(this::name);
        plotted.addValueChangeListener(e -> plot());
        Div header = new Div(historyTitle, plotted);
        header.addClassName(NomdCssStyles.STAT_CARD_HEADER);
        chart.addClassName(NomdCssStyles.STAT_CHART);
        chart.setHeight("300px");
        chartHint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        history.add(header, chart, chartHint);
        history.addClassNames(NomdCssStyles.STAT_CARD, NomdCssStyles.BLOODWORK_HISTORY);

        Div list = new Div(hint, buttons, reports, empty, history);
        list.addClassName(NomdCssStyles.SUPPLEMENTS_LIST);

        createEditor();
        Div layout = new Div(list, editor);
        layout.addClassNames(NomdCssStyles.SUPPLEMENTS_PART, CssStyles.OVERFLOW_AUTO);
        refresh();
        return layout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "fields", type = Div.class),
                    @APILocals(name = "filesTitle", type = Span.class),
                    @APILocals(name = "headings", type = Div.class),
                    @APILocals(name = "heading", type = NM_L.class),
                    @APILocals(name = "add", type = Button.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "buttons", type = Div.class)})
    private void createEditor() {
        title.addClassName(NomdCssStyles.SUPPLEMENTS_TITLE);
        day.setLabel(loc.getValue(NM_L.LABEL_BLOOD_TAKEN));
        day.setRequiredIndicatorVisible(true);
        day.setLocale(loc.getLocale());
        time.setLabel(loc.getValue(NM_L.LABEL_TIME));
        time.setLocale(loc.getLocale());
        time.setClearButtonVisible(true);
        lab.setLabel(loc.getValue(NM_L.LABEL_LAB));
        lab.addClassName(NomdCssStyles.BLOODWORK_LAB);
        Div fields = new Div(day, time, lab);
        fields.addClassName(NomdCssStyles.SUPPLEMENTS_FIELDS);
        note.setLabel(loc.getValue(NM_L.LABEL_NOTE));
        note.setWidthFull();
        Span filesTitle = new Span(loc.getValue(NM_L.LABEL_REPORT_FILES));
        filesTitle.addClassName(NomdCssStyles.BLOODWORK_FILES_TITLE);
        files.addClassName(NomdCssStyles.BLOODWORK_FILES);
        fileUpload.setUploadHandler(new InMemoryUploadHandler((metadata, data) -> addFile(metadata.fileName(),
                data)));
        fileUpload.setAcceptedFileExtensions(".pdf", ".jpg", ".jpeg", ".png", ".webp", ".gif");
        fileUpload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS_OR_PDF),
                VaadinIcon.UPLOAD.create()));
        fileUpload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(editor.getElement(), fileUpload.getElement(), true);

        Div headings = new Div();
        headings.addClassNames(NomdCssStyles.BLOODWORK_ROW, NomdCssStyles.BLOODWORK_HEADINGS);
        for (NM_L heading : List.of(NM_L.LABEL_MARKER, NM_L.LABEL_VALUE, NM_L.LABEL_UNIT_NAME, NM_L.LABEL_RANGE_LOW,
                NM_L.LABEL_RANGE_HIGH)) {
            headings.add(new Span(loc.getValue(heading)));
        }
        rows.addClassName(NomdCssStyles.BLOODWORK_RESULTS);
        rows.add(headings);
        Button add = new Button(loc.getValue(NM_L.LABEL_ADD_RESULT), VaadinIcon.PLUS.create(), e -> addRow(null));
        add.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        delete.setText(loc.getValue(L.LABEL_DELETE));
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        delete.addClickListener(e -> confirmDelete());
        Div buttons = new Div(delete, save);
        buttons.addClassName(NomdCssStyles.SUPPLEMENTS_BUTTONS);

        editor.add(title, fields, note, filesTitle, files, fileUpload, rows, add, buttons);
        editor.addClassName(NomdCssStyles.SUPPLEMENTS_EDITOR);
        editor.setVisible(false);
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "all", type = List.class),
                    @APILocals(name = "measured", type = List.class),
                    @APILocals(name = "shown", type = String.class),
                    @APILocals(name = "items", type = List.class),
                    @APILocals(name = "kept", type = LabReportService.Marker.class),
                    @APILocals(name = "marker", type = LabReportService.Marker.class),
                    @APILocals(name = "row", type = BloodworkPart.ResultRow.class)})
    public void refresh() throws Exception {
        markers = labReportService.markers();
        List<LabReport> all = labReportService.reports();
        reports.setItems(all);
        reports.setVisible(!all.isEmpty());
        empty.setVisible(all.isEmpty());
        List<String> measured = labReportService.measuredMarkers();
        String shown = plotted.getValue() == null ? null : plotted.getValue().code();
        List<LabReportService.Marker> items = new ArrayList<>();
        LabReportService.Marker kept = null;
        for (LabReportService.Marker marker : markers) {
            if (measured.contains(marker.code())) {
                items.add(marker);
                if (marker.code().equals(shown)) {
                    kept = marker;
                }
            }
        }
        plotted.setItems(items);
        history.setVisible(!items.isEmpty());
        plotted.setValue(kept != null ? kept : items.isEmpty() ? null : items.getFirst());
        plot();
        for (ResultRow row : resultRows) {
            row.markers(markers);
        }
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void onTabSwitched() throws Exception {
        refresh();
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    public void onTabClosed() {
    }

    /** The marker's name in the user's language; a marker not saved yet says that it is new. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "marker", type = LabReportService.Marker.class)})
    String name(LabReportService.Marker marker) {
        if (marker == null) {
            return "";
        }
        if (marker.catalog() != null) {
            return loc.getValue(marker.catalog().getLabel());
        }
        if (marker.code() == null) {
            return loc.getValue(NM_L.MSG_NEW_MARKER).formatted(marker.own().name());
        }
        return marker.own().name();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "date", type = LocalDate.class)})
    private String date(LocalDate date) {
        return date == null ? "" : DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(loc.getLocale())
                .format(date);
    }

    /** How many results of the report are out of range, marked when some are. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "report", type = LabReport.class)},
            locals = {@APILocals(name = "badge", type = Span.class)})
    private Component outOfRange(LabReport report) {
        long count = report.getResults().stream().filter(LabResult::outOfRange).count();
        Span badge = new Span(String.valueOf(count));
        if (count > 0) {
            badge.addClassName(NomdCssStyles.BLOODWORK_FLAGGED);
        }
        return badge;
    }

    /** A number as the user writes it: the locale's decimal separator, no grouping, up to four decimals. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "value", type = Double.class)},
            locals = {@APILocals(name = "format", type = DecimalFormat.class)})
    String number(Double value) {
        if (value == null) {
            return "";
        }
        DecimalFormat format = new DecimalFormat("0.####", DecimalFormatSymbols.getInstance(loc.getLocale()));
        format.setGroupingUsed(false);
        return format.format(value);
    }

    /** The number written, with a decimal point or comma; {@code null} when it is not one. */
    static Double parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(text.strip().replaceAll("[\\s\\u00a0\\u202f]", "").replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Draws the marker picked over the reports: its values in the unit of its latest result, and its range. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "marker", type = LabReportService.Marker.class),
                    @APILocals(name = "points", type = List.class),
                    @APILocals(name = "unit", type = String.class),
                    @APILocals(name = "values", type = Map.class),
                    @APILocals(name = "lows", type = Map.class),
                    @APILocals(name = "highs", type = Map.class),
                    @APILocals(name = "point", type = LabReportService.Point.class),
                    @APILocals(name = "line", type = LineChart.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void plot() {
        LabReportService.Marker marker = plotted.getValue();
        chartHint.setVisible(true);
        if (marker == null) {
            chart.setVisible(false);
            chartHint.setText(loc.getValue(NM_L.MSG_NO_MARKER_RESULTS));
            return;
        }
        try {
            List<LabReportService.Point> points = labReportService.history(marker.code()).stream()
                    .filter(p -> p.result().value() != null).toList();
            if (points.isEmpty()) {
                chart.setVisible(false);
                chartHint.setText(loc.getValue(NM_L.MSG_NO_MARKER_RESULTS));
                return;
            }
            String unit = points.getLast().result().unit();
            Map<LocalDate, Double> values = new LinkedHashMap<>();
            Map<LocalDate, Double> lows = new LinkedHashMap<>();
            Map<LocalDate, Double> highs = new LinkedHashMap<>();
            int skipped = 0;
            for (LabReportService.Point point : points) {
                if (!Objects.equals(unit, point.result().unit())) {
                    skipped++;
                    continue;
                }
                values.put(point.day(), point.result().value());
                if (point.result().low() != null) {
                    lows.put(point.day(), point.result().low());
                }
                if (point.result().high() != null) {
                    highs.put(point.day(), point.result().high());
                }
            }
            LineChart line = new LineChart(points.getFirst().day(), points.getLast().day(), loc.getLocale())
                    .bridgeGaps()
                    .add(name(marker), unit == null ? "" : unit, RingChart.Color.SERIES_1.getFill(), values);
            if (!lows.isEmpty()) {
                line.add(loc.getValue(NM_L.LABEL_RANGE_LOW), unit == null ? "" : unit, RANGE_COLOR, lows);
            }
            if (!highs.isEmpty()) {
                line.add(loc.getValue(NM_L.LABEL_RANGE_HIGH), unit == null ? "" : unit, RANGE_COLOR, highs);
            }
            chart.setVisible(true);
            chart.setChartConfig(line.toJson());
            chartHint.setText(skipped == 0 ? "" : loc.getValue(NM_L.MSG_MARKER_OTHER_UNITS).formatted(skipped));
            chartHint.setVisible(skipped > 0);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Shows the report in the editor (a new one when it has no id). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "report", type = LabReport.class)},
            locals = {@APILocals(name = "row", type = BloodworkPart.ResultRow.class),
                    @APILocals(name = "result", type = LabResult.class)})
    private void edit(LabReport report) {
        edited = report;
        title.setText(report.getId() == null ? loc.getValue(NM_L.LABEL_NEW_REPORT) : date(report.getDay())
                + (report.getLab() == null ? "" : " · " + report.getLab()));
        day.setInvalid(false);
        day.setValue(report.getDay());
        time.setValue(report.getTime());
        lab.setValue(report.getLab() == null ? "" : report.getLab());
        note.setValue(report.getNote() == null ? "" : report.getNote());
        for (ResultRow row : resultRows) {
            rows.remove(row);
        }
        resultRows.clear();
        for (LabResult result : report.getResults()) {
            addRow(result);
        }
        if (report.getResults().isEmpty()) {
            addRow(null);
        }
        pending.clear();
        fileUpload.clearFileList();
        showFiles();
        delete.setVisible(report.getId() != null);
        editor.setVisible(true);
    }

    /** A file added in the editor: kept with the report when it is saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "data", type = byte[].class)},
            locals = {@APILocals(name = "e", type = IOException.class)})
    private void addFile(String name, byte[] data) {
        if (Documents.isPdf(data)) {
            pending.put(name, data);
        } else {
            try {
                pending.put(name, PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE));
            } catch (IOException e) {
                Notification.show(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(name));
                return;
            }
        }
        showFiles();
    }

    /** The report's files (each opens in a new tab) and the ones added but not saved yet, each with a remove button. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "resource", type = Resource.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "name", type = String.class)})
    private void showFiles() {
        files.removeAll();
        try {
            if (edited != null && edited.getId() != null) {
                for (Resource resource : labReportService.files(edited)) {
                    files.add(fileLine(fileLink(resource), () -> removeSaved(resource)));
                }
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        for (String name : List.copyOf(pending.keySet())) {
            files.add(fileLine(new Span(loc.getValue(NM_L.MSG_FILE_NOT_SAVED).formatted(name)), () -> {
                pending.remove(name);
                showFiles();
            }));
        }
        files.setVisible(files.getComponentCount() > 0);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "shown", type = Component.class),
                    @APIParameter(name = "remove", type = Runnable.class)},
            locals = {@APILocals(name = "button", type = Button.class),
                    @APILocals(name = "line", type = Div.class)})
    private Component fileLine(Component shown, Runnable remove) {
        Button button = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> remove.run());
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
        button.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        Div line = new Div(VaadinIcon.FILE_TEXT_O.create(), shown, button);
        line.addClassName(NomdCssStyles.BLOODWORK_FILE);
        return line;
    }

    /** A link that opens the file in a new tab. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Anchor.class),
            parameters = {@APIParameter(name = "resource", type = Resource.class)},
            locals = {@APILocals(name = "name", type = String.class),
                    @APILocals(name = "link", type = Anchor.class)})
    private Anchor fileLink(Resource resource) {
        String name = resource.getOriginalName() == null || resource.getOriginalName().isBlank() ? resource.getUuid()
                : resource.getOriginalName();
        Anchor link = new Anchor(new InputStreamDownloadHandler((InputStreamDownloadCallback) event -> {
            byte[] data;
            try {
                data = resourceService.getResourceData(resource);
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException(e);
            }
            return new DownloadResponse(new ByteArrayInputStream(data),
                    name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_"),
                    resource.getMimeType() == null ? "application/octet-stream" : resource.getMimeType(), data.length);
        }).inline(), name);
        link.setTarget(AnchorTarget.BLANK);
        return link;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "resource", type = Resource.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void removeSaved(Resource resource) {
        try {
            edited = labReportService.removeFile(edited, resource.getUuid());
            showFiles();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "result", type = LabResult.class)},
            locals = {@APILocals(name = "row", type = ResultRow.class)})
    private void addRow(LabResult result) {
        ResultRow row = new ResultRow(this, markers, result);
        resultRows.add(row);
        rows.add(row);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "row", type = ResultRow.class)})
    void removeRow(ResultRow row) {
        resultRows.remove(row);
        rows.remove(row);
    }

    /** The last result of the marker, for a new row's unit and range; {@code null} when it has none. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = LabResult.class),
            parameters = {@APIParameter(name = "code", type = String.class)},
            locals = {@APILocals(name = "history", type = List.class),
                    @APILocals(name = "e", type = Exception.class)})
    LabResult lastResult(String code) {
        try {
            List<LabReportService.Point> history = labReportService.history(code);
            return history.isEmpty() ? null : history.getLast().result();
        } catch (Exception e) {
            return null;
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Localization.class))
    Localization loc() {
        return loc;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "results", type = List.class),
                    @APILocals(name = "row", type = BloodworkPart.ResultRow.class),
                    @APILocals(name = "result", type = LabResult.class),
                    @APILocals(name = "added", type = List.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        try {
            if (day.getValue() == null) {
                day.setInvalid(true);
                Notification.show(loc.getValue(NM_L.ERROR_LAB_REPORT_NO_DAY));
                return;
            }
            List<LabResult> results = new ArrayList<>();
            for (ResultRow row : resultRows) {
                if (row.isEmpty()) {
                    continue;
                }
                LabResult result = row.result();
                if (result == null) {
                    Notification.show(loc.getValue(NM_L.ERROR_LAB_RESULT_NO_MARKER));
                    return;
                }
                results.add(result);
            }
            edited.setDay(day.getValue());
            edited.setTime(time.getValue());
            edited.setLab(lab.getValue());
            edited.setNote(note.getValue());
            edited.setResults(results);
            List<LabReportService.NewFile> added = new ArrayList<>();
            pending.forEach((name, data) -> added.add(new LabReportService.NewFile(name, data)));
            edited = labReportService.saveReport(edited, added);
            Notification.show(loc.getValue(NM_L.MSG_LAB_REPORT_SAVED));
            refresh();
            edit(edited);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    private void confirmDelete() {
        if (edited == null || edited.getId() == null) {
            return;
        }
        ConfirmDialog.show(String.format(loc.getValue(NM_L.MSG_LAB_REPORT_DELETE), date(edited.getDay())), () -> {
            try {
                labReportService.delete(edited, false);
                edited = null;
                editor.setVisible(false);
                refresh();
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        });
    }

    /** The report the model filled from files: opened unsaved with its files, for the user to check and save. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "report", type = LabReport.class),
                    @APIParameter(name = "read", type = List.class)},
            locals = {@APILocals(name = "file", type = LabReportService.NewFile.class)})
    private void filled(LabReport report, List<LabReportService.NewFile> read) {
        edit(report);
        for (LabReportService.NewFile file : read) {
            pending.put(file.name(), file.content());
        }
        showFiles();
        Notification.show(loc.getValue(NM_L.MSG_LAB_REPORT_FILLED));
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void markersChanged() {
        try {
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: the reports listed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<LabReport> reportsForTest() {
        return reports.getGenericDataView().getItems().toList();
    }

    /** For tests: opens the report (a new one when it has no id) in the editor. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "report", type = LabReport.class)})
    public void editForTest(LabReport report) {
        edit(report);
    }

    /** For tests: fills the editor's day and its first row (marker by code or a new name, value) and saves. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "taken", type = LocalDate.class),
                    @APIParameter(name = "marker", type = String.class),
                    @APIParameter(name = "value", type = String.class)})
    public void saveForTest(LocalDate taken, String marker, String value) {
        day.setValue(taken);
        if (marker != null) {
            resultRows.getFirst().fillForTest(marker, value);
        }
        save();
    }

    /** For tests: adds a file as if uploaded in the editor. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "name", type = String.class),
                    @APIParameter(name = "data", type = byte[].class)})
    public void addFileForTest(String name, byte[] data) {
        addFile(name, data);
    }

    /** For tests: the report in the editor. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = LabReport.class))
    public LabReport editedForTest() {
        return edited;
    }

    /** For tests: the marker graphed and whether the graph is shown. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class))
    public String plottedForTest() {
        return chart.isVisible() && plotted.getValue() != null ? plotted.getValue().code() : null;
    }

    /** A result in the editor: its marker, value, unit and range, with a mark when the value is out of range. */
    static class ResultRow extends Div {

        private final BloodworkPart part;
        private final ComboBox<LabReportService.Marker> marker = new ComboBox<>();
        private final TextField value = new TextField();
        private final TextField unit = new TextField();
        private final TextField low = new TextField();
        private final TextField high = new TextField();
        private final Span flag = new Span();
        private final String printed;
        private List<LabReportService.Marker> items;

        ResultRow(BloodworkPart part, List<LabReportService.Marker> markers, LabResult result) {
            this.part = part;
            this.printed = result == null ? null : result.name();
            addClassName(NomdCssStyles.BLOODWORK_ROW);
            Localization loc = part.loc();
            marker.setItemLabelGenerator(part::name);
            marker.setAllowCustomValue(true);
            marker.setPlaceholder(loc.getValue(NM_L.LABEL_MARKER));
            marker.addCustomValueSetListener(e -> pickNew(e.getDetail()));
            marker.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    picked(e.getValue());
                }
            });
            if (printed != null) {
                marker.setTooltipText(printed);
            }
            for (TextField field : List.of(value, unit, low, high)) {
                field.setValueChangeMode(com.vaadin.flow.data.value.ValueChangeMode.ON_BLUR);
                field.addValueChangeListener(e -> showFlag());
            }
            value.addClassName(NomdCssStyles.BLOODWORK_NUMBER);
            low.addClassName(NomdCssStyles.BLOODWORK_NUMBER);
            high.addClassName(NomdCssStyles.BLOODWORK_NUMBER);
            flag.addClassName(NomdCssStyles.BLOODWORK_FLAG);
            Button remove = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> part.removeRow(this));
            remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
            remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
            Div valueBox = new Div(value, flag);
            valueBox.addClassName(NomdCssStyles.BLOODWORK_VALUE);
            add(marker, valueBox, unit, low, high, remove);
            markers(markers);
            if (result != null) {
                LabReportService.Marker of = result.marker() == null ? newMarker(result.name()) : find(result.marker());
                if (of == null) {
                    // a marker of the user's removed since: shown by the name the report printed
                    of = newMarker(result.name() == null ? result.marker() : result.name());
                }
                show(of);
                value.setValue(result.value() != null ? part.number(result.value())
                        : result.text() == null ? "" : result.text());
                unit.setValue(result.unit() == null ? "" : result.unit());
                low.setValue(part.number(result.low()));
                high.setValue(part.number(result.high()));
            }
            showFlag();
        }

        /** The markers to pick from, the one picked kept. */
        void markers(List<LabReportService.Marker> markers) {
            LabReportService.Marker picked = marker.getValue();
            items = new ArrayList<>(markers);
            if (picked != null && picked.code() == null) {
                items.add(picked);
            }
            marker.setItems(items);
            if (picked != null) {
                LabReportService.Marker same = picked.code() == null ? picked : find(picked.code());
                if (same == null && picked.own() != null) {
                    // saved as one of the user's markers meanwhile
                    same = items.stream().filter(m -> m.own() != null && m.own().name()
                            .equalsIgnoreCase(picked.own().name())).findFirst().orElse(picked);
                }
                show(same);
            }
        }

        private LabReportService.Marker find(String code) {
            return items.stream().filter(m -> code.equals(m.code())).findFirst().orElse(null);
        }

        private LabReportService.Marker newMarker(String name) {
            if (name == null || name.isBlank()) {
                return null;
            }
            LabReportService.Marker existing = items.stream().filter(m -> m.own() != null && m.code() != null
                    && m.own().name().equalsIgnoreCase(name.strip())).findFirst().orElse(null);
            return existing != null ? existing
                    : new LabReportService.Marker(null, null, new OwnLabMarker(null, name.strip(), null, null));
        }

        private void show(LabReportService.Marker shown) {
            if (shown != null && shown.code() == null && !items.contains(shown)) {
                items.add(shown);
                marker.setItems(items);
            }
            marker.setValue(shown);
        }

        /** A name typed that is no marker: a new marker of the user's, made when the report is saved. */
        private void pickNew(String name) {
            LabReportService.Marker made = newMarker(name);
            if (made != null) {
                show(made);
                picked(made);
            }
        }

        /** A marker picked: the unit and range of its last result (else its usual unit) fill the empty fields. */
        private void picked(LabReportService.Marker picked) {
            if (picked == null) {
                return;
            }
            LabResult last = picked.code() == null ? null : part.lastResult(picked.code());
            if (unit.isEmpty()) {
                String usual = last != null && last.unit() != null ? last.unit() : picked.unit();
                unit.setValue(usual == null ? "" : usual);
            }
            if (last != null && low.isEmpty() && high.isEmpty()) {
                low.setValue(part.number(last.low()));
                high.setValue(part.number(last.high()));
            }
        }

        private void showFlag() {
            LabResult shown = new LabResult(null, null, parse(value.getValue()), null, null, parse(low.getValue()),
                    parse(high.getValue()));
            Localization loc = part.loc();
            flag.removeClassNames(NomdCssStyles.BLOODWORK_FLAG_LOW, NomdCssStyles.BLOODWORK_FLAG_HIGH);
            switch (shown.flag()) {
                case LOW -> {
                    flag.setText("↓");
                    flag.setTitle(loc.getValue(NM_L.LABEL_BELOW_RANGE));
                    flag.addClassName(NomdCssStyles.BLOODWORK_FLAG_LOW);
                }
                case HIGH -> {
                    flag.setText("↑");
                    flag.setTitle(loc.getValue(NM_L.LABEL_ABOVE_RANGE));
                    flag.addClassName(NomdCssStyles.BLOODWORK_FLAG_HIGH);
                }
                default -> {
                    flag.setText("");
                    flag.setTitle("");
                }
            }
        }

        /** Whether nothing is written in the row (it is left out). */
        boolean isEmpty() {
            return value.getValue().isBlank();
        }

        /** The row's result; {@code null} when it has a value but no marker. */
        LabResult result() {
            LabReportService.Marker picked = marker.getValue();
            if (picked == null) {
                return null;
            }
            Double number = parse(value.getValue());
            String text = number == null ? value.getValue().strip() : null;
            String name = picked.code() == null ? picked.own().name() : printed;
            return new LabResult(picked.code(), name, number, text, unit.getValue().isBlank() ? null
                    : unit.getValue().strip(), parse(low.getValue()), parse(high.getValue()));
        }

        void fillForTest(String code, String written) {
            LabReportService.Marker found = find(code);
            if (found != null) {
                show(found);
                picked(found);
            } else {
                pickNew(code);
            }
            value.setValue(written);
        }
    }
}
