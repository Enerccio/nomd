import NomdClient
import NomdProtocol
import SwiftUI

extension ShoppingItem: @retroactive Identifiable {}
extension PlannedRecipe: @retroactive Identifiable {}

extension StockText {
    /// A row of the shopping list as a line of text: "Rice, 2 × 500 g (for Chicken and rice)".
    static func row(_ row: ShoppingItem) -> String {
        [row.name, row.amountText].compactMap { $0 }.joined(separator: ", ") + (row.plans.isEmpty ? "" : row.why.map { " (\($0))" } ?? "")
    }

    /// "Sat 3 Jan 2027".
    static func weekday(_ day: String) -> String {
        Days.picker(day).formatted(Date.FormatStyle().weekday(.abbreviated).day().month(.abbreviated).year())
    }
}

private extension AppModel {
    /// A change of the list on the server; its answer is the list, shown at once.
    func list(_ change: () async throws -> ShoppingList) async -> Bool {
        await attempt {
            let changed = try await change()
            await basket?.listed(changed)
        }
    }

    /// Ticks a row, or takes its tick back: kept on the phone and sent when the server can be reached.
    func tick(_ row: ShoppingItem, _ ticked: Bool) {
        guard let basket else { return }
        Task {
            if ticked { await basket.tick(row) } else { await basket.untick(row) }
            sendBasket()
        }
    }
}

// MARK: the list

/// The shopping list: what is to be bought and what is in the basket, what ran out as offers, and the recipes planned to cook,
/// whose missing food is on it. Ticks are kept on the phone and sent later; the rest needs the server.
struct ShoppingListView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var adding = false
    @State private var picking = false
    @State private var talking = false
    @State private var finishing = false
    @State private var editing: ShoppingItem?
    @State private var planning: FoodSummary?

    private var status: BasketStatus { model.basketStatus }

    var body: some View {
        NomdNavigation {
            List {
                if let list = status.list {
                    if status.waiting > 0 {
                        Label(status.offline ? "No connection: \(status.waiting) kept on this phone, sent later." : "Sending \(status.waiting)…",
                              systemImage: status.offline ? "wifi.slash" : "arrow.up.circle")
                            .font(.footnote).foregroundStyle(.secondary)
                    }
                    Section {
                        if list.items.isEmpty {
                            Text("Nothing to buy. Add a food or words, or plan a recipe to cook: what is missing for it comes here.").foregroundStyle(.secondary)
                        }
                        ForEach(status.toBuy) { row in ShoppingRow(row: row, edit: { editing = row }) }
                        Button { adding = true } label: { Label("Add", systemImage: "plus") }
                    } header: { Text("To buy") }
                    if !status.ticked.isEmpty {
                        Section("In the basket") {
                            ForEach(status.ticked) { ShoppingRow(row: $0) }
                            Button { finishing = true } label: { Label("Shopping done", systemImage: "basket") }
                                .confirmationDialog("The \(status.count) in the basket then wait to be put away.", isPresented: $finishing, titleVisibility: .visible) {
                                    Button("Shopping done") { Task { await model.basket?.done(); model.sendBasket() } }
                                }
                        }
                    }
                    if !list.offers.isEmpty {
                        Section("Ran out or runs low") { ForEach(list.offers, id: \.self) { offer($0) } }
                    }
                    Section("To cook") {
                        ForEach(list.plans) { PlanRow(plan: $0, named: true) { await model.basket?.refresh() } }
                        Button { picking = true } label: { Label("Plan to cook", systemImage: "calendar.badge.plus") }
                        Button { talking = true } label: { Label("Cooking planner", systemImage: "sparkles") }
                    }
                }
            }
            .overlay {
                if status.list == nil {
                    if status.offline || model.offline { Text("No connection to the server").foregroundStyle(.secondary) } else { ProgressView() }
                }
            }
            .navigationTitle("Shopping list")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                ToolbarItem(placement: .primaryAction) {
                    ShareLink(item: status.toBuy.map { "- " + StockText.row($0) }.joined(separator: "\n")).disabled(status.toBuy.isEmpty)
                }
            }
            .refreshable { await model.basket?.refresh() }
            .task(id: model.inventoryVersion) { await model.basket?.refresh() }
            .sheet(isPresented: $adding) { ShoppingItemView(row: nil) }
            .sheet(item: $editing) { ShoppingItemView(row: $0) }
            .sheet(isPresented: $talking, onDismiss: { Task { await model.basket?.refresh() } }) { PlannerView() }
            .sheet(isPresented: $picking) { RecipePicker { planning = $0 } }
            .sheet(item: $planning) { recipe in
                PlanView(recipe: recipe.id, name: recipe.name, amount: 1, portion: nil) { await model.basket?.refresh() }
            }
        }
    }

    private func offer(_ offer: ShoppingOffer) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(offer.name)
                if offer.low { Text("Running low").font(.caption).foregroundStyle(.secondary) }
            }
            Spacer()
            AsyncButton {
                _ = await model.list {
                    try await model.api.addToList(ShoppingItemInput(food: offer.food?.id, name: offer.food == nil ? offer.name : nil, ranOut: true))
                }
            } label: { Text("Add") }
                .buttonStyle(.bordered)
        }
    }
}

