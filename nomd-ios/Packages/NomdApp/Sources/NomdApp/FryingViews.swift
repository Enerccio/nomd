import NomdClient
import NomdProtocol
import SwiftUI

/// A recipe's deep frying as it is edited: the oil, what it weighed before and after frying (without the fryer), the
/// crumbs of the food left in it and the oil lost otherwise. The food took in what the oil lost, plus the crumbs (they
/// weigh on the oil after), less the loss; that much oil counts as an ingredient.
struct FryingEdit: Codable, Equatable {
    var on = false
    var oil: FoodSummary?
    var before: Double?
    var after: Double?
    var crumbs: Double?
    var loss: Double?
    var note: String?

    init() {}

    init(_ frying: Frying?) {
        guard let frying else { return }
        on = true
        oil = frying.oil
        before = frying.before
        after = frying.after
        crumbs = frying.crumbs
        loss = frying.loss
        note = frying.note
    }

    /// The oil the food took in, g: 0 until both weights are there.
    var uptake: Double {
        guard let before, let after else { return 0 }
        return max(0, before - after + (crumbs ?? 0) - (loss ?? 0))
    }

    /// As sent: an object without oil takes the frying away.
    var input: FryingInput {
        guard on, let oil else { return FryingInput() }
        return FryingInput(oil: oil.id, before: before, after: after, crumbs: crumbs, loss: loss, note: note)
    }

    /// What the preview of the values depends on.
    var key: String {
        "\(on)\(oil?.id ?? "")\(before ?? -1)\(after ?? -1)\(crumbs ?? -1)\(loss ?? -1)"
    }
}

/// The deep frying in the recipe editor: whether it was deep fried, in which oil, the weights and what the food took in.
struct FryingSection: View {
    @Binding var frying: FryingEdit
    /// The sheets of the oil and the estimate, presented by the editor (a sheet on a row of the form is lost when
    /// the row scrolls away).
    @Binding var choosingOil: Bool
    @Binding var estimating: Bool

    var body: some View {
        Section {
            Toggle("Deep fried", isOn: $frying.on)
            if frying.on {
                Button { choosingOil = true } label: {
                    HStack {
                        Text("Frying oil").foregroundStyle(Color.primary)
                        Spacer()
                        Text(frying.oil?.name ?? String(localized: "Choose")).foregroundStyle(Color.secondary)
                    }
                }
                .buttonStyle(.plain)
                .contentShape(Rectangle())
                NumberField(title: "Oil before frying", value: $frying.before, unit: "g")
                NumberField(title: "Oil after frying", value: $frying.after, unit: "g")
                NumberField(title: "Crumbs in the oil", value: $frying.crumbs, unit: "g")
                NumberField(title: "Oil lost otherwise", value: $frying.loss, unit: "g")
                if frying.before != nil && frying.after != nil {
                    Text(uptakeText).font(.callout)
                }
                if let note = frying.note, !note.isEmpty {
                    Text(note).font(.caption).foregroundStyle(.secondary)
                }
                Button { estimating = true } label: { Label("Estimate with AI", systemImage: "sparkles") }
                    .disabled(frying.before == nil || frying.after == nil)
            }
        } footer: {
            if frying.on {
                Text("Weigh the oil without the fryer before and after frying. The food took in what the oil lost, plus the crumbs left in it, less the oil that spattered or smoked; that much oil counts as an ingredient.")
            }
        }
    }

    private var uptakeText: String {
        let grams = Format.grams(frying.uptake)
        if let energy = frying.oil?.energy {
            return String(localized: "The food took in \(grams) of oil (\(Format.kcal(energy * frying.uptake / 100))).")
        }
        return String(localized: "The food took in \(grams) of oil.")
    }
}

/// Asks the model for a deep frying's crumbs and oil loss, from photos of the oil and the food and words.
struct FryingEstimateView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let draft: RecipeDraftInput
    let frying: FryingInput
    let estimated: (FryingEstimate) -> Void
    @State private var photos: [Data] = []
    @State private var words = ""
    @State private var answer: String?

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    Text("Add photos of the oil after frying (its sediment), the skimmer and the fried food, and say what you fried and how. The model estimates the crumbs left in the oil and the oil lost otherwise; check them before saving.")
                        .font(.callout).foregroundStyle(.secondary)
                    #if canImport(UIKit)
                    PhotoStrip(photos: $photos)
                    PhotoButton(add: { photos += $0 }) { Label("Add photos", systemImage: "camera") }
                    #endif
                    TextField("What you fried and how", text: $words, axis: .vertical).lineLimit(2...5)
                }
                if let answer {
                    Section { Text(answer) }
                }
            }
            .navigationTitle("Estimate with AI")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Estimate") { await ask() }
                }
            }
        }
    }

    private func ask() async {
        let text = words.trimmingCharacters(in: .whitespacesAndNewlines)
        let message = ChatMessage(role: "user", text: text.isEmpty ? "No description: estimate from what you have." : text,
                                  images: photos.isEmpty ? nil : photos)
        var result: FryingEstimate?
        let ok = await model.attempt {
            result = try await model.api.assistantFrying(FryingRequest(draft: draft, frying: frying, message: message))
        }
        guard ok, let result else { return }
        if result.crumbs != nil, result.loss != nil {
            estimated(result)
            dismiss()
        } else {
            answer = result.text
        }
    }
}
