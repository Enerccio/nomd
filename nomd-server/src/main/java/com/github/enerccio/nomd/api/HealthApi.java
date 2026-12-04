package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.nomd.domain.service.HealthSyncService;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * The phone's health store in the API: the app sends the measurements and workouts of a window, and nomd makes what it
 * has of that source in the window the same ({@link HealthSyncService}).
 */
public class HealthApi implements NomdApi.Area {

    @Autowired
    private HealthSyncService healthSyncService;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Health")
                .post("/health/sync", "Syncs measurements and workouts of a window from the phone's health store",
                        this::sync)
                .list();
    }

    private ApiResponse sync(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        String source = ApiJson.string(body, "source");
        if (source == null) {
            source = HealthSyncService.APPLE_HEALTH;
        }
        OffsetDateTime from = instant(ApiJson.requiredString(body, "from"), "from");
        OffsetDateTime to = instant(ApiJson.requiredString(body, "to"), "to");
        List<HealthSyncService.Sample> samples = new ArrayList<>();
        for (JsonObject item : ApiJson.objects(body, "samples")) {
            samples.add(new HealthSyncService.Sample(ApiJson.requiredString(item, "metric"),
                    ApiJson.requiredNumber(item, "value"), ApiJson.string(item, "unit"),
                    Date.from(instant(ApiJson.requiredString(item, "at"), "at").toInstant())));
        }
        JsonObject json = new JsonObject();
        json.add("biometrics", counts(healthSyncService.syncBiometrics(source, Date.from(from.toInstant()),
                Date.from(to.toInstant()), ApiJson.strings(body, "metrics"), samples)));
        if (ApiJson.has(body, "workouts")) {
            // the window's days on the phone: the day it starts and the day of its last moment
            LocalDate firstDay = from.toLocalDate();
            LocalDate lastDay = to.minusNanos(1).toLocalDate();
            List<HealthSyncService.Workout> workouts = new ArrayList<>();
            for (JsonObject item : ApiJson.objects(body, "workouts")) {
                workouts.add(new HealthSyncService.Workout(ApiJson.requiredString(item, "id"),
                        ApiJson.day(ApiJson.requiredString(item, "day")), ApiJson.string(item, "time"),
                        ApiJson.string(item, "name"), ApiJson.number(item, "minutes"),
                        ApiJson.requiredNumber(item, "energy")));
            }
            json.add("workouts", counts(healthSyncService.syncWorkouts(source, firstDay, lastDay, workouts)));
        }
        return ApiJson.ok(json);
    }

    private static JsonObject counts(HealthSyncService.Result result) {
        JsonObject json = new JsonObject();
        json.addProperty("added", result.added());
        json.addProperty("changed", result.changed());
        json.addProperty("removed", result.removed());
        json.addProperty("kept", result.kept());
        return json;
    }

    /** An ISO date-time with an offset (the phone's). */
    private static OffsetDateTime instant(String text, String name) {
        try {
            return OffsetDateTime.parse(text.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(name + " is not a date-time with an offset: " + text);
        }
    }
}
