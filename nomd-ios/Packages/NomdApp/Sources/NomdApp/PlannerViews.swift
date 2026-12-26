import NomdClient
import NomdProtocol
import SwiftUI

/// The site of a page's address, as it is shown.
func siteName(_ url: String) -> String {
    guard let host = URL(string: url)?.host() else { return url }
    return host.hasPrefix("www.") ? String(host.dropFirst(4)) : host
}

/// The cooking planner: the user says what they want to cook, the model asks what it needs, finds a real recipe and puts the
/// dish on a card, which is saved, planned and shopped for with one confirmation. The model answers on the server, also while
/// the app is closed; the conversation goes on when the planner is opened again.
struct PlannerView: View {
    /// Something said whose sending failed: kept to be sent again.
    private struct Unsent: Equatable {
        let chat: String
        let begins: Bool
        let text: String
    }

    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var home: PlannerHome?
    @State private var chat: PlannerChat?
    @State private var unsent: Unsent?
    @State private var earlier = false
    @State private var recipe: FoodSummary?

    var body: some View {
        NomdNavigation {
            Group {
                if let home {
                    ChatPanel(conversation: conversation, placeholder: "Salisbury steaks, something Mexican for four, use up the chicken…",
                              photos: false, draftKey: "planner", enabled: home.model && working == nil, send: { text, _, _ in await say(text) }) {
                        content(home)
                    }
                } else {
                    ProgressView()
                }
            }
            .navigationTitle("Cooking planner")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                ToolbarItemGroup(placement: .primaryAction) {
                    Button { earlier = true } label: { Label("Earlier conversations", systemImage: "clock.arrow.circlepath") }
                        .disabled(home?.chats.isEmpty != false && chat == nil)
                    Button { begin() } label: { Label("New conversation", systemImage: "plus") }
                        .disabled(chat == nil && unsent == nil)
                }
            }
            .navigationDestination(item: $recipe) { FoodDetailView(id: $0.id) }
            .sheet(isPresented: $earlier) {
                EarlierPlannerChats(gone: { if chat?.id == $0 { chat = nil } }) { id in
                    unsent = nil
                    if let read = await model.reading({ try await model.api.plannerChat(id) }) { chat = read }
                }
            }
            .task { await open() }
            .task(id: working) { await follow() }
        }
    }

    private var working: String? { chat.flatMap { $0.working ? $0.id : nil } }

    private var conversation: Conversation {
        var messages = (chat?.messages ?? []).map { ChatMessage(role: $0.role, text: $0.text.isEmpty ? "–" : $0.text) }
        if let unsent { messages.append(ChatMessage(role: "user", text: unsent.text)) }
        return Conversation(messages: messages)
    }

    @ViewBuilder private func content(_ home: PlannerHome) -> some View {
        if home.model && home.country == nil { ShopCountry(proposed: home.proposedCountry) { await load() } }
        if chat == nil && unsent == nil {
            Group {
                if home.model {
                    Text("What do you want to cook? Name a dish, a wish, or what to use up. The planner finds a real recipe, compares it with what is at home, and proposes what to buy. Nothing is saved until you confirm.")
                    if !home.webSearch {
                        Text("The web search is not available to you, so the planner knows only your own recipes and one you paste here.")
                    }
                } else {
                    Text("No model to ask: add one in AI providers, or choose your default model in Settings.")
                }
            }
            .font(.callout).foregroundStyle(.secondary)
        }
        if let unsent {
            AsyncButton("Try again") { await resend(unsent) }.buttonStyle(.bordered)
        }
        if let chat {
            ForEach(chat.dishes, id: \.number) { dish in
                if dish.state == .proposed {
                    ProposedDish(chat: chat.id, dish: dish, working: chat.working, changed: { self.chat = $0 }, say: say) { recipe = $0 }
                } else {
                    ConfirmedDish(dish: dish)
                }
            }
            if !chat.working && !chat.unanswered && !chat.questions.isEmpty {
                PlannerQuestions(questions: chat.questions, say: say).id("questions \(chat.messages.count)")   // no number: those are the messages
            }
            if chat.working {
                HStack {
                    ProgressView()
                    if let progress = chat.progress { Text(progress).foregroundStyle(.secondary) } else { Text("Thinking…").foregroundStyle(.secondary) }
                    Spacer()
                    AsyncButton("Stop") {
                        if let stopped = await model.reading({ try await model.api.stopPlanner(chat.id) }) { self.chat = stopped }
                    }
                }
            }
            if chat.unanswered && !chat.working && unsent == nil {
                VStack(alignment: .leading, spacing: 8) {
                    if let error = chat.error { Text(error).foregroundStyle(.red) } else { Text("This has no answer yet.").foregroundStyle(.secondary) }
                    AsyncButton("Ask again") {
                        if let asked = await model.reading({ try await model.api.sayToPlanner(chat.id, nil) }) { self.chat = asked }
                    }
                    .buttonStyle(.bordered).disabled(!home.model)
                }
            }
        }
    }

    // MARK: the conversation

    private func load() async {
        guard let read = await model.reading({ try await model.api.planner() }) else {
            if home == nil { dismiss() }
            return
        }
        home = read
    }

    /// What is going on is shown again: an answer that came while the app was closed, a question, a dish not confirmed.
    private func open() async {
        guard home == nil else { return }
        await load()
        guard chat == nil, let last = home?.chats.first, let read = try? await model.api.plannerChat(last.id), read.isOpen else { return }
        chat = read
    }

    /// Reads the conversation again while the model answers.
    private func follow() async {
        guard let id = working else { return }
        while !Task.isCancelled {
            try? await Task.sleep(for: .seconds(1.5))
            guard !Task.isCancelled, let now = try? await model.api.plannerChat(id) else { continue }
            guard chat?.id == id else { return }
            chat = now
            if !now.working { return }
        }
    }

    private func begin() {
        chat = nil
        unsent = nil
    }

    private func say(_ text: String) async {
        await send(Unsent(chat: chat?.id ?? UUID().uuidString.lowercased(), begins: chat == nil, text: text))
    }

    private func send(_ what: Unsent) async {
        unsent = what
        let answer = await model.reading {
            what.begins ? try await model.api.beginPlanner(what.chat, what.text) : try await model.api.sayToPlanner(what.chat, what.text)
        }
        guard let answer, unsent == what else { return }
        unsent = nil
        chat = answer
    }

    /// Sends it again, unless it had arrived and only the answer was lost.
    private func resend(_ what: Unsent) async {
        guard let there = try? await model.api.plannerChat(what.chat), there.hasSaid(what.text) else { return await send(what) }
        unsent = nil
        chat = there
    }
}

