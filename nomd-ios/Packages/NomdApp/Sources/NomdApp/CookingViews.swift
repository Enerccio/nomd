import NomdClient
import NomdProtocol
import SwiftUI

// MARK: texts

extension StockText {
    /// "200 g", "3 capsules": an amount in the unit of a recipe's ingredient.
    static func measure(_ value: Double, unit: String) -> String { Format.number(value) + " " + unit }

    /// How much of a recipe: "the whole recipe", "0.5 × the whole recipe", "3 × 1 bowl".
    static func share(_ amount: Double?, portion: String?) -> String {
        let of = portion ?? String(localized: "the whole recipe")
        guard let amount, amount != 1 else { return of }
        return Format.number(amount) + " × " + of
    }
}

private extension Cooking {
    /// "Cooked on 3 Jan 2027: the whole recipe. Takes: Rice 200 g".
    var line: String {
        // the lots of one food together
        var names: [String] = []
        for one in taken where !names.contains(one.name) { names.append(one.name) }
        let took = names.map { name in
            let lots = taken.filter { $0.name == name }
            let grams = lots.compactMap(\.grams)
            let amount = grams.count == lots.count ? Format.grams(grams.reduce(0, +)) : lots.map { StockText.count($0.amount, $0.unit) }.joined(separator: " + ")
            return name + " " + amount
        }
            + leftovers.map { $0.name + " " + Format.grams($0.grams) }
        return String(localized: "Cooked on \(StockText.day(day)): \(StockText.share(amount, portion: portion))") + ". "
            + (took.isEmpty ? String(localized: "Takes nothing from the inventory")
               : String(localized: "Takes: \(took.joined(separator: ", "))"))
    }
}

/// An ingredient with how much of it is at home.
private struct IngredientLine: View {
    let line: CookingLine

    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(verbatim: ([line.name] + (line.needed.map { [StockText.measure($0, unit: line.unit)] } ?? [])).joined(separator: " "))
            Spacer()
            have.font(.caption).multilineTextAlignment(.trailing)
        }
        // under the whole row: the label at its end would begin the line there
        .alignmentGuide(.listRowSeparatorLeading) { $0[.leading] }
    }

    @ViewBuilder private var have: some View {
        switch line.have {
        case .have: Text("At home").foregroundStyle(.secondary)
        case .partly:
            if let available = line.available, let needed = line.needed {
                Text("\(StockText.measure(available, unit: line.unit)) of \(StockText.measure(needed, unit: line.unit)) at home")
                    .foregroundStyle(.orange)
            } else {
                Text("Not enough").foregroundStyle(.orange)
            }
        default: Text("Missing").foregroundStyle(.red)
        }
    }
}

/// How much of a recipe: a number of the whole of it, or of one of its portions; half, one and two at a tap.
struct ShareFields: View {
    @Binding var amount: Double?
    @Binding var portion: String?
    let portions: [CookingPortion]

    var body: some View {
        NumberField(title: "How much", value: $amount)
        Picker("Portion", selection: $portion) {
            Text("the whole recipe").tag(String?.none)
            ForEach(portions, id: \.key) { Text($0.name).tag(Optional($0.key)) }
        }
        HStack {
            ForEach([0.5, 1, 2], id: \.self) { value in
                Button(value == 0.5 ? "½" : Format.number(value)) {
                    amount = value
                    portion = nil
                }
                .buttonStyle(.bordered)
                .accessibilityLabel(Text(verbatim: StockText.share(value, portion: nil)))
            }
        }
        // the separator under the whole row, not from the first button's text on
        .alignmentGuide(.listRowSeparatorLeading) { _ in 0 }
    }
}

/// What asks for the plan again.
private struct ShareKey: Hashable {
    let recipe: String
    let amount: Double?
    let portion: String?
    let version: Int
}

// MARK: a recipe's page

/// What of the user's recipe is at home, for so much of it: what is missing, which food at home an ingredient is, cooking
/// it, and taking a cooking back. Not shown to a user who keeps no inventory.
struct RecipeAtHomeSection: View {
    @Environment(AppModel.self) private var model
    let recipe: Food
    /// After a cooking or its undo: what is stored changed.
    let changed: () async -> Void
    @State private var plan: CookingPlan?
    @State private var amount: Double? = 1
    @State private var portion: String?
    @State private var cooking = false
    @State private var planning = false
    @State private var asked: CookingLine?
    @State private var undoing: Cooking?

