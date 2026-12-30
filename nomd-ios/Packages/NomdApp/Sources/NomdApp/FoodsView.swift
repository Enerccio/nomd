import NomdClient
import NomdProtocol
import SwiftUI

/// The user's own foods, recipes and supplements; new ones by hand or from photos of their labels.
struct FoodsView: View {
    @Environment(AppModel.self) private var model
    @State private var kind: FoodKind = .food
    @State private var foods: [FoodSummary] = []
    /// The foods sorted and filtered, worked out when the foods, the filter or the sort change, not on every redraw.
    @State private var shown: [FoodSummary] = []
    @State private var filter = ""
    @State private var sheet: Sheet?
    @State private var loaded = false
    /// The foods and recipes being written and not saved (the app may have been stopped meanwhile).
    @State private var unsaved: [Drafts.Info] = []
    @State private var resume: Drafts.Info?
    // the sort of each kind, kept on the phone
    @AppStorage("sort.foods") private var foodSort = FoodOrder(.name).stored
    @AppStorage("sort.recipes") private var recipeSort = FoodOrder(.name).stored
    @AppStorage("sort.supplements") private var supplementSort = FoodOrder(.name).stored

    enum Sheet: String, Identifiable {
        case food, supplement, recipe, photos, search, advanced, finder, planner
        var id: String { rawValue }
    }

    var body: some View {
        NomdNavigation {
            List {
                Picker("Kind", selection: $kind) {
                    Text("Foods").tag(FoodKind.food)
                    Text("Recipes").tag(FoodKind.recipe)
                    Text("Supplements").tag(FoodKind.supplement)
                }
                .pickerStyle(.segmented)
                .listRowBackground(Color.clear)
                .listRowInsets(EdgeInsets())
                if !unsaved.isEmpty {
                    Section("Not saved") {
                        ForEach(unsaved) { draft in
                            Button { resume = draft } label: {
                                HStack {
                                    Label(draft.title, systemImage: "pencil.circle")
                                    Spacer()
                                    Text(draft.saved, format: .relative(presentation: .named)).font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                        .onDelete { offsets in
                            offsets.map { unsaved[$0].key }.forEach(Drafts.remove)
                            findUnsaved()
                        }
                    }
                }
                ForEach(shown, id: \.id) { food in
                    NavigationLink { FoodDetailView(id: food.id) } label: { FoodRow(food: food) }
                }
                .onDelete { offsets in
                    let removed = offsets.map { shown[$0] }
                    Task {
                        for food in removed {
                            await model.attempt { try await model.api.removeFood(food.id) }
                        }
                        await load()
                    }
                }
                if loaded && shown.isEmpty {
                    Text(filter.isEmpty ? "None yet." : "None with these words.").foregroundStyle(.secondary)
                }
            }
            .searchable(text: $filter, prompt: "Filter")
            .refreshable { await load() }
            .navigationTitle("Foods")
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button { sheet = .search } label: { Image(systemName: "magnifyingglass") }
                        .accessibilityLabel("All foods")
                }
                ToolbarItem(placement: .topBarLeading) {
                    Menu {
                        Button { sheet = .advanced } label: { Label("Advanced search", systemImage: "line.3.horizontal.decrease.circle") }
                        Button { sheet = .finder } label: { Label("Find with AI", systemImage: "sparkles") }
                    } label: {
                        Image(systemName: "text.magnifyingglass")
                    }
                    .accessibilityLabel("Search my foods")
                }
                ToolbarItem(placement: .primaryAction) {
                    SortMenu(order: order, keys: kind == .recipe ? [.name, .category, .energy, .created, .modified]
                             : [.name, .brand, .category, .energy, .created, .modified])
                }
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Button { sheet = .food } label: { Label("New food", systemImage: "carrot") }
                        Button { sheet = .recipe } label: { Label("New recipe", systemImage: "frying.pan") }
                        Button { sheet = .supplement } label: { Label("New supplement", systemImage: "pills") }
                        Button { sheet = .photos } label: { Label("Foods from label photos", systemImage: "camera.viewfinder") }
                        Button { sheet = .planner } label: { Label("Cooking planner", systemImage: "sparkles") }
                    } label: {
                        Image(systemName: "plus")
                    }
                }
            }
            .task(id: kind) { await load() }
            .onAppear { findUnsaved() }
            .sheet(item: $resume, onDismiss: { findUnsaved(); Task { await load() } }) { draft in
                DraftEditorView(key: draft.key)
            }
            .onChange(of: filter) { arrange() }
            .onChange(of: order.wrappedValue) { arrange() }
            .sheet(item: $sheet, onDismiss: { findUnsaved(); Task { await load() } }) { sheet in
                switch sheet {
                case .food: FoodEditorView(food: nil, kind: .food)
                case .supplement: FoodEditorView(food: nil, kind: .supplement)
                case .recipe: RecipeEditorView(recipe: nil)
                case .photos: FoodsFromPhotosView()
                case .planner: PlannerView()
                case .search: FoodBrowserView()
                case .advanced: FoodAdvancedSearchView(kind: kind)
                case .finder: FoodFinderView(kind: kind)
                }
            }
        }
    }

    /// The sort of the kind shown.
    private var order: Binding<FoodOrder> {
        let stored: Binding<String> = switch kind {
        case .recipe: $recipeSort
        case .supplement: $supplementSort
        default: $foodSort
        }
        return Binding { FoodOrder(stored: stored.wrappedValue, fallback: FoodOrder(.name)) }
            set: { stored.wrappedValue = $0.stored }
    }

    private func findUnsaved() {
        unsaved = Drafts.list("food.") + Drafts.list("recipe.")
    }

    /// Sorts and filters the foods into `shown`.
    private func arrange() {
        let words = filter.lowercased().split(separator: " ")
        let sorted = order.wrappedValue.sorted(foods)
        shown = words.isEmpty ? sorted : sorted.filter { food in
            let text = (food.name + " " + (food.brand ?? "")).lowercased()
            return words.allSatisfy { text.contains($0) }
        }
    }

    private func load() async {
        do {
            foods = try await model.api.ownFoods(kind: kind)
            arrange()
            loaded = true
        } catch {
            model.report(error)
        }
    }
}

