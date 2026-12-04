import Foundation
import NomdClient
import NomdProtocol
import Observation
#if canImport(HealthKit)
import HealthKit
#endif

/// The sync with Apple Health: measurements (weight, body fat, heart rate, HRV, SpO₂, respiration, sleep...) and workouts
/// are read from Health and sent to the server as biometrics and exercise (`POST /health/sync`), a window a time; the
/// day's nutrition can be written to Health. Runs when the app opens, when Health has new data (background delivery) and
/// on "Sync now". What Garmin Connect, a watch or a scale write to Health so reaches nomd without their own APIs.
@MainActor @Observable
public final class AppleHealth {
    /// Whether the sync is on (the user turned it on; the first time asks Health for access).
    public private(set) var enabled: Bool
    /// The first day read from Health: data before it is not synced (it may already be in nomd from an import).
    public private(set) var since: Date
    /// Whether the day's nutrition is written to Health.
    public private(set) var writesNutrition: Bool
    public private(set) var syncing = false
    public private(set) var lastSync: Date?
    /// What the last sync did, for the user.
    public private(set) var lastResult: String?
    public private(set) var lastError: String?

    @ObservationIgnored weak var model: AppModel?
    @ObservationIgnored private let defaults: UserDefaults
    @ObservationIgnored private var observing = false

    /// A sync started by Health's notifications or the app opening waits this long after the last one.
    private static let pause: TimeInterval = 10 * 60

    init(defaults: UserDefaults) {
        self.defaults = defaults
        enabled = defaults.bool(forKey: "health.enabled")
        since = defaults.object(forKey: "health.since") as? Date
            ?? Calendar.current.date(byAdding: .day, value: -30, to: Calendar.current.startOfDay(for: Date()))!
        writesNutrition = defaults.bool(forKey: "health.writesNutrition")
        lastSync = defaults.object(forKey: "health.lastSync") as? Date
        lastResult = defaults.string(forKey: "health.lastResult")
    }

    /// Whether this device has Health (not an iPad without it, not the Mac).
    public static var available: Bool {
        #if canImport(HealthKit)
        return HKHealthStore.isHealthDataAvailable()
        #else
        return false
        #endif
    }

    // MARK: settings

    /// Turns the sync on (asks Health for access, then syncs) or off.
    public func setEnabled(_ on: Bool) async {
        enabled = on
        defaults.set(on, forKey: "health.enabled")
        if on {
            await sync(interactive: true)
            startObserving()
        }
    }

    /// Moves the first day read; the next sync reads everything from it again.
    public func setSince(_ date: Date) {
        since = Calendar.current.startOfDay(for: date)
        defaults.set(since, forKey: "health.since")
        forgetLastSync()
    }

    public func setWritesNutrition(_ on: Bool) async {
        writesNutrition = on
        defaults.set(on, forKey: "health.writesNutrition")
        if on && enabled {
            await sync(interactive: true)
        }
    }

    /// After a logout: the next login's sync starts again at `since`.
    func forgetLastSync() {
        lastSync = nil
        defaults.removeObject(forKey: "health.lastSync")
    }

    // MARK: syncing

    /// A sync the app starts by itself (opening, Health's notification): not more often than every few minutes.
    public func syncIfDue() async {
        if let lastSync, Date().timeIntervalSince(lastSync) < Self.pause {
            return
        }
        await sync(interactive: false)
    }

    /// Reads the window from Health, sends it, writes the nutrition. Interactive: may ask Health for access and shows
    /// an error to the user; else the error is only kept for the settings screen.
    public func sync(interactive: Bool) async {
        #if canImport(HealthKit)
        guard enabled, Self.available, !syncing, let model, model.signedIn, let api = model.client else { return }
        syncing = true
        defer { syncing = false }
        do {
            let reader = HealthReader()
            if interactive {
                try await reader.authorize(writing: writesNutrition)
            }
            let calendar = Calendar.current
            let now = Date()
            let window = HealthSyncLogic.window(since: since, lastSync: lastSync, now: now, calendar: calendar)
            let samples = try await reader.samples(in: window, calendar: calendar)
            let workouts = try await reader.workouts(in: window, calendar: calendar)
            let result = try await api.syncHealth(HealthSync(
                source: "apple_health",
                from: HealthSyncLogic.instantText(window.start, calendar: calendar),
                to: HealthSyncLogic.instantText(window.end, calendar: calendar),
                metrics: HealthReader.metrics, samples: samples, workouts: workouts))
            if writesNutrition {
                try await writeNutrition(window: window, api: api, reader: reader, calendar: calendar)
            }
            lastSync = now
            defaults.set(now, forKey: "health.lastSync")
            let measurements = result.biometrics.added + result.biometrics.changed + result.biometrics.removed
            let exercise = (result.workouts?.added ?? 0) + (result.workouts?.changed ?? 0) + (result.workouts?.removed ?? 0)
            lastResult = String(localized: "\(measurements) measurements and \(exercise) workouts changed")
            defaults.set(lastResult, forKey: "health.lastResult")
            lastError = nil
            if measurements + exercise > 0 {
                model.diaryChanged()
            }
        } catch {
            lastError = AppModel.message(error)
            if interactive {
                model.report(error)
            }
        }
        #endif
    }

