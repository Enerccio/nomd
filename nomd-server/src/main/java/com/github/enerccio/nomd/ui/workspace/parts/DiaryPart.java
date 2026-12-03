package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.nio.charset.StandardCharsets;

/**
 * The food diary, the first part of the workspace. A placeholder until the diary's UI exists (see {@code DESIGN.md},
 * roadmap step 2); for now it exports and imports the user's foods and recipes in nomd's foods file.
 */
@Configurable
@Extendable
public class DiaryPart implements WorkspaceComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private DataTransferService dataTransferService;

    private UnorderedList importWarnings;

    private final Workspace workspace;

    public DiaryPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = VerticalLayout.class),
                    @APILocals(name = "upload", type = Upload.class),
                    @APILocals(name = "download", type = Anchor.class)})
    @Override
    public Component create() throws Exception {
        VerticalLayout layout = new VerticalLayout();
        layout.setSizeFull();
        layout.add(new H2(loc.getValue(NM_L.LABEL_DIARY)));
        layout.add(new Paragraph(loc.getValue(NM_L.MSG_DIARY_NOT_YET)));

        layout.add(new H3(loc.getValue(NM_L.LABEL_YOUR_DATA)));
        layout.add(new Paragraph(loc.getValue(NM_L.MSG_DATA_TRANSFER_HINT)));
        Upload upload = new Upload(new InMemoryUploadHandler((metadata, data) -> importData(data)));
        upload.setAcceptedFileExtensions(".json");
        upload.setMaxFileSize(64 * 1024 * 1024);
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_IMPORT_DATA)));
        upload.setDropLabel(new Span());
        Anchor download = new Anchor(exportHandler(), "");
        download.getElement().setAttribute("download", true);
        download.add(new Button(loc.getValue(NM_L.LABEL_EXPORT_DATA)));
        importWarnings = new UnorderedList();
        importWarnings.setVisible(false);
        layout.add(new HorizontalLayout(upload, download), importWarnings);
        return layout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "data", type = byte[].class)},
            locals = {@APILocals(name = "result", type = DataTransferService.Result.class),
                    @APILocals(name = "warning", type = String.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class),
                    @APILocals(name = "e", type = Exception.class)})
    protected void importData(byte[] data) {
        try {
            DataTransferService.Result result = dataTransferService.importData(new String(data, StandardCharsets.UTF_8));
            Notification.success(String.format(loc.getValue(NM_L.MSG_DATA_IMPORTED), result.created(), result.updated(),
                    result.days(), result.entries(), result.biometrics(), result.exercises(), result.targets(),
                    result.warnings().size()), Notification.DURATION_LONGER);
            importWarnings.removeAll();
            for (String warning : result.warnings()) {
                importWarnings.add(new ListItem(warning));
            }
            importWarnings.setVisible(!result.warnings().isEmpty());
        } catch (IllegalArgumentException e) {
            Notification.error(String.format(loc.getValue(NM_L.ERROR_DATA_IMPORT), e.getMessage()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The user's data file, written while it is downloaded. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = DownloadHandler.class))
    protected DownloadHandler exportHandler() {
        return event -> {
            event.setFileName("nomd-" + java.time.LocalDate.now() + ".json");
            event.setContentType("application/json");
            try {
                event.getOutputStream().write(dataTransferService.exportData().getBytes(StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                throw e;
            } catch (Exception e) {
                throw new java.io.IOException(e);
            }
        };
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void refresh() throws Exception {
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabSwitched() throws Exception {
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabClosed() throws Exception {
    }

}
