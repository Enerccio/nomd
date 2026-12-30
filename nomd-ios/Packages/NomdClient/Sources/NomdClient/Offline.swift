import CryptoKit
import Foundation
import NomdProtocol

/// A change of the diary made while the server could not be reached: kept on the device and sent, in the order made, when
/// it can be. An entry it adds has the change's id (`pending-…`) until the server gives it its own.
public struct PendingChange: Codable, Sendable, Identifiable, Equatable {
    public enum Kind: String, Codable, Sendable {
        case addEntry, changeEntry, eatEntry, removeEntry, changeDay, takeStack, addExercise, addBiometric, fromStock
    }

    public let id: String
    public let kind: Kind
    public let method: String
    /// The path of the API, after `/api/v1`.
    public let path: String
    public var body: Data?
    /// The day it changes.
    public let day: String
    public let made: Date
    /// The food an entry adds, to show it before the server knows the entry.
    public var food: FoodSummary?
    /// The entry it changes, eats or removes; the stack it ticks.
    public var target: String?

    public init(id: String = "pending-" + UUID().uuidString.lowercased(), kind: Kind, method: String, path: String, body: Data?,
                day: String, made: Date = Date(), food: FoodSummary? = nil, target: String? = nil) {
        self.id = id
        self.kind = kind
        self.method = method
        self.path = path
        self.body = body
        self.day = day
        self.made = made
        self.food = food
        self.target = target
    }

    /// Whether an id is one of an entry the server does not know yet.
    public static func isPending(_ id: String) -> Bool {
        id.hasPrefix("pending-")
    }
}

/// A change made offline that the server refused when it was sent (the day was finished meanwhile, the entry removed on
/// another device): it is dropped, and the user is told once.
public struct RefusedChange: Sendable, Equatable {
    public let change: PendingChange
    public let message: String
}

/// What the app shows of the connection: whether the server could not be reached at the last call, and the changes waiting.
public struct OfflineStatus: Sendable, Equatable {
    public var offline: Bool
    public var pending: [PendingChange]

    public init(offline: Bool = false, pending: [PendingChange] = []) {
        self.offline = offline
        self.pending = pending
    }
}

/// Thrown instead of the answer of a change that was kept to be sent later: the change is done, as far as the user is concerned.
public struct OfflineQueued: Error, Equatable, Sendable {
    public let change: String
}

enum Offline {
    /// No connection, where the request surely never reached the server: a change may be kept and sent later without being
    /// made twice.
    static func undelivered(_ error: Error) -> Bool {
        guard let error = error as? URLError else { return false }
        switch error.code {
        case .notConnectedToInternet, .cannotConnectToHost, .cannotFindHost, .dnsLookupFailed, .dataNotAllowed,
             .internationalRoamingOff, .callIsActive:
            return true
        default:
            return false
        }
    }

    /// The connection was lost or could not be made (not a call that ran out of time): a turn of the language model, sent
    /// with its key, is sent again.
    static func lost(_ error: Error) -> Bool {
        if undelivered(error) { return true }
        guard let error = error as? URLError else { return false }
        return [.networkConnectionLost, .secureConnectionFailed].contains(error.code)
    }

    /// No connection or no answer: what was read before is shown instead.
    static func unreachable(_ error: Error) -> Bool {
        if undelivered(error) { return true }
        guard let error = error as? URLError else { return false }
        return [.timedOut, .networkConnectionLost, .secureConnectionFailed].contains(error.code)
    }
}

/// The device's copy for working offline, in a folder of its own per server and login: the answers of the reads (the days,
/// the user's foods, the catalog...) and the changes waiting to be sent. Cleared when the user logs out.
final class OfflineStore {
    private let folder: URL
    private let cache: URL
    private let encoder = NomdJSON.makeEncoder()
    private let decoder = NomdJSON.makeDecoder()
    private var writes = 0
    /// How many answers are kept; the oldest go first.
    static let cacheLimit = 400

    private(set) var pending: [PendingChange] = []

    init(folder: URL) {
        self.folder = folder
        cache = folder.appendingPathComponent("cache", isDirectory: true)
        try? FileManager.default.createDirectory(at: cache, withIntermediateDirectories: true)
        if let data = try? Data(contentsOf: outbox), let list = try? decoder.decode([PendingChange].self, from: data) {
            pending = list
        }
    }

    private var outbox: URL { folder.appendingPathComponent("outbox.json") }

    // MARK: the answers of reads

    func keep(_ data: Data, for path: String) {
        try? data.write(to: file(path), options: .atomic)
        writes += 1
        if writes % 50 == 0 { trim() }
    }

    func answer(for path: String) -> Data? {
        try? Data(contentsOf: file(path))
    }

    /// The day read last (any), as the frame of a day never read: its meals, water goal and budget.
    func keepLastDay(_ data: Data) {
        try? data.write(to: cache.appendingPathComponent("last-day.json"), options: .atomic)
    }

    func lastDay() -> Data? {
        try? Data(contentsOf: cache.appendingPathComponent("last-day.json"))
    }