    var body: some View {
        Section {
            if let plan, plan.state != .unused {
                ShareFields(amount: $amount, portion: $portion, portions: plan.portions)
                ForEach(Array(plan.lines.enumerated()), id: \.offset) { _, line in row(line) }
                Button { cooking = true } label: { Label("Cooked", systemImage: "checkmark.circle") }
                    .disabled(!((amount ?? 0) > 0))
                Button { planning = true } label: { Label("Plan to cook", systemImage: "calendar.badge.plus") }
                    .disabled(!((amount ?? 0) > 0))
                ForEach(plan.plans ?? []) { PlanRow(plan: $0, named: false, changed: changed) }
                ForEach(plan.cookings, id: \.id) { cooking in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(cooking.line).font(.caption).foregroundStyle(.secondary)
                        Button("Undo") { undoing = cooking }.font(.callout).buttonStyle(.borderless).padding(.top, 4)
                    }
                }
            }
        } header: {
            if let plan, plan.state != .unused { Text("At home") }
        } footer: {
            // on one view: a modifier of a section is applied to each of its rows
            Color.clear.frame(height: 1)
                .task(id: ShareKey(recipe: recipe.id, amount: amount, portion: portion, version: model.inventoryVersion)) { await load() }
                .sheet(isPresented: $cooking) {
                    CookedView(recipe: recipe.id, name: recipe.name, amount: amount ?? 1, portion: portion) { await changed() }
                }
                .sheet(isPresented: $planning) {
                    PlanView(recipe: recipe.id, name: recipe.name, amount: amount ?? 1, portion: portion) {}
                }
                .sheet(item: $asked) { line in
                    AtHomePicker(name: line.name) { lot in await itIs(line, lot) }
                }
                .confirmationDialog("Take this cooking back? What it took is in the inventory again, and what it stored is not.",
                                    isPresented: Binding(get: { undoing != nil }, set: { if !$0 { undoing = nil } }),
                                    titleVisibility: .visible, presenting: undoing) { cooking in
                    Button("Undo", role: .destructive) { Task { await undo(cooking) } }
                }
        }
    }

    @ViewBuilder private func row(_ line: CookingLine) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            IngredientLine(line: line)
            if let stand = standsFor(line) { Text("\(stand) stands for \(line.name)").font(.caption).foregroundStyle(.secondary) }
            if !line.spoiled.isEmpty {
                Text("Past its use by, not taken: \(line.spoiled.map(StockText.amount).joined(separator: ", "))")
                    .font(.caption).foregroundStyle(.secondary)
            }
            ForEach(line.maybe) { lot in
                AsyncButton { await itIs(line, lot) } label: { Text("Is it your “\(StockText.name(lot))”?") }
                    .font(.callout).buttonStyle(.bordered)
            }
            if line.have != .have, line.leftover == nil {
                Button("It is at home") { asked = line }.font(.callout).buttonStyle(.borderless)
            }
        }
    }

    private func standsFor(_ line: CookingLine) -> String? {
        let lots = Set(line.takes.filter(\.standIn).map(\.item))
        return line.lots.first { lots.contains($0.id) }.map(StockText.name)
    }

    private func load() async {
        guard let amount, amount > 0 else { return }
        do {
            let new = try await model.api.cookingPlan(recipe.id, amount: amount, portion: portion)
            if !Task.isCancelled { plan = new }
        } catch {
            // a device without a connection shows the recipe without it
            if !Task.isCancelled, plan != nil { model.report(error) }
        }
    }

    /// The lot is the ingredient: what was only a name becomes the food, another food stands for it from now on.
    private func itIs(_ line: CookingLine, _ lot: StockItem) async {
        if await model.identify(lot, as: line.food) { model.notice = String(localized: "Remembered.") }
    }

    private func undo(_ cooking: Cooking) async {
        if await model.attempt({ try await model.api.undoCooking(cooking.id) }) {
            model.notice = String(localized: "The cooking is taken back.")
            model.inventoryChanged()
            await changed()
        }
    }
}

extension CookingLine: @retroactive Identifiable {
    public var id: String { food }
}

extension AppModel {
    /// The lot at home is the food a recipe names: a lot that is only a name becomes it, another food stands for it.
    func identify(_ lot: StockItem, as food: String) async -> Bool {
        await attempt {
            if let atHome = lot.food {
                _ = try await api.standFor(food, atHome: atHome.id)
            } else {
                _ = try await api.changeStock(lot.id, StockChange(food: food))
            }
            inventoryChanged()
        }
    }
}

// MARK: which food at home

