import NomdClient
import NomdProtocol
import SwiftUI

/// Finds a food by its words or its barcode: to log it on a day, or to pick it (an ingredient, an item of a stack).
struct FoodSearchView: View {
    enum Mode {
        case log(day: String, group: String?, groups: [MealGroup])
        /// Picks a food with an amount; with `creates`, a new food (by hand or from label photos) can be made and picked.
        case pick(title: LocalizedStringKey, creates: Bool = false, picked: (FoodSummary, Double, String?) -> Void)
        /// Picks the food that replaces the food of `count` diary entries (each keeps its weight): no amount is asked.
        case replace(count: Int, picked: (FoodSummary) -> Void)
        /// Picks a food only, no amount (a recipe's frying oil).
        case choose(title: LocalizedStringKey, picked: (FoodSummary) -> Void)
    }

    enum Creating: String, Identifiable {
        case byHand, fromPhotos
        var id: String { rawValue }
    }

    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let mode: Mode
    @State private var query = ""
    @State private var results: [FoodSummary] = []
    @State private var recent: [FoodSummary] = []
    @State private var searching = false
    /// The search could not reach the server: the foods logged before are searched instead.
    @State private var offline = false
    @State private var scanning = false
    @State private var chosen: FoodSummary?
    @State private var barcode: String?
    @State private var searchActive = false
    @State private var creating: Creating?
    /// The food just made, picked once its sheet is gone.
    @State private var made: FoodSummary?
    /// Logging finds recipes past their use-by day (or thrown away) only when asked to.
    @State private var showExpired = false

    var body: some View {
        NomdNavigation {
            List {
                if offline || model.offline && query.isEmpty {
                    Section {
                        Text("No connection to the server: only the foods logged before can be found.")
                            .foregroundStyle(.secondary)
                    }
                }
                if case .replace(let count, _) = mode {
                    Section {
                        Group {
                            if count == 1 {
                                Text("The entry gets the food you pick instead of its own, keeping its weight, group and time.")
                            } else {
                                Text("\(count) entries get the food you pick instead of theirs, each keeping its weight, group and time.")
                            }
                        }
                        .foregroundStyle(.secondary)
                    }
                }
                if let barcode, results.isEmpty, !searching {
                    Section {
                        Text("No food has the barcode \(barcode). Make it from photos of its label in Foods, or search by its name.")
                            .foregroundStyle(.secondary)
                    }
                }
                Section {
                    ForEach((query.isEmpty && barcode == nil ? recent : results).filter(shown), id: \.id) { food in
                        Button { choose(food) } label: { FoodRow(food: food) }
                            .buttonStyle(.plain)
                    }
                } header: {
                    if query.isEmpty && barcode == nil && !recent.isEmpty { Text("Logged before") }
                }
                if logs {
                    Section {
                        Toggle("Show expired and eaten-up recipes", isOn: $showExpired)
                    }
                }
                if creates {
                    Section {
                        Button { creating = .byHand } label: { Label("New food", systemImage: "carrot") }
                        Button { creating = .fromPhotos } label: { Label("New food from label photos", systemImage: "camera.viewfinder") }
                    } footer: {
                        Text("The new food is saved among your foods and picked here.")
                    }
                }
            }
            .overlay {
                if searching { ProgressView() }
            }
            .searchable(text: $query, isPresented: $searchActive, placement: .navigationBarDrawer(displayMode: .always),
                        prompt: "Search foods")
            .onAppear {
                Task {
                    try? await Task.sleep(for: .milliseconds(450))
                    searchActive = true
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                ToolbarItem(placement: .primaryAction) {
                    Button { scanning = true } label: { Image(systemName: "barcode.viewfinder") }
                        .accessibilityLabel("Scan a barcode")
                }
            }
            .task(id: "\(query)\(showExpired)") {
                guard !query.trimmingCharacters(in: .whitespaces).isEmpty else {
                    results = []
                    return
                }
                barcode = nil
                try? await Task.sleep(for: .milliseconds(350))
                guard !Task.isCancelled else { return }
                searching = true
                defer { searching = false }
                do {
                    results = try await model.api.search(query, hideExpired: logs && !showExpired)
                    offline = false
                } catch {
                    if model.offline {
                        // no connection: the foods logged before with those words
                        offline = true
                        let words = query.lowercased().split(separator: " ")
                        results = recent.filter { food in words.allSatisfy { food.name.lowercased().contains($0) } }
                    } else if !(error is CancellationError) {
                        model.report(error)
                    }
                }
            }
            .task {
                // the user's own foods they logged before (the databases' come by searching)
                recent = ((try? await model.api.ownFoods()) ?? []).filter { $0.lastAmount != nil }
            }
            .sheet(isPresented: $scanning) {
                #if canImport(UIKit)
                CodeScanner(kind: .barcode) { code in
                    Task { await scanned(code) }
                }
                #endif
            }
            .sheet(item: $creating, onDismiss: {
                // the amount of the food just made, as of a food found
                if let made {
                    self.made = nil
                    choose(made)
                }
            }) { creating in
                switch creating {
                case .byHand:
                    FoodEditorView(food: nil, kind: .food, name: query.trimmingCharacters(in: .whitespaces),
                                   barcode: barcode ?? "") { saved in made = saved.summary }
                case .fromPhotos:
                    FoodsFromPhotosView { food in made = food }
                }
            }
            .sheet(item: $chosen) { food in
                switch mode {
                case .log(let day, let group, let groups):
                    AddEntryView(food: food, day: day, group: group ?? "", groups: groups) {
                        chosen = nil
                        dismiss()
                    }
                case .pick(_, _, let picked):
                    PickAmountView(food: food) { amount, portion in
                        picked(food, amount, portion)
                        chosen = nil
                        dismiss()
                    }
                case .replace, .choose:
                    EmptyView()
                }
            }
        }
    }

    private var title: LocalizedStringKey {
        switch mode {
        case .log: "Add food"
        case .pick(let title, _, _): title
        case .replace: "Replace food"
        case .choose(let title, _): title
        }
    }

    /// A food tapped: replacing takes it at once, the others ask for its amount.
    private func choose(_ food: FoodSummary) {
        if case .replace(_, let picked) = mode {
            picked(food)
            dismiss()
        } else if case .choose(_, let picked) = mode {
            picked(food)
            dismiss()
        } else {
            chosen = food
        }
    }

    private var logs: Bool {
        if case .log = mode { return true }
        return false
    }

    /// A stored recipe past its use-by day only when asked for (logging); the server leaves out the eaten-up and thrown-away ones.
    private func shown(_ food: FoodSummary) -> Bool {
        !logs || showExpired || food.storage?.expired != true
    }

    private var creates: Bool {
        if case .pick(_, true, _) = mode { return true }
        return false
    }

    private func scanned(_ code: String) async {
        guard !code.isEmpty else { return }
        query = ""
        barcode = code
        searching = true
        defer { searching = false }
        do {
            results = try await model.api.barcode(code)
            if results.isEmpty, let found = try await model.api.findBarcode(code).food { results = [found] }
            if results.count == 1 { choose(results[0]) }
        } catch {
            model.report(error)
        }
    }
}

struct FoodRow: View {
    let food: FoodSummary