    #if canImport(HealthKit)
    /// The last days of the window (at most `nutritionDays`): each day's totals as one sample per nutrient, which replaces
    /// the day's earlier one (sync identifier); nutrients the day no longer has are removed from Health.
    private func writeNutrition(window: DateInterval, api: NomdClient, reader: HealthReader, calendar: Calendar) async throws {
        let days = HealthSyncLogic.days(of: window, calendar: calendar).suffix(HealthSyncLogic.nutritionDays)
        var totals: [(start: Date, day: String, values: [String: Double])] = []
        for start in days {
            let day = HealthSyncLogic.dayText(start, calendar: calendar)
            let diary = try await api.day(day)
            totals.append((start, day, Dictionary(diary.totals.map { ($0.code, $0.value) }, uniquingKeysWith: { first, _ in first })))
        }
        try await reader.writeNutrition(totals, calendar: calendar)
    }
    #endif

    /// Listens to Health for new data while the app lives, also in the background (Health wakes the app about hourly).
    public func startObserving() {
        #if canImport(HealthKit)
        guard enabled, Self.available, !observing else { return }
        observing = true
        HealthReader.observe { [weak self] in
            await self?.syncIfDue()
        }
        #endif
    }
}

#if canImport(HealthKit)
/// What is read from and written to HealthKit; no state but the store.
struct HealthReader: Sendable {
    private static let store = HKHealthStore()

    /// A type read sample by sample: each value is a measurement at its time.
    private struct Single {
        let type: HKQuantityTypeIdentifier
        let unit: HKUnit
        let factor: Double
        let metric: String
        let nomdUnit: String
    }

    /// A type read as daily statistics: each day's minimum, average and maximum, stamped at the day's start.
    private struct Daily {
        let type: HKQuantityTypeIdentifier
        let unit: HKUnit
        let factor: Double
        let minimum: String?
        let average: String?
        let maximum: String?
        let nomdUnit: String
    }

    private static let singles = [
        Single(type: .bodyMass, unit: .gramUnit(with: .kilo), factor: 1, metric: "weight", nomdUnit: "kg"),
        Single(type: .bodyFatPercentage, unit: .percent(), factor: 100, metric: "body_fat", nomdUnit: "%"),
        Single(type: .height, unit: .meterUnit(with: .centi), factor: 1, metric: "height", nomdUnit: "cm"),
        Single(type: .waistCircumference, unit: .meterUnit(with: .centi), factor: 1, metric: "waist", nomdUnit: "cm"),
        Single(type: .bloodPressureSystolic, unit: .millimeterOfMercury(), factor: 1, metric: "bp_systolic", nomdUnit: "mmHg"),
        Single(type: .bloodPressureDiastolic, unit: .millimeterOfMercury(), factor: 1, metric: "bp_diastolic", nomdUnit: "mmHg"),
    ]

    private static let perMinute = HKUnit.count().unitDivided(by: .minute())

    private static let dailies = [
        Daily(type: .restingHeartRate, unit: perMinute, factor: 1, minimum: nil, average: "resting_hr", maximum: nil, nomdUnit: "bpm"),
        Daily(type: .heartRate, unit: perMinute, factor: 1, minimum: "hr_min", average: "hr_avg", maximum: "hr_max", nomdUnit: "bpm"),
        Daily(type: .heartRateVariabilitySDNN, unit: .secondUnit(with: .milli), factor: 1, minimum: nil, average: "hrv", maximum: nil, nomdUnit: "ms"),
        Daily(type: .oxygenSaturation, unit: .percent(), factor: 100, minimum: "spo2_min", average: "spo2_avg", maximum: nil, nomdUnit: "%"),
        Daily(type: .respiratoryRate, unit: perMinute, factor: 1, minimum: nil, average: "respiration_avg", maximum: nil, nomdUnit: "brpm"),
    ]

    /// Every metric a sync covers: the server removes its Apple Health values of them that Health no longer has.
    static let metrics: [String] = singles.map(\.metric)
        + dailies.flatMap { [$0.minimum, $0.average, $0.maximum].compactMap { $0 } } + ["sleep"]

