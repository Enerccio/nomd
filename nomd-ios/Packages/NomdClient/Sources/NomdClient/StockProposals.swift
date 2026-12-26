import NomdProtocol

public extension StockProposal {
    /// Whether it corrects the other one: the same is done with the same lot, or the same food is added.
    func replaces(_ other: StockProposal) -> Bool {
        guard kind == other.kind else { return false }
        if let item { return item == other.item }
        if let food { return food.id == other.food?.id }
        return other.food == nil && name != nil && name?.lowercased() == other.name?.lowercased()
    }

    /// What is sent back once the user confirms it.
    var input: StockProposalInput {
        StockProposalInput(kind: kind, item: item, food: food?.id, name: name, unit: unit, amount: amount, size: size, place: place,
                           until: until, dateKind: dateKind, reason: reason, frozen: frozen, store: store)
    }
}

public extension [StockProposal] {
    /// The changes that wait with those of a new answer: one the model proposes again takes the place of the earlier one.
    func adding(_ more: [StockProposal]) -> [StockProposal] {
        filter { earlier in !more.contains { $0.replaces(earlier) } } + more
    }
}