    var body: some View {
        HStack {
            if food.hasPhoto {
                ServerPhoto(source: .foodSmall(food.id), size: 40)
            }
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 4) {
                    Text(food.name).lineLimit(2)
                    if food.kind == .recipe { Image(systemName: "frying.pan").font(.caption).foregroundStyle(.secondary) }
                    if food.kind == .supplement { Image(systemName: "pills").font(.caption).foregroundStyle(.secondary) }
                }
                Text(food.subtitle).font(.caption).foregroundStyle(.secondary).lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
    }
}

/// Logs a food: the amount, the meal and the time.
struct AddEntryView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let food: FoodSummary
    let day: String
    let groups: [MealGroup]
    let done: () -> Void
    @State private var amount: Double?
    @State private var portion: String?
    @State private var group: String
    @State private var time = ""

    @State private var planned = false
    /// A stored recipe logged by weighing what is left: the amount is what the scale shows.
    @State private var byRemaining = false
    @State private var scale: Double?
    @State private var withLid = false
    /// What is at home of the food.
    @State private var stock: [StockItem] = []
    @State private var fromStock = true

    init(food: FoodSummary, day: String, group: String, groups: [MealGroup], done: @escaping () -> Void) {
        self.food = food
        self.day = day
        self.groups = groups
        self.done = done
        let start = food.startAmount
        _amount = State(initialValue: start.amount)
        _portion = State(initialValue: start.portion)
        _group = State(initialValue: group)
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    HStack {
                        if food.hasPhoto { ZoomablePhoto(source: .food(food.id), size: 72) }
                        VStack(alignment: .leading) {
                            Text(food.name).font(.headline)
                            Text(food.subtitle).font(.caption).foregroundStyle(.secondary)
                            if food.photoSource != nil { PhotoCredit() }
                        }
                    }
                    NavigationLink("Values and details") { FoodDetailView(id: food.id) }
                    if let storage = food.storage {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(storage.whereText).font(.caption).foregroundStyle(.secondary)
                            Text(storage.statusText).font(.caption)
                                .foregroundStyle(storage.expired ? .red : .secondary)
                                .fontWeight(storage.expired ? .semibold : .regular)
                        }
                        if storage.remaining != nil {
                            Toggle("Weigh what is left", isOn: $byRemaining)
                        }
                    }
                }
                if byRemaining, let storage = food.storage {
                    Section {
                        NumberField(title: storage.cookware == nil ? "What is left" : "The scale shows", value: $scale, unit: "g")
                        if storage.cookware?.lidWeight != nil {
                            Toggle("With the lid", isOn: $withLid)
                        }
                    } footer: {
                        if let eaten = eaten(storage), let left = left(storage) {
                            Text("Left \(Format.grams(left)), so \(Format.grams(max(0, eaten))) eaten")
                        } else {
                            Text("Weigh what is left in its container instead of what you took: the difference from what was left is logged.")
                        }
                    }
                } else {
                    if !stock.isEmpty {
                        StockPortions(food: food, stock: stock, amount: $amount, portion: $portion, fromStock: $fromStock)
                    }
                    AmountSection(food: food, amount: $amount, portion: $portion)
                }
                Section {
                    // the day, as it may not be today (a food's Log goes to the day the diary is on)
                    LabeledContent("Day", value: Days.title(day, today: Days.local(Date())))
                    GroupPicker(groups: groups, group: $group)
                    TimeField(time: $time)
                    if !byRemaining {
                        PlannedToggle(planned: $planned, ahead: Days.isAhead(day))
                    }
                }
            }
            .navigationTitle("Log")
            .navigationBarTitleDisplayMode(.inline)
            .task {
                guard food.kind != .recipe else { return }
                stock = ((try? await model.api.stock(food: food.id))?.items ?? []).filter { !$0.waiting || $0.left > 0 }
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Back") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Log") {
                        if byRemaining {
                            guard let scale else { return }
                            let input = EntryInput(food: food.id, amount: scale, mealGroup: group.isEmpty ? nil : group,
                                                   time: time.isEmpty ? nil : time, withLid: withLid)
                            if await model.attempt({ _ = try await model.api.logRemaining(day, input) }) {
                                model.diaryChanged()
                                done()
                            }
                            return
                        }
                        guard let amount else { return }
                        let input = EntryInput(food: food.id, amount: amount, portion: portion, mealGroup: group.isEmpty ? nil : group,
                                               time: time.isEmpty ? nil : time, planned: planned || Days.isAhead(day) ? true : nil,
                                               fromStock: fromStock ? nil : false)
                        if await model.attempt({ model.logged([try await model.api.addEntry(day, input, food: food)]) }) {
                            model.diaryChanged()
                            model.inventoryChanged()
                            done()
                        }
                    }
                    .disabled(byRemaining ? (food.storage.flatMap(eaten) ?? 0) <= 0 : (amount ?? 0) <= 0)
                }
            }
        }
        .presentationDetents([.large])
    }
}