    private static var readTypes: Set<HKObjectType> {
        var types: Set<HKObjectType> = Set(singles.map { HKQuantityType($0.type) })
        types.formUnion(dailies.map { HKQuantityType($0.type) })
        types.insert(HKCategoryType(.sleepAnalysis))
        types.insert(HKObjectType.workoutType())
        types.insert(HKQuantityType(.activeEnergyBurned))
        return types
    }

    private static var nutritionTypes: [String: HKQuantityType] {
        var types: [String: HKQuantityType] = [:]
        for (code, target) in HealthSyncLogic.nutrients {
            if let type = HKQuantityType.quantityType(forIdentifier: HKQuantityTypeIdentifier(rawValue: target.identifier)) {
                types[code] = type
            }
        }
        return types
    }

    func authorize(writing: Bool) async throws {
        let share: Set<HKSampleType> = writing ? Set(Self.nutritionTypes.values) : []
        try await Self.store.requestAuthorization(toShare: share, read: Self.readTypes)
    }

    private func range(_ window: DateInterval) -> NSPredicate {
        HKQuery.predicateForSamples(withStart: window.start, end: window.end, options: .strictStartDate)
    }

    /// The measurements of the window, in nomd's metrics and units.
    func samples(in window: DateInterval, calendar: Calendar) async throws -> [HealthSample] {
        var samples: [HealthSample] = []
        func add(_ metric: String, _ value: Double, _ unit: String, _ at: Date) {
            guard value.isFinite else { return }
            samples.append(HealthSample(metric: metric, value: (value * 100).rounded() / 100, unit: unit,
                                        at: HealthSyncLogic.instantText(at, calendar: calendar)))
        }
        for single in Self.singles {
            let query = HKSampleQueryDescriptor(predicates: [.quantitySample(type: HKQuantityType(single.type), predicate: range(window))],
                                                sortDescriptors: [SortDescriptor(\.startDate)])
            for sample in try await query.result(for: Self.store) {
                add(single.metric, sample.quantity.doubleValue(for: single.unit) * single.factor, single.nomdUnit, sample.startDate)
            }
        }
        for daily in Self.dailies {
            var options: HKStatisticsOptions = []
            if daily.minimum != nil { options.insert(.discreteMin) }
            if daily.average != nil { options.insert(.discreteAverage) }
            if daily.maximum != nil { options.insert(.discreteMax) }
            let query = HKStatisticsCollectionQueryDescriptor(
                predicate: .quantitySample(type: HKQuantityType(daily.type), predicate: range(window)),
                options: options, anchorDate: window.start, intervalComponents: DateComponents(day: 1))
            for statistics in try await query.result(for: Self.store).statistics() {
                let day = calendar.startOfDay(for: statistics.startDate)
                guard day >= window.start && day < window.end else { continue }
                if let metric = daily.minimum, let value = statistics.minimumQuantity()?.doubleValue(for: daily.unit) {
                    add(metric, value * daily.factor, daily.nomdUnit, day)
                }
                if let metric = daily.average, let value = statistics.averageQuantity()?.doubleValue(for: daily.unit) {
                    add(metric, value * daily.factor, daily.nomdUnit, day)
                }
                if let metric = daily.maximum, let value = statistics.maximumQuantity()?.doubleValue(for: daily.unit) {
                    add(metric, value * daily.factor, daily.nomdUnit, day)
                }
            }
        }
        // the night before the window's first day ends in it: read a day earlier
        let earlier = DateInterval(start: calendar.date(byAdding: .day, value: -1, to: window.start)!, end: window.end)
        let sleepQuery = HKSampleQueryDescriptor(predicates: [.categorySample(type: HKCategoryType(.sleepAnalysis), predicate: range(earlier))],
                                                 sortDescriptors: [SortDescriptor(\.startDate)])
        let asleep = HKCategoryValueSleepAnalysis.allAsleepValues.map(\.rawValue)
        let spans = try await sleepQuery.result(for: Self.store)
            .filter { asleep.contains($0.value) }
            .map { HealthSyncLogic.SleepSpan(start: $0.startDate, end: $0.endDate, source: $0.sourceRevision.source.bundleIdentifier) }
        for (day, hours) in HealthSyncLogic.sleepHours(spans, calendar: calendar) where day >= window.start && day < window.end && hours > 0 {
            add("sleep", hours, "h", day)
        }
        return samples
    }

    /// The workouts that started in the window, as exercise: the kind, minutes and active energy.
    func workouts(in window: DateInterval, calendar: Calendar) async throws -> [HealthWorkout] {
        let query = HKSampleQueryDescriptor(predicates: [.workout(range(window))], sortDescriptors: [SortDescriptor(\.startDate)])
        return try await query.result(for: Self.store).map { workout in
            let energy = workout.statistics(for: HKQuantityType(.activeEnergyBurned))?.sumQuantity()?.doubleValue(for: .kilocalorie()) ?? 0
            return HealthWorkout(id: workout.uuid.uuidString, day: HealthSyncLogic.dayText(workout.startDate, calendar: calendar),
                                 time: HealthSyncLogic.timeText(workout.startDate, calendar: calendar),
                                 name: Self.name(workout.workoutActivityType),
                                 minutes: (workout.duration / 60 * 10).rounded() / 10,
                                 energy: energy.isFinite ? energy.rounded() : 0)
        }
    }