    private func file(_ path: String) -> URL {
        let hash = SHA256.hash(data: Data(path.utf8)).map { String(format: "%02x", $0) }.joined()
        return cache.appendingPathComponent(hash + ".json")
    }

    private func trim() {
        let keys: [URLResourceKey] = [.contentModificationDateKey]
        guard let files = try? FileManager.default.contentsOfDirectory(at: cache, includingPropertiesForKeys: keys),
              files.count > Self.cacheLimit else { return }
        let dated = files.map { ($0, (try? $0.resourceValues(forKeys: Set(keys)).contentModificationDate) ?? .distantPast) }
        for (url, _) in dated.sorted(by: { $0.1 < $1.1 }).prefix(files.count - Self.cacheLimit) {
            try? FileManager.default.removeItem(at: url)
        }
    }

    // MARK: the changes waiting

    func setPending(_ list: [PendingChange]) {
        pending = list
        if let data = try? encoder.encode(list) {
            try? data.write(to: outbox, options: .atomic)
        }
    }

    func clear() {
        pending = []
        try? FileManager.default.removeItem(at: folder)
        try? FileManager.default.createDirectory(at: cache, withIntermediateDirectories: true)
    }
}

/// The changes waiting, put onto a day read before, so the diary shows what the user did offline: entries added, changed,
/// eaten or removed with their calories and macronutrients (the day's other nutrients follow once the server has them),
/// the water, the note, the meals skipped, finishing the day, the supplements ticked, exercise with its energy.
public enum OfflineOverlay {
    static let decoder = NomdJSON.makeDecoder()

    public static func apply(_ day: DiaryDay, _ changes: [PendingChange], now: Date = Date()) -> DiaryDay {
        var day = day
        // a change of an entry finds it by its id, on whichever day it is
        let ofEntries: Set<PendingChange.Kind> = [.changeEntry, .eatEntry, .removeEntry, .fromStock]
        for change in changes where change.day == day.day || ofEntries.contains(change.kind) {
            switch change.kind {
            case .addEntry:
                guard let food = change.food, let input = decode(EntryInput.self, change.body) else { continue }
                let entry = entry(change.id, day: day.day, food: food, amount: input.amount, portion: input.portion,
                                  group: input.mealGroup, time: input.time, planned: input.planned)
                day.entries.append(entry)
                add(entry, to: &day, sign: 1)
            case .changeEntry:
                guard let id = change.target, let index = day.entries.firstIndex(where: { $0.id == id }),
                      let edit = decode(EntryChange.self, change.body) else { continue }
                let old = day.entries[index]
                let changed = changedEntry(old, edit)
                add(old, to: &day, sign: -1)
                add(changed, to: &day, sign: 1)
                day.entries[index] = changed
            case .eatEntry:
                guard let id = change.target, let index = day.entries.firstIndex(where: { $0.id == id }) else { continue }
                day.entries[index].planned = nil
                if day.day == day.today { day.entries[index].time = clock(now) }
            case .removeEntry:
                guard let id = change.target, let index = day.entries.firstIndex(where: { $0.id == id }) else { continue }
                add(day.entries[index], to: &day, sign: -1)
                day.entries.remove(at: index)
            case .changeDay:
                guard let edit = decode(DayChange.self, change.body) else { continue }
                if let completed = edit.completed { day.completed = completed }
                if let note = edit.note { day.note = note.isEmpty ? nil : note }
                if let opinion = edit.opinion { day.opinion = opinion.isEmpty ? nil : opinion }
                if let country = edit.country { day.country = country.isEmpty ? nil : country }
                if let water = edit.water { day.water.amount = max(0, water) }
                if let kcal = edit.saveEnergy, let available = day.saving?.available { day.saving?.moved = min(max(0, kcal), available) }
                if let holiday = edit.holiday { day.mark(holiday: holiday) }
                if let skip = edit.skipMeal {
                    var meals = (day.skippedMeals ?? []).filter { $0.mealGroup != skip.mealGroup }
                    if skip.state != "none" { meals.append(skip) }
                    day.skippedMeals = meals
                }
                if let add = edit.waterAdd { day.water.amount = max(0, day.water.amount + add) }
            case .takeStack:
                guard let stack = change.target, let index = day.stacks.firstIndex(where: { $0.stack == stack }),
                      let take = decode(StackTake.self, change.body) else { continue }
                day.stacks[index].taken = take.taken
            case .addExercise:
                guard let input = decode(ExerciseInput.self, change.body), let energy = input.energy else { continue }
                day.exercises.append(Exercise(id: change.id, day: day.day, activity: input.activity, name: input.activity,
                                              minutes: input.minutes, energy: energy, time: input.time))
                day.budget.burned += energy
                if day.budget.exerciseAdds {
                    day.budget.budget = day.budget.budget.map { $0 + energy }
                    day.budget.left = day.budget.left.map { $0 + energy }
                }
            case .fromStock:
                guard let id = change.target, let index = day.entries.firstIndex(where: { $0.id == id }),
                      let input = decode(EntryStockInput.self, change.body) else { continue }
                day.entries[index].notFromStock = input.fromStock ? nil : true
                if !input.fromStock { day.entries[index].stock = nil }
            case .addBiometric:
                continue
            }
        }
        return day
    }