/// Picks what is at home for a food a recipe names: any lot, also one that is only a name, or past its day.
struct AtHomePicker: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let name: String
    let picked: (StockItem) async -> Void
    @State private var items: [StockItem]?
    @State private var places: [StockPlace] = []
    @State private var query = ""

    var body: some View {
        NomdNavigation {
            List {
                if let items {
                    Section {
                        if items.isEmpty { Text("Your inventory is empty, so there is nothing to suggest from.") }
                        ForEach(shown(items)) { item in
                            AsyncButton {
                                await picked(item)
                                dismiss()
                            } label: {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(StockText.name(item)).foregroundStyle(Color.primary)
                                    Text(verbatim: about(item)).font(.caption).foregroundStyle(item.spoiled == true ? Color.red : Color.secondary)
                                }
                            }
                        }
                    } header: {
                        Text("Which food at home is it: \(name)?").textCase(nil)
                    }
                }
            }
            .overlay { if items == nil { ProgressView() } }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search")
            .navigationTitle("At home")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
            .task {
                do {
                    let inventory = try await model.api.inventory()
                    places = inventory.places
                    items = inventory.items
                } catch {
                    model.report(error)
                    dismiss()
                }
            }
        }
    }

    private func shown(_ items: [StockItem]) -> [StockItem] {
        query.isEmpty ? items : items.filter { StockText.name($0).localizedStandardContains(query) }
    }

    private func about(_ item: StockItem) -> String {
        [StockText.amount(item), StockText.place(places.first { $0.id == item.place }), StockText.until(item),
         item.food == nil ? String(localized: "only a name: it becomes this food") : nil].compactMap { $0 }.joined(separator: " · ")
    }
}

// MARK: cooked