/// The editor of a food or recipe kept as a draft (`food.new-<kind>`, `food.<id>`, `recipe.new`, `recipe.<id>`), which
/// brings the draft back.
private struct DraftEditorView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let key: String
    @State private var food: Food?
    @State private var failed = false

    var body: some View {
        if key == "recipe.new" {
            RecipeEditorView(recipe: nil)
        } else if key.hasPrefix("food.new-") {
            FoodEditorView(food: nil, kind: FoodKind(rawValue: String(key.dropFirst("food.new-".count))))
        } else if let food {
            if food.kind == .recipe { RecipeEditorView(recipe: food) } else { FoodEditorView(food: food, kind: food.kind) }
        } else if failed {
            NomdNavigation {
                ContentUnavailableView("The food is gone", systemImage: "questionmark.circle",
                                       description: Text("It was deleted, so its changes cannot be saved."))
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                        ToolbarItem(placement: .destructiveAction) {
                            Button("Discard", role: .destructive) { Drafts.remove(key); dismiss() }
                        }
                    }
            }
        } else {
            ProgressView()
                .task {
                    let id = key.hasPrefix("recipe.") ? String(key.dropFirst("recipe.".count)) : String(key.dropFirst("food.".count))
                    do { food = try await model.api.food(id) } catch { failed = true }
                }
        }
    }
}

/// Every food (the databases' too): opens one.
private struct FoodBrowserView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(AppModel.self) private var model
    @State private var query = ""
    @State private var results: [FoodSummary] = []
    @AppStorage("sort.allFoods") private var sort = FoodOrder(.match).stored

    private var order: Binding<FoodOrder> {
        Binding { FoodOrder(stored: sort, fallback: FoodOrder(.match)) } set: { sort = $0.stored }
    }

    var body: some View {
        NomdNavigation {
            List(order.wrappedValue.sorted(results), id: \.id) { food in
                NavigationLink { FoodDetailView(id: food.id) } label: { FoodRow(food: food) }
            }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search all foods")
            .navigationTitle("All foods")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                ToolbarItem(placement: .primaryAction) {
                    SortMenu(order: order, keys: [.match, .name, .brand, .category, .energy])
                }
            }
            .task(id: query) {
                guard query.count >= 2 else { results = []; return }
                try? await Task.sleep(for: .milliseconds(350))
                guard !Task.isCancelled else { return }
                if let found = try? await model.api.search(query) { results = found }
            }
        }
    }
}

