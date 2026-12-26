import NomdProtocol

/// What cooking a recipe takes, as the user corrects it before confirming: an amount for every lot of an ingredient, the
/// plan's to begin with, and other foods at home picked for what is missing.
public struct CookingDraft: Equatable, Sendable {
    /// So much of a lot, or of a stored recipe, in the ingredient's unit (a lot of an unknown size: in the lot's).
    public struct Row: Identifiable, Equatable, Sendable {
        public let id: String
        /// The ingredient: the index of the plan's line.
        public let line: Int
        /// nil: a stored recipe.
        public let lot: StockItem?
        public let storage: String?
        /// What one of the lot's unit is in the ingredient's; nil when it is not known.
        public let one: Double?
        /// All there is, nil when that is not known.
        public let most: Double?
        /// The user picked this food for the ingredient.
        public let picked: Bool
        public var value: Double?

        /// What is taken: at most what there is.
        public var taken: Double { max(0, min(value ?? 0, most ?? .infinity)) }

        /// All there is of it is taken (the fields show a rounded number).
        public var all: Bool { most.map { taken > 0 && taken >= $0 - 0.05 } ?? false }

        /// The same in the lot's unit.
        public var amount: Double { all ? lot?.left ?? taken : taken / (one ?? 1) }
    }

    /// Another food at home for an ingredient.
    public struct Pick: Equatable, Sendable {
        public let food: String
        public let lot: StockItem
        public var remember: Bool

        public init(food: String, lot: StockItem, remember: Bool = false) {
            self.food = food
            self.lot = lot
            self.remember = remember
        }
    }

    /// What a line comes to with its amounts.
    public enum Note: Sendable {
        case staple, nothing, last
    }

    public private(set) var plan: CookingPlan
    public var rows: [Row] = []
    public private(set) var picks: [Pick] = []

    public init(plan: CookingPlan) {
        self.plan = plan
        fill()
    }

    /// A plan of another amount, or read again: the amounts are its own, the foods picked stay.
    public mutating func update(_ plan: CookingPlan) {
        self.plan = plan
        fill()
    }

    /// Takes the lot for what the line lacks.
    public mutating func pick(_ lot: StockItem, for line: Int) {
        let food = plan.lines[line].food
        guard !rows.contains(where: { $0.line == line && $0.lot?.id == lot.id }) else { return }
        picks.append(Pick(food: food, lot: lot))
        add(lot, to: line, lacking: lacking(line), picked: true)
    }

    public func rows(of line: Int) -> [Row] { rows.filter { $0.line == line } }

    /// Whether the lot picked for the line's food is to be remembered as standing for it.
    public func remembers(_ row: Row) -> Bool {
        picks.first { $0.food == plan.lines[row.line].food && $0.lot.id == row.lot?.id }?.remember ?? false
    }

    public mutating func remember(_ row: Row, _ remember: Bool) {
        guard let index = picks.firstIndex(where: { $0.food == plan.lines[row.line].food && $0.lot.id == row.lot?.id }) else { return }
        picks[index].remember = remember
    }

    public func note(_ line: Int) -> Note? {
        let mine = rows(of: line)
        if plan.lines[line].staple && mine.isEmpty { return .staple }
        if mine.allSatisfy({ $0.taken == 0 }) { return .nothing }
        return !plan.lines[line].staple && mine.allSatisfy { $0.lot != nil && $0.all } ? .last : nil
    }

    /// What is sent once the user confirms it.
    public func input(key: String, amount: Double, portion: String?, store: Bool) -> CookingInput {
        var takes: [String: Double] = [:]
        var order: [String] = []
        var leftovers: [CookingLeftoverInput] = []
        for row in rows where row.taken > 0 {
            if let lot = row.lot {
                if takes[lot.id] == nil { order.append(lot.id) }
                takes[lot.id, default: 0] += row.amount
            } else if let storage = row.storage {
                leftovers.append(CookingLeftoverInput(storage: storage, grams: row.taken))
            }
        }
        let standIns = picks.compactMap { pick in
            pick.remember ? pick.lot.food.map { StandInInput(food: pick.food, atHome: $0.id) } : nil
        }
        return CookingInput(key: key, amount: amount, portion: portion,
                            takes: order.map { CookingTakeInput(item: $0, amount: takes[$0] ?? 0) },
                            leftovers: leftovers, standIns: standIns, store: store)
    }

    private func lacking(_ line: Int) -> Double {
        max(0, (plan.lines[line].lacking ?? 0) - rows(of: line).filter(\.picked).reduce(0) { $0 + ($1.one == nil ? 0 : $1.taken) })
    }

    private mutating func fill() {
        rows = []
        for (index, line) in plan.lines.enumerated() {
            if let leftover = line.leftover {
                rows.append(Row(id: "\(index)/\(leftover.storage)", line: index, lot: nil, storage: leftover.storage, one: 1,
                                most: line.available, picked: false, value: Self.rounded(leftover.grams)))
            }
            for lot in line.lots + line.spoiled where lot.unit != .staple {
                let take = line.takes.first { $0.item == lot.id }
                add(lot, to: index, value: take.map { $0.measure ?? $0.amount })
            }
            for pick in picks where pick.food == line.food && !rows.contains(where: { $0.line == index && $0.lot?.id == pick.lot.id }) {
                add(pick.lot, to: index, lacking: lacking(index), picked: true)
            }
        }
    }

    private mutating func add(_ lot: StockItem, to line: Int, lacking: Double, picked: Bool) {
        add(lot, to: line, value: Self.one(lot).map { min(lacking, lot.left * $0) }, picked: picked)
    }

    private mutating func add(_ lot: StockItem, to line: Int, value: Double?, picked: Bool = false) {
        let one = Self.one(lot)
        rows.append(Row(id: "\(line)/\(lot.id)", line: line, lot: lot, storage: nil, one: one, most: lot.left * (one ?? 1),
                        picked: picked, value: Self.rounded(value)))
    }

    private static func one(_ lot: StockItem) -> Double? {
        lot.unit == .grams ? 1 : lot.measure.flatMap { lot.left > 0 ? $0 / lot.left : nil } ?? lot.size
    }

    private static func rounded(_ value: Double?) -> Double? {
        value.flatMap { $0 > 0 ? ($0 * 10).rounded() / 10 : nil }
    }
}
