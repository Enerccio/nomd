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

    /// The foods in this order; a food without the value comes last either way, equal ones by name.
    public func sorted(_ foods: [FoodSummary]) -> [FoodSummary] {
        guard key != .match else { return descending ? foods.reversed() : foods }
        return foods.enumerated().sorted { a, b in
            switch compare(a.element, b.element) {
            case .orderedAscending: return true
            case .orderedDescending: return false
            case .orderedSame:
                let byName = Self.text(a.element.name, b.element.name)
                return byName == .orderedSame ? a.offset < b.offset : byName == .orderedAscending
            }
        }.map(\.element)
    }

    private func compare(_ a: FoodSummary, _ b: FoodSummary) -> ComparisonResult {
        switch key {
        case .match: return .orderedSame
        case .name: return directed(Self.text(a.name, b.name))
        case .brand: return missingLast(a.brand.flatMap(Self.present), b.brand.flatMap(Self.present), Self.text)
        case .category: return missingLast(a.category.flatMap(Self.present), b.category.flatMap(Self.present), Self.text)
        case .energy: return missingLast(a.energy, b.energy) { $0 < $1 ? .orderedAscending : $0 > $1 ? .orderedDescending : .orderedSame }
        case .created: return missingLast(Self.date(a.created), Self.date(b.created)) { $0.compare($1) }
        case .modified: return missingLast(Self.date(a.modified), Self.date(b.modified)) { $0.compare($1) }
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

    private func missingLast<T>(_ a: T?, _ b: T?, _ compare: (T, T) -> ComparisonResult) -> ComparisonResult {
        switch (a, b) {
        case let (a?, b?): return directed(compare(a, b))
        case (nil, nil): return .orderedSame
        case (nil, _): return .orderedDescending
        case (_, nil): return .orderedAscending
        }
    }

    private static func present(_ text: String) -> String? {
        text.trimmingCharacters(in: .whitespaces).isEmpty ? nil : text
    }

    private static func text(_ a: String, _ b: String) -> ComparisonResult {
        a.localizedStandardCompare(b)
    }

    private static func date(_ text: String?) -> Date? {
        guard let text else { return nil }
        let plain = ISO8601DateFormatter()
        if let date = plain.date(from: text) { return date }
        let fractional = ISO8601DateFormatter()
        fractional.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return fractional.date(from: text)
    }
}