// MARK: a food

/// A food whole: its values, portions and details; changed, copied, logged.
struct FoodDetailView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let id: String
    @State private var food: Food?
    @State private var editing = false
    @State private var logging = false
    @State private var sharing = false
    @State private var allNutrients = false
    @State private var confirmRevert = false
    @State private var confirmDelete = false

    /// Marks the recipe eaten up or not at once; its storage follows.
    private func mark(_ eaten: Bool) {
        let before = food?.eatenUp
        food?.eatenUp = eaten
        Task {
            do {
                food = try await model.api.setEatenUp(food?.id ?? id, eaten)
            } catch {
                food?.eatenUp = before
                model.report(error)
            }
        }
    }

    /// What is written about the food, a recipe's steps, and the page a recipe was read from.
    @ViewBuilder private func notes(_ food: Food) -> some View {
        if let notes = food.notes, !notes.isEmpty {
            Section("Notes") { Text(notes) }
        }
        if food.kind == .recipe, let page = food.sourceUrl, page.hasPrefix("http"), let url = URL(string: page) {
            Section {
                LabeledContent("The recipe's page") { Link(siteName(page), destination: url) }
            }
        }
    }

    var body: some View {
        List {
            if let food {
                Section {
                    HStack(alignment: .top, spacing: 12) {
                        if food.hasPhoto { ZoomablePhoto(source: .food(food.id), size: 88) }
                        VStack(alignment: .leading, spacing: 4) {
                            Text(food.name).font(.title3.bold())
                            if let brand = food.brand, !brand.isEmpty { Text(brand).foregroundStyle(.secondary) }
                            Text([food.category, food.source].compactMap { $0 }.joined(separator: " · ")).font(.caption).foregroundStyle(.secondary)
                            if let sharedBy = food.sharedBy { Text("Shared by \(sharedBy)").font(.caption).foregroundStyle(.secondary) }
                        }
                    }
                    if food.photoSource != nil {
                        HStack {
                            if food.hasLabelPhoto == true {
                                ZoomablePhoto(source: .foodLabel(food.id), size: 56)
                            }
                            VStack(alignment: .leading, spacing: 2) {
                                if food.hasLabelPhoto == true { Text("Nutrition label").font(.caption) }
                                PhotoCredit()
                            }
                        }
                    }
                    // the other photos: its label, the ingredients
                    if let photos = food.photos, photos.count > 1 {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack {
                                ForEach(photos.dropFirst(), id: \.self) { photo in
                                    ZoomablePhoto(source: .foodPhoto(food.id, photo), size: 56)
                                }
                            }
                        }
                    }
                    MacroLine(energy: food.energy, protein: food.protein, carbs: food.carbs, fat: food.fat)
                    Text(food.perUnit ? "Values per \(food.unitName ?? String(localized: "unit"))" : "Values per 100 g").font(.caption).foregroundStyle(.secondary)
                    if food.kind == .recipe, food.own, let eaten = food.eatenUp {
                        Toggle("Eaten up", isOn: Binding(get: { eaten }, set: { mark($0) }))
                    }
                }
                if let ingredients = food.ingredients, !ingredients.isEmpty {
                    Section {
                        ForEach(Array(ingredients.enumerated()), id: \.offset) { _, ingredient in
                            NavigationLink { FoodDetailView(id: ingredient.food.id) } label: {
                                HStack {
                                    Text(ingredient.food.name)
                                    Spacer()
                                    Text(Format.grams(ingredient.grams)).foregroundStyle(.secondary).monospacedDigit()
                                }
                            }
                        }
                        if let frying = food.frying {
                            NavigationLink { FoodDetailView(id: frying.oil.id) } label: {
                                HStack {
                                    VStack(alignment: .leading) {
                                        Text(frying.oil.name)
                                        Text("Taken in deep frying").font(.caption).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Text(Format.grams(frying.uptake)).foregroundStyle(.secondary).monospacedDigit()
                                }
                            }
                        }
                        if let raw = food.rawWeight { ValueRow(title: "Raw weight", value: Format.grams(raw)) }
                        if let final = food.finalWeight { ValueRow(title: "Final weight", value: Format.grams(final)) }
                        if food.own {
                            Button { editing = true } label: { Label("Change the ingredients", systemImage: "pencil") }
                        }
                    } header: {
                        Text("Ingredients")
                    } footer: {
                        if food.own {
                            Text("A tap on an ingredient opens its food. Change the ingredients to change an amount or take one out.")
                        }
                    }
                }
                if food.kind == .recipe { notes(food) }   // the steps, where one cooks from them
                if food.kind == .recipe && food.own {
                    RecipeAtHomeSection(recipe: food) { await load() }
                    StorageSection(recipe: food.id, storage: Binding(get: { self.food?.storage },
                                                                      set: { stored in
                        self.food?.storage = stored
                        // a recipe that is stored is not eaten up
                        if stored != nil { self.food?.eatenUp = false }
                    }))
                }
                if !food.portions.isEmpty {
                    Section("Portions") {
                        ForEach(food.portions, id: \.name) { portion in
                            ValueRow(title: portion.name, value: [portion.units.map { Format.number($0) + " × " + (food.unitName ?? String(localized: "unit")) },
                                                                  portion.grams.map(Format.grams)].compactMap { $0 }.joined(separator: " · "))
                        }
                    }
                }
                Section {
                    let values = allNutrients ? food.nutrients : food.nutrients.filter { Self.main.contains($0.code) }
                    ForEach(values, id: \.code) { value in
                        ValueRow(title: model.nutrientName(value.code), value: model.nutrientValue(value.code, value.value))
                            .contextMenu {
                                ForEach(model.shownUnits(value.code), id: \.key) { unit in
                                    Button(unit.symbol) { model.setInputUnit(value.code, unit) }
                                }
                            }
                    }
                    if food.nutrients.count > values.count || allNutrients {
                        Button(allNutrients ? LocalizedStringKey("Fewer nutrients") : "All \(food.nutrients.count) nutrients") { allNutrients.toggle() }
                    }
                } header: {
                    Text("Nutrients")
                } footer: {
                    if food.carbsWithoutFiber == true {
                        Text("The carbohydrates are a European label's, without fiber, and the fiber is unknown, so they fall short of the total by it. Enter the fiber: it is added to them.")
                    }
                }
                if food.kind != .recipe { notes(food) }
                if !food.barcodes.isEmpty {
                    Section("Barcodes") { Text(food.barcodes.joined(separator: ", ")).font(.callout.monospaced()) }
                }
                if let provenance = food.provenance, !provenance.isEmpty {
                    Section("Where the values come from") { Text(provenance).font(.caption) }
                }
                if let food = self.food, !food.own || food.basedOn != nil {
                    Section {
                        Text(food.own
                             ? "Your own version of a database's food: it takes the original's place for you everywhere, with your diary entries and recipes. Back to the original moves them back and puts this version in the trash."
                             : food.version != nil
                             ? "You have your own version of this food, which takes its place for you: search, barcodes and logging give it instead."
                             : "Edit for me makes your own version of this food to correct its values or portions or add missing ones: it takes the original's place for you everywhere, and your diary entries and recipes move to it.")
                            .font(.footnote).foregroundStyle(.secondary)
                    }
                }
                Section {
                    Button { logging = true } label: { Label("Log", systemImage: "plus.circle") }
                    if food.own {
                        Button { editing = true } label: { Label("Change", systemImage: "pencil") }
                    }
                    if !food.own {
                        // a database's food: the user's own version to correct, which takes its place for them
                        AsyncButton {
                            let had = food.version != nil
                            do {
                                self.food = try await model.api.foodVersion(food.id)
                                if !had { editing = true }
                            } catch {
                                model.report(error)
                            }
                        } label: {
                            Label(food.version != nil ? "My version" : "Edit for me", systemImage: "square.and.pencil")
                        }
                    } else if food.basedOn != nil {
                        Button { confirmRevert = true } label: {
                            Label("Back to the original", systemImage: "arrow.uturn.backward")
                        }
                    }
                    AsyncButton {
                        if let copy = try? await model.api.duplicateFood(food.id) {
                            self.food = copy
                        }
                    } label: {
                        Label(food.own ? "Duplicate" : "Copy as my own", systemImage: "doc.on.doc")
                    }
                    if food.own {
                        Button { sharing = true } label: { Label("Share…", systemImage: "person.2") }
                        Button { confirmDelete = true } label: {
                            Label("Delete", systemImage: "trash").foregroundStyle(.red)
                        }
                    }
                }
            } else {
                ProgressView().frame(maxWidth: .infinity)
            }
        }
        .confirmationDialog(Text("Delete \(food?.name ?? "")?"), isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                guard let food else { return }
                Task {
                    if await model.attempt({ try await model.api.removeFood(food.id) }) { dismiss() }
                }
            }
        } message: {
            Text("The food goes to the trash; you can bring it back from there.")
        }
        .confirmationDialog("Your diary entries and recipes go back to the original food and this version goes to the trash.",
                            isPresented: $confirmRevert, titleVisibility: .visible) {
            Button("Back to the original", role: .destructive) {
                guard let food else { return }
                Task {
                    do {
                        self.food = try await model.api.revertFoodVersion(food.id)
                    } catch {
                        model.report(error)
                    }
                }
            }
        }
        .navigationTitle(food?.name ?? String(localized: "Food"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            // at hand above a recipe's ingredients and the nutrients, as the Log at the bottom is not
            ToolbarItem(placement: .primaryAction) {
                Button { logging = true } label: { Label("Log", systemImage: "plus") }
                    .disabled(food == nil)
            }
        }
        .task(id: id) { await load() }
        .sheet(isPresented: $editing, onDismiss: { Task { await load() } }) {
            if let food {
                if food.kind == .recipe {
                    RecipeEditorView(recipe: food)
                } else {
                    FoodEditorView(food: food, kind: food.kind)
                }
            }
        }
        .sheet(isPresented: $sharing) {
            if let food { ShareView(name: food.name, food: food.id) }
        }
        .sheet(isPresented: $logging) {
            if let food {
                LogOnDiaryDayView(food: food.summary) { logging = false }
            }
        }
    }

    static let main: Set<String> = ["energy", "protein", "carbs", "fat", "fiber", "sugars", "saturated", "sodium"]

    private func load() async {
        do {
            // the food shown: a version or copy made here is shown in place of the one opened
            food = try await model.api.food(food?.id ?? id)
        } catch {
            model.report(error)
        }
    }
}

