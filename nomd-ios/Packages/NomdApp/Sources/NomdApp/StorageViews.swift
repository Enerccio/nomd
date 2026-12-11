import NomdClient
import NomdProtocol
import SwiftUI

// MARK: a recipe in storage

extension Storage {
    /// Where it is: the fridge or the freezer, and its container.
    var whereText: String {
        let place = switch self.place {
        case .fridge: String(localized: "Fridge")
        case .freezer: String(localized: "Freezer")
        case .room: String(localized: "Room temperature")
        default: String(localized: "Fridge")
        }
        return cookware.map { place + " · " + $0.name } ?? place
    }

    /// "640 g left · use by 7 Dec 2026", or that it is past its use-by day.
    var statusText: String {
        var parts: [String] = []
        if let remaining { parts.append(String(localized: "\(Format.grams(remaining)) left")) }
        if let useBy {
            let day = Days.date(useBy).map { $0.formatted(date: .abbreviated, time: .omitted) } ?? useBy
            parts.append(expired ? String(localized: "Past its use-by day (\(day))") : String(localized: "use by \(day)"))
        } else {
            parts.append(String(localized: "How long it keeps is not set"))
        }
        return parts.joined(separator: " · ")
    }
}

/// The storage of the user's recipe on its page: store it, or where it is, since when, how long it keeps and what is
/// left; weigh what is left, gauge the days with the assistant, eaten up or thrown away. Each change is saved at once.
struct StorageSection: View {
    @Environment(AppModel.self) private var model
    let recipe: String
    @Binding var storage: Storage?
    @State private var pieces: [Cookware] = []
    @State private var weighing = false
    @State private var gauging = false
    @State private var confirmThrow = false

    var body: some View {
        Section {
            if let storage {
                Text(storage.statusText)
                    .font(.callout)
                    .foregroundStyle(storage.expired ? .red : .secondary)
                    .fontWeight(storage.expired ? .semibold : .regular)
                    .modifier(presenting)
                Picker("Container", selection: Binding(get: { storage.cookware?.id }, set: { id in
                    change { $0.cookware = id }
                })) {
                    Text("No container").tag(String?.none)
                    ForEach(pieces) { CookwareRow(piece: $0).tag(Optional($0.id)) }
                }
                .pickerStyle(.navigationLink)
                Picker("Kept in", selection: Binding(get: { storage.place }, set: { place in change { $0.place = place } })) {
                    Text("Fridge").tag(StoragePlace.fridge)
                    Text("Freezer").tag(StoragePlace.freezer)
                    Text("Room temperature").tag(StoragePlace.room)
                }
                DatePicker("Made on", selection: Binding(get: { Days.date(storage.madeOn ?? "") ?? Date() }, set: { date in
                    change { $0.madeOn = Days.day(date) }
                }), displayedComponents: .date)
                Stepper(value: Binding(get: { storage.keepForDays ?? 0 }, set: { days in change { $0.keepForDays = days } }),
                        in: 0...730) {
                    LabeledContent("Keeps for", value: storage.keepForDays.map { String(localized: "\($0) days") }
                                   ?? String(localized: "Not set"))
                }
                if let note = storage.keepForNote { Text(note).font(.footnote).foregroundStyle(.secondary) }
                Button { gauging = true } label: { Label("Gauge with AI", systemImage: "sparkles") }
                Button { weighing = true } label: { Label("Weigh what is left", systemImage: "scalemass") }
                AsyncButton { await close("finished") } label: { Label("Eaten up", systemImage: "checkmark.circle") }
                Button(role: .destructive) { confirmThrow = true } label: { Label("Thrown away", systemImage: "trash") }
            } else {
                AsyncButton {
                    do {
                        storage = try await model.api.store(recipe)
                    } catch {
                        model.report(error)
                    }
                } label: {
                    Label("Store", systemImage: "archivebox")
                }
                .modifier(presenting)
            }
        } header: {
            Text("Storage")
        } footer: {
            if storage == nil {
                Text("Store it to follow what is left and how long it keeps. Logging it takes from what is left.")
            }
        }
    }

    /// The sheets, the dialog and the loading of the kitchenware, on one row: a modifier of a Form's section applies to
    /// each of its rows.
    private var presenting: Presenting {
        Presenting(recipe: recipe, storage: $storage, pieces: $pieces, weighing: $weighing, gauging: $gauging,
                   confirmThrow: $confirmThrow, close: close)
    }

    /// Saves the storage with the change: the container and the days as they are now unless changed.
    private func change(_ edit: (inout StorageInput) -> Void) {
        guard let storage else { return }
        var input = StorageInput(cookware: storage.cookware?.id, place: storage.place, madeOn: storage.madeOn,
                                 keepForDays: storage.keepForDays)
        edit(&input)
        Task {
            do {
                self.storage = try await model.api.changeStorage(recipe, input)
            } catch {
                model.report(error)
            }
        }
    }

