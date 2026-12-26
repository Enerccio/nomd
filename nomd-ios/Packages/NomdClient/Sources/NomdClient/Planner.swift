import Foundation
import NomdProtocol

extension PlannerChoice {
    /// What a tapped answer says to the planner: a recipe's page with its address.
    public var said: String { url.map { "\(text) (\($0))" } ?? text }
}

extension [PlannerQuestion] {
    /// The answers picked to each of the questions as one message; empty while nothing is picked.
    public func answers(_ picked: [Set<PlannerChoice>]) -> String {
        enumerated().compactMap { index, question in
            let chosen = index < picked.count ? picked[index] : []
            let answer = question.choices.filter(chosen.contains).map(\.said).joined(separator: ", ")
            return answer.isEmpty ? nil : count == 1 ? answer : question.question + " " + answer
        }
        .joined(separator: "\n\n")
    }
}

extension PlannerChat {
    /// Whether the conversation waits for the user: an answer being made, a question, a dish to confirm.
    public var isOpen: Bool { working || unanswered || !questions.isEmpty || dishes.contains { $0.state == .proposed } }

    /// Whether this is the last thing the user said here: sending it again after a lost answer would say it twice.
    public func hasSaid(_ text: String) -> Bool {
        let last = messages.last { $0.role == "user" }?.text.trimmingCharacters(in: .whitespacesAndNewlines)
        return last?.hasSuffix(text.trimmingCharacters(in: .whitespacesAndNewlines)) == true
    }
}