/// The conversations kept: a tap goes on with one, a deleted one is forgotten.
private struct EarlierPlannerChats: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let gone: (String) -> Void
    let open: (String) async -> Void
    @State private var chats: [PlannerChatSummary]?
    @State private var removing: PlannerChatSummary?

    var body: some View {
        NomdNavigation {
            List {
                ForEach(chats ?? [], id: \.id) { one in
                    Button {
                        dismiss()
                        Task { await open(one.id) }
                    } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(one.title).foregroundStyle(Color.primary)
                            if one.working { Text("Thinking…").font(.caption).foregroundStyle(Color.secondary) }
                            else if let at = try? Date(one.at, strategy: .iso8601WithFraction) { Text(at, format: .dateTime.day().month().hour().minute()).font(.caption).foregroundStyle(Color.secondary) }
                        }
                    }
                    .swipeActions { Button("Delete", role: .destructive) { removing = one }.tint(.red) }
                    .contextMenu { Button("Delete", role: .destructive) { removing = one } }
                }
            }
            .overlay { if chats == nil { ProgressView() } }
            .navigationTitle("Earlier conversations")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
            .task { if chats == nil { chats = await model.reading { try await model.api.planner().chats } ?? [] } }
            .confirmationDialog("Delete this conversation? What you confirmed in it stays.",
                                isPresented: Binding(get: { removing != nil }, set: { if !$0 { removing = nil } }), titleVisibility: .visible, presenting: removing) { one in
                Button("Delete", role: .destructive) { Task { await remove(one) } }
            }
        }
    }

    private func remove(_ one: PlannerChatSummary) async {
        guard await model.attempt({ try await model.api.forgetPlannerChat(one.id) }) else { return }
        chats?.removeAll { $0.id == one.id }
        gone(one.id)
    }
}