/// A row of the list with its tick; `another` says which thing in the basket it is, where there is one.
struct ShoppingRow: View {
    @Environment(AppModel.self) private var model
    let row: ShoppingItem
    var edit: (() -> Void)?
    var another: (() -> Void)?

    var body: some View {
        HStack {
            Button { model.tick(row, !row.ticked) } label: {
                HStack {
                    Image(systemName: row.ticked ? "checkmark.circle.fill" : "circle").font(.title3)
                        .foregroundStyle(row.ticked ? Color.accentColor : Color.secondary)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(verbatim: [row.name, row.amountText].compactMap { $0 }.joined(separator: ", ")).foregroundStyle(Color.primary)
                        if !about.isEmpty { Text(verbatim: about).font(.caption).foregroundStyle(.secondary) }
                    }
                    Spacer(minLength: 0)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(row.ticked ? .isSelected : [])
            Menu {
                if let another { Button(action: another) { Label("It is this one in the basket", systemImage: "basket") } }
                if let edit { Button(action: edit) { Label("Change", systemImage: "pencil") } }
                Button(role: .destructive) { remove() } label: { Label("Remove", systemImage: "trash") }
            } label: {
                Image(systemName: "ellipsis").frame(width: 32, height: 32).contentShape(Rectangle())
            }
            .accessibilityLabel("More")
        }
        .swipeActions { Button("Remove", role: .destructive) { remove() } }
    }

    private var about: String {
        [row.notFood ? String(localized: "Not food") : nil, row.why, row.bought.flatMap { $0.hasPrefix(row.name) ? nil : $0 }]
            .compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · ")
    }

    private func remove() {
        Task { _ = await model.list { try await model.api.removeFromList(row.id) } }
    }
}

/// Which thing in the basket a row is: another brand of it, remembered for the next time when it is wished.
struct WhichInBasketView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let row: ShoppingItem
    let lines: [BasketLine]
    @State private var remember = true

    var body: some View {
        NomdNavigation {
            List {
                Section("It is this one in the basket") {
                    ForEach(lines) { line in
                        Button { pick(line) } label: {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(verbatim: line.name ?? line.barcode ?? "").foregroundStyle(Color.primary)
                                if let brand = line.food?.brand { Text(verbatim: brand).font(.caption).foregroundStyle(.secondary) }
                            }
                        }
                    }
                }
                if row.food != nil { Toggle("Remember: it stands for \(row.name)", isOn: $remember) }
            }
            .navigationTitle(row.name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
    }

    private func pick(_ line: BasketLine) {
        if let basket = model.basket {
            Task {
                await basket.tick(row, scanned: line, remember: remember && row.food != nil && line.food != nil)
                model.sendBasket()
            }
        }
        dismiss()
    }
}

// MARK: a row

/// Puts a food or words on the list, or changes a row, which is the user's from then on.
struct ShoppingItemView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let row: ShoppingItem?
    /// The same key when it is sent again: it is added once.
    @State private var key = UUID().uuidString
    @State private var food: FoodSummary?
    @State private var name: String
    @State private var amount: Double?
    @State private var unit: StockUnit
    @State private var size: Double?
    @State private var notFood: Bool
    @State private var searching = false

