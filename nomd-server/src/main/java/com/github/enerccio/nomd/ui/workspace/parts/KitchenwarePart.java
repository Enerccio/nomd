package com.github.enerccio.nomd.ui.workspace.parts;

import java.time.format.FormatStyle;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.ui.components.CookwarePhotos;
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
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * The user's kitchenware: the stored recipes (what is in the fridge and the freezer: where, what is left, until when; a
 * click opens the recipe), a list of the pieces with their photos and empty weights, and the one picked (or a new one)
 * in an editor beside it: name, photos (with the lid and without, say), empty weight and the lid's. A piece can also be read from photos by the
 * language model ({@link KitchenwarePhotoDialog}); the weighing calculator ({@link WeighingDialog}) takes a piece's
 * weight off the scale's.
 */
@Configurable
@Extendable
public class KitchenwarePart implements WorkspaceComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private CookwareService cookwareService;

    private final CookwarePhotos photos = new CookwarePhotos();

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private BatchService batchService;

    private final Grid<Batch> stored = new Grid<>();
    private final Span storedEmpty = new Span();

    private final Workspace workspace;
    private final Grid<Cookware> pieces = new Grid<>();
    private final Span empty = new Span();
    private final Div editor = new Div();
    private final H3 title = new H3();
    private final Div photoBox = new Div();
    private final Upload upload = new Upload();
    private final TextField name = new TextField();
    private final FormulaField emptyWeight = new FormulaField();
    private final FormulaField lidWeight = new FormulaField();
    private final Button delete = new Button();
    private Cookware edited;
    /** The photos picked, by file name, added when the piece is saved. */
    private final java.util.LinkedHashMap<String, byte[]> added = new java.util.LinkedHashMap<>();
    /** The uuids of the piece's photos taken off, taken off when it is saved. */
    private final java.util.Set<String> removed = new java.util.HashSet<>();

    public KitchenwarePart(Workspace workspace) {
        this.workspace = workspace;
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "create", type = Button.class),
                    @APILocals(name = "fromPhotos", type = Button.class),
                    @APILocals(name = "calculator", type = Button.class),
                    @APILocals(name = "buttons", type = Div.class),
                    @APILocals(name = "storedTitle", type = Span.class),
                    @APILocals(name = "storedBlock", type = Div.class),
                    @APILocals(name = "list", type = Div.class),
                    @APILocals(name = "layout", type = Div.class)})
    public Component create() throws Exception {
        Span hint = new Span(loc.getValue(NM_L.MSG_KITCHENWARE_HINT));
        hint.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Button create = new Button(loc.getValue(NM_L.LABEL_NEW_PIECE), VaadinIcon.PLUS.create(),
                e -> edit(new Cookware()));
        Button fromPhotos = new Button(loc.getValue(NM_L.LABEL_PIECE_FROM_PHOTOS), VaadinIcon.CAMERA.create(),
                e -> new KitchenwarePhotoDialog(this::readFromPhotos).open());
        Button calculator = new Button(loc.getValue(NM_L.LABEL_WEIGHING_CALCULATOR), VaadinIcon.SCALE.create(),
                e -> new WeighingDialog(this::refreshQuietly).open());
        Div buttons = new Div(create, fromPhotos, calculator);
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
        Span storedTitle = new Span(loc.getValue(NM_L.LABEL_STORED_FOOD));
        storedTitle.addClassName(NomdCssStyles.SUPPLEMENTS_TITLE);
        stored.addColumn(batch -> batch.getRecipe().displayName(loc.getCurrentLanguage().code()))
                .setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1);
        stored.addColumn(this::where).setHeader(loc.getValue(NM_L.LABEL_STORAGE_PLACE)).setAutoWidth(true)
                .setFlexGrow(0);
        stored.addColumn(batch -> day(batch.getCookedOn())).setHeader(loc.getValue(NM_L.LABEL_MADE_ON))
                .setAutoWidth(true).setFlexGrow(0);
        stored.addComponentColumn(this::useBy).setHeader(loc.getValue(NM_L.LABEL_USE_BY)).setAutoWidth(true)
                .setFlexGrow(0);
        stored.addColumn(this::left).setHeader(loc.getValue(NM_L.LABEL_LEFT)).setAutoWidth(true).setFlexGrow(0);
        stored.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_WRAP_CELL_CONTENT);
        stored.setAllRowsVisible(true);
        stored.addItemClickListener(e -> workspace.openFood(e.getItem().getRecipe()));
        storedEmpty.setText(loc.getValue(NM_L.MSG_NOTHING_STORED));
        storedEmpty.addClassName(NomdCssStyles.DASHBOARD_HINT);
        Div storedBlock = new Div(storedTitle, stored, storedEmpty);
        storedBlock.addClassName(NomdCssStyles.KITCHENWARE_STORED);
        Div list = new Div(hint, buttons, pieces, empty);
        list.addClassName(NomdCssStyles.SUPPLEMENTS_LIST);

        createEditor();
        Div layout = new Div(storedBlock, list, editor);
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
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS), VaadinIcon.CAMERA.create()));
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
            parameters = {@APIParameter(name = "field", type = FormulaField.class),
                    @APIParameter(name = "label", type = NM_L.class)})
    private void weightField(FormulaField field, NM_L label) {
        field.setLabel(loc.getValue(label));
        field.setMin(0);
        field.setSuffixComponent(new Span("g"));
        field.setClearButtonVisible(true);
    }

    @Override
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "all", type = List.class),
                    @APILocals(name = "open", type = List.class)})
    public void refresh() throws Exception {
        List<Cookware> all = cookwareService.findPieces();
        pieces.setItems(all);
        pieces.setVisible(!all.isEmpty());
        empty.setVisible(all.isEmpty());
        List<Batch> open = batchService.findOpen().stream().filter(b -> !b.getRecipe().isDeleted()).toList();
        stored.setItems(open);
        stored.setVisible(!open.isEmpty());
        storedEmpty.setVisible(open.isEmpty());
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void refreshQuietly() {
        try {
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Where a stored recipe is: the fridge or the freezer, and its container. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "batch", type = Batch.class)},
            locals = {@APILocals(name = "place", type = String.class)})
    private String where(Batch batch) {
        String place = loc.getValue(batch.getPlace() == null ? NM_L.ENUM_STORAGE_PLACE_FRIDGE : batch.getPlace().getLabel());
        return batch.getCookware() == null || batch.getCookware().isDeleted() ? place
                : place + " · " + batch.getCookware().getName();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "day", type = LocalDate.class)})
    private String day(LocalDate day) {
        return day == null ? "–" : day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(loc.getLocale()));
    }

    /** The use-by day, marked once it has passed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Component.class),
            parameters = {@APIParameter(name = "batch", type = Batch.class)},
            locals = {@APILocals(name = "text", type = Span.class)})
    private Component useBy(Batch batch) {
        Span text = new Span(day(batch.getUseBy()));
        try {
            if (batchService.isExpired(batch)) {
                text.setText(day(batch.getUseBy()) + " · " + loc.getValue(NM_L.MSG_EXPIRED_TAG));
                text.addClassName(NomdCssStyles.RECIPE_STORAGE_EXPIRED);
            }
        } catch (Exception e) {
            // shown as not expired
        }
        return text;
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = String.class),
            parameters = {@APIParameter(name = "batch", type = Batch.class)},
            locals = {@APILocals(name = "e", type = Exception.class)})
    private String left(Batch batch) {
        try {
            return grams(batchService.remaining(batch));
        } catch (Exception e) {
            return "–";
        }
    }

    /** For tests: the stored recipes listed. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = List.class))
    public List<Batch> storedForTest() {
        return stored.getListDataView().getItems().toList();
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
            parameters = {@APIParameter(name = "piece", type = Cookware.class)})
    private Image image(Cookware piece) {
        return photos.image(piece);
    }

    /** Shows the piece in the editor (a new one when it has no id). */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "piece", type = Cookware.class)})
    private void edit(Cookware piece) {
        edited = piece;
        added.clear();
        removed.clear();
        upload.clearFileList();
        title.setText(piece.getId() == null ? loc.getValue(NM_L.LABEL_NEW_PIECE) : piece.getName());
        name.setValue(piece.getName() == null ? "" : piece.getName());
        emptyWeight.setValue(piece.getEmptyWeight());
        lidWeight.setValue(piece.getLidWeight());
        showPhotos();
        delete.setVisible(piece.getId() != null);
        editor.setVisible(true);
    }

    /**
     * The piece's photos and those picked, each with a button that takes it off (when the piece is saved); a click on
     * one of the piece's shows them all large.
     */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "resource", type = Resource.class),
                    @APILocals(name = "image", type = Image.class),
                    @APILocals(name = "e", type = Exception.class),
                    @APILocals(name = "picked", type = Map.Entry.class),
                    @APILocals(name = "shown", type = byte[].class),
                    @APILocals(name = "stream", type = StreamResource.class),
                    @APILocals(name = "key", type = String.class)})
    private void showPhotos() {
        photoBox.removeAll();
        try {
            if (edited.getId() != null) {
                for (Resource resource : cookwareService.photos(edited)) {
                    if (removed.contains(resource.getUuid())) {
                        continue;
                    }
                    Image image = photos.image(resource, edited.getName());
                    image.getElement().addEventListener("click", e -> photos.showLarge(edited));
                    photoBox.add(photoItem(image, () -> removed.add(resource.getUuid())));
                }
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        for (Map.Entry<String, byte[]> picked : added.entrySet()) {
            byte[] shown = picked.getValue();
            StreamResource stream = new StreamResource("photo.jpg", () -> new ByteArrayInputStream(shown));
            stream.setContentType("image/jpeg");
            String key = picked.getKey();
            photoBox.add(photoItem(new Image(stream, key), () -> added.remove(key)));
        }
        photoBox.setVisible(photoBox.getComponentCount() > 0);
    }

    /** A photo with a button that takes it off. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = Div.class),
            parameters = {@APIParameter(name = "image", type = Image.class),
                    @APIParameter(name = "remove", type = Runnable.class)},
            locals = {@APILocals(name = "off", type = Button.class),
                    @APILocals(name = "item", type = Div.class)})
    private Div photoItem(Image image, Runnable remove) {
        Button off = new Button(VaadinIcon.CLOSE_SMALL.create(), e -> {
            remove.run();
            showPhotos();
        });
        off.addThemeVariants(ButtonVariant.LUMO_ICON, ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_CONTRAST);
        off.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        off.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
        Div item = new Div(image, off);
        item.addClassName(NomdCssStyles.KITCHENWARE_PHOTO_ITEM);
        return item;
    }

    /** A photo picked: shown, and added to the piece's when it is saved. */
    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "fileName", type = String.class),
                    @APIParameter(name = "data", type = byte[].class)},
            locals = {@APILocals(name = "key", type = String.class),
                    @APILocals(name = "e", type = IOException.class)})
    private void pickPhoto(String fileName, byte[] data) {
        try {
            // the same name twice (photo.jpg from the camera) is two photos
            String key = fileName;
            for (int i = 2; added.containsKey(key); i++) {
                key = i + "-" + fileName;
            }
            added.put(key, PhotoLogDialog.scaled(data, PhotoLogDialog.MAX_SIDE));
        } catch (IOException e) {
            Notification.show(loc.getValue(NM_L.ERROR_NOT_AN_IMAGE).formatted(fileName));
            return;
        }
        showPhotos();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "text", type = String.class),
                    @APILocals(name = "picked", type = Map.Entry.class),
                    @APILocals(name = "photo", type = String.class),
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
            edited = cookwareService.savePiece(edited, null, null);
            for (Map.Entry<String, byte[]> picked : added.entrySet()) {
                edited = cookwareService.savePiece(edited, picked.getKey(), picked.getValue());
            }
            for (String photo : removed) {
                edited = cookwareService.removePhoto(edited, photo);
            }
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
