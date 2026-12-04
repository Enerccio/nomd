package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Biometric;
import java.util.Date;
import java.util.List;

public interface BiometricRepository extends ExtendableRepository<Biometric> {

    /** The user's measurements of the metric between from (included) and to (excluded), oldest first. */
    List<Biometric> findRange(User user, String metric, Date from, Date to) throws Exception;

    /** The user's latest measurement of the metric before the time, {@code null} when there is none. */
    Biometric findLatest(User user, String metric, Date before) throws Exception;

    /** The user's measurements of every metric between from (included) and to (excluded), oldest first. */
    List<Biometric> findAllInRange(User user, Date from, Date to) throws Exception;

}
