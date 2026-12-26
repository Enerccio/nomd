import NomdClient
import NomdProtocol
import SwiftUI

// MARK: texts

enum StockText {
    /// What it is: the food, the name typed, or its barcode.
    static func name(_ item: StockItem) -> String {
        if let name = item.food?.name ?? item.name { return name }
        return [String(localized: "Unknown product"), item.barcode].compactMap { $0 }.joined(separator: " ")
    }

    /// A measure of the food: grams, or the units of a supplement.
    static func measure(_ value: Double, _ food: FoodSummary?) -> String {
        Format.number(value) + " " + (food?.baseUnit ?? "g")
    }

    /// What a lot of an unknown size is counted in.
    static func unit(_ unit: StockUnit) -> String {
        switch unit {
        case .grams: "g"
        case .piece: String(localized: "Pieces")
        default: String(localized: "Packages")
        }
    }

    static func count(_ amount: Double, _ unit: StockUnit) -> String {
        switch unit {
        case .grams: Format.grams(amount)
        case .piece: String(localized: "\(Format.number(amount)) pcs")
        default: String(localized: "\(Format.number(amount)) pkg.")
        }
    }

    /// What is left: "3 × 150 g", "75 / 150 g" of an opened package, "250 g", "5 pcs", "Running low".
    static func amount(_ item: StockItem) -> String {
        switch item.unit {
        case .staple: return level(item.level ?? .have)
        case .package:
            guard let size = item.size else { return count(item.left, .package) }
            if item.left < 1 { return Format.number(item.left * size) + " / " + measure(size, item.food) }
            return Format.number(item.left) + " × " + measure(size, item.food)
        default: return count(item.left, item.unit)
        }
    }

    static func level(_ level: StapleLevel) -> String {
        switch level {
        case .low: String(localized: "Running low")
        case .out: String(localized: "Out")
        default: String(localized: "Have it")
        }
    }

    static func kind(_ kind: StockDateKind?) -> String {
        switch kind {
        case .useBy: String(localized: "Use by")
        case .estimated: String(localized: "Estimated until")
        default: String(localized: "Best before")
        }
    }

    static func day(_ day: String) -> String {
        Days.date(day).map { date in
            var style = Date.FormatStyle(date: .abbreviated, time: .omitted)
            style.timeZone = TimeZone(identifier: "UTC")!
            return date.formatted(style)
        } ?? day
    }

    /// "Best before 14 Mar 2027", nil without a date.
    static func until(_ item: StockItem) -> String? {
        item.until.map { kind(item.dateKind) + " " + day($0) }
    }

    /// What an entry took: "75 g (Fridge)".
    static func taken(_ stock: [EntryStock], food: FoodSummary) -> String {
        stock.map { one in
            let amount = one.grams.map { measure($0, food) } ?? count(one.amount, one.unit)
            return amount + " (" + (one.placeName ?? String(localized: "To put away")) + ")"
        }.joined(separator: ", ")
    }

    /// "1,234.50 CZK"; a whole number without decimals.
    static func money(_ value: Double, _ currency: String?) -> String {
        let rounded = (value * 100).rounded() / 100
        let digits = rounded == rounded.rounded() ? 0 : 2
        return [rounded.formatted(.number.precision(.fractionLength(digits))), currency].compactMap { $0 }.joined(separator: " ")
    }

    /// What it cost, as a receipt said it; nil without a price.
    static func price(_ item: StockItem) -> String? {
        guard let price = item.price, item.unit != .staple else { return nil }
        switch item.unit {
        case .grams: return String(localized: "\(money(price * 100, item.currency)) per 100 g")
        case .piece: return String(localized: "\(money(price, item.currency)) a piece")
        default: return String(localized: "\(money(price, item.currency)) a package")
        }
    }

    /// A place's name; the one of new food has none of its own.
    static func place(_ place: StockPlace?) -> String {
        guard let place, !place.waiting else { return String(localized: "To put away") }
        return place.name ?? kind(place.kind)
    }

    static func kind(_ kind: StoragePlace?) -> String {
        switch kind {
        case .freezer: String(localized: "Freezer")
        case .fridge: String(localized: "Fridge")
        default: String(localized: "Room temperature")
        }
    }

    static func photo(_ photo: ProductPhoto) -> LocalizedStringKey {
        switch photo {
        case .label: "Nutrition table"
        case .date: "Date"
        default: "Front"
        }
    }
}

// MARK: the diary's part

/// What is at home of a food being logged, its packages to pick the amount by, and whether it is taken off.
struct StockPortions: View {
    let food: FoodSummary
    let stock: [StockItem]
    @Binding var amount: Double?
    @Binding var portion: String?
    @Binding var fromStock: Bool

    var body: some View {
        Section {
            Text("At home: \(stock.map(StockText.amount).joined(separator: ", "))").font(.callout).foregroundStyle(.secondary)
            if let lot = stock.first(where: { $0.unit == .package && $0.size != nil }), let size = lot.size {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack {
                        if lot.openedOn != nil, lot.left < 1 {
                            chip(Text("the rest (\(StockText.measure(lot.left * size, food)))"), lot.left * size)
                        }
                        chip(Text("½ package (\(StockText.measure(size / 2, food)))"), size / 2)
                        chip(Text("1 package (\(StockText.measure(size, food)))"), size)
                    }
                }
            }
            Toggle("Take from the inventory", isOn: $fromStock)
        }
    }

    private func chip(_ label: Text, _ value: Double) -> some View {
        Button {
            portion = nil
            amount = (value * 100).rounded() / 100
        } label: { label.font(.callout) }
            .buttonStyle(.bordered)
    }
}

// MARK: the inventory

/// What is at home: the shopping, what waits to be put away, and the food by place or by date.
struct InventoryView: View {
    enum Filter: String, CaseIterable, Hashable {
        case all, expiring, opened, staples, usedUp

        var title: LocalizedStringKey {
            switch self {
            case .all: "All food"
            case .expiring: "Ending soon"
            case .opened: "Opened"
            case .staples: "Staples"
            case .usedUp: "Used up"
            }
        }
    }

    enum Sheet: String, Identifiable {
        case add, places, settings, eat, cook, planner, list
        var id: String { rawValue }
    }

    @Environment(AppModel.self) private var model
    @State private var inventory: Inventory?
    @State private var usedUp: [StockItem] = []
    @State private var query = ""
    @State private var filter = Filter.all
    @AppStorage("inventory.byDate") private var byDate = false
    @State private var sheet: Sheet?
    @State private var shopping = false