    /// Writes each day's totals (nomd's codes and units) as a sample per nutrient spanning the day.
    func writeNutrition(_ days: [(start: Date, day: String, values: [String: Double])], calendar: Calendar) async throws {
        let types = Self.nutritionTypes
        let version = Int(Date().timeIntervalSince1970)
        var save: [HKQuantitySample] = []
        var remove: [HKQuantityType: [String]] = [:]
        for day in days {
            let end = calendar.date(byAdding: .day, value: 1, to: day.start)!.addingTimeInterval(-1)
            for (code, type) in types {
                guard let target = HealthSyncLogic.nutrients[code] else { continue }
                let id = HealthSyncLogic.syncIdentifier(day: day.day, nutrient: code)
                if let value = day.values[code], value > 0, value.isFinite {
                    save.append(HKQuantitySample(type: type, quantity: HKQuantity(unit: HKUnit(from: target.unit), doubleValue: value * target.factor),
                                                 start: day.start, end: end,
                                                 metadata: [HKMetadataKeySyncIdentifier: id, HKMetadataKeySyncVersion: version]))
                } else {
                    remove[type, default: []].append(id)
                }
            }
        }
        if !save.isEmpty {
            try await Self.store.save(save)
        }
        for (type, ids) in remove {
            // only this app's samples can be deleted: other apps' food stays
            let predicate = HKQuery.predicateForObjects(withMetadataKey: HKMetadataKeySyncIdentifier, allowedValues: ids)
            _ = try? await Self.store.deleteObjects(of: type, predicate: predicate)
        }
    }

    /// Health tells about new weight, sleep, workouts and heart data, also in the background (about hourly).
    @MainActor static func observe(_ changed: @escaping @MainActor @Sendable () async -> Void) {
        let types: [HKSampleType] = [HKQuantityType(.bodyMass), HKCategoryType(.sleepAnalysis), HKObjectType.workoutType(),
                                     HKQuantityType(.restingHeartRate), HKQuantityType(.heartRateVariabilitySDNN)]
        for type in types {
            let query = HKObserverQuery(sampleType: type, predicate: nil) { _, completion, error in
                guard error == nil else {
                    completion()
                    return
                }
                // Health's completion may be called from any thread
                let done = Completion(call: completion)
                Task { @MainActor in
                    await changed()
                    done.call()
                }
            }
            store.execute(query)
            store.enableBackgroundDelivery(for: type, frequency: .hourly) { _, _ in }
        }
    }

    private struct Completion: @unchecked Sendable {
        let call: () -> Void
    }

    /// The name of a kind of workout in the phone's language; the common ones, else "Workout".
    static func name(_ type: HKWorkoutActivityType) -> String {
        switch type {
        case .running: String(localized: "Running")
        case .walking: String(localized: "Walking")
        case .hiking: String(localized: "Hiking")
        case .cycling: String(localized: "Cycling")
        case .swimming: String(localized: "Swimming")
        case .rowing: String(localized: "Rowing")
        case .elliptical: String(localized: "Elliptical")
        case .stairClimbing, .stairs: String(localized: "Stair climbing")
        case .traditionalStrengthTraining, .functionalStrengthTraining: String(localized: "Strength training")
        case .highIntensityIntervalTraining: String(localized: "Interval training")
        case .yoga: String(localized: "Yoga")
        case .pilates: String(localized: "Pilates")
        case .dance, .cardioDance, .socialDance: String(localized: "Dance")
        case .crossTraining: String(localized: "Cross training")
        case .coreTraining: String(localized: "Core training")
        case .mixedCardio: String(localized: "Cardio")
        case .soccer: String(localized: "Football")
        case .tennis: String(localized: "Tennis")
        case .basketball: String(localized: "Basketball")
        case .crossCountrySkiing: String(localized: "Cross-country skiing")
        case .downhillSkiing: String(localized: "Skiing")
        case .snowboarding: String(localized: "Snowboarding")
        case .climbing: String(localized: "Climbing")
        case .martialArts: String(localized: "Martial arts")
        case .boxing, .kickboxing: String(localized: "Boxing")
        case .golf: String(localized: "Golf")
        case .paddleSports: String(localized: "Paddling")
        case .skatingSports: String(localized: "Skating")
        case .flexibility, .cooldown: String(localized: "Stretching")
        default: String(localized: "Workout")
        }
    }
}
#endif
