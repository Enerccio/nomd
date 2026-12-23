import NomdClient
import NomdProtocol
import SwiftUI

// MARK: supplement stacks

/// The user's supplement stacks: what is taken together, on which days, at what time.
struct StacksView: View {
    @Environment(AppModel.self) private var model
    @State private var stacks: [Stack] = []
    @State private var editing: Stack?
    @State private var creating = false

    var body: some View {
        List {
            ForEach(stacks) { stack in
                Button { editing = stack } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(stack.name).foregroundStyle(.primary)
                        Text(stack.items.map(\.food.name).joined(separator: ", ")).font(.caption).foregroundStyle(.secondary).lineLimit(2)
                        Text(days(stack) + (stack.time.map { " · " + $0 } ?? "") + (stack.autoLog ? " · " + String(localized: "logs itself") : ""))
                            .font(.caption2).foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            .onDelete { offsets in
                let removed = offsets.map { stacks[$0] }
                Task {
                    for stack in removed { await model.attempt { try await model.api.removeStack(stack.id) } }
                    await load()
                }
            }
            if stacks.isEmpty {
                Text("No stacks. A stack is supplements taken together: tick it in the diary, or have it log itself.")
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Supplements")
        .toolbar {
            ToolbarItem(placement: .primaryAction) { Button { creating = true } label: { Image(systemName: "plus") } }
        }
        .task { await load() }
        .refreshable { await load() }
        .sheet(item: $editing, onDismiss: { Task { await load() } }) { StackEditorView(stack: $0) }
        .sheet(isPresented: $creating, onDismiss: { Task { await load() } }) { StackEditorView(stack: nil) }
    }

    private func days(_ stack: Stack) -> String {
        stack.days.count == 7 || stack.days.isEmpty ? String(localized: "Every day") : stack.days.map(Days.weekdayShort).joined(separator: " ")
    }

    private func load() async {
        do { stacks = try await model.api.stacks() } catch { model.report(error) }
    }
}

private struct StackItemEdit: Identifiable {
    let id = UUID()
    var food: FoodSummary
    var amount: Double
    var portion: String?
}

struct StackEditorView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let stack: Stack?
    @State private var name: String
    @State private var items: [StackItemEdit]
    @State private var days: Set<String>
    @State private var time: String
    @State private var autoLog: Bool
    @State private var from: Date?
    @State private var to: Date?
    @State private var adding = false

    init(stack: Stack?) {
        self.stack = stack
        _name = State(initialValue: stack?.name ?? "")
        _items = State(initialValue: (stack?.items ?? []).map { StackItemEdit(food: $0.food, amount: $0.amount, portion: $0.portion) })
        _days = State(initialValue: Set(stack?.days ?? Days.weekdays))
        _time = State(initialValue: stack?.time ?? "")
        _autoLog = State(initialValue: stack?.autoLog ?? false)
        _from = State(initialValue: stack?.activeFrom.map(Days.picker))
        _to = State(initialValue: stack?.activeTo.map(Days.picker))
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section { TextField("Name (Morning, Evening…)", text: $name) }
                Section("Supplements") {
                    ForEach(items) { item in
                        HStack {
                            Text(item.food.name)
                            Spacer()
                            Text(Format.number(item.amount) + " " + (item.food.portion(item.portion)?.name ?? item.food.baseUnit))
                                .foregroundStyle(.secondary)
                        }
                    }
                    .onDelete { items.remove(atOffsets: $0) }
                    Button { adding = true } label: { Label("Add", systemImage: "plus") }
                }
                Section("When") {
                    HStack(spacing: 4) {
                        ForEach(Days.weekdays, id: \.self) { day in
                            let on = days.contains(day)
                            Button {
                                if on { days.remove(day) } else { days.insert(day) }
                            } label: {
                                Text(Days.weekdayShort(day))
                                    .font(.caption.weight(on ? .semibold : .regular))
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.7)
                                    .frame(maxWidth: .infinity, minHeight: 32)
                                    .foregroundStyle(on ? Color.white : Color.primary)
                                    .background(on ? Color.accentColor : Color.secondary.opacity(0.15), in: Capsule())
                            }
                            .buttonStyle(.plain)
                            .accessibilityAddTraits(on ? .isSelected : [])
                        }
                    }
                    TimeField(time: $time)
                    Toggle("Logs itself", isOn: $autoLog)
                    OptionalDateRow(title: "Active from", date: $from)
                    OptionalDateRow(title: "Active to", date: $to)
                }
            }
            .navigationTitle(stack == nil ? "New stack" : "Stack")
            .navigationBarTitleDisplayMode(.inline)
            .keepsDraft(draftKey, title: name, value: draft) { draft in
                name = draft.name
                items = draft.items.map { StackItemEdit(food: $0.food, amount: $0.amount, portion: $0.portion) }
                days = draft.days
                time = draft.time
                autoLog = draft.autoLog
                from = draft.from
                to = draft.to
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { await save() }.disabled(name.isEmpty || items.isEmpty || days.isEmpty)
                }
            }
            .sheet(isPresented: $adding) {
                FoodSearchView(mode: .pick(title: "Supplement") { food, amount, portion in
                    items.append(StackItemEdit(food: food, amount: amount, portion: portion))
                })
            }
        }
    }

    /// The fields kept while they are not saved.
    private struct Draft: Codable, Equatable {
        struct Item: Codable, Equatable {
            var food: FoodSummary
            var amount: Double
            var portion: String?
        }
        var name: String
        var items: [Item]
        var days: Set<String>
        var time: String
        var autoLog: Bool
        var from: Date?
        var to: Date?
    }

    private var draftKey: String { "stack." + (stack?.id ?? "new") }

    private var draft: Draft {
        Draft(name: name, items: items.map { Draft.Item(food: $0.food, amount: $0.amount, portion: $0.portion) }, days: days,
              time: time, autoLog: autoLog, from: from, to: to)
    }

    private func save() async {
        let input = StackInput(name: name, items: items.map { StackItemInput(food: $0.food.id, amount: $0.amount, portion: $0.portion) },
                               days: Days.weekdays.filter(days.contains), time: time, autoLog: autoLog,
                               activeFrom: from.map(Days.local) ?? "", activeTo: to.map(Days.local) ?? "")
        let ok = await model.attempt {
            if let stack {
                _ = try await model.api.changeStack(stack.id, input)
            } else {
                _ = try await model.api.createStack(input)
            }
        }
        if ok {
            Drafts.remove(draftKey)
            dismiss()
        }
    }
}

