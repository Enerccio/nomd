package io.github.enerccio.nomd.app.android

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Texts
import io.github.enerccio.nomd.app.core.factor
import io.github.enerccio.nomd.client.HealthSyncLogic
import io.github.enerccio.nomd.client.NomdClient
import io.github.enerccio.nomd.protocol.HealthSample
import io.github.enerccio.nomd.protocol.HealthSync
import io.github.enerccio.nomd.protocol.HealthWorkout
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.math.roundToLong
import kotlin.reflect.KClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The sync with Health Connect: measurements (weight, body fat, heart rate, HRV, SpO₂, respiration, sleep...) and workouts are read from it
 * and sent to the server as biometrics and exercise (`POST /health/sync`), a window a time; the day's nutrition can be written to it. Runs
 * when the app opens, about hourly in the background (where Health Connect allows it) and on "Sync now". What a watch's or a scale's app
 * writes to Health Connect so reaches nomd without their own APIs.
 */
class HealthConnect(private val context: Context, private val model: AppModel) {
    private val settings = model.settings

    /** Whether the sync is on (the user turned it on; the first time asks for access). */
    var enabled by mutableStateOf(settings["health.enabled"] == "true")
        private set

    /** The first day read: data before it is not synced (it may already be in nomd from an import). */
    var since: LocalDate by mutableStateOf(Days.date(settings["health.since"]) ?: LocalDate.now().minusDays(30))
        private set

    /** Whether the day's nutrition is written to Health Connect. */
    var writesNutrition by mutableStateOf(settings["health.writesNutrition"] == "true")
        private set
    var syncing by mutableStateOf(false)
        private set
    var lastSync by mutableStateOf(settings["health.lastSync"]?.toLongOrNull()?.let(Instant::ofEpochMilli))
        private set

    /** What the last sync did, for the user. */
    var lastResult by mutableStateOf(settings["health.lastResult"])
        private set
    var lastError by mutableStateOf<String?>(null)
        private set

    init {
        model.onSignOut = ::forgetLastSync
        if (enabled) schedule()
    }

    /** Whether this device has Health Connect, or can have it from Google Play (Android 13 and older). */
    val available: Boolean get() = HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_UNAVAILABLE

    /** Whether Health Connect must be installed or updated from Google Play first. */
    val needsInstall: Boolean get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED

    /** Google Play's page of Health Connect. */
    val installPage: Intent
        get() = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")).setPackage("com.android.vending")

    private val client: HealthConnectClient get() = HealthConnectClient.getOrCreate(context)

    /** What the app asks Health Connect for. */
    fun permissions(writing: Boolean = writesNutrition): Set<String> = buildSet {
        addAll(READ.map { HealthPermission.getReadPermission(it) })
        if (writing) add(HealthPermission.getWritePermission(NutritionRecord::class))
        if (has(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY)) add(HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY)
        if (has(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND)) add(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND)
    }

    private fun has(feature: Int): Boolean =
        runCatching { client.features.getFeatureStatus(feature) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE }.getOrDefault(false)

    /** Whether something is still to be asked for. */
    suspend fun lacksPermissions(writing: Boolean = writesNutrition): Boolean =
        !client.permissionController.getGrantedPermissions().containsAll(permissions(writing))

    // ---- settings

    /** Turns the sync on (the screen asked for access before) or off. */
    suspend fun enable(on: Boolean) {
        enabled = on
        settings["health.enabled"] = on.toString()
        if (on) {
            schedule()
            sync(interactive = true)
        } else {
            context.getSystemService(JobScheduler::class.java).cancel(HealthSyncJob.ID)
        }
    }

    /** Moves the first day read; the next sync reads everything from it again. */
    fun readFrom(day: String) {
        since = Days.date(day) ?: return
        settings["health.since"] = day
        forgetLastSync()
    }

    suspend fun writeNutrition(on: Boolean) {
        writesNutrition = on
        settings["health.writesNutrition"] = on.toString()
        if (on && enabled) sync(interactive = true)
    }

    /** After a logout: the next login's sync starts again at [since]. */
    private fun forgetLastSync() {
        lastSync = null
        settings["health.lastSync"] = null
    }