    var body: some View {
        NomdNavigation {
            List {
                if model.offline, inventory != nil {
                    Label("No connection: this is how it was the last time.", systemImage: "wifi.slash")
                        .font(.footnote).foregroundStyle(.secondary)
                }
                Section {
                    Button { shopping = true } label: {
                        HStack {
                            Label("Shopping", systemImage: "cart")
                            Spacer()
                            if model.basketStatus.open {
                                Text("\(model.basketStatus.count) in the basket").foregroundStyle(.secondary)
                            }
                        }
                    }
                    Button { sheet = .list } label: {
                        HStack {
                            Label("Shopping list", systemImage: "checklist")
                            Spacer()
                            if !model.basketStatus.toBuy.isEmpty { Text(verbatim: "\(model.basketStatus.toBuy.count)").foregroundStyle(.secondary) }
                        }
                    }
                    NavigationLink { ReceiptsView() } label: {
                        Label("Receipts", systemImage: "receipt")
                    }
                    .badge(inventory?.receipts?.filter { !$0.reading }.count ?? 0)
                    if let inventory, !inventory.waiting.isEmpty {
                        NavigationLink { PutAwayView() } label: {
                            Label("To put away", systemImage: "tray.and.arrow.down")
                        }
                        .badge(inventory.waiting.count)
                    }
                }
                Section {
                    Button { sheet = .eat } label: { Label("What should I eat?", systemImage: "fork.knife.circle") }
                    Button { sheet = .cook } label: { Label("What can I cook?", systemImage: "frying.pan") }
                    Button { sheet = .planner } label: { Label("Cooking planner", systemImage: "sparkles") }
                }
                .disabled(inventory == nil)
                if let inventory {
                    if model.reminders.offer(inventory) { ReminderOffer() }
                    let groups = groups(inventory)
                    if groups.isEmpty {
                        Text(inventory.items.isEmpty && inventory.stored.isEmpty
                             ? "Nothing is here yet. Add food, or scan it while shopping." : "Nothing matches.")
                            .foregroundStyle(.secondary)
                    }
                    ForEach(groups) { group in
                        Section {
                            ForEach(group.items, id: \.id) { item in
                                NavigationLink { StockItemView(id: item.id, places: inventory.places) } label: { StockRow(item: item) }
                                    .swipeActions {
                                        if !item.usedUp, item.level != .out {
                                            Button { Task { await ranOut(item) } } label: { Label("Ran out", systemImage: "cart.badge.minus") }
                                                .tint(.orange)
                                        }
                                    }
                            }
                            ForEach(group.stored, id: \.id) { storage in
                                NavigationLink { FoodDetailView(id: storage.food) } label: { StoredRow(storage: storage) }
                            }
                        } header: {
                            Text(group.title)
                        }
                    }
                }
            }
            .overlay { if inventory == nil { ProgressView() } }
            .searchable(text: $query, prompt: "Name or barcode")
            .navigationTitle("Inventory")
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Menu {
                        Button { sheet = .places } label: { Label("Places", systemImage: "archivebox") }
                        Button { sheet = .settings } label: { Label("Inventory settings", systemImage: "gearshape") }
                    } label: { Image(systemName: "ellipsis.circle") }
                        .accessibilityLabel("More")
                }
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Picker("Grouping", selection: $byDate) {
                            Text("By place").tag(false)
                            Text("By date").tag(true)
                        }
                        Picker("Filter", selection: $filter) {
                            ForEach(Filter.allCases, id: \.self) { Text($0.title).tag($0) }
                        }
                    } label: {
                        Image(systemName: filter == .all ? "line.3.horizontal.decrease.circle" : "line.3.horizontal.decrease.circle.fill")
                    }
                    .accessibilityLabel("Filter")
                }
                ToolbarItem(placement: .primaryAction) {
                    Button { sheet = .add } label: { Image(systemName: "plus") }.accessibilityLabel("Add to the inventory")
                }
            }
            .refreshable { await load() }
            .task(id: model.inventoryVersion) { await load() }
            .onChange(of: filter) { Task { await load() } }
            .onAppear { Task { await load() } }
            .sheet(item: $sheet, onDismiss: { Task { await load() } }) { sheet in
                switch sheet {
                case .add: StockAddView(places: inventory?.places ?? [])
                case .places: StockPlacesView()
                case .settings: StockSettingsView()
                case .eat: EatView(day: inventory?.today ?? Days.local(Date()), today: inventory?.today, groups: nil)
                case .cook: CookView()
                case .planner: PlannerView()
                case .list: ShoppingListView()
                }
            }
            #if os(iOS)
            .fullScreenCover(isPresented: $shopping, onDismiss: { Task { await load() } }) { ShoppingView() }
            #endif
        }
    }

    private struct Group: Identifiable {
        let id: String
        let title: String
        var items: [StockItem] = []
        var stored: [Storage] = []
    }

    private func groups(_ inventory: Inventory) -> [Group] {
        let words = query.lowercased().split(separator: " ")
        let items = (filter == .usedUp ? usedUp : inventory.items).filter { item in
            guard !item.waiting || filter == .usedUp else { return false }
            let text = (StockText.name(item) + " " + (item.food?.brand ?? "") + " " + (item.barcode ?? "")).lowercased()
            guard words.allSatisfy({ text.contains($0) }) else { return false }
            switch filter {
            case .all, .usedUp: return true
            case .expiring: return item.expiring == true || item.past == true
            case .opened: return item.openedOn != nil
            case .staples: return item.unit == .staple
            }
        }
        if filter == .usedUp {
            return items.isEmpty ? [] : [Group(id: "used-up", title: String(localized: "Used up"), items: items)]
        }
        let stored = inventory.stored.filter { storage in
            guard words.allSatisfy({ storage.name.lowercased().contains($0) }) else { return false }
            switch filter {
            case .all: return true
            case .expiring: return storage.expired || (storage.useBy.map { $0 <= Days.adding(warn(inventory), to: inventory.today) } ?? false)
            default: return false
            }
        }
        var groups: [Group]
        if byDate {
            let soon = Days.adding(warn(inventory), to: inventory.today)
            func key(_ until: String?) -> Int {
                guard let until else { return 3 }
                return until < inventory.today ? 0 : until <= soon ? 1 : 2
            }
            groups = [Group(id: "past", title: String(localized: "Past their date")),
                      Group(id: "soon", title: String(localized: "In the next \(warn(inventory)) days")),
                      Group(id: "later", title: String(localized: "Later")),
                      Group(id: "none", title: String(localized: "Without a date"))]
            for item in items.sorted(by: { ($0.until ?? "9") < ($1.until ?? "9") }) { groups[key(item.until)].items.append(item) }
            for storage in stored { groups[key(storage.useBy)].stored.append(storage) }
        } else {
            groups = inventory.places.filter { !$0.waiting }.map { place in
                Group(id: place.id, title: StockText.place(place), items: items.filter { $0.place == place.id })
            }
            // a stored recipe is in the first place of its kind
            for storage in stored {
                let index = inventory.places.filter { !$0.waiting }.firstIndex { $0.kind == (storage.place) }
                if let index { groups[index].stored.append(storage) } else {
                    let title = StockText.kind(storage.place)
                    if let at = groups.firstIndex(where: { $0.id == "kind-" + title }) { groups[at].stored.append(storage) } else {
                        groups.append(Group(id: "kind-" + title, title: title, stored: [storage]))
                    }
                }
            }
        }
        return groups.filter { !$0.items.isEmpty || !$0.stored.isEmpty }
    }

    private func ranOut(_ item: StockItem) async {
        if await model.attempt({ _ = try await model.api.stock(item.id, .ranout) }) {
            model.notice = StockText.name(item) + " · " + String(localized: "Ran out")
            model.inventoryChanged()
        }
    }

    private func warn(_ inventory: Inventory) -> Int { inventory.settings.warnDays ?? 3 }

    private func load() async {
        do {
            let read = try await model.api.inventory()
            inventory = read
            model.inventoryRead(read)
            // a plan changed what is to be bought
            if let basket = model.basket { Task { await basket.refresh() } }
            if filter == .usedUp { usedUp = try await model.api.usedUpStock() }
        } catch {
            model.report(error)
        }
    }
}