/// Logs a food on the day the diary is on (from the food's page): today, or the day the diary was left on.
private struct LogOnDiaryDayView: View {
    @Environment(AppModel.self) private var model
    let food: FoodSummary
    let done: () -> Void
    @State private var diary: DiaryDay?

    var body: some View {
        Group {
            if let diary {
                AddEntryView(food: food, day: diary.day, group: "", groups: diary.mealGroups, done: done)
            } else {
                ProgressView()
            }
        }
        .task { diary = try? await model.api.day(model.diaryDay(today: Days.local(Date()))) }
    }
}

// MARK: editing a food

/// A food or a supplement of the user's: names, portions, the values (per 100 g, per unit for a supplement) and the photo.
struct FoodEditorView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let food: Food?
    let kind: FoodKind
    @State private var name: String
    @State private var brand: String
    @State private var category: String
    @State private var notes: String
    @State private var barcodes: String
    @State private var unitName: String
    @State private var unitGrams: Double?
    @State private var portions: [Portion]
    @State private var defaultPortion: String?
    @State private var values: [String: Double]
    @State private var allNutrients = false
    /// Values typed from a European label, whose carbohydrates are without fiber (nomd keeps the total).
    @AppStorage("europeanLabel") private var europeanLabel = Locale.current.region?.identifier != "US"
    /// The photos picked, added when it is saved.
    @State private var newPhotos: [Data] = []
    /// The ids of the food's photos it keeps (those taken off go when it is saved).
    @State private var kept: [String]
    /// Told of the food saved (a recipe's new ingredient).
    let saved: ((Food) -> Void)?

    /// A new food may start with a name and a barcode (what was searched or scanned).
    init(food: Food?, kind: FoodKind, name: String = "", barcode: String = "", saved: ((Food) -> Void)? = nil) {
        self.food = food
        self.kind = kind
        self.saved = saved
        _name = State(initialValue: food?.name ?? name)
        _brand = State(initialValue: food?.brand ?? "")
        _category = State(initialValue: food?.category ?? "")
        _notes = State(initialValue: food?.notes ?? "")
        _barcodes = State(initialValue: food?.barcodes.joined(separator: ", ") ?? barcode)
        _unitName = State(initialValue: food?.unitName ?? (kind == .supplement ? "tablet" : ""))
        _unitGrams = State(initialValue: food?.unitGrams)
        // the app once kept a supplement's units as servings
        _portions = State(initialValue: (food?.portions ?? []).map { portion in
            var portion = portion
            if kind == .supplement, portion.units == nil, let count = portion.servings {
                portion.units = count
                portion.servings = nil
                portion.grams = nil
            }
            return portion
        })
        _defaultPortion = State(initialValue: food?.defaultPortion)
        _kept = State(initialValue: food?.photos ?? [])
        _values = State(initialValue: Dictionary(uniqueKeysWithValues: (food?.nutrients ?? []).map { ($0.code, $0.value) }))
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    TextField("Name", text: $name)
                    TextField("Brand", text: $brand)
                    TextField("Category", text: $category)
                    if kind == .supplement {
                        TextField("Unit (tablet, capsule, drop…)", text: $unitName)
                        NumberField(title: "Weight of one unit", value: $unitGrams, unit: "g")
                    }
                    TextField("Barcodes", text: $barcodes)
                        #if os(iOS)
                        .keyboardType(.numbersAndPunctuation)
                        #endif
                }
                #if canImport(UIKit)
                Section {
                    if let food, !kept.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack {
                                ForEach(kept, id: \.self) { id in
                                    ZoomablePhoto(source: .foodPhoto(food.id, id), size: 64)
                                        .overlay(alignment: .topTrailing) {
                                            Button {
                                                kept.removeAll { $0 == id }
                                            } label: {
                                                Image(systemName: "xmark.circle.fill").symbolRenderingMode(.palette)
                                                    .foregroundStyle(.white, .black.opacity(0.6))
                                            }
                                            .accessibilityLabel(Text("Remove"))
                                            .padding(2)
                                        }
                                }
                            }
                        }
                    }
                    PhotoStrip(photos: $newPhotos)
                    PhotoButton(add: { newPhotos += $0 }) { Label("Add photos", systemImage: "camera") }
                } footer: {
                    Text("The package, its label, the ingredients. The first is shown in lists; the language models can look at all of them.")
                }
                #endif
                PortionsSection(portions: $portions, defaultPortion: $defaultPortion, perUnit: kind == .supplement,
                                unit: unitName.isEmpty ? "unit" : unitName)
                Section {
                    if kind != .supplement {
                        Picker("Label", selection: $europeanLabel) {
                            Text("Europe").tag(true)
                            Text("USA").tag(false)
                        }
                        .pickerStyle(.segmented)
                    }
                    ForEach(nutrients, id: \.code) { nutrient in
                        let unit = model.inputUnit(nutrient.code)
                        NumberField(title: nutrient.name, value: converted(nutrient.code, unit), unit: unit?.symbol ?? nutrient.unit,
                                    units: model.inputUnits(nutrient.code)) { model.setInputUnit(nutrient.code, $0) }
                    }
                    Button(allNutrients ? "Fewer nutrients" : "All nutrients") { allNutrients.toggle() }
                } header: {
                    Text(kind == .supplement ? "Values per \(unitName.isEmpty ? String(localized: "unit") : unitName)" : "Values per 100 g")
                } footer: {
                    if europeanLabel && kind != .supplement {
                        Text("Write the values of the label; an empty field is not known (not 0). A European label's carbohydrates are without fiber: nomd adds the fiber to them.")
                    } else {
                        Text("Write the values of the label; an empty field is not known (not 0).")
                    }
                }
                Section("Notes") {
                    TextField("Notes", text: $notes, axis: .vertical).lineLimit(2...6)
                }
            }
            .navigationTitle(food == nil ? (kind == .supplement ? "New supplement" : "New food") : "Change")
            .navigationBarTitleDisplayMode(.inline)
            .keepsDraft(draftKey, title: draftTitle, value: draft) { apply($0) }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { await save() }
                        .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .interactiveDismissDisabled()
    }

    /// The fields kept while they are not saved.
    struct Draft: Codable, Equatable {
        var name, brand, category, notes, barcodes, unitName: String
        var unitGrams: Double?
        var portions: [Portion]
        var defaultPortion: String?
        var values: [String: Double]
        var kept: [String]?
    }

    /// The draft of a food (`food.<id>`) or of a new one of the kind (`food.new-<kind>`).
    static func draftKey(_ food: Food?, _ kind: FoodKind) -> String { "food." + (food?.id ?? "new-" + kind.rawValue) }

    private var draftKey: String { Self.draftKey(food, kind) }

    private var draftTitle: String {
        name.isEmpty ? String(localized: kind == .supplement ? "New supplement" : "New food") : name
    }

    private var draft: Draft {
        Draft(name: name, brand: brand, category: category, notes: notes, barcodes: barcodes, unitName: unitName,
              unitGrams: unitGrams, portions: portions, defaultPortion: defaultPortion, values: values, kept: kept)
    }

    private func apply(_ draft: Draft) {
        name = draft.name
        brand = draft.brand
        category = draft.category
        notes = draft.notes
        barcodes = draft.barcodes
        unitName = draft.unitName
        unitGrams = draft.unitGrams
        portions = draft.portions
        defaultPortion = draft.defaultPortion
        values = draft.values
        if let kept = draft.kept { self.kept = kept }
    }

    /// Whether the carbohydrates are shown and typed as a European label prints them, without fiber.
    private var europeanCarbs: Bool { europeanLabel && kind != .supplement }

    /// The available carbohydrates (without fiber) of the values, which hold the total.
    private var availableCarbs: Double? {
        guard let carbs = values["carbs"] else { return nil }
        guard let fiber = values["fiber"] else { return carbs }
        return max(0, carbs - fiber)
    }

    /// A nutrient's field. The values hold nomd's total carbohydrates; on a European label the carbohydrates field shows
    /// them without fiber, and the fiber keeps it as typed (the total follows).
    private func binding(_ code: String) -> Binding<Double?> {
        Binding(get: {
            europeanCarbs && code == "carbs" ? availableCarbs : values[code]
        }, set: { value in
            if europeanCarbs && code == "carbs" {
                values["carbs"] = value.map { $0 + (values["fiber"] ?? 0) }
            } else if europeanCarbs && code == "fiber" {
                let available = availableCarbs
                values["fiber"] = value
                values["carbs"] = available.map { $0 + (value ?? 0) }
            } else {
                values[code] = value
            }
        })
    }

    /// A nutrient's field in the unit picked for it: the values keep the stored unit.
    private func converted(_ code: String, _ unit: InputUnit?) -> Binding<Double?> {
        let stored = binding(code)
        guard let unit, unit.toStored != 1 else { return stored }
        return Binding(get: { stored.wrappedValue.map { $0 / unit.toStored } },
                       set: { stored.wrappedValue = $0.map { $0 * unit.toStored } })
    }

    /// The nutrients shown: the main ones, the ones with a value, or all of the catalog.
    private var nutrients: [NutrientInfo] {
        let catalog = model.catalog?.nutrients ?? []
        if allNutrients { return catalog }
        return catalog.filter { FoodDetailView.main.contains($0.code) || values[$0.code] != nil }
    }

    private func save() async {
        // a European label's carbohydrates go as typed: the server adds the fiber, or marks them when it is unknown
        var sent = values
        if europeanCarbs { sent["carbs"] = availableCarbs }
        let input = FoodInput(name: name, kind: kind.rawValue, brand: brand, category: category, notes: notes,
                              barcodes: barcodes.split(whereSeparator: { $0 == "," || $0 == " " }).map(String.init),
                              unitName: kind == .supplement ? unitName : nil,
                              unitGrams: kind == .supplement ? (unitGrams ?? 0) : nil, portions: portions.filled,
                              defaultPortion: portions.filled.defaultKey(defaultPortion),
                              nutrients: sent.compactMap { code, value in NutrientValue(code: code, value: value) }
                                  .sorted { $0.code < $1.code },
                              carbsWithoutFiber: europeanCarbs ? true : nil)
        var result: Food?
        let ok = await model.attempt {
            var saved = if let food {
                try await model.api.changeFood(food.id, input)
            } else {
                try await model.api.createFood(input)
            }
            let removed = (food?.photos ?? []).filter { !kept.contains($0) }
            for photo in removed {
                saved = try await model.api.removeFoodPhoto(saved.id, photo: photo)
            }
            for photo in newPhotos {
                saved = try await model.api.addFoodPhoto(saved.id, photo: photo)
            }
            if !removed.isEmpty || !newPhotos.isEmpty {
                model.forgetPhoto(food: saved.id)
            }
            result = saved
        }
        if ok {
            Drafts.remove(draftKey)
            if let result { saved?(result) }
            dismiss()
        }
    }
}