private struct OptionalDateRow: View {
    let title: LocalizedStringKey
    @Binding var date: Date?

    var body: some View {
        HStack {
            Toggle(title, isOn: Binding(get: { date != nil }, set: { date = $0 ? Date() : nil }))
            if date != nil {
                DatePicker("", selection: Binding(get: { date ?? Date() }, set: { date = $0 }), displayedComponents: .date).labelsHidden()
            }
        }
    }
}

// MARK: kitchenware

struct CookwareListView: View {
    @Environment(AppModel.self) private var model
    @State private var pieces: [Cookware] = []
    @State private var editing: Cookware?
    @State private var creating = false
    @State private var fromPhoto = false

    var body: some View {
        List {
            ForEach(pieces) { piece in
                Button { editing = piece } label: { CookwareRow(piece: piece) }.buttonStyle(.plain)
            }
            .onDelete { offsets in
                let removed = offsets.map { pieces[$0] }
                Task {
                    for piece in removed { await model.attempt { try await model.api.removeCookware(piece.id) } }
                    await load()
                }
            }
            if pieces.isEmpty {
                Text("Your pots, pans, bowls and boxes with their empty weights: a recipe can then be weighed in one.")
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Kitchenware")
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Menu {
                    Button { creating = true } label: { Label("New piece", systemImage: "plus") }
                    Button { fromPhoto = true } label: { Label("From a photo", systemImage: "camera") }
                } label: { Image(systemName: "plus") }
            }
        }
        .task { await load() }
        .refreshable { await load() }
        .sheet(item: $editing, onDismiss: { Task { await load() } }) { CookwareEditorView(piece: $0) }
        .sheet(isPresented: $creating, onDismiss: { Task { await load() } }) { CookwareEditorView(piece: nil) }
        .sheet(isPresented: $fromPhoto, onDismiss: { Task { await load() } }) { CookwareFromPhotoView() }
    }

    private func load() async {
        do { pieces = try await model.api.cookware() } catch { model.report(error) }
    }
}

struct CookwareRow: View {
    let piece: Cookware