extension StockItem {
    /// Whether nothing is left of it.
    var usedUp: Bool { unit != .staple && left <= 0 }
}

extension Inventory {
    /// What waits to be put away.
    var waiting: [StockItem] { items.filter(\.waiting) }
}

/// Asks once whether to remind of food whose date comes.
private struct ReminderOffer: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        Section {
            VStack(alignment: .leading, spacing: 8) {
                Label("Be reminded of food?", systemImage: "bell").font(.headline)
                Text("A notification when a date comes near, and when chilled food still waits to be put away after two hours.")
                    .font(.footnote).foregroundStyle(.secondary)
                HStack {
                    AsyncButton("Remind me") { await model.reminders.turn(true) }.buttonStyle(.borderedProminent)
                    Button("Not now") { model.reminders.notNow() }.buttonStyle(.bordered)
                }
            }
            .padding(.vertical, 4)
        }
    }
}

/// The date of a lot, coloured by how near it is.
struct StockDateTag: View {
    let item: StockItem

    var body: some View {
        if let text = StockText.until(item) {
            Text(text)
                .font(.caption.weight(item.expiring == true || item.spoiled == true ? .semibold : .regular))
                .foregroundStyle(item.spoiled == true ? Color.red : item.expiring == true || item.past == true ? Color.orange : Color.secondary)
        }
    }
}

/// What of a lot is planned for something: it can be used all the same.
private struct ReservedLines: View {
    let item: StockItem

    var body: some View {
        ForEach(item.reserved ?? [], id: \.self) { Text(verbatim: $0.text).font(.caption).foregroundStyle(.tint) }
    }
}

struct StockRow: View {
    let item: StockItem

    var body: some View {
        HStack {
            StockThumbnail(item: item)
            VStack(alignment: .leading, spacing: 2) {
                Text(StockText.name(item)).lineLimit(2)
                if !item.usedUp { StockDateTag(item: item) }
                if let opened = item.openedOn, !item.usedUp {
                    Text("opened \(StockText.day(opened))").font(.caption).foregroundStyle(.secondary)
                }
                if !item.usedUp { ReservedLines(item: item) }
            }
            Spacer()
            if !item.usedUp {
                Text(StockText.amount(item)).font(.callout).monospacedDigit()
                    .foregroundStyle(item.level == .low || item.level == .out ? .orange : .primary)
            }
        }
    }
}

/// The food's photo, or the front of the unknown product.
struct StockThumbnail: View {
    let item: StockItem
    var size: CGFloat = 40

    var body: some View {
        if let food = item.food, food.hasPhoto {
            ServerPhoto(source: .foodSmall(food.id), size: size)
        } else if item.food == nil, let photo = item.photos?.first {
            ServerPhoto(source: .stock(item.id, photo), size: size)
        }
    }
}

private struct StoredRow: View {
    let storage: Storage

    var body: some View {
        HStack {
            if storage.hasPhoto { ServerPhoto(source: .food(storage.food), size: 40) }
            VStack(alignment: .leading, spacing: 2) {
                Text(storage.name)
                Text(storage.statusText).font(.caption).foregroundStyle(storage.expired ? .red : .secondary)
            }
            Spacer()
            Text("stored recipe").font(.caption).foregroundStyle(.secondary)
        }
    }
}

// MARK: fields

/// A date with its kind, or none.
struct StockDateFields: View {
    @Binding var until: String?
    @Binding var kind: StockDateKind

    var body: some View {
        Toggle("Date", isOn: Binding(get: { until != nil }, set: { until = $0 ? Days.local(Date()) : nil }))
        if let day = until {
            DatePicker("Day", selection: Binding(get: { Days.picker(day) }, set: { until = Days.local($0) }), displayedComponents: .date)
            Picker("Kind of date", selection: $kind) {
                Text("Best before").tag(StockDateKind.bestBefore)
                Text("Use by").tag(StockDateKind.useBy)
            }
        }
    }
}

struct PlacePicker: View {
    let places: [StockPlace]
    @Binding var place: String?
    /// Whether the place of new food can be picked.
    var waiting = false

    var body: some View {
        Picker("Place", selection: $place) {
            if waiting { Text("To put away").tag(String?.none) } else if place == nil { Text("–").tag(String?.none) }
            ForEach(places.filter { !$0.waiting }, id: \.id) { Text(StockText.place($0)).tag(Optional($0.id)) }
        }
    }
}

