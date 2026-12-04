package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.repository.BiometricRepository;
import com.github.enerccio.nomd.domain.service.BiometricService;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

public class BiometricServiceImpl extends ExtendableServiceImpl<Biometric, BiometricRepository> implements BiometricService {

    @Override
    @CommonTxReadOnly
    public List<Biometric> findRange(String metric, Date from, Date to) throws Exception {
        return getRepository().findRange(currentUser, metric, from, to);
    }

    @Override
    @CommonTxReadOnly
    public List<Biometric> findDay(LocalDate day) throws Exception {
        ZoneId zone = ZoneId.systemDefault();
        return getRepository().findAllInRange(currentUser, Date.from(day.atStartOfDay(zone).toInstant()),
                Date.from(day.plusDays(1).atStartOfDay(zone).toInstant()));
    }

    @Override
    @CommonTx
    public Biometric record(String metric, double value, String unit, Date measuredAt) throws Exception {
        Biometric biometric = new Biometric();
        biometric.setMetric(metric);
        biometric.setValue(value);
        biometric.setUnit(unit);
        biometric.setMeasuredAt(measuredAt);
        biometric.setOrigin(EnergyProfileServiceImpl.MANUAL_ORIGIN);
        return save(biometric);
    }
}