    init(row: ShoppingItem?) {
        self.row = row
        _food = State(initialValue: row?.food)
        _name = State(initialValue: row?.name ?? "")
        _amount = State(initialValue: row?.amount)
        _unit = State(initialValue: row?.unit ?? .package)
        _size = State(initialValue: row?.size)
        _notFood = State(initialValue: row?.notFood ?? false)
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    if food == nil { TextField("Food or words", text: $name) }
                    Button { searching = true } label: {
                        if let food { FoodRow(food: food) } else { Label("Pick the food", systemImage: "magnifyingglass") }
                    }
                }
                Section {
                    NumberField(title: "How many", value: $amount, unit: unit == .grams ? "g" : nil)
                    Picker("Amount", selection: $unit) {
                        Text("Packages").tag(StockUnit.package)
                        Text("Pieces").tag(StockUnit.piece)
                        Text("By weight").tag(StockUnit.grams)
                    }
                    if unit != .grams { NumberField(title: "Size of one", value: $size, unit: food?.baseUnit ?? "g") }
                }
                if food == nil {
                    Section {
                        Toggle("Not food", isOn: $notFood)
                    } footer: {
                        Text("A tick puts nothing into the inventory")
                    }
                }
            }
            .navigationTitle(row.map { Text(verbatim: $0.name) } ?? Text("Shopping list"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton(row == nil ? "Add" : "Save") { await save() }.disabled(food == nil && words.isEmpty)
                }
            }
            .sheet(isPresented: $searching) { FoodSearchView(mode: .choose(title: "Pick the food") { food = $0 }) }
        }
    }

    private var words: String { name.trimmingCharacters(in: .whitespacesAndNewlines) }

    private func save() async {
        let many = amount.flatMap { $0 > 0 ? $0 : nil }
        let unit = many == nil ? nil : self.unit
        let size = many == nil || self.unit == .grams ? nil : self.size
        let saved = await model.list {
            if let row {
                try await model.api.changeOnList(row.id, ShoppingItemChange(
                    food: food?.id == row.food?.id ? nil : food?.id, name: food == nil && words != row.name ? words : nil, unit: unit, amount: many,
                    size: size, noAmount: many == nil ? true : nil, notFood: food == nil ? notFood : nil))
            } else {
                try await model.api.addToList(ShoppingItemInput(
                    food: food?.id, name: food == nil ? words : nil, unit: unit, amount: many, size: size,
                    notFood: food == nil && notFood ? true : nil, key: key))
            }
        }
        if saved { dismiss() }
    }
}

// MARK: recipes planned to cook

/// A recipe planned to cook: how much, for when and what is missing; cooked at one tap, moved or changed, and cancelled.
struct PlanRow: View {
    @Environment(AppModel.self) private var model
    let plan: PlannedRecipe
    /// Whether the recipe is named (not on its own page).
    let named: Bool
    let changed: () async -> Void
    @State private var key = UUID().uuidString
    @State private var changing = false
    @State private var cancelling = false
    @State private var reading = false

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: named ? plan.recipe.name : plan.text)
                Text(verbatim: when).font(.caption).foregroundStyle(.secondary)
                if plan.past {
                    Text("Its day is over: it reserves nothing until you move it").font(.caption).foregroundStyle(.orange)
                } else if !plan.missing.isEmpty {
                    Text("Missing: \(plan.missing.map(\.name).joined(separator: ", "))").font(.caption).foregroundStyle(.secondary).lineLimit(2)
                }
            }
            Spacer()
            AsyncButton("Cooked") { await cooked() }.buttonStyle(.bordered)
            Menu {
                if named { Button { reading = true } label: { Label("Open the recipe", systemImage: "book") } }
                Button { changing = true } label: { Label("Change", systemImage: "pencil") }
                Button(role: .destructive) { cancelling = true } label: { Label("Cancel the plan", systemImage: "calendar.badge.minus") }
            } label: {
                Image(systemName: "ellipsis").frame(width: 32, height: 32).contentShape(Rectangle())
            }
            .accessibilityLabel("More")
        }
        .sheet(isPresented: $changing) {
            PlanView(recipe: plan.recipe.id, name: plan.recipe.name, amount: plan.amount, portion: plan.portion, plan: plan, done: changed)
        }
        .sheet(isPresented: $reading, onDismiss: { Task { await changed() } }) {
            NomdNavigation {
                FoodDetailView(id: plan.recipe.id)
                    .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { reading = false } } }
            }
        }
        .confirmationDialog("Cancel this plan? What it reserved is free again, and what it put on the shopping list goes from it.",
                            isPresented: $cancelling, titleVisibility: .visible) {
            Button("Cancel the plan", role: .destructive) { Task { await cancel() } }
        }
    }

    private var when: String {
        (plan.day.map(StockText.weekday) ?? String(localized: "some day")) + (named ? " · " + plan.text : "")
    }

    private func cooked() async {
        let done = await model.attempt {
            let cooked = try await model.api.cookPlan(plan.id, key: key)
            model.notice = ([String(localized: "Cooked. The inventory is changed.")]
                            + cooked.last.map { String(localized: "\($0): that was the last one.") }).joined(separator: "\n")
        }
        guard done else { return }
        model.inventoryChanged()
        await changed()
    }

    private func cancel() async {
        guard await model.attempt({ try await model.api.cancelPlan(plan.id) }) else { return }
        model.inventoryChanged()
        await changed()
    }
}