/// The button of a photo of a package: what it shows, and whether it was taken.
struct ProductPhotoLabel: View {
    let kind: ProductPhoto
    let taken: Bool

    var body: some View {
        VStack(spacing: 4) {
            Image(systemName: taken ? "checkmark.circle.fill" : "camera")
            Text(StockText.photo(kind)).font(.caption).lineLimit(2).minimumScaleFactor(0.8).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity, minHeight: 44)
    }
}

/// Photos of an unknown product, one of each kind: its front, the nutrition table, the date.
struct ProductPhotoRow: View {
    let has: (ProductPhoto) -> Bool
    let take: (ProductPhoto, Data) -> Void

    var body: some View {
        #if canImport(UIKit)
        HStack {
            ForEach([ProductPhoto.front, .label, .date], id: \.self) { kind in
                PhotoButton(multiple: false, add: { photos in if let photo = photos.first { take(kind, photo) } }) {
                    ProductPhotoLabel(kind: kind, taken: has(kind))
                }
                .buttonStyle(.bordered).buttonBorderShape(.roundedRectangle(radius: 12))
            }
        }
        #endif
    }
}

// MARK: adding

/// Adds food: found by its words or barcode, or an unknown product by photos of its package.
struct StockAddView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let places: [StockPlace]
    @State private var food: FoodSummary?
    @State private var name = ""
    @State private var photos: [ProductPhoto: Data] = [:]
    @State private var unit = StockUnit.package
    @State private var amount: Double? = 1
    @State private var size: Double?
    @State private var level = StapleLevel.have
    @State private var place: String?
    @State private var until: String?
    @State private var kind = StockDateKind.bestBefore
    @State private var searching = false

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    Button { searching = true } label: {
                        if let food { FoodRow(food: food) } else { Label("Pick the food", systemImage: "magnifyingglass") }
                    }
                    if food == nil {
                        TextField("Or only a name", text: $name)
                        ProductPhotoRow(has: { photos[$0] != nil }) { photos[$0] = $1 }
                    }
                } footer: {
                    if food == nil {
                        Text("Not in any database? Photos of its front, nutrition table and date are read by the language model; you confirm what it reads.")
                    }
                }
                Section {
                    Picker("Amount", selection: $unit) {
                        Text("Packages").tag(StockUnit.package)
                        Text("By weight").tag(StockUnit.grams)
                        Text("Pieces").tag(StockUnit.piece)
                        Text("Staple, without an amount").tag(StockUnit.staple)
                    }
                    if unit == .staple {
                        LevelPicker(level: $level)
                    } else {
                        NumberField(title: "How many", value: $amount, unit: unit == .grams ? "g" : nil)
                        if unit != .grams { NumberField(title: "Size of one", value: $size, unit: food?.baseUnit ?? "g") }
                    }
                }
                Section {
                    PlacePicker(places: places, place: $place, waiting: true)
                    StockDateFields(until: $until, kind: $kind)
                }
            }
            .navigationTitle("Add to the inventory")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { await save() }
                        .disabled(food == nil && name.trimmingCharacters(in: .whitespaces).isEmpty && photos.isEmpty
                                  || unit != .staple && (amount ?? 0) <= 0)
                }
            }
            .sheet(isPresented: $searching) {
                FoodSearchView(mode: .choose(title: "Pick the food") { food in
                    self.food = food
                    Task { await remember(food) }
                })
            }
        }
    }

    /// As it was kept the last time: its place, its unit and the size of its package.
    private func remember(_ food: FoodSummary) async {
        guard let remembered = try? await model.api.stock(food: food.id).remembered else { return }
        if let unit = remembered.unit { self.unit = unit }
        size = remembered.size ?? food.portion(food.defaultPortion)?.grams
        if let place = remembered.place, places.contains(where: { $0.id == place && !$0.waiting }) { self.place = place }
    }

    private func save() async {
        let typed = name.trimmingCharacters(in: .whitespaces)
        let staple = unit == .staple
        let input = StockInput(food: food?.id, name: food == nil && !typed.isEmpty ? typed : nil, unit: unit, amount: staple ? nil : amount,
                               size: staple || unit == .grams ? nil : size, level: staple ? level : nil,
                               place: place, until: until, dateKind: until == nil ? nil : kind)
        if await model.attempt({
            let item = try await model.api.addStock(input)
            for (kind, photo) in photos.sorted(by: { $0.key.rawValue < $1.key.rawValue }) where food == nil {
                _ = try await model.api.setStockPhoto(item.id, kind, photo: photo)
            }
        }) {
            model.inventoryChanged()
            dismiss()
        }
    }
}

struct LevelPicker: View {
    @Binding var level: StapleLevel

    var body: some View {
        Picker("How much is left", selection: $level) {
            ForEach([StapleLevel.have, .low, .out], id: \.self) { Text(StockText.level($0)).tag($0) }
        }
        .pickerStyle(.segmented)
    }
}

// MARK: one lot

/// A lot of food: what is left, its date and place, what can be done with it, and what happened to it.
struct StockItemView: View {
    enum Action: String, Identifiable {
        case take, discard, move
        var id: String { rawValue }
    }

    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let id: String
    let places: [StockPlace]
    @State private var item: StockItem?
    @State private var moves: [StockMove] = []
    @State private var action: Action?
    @State private var estimating = false
    @State private var editing = false
    @State private var confirming = false
    @State private var picking = false
    @State private var removing = false