    var body: some View {
        HStack {
            if piece.hasPhoto { ServerPhoto(source: .cookware(piece.id), size: 44) }
            VStack(alignment: .leading) {
                Text(piece.name)
                let weights = [piece.emptyWeight.map { String(localized: "empty \(Format.grams($0))") }, piece.lidWeight.map { String(localized: "lid \(Format.grams($0))") }]
                    .compactMap { $0 }
                if !weights.isEmpty {
                    Text(weights.joined(separator: " · ")).font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
    }
}

struct CookwareEditorView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let piece: Cookware?
    @State private var name: String
    @State private var empty: Double?
    @State private var lid: Double?
    /// The photos picked, added when it is saved.
    @State private var photo: [Data] = []
    /// The ids of the piece's photos it keeps (those taken off go when it is saved).
    @State private var kept: [String]

    /// The fields kept while they are not saved (new photos are not).
    private struct Draft: Codable, Equatable {
        var name: String
        var empty: Double?
        var lid: Double?
        var kept: [String]
    }

    private var draftKey: String { "cookware." + (piece?.id ?? "new") }

    init(piece: Cookware?) {
        self.piece = piece
        _name = State(initialValue: piece?.name ?? "")
        _empty = State(initialValue: piece?.emptyWeight)
        _lid = State(initialValue: piece?.lidWeight)
        _kept = State(initialValue: piece?.photos ?? [])
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    TextField("Name", text: $name)
                    NumberField(title: "Empty weight", value: $empty, unit: "g")
                    NumberField(title: "Lid weight", value: $lid, unit: "g")
                }
                #if canImport(UIKit)
                Section {
                    if let piece {
                        if piece.photos == nil, piece.hasPhoto {
                            // a server that knows one photo only
                            ZoomablePhoto(source: .cookware(piece.id), size: 88)
                        } else if !kept.isEmpty {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack {
                                    ForEach(kept, id: \.self) { id in
                                        ZoomablePhoto(source: .cookwarePhoto(piece.id, id), size: 88)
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
                    }
                    PhotoStrip(photos: $photo)
                    PhotoButton(add: { photo += $0 }) { Label("Add photos", systemImage: "camera") }
                } footer: {
                    Text("With the lid and without, say. The first is shown in lists.")
                }
                #endif
            }
            .navigationTitle(piece == nil ? "New piece" : "Piece")
            .navigationBarTitleDisplayMode(.inline)
            .keepsDraft(draftKey, title: name, value: Draft(name: name, empty: empty, lid: lid, kept: kept)) { draft in
                name = draft.name
                empty = draft.empty
                lid = draft.lid
                kept = draft.kept
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") {
                        let removed = (piece?.photos ?? []).filter { !kept.contains($0) }
                        let input = CookwareInput(name: name, emptyWeight: empty, lidWeight: lid,
                                                  photos: photo.isEmpty ? nil : photo,
                                                  removePhotos: removed.isEmpty ? nil : removed)
                        let ok = await model.attempt {
                            if let piece {
                                _ = try await model.api.changeCookware(piece.id, input)
                                model.forgetPhoto(cookware: piece.id)
                            } else {
                                _ = try await model.api.createCookware(input)
                            }
                        }
                        if ok {
                            Drafts.remove(draftKey)
                            dismiss()
                        }
                    }
                    .disabled(name.isEmpty)
                }
            }
        }
    }
}

/// A piece from photos of it on the scale (with the lid and without, say) and its weights in words; the model saves it
/// with the photos.
struct CookwareFromPhotoView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var photo: [Data] = []
    @State private var text = ""
    @State private var answer: CookwareAnswer?

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    #if canImport(UIKit)
                    PhotoStrip(photos: $photo)
                    PhotoButton(add: { photo += $0 }) { Label("Photos of the empty piece", systemImage: "camera") }
                    #endif
                    TextField("Its weights (with the lid 1450 g, without 1120 g)", text: $text, axis: .vertical)
                } footer: {
                    Text("Best on the kitchen scale. Only weights the scale shows or you write are used.")
                }
                Section {
                    AsyncButton("Read the piece") {
                        guard !photo.isEmpty else { return }
                        await model.attempt {
                            answer = try await model.api.assistantCookware(CookwareRequest(text: text.isEmpty ? nil : text, photos: photo))
                        }
                    }
                    .disabled(photo.isEmpty)
                }
                if let answer {
                    Section {
                        MarkdownBlocks(text: answer.text)
                        ForEach(answer.saved) { CookwareRow(piece: $0) }
                    }
                }
            }
            .navigationTitle("From a photo")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
    }
}

