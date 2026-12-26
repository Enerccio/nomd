import NomdClient
import NomdProtocol
import SwiftUI

// MARK: a conversation

/// The messages of a conversation with the assistant, as the API takes them (the whole conversation each turn).
struct Conversation: Codable, Equatable {
    var messages: [ChatMessage] = []
    /// The changes of the inventory the assistant proposed that wait for the user.
    var changes: [StockProposal]?

    mutating func user(_ text: String, _ photos: [Data], _ documents: [DocumentInput] = []) {
        messages.append(ChatMessage(role: "user", text: text.isEmpty ? nil : text, images: photos.isEmpty ? nil : photos,
                                    documents: documents.isEmpty ? nil : documents))
    }

    mutating func assistant(_ text: String) {
        messages.append(ChatMessage(role: "assistant", text: text))
    }

    mutating func propose(_ more: [StockProposal]?) {
        guard let more, !more.isEmpty else { return }
        changes = (changes ?? []).adding(more)
    }
}

/// The messages, then what the user writes and the photos and PDFs they add.
struct ChatPanel<Extra: View>: View {
    let conversation: Conversation
    let placeholder: LocalizedStringKey
    var photos = true
    /// Keeps the text written and not sent under this key, so it outlives the app being stopped.
    var draftKey: String?
    /// Off while nothing can be said.
    var enabled = true
    let send: (String, [Data], [DocumentInput]) async -> Void
    @ViewBuilder let extra: () -> Extra
    @State private var text = ""
    @State private var attached: [Data] = []
    @State private var documents: [DocumentInput] = []
    @State private var sending = false
    @State private var writing = false

    var body: some View {
        VStack(spacing: 0) {
            ScrollViewReader { scroll in
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 10) {
                        ForEach(Array(conversation.messages.enumerated()), id: \.offset) { index, message in
                            Bubble(message: message).id(index)
                        }
                        extra()
                        if sending {
                            HStack { ProgressView(); Text("Thinking…").foregroundStyle(.secondary) }.id("sending")
                        }
                    }
                    .padding()
                }
                .scrollDismissesKeyboard(.interactively)
                .onChange(of: conversation.messages.count) { _, count in
                    withAnimation { scroll.scrollTo(count - 1, anchor: .top) }
                }
            }
            Divider()
            VStack(spacing: 8) {
                #if canImport(UIKit)
                PhotoStrip(photos: $attached)
                DocumentStrip(documents: $documents)
                #endif
                HStack(alignment: .bottom) {
                    #if canImport(UIKit)
                    if photos {
                        PhotoButton(add: { attached += $0 }, addDocuments: { documents += $0 }) {
                            Image(systemName: "camera").font(.title3).padding(6)
                        }
                        .accessibilityLabel("Add photos")
                        DocumentButton(add: { documents += $0 }) {
                            Image(systemName: "doc.badge.plus").font(.title3).padding(6)
                        }
                        .accessibilityLabel("Add PDFs")
                    }
                    #endif
                    #if canImport(UIKit)
                    ChatTextField(placeholder: placeholder, text: $text, focused: $writing,
                                  pastePhotos: photos ? { attached += $0 } : nil,
                                  pasteDocuments: photos ? { documents += $0 } : nil)
                    #else
                    TextField(placeholder, text: $text, axis: .vertical)
                        .lineLimit(1...5)
                        .textFieldStyle(.roundedBorder)
                    #endif
                    Button {
                        let words = text.trimmingCharacters(in: .whitespacesAndNewlines)
                        let images = attached
                        let pdfs = documents
                        text = ""
                        attached = []
                        documents = []
                        // the keyboard goes away so the answer and its proposal can be read; a tap on the field brings it back
                        writing = false
                        sending = true
                        Task {
                            await send(words, images, pdfs)
                            sending = false
                        }
                    } label: {
                        Image(systemName: "arrow.up.circle.fill").font(.title2)
                    }
                    .disabled(!enabled || sending || text.trimmingCharacters(in: .whitespaces).isEmpty && attached.isEmpty && documents.isEmpty)
                    .accessibilityLabel("Send")
                }
            }
            .padding(10)
            .background(.bar)
        }
        .onAppear {
            if let key = textKey, text.isEmpty, let kept = Drafts.load(key, base: "") { text = kept }
        }
        .onChange(of: text) { _, now in
            guard let key = textKey else { return }
            if now.isEmpty { Drafts.remove(key) } else { Drafts.save(key, title: "", base: "", value: now) }
        }
    }

    private var textKey: String? { draftKey.map { "chat-text." + $0 } }
}

private struct Bubble: View {
    let message: ChatMessage

