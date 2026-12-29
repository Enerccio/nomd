import NomdClient
import NomdProtocol
import SwiftUI

// MARK: proposed changes of the inventory

/// The changes of the inventory the model proposed in a conversation: nothing is done until the user confirms them, each
/// can be left out.
struct ProposedChanges: View {
    @Environment(AppModel.self) private var model
    @Binding var conversation: Conversation
    @State private var left: Set<StockProposal> = []

    private var changes: [StockProposal] { conversation.changes ?? [] }

    var body: some View {
        if !changes.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                Text("Proposed changes of the inventory").font(.headline)
                ForEach(Array(changes.enumerated()), id: \.offset) { _, change in
                    Toggle(isOn: Binding(get: { !left.contains(change) },
                                         set: { if $0 { left.remove(change) } else { left.insert(change) } })) {
                        Text(change.text)
                    }
                }
                HStack {
                    AsyncButton("Confirm") { await confirm() }
                        .buttonStyle(.borderedProminent)
                        .disabled(changes.allSatisfy(left.contains))
                    Button("Discard") { clear() }.buttonStyle(.bordered)
                }
            }
            .padding(10)
            .background(.background.secondary, in: RoundedRectangle(cornerRadius: 12))
        }
    }

    private func confirm() async {
        let wanted = changes.filter { !left.contains($0) }
        if await model.attempt({ _ = try await model.api.confirm(wanted) }) {
            model.notice = String(localized: "The inventory is changed.")
            model.inventoryChanged()
            clear()
        }
    }

    private func clear() {
        conversation.changes = nil
        left = []
    }
}

// MARK: the wish

/// What the user would like, in a word or two, and the button that asks the model.
private struct WishField: View {
    @Binding var wish: String
    let title: LocalizedStringKey
    let working: Bool
    let ask: () -> Void
    @FocusState private var typing: Bool

    var body: some View {
        TextField("Any wish? Something warm, 10 minutes…", text: $wish)
            .focused($typing)
            .submitLabel(.go)
            .onSubmit { if !working { ask() } }
            .onChange(of: wish) { if wish.count > 500 { wish = String(wish.prefix(500)) } }
        Button {
            typing = false   // the keyboard would cover the answer
            ask()
        } label: {
            HStack {
                Label(title, systemImage: "sparkles")
                if working { Spacer(); ProgressView() }
            }
        }
        .disabled(working)
    }
}

extension StockState {
    /// Why there is nothing to suggest from; nil when there is food.
    var text: LocalizedStringKey? {
        switch self {
        case .empty: "Your inventory is empty, so there is nothing to suggest from."
        case .unused: "You don't keep an inventory yet. Add the food you have at home and the suggestions come from it."
        case .spoiled: "Everything in the inventory is past its use by."
        default: nil
        }
    }
}

// MARK: what to eat

/// "What should I eat?": the model suggests meals of the food at home; one tap puts one into the diary.
struct EatView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let day: String
    let today: String?
    @State private var groups: [MealGroup]?
    @State private var wish = ""
    @State private var answer: EatAnswer?
    @State private var seen: [String] = []
    @State private var logged: Set<String> = []
    @State private var asking: Task<Void, Never>?

    init(day: String, today: String?, groups: [MealGroup]?) {
        self.day = day
        self.today = today
        _groups = State(initialValue: groups)
    }

    var body: some View {
        NomdNavigation {
            List {
                Section {
                    WishField(wish: $wish, title: "Suggest", working: asking != nil) { ask(again: false) }
                } footer: {
                    if ahead(day) { Text(Days.title(day, today: today)) }
                }
                if let answer {
                    if let text = answer.state.text {
                        Text(text)
                    } else if let text = answer.text, !text.isEmpty {
                        MarkdownBlocks(text: text)
                    } else if answer.ideas.isEmpty {
                        Text("Nothing fitting was found.")
                    }
                    ForEach(answer.ideas, id: \.self) { idea in
                        IdeaSection(idea: idea, left: answer.left, groups: groups ?? [], planOnly: ahead(answer.day),
                                    logged: logged.contains(idea.title)) { group, planned in
                            await put(idea, on: answer.day, group: group, planned: planned)
                        }
                    }
                    if !answer.ideas.isEmpty {
                        Button { ask(again: true) } label: { Label("Something else", systemImage: "arrow.triangle.2.circlepath") }
                            .disabled(asking != nil)
                    }
                }
            }
            .navigationTitle("What should I eat?")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
            .task {
                if groups == nil { groups = try? await model.api.day(day).mealGroups }
            }
            .onDisappear { asking?.cancel() }
        }
    }

    private func ahead(_ day: String) -> Bool { today.map { day > $0 } ?? Days.isAhead(day) }

    private func ask(again: Bool) {
        if !again { seen = [] }
        let words = wish.trimmingCharacters(in: .whitespacesAndNewlines)
        asking = Task {
            defer { asking = nil }
            do {
                let new = try await model.api.eat(EatRequest(day: day, wish: words.isEmpty ? nil : words,
                                                             without: seen.isEmpty ? nil : seen))
                guard !Task.isCancelled else { return }
                answer = new
                logged = []
                seen += new.ideas.map(\.title)
            } catch {
                if !Task.isCancelled { model.report(error) }
            }
        }
    }

    private func put(_ idea: MealIdea, on day: String, group: String, planned: Bool) async {
        let entries = idea.foods.map(\.entry).map {
            ProposedInput(food: $0.food.id, amount: $0.amount, portion: $0.portion, amountText: $0.amountText, note: $0.note)
        }
        let request = AcceptRequest(day: day, mealGroup: group.isEmpty ? nil : group, proposal: entries, planned: planned)
        if await model.attempt({ model.logged(try await model.api.acceptProposal(request)) }) {
            logged.insert(idea.title)
            if model.notice == nil { model.notice = String(localized: "\(idea.title) is in the diary.") }
            model.diaryChanged()
        }
    }
}