    private fun schedule() {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(HealthSyncJob.ID) != null) return
        scheduler.schedule(
            JobInfo.Builder(HealthSyncJob.ID, ComponentName(context, HealthSyncJob::class.java))
                .setPeriodic(Duration.ofHours(1).toMillis()).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build(),
        )
    }

    // ---- syncing

    /** A sync the app starts by itself (opening): not more often than every few minutes. */
    suspend fun syncIfDue() {
        if (lastSync?.isAfter(Instant.now().minus(PAUSE)) != true) sync(interactive = false)
    }

    /** The hourly sync, only where Health Connect may be read in the background. */
    suspend fun syncInBackground() {
        if (!enabled || !available) return
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        if (HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in granted) syncIfDue()
    }

    /**
     * Reads the window, sends it, writes the nutrition. [interactive]: an error is shown to the user; else it is only kept for the
     * settings screen.
     */
    suspend fun sync(interactive: Boolean) {
        val api = model.client ?: return
        if (!enabled || !available || needsInstall || syncing || !model.signedIn) return
        syncing = true
        try {
            val granted = client.permissionController.getGrantedPermissions()
            val zone = ZoneId.systemDefault()
            val now = Instant.now()
            val window = HealthSyncLogic.window(since, lastSync, now, zone)
            val reader = HealthReader(client, granted, window, zone)
            val metrics = reader.metrics
            val workouts = if (reader.may(ExerciseSessionRecord::class)) reader.workouts() else null
            if (metrics.isEmpty() && workouts == null) {
                lastError = Texts.get(R.string.nomd_may_not_read_health_connect_allow_it_in)
                return
            }
            val result = api.syncHealth(
                HealthSync(
                    source = "health_connect", from = HealthSyncLogic.instantText(window.start(zone), zone),
                    to = HealthSyncLogic.instantText(window.end(zone), zone), metrics = metrics, samples = reader.samples(), workouts = workouts,
                ),
            )
            if (writesNutrition && HealthPermission.getWritePermission(NutritionRecord::class) in granted) writeNutrition(window, api, zone)
            lastSync = now
            settings["health.lastSync"] = now.toEpochMilli().toString()
            val measurements = result.biometrics.let { it.added + it.changed + it.removed }
            val exercise = result.workouts?.let { it.added + it.changed + it.removed } ?: 0
            lastResult = Texts.get(R.string.measurements_and_workouts_changed, measurements, exercise).also { settings["health.lastResult"] = it }
            lastError = null
            if (measurements + exercise > 0) model.diaryChanged()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = AppModel.message(e)
            if (interactive) model.report(e)
        } finally {
            syncing = false
        }
    }

    /** The last days of the window: each day's totals as one record, which replaces the day's earlier one (its client id); a day without food has none. */
    private suspend fun writeNutrition(window: HealthSyncLogic.Window, api: NomdClient, zone: ZoneId) {
        val now = Instant.now()
        val records = mutableListOf<Record>()
        val empty = mutableListOf<String>()
        for (day in window.days.takeLast(HealthSyncLogic.NUTRITION_DAYS)) {
            val totals = api.day(day.toString()).totals.associate { it.code to it.value }
            val start = day.atStartOfDay(zone)
            // a record may not end in the future
            val end = minOf(day.plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1), now)
            val id = HealthSyncLogic.recordId(day.toString())
            if ((totals["energy"] ?: 0.0) > 0 && end.isAfter(start.toInstant())) {
                records += record(totals, start.toInstant(), end, zone, Metadata.manualEntry(clientRecordId = id, clientRecordVersion = now.epochSecond))
            } else {
                empty += id
            }
        }
        if (records.isNotEmpty()) client.insertRecords(records)
        if (empty.isNotEmpty()) client.deleteRecords(NutritionRecord::class, emptyList(), empty)
    }

    private fun record(totals: Map<String, Double>, start: Instant, end: Instant, zone: ZoneId, metadata: Metadata): NutritionRecord {
        val byField = HealthSyncLogic.nutrients.entries.associate { (code, target) -> target.field to (totals[code]?.takeIf { it.isFinite() && it > 0 }?.times(target.factor) to target.unit) }

        fun mass(field: String): Mass? {
            val (value, unit) = byField.getValue(field)
            return when (unit) {
                HealthSyncLogic.NutrientTarget.Unit.GRAM -> value?.let(Mass::grams)
                HealthSyncLogic.NutrientTarget.Unit.MILLIGRAM -> value?.let(Mass::milligrams)
                else -> value?.let(Mass::micrograms)
            }
        }
        return NutritionRecord(
            startTime = start, startZoneOffset = zone.rules.getOffset(start), endTime = end, endZoneOffset = zone.rules.getOffset(end), metadata = metadata,
            name = "nomd", energy = byField.getValue("energy").first?.let(Energy::kilocalories),
            protein = mass("protein"), totalCarbohydrate = mass("totalCarbohydrate"), totalFat = mass("totalFat"), dietaryFiber = mass("dietaryFiber"),
            sugar = mass("sugar"), saturatedFat = mass("saturatedFat"), monounsaturatedFat = mass("monounsaturatedFat"),
            polyunsaturatedFat = mass("polyunsaturatedFat"), transFat = mass("transFat"), cholesterol = mass("cholesterol"), sodium = mass("sodium"),
            potassium = mass("potassium"), calcium = mass("calcium"), iron = mass("iron"), magnesium = mass("magnesium"), phosphorus = mass("phosphorus"),
            zinc = mass("zinc"), copper = mass("copper"), manganese = mass("manganese"), selenium = mass("selenium"), iodine = mass("iodine"),
            chromium = mass("chromium"), molybdenum = mass("molybdenum"), vitaminA = mass("vitaminA"), thiamin = mass("thiamin"),
            riboflavin = mass("riboflavin"), niacin = mass("niacin"), pantothenicAcid = mass("pantothenicAcid"), vitaminB6 = mass("vitaminB6"),
            vitaminB12 = mass("vitaminB12"), folate = mass("folate"), biotin = mass("biotin"), vitaminC = mass("vitaminC"), vitaminD = mass("vitaminD"),
            vitaminE = mass("vitaminE"), vitaminK = mass("vitaminK"), caffeine = mass("caffeine"),
        )
    }

    private companion object {
        /** A sync started by the app opening waits this long after the last one. */
        val PAUSE: Duration = Duration.ofMinutes(10)

        val READ: List<KClass<out Record>> = listOf(
            WeightRecord::class, BodyFatRecord::class, HeightRecord::class, BloodPressureRecord::class, RestingHeartRateRecord::class, HeartRateRecord::class,
            HeartRateVariabilityRmssdRecord::class, OxygenSaturationRecord::class, RespiratoryRateRecord::class, SleepSessionRecord::class,
            ExerciseSessionRecord::class, ActiveCaloriesBurnedRecord::class, TotalCaloriesBurnedRecord::class,
        )
    }
}