/// A recipe was cooked: how much of it, and what that takes off the inventory, ingredient by ingredient and lot by lot, each
/// amount to be changed, with another food at home for what is missing. Nothing is taken until it is confirmed.
struct CookedView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let recipe: String
    let name: String
    let done: () async -> Void
    /// The same key when it is sent again: it is cooked once.
    @State private var key = UUID().uuidString
    @State private var amount: Double?
    @State private var portion: String?
    @State private var draft: CookingDraft?
    @State private var store: Bool?
    @State private var asked: CookingLine?

    init(recipe: String, name: String, amount: Double, portion: String?, done: @escaping () async -> Void) {
        self.recipe = recipe
        self.name = name
        self.done = done
        _amount = State(initialValue: amount)
        _portion = State(initialValue: portion)
    }

    var body: some View {
        NomdNavigation {
            Form {
                if let draft {
                    Section {
                        ShareFields(amount: $amount, portion: $portion, portions: draft.plan.portions)
                    } footer: {
                        Text("What cooking it takes off the inventory. Change what is not so; what is missing never stands in the way.")
                    }
                    if draft.plan.lines.isEmpty { Text("Takes nothing from the inventory") }
                    ForEach(Array(draft.plan.lines.enumerated()), id: \.offset) { index, line in
                        Section { lines(index, line, draft) }
                    }
                    Section {
                        Toggle("Store what is cooked", isOn: Binding(get: { store ?? false }, set: { store = $0 }))
                    } footer: {
                        Text(verbatim: storing(draft.plan))
                    }
                }
            }
            .overlay { if draft == nil { ProgressView() } }
            .navigationTitle(name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Cooked") { await cook() }.disabled(draft == nil || !((amount ?? 0) > 0))
                }
            }
            .task(id: ShareKey(recipe: recipe, amount: amount, portion: portion, version: model.inventoryVersion)) { await load() }
            .sheet(item: $asked) { line in AtHomePicker(name: line.name) { lot in await pick(lot, for: line) } }
        }
    }

    @ViewBuilder private func lines(_ index: Int, _ line: CookingLine, _ draft: CookingDraft) -> some View {
        IngredientLine(line: line)
        ForEach(draft.rows(of: index)) { row in
            VStack(alignment: .leading, spacing: 4) {
                NumberField(title: row.lot.map(StockText.name) ?? String(localized: "Leftover"), value: value(of: row),
                            unit: row.one == nil ? row.lot.map { StockText.unit($0.unit) } : line.unit)
                HStack {
                    Text(verbatim: about(row)).foregroundStyle(row.lot?.spoiled == true ? Color.red : Color.secondary)
                    Spacer()
                    if let lot = row.lot, row.one != nil, row.taken > 0, lot.unit != .grams {
                        Text(verbatim: "−" + StockText.count(row.amount, lot.unit)).foregroundStyle(.secondary).monospacedDigit()
                    }
                }
                .font(.caption)
                if row.picked, let lot = row.lot {
                    Toggle(isOn: Binding(get: { draft.remembers(row) }, set: { self.draft?.remember(row, $0) })) {
                        Text("Remember: \(StockText.name(lot)) stands for \(line.name)").font(.callout)
                    }
                    .padding(.top, 6)
                }
            }
        }
        if let note = draft.note(index) {
            Group {
                switch note {
                case .staple: Text("always at home, nothing is taken")
                case .nothing: Text("nothing is taken")
                case .last: Text("the last there is")
                }
            }
            .font(.caption).foregroundStyle(.secondary)
        }
        ForEach(line.maybe) { lot in
            AsyncButton { _ = await model.identify(lot, as: line.food) } label: { Text("Is it your “\(StockText.name(lot))”?") }
        }
        if line.leftover == nil {
            Button("Something else at home") { asked = line }.font(.callout)
        }
    }

    private func value(of row: CookingDraft.Row) -> Binding<Double?> {
        Binding(get: { draft?.rows.first { $0.id == row.id }?.value }, set: { new in
            guard let index = draft?.rows.firstIndex(where: { $0.id == row.id }) else { return }
            draft?.rows[index].value = new
        })
    }

    private func about(_ row: CookingDraft.Row) -> String {
        guard let lot = row.lot else { return row.most.map { Format.grams($0) } ?? "" }
        return [StockText.amount(lot), lot.openedOn == nil ? nil : String(localized: "Opened"), StockText.until(lot)]
            .compactMap { $0 }.joined(separator: " · ")
    }

    private func storing(_ plan: CookingPlan) -> String {
        var parts = plan.weight.map { [Format.grams($0)] } ?? []
        if let storage = plan.storage {
            if storage.expired {
                parts.append(String(localized: "What was stored is past its day and is closed as thrown away."))
            } else if let left = storage.remaining, left > 0 {
                parts.append(String(localized: "added to the \(Format.grams(left)) stored"))
            }
        }
        return parts.joined(separator: " · ")
    }

    private func load() async {
        guard let amount, amount > 0 else { return }
        do {
            let plan = try await model.api.cookingPlan(recipe, amount: amount, portion: portion)
            guard !Task.isCancelled else { return }
            if draft == nil { draft = CookingDraft(plan: plan) } else { draft?.update(plan) }
            // as it was the last time
            if store == nil { store = plan.cookings.first?.stored ?? false }
        } catch {
            guard !Task.isCancelled else { return }
            model.report(error)
            if draft == nil { dismiss() }
        }
    }

    private func pick(_ lot: StockItem, for line: CookingLine) async {
        if lot.food == nil {
            _ = await model.identify(lot, as: line.food)
        } else if let index = draft?.plan.lines.firstIndex(where: { $0.food == line.food }) {
            draft?.pick(lot, for: index)
        }
    }

    private func cook() async {
        guard let draft, let amount else { return }
        await model.attempt {
            let cooked = try await model.api.cooked(recipe, draft.input(key: key, amount: amount, portion: portion, store: store ?? false))
            model.notice = ([String(localized: "Cooked. The inventory is changed.")]
                            + cooked.last.map { String(localized: "\($0): that was the last one.") }).joined(separator: "\n")
            model.inventoryChanged()
            await done()
            dismiss()
        }
    }
}

// MARK: what is remembered

/// The foods at home that stand for a food recipes name, as the user said it; each can be forgotten.
struct StandInsSection: View {
    @Environment(AppModel.self) private var model
    @State private var links: [StandIn] = []

    var body: some View {
        Section {
            if links.isEmpty { Text("Nothing is remembered yet.").foregroundStyle(.secondary).task { await load() } }
            ForEach(links, id: \.id) { link in
                Text("\(link.food.name) stands for \(link.name)")
                    .swipeActions { Button("Forget", role: .destructive) { Task { await forget(link) } } }
            }
        } header: {
            Text("What stands for what")
        } footer: {
            Text("Food at home that recipes use for another food, as you said.")
        }
    }

    private func load() async {
        do { links = try await model.api.standIns() } catch { model.report(error) }
    }

    private func forget(_ link: StandIn) async {
        if await model.attempt({ try await model.api.forgetStandIn(link.id) }) {
            links.removeAll { $0.id == link.id }
            model.inventoryChanged()
        }
    }
}