private extension ParseStrategy where Self == Date.ISO8601FormatStyle {
    /// The server's moments carry fractions of a second.
    static var iso8601WithFraction: Self { Date.ISO8601FormatStyle(includingFractionalSeconds: true) }
}

/// Asks once where the user shops, proposing the country of their language; it is their setting.
private struct ShopCountry: View {
    @Environment(AppModel.self) private var model
    let saved: () async -> Void
    @State private var country: String

    init(proposed: String?, saved: @escaping () async -> Void) {
        self.saved = saved
        _country = State(initialValue: proposed ?? "")
    }

    private static let countries: [(code: String, name: String)] = Locale.Region.isoRegions
        .filter { $0.identifier.count == 2 && $0.identifier.allSatisfy(\.isLetter) }
        .compactMap { region in Locale.current.localizedString(forRegionCode: region.identifier).map { (region.identifier, $0) } }
        .sorted { $0.1.localizedCompare($1.1) == .orderedAscending }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Where do you shop?")
                Spacer()
                Picker("Where do you shop?", selection: $country) {
                    if country.isEmpty { Text(verbatim: "–").tag("") }
                    ForEach(Self.countries, id: \.code) { Text($0.name).tag($0.code) }
                }
                .labelsHidden()
            }
            Text("What shops there do not have is replaced, and you are told. It is the country of your settings.")
                .font(.caption).foregroundStyle(.secondary)
            AsyncButton("Save") {
                if await model.attempt({ _ = try await model.api.saveProfile(ProfileInput(country: country)) }) { await saved() }
            }
            .buttonStyle(.borderedProminent).disabled(country.isEmpty)
        }
        .plannerCard()
    }
}

private extension View {
    func plannerCard() -> some View {
        padding(12).frame(maxWidth: .infinity, alignment: .leading)
            .background(.background.secondary, in: RoundedRectangle(cornerRadius: 12))
    }
}

/// What the model asks, with answers to tap: one answer to one question goes at once, more of them together.
private struct PlannerQuestions: View {
    let questions: [PlannerQuestion]
    let say: (String) async -> Void
    @State private var picked: [Set<PlannerChoice>]
    @State private var busy = false

    init(questions: [PlannerQuestion], say: @escaping (String) async -> Void) {
        self.questions = questions
        self.say = say
        _picked = State(initialValue: questions.map { _ in [] })
    }

    private var atOnce: Bool { questions.count == 1 && !questions[0].several }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(Array(questions.enumerated()), id: \.offset) { index, question in
                Text(question.question).font(.headline)
                ForEach(question.choices, id: \.self) { choice in row(index, question, choice) }
            }
            if !atOnce {
                let answer = questions.answers(picked)
                Button("Send") { send(answer) }.buttonStyle(.borderedProminent).disabled(answer.isEmpty)
            }
        }
        .disabled(busy)
    }

    private func row(_ index: Int, _ question: PlannerQuestion, _ choice: PlannerChoice) -> some View {
        let on = picked[index].contains(choice)
        return VStack(alignment: .leading, spacing: 4) {
            Button { pick(index, question, choice) } label: {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(choice.text).foregroundStyle(.primary)
                        if let detail = choice.detail { Text(detail).font(.caption).foregroundStyle(.secondary) }
                    }
                    .multilineTextAlignment(.leading)
                    Spacer()
                    if on { Image(systemName: "checkmark").foregroundStyle(.tint) }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(on ? .isSelected : [])
            if let page = choice.url, let url = URL(string: page) { Link(siteName(page), destination: url).font(.caption) }
        }
        .padding(12)
        .background(on ? Color.accentColor.opacity(0.18) : Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 12))
    }

    private func pick(_ index: Int, _ question: PlannerQuestion, _ choice: PlannerChoice) {
        if atOnce { return send(choice.said) }
        if picked[index].contains(choice) { picked[index].remove(choice) }
        else if question.several { picked[index].insert(choice) }
        else { picked[index] = [choice] }
    }

    private func send(_ text: String) {
        busy = true
        Task {
            await say(text)
            busy = false
        }
    }
}

