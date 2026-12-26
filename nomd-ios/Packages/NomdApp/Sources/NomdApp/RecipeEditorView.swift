import NomdClient
import NomdProtocol
import SwiftUI

/// An ingredient being edited.
struct EditIngredient: Identifiable, Equatable {
    let id = UUID()
    var food: FoodSummary
    var amount: Double
    var portion: String?

    var input: IngredientInput { IngredientInput(food: food.id, amount: amount, portion: portion) }

    var grams: Double? { food.grams(amount: amount, portion: portion) }
}

/// A recipe by weight: its ingredients, the final weight (weighed in a pot of the kitchenware, less the pot and its lid),
/// its portions; with the assistant, which changes it from words and photos of the scale.
struct RecipeEditorView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let recipe: Food?
    @State private var name: String
    @State private var category: String
    @State private var notes: String
    @State private var ingredients: [EditIngredient]
    @State private var finalWeight: Double?
    @State private var portions: [Portion]
    @State private var defaultPortion: String?
    @State private var frying: FryingEdit
    @State private var choosingOil = false
    @State private var estimatingFrying = false
    @State private var preview: RecipePreview?
    @State private var adding = false
    @State private var editing: EditIngredient?
    @State private var weighing = false
    @State private var assistant = false
    @State private var conversation = Conversation()

    init(recipe: Food?) {
        self.recipe = recipe
        _name = State(initialValue: recipe?.name ?? "")
        _category = State(initialValue: recipe?.category ?? "")
        _notes = State(initialValue: recipe?.notes ?? "")
        _ingredients = State(initialValue: (recipe?.ingredients ?? []).map {
            EditIngredient(food: $0.food, amount: $0.amount ?? $0.grams ?? 0, portion: $0.portion)
        })
        _finalWeight = State(initialValue: recipe?.finalWeight)
        _portions = State(initialValue: recipe?.portions ?? [])
        _defaultPortion = State(initialValue: recipe?.defaultPortion)
        _frying = State(initialValue: FryingEdit(recipe?.frying))
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    TextField("Name", text: $name)
                    TextField("Category", text: $category)
                }
                Section {
                    ForEach(ingredients) { ingredient in
                        Button { editing = ingredient } label: {
                            HStack {
                                VStack(alignment: .leading) {
                                    Text(ingredient.food.name)
                                    // a portion (or a unit of a supplement) says what it was; plain grams are on the right already
                                    if let portion = ingredient.food.portion(ingredient.portion) {
                                        Text(Format.number(ingredient.amount) + " × " + portion.name)
                                            .font(.caption).foregroundStyle(.secondary)
                                    } else if ingredient.grams == nil {
                                        Text(Format.number(ingredient.amount) + " " + ingredient.food.baseUnit)
                                            .font(.caption).foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                if let grams = ingredient.grams {
                                    Text(Format.grams(grams)).foregroundStyle(.secondary).monospacedDigit()
                                }
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                    .onDelete { ingredients.remove(atOffsets: $0) }
                    .onMove { ingredients.move(fromOffsets: $0, toOffset: $1) }
                    Button { adding = true } label: { Label("Add an ingredient", systemImage: "plus") }
                } header: {
                    Text("Ingredients")
                } footer: {
                    Text("Tap an ingredient to change its amount; swipe it to the left to take it out.")
                }
                Section {
                    NumberField(title: "Final weight", value: $finalWeight, unit: "g")
                    Button { weighing = true } label: { Label("Weighed in a pot", systemImage: "scalemass") }
                } footer: {
                    Text("What the cooked recipe weighs; the difference from the raw weight is counted as water. Empty: the raw weight.")
                }
                FryingSection(frying: $frying, choosingOil: $choosingOil, estimating: $estimatingFrying)
                PortionsSection(portions: $portions, defaultPortion: $defaultPortion, byCount: true)
                Section {
                    if let preview {
                        ValueRow(title: "Raw weight", value: Format.grams(preview.rawWeight))
                        ValueRow(title: "Final weight", value: Format.grams(preview.finalWeight ?? preview.rawWeight))
                        ValueRow(title: "Whole recipe", value: Format.kcal(preview.totals.value("energy")))
                        VStack(alignment: .leading) {
                            Text("Per 100 g").font(.caption).foregroundStyle(.secondary)
                            MacroLine(energy: preview.per100.value("energy"), protein: preview.per100.value("protein"),
                                      carbs: preview.per100.value("carbs"), fat: preview.per100.value("fat"))
                        }
                    } else {
                        Text("Add ingredients to see the values.").foregroundStyle(.secondary)
                    }
                } header: {
                    Text("Values")
                }
                Section("Notes") {
                    TextField("Notes", text: $notes, axis: .vertical).lineLimit(2...6)
                }
            }
            .navigationTitle(recipe == nil ? "New recipe" : "Change the recipe")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { await save() }
                        .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty || ingredients.isEmpty)
                }
                ToolbarItem(placement: .bottomBar) {
                    Button { assistant = true } label: { Label("Assistant", systemImage: "sparkles") }
                }
            }
            .task { await restoreConversation() }
            .keepsDraft(draftKey, title: name.isEmpty ? String(localized: "New recipe") : name, value: draft) { apply($0) }
            .task(id: previewKey) {
                try? await Task.sleep(for: .milliseconds(400))
                guard !Task.isCancelled else { return }
                await loadPreview()
            }
            .sheet(isPresented: $choosingOil) {
                FoodSearchView(mode: .choose(title: "Frying oil") { frying.oil = $0 })
            }
            .sheet(isPresented: $estimatingFrying) {
                FryingEstimateView(draft: assistantDraft, frying: frying.input) { estimate in
                    frying.crumbs = estimate.crumbs
                    frying.loss = estimate.loss
                    frying.note = estimate.reason
                }
            }
            .sheet(isPresented: $adding) {
                FoodSearchView(mode: .pick(title: "Ingredient", creates: true) { food, amount, portion in
                    ingredients.append(EditIngredient(food: food, amount: amount, portion: portion))
                })
            }
            .sheet(item: $editing) { ingredient in
                PickAmountView(food: ingredient.food, amount: ingredient.amount, portion: ingredient.portion) { amount, portion in
                    if let index = ingredients.firstIndex(where: { $0.id == ingredient.id }) {
                        ingredients[index].amount = amount
                        ingredients[index].portion = portion
                    }
                    editing = nil
                }
            }
            .sheet(isPresented: $weighing) {
                WeighSheet { weight in
                    finalWeight = weight
                    weighing = false
                }
            }
            .sheet(isPresented: $assistant) {
                NomdNavigation {
                    ChatPanel(conversation: conversation,
                              placeholder: "Add 200 g of rice, the pot weighs…",
                              draftKey: "recipe-chat." + (recipe?.id ?? "new"), send: askAssistant) {
                        if conversation.messages.isEmpty {
                            Text("Tell the assistant what goes into the recipe, or add photos of the scale with an ingredient, a package or the pot. It changes the recipe here; you save it. Weights come from the scale or your words, never guesses.")
                                .font(.callout).foregroundStyle(.secondary)
                            Text("A PDF (a restaurant's nutrition table, say) goes to the model as its text: say which items you want.")
                                .font(.callout).foregroundStyle(.secondary)
                        }
                        ProposedChanges(conversation: $conversation)
                    }
                    .navigationTitle("Recipe assistant")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Clear") { Task { await clearConversation() } }
                                .disabled(conversation.messages.isEmpty)
                        }
                        ToolbarItem(placement: .confirmationAction) { Button("Done") { assistant = false } }
                    }
                }
            }
        }
        .interactiveDismissDisabled()
    }

    private var previewKey: String {
        ingredients.map { "\($0.food.id)\($0.amount)\($0.portion ?? "")" }.joined() + "\(finalWeight ?? 0)" + frying.key
    }

    /// The fields kept while they are not saved.
    struct Draft: Codable, Equatable {
        struct Ingredient: Codable, Equatable {
            var food: FoodSummary
            var amount: Double
            var portion: String?
        }
        var name, category, notes: String
        var ingredients: [Ingredient]
        var finalWeight: Double?
        var portions: [Portion]
        var defaultPortion: String?
        var frying: FryingEdit
    }

    /// The draft of a recipe (`recipe.<id>`) or of a new one (`recipe.new`).
    static func draftKey(_ recipe: Food?) -> String { "recipe." + (recipe?.id ?? "new") }

    private var draftKey: String { Self.draftKey(recipe) }

    private var draft: Draft {
        Draft(name: name, category: category, notes: notes,
              ingredients: ingredients.map { Draft.Ingredient(food: $0.food, amount: $0.amount, portion: $0.portion) },
              finalWeight: finalWeight, portions: portions, defaultPortion: defaultPortion, frying: frying)
    }

    private func apply(_ draft: Draft) {
        name = draft.name
        category = draft.category
        notes = draft.notes
        ingredients = draft.ingredients.map { EditIngredient(food: $0.food, amount: $0.amount, portion: $0.portion) }
        finalWeight = draft.finalWeight
        portions = draft.portions
        defaultPortion = draft.defaultPortion
        frying = draft.frying
    }

    private var input: RecipeInput {
        RecipeInput(name: name, category: category, notes: notes, portions: portions.filled,
                    defaultPortion: portions.filled.defaultKey(defaultPortion),
                    finalWeight: finalWeight ?? 0, ingredients: ingredients.map(\.input), frying: frying.input)
    }

    /// The recipe as it stands, as the models are told it.
    private var assistantDraft: RecipeDraftInput {
        RecipeDraftInput(name: name.isEmpty ? nil : name, ingredients: ingredients.map(\.input), finalWeight: finalWeight,
                         portions: portions)
    }

    private func loadPreview() async {
        guard !ingredients.isEmpty else { preview = nil; return }
        preview = try? await model.api.previewRecipe(RecipeInput(finalWeight: finalWeight, ingredients: ingredients.map(\.input),
                                                                 frying: frying.input))
    }

    private func save() async {
        let ok = await model.attempt {
            if let recipe {
                _ = try await model.api.changeRecipe(recipe.id, input)
            } else {
                // the conversation held while the recipe was not saved becomes the recipe's
                _ = try await model.api.createRecipe(input, adoptChat: !conversation.messages.isEmpty)
            }
        }
        if ok {
            Drafts.remove(draftKey)
            dismiss()
        }
    }

    /// The conversation the server kept (the assistant may have been open before the app was closed).
    private func restoreConversation() async {
        guard conversation.messages.isEmpty, let kept = try? await model.api.recipeChat(recipe?.id) else { return }
        guard conversation.messages.isEmpty else { return }
        conversation.messages = kept.messages.map { message in
            var text = message.text
            if message.role == "user", message.photos > 0 {
                text += (text.isEmpty ? "" : "\n\n") + String(localized: "(photos sent earlier)")
            }
            return ChatMessage(role: message.role, text: text)
        }
    }

    private func clearConversation() async {
        if await model.attempt({ try await model.api.clearRecipeChat(recipe?.id) }) {
            conversation = Conversation()
        }
    }

    private func askAssistant(_ text: String, _ photos: [Data], _ documents: [DocumentInput]) async {
        conversation.user(text, photos, documents)
        let draft = RecipeDraftInput(name: name.isEmpty ? nil : name, ingredients: ingredients.map(\.input), finalWeight: finalWeight,
                                     portions: portions)
        do {
            let answer = try await model.api.assistantRecipe(RecipeRequest(recipe: recipe?.id, draft: draft, messages: conversation.messages))
            conversation.assistant(answer.text)
            conversation.propose(answer.changes)
            let changed = answer.draft
            if let newName = changed.name, !newName.isEmpty { name = newName }
            ingredients = changed.ingredients.map {
                EditIngredient(food: $0.food, amount: $0.amount ?? $0.grams ?? 0, portion: $0.portion)
            }
            finalWeight = changed.finalWeight
            portions = changed.portions
        } catch {
            conversation.messages.removeLast()
            model.report(error)
        }
    }
}
