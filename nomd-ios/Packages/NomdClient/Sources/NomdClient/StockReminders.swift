import Foundation
import NomdProtocol

/// A reminder of the inventory: food whose date comes, or chilled food that still waits to be put away.
public struct StockReminder: Sendable, Equatable {
    public enum Kind: String, Sendable { case expiring, cold }

    /// The same reminder has the same id, so planning again replaces it.
    public let id: String
    public let kind: Kind
    public let at: Date
    public let names: [String]
}

/// Which reminders the inventory asks for; the app hands them to the system.
public enum StockReminders {
    /// Chilled food may wait this long to be put away.
    static let coldAfter: TimeInterval = 2 * 3600
    /// The system keeps 64 reminders of an app: the nearest are enough, they are planned again with every look.
    static let most = 30
    /// The hour a day's reminder comes.
    static let hour = 9

    public static func plan(_ inventory: Inventory, now: Date, calendar: Calendar = .current) -> [StockReminder] {
        var reminders: [StockReminder] = []
        let formatter = ISO8601DateFormatter()
        let cold = inventory.items.filter { $0.waiting && $0.coldPlace != nil }
        let since = cold.compactMap { $0.addedAt.flatMap(formatter.date(from:)) }.min()
        if let since, since.addingTimeInterval(coldAfter) > now {
            reminders.append(StockReminder(id: "stock-cold", kind: .cold, at: since.addingTimeInterval(coldAfter), names: names(cold)))
        }
        let warn = inventory.settings.warnDays ?? 3
        var days: [Date: [StockItem]] = [:]
        for item in inventory.items where item.left > 0 && item.unit != .staple {
            guard let until = item.until.flatMap({ day($0, calendar) }) else { continue }
            // once when the warning begins, once on the last day
            for before in Set([warn, 0]) {
                guard let at = calendar.date(byAdding: .day, value: -before, to: until), at > now else { continue }
                days[at, default: []].append(item)
            }
        }
        for (at, items) in days.sorted(by: { $0.key < $1.key }).prefix(most) {
            let parts = calendar.dateComponents([.year, .month, .day], from: at)
            let id = String(format: "stock-%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
            reminders.append(StockReminder(id: id, kind: .expiring, at: at, names: names(items)))
        }
        return reminders
    }

    private static func names(_ items: [StockItem]) -> [String] {
        var names: [String] = []
        for name in items.compactMap({ $0.food?.name ?? $0.name }) where !names.contains(name) { names.append(name) }
        return names
    }

    private static func day(_ iso: String, _ calendar: Calendar) -> Date? {
        let parts = iso.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        return calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2], hour: hour))
    }
}