/// Plans a recipe to be cooked, or changes such a plan: how much of it, on which day or some day, and whether what is missing
/// is bought.
struct PlanView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let recipe: String
    let name: String
    let plan: PlannedRecipe?
    let done: () async -> Void
    @State private var key = UUID().uuidString
    @State private var portions: [CookingPortion] = []
    @State private var amount: Double?
    @State private var portion: String?
    @State private var someDay: Bool
    @State private var day: Date
    @State private var shopping: Bool

    init(recipe: String, name: String, amount: Double, portion: String?, plan: PlannedRecipe? = nil, done: @escaping () async -> Void) {
        self.recipe = recipe
        self.name = name
        self.plan = plan
        self.done = done
        _amount = State(initialValue: amount)
        _portion = State(initialValue: portion)
        _someDay = State(initialValue: plan.map { $0.day == nil || $0.past } ?? false)
        _day = State(initialValue: plan.flatMap { $0.past ? nil : $0.day }.map(Days.picker) ?? Date())
        _shopping = State(initialValue: plan?.shopping ?? true)
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    ShareFields(amount: $amount, portion: $portion, portions: portions)
                    Toggle("Some day", isOn: $someDay)
                    if !someDay { DatePicker("Day", selection: $day, in: Foundation.Calendar.current.startOfDay(for: Date())..., displayedComponents: .date) }
                    Toggle("What is missing goes on the shopping list", isOn: $shopping)
                } header: {
                    Text("Plan to cook")
                } footer: {
                    Text("A recipe planned to cook counts nothing in the diary: what you will eat of it is planned or logged there. It reserves the food at home it needs, which you can still use for anything.")
                }
            }
            .navigationTitle(name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { AsyncButton("Save") { await save() }.disabled(!((amount ?? 0) > 0)) }
            }
            .task {
                guard portions.isEmpty, let read = try? await model.api.cookingPlan(recipe, amount: 1, portion: nil) else { return }
                portions = read.portions
                // a portion the recipe has no more is that much of the whole
                if let plan, let of = plan.portion, !portions.contains(where: { $0.key == of }) {
                    portion = nil
                    amount = plan.share
                }
            }
        }
    }

    private func save() async {
        let on = someDay ? nil : Days.local(day)
        let saved = await model.attempt {
            if let plan {
                _ = try await model.api.changePlan(plan.id, PlannedRecipeChange(amount: amount, portion: portion, day: on, someDay: someDay ? true : nil, shopping: shopping))
            } else {
                _ = try await model.api.plan(PlannedRecipeInput(recipe: recipe, amount: amount, portion: portion, day: on, shopping: shopping, key: key))
            }
        }
        guard saved else { return }
        if plan == nil { model.notice = String(localized: "Planned to cook.") }
        model.inventoryChanged()
        dismiss()
        await done()
    }
}

/// Picks one of the user's own recipes, to plan it.
private struct RecipePicker: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let picked: (FoodSummary) -> Void
    @State private var recipes: [FoodSummary]?
    @State private var query = ""

    var body: some View {
        NomdNavigation {
            List {
                ForEach((recipes ?? []).filter { query.isEmpty || $0.name.localizedStandardContains(query) }, id: \.id) { recipe in
                    Button {
                        dismiss()
                        // the next sheet opens once this one is gone
                        Task {
                            try? await Task.sleep(for: .milliseconds(500))
                            picked(recipe)
                        }
                    } label: { Text(verbatim: recipe.name).foregroundStyle(Color.primary) }
                }
            }
            .overlay { if recipes == nil { ProgressView() } }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search")
            .navigationTitle("Plan to cook")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
            .task {
                do { recipes = try await model.api.ownFoods(kind: .recipe) } catch {
                    model.report(error)
                    dismiss()
                }
            }
        }
    }
}
