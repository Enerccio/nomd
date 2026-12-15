import NomdProtocol
import Testing
@testable import NomdClient

@Suite struct FoodOrderTests {
    private func food(_ name: String, brand: String? = nil, category: String? = nil, energy: Double? = nil,
                      created: String? = nil, modified: String? = nil) -> FoodSummary {
        FoodSummary(id: name, name: name, brand: brand, kind: .food, own: true, perUnit: false, energy: energy,
                    portions: [], hasPhoto: false, category: category, created: created, modified: modified)
    }

    private func names(_ order: FoodOrder, _ foods: [FoodSummary]) -> [String] {
        order.sorted(foods).map(\.name)
    }

    @Test func byNameEitherWay() {
        let foods = [food("pear"), food("Apple"), food("banana 10"), food("banana 9")]
        #expect(names(FoodOrder(.name), foods) == ["Apple", "banana 9", "banana 10", "pear"])
        #expect(names(FoodOrder(.name, descending: true), foods) == ["pear", "banana 10", "banana 9", "Apple"])
    }

    @Test func aMissingValueComesLastEitherWay() {
        let foods = [food("a", energy: 300), food("b"), food("c", energy: 50), food("d", energy: 50)]
        #expect(names(FoodOrder(.energy), foods) == ["c", "d", "a", "b"])
        #expect(names(FoodOrder(.energy, descending: true), foods) == ["a", "c", "d", "b"])
        let branded = [food("x", brand: ""), food("y", brand: "Zeta"), food("z", brand: "Alpha")]
        #expect(names(FoodOrder(.brand), branded) == ["z", "y", "x"])
    }

    @Test func aLongListSortsAtOnce() {
        // each date is read once, not in every comparison: thousands of recipes sort in well under a second
        let foods = (0..<5000).map { i in
            food("recipe \(i)", created: "2026-0\(i % 9 + 1)-1\(i % 9)T10:00:\(10 + i % 50)Z",
                 modified: "2026-11-0\(i % 9 + 1)T10:00:00.\(100 + i % 900)Z")
        }
        let start = ContinuousClock.now
        for key in [FoodOrder.Key.modified, .created, .name, .energy] {
            #expect(FoodOrder(key, descending: true).sorted(foods).count == 5000)
        }
        #expect(ContinuousClock.now - start < .seconds(2))
    }

    @Test func byDate() {
        let foods = [food("old", created: "2026-01-02T10:00:00Z", modified: "2026-12-01T10:00:00.250Z"),
                     food("new", created: "2026-11-02T10:00:00.5Z", modified: "2026-11-03T10:00:00Z"),
                     food("none")]
        #expect(names(FoodOrder(.created, descending: true), foods) == ["new", "old", "none"])
        #expect(names(FoodOrder(.modified, descending: true), foods) == ["old", "new", "none"])
        #expect(names(FoodOrder(.category), [food("b", category: "Fruit"), food("a", category: "Dairy")]) == ["a", "b"])
    }

    @Test func theServersOrderIsKept() {
        let foods = [food("b"), food("a"), food("c")]
        #expect(names(FoodOrder(.match), foods) == ["b", "a", "c"])
    }

    @Test func keptAsText() {
        let fallback = FoodOrder(.name)
        #expect(FoodOrder(.energy, descending: true).stored == "energy:desc")
        #expect(FoodOrder(stored: "energy:desc", fallback: fallback) == FoodOrder(.energy, descending: true))
        #expect(FoodOrder(stored: "modified:asc", fallback: fallback) == FoodOrder(.modified))
        #expect(FoodOrder(stored: nil, fallback: fallback) == fallback)
        #expect(FoodOrder(stored: "colour:asc", fallback: fallback) == fallback)
    }
}