extension AddEntryView {
    /// What is left by the scale: less the container (and its lid), the whole of it without one.
    func left(_ storage: Storage) -> Double? {
        guard let scale else { return nil }
        guard let piece = storage.cookware else { return max(0, scale) }
        return max(0, scale - (piece.emptyWeight ?? 0) - (withLid ? piece.lidWeight ?? 0 : 0))
    }

    /// What was eaten: what was left before less what is left now.
    func eaten(_ storage: Storage) -> Double? {
        guard let before = storage.remaining, let now = left(storage) else { return nil }
        return before - now
    }
}

/// An amount of a food to pick (an ingredient, a supplement of a stack).
struct PickAmountView: View {
    @Environment(\.dismiss) private var dismiss
    let food: FoodSummary
    let picked: (Double, String?) -> Void
    @State private var amount: Double?
    @State private var portion: String?

    init(food: FoodSummary, amount: Double? = nil, portion: String? = nil, picked: @escaping (Double, String?) -> Void) {
        self.food = food
        self.picked = picked
        let start = food.startAmount
        _amount = State(initialValue: amount ?? start.amount)
        _portion = State(initialValue: amount == nil ? start.portion : portion)
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section { Text(food.name).font(.headline) }
                AmountSection(food: food, amount: $amount, portion: $portion)
            }
            .navigationTitle("Amount")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Back") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { if let amount { picked(amount, portion) } }.disabled((amount ?? 0) <= 0)
                }
            }
        }
    }
}
