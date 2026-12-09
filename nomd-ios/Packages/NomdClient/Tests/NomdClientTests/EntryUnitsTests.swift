import NomdProtocol
import Testing
@testable import NomdClient

@Suite struct EntryUnitsTests {
    private func entry(_ id: String, bundle: String? = nil, name: String? = nil) -> DiaryEntry {
        DiaryEntry(id: id, day: "2026-12-09", food: FoodSummary(id: "f" + id, name: id, kind: .food, own: true,
                   perUnit: false, portions: [], hasPhoto: false), bundle: bundle, bundleName: name)
    }

    @Test func aGroupStandsAtItsFirstEntryWithItsEntriesUnderIt() {
        let units = EntryUnit.units([entry("a", bundle: "s", name: "Salad"), entry("b"), entry("c", bundle: "s", name: "Salad")])
        #expect(units.map(\.id) == ["bundle-s", "b"])
        guard case .bundle(_, let name, let entries) = units[0] else { Issue.record("no group"); return }
        #expect(name == "Salad")
        #expect(entries.map(\.id) == ["a", "c"])
    }

    @Test func aGroupOfOneIsNone() {
        #expect(EntryUnit.units([entry("a", bundle: "s"), entry("b")]).map(\.id) == ["a", "b"])
    }

    @Test func movingEntriesGoAsOneBlockBeforeTheUnit() {
        let units = EntryUnit.units([entry("a"), entry("b", bundle: "s"), entry("c", bundle: "s"), entry("d")])
        #expect(EntryUnit.placed(units, moving: ["d"], at: 1) == ["a", "d", "b", "c"])
        #expect(EntryUnit.placed(units, moving: ["b", "c"], at: 0) == ["b", "c", "a", "d"])
        #expect(EntryUnit.placed(units, moving: ["x"], at: 9) == ["a", "b", "c", "d", "x"])
    }

    @Test func entriesDroppedIntoAGroupGoInItsPlace() {
        let units = EntryUnit.units([entry("a"), entry("b", bundle: "s"), entry("c", bundle: "s"), entry("d")])
        #expect(EntryUnit.joined(units, moving: ["d"], bundle: "s", at: 1) == ["a", "b", "d", "c"])
        #expect(EntryUnit.joined(units, moving: ["a", "c"], bundle: "s", at: 0) == ["a", "c", "b", "d"])
    }
}
