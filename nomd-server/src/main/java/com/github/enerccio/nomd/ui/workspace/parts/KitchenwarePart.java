package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.github.enerccio.nomd.ui.workspace.Workspace;
import com.github.enerccio.nomd.ui.workspace.WorkspaceComponent;
import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

/**
 * The user's kitchenware: a list of the pieces with their photos and empty weights, and the one picked (or a new one)
 * in an editor beside it: name, photo, empty weight and the lid's. A piece can also be read from photos by the
 * language model ({@link KitchenwarePhotoDialog}).
 */
@Configurable
@Extendable
public class KitchenwarePart implements WorkspaceComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private ResourceService resourceService;

    private final Workspace workspace;
    private final Grid<Cookware> pieces = new Grid<>();
    private final Span empty = new Span();
    private final Div editor = new Div();
    private final H3 title = new H3();
    private final Div photoBox = new Div();
    private final Upload upload = new Upload();
    private final TextField name = new TextField();
    private final NumberField emptyWeight = new NumberField();
    private final NumberField lidWeight = new NumberField();
    private final Button delete = new Button();
    private Cookware edited;
    private String photoName;
    private byte[] photo;

    public KitchenwarePart(Workspace workspace) {
        this.workspace = workspace;
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "create", type = Button.class),
                    @APILocals(name = "fromPhotos", type = Button.class),
                    @APILocals(name = "buttons", type = Div.class),
                    @APILocals(name = "list", type = Div.class),
                    @APILocals(name = "layout", type = Div.class)})
    public Component create() throws Exception {
        Span hint = new Span(loc.getValue(NM_L.MSG_KITCHENWARE_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Button create = new Button(loc.getValue(NM_L.LABEL_NEW_PIECE), VaadinIcon.PLUS.create(),
                e -> edit(new Cookware()));
        Button fromPhotos = new Button(loc.getValue(NM_L.LABEL_PIECE_FROM_PHOTOS), VaadinIcon.CAMERA.create(),
                e -> new KitchenwarePhotoDialog(this::readFromPhotos).open());
        Div buttons = new Div(create, fromPhotos);
        buttons.addClassName(NomdCssStyles.KITCHENWARE_BUTTONS);
        pieces.addComponentColumn(this::thumbnail).setWidth("4.5em").setFlexGrow(0);
        pieces.addColumn(Cookware::getName).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1);
        pieces.addColumn(piece -> grams(piece.getEmptyWeight())).setHeader(loc.getValue(NM_L.LABEL_EMPTY_WEIGHT))
                .setAutoWidth(true).setFlexGrow(0);
        pieces.addColumn(piece -> grams(piece.getLidWeight())).setHeader(loc.getValue(NM_L.LABEL_LID_WEIGHT))
                .setAutoWidth(true).setFlexGrow(0);
        pieces.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_WRAP_CELL_CONTENT);
        pieces.setAllRowsVisible(true);
        pieces.addItemClickListener(e -> edit(e.getItem()));
        empty.setText(loc.getValue(NM_L.MSG_NO_KITCHENWARE));
        empty.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Div list = new Div(hint, buttons, pieces, empty);
        list.addClassName(NomdCssStyles.SUPPLEMENTS_LIST);

        createEditor();
        Div layout = new Div(list, editor);
        layout.addClassNames(NomdCssStyles.SUPPLEMENTS_PART, CssStyles.OVERFLOW_AUTO);
        refresh();
        return layout;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "handler", type = InMemoryUploadHandler.class),
                    @APILocals(name = "weights", type = Div.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "buttons", type = Div.class)})
    private void createEditor() {
        title.addClassName(NomdCssStyles.SUPPLEMENTS_TITLE);
        photoBox.addClassName(NomdCssStyles.KITCHENWARE_PHOTO);
        InMemoryUploadHandler handler = new InMemoryUploadHandler((metadata, data) -> pickPhoto(metadata.fileName(),
                data));
        upload.setUploadHandler(handler);
        upload.setMaxFiles(1);
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_CHANGE_PHOTO), VaadinIcon.CAMERA.create()));
        upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(editor.getElement(), upload.getElement(), true);
        name.setLabel(loc.getValue(L.LABEL_NAME));
        name.setRequired(true);
        name.setWidthFull();
        weightField(emptyWeight, NM_L.LABEL_EMPTY_WEIGHT);
        weightField(lidWeight, NM_L.LABEL_LID_WEIGHT);
        Div weights = new Div(emptyWeight, lidWeight);
        weights.addClassName(NomdCssStyles.SUPPLEMENTS_FIELDS);

        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        delete.setText(loc.getValue(L.LABEL_DELETE));
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        delete.addClickListener(e -> confirmDelete());
        Div buttons = new Div(delete, save);
        buttons.addClassName(NomdCssStyles.SUPPLEMENTS_BUTTONS);

        editor.add(title, photoBox, upload, name, weights, buttons);
        editor.addClassName(NomdCssStyles.SUPPLEMENTS_EDITOR);
        editor.setVisible(false);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "field", type = NumberField.class),
                    @APIParameter(name = "label", type = NM_L.class)})
    private void weightField(NumberField field, NM_L label) {
        field.setLabel(loc.getValue(label));
        field.setMin(0);
        field.setSuffixComponent(new Span("g"));
        field.setClearButtonVisible(true);
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "all", type = List.class)})
    public void refresh() throws Exception {
        List<Cookware> all = cookwareService.findPieces();
        pieces.setItems(all);
        pieces.setVisible(!all.isEmpty());
        empty.setVisible(all.isEmpty());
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

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "value", type = Double.class)})
    private String grams(Double value) {
        return value == null ? "–" : NutrientFormat.format(value, "g", loc.getLocale());
    }

    /** A small picture of the piece in the list. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "piece", type = Cookware.class)},
            locals = {@APILocals(name = "image", type = Image.class)})
    private Component thumbnail(Cookware piece) {
        Image image = image(piece);
        if (image == null) {
            return new Span();
        }
        image.addClassName(NomdCssStyles.KITCHENWARE_THUMBNAIL);
        return image;
    }

    /** The piece's photo, {@code null} without one. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Image.class),
            parameters = {@APIParameter(name = "piece", type = Cookware.class)},
            locals = {@APILocals(name = "resource", type = Resource.class),
                    @APILocals(name = "stream", type = StreamResource.class),
                    @APILocals(name = "e", type = Exception.class)})
    private Image image(Cookware piece) {
        try {
            Resource resource = cookwareService.photo(piece);
            if (resource == null) {
                return null;
            }
            StreamResource stream = new StreamResource(resource.getUuid() + "." + resource.getMimeType()
                    .substring(resource.getMimeType().indexOf('/') + 1), () -> {
                try {
                    return new ByteArrayInputStream(resourceService.getResourceData(resource));
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            });
            stream.setContentType(resource.getMimeType());
            return new Image(stream, piece.getName());
        } catch (Exception e) {
            return null;
        }
    }

    /** Shows the piece in the editor (a new one when it has no id). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "piece", type = Cookware.class)},
            locals = {@APILocals(name = "image", type = Image.class)})
    private void edit(Cookware piece) {
        edited = piece;
        photoName = null;
        photo = null;
        upload.clearFileList();
        title.setText(piece.getId() == null ? loc.getValue(NM_L.LABEL_NEW_PIECE) : piece.getName());
        name.setValue(piece.getName() == null ? "" : piece.getName());
        emptyWeight.setValue(piece.getEmptyWeight());
        lidWeight.setValue(piece.getLidWeight());
        photoBox.removeAll();
        Image image = piece.getId() == null ? null : image(piece);
        if (image != null) {
            photoBox.add(image);
        }
        photoBox.setVisible(image != null);
        delete.setVisible(piece.getId() != null);
        editor.setVisible(true);
    }

    /** A photo picked: shown, and kept with the piece when it is saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "fileName", type = String.class),
                    @APIParameter(name = "data", type = byte[].class)},
            locals = {@APILocals(name = "e", type = IOException.class),
                    @APILocals(name = "shown", type = byte[].class),
                    @APILocals(name = "stream", type = StreamResource.class)})
    private void pickPhoto(String fileName, byte[] data) {
        try {
            photo = PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE);
            photoName = fileName;
        } catch (IOException e) {
            Notification.show(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(fileName));
            return;
        }
        byte[] shown = photo;
        StreamResource stream = new StreamResource("photo.jpg", () -> new ByteArrayInputStream(shown));
        stream.setContentType("image/jpeg");
        photoBox.removeAll();
        photoBox.add(new Image(stream, fileName));
        photoBox.setVisible(true);
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        try {
            String text = name.getValue() == null ? "" : name.getValue().strip();
            if (text.isEmpty()) {
                name.setInvalid(true);
                Notification.show(loc.getValue(NM_L.ERROR_PIECE_NAME_EMPTY));
                return;
            }
            if (emptyWeight.getValue() != null && emptyWeight.getValue() < 0
                    || lidWeight.getValue() != null && lidWeight.getValue() < 0) {
                Notification.show(loc.getValue(NM_L.ERROR_NEGATIVE_WEIGHT));
                return;
            }
            edited.setName(text);
            edited.setEmptyWeight(emptyWeight.getValue());
            edited.setLidWeight(lidWeight.getValue());
            edited = cookwareService.savePiece(edited, photoName, photo);
            Notification.show(loc.getValue(NM_L.MSG_PIECE_SAVED));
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
        ConfirmDialog.show(String.format(loc.getValue(NM_L.MSG_PIECE_DELETE), edited.getName()), () -> {
            try {
                cookwareService.delete(edited, false);
                edited = null;
                editor.setVisible(false);
                refresh();
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        });
    }

    /** The pieces the model saved from photos: listed, the first opened to be checked. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "saved", type = List.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void readFromPhotos(List<Cookware> saved) {
        try {
            refresh();
            if (!saved.isEmpty()) {
                edit(saved.getFirst());
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: the pieces listed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<Cookware> piecesForTest() {
        return pieces.getGenericDataView().getItems().toList();
    }

    /** For tests: opens the piece (a new one when it has no id) in the editor. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "piece", type = Cookware.class)})
    public void editForTest(Cookware piece) {
        edit(piece);
    }

    /** For tests: fills the editor, with a photo when given, and saves. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "pieceName", type = String.class),
                    @APIParameter(name = "emptyGrams", type = Double.class),
                    @APIParameter(name = "lidGrams", type = Double.class),
                    @APIParameter(name = "picture", type = byte[].class)})
    public void saveForTest(String pieceName, Double emptyGrams, Double lidGrams, byte[] picture) {
        name.setValue(pieceName);
        emptyWeight.setValue(emptyGrams);
        lidWeight.setValue(lidGrams);
        if (picture != null) {
            pickPhoto("photo.png", picture);
        }
        save();
    }

    /** For tests: the piece in the editor. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Cookware.class))
    public Cookware editedForTest() {
        return edited;
    }
}
