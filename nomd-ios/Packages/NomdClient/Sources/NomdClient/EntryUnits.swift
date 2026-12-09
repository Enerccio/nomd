import Foundation
import NomdProtocol

/// A meal's entries as the diary shows them: each entry on its own, or the user's group of foods (eaten as one dish,
/// "salad") with its entries under it, at the place of its first one. A group of one entry is none.
public enum EntryUnit: Identifiable, Sendable {
    case entry(DiaryEntry)
    case bundle(key: String, name: String?, entries: [DiaryEntry])

    public var id: String {
        switch self {
        case .entry(let entry): entry.id
        case .bundle(let key, _, _): "bundle-" + key
        }
    }

    /// The entries it stands for, in their order.
    public var entries: [DiaryEntry] {
        switch self {
        case .entry(let entry): [entry]
        case .bundle(_, _, let entries): entries
        }
    }

    /// The units of a meal's entries (in their order).
    public static func units(_ entries: [DiaryEntry]) -> [EntryUnit] {
        var sizes: [String: Int] = [:]
        for entry in entries {
            if let bundle = entry.bundle { sizes[bundle, default: 0] += 1 }
        }
        var units: [EntryUnit] = []
        var at: [String: Int] = [:]
        for entry in entries {
            guard let bundle = entry.bundle, sizes[bundle, default: 0] >= 2 else {
                units.append(.entry(entry))
                continue
            }
            if let index = at[bundle], case .bundle(let key, let name, let members) = units[index] {
                units[index] = .bundle(key: key, name: name, entries: members + [entry])
            } else {
                at[bundle] = units.count
                units.append(.bundle(key: bundle, name: entry.bundleName, entries: [entry]))
            }
        }
        return units
    }

    /// The entries' ids with the moving ones put into the group `bundle` as one block before its entry at `index` (its
    /// end when it is past the last); the rest keep their order.
    public static func joined(_ units: [EntryUnit], moving: [String], bundle: String, at index: Int) -> [String] {
        units.flatMap { unit -> [String] in
            var ids = unit.entries.map(\.id).filter { !moving.contains($0) }
            if case .bundle(let key, _, _) = unit, key == bundle {
                ids.insert(contentsOf: moving, at: min(max(index, 0), ids.count))
            }
            return ids
        }
    }

    /// The entries' ids with the moving ones put as one block before the unit at `offset` (the end when it is past the
    /// last); the rest keep their order.
    public static func placed(_ units: [EntryUnit], moving: [String], at offset: Int) -> [String] {
        var blocks = units.map { $0.entries.map(\.id).filter { !moving.contains($0) } }
        let place = min(max(offset, 0), blocks.count)
        blocks.insert(moving, at: place)
        return blocks.flatMap { $0 }
    }
}