    var body: some View {
        Form {
            if let item {
                Section {
                    HStack {
                        StockThumbnail(item: item, size: 64)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(StockText.name(item)).font(.headline)
                            if let brand = item.food?.brand { Text(brand).font(.caption).foregroundStyle(.secondary) }
                            Text(StockText.amount(item) + " · " + StockText.place(places.first { $0.id == item.place })).font(.callout)
                            StockDateTag(item: item)
                            if let opened = item.openedOn { Text("opened \(StockText.day(opened))").font(.caption).foregroundStyle(.secondary) }
                            if let price = StockText.price(item) { Text(price).font(.caption).foregroundStyle(.secondary) }
                            if let frozen = item.frozenOn { Text("frozen \(StockText.day(frozen))").font(.caption).foregroundStyle(.secondary) }
                            ReservedLines(item: item)
                        }
                    }
                    if let note = item.estimateNote, item.dateKind == .estimated {
                        Text(note).font(.footnote).foregroundStyle(.secondary)
                    }
                    if let note = item.note, !note.isEmpty { Text(note).font(.footnote) }
                    if item.unit == .staple {
                        LevelPicker(level: Binding(get: { item.level ?? .have }, set: { level in
                            Task { await change { try await model.api.changeStock(id, StockChange(level: level)) } }
                        }))
                    }
                    if let food = item.food { NavigationLink("The food") { FoodDetailView(id: food.id) } }
                }
                if item.food == nil { unknown(item) }
                if item.thrownAway == true || item.usedUp {
                    Section {
                        if item.thrownAway == true || moves.first?.ranOut == true {
                            AsyncButton("Undo") { await change { try await model.api.stock(id, .restore) } }
                        }
                        if item.usedUp, item.thrownAway != true {
                            Button { editing = true } label: { Label("Change", systemImage: "pencil") }
                        }
                    }
                } else {
                    Section {
                        if item.unit == .package {
                            if item.openedOn == nil {
                                AsyncButton { await change { try await model.api.openStock(id) } } label: { Label("Open a package", systemImage: "shippingbox") }
                            } else {
                                AsyncButton { await change { try await model.api.stock(id, .close) } } label: { Label("Not opened after all", systemImage: "arrow.uturn.backward") }
                            }
                        }
                        if item.unit != .staple {
                            Button { action = .take } label: { Label("Take some", systemImage: "minus.circle") }
                        }
                        Button { action = .move } label: { Label("Move", systemImage: "arrow.right.square") }
                        if item.food != nil || item.name != nil {
                            Button { estimating = true } label: { Label("Estimate with AI", systemImage: "sparkles") }
                        }
                        Button { editing = true } label: { Label("Change", systemImage: "pencil") }
                        if item.unit != .staple {
                            AsyncButton { await change { try await model.api.stock(id, .ranout) } } label: { Label("Ran out", systemImage: "cart.badge.minus") }
                            Button(role: .destructive) { action = .discard } label: { Label("Throw away", systemImage: "trash") }
                        }
                    }
                }
                if !moves.isEmpty {
                    Section("What happened to it") {
                        ForEach(Array(moves.enumerated()), id: \.offset) { _, move in
                            LabeledContent {
                                if move.amount != 0 { Text((move.amount > 0 ? "+" : "−") + StockText.count(abs(move.amount), item.unit)).monospacedDigit() }
                            } label: {
                                Text(move.ranOut == true ? "Ran out" : Self.title(move.kind))
                                Text(verbatim: [StockText.day(move.day), move.recipe].compactMap { $0 }.joined(separator: " · "))
                            }
                        }
                    }
                }
                Section {
                    Button("Delete", role: .destructive) { removing = true }
                }
            }
        }
        .navigationTitle(item.map(StockText.name) ?? "")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
        .refreshable { await load() }
        .task(id: item?.reading) {
            // the photos are being read: looked at again until the draft is there
            while item?.reading == .waiting || item?.reading == .running, !Task.isCancelled {
                try? await Task.sleep(for: .seconds(2))
                item = (try? await model.api.stockItem(id)) ?? item
            }
        }
        .confirmationDialog("Remove it from the inventory? This is for what was added by mistake.", isPresented: $removing, titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                Task {
                    if await model.attempt({ try await model.api.removeStock(id) }) {
                        model.inventoryChanged()
                        dismiss()
                    }
                }
            }
        }
        .sheet(item: $action) { action in
            if let item { StockActionSheet(item: item, action: action, places: places) { changed($0) } }
        }
        .sheet(isPresented: $estimating) { KeepingView(id: id) { changed($0) } }
        .sheet(isPresented: $editing) { if let item { StockEditView(item: item) { changed($0) } } }
        .sheet(isPresented: $confirming) { if let item { ProductConfirmView(item: item) { changed($0) } } }
        .sheet(isPresented: $picking) {
            FoodSearchView(mode: .choose(title: "Pick the food") { food in
                Task { await change { try await model.api.changeStock(id, StockChange(food: food.id)) } }
            })
        }
    }

    /// An unknown product: its photos, what was read from them, or the food picked by hand.
    @ViewBuilder private func unknown(_ item: StockItem) -> some View {
        Section {
            if let photos = item.photos, !photos.isEmpty {
                HStack { ForEach(photos, id: \.self) { ZoomablePhoto(source: .stock(item.id, $0), size: 72) } }
            }
            ProductPhotoRow(has: { item.photos?.contains($0) == true }) { kind, photo in
                model.forgetPhoto(stock: item.id, kind)
                Task { await change { try await model.api.setStockPhoto(id, kind, photo: photo) } }
            }
            ProductReadingRow(item: item, confirm: { confirming = true }) { changed($0) }
            Button { picking = true } label: { Label("Pick the food", systemImage: "magnifyingglass") }
            if item.barcode != nil {
                AsyncButton { await change { try await model.api.stock(id, .lookup) } } label: { Label("Look up again", systemImage: "barcode") }
            }
        } header: {
            Text("Unknown product")
        }
    }

    static func title(_ kind: StockMoveKind) -> LocalizedStringKey {
        switch kind {
        case .bought: "Added"
        case .eaten: "Eaten"
        case .thrownAway: "Thrown away"
        case .opened: "Opened"
        case .moved: "Moved"
        case .cooked: "Cooked"
        default: "Corrected"
        }
    }

    private func change(_ work: () async throws -> StockItem) async {
        do { changed(try await work()) } catch { model.report(error) }
    }

    private func changed(_ now: StockItem) {
        model.inventoryChanged()
        // a part of it moved, or a package of several was opened: the answer is a lot of its own, this one has the rest
        if now.id == id { item = now }
        Task { await load() }
    }

    private func load() async {
        do {
            item = try await model.api.stockItem(id)
            moves = (try? await model.api.stockMoves(id)) ?? []
        } catch let error as ServerError where error.status == 404 {
            dismiss()
        } catch {
            model.report(error)
        }
    }
}

/// What came of the photos of an unknown product: read now, being read, a draft to confirm, or an error.
struct ProductReadingRow: View {
    @Environment(AppModel.self) private var model
    let item: StockItem
    let confirm: () -> Void
    let changed: (StockItem) -> Void

