import Foundation
import Testing
import NomdProtocol
@testable import NomdClient

@Suite struct SuggestionTests {
    let server = URL(string: "http://nomd.test:8080/")!

    private func client(_ fake: FakeServer) -> NomdClient {
        NomdClient(server: server, store: MemoryCredentialStore(Credentials(token: "k")), transport: fake)
    }

    private func take(_ item: String, _ amount: Double) -> StockProposal {
        StockProposal(kind: .take, item: item, amount: amount, reason: .eaten, frozen: false, text: "Eaten: \(amount)")
    }

    @Test func aChangeProposedAgainTakesThePlaceOfTheEarlierOne() {
        let honey = StockProposal(kind: .add, name: "Honey", amount: 2, frozen: false, text: "Add: Honey")
        var again = honey
        again.name = "honey"
        again.amount = 3
        let waiting = [take("a", 1), honey].adding([take("b", 1), again])
        #expect(waiting.map(\.amount) == [1, 1, 3])
        #expect(waiting.map(\.item) == ["a", "b", nil])
        // two of the same in one answer are two
        #expect([StockProposal]().adding([honey, honey]).count == 2)
    }

    @Test func confirmedChangesAreSentWithTheFoodsId() async throws {
        let fake = FakeServer()
        fake.on("POST", "/api/v1/inventory/proposals", 200, "[]")
        let bread = FoodSummary(id: "f1", name: "Bread", kind: .food, own: true, perUnit: false, portions: [], hasPhoto: false)
        _ = try await client(fake).confirm([StockProposal(kind: .add, food: bread, amount: 1, frozen: false, text: "Add: Bread")])
        let body = try #require(fake.requests.last?.httpBody)
        let sent = try JSONDecoder().decode(StockProposals.self, from: body)
        #expect(sent.proposals.first?.food == "f1")
        #expect(sent.proposals.first?.kind == .add)
    }

    @Test func suggestionsAreRead() async throws {
        let fake = FakeServer()
        fake.on("POST", "/api/v1/assistant/eat", 200, #"{"day":"2026-07-02","state":"unused","ideas":[]}"#)
        fake.on("GET", "/api/v1/inventory/cookable", 200, #"{"state":"food","recipes":[]}"#)
        let answer = try await client(fake).eat(EatRequest(day: "2026-07-02", wish: "warm"))
        #expect(answer.state == .unused)
        #expect(try await client(fake).cookable().state == .food)
    }
}
