package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.LabCategory;
import com.github.enerccio.nomd.domain.collections.LabMarker;
import com.github.enerccio.nomd.domain.model.LabResult;
import com.github.enerccio.nomd.domain.model.OwnLabMarker;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.repository.LabReportRepository;
import com.github.enerccio.nomd.domain.service.LabReportService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class LabReportServiceImpl extends ExtendableServiceImpl<LabReport, LabReportRepository>
        implements LabReportService {

    @Autowired
    private SettingService settingService;

    @Autowired
    private ResourceService resourceService;

    @Override
    @CommonTxReadOnly
    public List<LabReport> reports() throws Exception {
        return getRepository().findByDay(currentUser);
    }

    @Override
    @CommonTxReadOnly
    public List<Marker> markers() throws Exception {
        List<Marker> markers = new ArrayList<>();
        for (LabMarker marker : LabMarker.values()) {
            markers.add(new Marker(marker.getCode(), marker, null));
        }
        for (OwnLabMarker own : ownMarkers()) {
            markers.add(new Marker(own.code(), null, own));
        }
        markers.sort(Comparator.comparing(Marker::category));
        return markers;
    }

    @Override
    @CommonTxReadOnly
    public Marker marker(String code) throws Exception {
        LabMarker catalog = LabMarker.ofCode(code);
        if (catalog != null) {
            return new Marker(code, catalog, null);
        }
        for (OwnLabMarker own : ownMarkers()) {
            if (own.code().equals(code)) {
                return new Marker(code, null, own);
            }
        }
        return null;
    }

    @Override
    @CommonTxReadOnly
    public List<OwnLabMarker> ownMarkers() throws Exception {
        return settingService.findOrBlank(UserSetting.class, currentUser).getLabMarkers();
    }

    @Override
    @CommonTx
    public OwnLabMarker addMarker(String name, String unit, LabCategory category) throws Exception {
        String named = name == null ? "" : name.strip();
        if (named.isEmpty()) {
            throw new IllegalArgumentException("A marker needs a name");
        }
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        List<OwnLabMarker> markers = setting.getLabMarkers();
        for (OwnLabMarker own : markers) {
            if (own.name().equalsIgnoreCase(named)) {
                return own;
            }
        }
        OwnLabMarker added = new OwnLabMarker(OwnLabMarker.newCode(), named, blankToNull(unit), category);
        markers.add(added);
        setting.setLabMarkers(markers);
        settingService.save(setting);
        return added;
    }

    @Override
    @CommonTx
    public OwnLabMarker changeMarker(OwnLabMarker marker) throws Exception {
        String named = marker.name() == null ? "" : marker.name().strip();
        if (named.isEmpty()) {
            throw new IllegalArgumentException("A marker needs a name");
        }
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        List<OwnLabMarker> markers = setting.getLabMarkers();
        OwnLabMarker changed = new OwnLabMarker(marker.code(), named, blankToNull(marker.unit()), marker.category());
        boolean found = false;
        for (int i = 0; i < markers.size(); i++) {
            if (markers.get(i).code().equals(marker.code())) {
                markers.set(i, changed);
                found = true;
            }
        }
        if (!found) {
            throw new IllegalArgumentException("No marker " + marker.code());
        }
        setting.setLabMarkers(markers);
        settingService.save(setting);
        return changed;
    }

    @Override
    @CommonTx
    public void removeMarker(String code) throws Exception {
        if (measuredMarkers().contains(code)) {
            throw new IllegalStateException("A report has a result of the marker " + code);
        }
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        List<OwnLabMarker> markers = setting.getLabMarkers();
        if (markers.removeIf(own -> own.code().equals(code))) {
            setting.setLabMarkers(markers);
            settingService.save(setting);
        }
    }

    @Override
    @CommonTx
    public LabReport saveReport(LabReport report, List<NewFile> added) throws Exception {
        List<Resource> uploaded = new ArrayList<>();
        for (NewFile file : added == null ? List.<NewFile>of() : added) {
            if (Documents.isPdf(file.content())) {
                uploaded.add(resourceService.upload(file.name(), file.content(), "application/pdf"));
            } else {
                uploaded.add(resourceService.uploadImage(file.name(), file.content()));
            }
        }
        List<String> files = report.getFiles();
        for (Resource resource : uploaded) {
            if (!files.contains(resource.getUuid())) {
                files.add(resource.getUuid());
            }
        }
        report.setFiles(files);
        LabReport saved = saveReport(report);
        for (Resource resource : uploaded) {
            resourceService.link(resource, LabReport.class, saved.getId());
        }
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<Resource> files(LabReport report) throws Exception {
        List<Resource> found = new ArrayList<>();
        for (String uuid : report.getFiles()) {
            Resource resource = resourceService.findForUser(uuid);
            if (resource != null) {
                found.add(resource);
            }
        }
        return found;
    }

    @Override
    @CommonTx
    public LabReport removeFile(LabReport report, String uuid) throws Exception {
        List<String> files = report.getFiles();
        if (!files.remove(uuid)) {
            return report;
        }
        report.setFiles(files);
        LabReport saved = report.getId() == null ? report : save(report);
        resourceService.softDelete(List.of(uuid));
        return saved;
    }

    @Override
    @CommonTx
    public LabReport saveReport(LabReport report) throws Exception {
        if (report.getDay() == null) {
            throw new IllegalArgumentException("A report needs the day the blood was taken");
        }
        List<LabResult> kept = new ArrayList<>();
        for (LabResult result : report.getResults()) {
            if (result.value() == null && (result.text() == null || result.text().isBlank())) {
                continue;
            }
            LabResult checked = result;
            if (result.marker() == null || result.marker().isBlank()) {
                if (result.name() == null || result.name().isBlank()) {
                    throw new IllegalArgumentException("A result has neither a marker nor a name");
                }
                checked = result.withMarker(addMarker(result.name(), result.unit(), null).code());
            } else if (marker(result.marker()) == null) {
                throw new IllegalArgumentException("No marker " + result.marker());
            }
            kept.add(checked);
        }
        report.setResults(kept);
        return save(report);
    }

    @Override
    @CommonTxReadOnly
    public List<Point> history(String marker) throws Exception {
        List<Point> points = new ArrayList<>();
        for (LabReport report : reports()) {
            for (LabResult result : report.getResults()) {
                if (marker.equals(result.marker())) {
                    points.add(new Point(report.getDay(), report, result));
                }
            }
        }
        points.sort(Comparator.comparing(Point::day)
                .thenComparing(p -> p.report().getTime(), Comparator.nullsFirst(Comparator.naturalOrder())));
        return points;
    }

    @Override
    @CommonTxReadOnly
    public List<String> measuredMarkers() throws Exception {
        Set<String> codes = new LinkedHashSet<>();
        for (LabReport report : reports()) {
            for (LabResult result : report.getResults()) {
                if (result.marker() != null) {
                    codes.add(result.marker());
                }
            }
        }
        return new ArrayList<>(codes);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
