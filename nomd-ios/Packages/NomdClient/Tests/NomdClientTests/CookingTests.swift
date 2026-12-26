import Foundation
import Testing
import NomdProtocol
@testable import NomdClient

@Suite struct CookingTests {
    let server = URL(string: "http://nomd.test:8080/")!

    private func client(_ fake: FakeServer) -> NomdClient {
        NomdClient(server: server, store: MemoryCredentialStore(Credentials(token: "k")), transport: fake)
    }

    private func food(_ id: String) -> FoodSummary {
        FoodSummary(id: id, name: id, kind: .food, own: true, perUnit: false, portions: [], hasPhoto: false)
    }

    private func lot(_ id: String, _ food: String, left: Double, size: Double?) -> StockItem {
        StockItem(id: id, food: self.food(food), waiting: false, unit: .package, left: left, size: size, measure: size.map { $0 * left })
    }

    private func line(_ food: String, needed: Double, available: Double, takes: [CookingTake] = [], lots: [StockItem] = [],
                      spoiled: [StockItem] = [], staple: Bool = false) -> CookingLine {
        CookingLine(food: food, name: food, needed: needed, available: available, unit: "g",
                    have: available >= needed ? .have : available > 0 ? .partly : .missing, lacking: max(0, needed - available),
                    staple: staple, last: false, takes: takes, lots: lots, maybe: [], spoiled: spoiled)
    }

    private func plan(_ lines: [CookingLine], share: Double = 1) -> CookingPlan {
        CookingPlan(recipe: "r", share: share, lines: lines, state: .food, portions: [], cookings: [])
    }

    @Test func thePlanIsTakenAsItIsAndWhatTheUserCorrects() {
        let opened = lot("a", "rice", left: 0.5, size: 200)
        let closed = lot("b", "rice", left: 2, size: 200)
        let old = lot("c", "rice", left: 1, size: 200)
        let rice = line("rice", needed: 150, available: 500, takes: [CookingTake(item: "a", amount: 0.5, measure: 100, standIn: false),
                                                                     CookingTake(item: "b", amount: 0.25, measure: 50, standIn: false)],
                        lots: [opened, closed], spoiled: [old])
        var draft = CookingDraft(plan: plan([rice]))
        #expect(draft.rows.map(\.value) == [100, 50, nil])
        #expect(draft.note(0) == nil)
        let sent = draft.input(key: "k", amount: 1, portion: nil, store: true)
        #expect(sent.takes?.map(\.item) == ["a", "b"])
        #expect(sent.takes?.map(\.amount) == [0.5, 0.25])
        #expect(sent.store == true)

        draft.rows[0].value = nil
        draft.rows[1].value = 1000
        draft.rows[2].value = 50
        let corrected = draft.input(key: "k", amount: 1, portion: nil, store: false)
        #expect(corrected.takes?.map(\.item) == ["b", "c"])
        #expect(corrected.takes?.map(\.amount) == [2, 0.25])
        for index in draft.rows.indices { draft.rows[index].value = nil }
        #expect(draft.note(0) == .nothing)
        #expect(draft.input(key: "k", amount: 1, portion: nil, store: false).takes == [])
        for index in draft.rows.indices { draft.rows[index].value = 400 }
        #expect(draft.note(0) == .last)
    }

    @Test func aFoodPickedForWhatIsMissingStaysWhenTheAmountChanges() {
        let butter = line("butter", needed: 100, available: 0)
        var draft = CookingDraft(plan: plan([line("salt", needed: 5, available: 0, staple: true), butter]))
        #expect(draft.note(0) == .staple)
        draft.pick(lot("m", "margarine", left: 1, size: 250), for: 1)
        draft.pick(lot("m", "margarine", left: 1, size: 250), for: 1)
        #expect(draft.rows(of: 1).map(\.value) == [100])
        draft.remember(draft.rows(of: 1)[0], true)
        draft.update(plan([line("butter", needed: 50, available: 0)], share: 0.5))
        #expect(draft.rows.map(\.value) == [50])
        #expect(draft.remembers(draft.rows[0]))
        let sent = draft.input(key: "k", amount: 0.5, portion: nil, store: false)
        #expect(sent.takes == [CookingTakeInput(item: "m", amount: 0.2)])
        #expect(sent.standIns == [StandInInput(food: "butter", atHome: "margarine")])
    }

    @Test func aStoredRecipeIsTakenInGrams() {
        var broth = line("broth", needed: 200, available: 400)
        broth.leftover = CookingLeftover(storage: "s", grams: 200)
        let draft = CookingDraft(plan: plan([broth]))
        #expect(draft.note(0) == nil)
        #expect(draft.input(key: "k", amount: 1, portion: nil, store: false).leftovers == [CookingLeftoverInput(storage: "s", grams: 200)])
    }

    @Test func thePlanIsAskedForAnAmountOfAPortion() async throws {
        let fake = FakeServer()
        fake.on("GET", "/api/v1/foods/r/cooking", 200,
                #"{"recipe":"r","share":0.5,"lines":[],"state":"food","portions":[],"cookings":[]}"#)
        #expect(try await client(fake).cookingPlan("r", amount: 2, portion: "bowl").share == 0.5)
        #expect(fake.requests.last?.url?.query()?.contains("amount=2.0&portion=bowl") == true)
    }
}