    var body: some View {
        if item.draft != nil {
            Button(action: confirm) { Label("Check and confirm", systemImage: "checkmark.seal") }
        } else if item.reading == .waiting || item.reading == .running {
            HStack { ProgressView(); Text("The photos are being read…").foregroundStyle(.secondary) }
        } else if item.photos?.isEmpty == false {
            if let error = item.readingError { Text(error).font(.footnote).foregroundStyle(.red) }
            AsyncButton {
                do { changed(try await model.api.stock(item.id, .read)) } catch { model.report(error) }
            } label: { Label("Read the photos", systemImage: "sparkles") }
        }
    }
}

/// How much of a lot is taken or thrown away, or where it goes.
struct StockActionSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let item: StockItem
    let action: StockItemView.Action
    let places: [StockPlace]
    let done: (StockItem) -> Void
    @State private var amount: Double?
    @State private var place: String?
    @State private var frozen = false

    init(item: StockItem, action: StockItemView.Action, places: [StockPlace], done: @escaping (StockItem) -> Void) {
        self.item = item
        self.action = action
        self.places = places
        self.done = done
        _amount = State(initialValue: action == .take ? min(1, item.left) : item.left)
    }

    var body: some View {
        NomdNavigation {
            Form {
                if action == .move {
                    PlacePicker(places: places.filter { $0.id != item.place }, place: $place)
                    if places.first(where: { $0.id == place })?.kind == .freezer { Toggle("I am freezing it", isOn: $frozen) }
                }
                if item.unit != .staple {
                    NumberField(title: "How many", value: $amount, unit: item.unit == .grams ? "g" : nil)
                    if let size = item.size, let amount, item.unit == .package {
                        ValueRow(title: "Together", value: StockText.measure(amount * size, item.food))
                    }
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton(title) {
                        do {
                            done(try await run())
                            dismiss()
                        } catch {
                            model.report(error)
                        }
                    }
                    .disabled(action == .move ? place == nil : (amount ?? 0) <= 0)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private var title: LocalizedStringKey {
        switch action {
        case .take: "Take some"
        case .discard: "Throw away"
        case .move: "Move"
        }
    }

    private func run() async throws -> StockItem {
        let part = amount.flatMap { $0 < item.left - 0.004 ? $0 : nil }
        switch action {
        case .take: return try await model.api.stock(item.id, .take, amount: amount)
        case .discard: return try await model.api.stock(item.id, .discard, amount: part)
        case .move: return try await model.api.moveStock(item.id, StockPut(place: place ?? "", amount: part, frozen: frozen ? true : nil))
        }
    }
}

/// Corrects a lot: what is left, its package, its date, a note.
struct StockEditView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let item: StockItem
    let done: (StockItem) -> Void
    @State private var unit: StockUnit
    @State private var left: Double?
    @State private var size: Double?
    @State private var until: String?
    @State private var kind: StockDateKind
    @State private var openDays: Double?
    @State private var note: String

    init(item: StockItem, done: @escaping (StockItem) -> Void) {
        self.item = item
        self.done = done
        _unit = State(initialValue: item.unit)
        _left = State(initialValue: item.unit == .staple ? 1 : item.left)
        _size = State(initialValue: item.size)
        _until = State(initialValue: item.printed)
        _kind = State(initialValue: item.printedKind == .useBy ? .useBy : .bestBefore)
        _openDays = State(initialValue: item.openDays.map(Double.init))
        _note = State(initialValue: item.note ?? "")
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    Picker("Amount", selection: $unit) {
                        Text("Packages").tag(StockUnit.package)
                        Text("By weight").tag(StockUnit.grams)
                        Text("Pieces").tag(StockUnit.piece)
                        Text("Staple, without an amount").tag(StockUnit.staple)
                    }
                    if unit != .staple {
                        NumberField(title: "How much is left", value: $left, unit: unit == .grams ? "g" : nil)
                        if unit != .grams { NumberField(title: "Size of one", value: $size, unit: item.food?.baseUnit ?? "g") }
                    }
                }
                Section {
                    StockDateFields(until: $until, kind: $kind)
                    NumberField(title: "Days it keeps once opened", value: $openDays)
                }
                Section { TextField("Note", text: $note, axis: .vertical) }
            }
            .navigationTitle("Change")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") {
                        do {
                            done(try await model.api.changeStock(item.id, change))
                            dismiss()
                        } catch {
                            model.report(error)
                        }
                    }
                }
            }
        }
    }

    /// Only what was changed: an estimate stays one while its day is left alone.
    private var change: StockChange {
        var change = StockChange(note: note)
        if unit != item.unit { change.unit = unit }
        if unit != .staple {
            if left != item.left || unit != item.unit { change.left = left }
            if unit != .grams, size != item.size { change.size = size }
        }
        if until == nil, item.printed != nil { change.noDate = true }
        if let until, until != item.printed || item.printedKind != .estimated && kind != item.printedKind {
            change.until = until
            change.dateKind = kind
        }
        if let openDays, Int(openDays) != item.openDays { change.openDays = Int(openDays) }
        return change
    }
}

/// How long a lot keeps where it is, estimated by the language model; the user may add what it can't know.
struct KeepingView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let id: String
    let changed: (StockItem) -> Void
    @State private var conversation = Conversation()
    @State private var asked = false
    @State private var opening = false

    var body: some View {
        NomdNavigation {
            ChatPanel(conversation: conversation, placeholder: "What it is and how it is kept", photos: false, send: send) {
                if opening { HStack { ProgressView(); Text("Thinking…").foregroundStyle(.secondary) } }
            }
            .navigationTitle("Estimate with AI")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
            .task {
                guard !asked else { return }
                asked = true
                opening = true
                await send(String(localized: "How long does it keep?"), [], [])
                opening = false
            }
        }
    }

    private func send(_ text: String, _ photos: [Data], _ documents: [DocumentInput]) async {
        conversation.user(text, [], [])
        do {
            let answer = try await model.api.estimateStock(id, conversation.messages)
            conversation.assistant(answer.text)
            changed(answer.item)
        } catch {
            conversation.messages.removeLast()
            model.report(error)
        }
    }
}