    var body: some View {
        let user = message.role == "user"
        HStack {
            if user { Spacer(minLength: 40) }
            VStack(alignment: user ? .trailing : .leading, spacing: 6) {
                #if canImport(UIKit)
                if let images = message.images, !images.isEmpty {
                    HStack {
                        ForEach(Array(images.enumerated()), id: \.offset) { _, data in
                            PhotoThumbnail(data: data, side: 72)
                        }
                    }
                }
                #endif
                ForEach(Array((message.documents ?? []).enumerated()), id: \.offset) { _, document in
                    Label(document.name ?? "PDF", systemImage: "doc.text").font(.footnote)
                        .padding(.horizontal, 8).padding(.vertical, 6)
                        .background(Color.secondary.opacity(0.12), in: Capsule())
                }
                if let text = message.text, !text.isEmpty {
                    // what the user wrote stays as typed
                    Group {
                        if user { Text(text) } else { MarkdownBlocks(text: text) }
                    }
                    .padding(10)
                    .background(user ? Color.accentColor.opacity(0.18) : Color.secondary.opacity(0.12),
                                in: RoundedRectangle(cornerRadius: 12))
                    .textSelection(.enabled)
                }
            }
            if !user { Spacer(minLength: 40) }
        }
    }
}

// MARK: logging by words and photos

/// Logging from words and photos: the model reads them, finds (or makes) the foods and proposes entries; the user changes
/// the amounts and logs them.
struct AssistantLogView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let day: String
    let groups: [MealGroup]
    @State private var group: String
    @State private var conversation = Conversation()
    @State private var proposal: [ProposedEntry] = []
    @State private var editing: Int?

    init(day: String, group: String?, groups: [MealGroup]) {
        self.day = day
        self.groups = groups
        _group = State(initialValue: group ?? "")
    }

    var body: some View {
        NomdNavigation {
            ChatPanel(conversation: conversation, placeholder: "What did you eat? (2 eggs, a coffee with milk…)", draftKey: draftKey,
                      send: send) {
                if conversation.messages.isEmpty {
                    Text("Write what you ate, or add photos of the plate, the package or the scale. Nothing is logged until you log the proposal.")
                        .font(.callout).foregroundStyle(.secondary)
                    Text("A PDF (a restaurant's nutrition table, say) goes to the model as its text: say which items you want.")
                        .font(.callout).foregroundStyle(.secondary)
                }
                if !proposal.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Proposal").font(.headline)
                        ForEach(Array(proposal.enumerated()), id: \.offset) { index, entry in
                            HStack {
                                VStack(alignment: .leading) {
                                    Text(entry.food.name)
                                    Text(amountText(entry)).font(.caption).foregroundStyle(.secondary)
                                    if let note = entry.note, !note.isEmpty {
                                        Text(note).font(.caption2).foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                Text(Format.number(entry.energy, decimals: 0)).monospacedDigit()
                                Menu {
                                    Button("Change the amount") { editing = index }
                                    Button("Remove", role: .destructive) { proposal.remove(at: index) }
                                } label: {
                                    Image(systemName: "ellipsis.circle")
                                }
                            }
                            .padding(8)
                            .background(.background.secondary, in: RoundedRectangle(cornerRadius: 10))
                        }
                        GroupPicker(groups: groups, group: $group)
                        AsyncButton {
                            await accept()
                        } label: {
                            Label("Log \(proposal.count) on the diary", systemImage: "checkmark.circle.fill")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                    }
                }
            }
            .navigationTitle("Log by words")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { Drafts.remove(draftKey); dismiss() } } }
            .keepsDraft(draftKey, title: "", value: LogDraft(group: group, conversation: conversation, proposal: proposal)) { draft in
                group = draft.group
                conversation = draft.conversation
                proposal = draft.proposal
            }
            .sheet(item: Binding(get: { editing.map { EditIndex(index: $0) } }, set: { editing = $0?.index })) { edit in
                let entry = proposal[edit.index]
                PickAmountView(food: entry.food, amount: entry.amount, portion: entry.portion) { amount, portion in
                    var changed = proposal[edit.index]
                    changed.amount = amount
                    changed.portion = portion
                    changed.amountText = nil
                    if let factor = changed.food.factor(amount: amount, portion: portion) {
                        changed.grams = changed.food.grams(amount: amount, portion: portion)
                        changed.energy = changed.food.energy.map { $0 * factor }
                        changed.protein = changed.food.protein.map { $0 * factor }
                        changed.carbs = changed.food.carbs.map { $0 * factor }
                        changed.fat = changed.food.fat.map { $0 * factor }
                    }
                    proposal[edit.index] = changed
                    editing = nil
                }
            }
        }
    }

    /// The conversation and its proposal, kept until they are logged or closed.
    private struct LogDraft: Codable, Equatable {
        var group: String
        var conversation: Conversation
        var proposal: [ProposedEntry]
    }

    private var draftKey: String { "chat.log." + day }

    private func amountText(_ entry: ProposedEntry) -> String {
        // the server writes the amount as the web shows it; the app's own text only when it sends none
        if let said = entry.amountText, !said.isEmpty { return said }
        if let portion = entry.food.portion(entry.portion) {
            return Format.number(entry.amount) + " × " + portion.name + (entry.grams.map { " (" + Format.grams($0) + ")" } ?? "")
        }
        return Format.number(entry.amount) + " " + entry.food.baseUnit
    }

    private var inputs: [ProposedInput] {
        proposal.map { ProposedInput(food: $0.food.id, amount: $0.amount, portion: $0.portion, amountText: $0.amountText, note: $0.note) }
    }

    private func send(_ text: String, _ photos: [Data], _ documents: [DocumentInput]) async {
        conversation.user(text, photos, documents)
        let request = LogRequest(day: day, mealGroup: group.isEmpty ? nil : group, messages: conversation.messages,
                                 proposal: proposal.isEmpty ? nil : inputs)
        do {
            let answer = try await model.api.assistantLog(request)
            conversation.assistant(answer.text)
            proposal = answer.proposal
        } catch {
            conversation.messages.removeLast()
            model.report(error)
        }
    }

    private func accept() async {
        let request = AcceptRequest(day: day, mealGroup: group.isEmpty ? nil : group, proposal: inputs)
        if await model.attempt({ model.logged(try await model.api.acceptProposal(request)) }) {
            Drafts.remove(draftKey)
            model.diaryChanged()
            dismiss()
        }
    }
}

