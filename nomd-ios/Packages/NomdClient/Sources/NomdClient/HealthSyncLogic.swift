import Foundation

/// What the Apple Health sync decides without HealthKit (so it is tested on the Mac): the window, the nights of sleep,
/// the time stamps and which nutrients go to Health in which unit.
public enum HealthSyncLogic {
    /// How far back each sync looks again: late data (a watch synced days later) and deletions in Health.
    public static let lookBackDays = 7
    /// The most days whose nutrition one sync writes (a day is a request to the server).
    public static let nutritionDays = 14

    /// The window of a sync: from the start of a day to the start of tomorrow. The first sync (no last one) starts at
    /// `since`; later ones a week before the last, but never before `since`.
    public static func window(since: Date, lastSync: Date?, now: Date, calendar: Calendar) -> DateInterval {
        var from = calendar.startOfDay(for: since)
        if let lastSync, let back = calendar.date(byAdding: .day, value: -lookBackDays, to: calendar.startOfDay(for: lastSync)),
           back > from {
            from = back
        }
        let tomorrow = calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: now))!
        if from >= tomorrow {
            from = calendar.startOfDay(for: now)
        }
        return DateInterval(start: from, end: tomorrow)
    }

    /// The days of a window (their starts), oldest first.
    public static func days(of window: DateInterval, calendar: Calendar) -> [Date] {
        var days: [Date] = []
        var day = window.start
        while day < window.end {
            days.append(day)
            day = calendar.date(byAdding: .day, value: 1, to: day)!
        }
        return days
    }

    /// A day as the API has it (`2026-12-04`), in the calendar's zone.
    public static func dayText(_ date: Date, calendar: Calendar) -> String {
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 2000, parts.month ?? 1, parts.day ?? 1)
    }

    /// A time of day, `07:30`.
    public static func timeText(_ date: Date, calendar: Calendar) -> String {
        let parts = calendar.dateComponents([.hour, .minute], from: date)
        return String(format: "%02d:%02d", parts.hour ?? 0, parts.minute ?? 0)
    }

    /// A moment with the calendar zone's offset (`2026-12-04T07:30:00+01:00`), as the server reads it.
    public static func instantText(_ date: Date, calendar: Calendar) -> String {
        let formatter = ISO8601DateFormatter()
        formatter.timeZone = calendar.timeZone
        formatter.formatOptions = [.withInternetDateTime]
        return formatter.string(from: date)
    }

    /// A stretch asleep that a source (a watch, the phone, Garmin Connect) wrote.
    public struct SleepSpan: Sendable, Equatable {
        public var start: Date
        public var end: Date
        public var source: String

        public init(start: Date, end: Date, source: String) {
            self.start = start
            self.end = end
            self.source = source
        }
    }

    /// Hours asleep per day (the day the sleep ends: the night before belongs to the morning). Each source's stretches
    /// are merged where they overlap; when several sources tracked the same day, the one that saw the most sleep counts,
    /// so a watch and a phone are not added up.
    public static func sleepHours(_ spans: [SleepSpan], calendar: Calendar) -> [Date: Double] {
        var bySourceAndDay: [String: [Date: [SleepSpan]]] = [:]
        for span in spans where span.end > span.start {
            let day = calendar.startOfDay(for: span.end)
            bySourceAndDay[span.source, default: [:]][day, default: []].append(span)
        }
        var hours: [Date: Double] = [:]
        for days in bySourceAndDay.values {
            for (day, list) in days {
                let total = merged(list).reduce(0) { $0 + $1.end.timeIntervalSince($1.start) } / 3600
                hours[day] = max(hours[day] ?? 0, total)
            }
        }
        return hours
    }

    private static func merged(_ spans: [SleepSpan]) -> [SleepSpan] {
        var result: [SleepSpan] = []
        for span in spans.sorted(by: { $0.start < $1.start }) {
            if let last = result.last, span.start <= last.end {
                result[result.count - 1].end = max(last.end, span.end)
            } else {
                result.append(span)
            }
        }
        return result
    }

    /// A nutrient of nomd written to Health: its HealthKit type (the identifier's raw value), the unit there, and the
    /// factor from nomd's unit.
    public struct NutrientTarget: Sendable, Equatable {
        public var identifier: String
        public var unit: String
        public var factor: Double
    }

    /// nomd's nutrients that Health has, by nomd's code. Water is left out: nomd's is the water in the food, Health's the
    /// water drunk.
    public static let nutrients: [String: NutrientTarget] = {
        func target(_ name: String, _ unit: String, _ factor: Double = 1) -> NutrientTarget {
            NutrientTarget(identifier: "HKQuantityTypeIdentifierDietary" + name, unit: unit, factor: factor)
        }
        return [
            "energy": target("EnergyConsumed", "kcal"),
            "protein": target("Protein", "g"),
            "carbs": target("Carbohydrates", "g"),
            "fat": target("FatTotal", "g"),
            "fiber": target("Fiber", "g"),
            "sugars": target("Sugar", "g"),
            "saturated": target("FatSaturated", "g"),
            "monounsaturated": target("FatMonounsaturated", "g"),
            "polyunsaturated": target("FatPolyunsaturated", "g"),
            "cholesterol": target("Cholesterol", "mg"),
            "sodium": target("Sodium", "mg"),
            "potassium": target("Potassium", "mg"),
            "calcium": target("Calcium", "mg"),
            "iron": target("Iron", "mg"),
            "magnesium": target("Magnesium", "mg"),
            "phosphorus": target("Phosphorus", "mg"),
            "zinc": target("Zinc", "mg"),
            "copper": target("Copper", "mg"),
            "manganese": target("Manganese", "mg"),
            "selenium": target("Selenium", "mcg"),
            "vitamin_a": target("VitaminA", "mcg"),
            "vitamin_b1": target("Thiamin", "mg"),
            "vitamin_b2": target("Riboflavin", "mg"),
            "vitamin_b3": target("Niacin", "mg"),
            "vitamin_b5": target("PantothenicAcid", "mg"),
            "vitamin_b6": target("VitaminB6", "mg"),
            "vitamin_b12": target("VitaminB12", "mcg"),
            "folate": target("Folate", "mcg"),
            "biotin": target("Biotin", "mcg"),
            "vitamin_c": target("VitaminC", "mg"),
            // nomd counts vitamin D in IU, Health in µg: 40 IU = 1 µg
            "vitamin_d": target("VitaminD", "mcg", 1.0 / 40),
            "vitamin_e": target("VitaminE", "mg"),
            "vitamin_k": target("VitaminK", "mcg"),
            "caffeine": target("Caffeine", "mg"),
        ]
    }()

    /// The sync identifier of a day's nutrient in Health: a newer sample with the same one replaces the old.
    public static func syncIdentifier(day: String, nutrient: String) -> String {
        "nomd." + day + "." + nutrient
    }
}