    /// A food logged: its grams and, from its values per 100 g (per unit), its calories and macronutrients.
    static func entry(_ id: String, day: String, food: FoodSummary, amount: Double, portion: String?, group: String?,
                      time: String?, planned: Bool?) -> DiaryEntry {
        let portionFound = portion.flatMap { key in food.portions.first { $0.key == key || $0.name == key } }
        let grams: Double? = if let portionFound { portionFound.grams.map { $0 * amount } } else { food.perUnit ? nil : amount }
        let factor: Double? = if food.perUnit {
            portionFound == nil || (portionFound?.grams == nil && portionFound?.servings == nil) ? amount : nil
        } else {
            grams.map { $0 / 100 }
        }
        let label = portionFound.map { "\(number(amount)) × \($0.name)" }
        return DiaryEntry(id: id, day: day, food: food, amount: amount, portion: portion, unitLabel: label, grams: grams,
                          mealGroup: group, time: time, planned: planned == true ? true : nil,
                          energy: scaled(food.energy, factor), protein: scaled(food.protein, factor),
                          carbs: scaled(food.carbs, factor), fat: scaled(food.fat, factor))
    }

    private static func changedEntry(_ old: DiaryEntry, _ edit: EntryChange) -> DiaryEntry {
        var entry: DiaryEntry
        if edit.amount != nil || edit.portion != nil {
            let amount = edit.amount ?? old.amount ?? 0
            let portion = edit.portion ?? old.portion
            let fresh = Self.entry(old.id, day: old.day, food: old.food, amount: amount, portion: portion, group: old.mealGroup,
                                   time: old.time, planned: old.planned)
            entry = old
            entry.amount = amount
            entry.portion = portion
            entry.unitLabel = fresh.unitLabel ?? (portion == old.portion ? old.unitLabel : nil)
            // the entry's own values (a database food's) scale with the amount; else from the food
            if let before = old.amount, before > 0, portion == old.portion {
                let ratio = amount / before
                entry.grams = old.grams.map { $0 * ratio }
                entry.energy = old.energy.map { $0 * ratio }
                entry.protein = old.protein.map { $0 * ratio }
                entry.carbs = old.carbs.map { $0 * ratio }
                entry.fat = old.fat.map { $0 * ratio }
            } else {
                entry.grams = fresh.grams
                entry.energy = fresh.energy
                entry.protein = fresh.protein
                entry.carbs = fresh.carbs
                entry.fat = fresh.fat
            }
        } else {
            entry = old
        }
        if let time = edit.time { entry.time = time.isEmpty ? nil : time }
        if let group = edit.mealGroup { entry.mealGroup = group }
        if let planned = edit.planned { entry.planned = planned ? true : nil }
        return entry
    }

    /// Adds (or with -1 takes off) an entry's calories and macronutrients to the day's totals and budget.
    private static func add(_ entry: DiaryEntry, to day: inout DiaryDay, sign: Double) {
        for (code, value) in [("energy", entry.energy), ("protein", entry.protein), ("carbs", entry.carbs), ("fat", entry.fat)] {
            guard let value else { continue }
            if let index = day.totals.firstIndex(where: { $0.code == code }) {
                day.totals[index].value = max(0, day.totals[index].value + sign * value)
            } else if sign > 0 {
                day.totals.append(NutrientValue(code: code, value: value))
            }
        }
        if let energy = entry.energy {
            day.budget.eaten = max(0, day.budget.eaten + sign * energy)
            day.budget.left = day.budget.left.map { $0 - sign * energy }
        }
    }

    private static func scaled(_ value: Double?, _ factor: Double?) -> Double? {
        guard let value, let factor else { return nil }
        return value * factor
    }

    private static func number(_ value: Double) -> String {
        value == value.rounded() ? String(Int(value)) : String(format: "%.1f", value)
    }

    static func clock(_ date: Date) -> String {
        let parts = Calendar.current.dateComponents([.hour, .minute], from: date)
        return String(format: "%02d:%02d", parts.hour ?? 0, parts.minute ?? 0)
    }

    private static func decode<T: Decodable>(_ type: T.Type, _ data: Data?) -> T? {
        data.flatMap { try? decoder.decode(type, from: $0) }
    }
}

extension DiaryDay {
    /// Marks the day as a holiday or not, and raises or lowers its budget by what the holiday adds.
    mutating func mark(holiday on: Bool) {
        guard let holiday, holiday.on != on else { return }
        let change = (on ? 1 : -1) * (holiday.raise ?? 0)
        self.holiday?.on = on
        budget.limit = budget.limit.map { $0 + change }
        budget.budget = budget.budget.map { $0 + change }
        budget.left = budget.left.map { $0 + change }
    }
}