/** Reads a window of Health Connect in nomd's metrics and units: only the kinds the user allowed, so that the server keeps what it has of the others. */
private class HealthReader(private val client: HealthConnectClient, private val granted: Set<String>, private val window: HealthSyncLogic.Window, private val zone: ZoneId) {
    private val range = TimeRangeFilter.between(window.start(zone), window.end(zone))

    fun may(type: KClass<out Record>): Boolean = HealthPermission.getReadPermission(type) in granted

    /** Every metric the sync covers: the server removes its Health Connect values of them that Health Connect no longer has. */
    val metrics: List<String> = buildList {
        if (may(WeightRecord::class)) add("weight")
        if (may(BodyFatRecord::class)) add("body_fat")
        if (may(HeightRecord::class)) add("height")
        if (may(BloodPressureRecord::class)) addAll(listOf("bp_systolic", "bp_diastolic"))
        if (may(RestingHeartRateRecord::class)) add("resting_hr")
        if (may(HeartRateRecord::class)) addAll(listOf("hr_min", "hr_avg", "hr_max"))
        if (may(HeartRateVariabilityRmssdRecord::class)) add("hrv")
        if (may(OxygenSaturationRecord::class)) addAll(listOf("spo2_min", "spo2_avg"))
        if (may(RespiratoryRateRecord::class)) add("respiration_avg")
        if (may(SleepSessionRecord::class)) add("sleep")
    }

    private suspend inline fun <reified R : Record> read(range: TimeRangeFilter = this.range): List<R> {
        val records = mutableListOf<R>()
        var token: String? = null
        do {
            val page = client.readRecords(ReadRecordsRequest(R::class, range, pageToken = token))
            records += page.records
            token = page.pageToken
        } while (!token.isNullOrEmpty())
        return records
    }