    private func close(_ status: String) async {
        do {
            _ = try await model.api.closeStorage(recipe, status)
            storage = nil
        } catch {
            model.report(error)
        }
    }
}

private struct Presenting: ViewModifier {
    @Environment(AppModel.self) private var model
    let recipe: String
    @Binding var storage: Storage?
    @Binding var pieces: [Cookware]
    @Binding var weighing: Bool
    @Binding var gauging: Bool
    @Binding var confirmThrow: Bool
    let close: (String) async -> Void

    func body(content: Content) -> some View {
        content
            .task { pieces = (try? await model.api.cookware()) ?? [] }
            .sheet(isPresented: $weighing) {
                if let storage {
                    StorageWeighSheet(recipe: recipe, storage: storage) { self.storage = $0 }
                }
            }
            .sheet(isPresented: $gauging) {
                StorageGaugeView(recipe: recipe) { self.storage = $0 }
            }
            .confirmationDialog("Thrown away: it is no longer stored, and the diary's search leaves it out.",
                                isPresented: $confirmThrow, titleVisibility: .visible) {
                Button("Thrown away", role: .destructive) { Task { await close("discarded") } }
            }
    }
}

/// Weighs what is left of a stored recipe: the scale with its container (and lid), or the food alone.
struct StorageWeighSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let recipe: String
    let storage: Storage
    let weighed: (Storage) -> Void
    @State private var scale: Double?
    @State private var withLid = false

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    NumberField(title: storage.cookware == nil ? "What is left" : "The scale shows", value: $scale, unit: "g")
                    if storage.cookware?.lidWeight != nil {
                        Toggle("With the lid", isOn: $withLid)
                    }
                    if let net {
                        ValueRow(title: "The food weighs", value: Format.grams(net))
                    }
                } footer: {
                    if let piece = storage.cookware {
                        Text("Weigh it in \(piece.name): its weight is taken off.")
                    }
                }
            }
            .navigationTitle("Weigh what is left")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") {
                        guard let scale else { return }
                        do {
                            weighed(try await model.api.weighStorage(recipe, StorageWeigh(scale: scale, withLid: withLid)))
                            dismiss()
                        } catch {
                            model.report(error)
                        }
                    }
                    .disabled(scale == nil)
                }
            }
        }
    }

    private var net: Double? {
        guard let scale else { return nil }
        guard let piece = storage.cookware else { return max(0, scale) }
        return max(0, scale - (piece.emptyWeight ?? 0) - (withLid ? piece.lidWeight ?? 0 : 0))
    }
}

/// Gauges with the assistant how long a stored recipe keeps: it opens asking, the assistant may ask how it was cooked
/// and kept, and the user may say it went into the freezer. The assistant sets the days.
struct StorageGaugeView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let recipe: String
    let changed: (Storage) -> Void
    @State private var conversation = Conversation()
    @State private var asked = false
    /// The first question, asked on opening, is waiting for its answer.
    @State private var opening = false

    var body: some View {
        NomdNavigation {
            ChatPanel(conversation: conversation, placeholder: "How it was cooked and kept", photos: false, send: send) {
                if opening {
                    HStack { ProgressView(); Text("Thinking…").foregroundStyle(.secondary) }
                }
            }
            .navigationTitle("Gauge with AI")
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
            let answer = try await model.api.assistantStorage(StorageRequest(food: recipe, messages: conversation.messages))
            conversation.assistant(answer.text)
            changed(answer.storage)
        } catch {
            conversation.messages.removeLast()
            model.report(error)
        }
    }
}

/// The stored recipes: what is in the fridge and the freezer, the expired ones marked; a tap opens the recipe.
struct StoredFoodView: View {
    @Environment(AppModel.self) private var model
    @State private var stored: [Storage] = []
    @State private var loaded = false

    var body: some View {
        List {
            if loaded && stored.isEmpty {
                Text("Nothing is stored. Store a recipe on its page to see what is left and how long it keeps.")
                    .foregroundStyle(.secondary)
            }
            ForEach(stored, id: \.id) { storage in
                NavigationLink { FoodDetailView(id: storage.food) } label: {
                    HStack {
                        if storage.hasPhoto { ServerPhoto(source: .food(storage.food), size: 40) }
                        VStack(alignment: .leading, spacing: 2) {
                            Text(storage.name)
                            Text(storage.whereText).font(.caption).foregroundStyle(.secondary)
                            Text(storage.statusText).font(.caption)
                                .foregroundStyle(storage.expired ? .red : .secondary)
                        }
                    }
                }
            }
        }
        .navigationTitle("Stored food")
        .refreshable { await load() }
        .task { await load() }
    }

    private func load() async {
        do {
            stored = try await model.api.stored()
            loaded = true
        } catch {
            model.report(error)
        }
    }
}
