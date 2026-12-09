package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.github.enerccio.nomd.ui.components.FormulaField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Records a measurement on the day, or changes one: weight, body fat or waist with its value, or photos of the body
 * (each a measurement of its own), and the time. Device metrics (heart rate, sleep...) come from imports; one of them
 * can still be changed here.
 */
@Configurable(preConstruction = true)
@Extendable
public class BiometricDialog extends Dialog {

    /** A photo picked and not saved yet. */
    private record Photo(String name, byte[] content) {
    }

    @Autowired
    private Localization loc;

    @Autowired
    private BiometricService biometricService;

    private final LocalDate day;
    private final Biometric biometric;
    private final Runnable onSaved;
    private final Select<String> metric = new Select<>();
    private final FormulaField value = new FormulaField();
    private final TimePicker time = new TimePicker();
    private final Span unit = new Span();
    private final Upload upload = new Upload();
    private final Span picked = new Span();
    private final List<Photo> photos = new ArrayList<>();
    private final Checkbox photoPrivate = new Checkbox();

    /**
     * @param biometric the measurement to change, {@code null} for a new one
     */
    public BiometricDialog(LocalDate day, Biometric biometric, Runnable onSaved) {
        this.day = day;
        this.biometric = biometric;
        this.onSaved = onSaved;
        create();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "codes", type = List.class),
                    @APILocals(name = "handler", type = InMemoryUploadHandler.class),
                    @APILocals(name = "photoRow", type = Div.class),
                    @APILocals(name = "row", type = Div.class),
                    @APILocals(name = "save", type = Button.class),
                    @APILocals(name = "cancel", type = Button.class)})
    private void create() {
        setHeaderTitle(loc.getValue(biometric == null ? NM_L.LABEL_ADD_BIOMETRIC : NM_L.LABEL_EDIT_MEASUREMENT));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        metric.setLabel(loc.getValue(NM_L.LABEL_METRIC));
        List<String> codes = new ArrayList<>(BiometricNames.MANUAL);
        if (biometric != null && !codes.contains(biometric.getMetric())) {
            codes.add(biometric.getMetric());
        }
        metric.setItems(codes);
        metric.setItemLabelGenerator(code -> BiometricNames.name(loc, code));
        value.setLabel(loc.getValue(NM_L.LABEL_VALUE));
        value.setSuffixComponent(unit);
        time.setLabel(loc.getValue(NM_L.LABEL_TIME));
        time.setStep(Duration.ofMinutes(5));

        InMemoryUploadHandler handler = new InMemoryUploadHandler((metadata, data) -> {
            photos.add(new Photo(metadata.fileName(), data));
            picked.setText(photos.size() + " × " + loc.getValue(NM_L.ENUM_METRIC_BODY_PHOTO));
        });
        upload.setUploadHandler(handler);
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp", ".gif");
        upload.setUploadButton(new Button(loc.getValue(NM_L.LABEL_ADD_PHOTOS), VaadinIcon.CAMERA.create()));
        upload.addClassName(NomdCssStyles.DIARY_PHOTO_UPLOAD);
        JavascriptLibrary.forwardPastedImages(getElement(), upload.getElement());
        photoPrivate.setLabel(loc.getValue(NM_L.LABEL_PRIVATE_PHOTO));
        photoPrivate.setHelperText(loc.getValue(NM_L.MSG_PRIVATE_PHOTO_HINT));
        Div photoRow = new Div(upload, picked, photoPrivate);
        photoRow.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);

        metric.addValueChangeListener(e -> {
            boolean photo = Biometric.BODY_PHOTO.equals(e.getValue());
            unit.setText(BiometricNames.unit(e.getValue()) == null ? "" : BiometricNames.unit(e.getValue()));
            value.setVisible(!photo);
            photoRow.setVisible(photo);
        });
        if (biometric == null) {
            time.setValue(LocalDate.now().equals(day) ? LocalTime.now().withSecond(0).withNano(0) : LocalTime.NOON);
            metric.setValue(Biometric.WEIGHT);
        } else {
            time.setValue(biometric.getMeasuredAt().toInstant().atZone(ZoneId.systemDefault()).toLocalTime()
                    .withSecond(0).withNano(0));
            metric.setValue(biometric.getMetric());
            metric.setReadOnly(true);
            value.setValue(biometric.getValue());
            photoPrivate.setValue(biometric.isPhotoPrivate());
            // a photo is replaced by deleting it and adding another
            upload.setVisible(false);
        }
        Div row = new Div(metric, value, time);
        row.addClassName(NomdCssStyles.DIARY_DIALOG_ROW);
        add(row, photoRow);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        Button cancel = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        getFooter().add(cancel, save);
        // disabled once the dialog closes: a double click runs it once
        DialogShortcuts.submitWith(save);
        value.focus();
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "at", type = Date.class),
                    @APILocals(name = "changed", type = Biometric.class),
                    @APILocals(name = "photo", type = BiometricDialog.Photo.class),
                    @APILocals(name = "e", type = BiometricDialog.MissingValue.class),
                    @APILocals(name = "e", type = IllegalArgumentException.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        boolean isPhoto = Biometric.BODY_PHOTO.equals(metric.getValue());
        if (metric.getValue() == null) {
            return;
        }
        Date at = Date.from(day.atTime(time.getValue() == null ? LocalTime.NOON : time.getValue())
                .atZone(ZoneId.systemDefault()).toInstant());
        try {
            if (biometric != null) {
                Biometric changed = biometricService.change(biometric, isPhoto ? 0 : requireValue(), at);
                if (isPhoto && changed.isPhotoPrivate() != photoPrivate.getValue()) {
                    biometricService.setPhotoPrivate(changed, photoPrivate.getValue());
                }
            } else if (isPhoto) {
                if (photos.isEmpty()) {
                    Notification.warning(loc.getValue(NM_L.ERROR_NO_PHOTO));
                    return;
                }
                for (Photo photo : photos) {
                    biometricService.recordPhoto(photo.name(), photo.content(), at, photoPrivate.getValue());
                }
            } else {
                biometricService.record(metric.getValue(), requireValue(), BiometricNames.unit(metric.getValue()), at);
            }
            close();
            onSaved.run();
        } catch (MissingValue e) {
            value.setInvalid(true);
        } catch (IllegalArgumentException e) {
            Notification.error(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "0.1.0",
            returns = @APIReturn(type = double.class))
    private double requireValue() {
        if (value.getValue() == null) {
            throw new MissingValue();
        }
        return value.getValue();
    }

    /** The value field is empty. */
    private static final class MissingValue extends RuntimeException {
    }
}