// MARK: weighing

/// What the food in a pot weighs: the scale less the pot (and its lid).
struct WeighCalculator: View {
    @Environment(AppModel.self) private var model
    @Binding var result: Double?
    /// The piece, what the scale shows and whether the lid is on it, as they change.
    var reading: (String?, Double?, Bool) -> Void = { _, _, _ in }
    @State private var pieces: [Cookware] = []
    @State private var piece: String?
    @State private var scale: Double?
    @State private var withLid = false

    var body: some View {
        Section {
            Picker("Pot", selection: $piece) {
                Text("None").tag(String?.none)
                ForEach(pieces) { CookwareRow(piece: $0).tag(Optional($0.id)) }
            }
            .pickerStyle(.navigationLink)
            if let chosen, chosen.hasPhoto {
                // the pot's photo, large on a tap
                ZoomablePhoto(source: .cookware(chosen.id), size: 64)
            }
            NumberField(title: "The scale shows", value: $scale, unit: "g")
            if chosen?.lidWeight != nil {
                Toggle("With the lid", isOn: $withLid)
            }
            ValueRow(title: "The food weighs", value: Format.grams(result))
        } footer: {
            if pieces.isEmpty { Text("Add your pots in Kitchenware to weigh in them.") }
        }
        .task {
            pieces = (try? await model.api.cookware()) ?? []
        }
        .onChange(of: "\(piece ?? "")\(scale ?? -1)\(withLid)") { _, _ in compute() }
    }

    private var chosen: Cookware? { pieces.first { $0.id == piece } }

    private func compute() {
        guard let scale else { result = nil; reading(piece, nil, withLid); return }
        let empty = chosen?.emptyWeight ?? 0
        let lid = withLid ? chosen?.lidWeight ?? 0 : 0
        result = max(0, scale - empty - lid)
        reading(piece, scale, withLid)
    }
}

/// The calculator alone (More): what the food weighs, which can be set as what is left of a stored recipe (moved
/// into the piece weighed).
struct WeighView: View {
    @Environment(AppModel.self) private var model
    @State private var result: Double?
    @State private var piece: String?
    @State private var scale: Double?
    @State private var withLid = false
    @State private var stored: [Storage] = []
    @State private var recipe: String?
    @State private var done: String?

    var body: some View {
        Form {
            WeighCalculator(result: $result) { piece, scale, withLid in
                self.piece = piece
                self.scale = scale
                self.withLid = withLid
                done = nil
            }
            if !stored.isEmpty {
                Section {
                    Picker("What is left of", selection: $recipe) {
                        Text("None").tag(String?.none)
                        ForEach(stored, id: \.id) { Text($0.name).tag(Optional($0.food)) }
                    }
                    AsyncButton("Set what is left") { await setLeft() }
                        .disabled(recipe == nil || scale == nil)
                } footer: {
                    if let done { Text(done) } else {
                        Text("The stored recipe is now in the pot picked (none: no container) with this much left. Nothing is logged.")
                    }
                }
            }
        }
        .navigationTitle("Weighing")
        .task { stored = (try? await model.api.stored()) ?? [] }
    }

    private func setLeft() async {
        guard let recipe, let scale, let storage = stored.first(where: { $0.food == recipe }) else { return }
        do {
            _ = try await model.api.changeStorage(recipe, StorageInput(cookware: piece, place: storage.place,
                                                                       madeOn: storage.madeOn, keepForDays: storage.keepForDays))
            let now = try await model.api.weighStorage(recipe, StorageWeigh(scale: scale, withLid: withLid))
            done = now.statusText
            stored = (try? await model.api.stored()) ?? stored
        } catch {
            model.report(error)
        }
    }
}

/// The calculator for a recipe's final weight.
struct WeighSheet: View {
    @Environment(\.dismiss) private var dismiss
    let use: (Double) -> Void
    @State private var result: Double?

    var body: some View {
        NomdNavigation {
            Form { WeighCalculator(result: $result) }
                .navigationTitle("Weighed in a pot")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Use") { if let result { use(result) } }.disabled(result == nil)
                    }
                }
        }
    }
}
