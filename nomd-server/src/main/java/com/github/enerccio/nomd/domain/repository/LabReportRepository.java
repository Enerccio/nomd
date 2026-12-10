package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.LabReport;

import java.util.List;

public interface LabReportRepository extends ExtendableRepository<LabReport> {

    /** The user's reports, the latest day first. */
    List<LabReport> findByDay(User user) throws Exception;
}
