package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.repository.LabReportRepository;

import java.util.List;

public class JpaLabReportRepository extends JpaExtendableRepository<LabReport> implements LabReportRepository {

    @Override
    protected Class<LabReport> getEntityClass() {
        return LabReport.class;
    }

    @Override
    public List<LabReport> findByDay(User user) throws Exception {
        List<LabReport> rows = entityManager.createQuery("SELECT e FROM LabReport e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner ORDER BY e.day DESC, e.id DESC", LabReport.class)
                .setParameter("owner", user.getId())
                .getResultList();
        for (LabReport row : rows) {
            hydrate(row);
        }
        return rows;
    }
}