    suspend fun samples(): List<HealthSample> {
        val samples = mutableListOf<HealthSample>()

        fun add(metric: String, value: Double, unit: String, at: Instant) {
            if (value.isFinite()) samples += HealthSample(metric, (value * 100).roundToLong() / 100.0, unit, HealthSyncLogic.instantText(at, zone))
        }

        fun daily(values: List<Pair<Instant, Double>>, unit: String, minimum: String?, average: String) =
            values.groupBy { it.first.atZone(zone).toLocalDate() }.forEach { (day, list) ->
                val at = day.atStartOfDay(zone).toInstant()
                if (minimum != null) add(minimum, list.minOf { it.second }, unit, at)
                add(average, list.map { it.second }.average(), unit, at)
            }
        if (may(WeightRecord::class)) read<WeightRecord>().forEach { add("weight", it.weight.inKilograms, "kg", it.time) }
        if (may(BodyFatRecord::class)) read<BodyFatRecord>().forEach { add("body_fat", it.percentage.value, "%", it.time) }
        if (may(HeightRecord::class)) read<HeightRecord>().forEach { add("height", it.height.inMeters * 100, "cm", it.time) }
        if (may(BloodPressureRecord::class)) read<BloodPressureRecord>().forEach {
            add("bp_systolic", it.systolic.inMillimetersOfMercury, "mmHg", it.time)
            add("bp_diastolic", it.diastolic.inMillimetersOfMercury, "mmHg", it.time)
        }
        if (may(RestingHeartRateRecord::class)) byDay(setOf(RestingHeartRateRecord.BPM_AVG)) { day, result ->
            result[RestingHeartRateRecord.BPM_AVG]?.let { add("resting_hr", it.toDouble(), "bpm", day) }
        }
        if (may(HeartRateRecord::class)) byDay(setOf(HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX)) { day, result ->
            result[HeartRateRecord.BPM_MIN]?.let { add("hr_min", it.toDouble(), "bpm", day) }
            result[HeartRateRecord.BPM_AVG]?.let { add("hr_avg", it.toDouble(), "bpm", day) }
            result[HeartRateRecord.BPM_MAX]?.let { add("hr_max", it.toDouble(), "bpm", day) }
        }
        if (may(HeartRateVariabilityRmssdRecord::class)) daily(read<HeartRateVariabilityRmssdRecord>().map { it.time to it.heartRateVariabilityMillis }, "ms", null, "hrv")
        if (may(OxygenSaturationRecord::class)) daily(read<OxygenSaturationRecord>().map { it.time to it.percentage.value }, "%", "spo2_min", "spo2_avg")
        if (may(RespiratoryRateRecord::class)) daily(read<RespiratoryRateRecord>().map { it.time to it.rate }, "brpm", null, "respiration_avg")
        if (may(SleepSessionRecord::class)) sleep().forEach { (day, hours) -> add("sleep", hours, "h", day.atStartOfDay(zone).toInstant()) }
        return samples
    }

