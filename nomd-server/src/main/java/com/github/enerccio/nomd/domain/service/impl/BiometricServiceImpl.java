package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import com.github.enerccio.nomd.domain.repository.BiometricRepository;
import com.github.enerccio.nomd.domain.service.BiometricService;
import java.util.Date;
import java.util.List;

public class BiometricServiceImpl extends ExtendableServiceImpl<Biometric, BiometricRepository> implements BiometricService {

    @Override
    @CommonTxReadOnly
    public List<Biometric> findRange(String metric, Date from, Date to) throws Exception {
        return getRepository().findRange(currentUser, metric, from, to);
    }
}
