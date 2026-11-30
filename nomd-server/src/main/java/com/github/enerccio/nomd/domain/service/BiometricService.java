package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.repository.BiometricRepository;
import java.util.Date;
import java.util.List;

public interface BiometricService extends ExtendableService<Biometric, BiometricRepository> {

    /** The user's measurements of the metric between from (included) and to (excluded), oldest first. */
    List<Biometric> findRange(String metric, Date from, Date to) throws Exception;

}
