import NomdClient
import NomdProtocol
import SwiftUI

/// Searches the diary's food: words of the food's name, a range of days, a meal, a macronutrient's amount, back or
/// forward from a day; the entries found with their days, by the day closest to today or by name. Tapping one shows its day.
struct DiarySearchView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    /// The user's meal groups (Other last, key "").
    let groups: [MealGroup]
    /// Shows a day of the diary.
    let open: (String) -> Void

    @State private var text = ""
    @State private var useFrom = false
    @State private var from = Date()
    @State private var useTo = false
    @State private var to = Date()
    /// nil: any meal; "": Other.
    @State private var meal: String?
    /// nil: no nutrient's amount.
    @State private var nutrient: String?
    @State private var min: Double?
    @State private var max: Double?
    @State private var forward = false
    @State private var byName = false
    @State private var results: [DiaryEntry]?
    @State private var searching = false

    /// The nutrients searched by their amount: the macronutrients, with their units.
    private static let nutrients: [(code: String, name: LocalizedStringKey, unit: String)] = [
        ("energy", "Energy", "kcal"), ("protein", "Protein", "g"), ("carbs", "Carbs", "g"), ("fat", "Fat", "g"),
        ("fiber", "Fiber", "g"), ("sugars", "Sugars", "g"),
    ]

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    TextField("Words of the food's name or brand", text: $text)
                        .textInputAutocapitalization(.never)
                        .submitLabel(.search)
                        .onSubmit { Task { await search() } }
                    Toggle("From", isOn: $useFrom.animation())
                    if useFrom {
                        DatePicker("First day", selection: $from, displayedComponents: .date)
                    }
                    Toggle("To", isOn: $useTo.animation())
                    if useTo {
                        DatePicker("Last day", selection: $to, displayedComponents: .date)
                    }
                    Picker("Meal", selection: $meal) {
                        Text("Any").tag(String?.none)
                        ForEach(groups, id: \.key) { group in
                            if group.key.isEmpty {
                                Text("Other").tag(String?.some(""))
                            } else {
                                Text(group.name).tag(String?.some(group.key))
                            }
                        }
                    }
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
                }
                Section {
                    Toggle("Search forward", isOn: $forward)
                    Picker("Sort by", selection: $byName) {
                        Text("Closest day").tag(false)
                        Text("Name").tag(true)
                    }
                    .onChange(of: byName) { if results != nil { Task { await search() } } }
                    AsyncButton("Search") { await search() }
                } footer: {
                    Text("Searches back from the last day (else today); forward, from the first day (else today) onwards.")
                }
                if let results {
                    Section {
                        ForEach(results, id: \.id) { entry in
                            Button {
                                open(entry.day)
                                dismiss()
                            } label: {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(dayText(entry.day) + " · " + mealName(entry.mealGroup))
                                        .font(.caption).foregroundStyle(.secondary)
                                    EntryRow(entry: entry)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    } header: {
                        Text("\(results.count) entries found")
                    }
                }
            }
            .overlay { if searching { ProgressView() } }
            .navigationTitle("Search the diary")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
            }
        }
    }

    private func search() async {
        var search = NomdClient.DiarySearch()
        search.text = text
        search.from = useFrom ? Days.local(from) : nil
        search.to = useTo ? Days.local(to) : nil
        search.mealGroup = meal.map { $0.isEmpty ? "Other" : $0 }
        search.nutrient = nutrient
        search.min = nutrient == nil ? nil : min
        search.max = nutrient == nil ? nil : max
        search.forward = forward
        search.sort = byName ? "name" : "date"
        search.limit = 200
        searching = true
        defer { searching = false }
        _ = await model.attempt {
            results = try await model.api.searchDiary(search)
        }
    }

    private func dayText(_ day: String) -> String {
        Days.picker(day).formatted(date: .abbreviated, time: .omitted)
    }

    private func mealName(_ key: String?) -> String {
        guard let key, !key.isEmpty else { return String(localized: "Other") }
        return groups.first(where: { $0.key == key })?.name ?? key
    }
}
