package com.github.enerccio.nomd.api;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.loc.Language;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.model.LabResult;
import com.github.enerccio.nomd.domain.model.impl.LabReport;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.LabReportService;
import com.github.enerccio.nomd.loc.UserLanguage;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Bloodwork: the user's blood test reports (the day, the lab, the results with their reference ranges, the lab's PDF
 * or photos of it), the markers they can have (nomd's catalog and the user's own), a marker's history, and reading a
 * report from photos or PDFs with the language model (filled, not saved: the user checks it and saves it).
 */
public class LabApi implements NomdApi.Area {

    private static final DiaryAssistantService.Progress QUIET = (name, arguments) -> { };

    @Autowired
    private LabReportService labService;

    @Autowired
    private ResourceService resourceService;

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private AssistantApi assistantApi;

    @Autowired
    private Localization loc;

    @Autowired
    private UserLanguage userLanguage;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Bloodwork")
                .getList("/lab/markers", "The markers a result can have: the catalog's and the user's own, by category",
                        this::markers)
                .getList("/lab/reports", "The user's blood test reports, the latest day first", call -> {
                    JsonArray list = new JsonArray();
                    for (LabReport report : labService.reports()) {
                        list.add(report(report, false));
                    }
                    return ApiJson.ok(list);
                })
                .post("/lab/reports", "Saves a new report (results with a marker's code, or its name for a marker of "
                        + "the user's; files: the lab's PDF or photos, base64)", call -> {
                    LabReport report = new LabReport();
                    return save(report, ApiJson.body(call));
                })
                .get("/lab/reports/{report}", "A report with its results and files", call ->
                        ApiJson.ok(report(find(call), true)))
                .put("/lab/reports/{report}", "Changes a report (as POST; files given are added)", call ->
                        save(find(call), ApiJson.body(call)))
                .delete("/lab/reports/{report}", "Moves a report to the trash", call -> {
                    labService.delete(find(call), false);
                    return ApiJson.done();
                })
                .get("/lab/reports/{report}/files/{file}", "A file of a report (the PDF or the image)", this::file)
                .delete("/lab/reports/{report}/files/{file}", "Takes a file off a report (to the trash)", call -> {
                    LabReport report = find(call);
                    labService.removeFile(report, call.parameter("file"));
                    return ApiJson.ok(report(labService.findForUser(report.getUuid()), true));
                })
                .getList("/lab/history/{marker}", "A marker's results in the user's reports, the earliest day first",
                        this::history)
                .post("/assistant/bloodwork", "Reads a blood test report from photos or PDFs (messages as the other "
                        + "assistants'): the model's answer and the report it filled, not saved", this::read)
                .list();
    }

    private LabReport find(ApiCall call) throws Exception {
        LabReport report = labService.findForUser(call.parameter("report"));
        if (report == null || report.isDeleted()) {
            throw new ApiException(404, "No report " + call.parameter("report"));
        }
        return report;
    }

    private String text(com.github.enerccio.llm.commons.loc.LocalizationKey key) {
        return loc.getValue(Language.of(userLanguage.code()), key);
    }

    // --- markers ---

    private ApiResponse markers(ApiCall call) throws Exception {
        Set<String> measured = new HashSet<>(labService.measuredMarkers());
        JsonArray list = new JsonArray();
        for (LabReportService.Marker marker : labService.markers()) {
            JsonObject json = new JsonObject();
            json.addProperty("code", marker.code());
            json.addProperty("name", name(marker));
            ApiJson.put(json, "unit", marker.unit());
            json.addProperty("category", marker.category().name().toLowerCase(Locale.ROOT));
            json.addProperty("categoryName", text(marker.category().getLabel()));
            json.addProperty("own", marker.own() != null);
            json.addProperty("measured", measured.contains(marker.code()));
            list.add(json);
        }
        return ApiJson.ok(list);
    }

    private String name(LabReportService.Marker marker) {
        return marker.catalog() != null ? text(marker.catalog().getLabel()) : marker.own().name();
    }

    private String markerName(String code) throws Exception {
        LabReportService.Marker marker = code == null ? null : labService.marker(code);
        return marker == null ? code : name(marker);
    }

    // --- reports ---

    private JsonObject report(LabReport report, boolean whole) throws Exception {
        JsonObject json = new JsonObject();
        ApiJson.put(json, "id", report.getUuid());
        ApiJson.put(json, "day", report.getDay() == null ? null : report.getDay().toString());
        ApiJson.put(json, "time", report.getTime() == null ? null : report.getTime().toString());
        ApiJson.put(json, "lab", report.getLab());
        ApiJson.put(json, "note", report.getNote());
        List<LabResult> results = report.getResults();
        json.addProperty("resultCount", results.size());
        json.addProperty("outOfRange", (int) results.stream().filter(LabResult::outOfRange).count());
        if (whole) {
            JsonArray items = new JsonArray();
            for (LabResult result : results) {
                items.add(result(result));
            }
            json.add("results", items);
            JsonArray files = new JsonArray();
            if (report.getId() != null) {
                for (Resource resource : labService.files(report)) {
                    JsonObject file = new JsonObject();
                    file.addProperty("id", resource.getUuid());
                    ApiJson.put(file, "name", resource.getOriginalName());
                    ApiJson.put(file, "type", resource.getMimeType());
                    files.add(file);
                }
            }
            json.add("files", files);
        }
        return json;
    }

    private JsonObject result(LabResult result) throws Exception {
        JsonObject json = new JsonObject();
        ApiJson.put(json, "marker", result.marker());
        ApiJson.put(json, "markerName", markerName(result.marker()));
        ApiJson.put(json, "name", result.name());
        ApiJson.put(json, "value", result.value());
        ApiJson.put(json, "text", result.text());
        ApiJson.put(json, "unit", result.unit());
        ApiJson.put(json, "low", result.low());
        ApiJson.put(json, "high", result.high());
        json.addProperty("flag", result.flag().name().toLowerCase(Locale.ROOT));
        return json;
    }

    /** The report's fields from a body; a field not given stays (results and files given replace and add). */
    private ApiResponse save(LabReport report, JsonObject body) throws Exception {
        if (body.has("day")) {
            String day = ApiJson.string(body, "day");
            report.setDay(day == null || day.isBlank() ? null : ApiJson.day(day));
        }
        if (body.has("time")) {
            String time = ApiJson.string(body, "time");
            try {
                report.setTime(time == null || time.isBlank() ? null : LocalTime.parse(time.strip()));
            } catch (java.time.format.DateTimeParseException e) {
                throw new IllegalArgumentException("time is HH:mm: " + time);
            }
        }
        if (body.has("lab")) {
            report.setLab(blankToNull(ApiJson.string(body, "lab")));
        }
        if (body.has("note")) {
            report.setNote(blankToNull(ApiJson.string(body, "note")));
        }
        if (body.has("results")) {
            List<LabResult> results = new ArrayList<>();
            for (JsonObject item : ApiJson.objects(body, "results")) {
                String marker = blankToNull(ApiJson.string(item, "marker"));
                if (marker != null && labService.marker(marker) == null) {
                    throw new IllegalArgumentException("Not a marker: " + marker);
                }
                results.add(new LabResult(marker, blankToNull(ApiJson.string(item, "name")), ApiJson.number(item, "value"),
                        blankToNull(ApiJson.string(item, "text")), blankToNull(ApiJson.string(item, "unit")),
                        ApiJson.number(item, "low"), ApiJson.number(item, "high")));
            }
            report.setResults(results);
        }
        List<LabReportService.NewFile> added = new ArrayList<>();
        int count = 0;
        for (JsonObject file : ApiJson.objects(body, "files")) {
            count++;
            byte[] data;
            try {
                data = ApiJson.bytes(file, "data");
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("A file is not base64");
            }
            if (data == null) {
                throw new IllegalArgumentException("A file has no data");
            }
            String name = blankToNull(ApiJson.string(file, "name"));
            if (Documents.isPdf(data)) {
                added.add(new LabReportService.NewFile(name == null ? "report-" + count + ".pdf" : name, data));
            } else {
                added.add(new LabReportService.NewFile(name == null ? "page-" + count + ".jpg" : name, Photos.scaled(data)));
            }
        }
        LabReport saved = labService.saveReport(report, added);
        return ApiJson.ok(report(saved, true));
    }

    private ApiResponse file(ApiCall call) throws Exception {
        LabReport report = find(call);
        String uuid = call.parameter("file");
        if (!report.getFiles().contains(uuid)) {
            throw new ApiException(404, "No file " + uuid + " in the report");
        }
        Resource resource = resourceService.findForUser(uuid);
        if (resource == null) {
            throw new ApiException(404, "The file " + uuid + " is gone");
        }
        String type = resource.getMimeType() == null ? "application/octet-stream" : resource.getMimeType();
        return new ApiResponse(200, type, resourceService.getResourceData(resource),
                java.util.Map.of("Cache-Control", "private, max-age=300"));
    }

    private ApiResponse history(ApiCall call) throws Exception {
        String code = call.parameter("marker");
        if (labService.marker(code) == null) {
            throw new ApiException(404, "No marker " + code);
        }
        JsonArray list = new JsonArray();
        for (LabReportService.Point point : labService.history(code)) {
            JsonObject json = result(point.result());
            json.addProperty("day", point.day().toString());
            json.addProperty("report", point.report().getUuid());
            list.add(json);
        }
        return ApiJson.ok(list);
    }

    // --- reading a report ---

    private ApiResponse read(ApiCall call) throws Exception {
        List<LLMChatMessage> conversation = AssistantApi.conversation(ApiJson.body(call));
        LLMChatMessage message = conversation.getLast();
        boolean images = message.getAttachments() != null && !message.getAttachments().isEmpty();
        DiaryAssistantService.LabReportAnswer answer = assistantService.labReportFromDocuments(
                assistantApi.model(AssistantTask.BLOODWORK, images), message, QUIET, () -> false);
        JsonObject json = new JsonObject();
        json.addProperty("text", answer.text() == null ? "" : answer.text());
        if (answer.report() != null) {
            json.add("report", report(answer.report(), true));
        }
        return ApiJson.ok(json);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
