package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.llm.commons.domain.traits.Fulltextable;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.JsonLists;
import com.github.enerccio.nomd.domain.model.LabResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * A blood test report: the day the blood was taken (a column, so the reports are sorted and a marker's history is
 * found), the time, the lab and the results (JSON in the extended content: a report holds a few dozen).
 */
@Entity
@Table(name = "lab_reports")
public class LabReport extends ExtendableEntity {

    /** The day the blood was taken. */
    @Column(nullable = false, length = 10)
    private String day;

    /** The time the blood was taken ("07:15"), {@code null} when not known. */
    @ExtendedAttribute
    @Transient
    private String time;

    /** The lab, {@code null} when not given. */
    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String lab;

    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String note;

    /** JSON array of the results ({@link LabResult}), in the report's order. */
    @ExtendedAttribute
    @Transient
    private String results;

    /** JSON array of the uuids of the report's files (the lab's PDF, photos of its pages), resources of the user. */
    @ExtendedAttribute
    @Transient
    private String files;

    public LocalDate getDay() {
        return day == null ? null : DayKeys.parse(day);
    }

    public void setDay(LocalDate day) {
        this.day = day == null ? null : DayKeys.of(day);
    }

    public LocalTime getTime() {
        return time == null ? null : LocalTime.parse(time);
    }

    public void setTime(LocalTime time) {
        this.time = time == null ? null : time.withSecond(0).withNano(0).toString();
    }

    public String getLab() {
        return lab;
    }

    public void setLab(String lab) {
        this.lab = lab == null || lab.isBlank() ? null : lab.strip();
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note == null || note.isBlank() ? null : note.strip();
    }

    public List<LabResult> getResults() {
        return JsonLists.read(results, LabResult.class);
    }

    public void setResults(List<LabResult> results) {
        this.results = JsonLists.write(results);
    }

    /** The uuids of the report's files, in the order added. */
    public List<String> getFiles() {
        return JsonLists.read(files, String.class);
    }

    public void setFiles(List<String> files) {
        this.files = JsonLists.write(files);
    }
}