/// What was read from the photos of an unknown product: checked, corrected and confirmed by the user.
struct ProductConfirmView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let item: StockItem
    let done: (StockItem) -> Void
    @State private var name: String
    @State private var brand: String
    @State private var size: Double?
    @State private var until: String?
    @State private var kind = StockDateKind.bestBefore

    init(item: StockItem, done: @escaping (StockItem) -> Void) {
        self.item = item
        self.done = done
        let draft = item.draft
        _name = State(initialValue: draft?.food?.name ?? draft?.name ?? item.name ?? "")
        _brand = State(initialValue: draft?.food?.brand ?? draft?.brand ?? "")
        _size = State(initialValue: draft?.size ?? item.size)
        _until = State(initialValue: draft?.until ?? item.until)
        _kind = State(initialValue: draft?.dateKind ?? .bestBefore)
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    HStack { ForEach(item.photos ?? [], id: \.self) { ZoomablePhoto(source: .stock(item.id, $0), size: 72) } }
                    if item.draft?.food != nil {
                        Text(name).font(.headline)
                    } else {
                        TextField("Name", text: $name)
                        TextField("Brand", text: $brand)
                    }
                    NumberField(title: "Size of one", value: $size, unit: "g")
                    Toggle("Date", isOn: Binding(get: { until != nil }, set: { until = $0 ? Days.local(Date()) : nil }))
                    if let day = until {
                        DatePicker(StockText.kind(kind), selection: Binding(get: { Days.picker(day) }, set: { until = Days.local($0) }), displayedComponents: .date)
                    }
                } footer: {
                    Text(item.draft?.hasFood == false
                         ? "Only a name could be read. A photo of the nutrition table gives the values."
                         : "Read from the photos. Check it: the food is saved when you confirm.")
                }
                if let values = item.draft?.values, !values.isEmpty {
                    Section("Per 100 g") {
                        ForEach(values, id: \.code) { ValueRow(title: model.nutrientName($0.code), value: model.nutrientValue($0.code, $0.value)) }
                    }
                }
                if let text = item.draft?.text { Section { Text(text).font(.footnote).foregroundStyle(.secondary) } }
                Section {
                    AsyncButton { await run { try await model.api.stock(item.id, .drop) } } label: {
                        Text("Discard what was read").foregroundStyle(.red)
                    }
                }
            }
            .navigationTitle("Check and confirm")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Confirm") {
                        await run {
                            try await model.api.confirmStock(item.id, ProductConfirm(name: name, brand: brand.isEmpty ? nil : brand, size: size, until: until))
                        }
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }

    private func run(_ work: () async throws -> StockItem) async {
        do {
            done(try await work())
            dismiss()
        } catch {
            model.report(error)
        }
    }
}

// MARK: putting away

/// What was bought and waits: each food gets its place and its date, typed or read from photos of the packages.
struct PutAwayView: View {
    /// What the user chose for a waiting lot.
    struct Choice: Equatable {
        var place: String?
        var until: String?
        var kind = StockDateKind.bestBefore
        var amount: Double?
        var frozen = false
        /// Dates read for further packages of it, taken one after the other.
        var more: [DateRead] = []
    }

    @Environment(AppModel.self) private var model
    @State private var inventory: Inventory?
    @State private var choices: [String: Choice] = [:]
    @State private var reading = false
    @State private var told: String?
    @State private var confirming: StockItem?

    var body: some View {
        List {
            if let inventory {
                Section {
                    #if canImport(UIKit)
                    if reading {
                        HStack { ProgressView(); Text("Reading the dates…").foregroundStyle(.secondary) }
                    } else {
                        PhotoButton(add: { photos in Task { await read(photos) } }) { Label("Read dates from photos", systemImage: "camera.viewfinder") }
                    }
                    #endif
                    if let told { Text(told).font(.footnote).foregroundStyle(.secondary) }
                    if inventory.waiting.contains(where: { choices[$0.id]?.place != nil }) {
                        AsyncButton { await putAll() } label: { Label("Put away all with a place", systemImage: "tray.full") }
                    }
                }
                if inventory.waiting.isEmpty { Text("Everything is put away.").foregroundStyle(.secondary) }
                ForEach(inventory.waiting, id: \.id) { item in
                    Section { row(item, inventory.places) }
                }
            }
        }
        .navigationTitle("To put away")
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { await load() }
        .task(id: model.inventoryVersion) { await load() }
        .task(id: busy) {
            // photos of unknown products are being read
            while busy, !Task.isCancelled {
                try? await Task.sleep(for: .seconds(3))
                await load()
            }
        }
        .sheet(item: $confirming) { item in ProductConfirmView(item: item) { _ in model.inventoryChanged() } }
    }

    private var busy: Bool { inventory?.waiting.contains { $0.reading == .waiting || $0.reading == .running } == true }

    @ViewBuilder private func row(_ item: StockItem, _ places: [StockPlace]) -> some View {
        let choice = Binding(get: { choices[item.id] ?? Choice() }, set: { choices[item.id] = $0 })
        NavigationLink { StockItemView(id: item.id, places: places) } label: {
            VStack(alignment: .leading, spacing: 4) {
                StockRow(item: item)
                if item.coldPlace == .fridge { Label("Belongs in the fridge", systemImage: "refrigerator").font(.caption).foregroundStyle(.blue) }
                if item.coldPlace == .freezer { Label("Belongs in the freezer", systemImage: "snowflake").font(.caption).foregroundStyle(.blue) }
            }
        }
        if item.food == nil { ProductReadingRow(item: item, confirm: { confirming = item }) { _ in model.inventoryChanged() } }
        PlacePicker(places: places, place: choice.place)
        if places.first(where: { $0.id == choice.wrappedValue.place })?.kind == .freezer {
            Toggle("I am freezing it", isOn: choice.frozen)
        }
        StockDateFields(until: choice.until, kind: choice.kind)
        if item.unit != .staple, item.left > 1 {
            NumberField(title: "How many", value: Binding(get: { choice.wrappedValue.amount ?? item.left }, set: { choice.wrappedValue.amount = $0 }),
                        unit: item.unit == .grams ? "g" : nil)
        }
        AsyncButton {
            await model.attempt { try await put(item) }
            model.inventoryChanged()
        } label: { Label("Put away", systemImage: "checkmark.circle") }
            .disabled(choice.wrappedValue.place == nil)
    }

    private func put(_ item: StockItem) async throws {
        guard var choice = choices[item.id], let place = choice.place else { return }
        let part = choice.amount.flatMap { $0 > 0 && $0 < item.left - 0.004 ? $0 : nil }
        _ = try await model.api.putAway(item.id, StockPut(place: place, amount: part, until: choice.until,
                                                          dateKind: choice.until == nil ? nil : choice.kind, frozen: choice.frozen ? true : nil))
        if part == nil {
            choices[item.id] = nil
        } else {
            // the rest of it, with the next date read
            choice.amount = nil
            choice.until = nil
            if !choice.more.isEmpty { Self.use(choice.more.removeFirst(), &choice) }
            choices[item.id] = choice
        }
    }