/// A suggestion: its foods with their amounts, where they are and when they end, what it gives, and the buttons.
private struct IdeaSection: View {
    let idea: MealIdea
    let left: Double?
    let groups: [MealGroup]
    let planOnly: Bool
    let logged: Bool
    let put: (String, Bool) async -> Void
    @State private var group: String

    init(idea: MealIdea, left: Double?, groups: [MealGroup], planOnly: Bool, logged: Bool, put: @escaping (String, Bool) async -> Void) {
        self.idea = idea
        self.left = left
        self.groups = groups
        self.planOnly = planOnly
        self.logged = logged
        self.put = put
        _group = State(initialValue: idea.mealGroup ?? "")
    }

    var body: some View {
        Section {
            VStack(alignment: .leading, spacing: 4) {
                Text(idea.title).font(.headline)
                if let why = idea.why { Text(why).font(.callout) }
            }
            ForEach(Array(idea.foods.enumerated()), id: \.offset) { _, food in
                HStack {
                    if food.entry.food.hasPhoto { ServerPhoto(source: .foodSmall(food.entry.food.id), size: 36) }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(food.entry.food.name)
                        about(food).font(.caption).foregroundStyle(food.past ? Color.orange : Color.secondary)
                    }
                    Spacer()
                    Text(food.entry.amountText ?? Format.grams(food.entry.grams)).font(.callout).monospacedDigit()
                        .multilineTextAlignment(.trailing)
                }
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: values)
                if let left {
                    let after = left - idea.energy
                    Text(after >= 0 ? "\(Format.kcal(after)) left after it" : "\(Format.kcal(-after)) over the budget")
                        .foregroundStyle(after >= 0 ? Color.secondary : Color.orange)
                }
            }
            .font(.footnote).foregroundStyle(.secondary)
            if logged {
                Label("\(idea.title) is in the diary.", systemImage: "checkmark.circle").foregroundStyle(.secondary)
            } else {
                GroupPicker(groups: groups, group: $group)
                HStack {
                    AsyncButton("Plan it") { await put(group, true) }.buttonStyle(.borderedProminent)
                    if !planOnly { AsyncButton("Eaten") { await put(group, false) }.buttonStyle(.bordered) }
                }
            }
        }
    }

    private var values: String {
        [Format.kcal(idea.energy), String(localized: "Protein") + " " + Format.grams(idea.protein),
         String(localized: "Carbs") + " " + Format.grams(idea.carbs), String(localized: "Fat") + " " + Format.grams(idea.fat)]
            .joined(separator: " · ")
    }

    private func about(_ food: MealFood) -> Text {
        let place = food.leftover ? String(localized: "Leftover") : food.place ?? String(localized: "To put away")
        let until = food.until.map { StockText.kind(food.dateKind) + " " + StockText.day($0) }
        return Text(verbatim: [place, until].compactMap { $0 }.joined(separator: " · "))
    }
}

// MARK: what to cook

