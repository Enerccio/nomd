package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.LabResult;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.service.LabReportService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LabReportCrudTest extends ExtendableCrudContract<LabReport> {

    @Autowired
    private LabReportService service;

    @Override
    protected OwnedService<LabReport, ?> service() {
        return service;
    }

    @Override
    protected LabReport newEntity() {
        LabReport report = new LabReport();
        report.setDay(LocalDate.of(2026, 3, 10));
        report.setTime(LocalTime.of(7, 30));
        report.setLab("Town lab");
        report.setResults(List.of(new LabResult("sodium", "S_Na", 140.0, null, "mmol/L", 136.0, 145.0)));
        return report;
    }

    @Override
    protected void assertCreated(LabReport loaded) {
        assertThat(loaded.getDay()).isEqualTo(LocalDate.of(2026, 3, 10));
        assertThat(loaded.getTime()).isEqualTo(LocalTime.of(7, 30));
        assertThat(loaded.getLab()).isEqualTo("Town lab");
        assertThat(loaded.getResults()).containsExactly(
                new LabResult("sodium", "S_Na", 140.0, null, "mmol/L", 136.0, 145.0));
    }

    @Override
    protected void modify(LabReport entity) {
        entity.setNote("Fasting");
    }

    @Override
    protected void assertModified(LabReport loaded) {
        assertThat(loaded.getNote()).isEqualTo("Fasting");
    }
}
