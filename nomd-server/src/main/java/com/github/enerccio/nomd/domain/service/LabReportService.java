package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.collections.LabCategory;
import com.github.enerccio.nomd.domain.collections.LabMarker;
import com.github.enerccio.nomd.domain.model.LabResult;
import com.github.enerccio.nomd.domain.model.OwnLabMarker;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.repository.LabReportRepository;

import java.time.LocalDate;
import java.util.List;

/**
 * The user's blood test reports and the markers they track: nomd's catalog ({@link LabMarker}) and the user's own
 * ({@link OwnLabMarker}, kept in the user's settings). Deleting a report moves it to the trash.
 */
public interface LabReportService extends ExtendableService<LabReport, LabReportRepository> {

    /** A marker a result can have: one of the catalog or one of the user's own. */
    record Marker(String code, LabMarker catalog, OwnLabMarker own) {

        public LabCategory category() {
            return catalog != null ? catalog.getCategory() : own.categoryOrOther();
        }

        /** The unit a new result starts with, {@code null} for none. */
        public String unit() {
            return catalog != null ? catalog.getUnit() : own.unit();
        }
    }

    /** A file added to a report: the lab's PDF or a photo of a page. */
    record NewFile(String name, byte[] content) {
    }

    /** A marker's value in one report. */
    record Point(LocalDate day, LabReport report, LabResult result) {
    }

    /** The user's reports, the latest day first. */
    List<LabReport> reports() throws Exception;

    /** The catalog's markers and the user's own, by category. */
    List<Marker> markers() throws Exception;

    /** The marker of the code (the catalog's or the user's), {@code null} when it is neither. */
    Marker marker(String code) throws Exception;

    List<OwnLabMarker> ownMarkers() throws Exception;

    /** Adds a marker of the user's, or gives theirs of the same name (case ignored). */
    OwnLabMarker addMarker(String name, String unit, LabCategory category) throws Exception;

    /** Changes the name, unit and category of a marker of the user's. */
    OwnLabMarker changeMarker(OwnLabMarker marker) throws Exception;

    /**
     * Removes a marker of the user's that no report uses.
     *
     * @throws IllegalStateException when a report uses it
     */
    void removeMarker(String code) throws Exception;

    /**
     * Saves the report: the day is required; results with neither a value nor a text are left out; a result whose
     * marker is not set but named becomes a marker of the user's (theirs of that name when there is one).
     *
     * @throws IllegalArgumentException when the day is missing or a result's marker is unknown
     */
    LabReport saveReport(LabReport report) throws Exception;

    /**
     * Saves the report as {@link #saveReport(LabReport)} and keeps the files added with it (a PDF as it is, an image
     * as a picture), linked to it.
     *
     * @throws IllegalArgumentException when a file is neither a PDF nor an image
     */
    LabReport saveReport(LabReport report, List<NewFile> added) throws Exception;

    /** The report's files that are still there, in the order added. */
    List<Resource> files(LabReport report) throws Exception;

    /** Takes the file off the report and moves it to the trash. */
    LabReport removeFile(LabReport report, String uuid) throws Exception;

    /** The marker's results in the user's reports, the earliest day first. */
    List<Point> history(String marker) throws Exception;

    /** The codes of the markers that have a result in some report. */
    List<String> measuredMarkers() throws Exception;
}
