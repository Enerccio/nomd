import NomdClient
import NomdProtocol
import SwiftUI

/// Searches the user's own foods of a kind: words of the name, brand, category, aliases or notes, the category, the
/// days made, a macronutrient's amount per 100 g, with a note only, back or forward; the foods found by the day made
/// (the newest first) or by name. Tapping one opens it.
struct FoodAdvancedSearchView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    /// The kind searched: foods, recipes or supplements.
    let kind: FoodKind

    @State private var text = ""
    @State private var category: String?
    @State private var categories: [String] = []
    @State private var useFrom = false
    @State private var from = Date()
    @State private var useTo = false
    @State private var to = Date()
    @State private var nutrient: String?
    @State private var min: Double?
    @State private var max: Double?
    @State private var hasNote = false
    @State private var forward = false
    @State private var byName = false
    @State private var results: [FoodSummary]?
    @State private var searching = false

    /// The nutrients searched by their amount per 100 g: the macronutrients, with their units.
    private static let nutrients: [(code: String, name: LocalizedStringKey, unit: String)] = [
        ("energy", "Energy", "kcal"), ("protein", "Protein", "g"), ("carbs", "Carbs", "g"), ("fat", "Fat", "g"),
        ("fiber", "Fiber", "g"), ("sugars", "Sugars", "g"),
    ]

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    TextField("Name, brand, category or note", text: $text)
                        .textInputAutocapitalization(.never)
                        .submitLabel(.search)
                        .onSubmit { Task { await search() } }
                    if !categories.isEmpty {
                        Picker("Category", selection: $category) {
                            Text("Any").tag(String?.none)
                            ForEach(categories, id: \.self) { name in
                                Text(name).tag(String?.some(name))
                            }
                        }
                    }
                    Toggle("Made from", isOn: $useFrom.animation())
                    if useFrom {
                        DatePicker("First day", selection: $from, displayedComponents: .date)
                    }
                    Toggle("Made until", isOn: $useTo.animation())
                    if useTo {
                        DatePicker("Last day", selection: $to, displayedComponents: .date)
                    }
                    Toggle("Has a note", isOn: $hasNote)
                }
                Section {
                    Picker("Amount of", selection: $nutrient.animation()) {
                        Text("Any").tag(String?.none)
                        ForEach(Self.nutrients, id: \.code) { item in
                            Text(item.name).tag(String?.some(item.code))
                        }
                    }
                    if let unit = Self.nutrients.first(where: { $0.code == nutrient })?.unit {
                        NumberField(title: "At least", value: $min, unit: unit)
                        NumberField(title: "At most", value: $max, unit: unit)
                    }
                } footer: {
                    if nutrient != nil {
                        Text("Per 100 g (per unit of a supplement).")
                    }
                }
                Section {
                    Toggle("Search forward", isOn: $forward)
                    Picker("Sort by", selection: $byName) {
                        Text("Newest first").tag(false)
                        Text("Name").tag(true)
                    }
                    .onChange(of: byName) { if results != nil { Task { await search() } } }
                    AsyncButton("Search") { await search() }
                } footer: {
                    Text("Searches back from the last day made (else today), the newest first; forward, from the first day onwards, the oldest first.")
                }
                if let results {
                    Section {
                        ForEach(results, id: \.id) { food in
                            NavigationLink { FoodDetailView(id: food.id) } label: { FoundFoodRow(food: food) }
                        }
                    } header: {
                        Text("\(results.count) foods found")
                    }
                }
            }
            .overlay { if searching { ProgressView() } }
            .navigationTitle("Advanced search")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
            }
            .task { categories = (try? await model.api.foodNames().categories) ?? [] }
        }
    }

    private func search() async {
        var search = NomdClient.FoodFind()
        search.text = text
        search.kinds = [kind]
        search.category = category
        search.from = useFrom ? Days.local(from) : nil
        search.to = useTo ? Days.local(to) : nil
        search.nutrient = nutrient
        search.min = nutrient == nil ? nil : min
        search.max = nutrient == nil ? nil : max
        search.hasNote = hasNote
        search.forward = forward
        search.sort = byName ? "name" : "date"
        searching = true
        defer { searching = false }
        _ = await model.attempt {
            results = try await model.api.findFoods(search)
        }
    }
}

/// Finds the user's own foods of a kind from a description: the model searches them, asks when it is unclear, and
/// shows the foods that answer it under the conversation. Tapping one opens it.
struct FoodFinderView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    /// The kind searched: foods, recipes or supplements.
    let kind: FoodKind
    @State private var conversation = Conversation()
    @State private var found: [FoodSummary] = []

    var body: some View {
        NomdNavigation {
            ChatPanel(conversation: conversation, placeholder: "Describe what you are looking for", photos: false,
                      draftKey: draftKey, send: send) {
                if conversation.messages.isEmpty {
                    Text("Describe what you are looking for, e.g. the soup I made last Christmas, or the cake with a note from grandma")
                        .font(.callout).foregroundStyle(.secondary)
                }
                if !found.isEmpty {
                    VStack(alignment: .leading) {
                        Text("Found").font(.headline)
                        ForEach(found, id: \.id) { food in
                            NavigationLink { FoodDetailView(id: food.id) } label: { FoundFoodRow(food: food) }
                                .buttonStyle(.plain)
                        }
                    }
                }
            }
            .navigationTitle("Find with AI")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { Drafts.remove(draftKey); dismiss() } } }
            .keepsDraft(draftKey, title: "", value: FindDraft(conversation: conversation, found: found)) { draft in
                conversation = draft.conversation
                found = draft.found
            }
        }
    }

    /// The conversation and the foods found, kept until the window is closed.
    private struct FindDraft: Codable, Equatable {
        var conversation: Conversation
        var found: [FoodSummary]
    }

    private var draftKey: String { "chat.find." + kind.rawValue }

    private func send(_ text: String, _ photos: [Data], _ documents: [DocumentInput]) async {
        conversation.user(text, photos, documents)
        do {
            let answer = try await model.api.assistantFind(FindRequest(kinds: [kind], messages: conversation.messages))
            conversation.assistant(answer.text)
            // a turn that shows nothing keeps the list (the model asked a question)
            if !answer.foods.isEmpty {
                found = answer.foods
            }
        } catch {
            conversation.messages.removeLast()
            model.report(error)
        }
    }
}

/// A food found: the row of the lists, with the day it was made and the start of its note.
private struct FoundFoodRow: View {
    let food: FoodSummary

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            FoodRow(food: food)
            // the day it was made (the date of its time)
            let made = food.created.map { Days.picker(String($0.prefix(10))) }
            if made != nil || food.notes != nil {
                Text([made.map { $0.formatted(date: .abbreviated, time: .omitted) }, food.notes]
                        .compactMap { $0 }.joined(separator: " · "))
                    .font(.caption).foregroundStyle(.secondary).lineLimit(2)
            }
        }
    }
}