    private suspend fun byDay(metrics: Set<AggregateMetric<*>>, each: (Instant, androidx.health.connect.client.aggregate.AggregationResult) -> Unit) {
        val days = TimeRangeFilter.between(window.from.atStartOfDay(), window.last.plusDays(1).atStartOfDay())
        client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metrics, days, Period.ofDays(1)))
            .forEach { each(it.startTime.atZone(zone).toInstant(), it.result) }
    }

    /** Hours asleep by day; the night before the window's first day ends in it, so it is read a day earlier. */
    private suspend fun sleep(): Map<LocalDate, Double> {
        val sessions = read<SleepSessionRecord>(TimeRangeFilter.between(window.from.minusDays(1).atStartOfDay(zone).toInstant(), window.end(zone)))
        val spans = sessions.flatMap { session ->
            val source = session.metadata.dataOrigin.packageName
            // without stages all of the session counts
            if (session.stages.isEmpty()) listOf(HealthSyncLogic.SleepSpan(session.startTime, session.endTime, source))
            else session.stages.filter { it.stage in ASLEEP }.map { HealthSyncLogic.SleepSpan(it.startTime, it.endTime, source) }
        }
        return HealthSyncLogic.sleepHours(spans, zone).filter { (day, hours) -> !day.isBefore(window.from) && !day.isAfter(window.last) && hours > 0 }
    }

    /**
     * The energy a workout's app wrote for its time. Its records are read as they are: Health Connect's own totals leave out apps the user has
     * not put on their list of sources, and make up a resting energy where nothing was written.
     */
    private suspend fun burned(session: ExerciseSessionRecord): Double {
        val time = TimeRangeFilter.between(session.startTime, session.endTime)

        fun List<Record>.within(span: (Record) -> HealthSyncLogic.EnergySpan) =
            HealthSyncLogic.energyWithin(filter { it.metadata.dataOrigin == session.metadata.dataOrigin }.map(span), session.startTime, session.endTime)
        val active = if (!may(ActiveCaloriesBurnedRecord::class)) 0.0 else read<ActiveCaloriesBurnedRecord>(time).within {
            it as ActiveCaloriesBurnedRecord
            HealthSyncLogic.EnergySpan(it.startTime, it.endTime, it.energy.inKilocalories)
        }
        if (active > 0 || !may(TotalCaloriesBurnedRecord::class)) return active
        return read<TotalCaloriesBurnedRecord>(time).within {
            it as TotalCaloriesBurnedRecord
            HealthSyncLogic.EnergySpan(it.startTime, it.endTime, it.energy.inKilocalories)
        }
    }

    /** The workouts that started in the window, as exercise: the kind, minutes and active energy (the energy in all where that is all there is). */
    suspend fun workouts(): List<HealthWorkout> = read<ExerciseSessionRecord>().filter { !it.startTime.isBefore(window.start(zone)) }.map { session ->
        val kcal = burned(session)
        HealthWorkout(
            id = session.metadata.id, day = HealthSyncLogic.dayText(session.startTime, zone), time = HealthSyncLogic.timeText(session.startTime, zone),
            name = session.title?.takeIf { it.isNotBlank() } ?: name(session.exerciseType),
            minutes = (Duration.between(session.startTime, session.endTime).toMillis() / 6000.0).roundToLong() / 10.0, energy = kcal.roundToLong().toDouble(),
        )
    }

    private companion object {
        val ASLEEP = setOf(SleepSessionRecord.STAGE_TYPE_SLEEPING, SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_DEEP, SleepSessionRecord.STAGE_TYPE_REM)

        /** The name of a kind of workout in the device's language; the common ones, else "Workout". */
        fun name(type: Int): String = when (type) {
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> Texts.get(R.string.running)
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> Texts.get(R.string.walking)
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> Texts.get(R.string.hiking)
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> Texts.get(R.string.cycling)
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> Texts.get(R.string.swimming)
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING, ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> Texts.get(R.string.rowing)
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> Texts.get(R.string.elliptical)
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING, ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> Texts.get(R.string.stair_climbing)
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> Texts.get(R.string.strength_training)
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> Texts.get(R.string.interval_training)
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> Texts.get(R.string.yoga)
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> Texts.get(R.string.pilates)
            ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> Texts.get(R.string.dance)
            ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP -> Texts.get(R.string.cross_training)
            ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> Texts.get(R.string.football)
            ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> Texts.get(R.string.tennis)
            ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> Texts.get(R.string.basketball)
            ExerciseSessionRecord.EXERCISE_TYPE_SKIING -> Texts.get(R.string.skiing)
            ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING -> Texts.get(R.string.snowboarding)
            ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING -> Texts.get(R.string.climbing)
            ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS -> Texts.get(R.string.martial_arts)
            ExerciseSessionRecord.EXERCISE_TYPE_BOXING -> Texts.get(R.string.boxing)
            ExerciseSessionRecord.EXERCISE_TYPE_GOLF -> Texts.get(R.string.golf)
            ExerciseSessionRecord.EXERCISE_TYPE_PADDLING -> Texts.get(R.string.paddling)
            ExerciseSessionRecord.EXERCISE_TYPE_SKATING, ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING -> Texts.get(R.string.skating)
            ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> Texts.get(R.string.stretching)
            else -> Texts.get(R.string.workout)
        }
    }
}

/** Syncs with Health Connect about hourly while the app is closed. */
class HealthSyncJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(parameters: JobParameters): Boolean {
        val app = application as NomdApplication
        work = app.model.scope.launch {
            try {
                app.health.syncInBackground()
            } finally {
                jobFinished(parameters, false)
            }
        }
        return true
    }

    override fun onStopJob(parameters: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        const val ID = 1
    }
}