private struct EditIndex: Identifiable {
    let index: Int
    var id: Int { index }
}

// MARK: foods from label photos

/// Photos of labels (and words): the model finds the foods or creates them with the label's values.
struct FoodsFromPhotosView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var conversation = Conversation()
    @State private var created: [FoodSummary] = []
    /// Picks one of the foods made (a recipe's new ingredient); without it they open.
    var use: ((FoodSummary) -> Void)? = nil

    var body: some View {
        NomdNavigation {
            ChatPanel(conversation: conversation, placeholder: "Anything the photos don't show", send: send) {
                if conversation.messages.isEmpty {
                    Text("Add photos of a product: the front, the nutrition table, the barcode. The model makes the food with the values it reads; it never guesses a value.")
                        .font(.callout).foregroundStyle(.secondary)
                    Text("A PDF (a restaurant's nutrition table, say) goes to the model as its text: say which items you want.")
                        .font(.callout).foregroundStyle(.secondary)
                }
                if !created.isEmpty {
                    VStack(alignment: .leading) {
                        Text("Made").font(.headline)
                        ForEach(created, id: \.id) { food in
                            if let use {
                                HStack {
                                    NavigationLink { FoodDetailView(id: food.id) } label: { FoodRow(food: food) }
                                        .buttonStyle(.plain)
                                    Button("Use") {
                                        use(food)
                                        dismiss()
                                    }
                                    .buttonStyle(.borderedProminent)
                                }
                            } else {
                                NavigationLink { FoodDetailView(id: food.id) } label: { FoodRow(food: food) }
                                    .buttonStyle(.plain)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Foods from photos")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
    }

    private func send(_ text: String, _ photos: [Data], _ documents: [DocumentInput]) async {
        conversation.user(text, photos, documents)
        do {
            let answer = try await model.api.assistantFoods(FoodsRequest(messages: conversation.messages))
            conversation.assistant(answer.text)
            for food in answer.created where !created.contains(where: { $0.id == food.id }) {
                created.append(food)
            }
        } catch {
            conversation.messages.removeLast()
            model.report(error)
        }
    }
}

// MARK: asking about the diary

struct DayChatView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let day: String
    @State private var conversation = Conversation()

    private var draftKey: String { "chat.day." + day }

    var body: some View {
        NomdNavigation {
            ChatPanel(conversation: conversation, placeholder: "Ask about your diary", photos: false, draftKey: draftKey, send: send) {
                if conversation.messages.isEmpty {
                    Text("Ask anything about your diary: what you ate this week, which nutrients are low, what to eat tonight.")
                        .font(.callout).foregroundStyle(.secondary)
                }
                ProposedChanges(conversation: $conversation)
            }
            .navigationTitle("Ask")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { Drafts.remove(draftKey); dismiss() } } }
            .keepsDraft(draftKey, title: "", value: conversation) { conversation = $0 }
        }
    }

    private func send(_ text: String, _ photos: [Data], _ documents: [DocumentInput]) async {
        conversation.user(text, photos, documents)
        do {
            let answer = try await model.api.assistantChat(ChatRequest(day: day, messages: conversation.messages))
            conversation.assistant(answer.text)
            conversation.propose(answer.changes)
        } catch {
            conversation.messages.removeLast()
            model.report(error)
        }
    }
}