    private func putAll() async {
        await model.attempt {
            for item in inventory?.waiting ?? [] where choices[item.id]?.place != nil && choices[item.id]?.more.isEmpty == true {
                try await put(item)
            }
        }
        model.inventoryChanged()
    }

    private static func use(_ read: DateRead, _ choice: inout Choice) {
        choice.until = read.until
        choice.kind = read.kind == .useBy ? .useBy : .bestBefore
        choice.amount = read.packages.map(Double.init)
    }

    private func read(_ photos: [Data]) async {
        reading = true
        defer { reading = false }
        do {
            let answer = try await model.api.readDates(DatesRequest(photos: photos))
            told = answer.dates.isEmpty ? answer.text : String(localized: "Dates read: \(answer.dates.count). Check them, then put the food away.")
            var seen: Set<String> = []
            for read in answer.dates {
                var choice = choices[read.item] ?? Choice()
                if seen.insert(read.item).inserted {
                    choice.more = []
                    Self.use(read, &choice)
                } else {
                    choice.more.append(read)
                }
                choices[read.item] = choice
                if let days = read.openDays { _ = try await model.api.changeStock(read.item, StockChange(openDays: days)) }
            }
        } catch {
            model.report(error)
        }
    }

    private func load() async {
        do {
            let read = try await model.api.inventory()
            for item in read.waiting {
                var choice = choices[item.id] ?? Choice(place: item.proposedPlace)
                // dated since: a product confirmed
                if choice.until == nil, let until = item.printed {
                    choice.until = until
                    choice.kind = item.printedKind == .useBy ? .useBy : .bestBefore
                }
                choices[item.id] = choice
            }
            inventory = read
            model.inventoryRead(read)
        } catch {
            model.report(error)
        }
    }
}

extension StockItem: @retroactive Identifiable {}

// MARK: places and settings

/// The places at home: named, of a kind, in the user's order.
struct StockPlacesView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var places: [StockPlace] = []
    @State private var editing: StockPlace?
    @State private var adding = false

    var body: some View {
        NomdNavigation {
            List {
                Section {
                    ForEach(places, id: \.id) { place in
                        Button { editing = place } label: {
                            LabeledContent(StockText.place(place), value: StockText.kind(place.kind))
                        }
                        .foregroundStyle(.primary)
                    }
                    .onDelete { offsets in
                        let gone = offsets.map { places[$0].id }
                        Task {
                            for id in gone { await model.attempt { try await model.api.removePlace(id) } }
                            await load()
                        }
                    }
                    .onMove { from, to in
                        places.move(fromOffsets: from, toOffset: to)
                        let order = places.map(\.id)
                        Task { await model.attempt { _ = try await model.api.arrangePlaces(order) } }
                    }
                    Button { adding = true } label: { Label("New place", systemImage: "plus") }
                } footer: {
                    Text("Removing a place puts what is there back to be put away.")
                }
            }
            .navigationTitle("Places")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                #if os(iOS)
                ToolbarItem(placement: .primaryAction) { EditButton() }
                #endif
            }
            .task { await load() }
            .sheet(isPresented: $adding) { PlaceEditView(place: nil) { await load() } }
            .sheet(item: $editing) { place in PlaceEditView(place: place) { await load() } }
        }
    }

    private func load() async {
        do {
            places = try await model.api.inventory().places.filter { !$0.waiting }
        } catch {
            model.report(error)
        }
    }
}

extension StockPlace: @retroactive Identifiable {}

private struct PlaceEditView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let place: StockPlace?
    let saved: () async -> Void
    @State private var name: String
    @State private var kind: StoragePlace

    init(place: StockPlace?, saved: @escaping () async -> Void) {
        self.place = place
        self.saved = saved
        _name = State(initialValue: place?.name ?? "")
        _kind = State(initialValue: place?.kind ?? .room)
    }

    var body: some View {
        NomdNavigation {
            Form {
                TextField("Name", text: $name)
                Picker("Kept in", selection: $kind) {
                    ForEach([StoragePlace.fridge, .freezer, .room], id: \.self) { Text(StockText.kind($0)).tag($0) }
                }
            }
            .navigationTitle(place == nil ? "New place" : "Place")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") {
                        if await model.attempt({ _ = try await model.api.savePlace(place?.id, StockPlaceInput(name: name, kind: kind)) }) {
                            await saved()
                            dismiss()
                        }
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

/// How early the inventory warns, whether photos are read by themselves, and the reminders on this phone.
struct StockSettingsView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var settings: StockSettings?

    var body: some View {
        NomdNavigation {
            Form {
                if let settings {
                    Section {
                        Stepper(value: Binding(get: { settings.warnDays ?? 3 }, set: { save(StockSettings(warnDays: $0)) }), in: 0...60) {
                            LabeledContent("Warn so many days ahead", value: "\(settings.warnDays ?? 3)")
                        }
                    }
                    Section {
                        Toggle("Read photos of unknown products by itself",
                               isOn: Binding(get: { settings.readPhotos ?? true }, set: { save(StockSettings(readPhotos: $0)) }))
                    } footer: {
                        Text("The language model reads the photos as they arrive; what it reads is a draft until you confirm it. Off: a button has them read.")
                    }
                }
                Section {
                    Toggle("Reminders on this phone", isOn: Binding(get: { model.reminders.on }, set: { on in Task { await model.reminders.turn(on) } }))
                    if model.reminders.denied {
                        Text("Notifications of nomd are off in the system's settings.").font(.footnote).foregroundStyle(.red)
                    }
                } footer: {
                    Text("A notification when a date comes near, and when chilled food still waits to be put away after two hours.")
                }
            }
            .navigationTitle("Inventory settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
            .task { await model.attempt { settings = try await model.api.inventory().settings } }
        }
    }

    private func save(_ change: StockSettings) {
        if let days = change.warnDays { settings?.warnDays = days }
        if let read = change.readPhotos { settings?.readPhotos = read }
        Task { await model.attempt { settings = try await model.api.saveStockSettings(change) } }
    }
}
