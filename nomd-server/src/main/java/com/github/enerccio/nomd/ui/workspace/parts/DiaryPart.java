package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.service.CronometerImportService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.nio.charset.StandardCharsets;

/**
 * The food diary, the first part of the workspace. A placeholder until the diary's UI exists (see {@code DESIGN.md},
 * roadmap step 2); for now it imports the custom foods and recipes read from Cronometer.
 */
@Configurable
@Extendable
public class DiaryPart implements WorkspaceComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private CronometerImportService cronometerImportService;

    private UnorderedList importWarnings;

    private final Workspace workspace;

    public DiaryPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "layout", type = VerticalLayout.class),
                    @APILocals(name = "upload", type = Upload.class)})
    @Override
    public Component create() throws Exception {
        VerticalLayout layout = new VerticalLayout();
        layout.setSizeFull();
        layout.add(new H2(loc.getValue(NM_L.LABEL_DIARY)));
        layout.add(new Paragraph(loc.getValue(NM_L.MSG_DIARY_NOT_YET)));

        layout.add(new H3(loc.getValue(NM_L.LABEL_IMPORT_CRONOMETER)));
        layout.add(new Paragraph(loc.getValue(NM_L.MSG_CRONOMETER_IMPORT_HINT)));
        Upload upload = new Upload(new InMemoryUploadHandler((metadata, data) -> importCronometer(data)));
        upload.setAcceptedFileExtensions(".json");
        upload.setMaxFileSize(32 * 1024 * 1024);
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_IMPORT_CRONOMETER)));
        upload.setDropLabel(new Span());
        importWarnings = new UnorderedList();
        importWarnings.setVisible(false);
        layout.add(upload, importWarnings);
        return layout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "data", type = byte[].class)},
            locals = {@APILocals(name = "result", type = CronometerImportService.Result.class),
                    @APILocals(name = "warning", type = String.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class),
                    @APILocals(name = "e", type = Exception.class)})
    protected void importCronometer(byte[] data) {
        try {
            CronometerImportService.Result result = cronometerImportService.importFile(new String(data, StandardCharsets.UTF_8));
            Notification.success(String.format(loc.getValue(NM_L.MSG_CRONOMETER_IMPORTED), result.foods(), result.recipes(),
                    result.placeholders(), result.warnings().size()), Notification.DURATION_LONGER);
            importWarnings.removeAll();
            for (String warning : result.warnings()) {
                importWarnings.add(new ListItem(warning));
            }
            importWarnings.setVisible(!result.warnings().isEmpty());
        } catch (IllegalArgumentException e) {
            Notification.error(String.format(loc.getValue(NM_L.ERROR_CRONOMETER_IMPORT), e.getMessage()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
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