extension Array where Element == Portion {
    /// The portions to save: a row added and left empty (no name, no amount) is dropped; one with a number keeps it.
    var filled: [Portion] {
        filter { !$0.name.trimmingCharacters(in: .whitespaces).isEmpty || $0.grams != nil || $0.servings != nil || $0.units != nil }
    }

    /// The default portion to save: none when it is not among the portions saved.
    func defaultKey(_ key: String?) -> String {
        guard let key, key == "@grams" || contains(where: { $0.key == key }) else { return "" }
        return key
    }
}

/// The portions of a food: a name and its grams (or units of a supplement, or a count of a recipe), and the default one.
struct PortionsSection: View {
    @Binding var portions: [Portion]
    @Binding var defaultPortion: String?
    var perUnit = false
    var unit = "unit"
    /// A recipe's portions can be a count of the whole (4 portions of the pot).
    var byCount = false

    var body: some View {
        Section {
            ForEach($portions, id: \.key) { $portion in
                VStack(alignment: .leading) {
                    TextField("Name (1 slice, 1 cup…)", text: $portion.name)
                    // one below the other: an iPhone SE has no room for both in a row
                    if byCount {
                        Picker("", selection: Binding(get: { portion.servings != nil }, set: { count in
                            if count {
                                portion.servings = portion.servings ?? 4
                                portion.grams = nil
                            } else {
                                portion.servings = nil
                            }
                        })) {
                            Text("Grams").tag(false)
                            Text("Count").tag(true)
                        }
                        .pickerStyle(.segmented)
                    }
                    if perUnit {
                        // a supplement's portion is so many units, weighing what they do
                        NumberField(title: "Units", value: Binding(get: { portion.units }, set: {
                            portion.units = $0
                            portion.grams = nil
                        }), unit: unit)
                    } else if portion.servings != nil {
                        NumberField(title: "Portions in all", value: $portion.servings)
                    } else {
                        NumberField(title: "Grams", value: $portion.grams, unit: "g")
                    }
                }
            }
            .onDelete { portions.remove(atOffsets: $0) }
            Button {
                portions.append(Portion(key: "p-" + UUID().uuidString.prefix(8).lowercased(), name: ""))
            } label: {
                Label("Add a portion", systemImage: "plus")
            }
            if !portions.isEmpty {
                Picker("Default", selection: $defaultPortion) {
                    Text(perUnit ? unit : "grams").tag(String?.none)
                    ForEach(portions.filter { $0.key != nil }, id: \.key) { Text($0.name).tag($0.key) }
                }
            }
        } header: {
            Text("Portions")
        }
    }
}
