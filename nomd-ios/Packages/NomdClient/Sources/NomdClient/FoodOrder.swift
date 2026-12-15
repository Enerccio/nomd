import Foundation
import NomdProtocol

/// How a list of foods is sorted: by which value and which way, as the web's food tables sort. It is kept as text
/// (`energy:desc`), the same form the web keeps its sort in.
public struct FoodOrder: Equatable, Sendable {
    public enum Key: String, CaseIterable, Sendable {
        /// The order the server gave (the best match of a search).
        case match
        case name, brand, category, energy, created, modified
    }

    public var key: Key
    public var descending: Bool

    public init(_ key: Key, descending: Bool = false) {
        self.key = key
        self.descending = descending
    }

    /// A kept order; `fallback` when there is none or it can't be read.
    public init(stored: String?, fallback: FoodOrder) {
        guard let stored, let key = Key(rawValue: String(stored.split(separator: ":").first ?? "")) else {
            self = fallback
            return
        }
        self.init(key, descending: stored.hasSuffix(":desc"))
    }

    /// The order as it is kept.
    public var stored: String { key.rawValue + (descending ? ":desc" : ":asc") }

    /// The foods in this order; a food without the value comes last either way, equal ones by name. Each food's value is
    /// read once (a date parsed, a text trimmed), not again in every comparison, so a list of hundreds sorts at once.
    public func sorted(_ foods: [FoodSummary]) -> [FoodSummary] {
        guard key != .match else { return descending ? foods.reversed() : foods }
        let values = foods.map(value)
        let order = foods.indices.sorted { a, b in
            switch compare(values[a], values[b]) {
            case .orderedAscending: return true
            case .orderedDescending: return false
            case .orderedSame:
                let byName = Self.text(foods[a].name, foods[b].name)
                return byName == .orderedSame ? a < b : byName == .orderedAscending
            }
        }
        return order.map { foods[$0] }
    }

    /// A food's value of the key, `nil` when it has none.
    private enum Value {
        case text(String), number(Double), date(Date)
    }

    private func value(_ food: FoodSummary) -> Value? {
        switch key {
        case .match: return nil
        case .name: return .text(food.name)
        case .brand: return food.brand.flatMap(Self.present).map(Value.text)
        case .category: return food.category.flatMap(Self.present).map(Value.text)
        case .energy: return food.energy.map(Value.number)
        case .created: return Self.date(food.created).map(Value.date)
        case .modified: return Self.date(food.modified).map(Value.date)
        }
    }

    private func compare(_ a: Value?, _ b: Value?) -> ComparisonResult {
        switch (a, b) {
        case let (.text(a)?, .text(b)?): return directed(Self.text(a, b))
        case let (.number(a)?, .number(b)?): return directed(a < b ? .orderedAscending : a > b ? .orderedDescending : .orderedSame)
        case let (.date(a)?, .date(b)?): return directed(a.compare(b))
        case (nil, nil): return .orderedSame
        case (nil, _): return .orderedDescending
        case (_, nil): return .orderedAscending
        default: return .orderedSame
        }
    }

    private func directed(_ result: ComparisonResult) -> ComparisonResult {
        guard descending else { return result }
        switch result {
        case .orderedAscending: return .orderedDescending
        case .orderedDescending: return .orderedAscending
        case .orderedSame: return .orderedSame
        }
    }

    private static func present(_ text: String) -> String? {
        text.trimmingCharacters(in: .whitespaces).isEmpty ? nil : text
    }

    private static func text(_ a: String, _ b: String) -> ComparisonResult {
        a.localizedStandardCompare(b)
    }

    private static let plainDates = Date.ISO8601FormatStyle()
    private static let fractionalDates = Date.ISO8601FormatStyle(includingFractionalSeconds: true)

    private static func date(_ text: String?) -> Date? {
        guard let text else { return nil }
        return (try? plainDates.parse(text)) ?? (try? fractionalDates.parse(text))
    }
}
