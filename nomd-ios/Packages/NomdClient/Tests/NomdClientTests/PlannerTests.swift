import Foundation
import Testing
import NomdProtocol
@testable import NomdClient

/// The conversations with the cooking planner.
@Suite struct PlannerTests {
    private let path = "/api/v1/assistant/planner"

    private func client(_ fake: FakeServer) -> NomdClient {
        NomdClient(server: URL(string: "http://nomd.test:8080/")!, store: MemoryCredentialStore(Credentials(token: "k")), transport: fake)
    }

    private func chat(working: Bool = false, dish: String = "") -> String {
        #"{"id":"c1","title":"Goulash","working":\#(working),"unanswered":\#(working),"messages":[{"role":"user","text":"Goulash","photos":0,"at":"2026-07-02T10:00:00Z"}],"questions":[],"dishes":[\#(dish)]}"#
    }

    private func dish(_ state: String) -> String {
        #"{"number":1,"state":"\#(state)","name":"Goulash","origin":"web","source":"https://example.org/goulash","asItIs":false,"portions":4,"items":[],"standIns":[],"unknown":[]}"#
    }

    @Test func answersToSeveralQuestionsGoTogether() {
        let page = PlannerChoice(text: "Beef goulash", url: "https://example.org/goulash")
        let four = PlannerChoice(text: "4")
        let questions = [PlannerQuestion(question: "Which recipe?", choices: [page], several: false),
                         PlannerQuestion(question: "For how many?", choices: [PlannerChoice(text: "2"), four], several: false)]
        #expect(questions.answers([[], []]) == "")
        #expect(questions.answers([[page], [four]]) == "Which recipe? Beef goulash (https://example.org/goulash)\n\nFor how many? 4")
        #expect(questions.answers([[], [four]]) == "For how many? 4")
        #expect(Array(questions.dropFirst()).answers([[four]]) == "4")
    }

    @Test func aConversationIsBegunReadAndItsDishConfirmed() async throws {
        let fake = FakeServer()
        fake.on("POST", path, 200, chat(working: true))
        fake.on("GET", path + "/c1", 200, chat(dish: dish("proposed")))
        fake.on("PUT", path + "/c1/dishes/1", 200, chat(dish: dish("proposed")))
        fake.on("POST", path + "/c1/dishes/1/confirm", 200, chat(dish: dish("confirmed")))
        let client = client(fake)
        let begun = try await client.beginPlanner("c1", "Goulash")
        #expect(try JSONDecoder().decode(PlannerMessage.self, from: #require(fake.requests.last?.httpBody)).id == "c1")
        #expect(begun.working && begun.isOpen && begun.hasSaid("Goulash "))
        #expect(!begun.hasSaid("Soup"))
        #expect(try await client.plannerChat("c1").isOpen)
        _ = try await client.changeDish("c1", 1, PlannerDishChange(portions: 6))
        #expect(try await !client.confirmDish("c1", 1, PlannerConfirm(plan: true, shopping: false)).isOpen)
        #expect(try JSONDecoder().decode(PlannerConfirm.self, from: #require(fake.requests.last?.httpBody)).shopping == false)
    }
}