/// A dish that is saved: its recipe and the shopping list are a tap away.
private struct ConfirmedDish: View {
    let dish: PlannerDish
    @State private var list = false

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(dish.name).font(.headline)
            Text(dish.planned == true ? "Planned to cook." : "Saved in your recipes.").font(.callout).foregroundStyle(.secondary)
            HStack {
                if let recipe = dish.saved { NavigationLink("Open the recipe") { FoodDetailView(id: recipe.id) } }
                if dish.planned == true { Button("Shopping list") { list = true } }
            }
            .buttonStyle(.bordered)
        }
        .plannerCard()
        .sheet(isPresented: $list) { ShoppingListView() }
    }
}

/// The dish to confirm: where its recipe comes from, how much and when, what it gives, what is at home and what is to be bought.
private struct ProposedDish: View {
    @Environment(AppModel.self) private var model
    let chat: String
    let dish: PlannerDish
    let working: Bool
    let changed: (PlannerChat) -> Void
    let say: (String) async -> Void
    let open: (FoodSummary) -> Void
    @State private var portions: Double?
    @State private var plan = true
    @State private var shopping = true

    init(chat: String, dish: PlannerDish, working: Bool, changed: @escaping (PlannerChat) -> Void, say: @escaping (String) async -> Void,
         open: @escaping (FoodSummary) -> Void) {
        self.chat = chat
        self.dish = dish
        self.working = working
        self.changed = changed
        self.say = say
        self.open = open
        _portions = State(initialValue: dish.portions)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(dish.name).font(.headline)
            origin
            NumberField(title: dish.servings == nil ? "How many" : "Portions", value: $portions)
            Toggle("Some day", isOn: Binding(get: { dish.day == nil }, set: { on in
                Task { await change(on ? PlannerDishChange(someDay: true) : PlannerDishChange(day: Days.local(Date()))) }
            }))
            if let day = dish.day {
                DatePicker("Day", selection: Binding(get: { Days.picker(day) }, set: { on in Task { await change(PlannerDishChange(day: Days.local(on))) } }),
                           in: Foundation.Calendar.current.startOfDay(for: Date())..., displayedComponents: .date)
            }
            nutrients
            if !dish.unknown.isEmpty {
                Text("Without nutrient values, not counted: \(dish.unknown.joined(separator: ", "))").font(.footnote).foregroundStyle(.orange)
            }
            items("At home", dish.items.filter { $0.have != .missing }, home: true)
            items("To buy", dish.items.filter { $0.have != .have }, home: false)
            ForEach(dish.standIns, id: \.item) { one in
                Toggle("\(one.name) stands for \(one.ingredient)", isOn: Binding(get: { one.accepted }, set: { on in
                    let accepted = dish.standIns.filter { $0.item == one.item ? on : $0.accepted }.map(\.item)
                    Task { await change(PlannerDishChange(standIns: accepted)) }
                }))
            }
            if let steps = dish.steps, !steps.isEmpty {
                DisclosureGroup("Steps") { Text(steps).font(.callout).frame(maxWidth: .infinity, alignment: .leading).textSelection(.enabled) }
            }
            Toggle("Plan to cook", isOn: $plan)
            if plan { Toggle("What is missing goes on the shopping list", isOn: $shopping) }
            HStack {
                AsyncButton("Confirm") { await confirm() }
                    .buttonStyle(.borderedProminent)
                    .disabled(working || !plan && dish.asItIs || !((portions ?? 0) > 0))
                AsyncButton("Discard") {
                    if let now = await model.reading({ try await model.api.dropDish(chat, dish.number) }) { changed(now) }
                }
                .buttonStyle(.bordered).disabled(working)
            }
        }
        .plannerCard()
        .onChange(of: dish.portions) { _, now in portions = now }
        .task(id: portions) {
            guard let much = portions, much > 0, much != dish.portions else { return }
            try? await Task.sleep(for: .milliseconds(700))   // while it is typed
            if !Task.isCancelled { await change(PlannerDishChange(portions: much)) }
        }
    }

    @ViewBuilder private var origin: some View {
        Group {
            if dish.origin == .model {
                Text("Written by the language model, not taken from a published recipe.").foregroundStyle(.orange)
            } else if dish.asItIs {
                Text("Your own recipe").foregroundStyle(.secondary)
            } else if let recipe = dish.recipe {
                Text("A changed copy of your recipe \(recipe.name)").foregroundStyle(.secondary)
            }
            if let source = dish.source, let url = URL(string: source) {
                HStack {
                    Text("The recipe's page").foregroundStyle(.secondary)
                    Spacer()
                    Link(siteName(source), destination: url)
                }
            }
        }
        .font(.callout)
    }

    private var nutrients: some View {
        VStack(alignment: .leading, spacing: 2) {
            let whole = dish.servings == nil ? String(localized: "the whole recipe") : String(localized: "1 portion")
            Text(verbatim: whole.prefix(1).uppercased() + whole.dropFirst() + ": " + [
                Format.kcal(dish.energy), String(localized: "Protein") + " " + Format.grams(dish.protein), String(localized: "Carbs") + " " + Format.grams(dish.carbs),
                String(localized: "Fat") + " " + Format.grams(dish.fat), String(localized: "Fiber") + " " + Format.grams(dish.fiber),
            ].joined(separator: " · "))
            if let left = dish.left {
                Text(left >= 0 ? "\(Format.kcal(left)) left of the day's budget after it" : "\(Format.kcal(-left)) over the day's budget")
                    .foregroundStyle(left >= 0 ? Color.secondary : Color.orange)
            }
        }
        .font(.footnote).foregroundStyle(.secondary)
    }

    @ViewBuilder private func items(_ title: LocalizedStringKey, _ items: [PlannerItem], home: Bool) -> some View {
        if !items.isEmpty {
            Text(title).font(.subheadline.bold())
            ForEach(Array(items.enumerated()), id: \.offset) { _, item in row(item, home: home) }
        }
    }

    /// An ingredient: what of it is at home or has to be bought, what it replaces, and what at home may be it.
    @ViewBuilder private func row(_ item: PlannerItem, home: Bool) -> some View {
        // what is there only in part is in both lists: its replacement is told once
        let replaced = home || item.have == .missing ? item.insteadOf : nil
        let much = !home ? item.lacking ?? item.needed : item.have == .have ? item.needed : item.available
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                Text(item.name)
                Spacer()
                if let much { Text(verbatim: Format.number(much, decimals: 0) + " " + item.unit).monospacedDigit() }
            }
            if let replaced {
                (Text("Instead of \(replaced)") + Text(verbatim: item.effect.map { ": " + $0 } ?? "")).font(.caption).foregroundStyle(.secondary)
                AsyncButton("Keep the original") { await say(String(localized: "Use \(replaced) as the recipe has it, not \(item.name).")) }
                    .buttonStyle(.bordered).controlSize(.small).disabled(working)
            }
            if home, let other = item.standsFor {
                Text("\(item.name) stands for \(other)").font(.caption).foregroundStyle(.secondary)
            }
            if !home, let food = item.food {
                ForEach(item.maybe) { lot in
                    AsyncButton("Is it your “\(StockText.name(lot))”?") { await itIs(food, lot) }.buttonStyle(.bordered).controlSize(.small)
                }
            }
        }
        .font(.callout)
    }

    // MARK: what the buttons do

    @discardableResult private func change(_ what: PlannerDishChange) async -> Bool {
        guard let now = await model.reading({ try await model.api.changeDish(chat, dish.number, what) }) else { return false }
        changed(now)
        return true
    }

    private func itIs(_ food: String, _ lot: StockItem) async {
        guard await model.attempt({ _ = try await model.api.changeStock(lot.id, StockChange(food: food)) }) else { return }
        model.notice = String(localized: "Remembered.")
        model.inventoryChanged()
        if let now = try? await model.api.plannerChat(chat) { changed(now) }
    }

    private func confirm() async {
        if let much = portions, much != dish.portions, await !change(PlannerDishChange(portions: much)) { return }
        guard let now = await model.reading({ try await model.api.confirmDish(chat, dish.number, PlannerConfirm(plan: plan, shopping: plan && shopping)) }) else { return }
        changed(now)
        model.notice = plan ? String(localized: "Planned to cook.") : String(localized: "Saved in your recipes.")
        model.inventoryChanged()
        if let saved = now.dishes.first(where: { $0.number == dish.number })?.saved { open(saved) }
    }
}