/// "What can I cook?": the user's recipes against the food at home, and those the model picks of them.
struct CookView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var matches: RecipeMatches?
    @State private var wish = ""
    @State private var answer: CookAnswer?
    @State private var asking: Task<Void, Never>?

    var body: some View {
        NomdNavigation {
            List {
                if let matches {
                    if matches.recipes.isEmpty {
                        Text(matches.state.text ?? "None of your recipes uses what you have at home.")
                    } else {
                        Section {
                            WishField(wish: $wish, title: "Let the model pick", working: asking != nil, ask: ask)
                        }
                        if let answer {
                            Section {
                                if let text = answer.text, !text.isEmpty {
                                    MarkdownBlocks(text: text)
                                } else if answer.ideas.isEmpty {
                                    Text("Nothing fitting was found.")
                                }
                                ForEach(Array(answer.ideas.enumerated()), id: \.offset) { _, idea in
                                    MatchRow(match: idea.recipe, why: idea.why, covers: idea.covers)
                                }
                            }
                        }
                        if !others.isEmpty {
                            Section("Your recipes") {
                                ForEach(others, id: \.recipe.id) { MatchRow(match: $0) }
                            }
                        }
                    }
                }
            }
            .overlay { if matches == nil { ProgressView() } }
            .navigationTitle("What can I cook?")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
            .task {
                guard matches == nil else { return }
                do { matches = try await model.api.cookable() } catch {
                    model.report(error)
                    dismiss()
                }
            }
        }
    }

    /// The recipes the model did not pick.
    private var others: [RecipeMatch] {
        let picked = Set(answer?.ideas.map(\.recipe.recipe.id) ?? [])
        return matches?.recipes.filter { !picked.contains($0.recipe.id) } ?? []
    }

    private func ask() {
        let words = wish.trimmingCharacters(in: .whitespacesAndNewlines)
        asking = Task {
            defer { asking = nil }
            do { answer = try await model.api.cook(words.isEmpty ? nil : words) } catch { model.report(error) }
        }
    }
}

/// A recipe: how much of it is at home, what is missing, and what the model says covers it. It opens the recipe.
private struct MatchRow: View {
    @Environment(AppModel.self) private var model
    @State private var said: Set<String> = []
    let match: RecipeMatch
    var why: String?
    var covers: [RecipeCover] = []

    @ViewBuilder var body: some View {
        NavigationLink { FoodDetailView(id: match.recipe.id) } label: {
            HStack(alignment: .top) {
                if match.recipe.hasPhoto { ServerPhoto(source: .foodSmall(match.recipe.id), size: 40) }
                VStack(alignment: .leading, spacing: 3) {
                    Text(match.recipe.name)
                    if let why { Text(why).font(.callout) }
                    Group {
                        Text("\(String(match.have)) of \(String(match.total)) ingredients at home")
                        if match.stored { Text("Leftover").foregroundStyle(.tint) }
                        if !match.partly.isEmpty { Text("Not enough: \(names(match.partly))") }
                        if !match.missing.isEmpty { Text("Missing: \(names(match.missing))") }
                        ForEach(covers, id: \.self) { cover in
                            cover.line
                        }
                        if let until = match.until { Text("Uses food that ends \(StockText.day(until))") }
                        if let reserved = match.reserved, !reserved.isEmpty { Text("Planned for: \(reserved.joined(separator: ", "))") }
                    }
                    .font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        // rows of their own: a button inside the link's label is out of VoiceOver's reach
        ForEach(covers.filter(\.guess), id: \.self) { cover in
            if let item = cover.item, let name = cover.name {
                remember("Remember: \(name) stands for \(cover.ingredient)", cover.food, item, atHome: cover.itemFood)
            }
        }
        ForEach((match.missing + match.partly).filter { !($0.maybe ?? []).isEmpty }, id: \.food) { need in
            ForEach(need.maybe ?? []) { lot in
                remember("\(need.name) – Is it your “\(StockText.name(lot))”?", need.food, lot.id, atHome: nil)
            }
        }
    }

    /// A button by which the food at home is the ingredient from now on: a lot that is only a name becomes the food.
    private func remember(_ title: LocalizedStringKey, _ food: String, _ item: String, atHome: String?) -> some View {
        Button(title) {
            Task {
                let worked = await model.attempt {
                    if let atHome {
                        _ = try await model.api.standFor(food, atHome: atHome)
                    } else {
                        _ = try await model.api.changeStock(item, StockChange(food: food))
                    }
                }
                if worked {
                    said.insert(food + item)
                    model.notice = String(localized: "Remembered.")
                    model.inventoryChanged()
                }
            }
        }
        .font(.callout).disabled(said.contains(food + item))
    }

    private func names(_ needs: [RecipeNeed]) -> String { needs.map(\.name).joined(separator: ", ") }
}

private extension RecipeCover {
    var line: Text {
        let said = if let name {
            guess ? Text("\(ingredient): perhaps your \(name) (the model's guess)") : Text("\(ingredient): replace it with \(name)")
        } else {
            Text("\(ingredient): do without it")
        }
        guard let note, !note.isEmpty else { return said }
        return said + Text(verbatim: " – " + note)
    }
}
