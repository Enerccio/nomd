package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.repository.BiometricRepository;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.BiometricService;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.nomd.domain.webhook.WebhookEvents;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

public class BiometricServiceImpl extends ExtendableServiceImpl<Biometric, BiometricRepository> implements BiometricService {

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private ResourceService resourceService;

    // the webhooks' event of a new measurement
    @Autowired
    @Lazy
    private WebhookEvents webhookEvents;

    @Override
    @CommonTxReadOnly
    public List<Biometric> findRange(String metric, Date from, Date to) throws Exception {
        return getRepository().findRange(currentUser, metric, trackingStart.clamp(from), to);
    }

    @Override
    @CommonTxReadOnly
    public List<Biometric> findDay(LocalDate day) throws Exception {
        if (trackingStart.isHidden(day)) {
            return List.of();
        }
        ZoneId zone = ZoneId.systemDefault();
        return getRepository().findAllInRange(currentUser, Date.from(day.atStartOfDay(zone).toInstant()),
                Date.from(day.plusDays(1).atStartOfDay(zone).toInstant()));
    }

    @Override
    @CommonTx
    public Biometric change(Biometric biometric, double value, Date measuredAt) throws Exception {
        Biometric own = biometric == null || biometric.getUuid() == null ? null : findForUser(biometric.getUuid());
        if (own == null) {
            throw new IllegalArgumentException("Not a measurement of the user");
        }
        checkOpen(own.getMeasuredAt());
        checkOpen(measuredAt);
        own.setValue(value);
        own.setMeasuredAt(measuredAt);
        return save(own);
    }

    @Override
    @CommonTx
    public Biometric recordPhoto(String filename, byte[] content, Date measuredAt) throws Exception {
        // a method of its own, not a default of the interface: a default would call the other one past the transaction's proxy
        return recordPhoto(filename, content, measuredAt, false);
    }

    @Override
    @CommonTx
    public Biometric recordPhoto(String filename, byte[] content, Date measuredAt, boolean photoPrivate) throws Exception {
        checkOpen(measuredAt);
        Resource image = resourceService.uploadImage(filename, content);
        Biometric biometric = new Biometric();
        biometric.setMetric(Biometric.BODY_PHOTO);
        biometric.setValue(0);
        biometric.setMeasuredAt(measuredAt);
        biometric.setPhoto(image.getUuid());
        biometric.setPhotoPrivate(photoPrivate);
        biometric.setOrigin(EnergyProfileServiceImpl.MANUAL_ORIGIN);
        Biometric saved = save(biometric);
        resourceService.link(image, Biometric.class, saved.getId());
        webhookEvents.biometricRecorded(saved);
        return saved;
    }

    @Override
    @CommonTx
    public Biometric setPhotoPrivate(Biometric biometric, boolean photoPrivate) throws Exception {
        Biometric own = findForUser(biometric.getUuid());
        if (own == null || own.getPhoto() == null) {
            throw new IllegalArgumentException("Not a body photo of the user");
        }
        own.setPhotoPrivate(photoPrivate);
        return save(own);
    }

    @Override
    @CommonTxReadOnly
    public Biometric latest(String metric, Date before) throws Exception {
        Biometric latest = getRepository().findLatest(currentUser, metric, before);
        return latest == null || trackingStart.isHidden(latest.getMeasuredAt()) ? null : latest;
    }

    @Override
    @CommonTxReadOnly
    public Double weightOn(LocalDate day) throws Exception {
        ZoneId zone = ZoneId.systemDefault();
        Biometric weight = getRepository().findLatest(currentUser, Biometric.WEIGHT,
                Date.from(day.plusDays(1).atStartOfDay(zone).toInstant()));
        if (weight != null && trackingStart.isHidden(weight.getMeasuredAt())) {
            weight = null;
        }
        if (weight == null) {
            List<Biometric> later = getRepository().findRange(currentUser, Biometric.WEIGHT,
                    trackingStart.clamp(Date.from(day.atStartOfDay(zone).toInstant())), Date.from(day.plusYears(100).atStartOfDay(zone).toInstant()));
            weight = later.isEmpty() ? null : later.getFirst();
        }
        return weight == null ? null : weight.getValue();
    }

    @Override
    @CommonTx
    public Biometric record(String metric, double value, String unit, Date measuredAt) throws Exception {
        checkOpen(measuredAt);
        Biometric biometric = new Biometric();
        biometric.setMetric(metric);
        biometric.setValue(value);
        biometric.setUnit(unit);
        biometric.setMeasuredAt(measuredAt);
        biometric.setOrigin(EnergyProfileServiceImpl.MANUAL_ORIGIN);
        Biometric saved = save(biometric);
        webhookEvents.biometricRecorded(saved);
        return saved;
    }

    /** Refuses a measurement of the user taken before the start of the tracking. */
    private void checkOpen(Date measuredAt) throws Exception {
        if (measuredAt != null) {
            trackingStart.checkOpen(measuredAt.toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
        }
    }
}
