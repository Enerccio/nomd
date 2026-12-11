import Charts
import NomdClient
import NomdProtocol
import SwiftUI

// MARK: body and daily energy

/// The body and the daily calorie limit: what the user sets and what it computes (BMR, TDEE, the limit, the target day).
struct ProfileView: View {
    @Environment(AppModel.self) private var model
    @State private var profile: Profile?
    @State private var input = ProfileInput()
    @State private var manualLimit: Double?
    @State private var changed = false
    @State private var weighing = false

    var body: some View {
        Form {
            if let profile {
                Section {
                    choice("Sex", model.catalog?.sexes ?? [], $input.sex)
                    NumberField(title: "Age", value: intBinding($input.age), unit: String(localized: "years"))
                    NumberField(title: "Height", value: $input.height, unit: input.heightUnit == "in" ? "in" : "cm")
                    ValueRow(title: "Weight", value: profile.weight.map { Format.number($0) + " kg" } ?? "–")
                    if let fat = profile.bodyFat { ValueRow(title: "Body fat", value: Format.number(fat) + " %") }
                    Button("Record the weight") { weighing = true }
                    NumberField(title: "Target weight", value: $input.targetWeight, unit: "kg")
                    NumberField(title: "Lean body mass", value: $input.leanMass, unit: "kg")
                } header: {
                    Text("Body")
                } footer: {
                    Text("Lean body mass: your own, from a DEXA scan for example. Empty: from your latest body fat, or estimated. The diary assistant counts protein per kg on it when you are obese.")
                }
                Section("Energy") {
                    choice("BMR formula", model.catalog?.bmrFormulas ?? [], $input.bmrFormula)
                    if input.bmrFormula == "custom" {
                        NumberField(title: "Your BMR", value: $input.customBmr, unit: "kcal")
                    }
                    Toggle("Count TDEE from activity", isOn: boolBinding($input.computeTdee))
                    if input.computeTdee == true {
                        choice("Activity", model.catalog?.activityLevels ?? [], $input.activityLevel)
                    }
                    Toggle("Exercise is not in the budget", isOn: boolBinding($input.exerciseNotBudgeted))
                }
                Section {
                    Toggle("Limit from the target weight", isOn: boolBinding($input.automaticCalories))
                    if input.automaticCalories == true {
                        NumberField(title: "Deficit or surplus a day", value: $input.calorieChange, unit: "kcal")
                    } else {
                        NumberField(title: "Daily limit", value: $manualLimit, unit: "kcal")
                    }
                } header: {
                    Text("Daily calorie limit")
                } footer: {
                    if input.automaticCalories == true && !profile.automaticPossible {
                        Text("The automatic limit needs the weight, the target weight and a weekly change.")
                    }
                }
                Section {
                    NumberField(title: "Water goal", value: $input.waterGoal, unit: "ml")
                    NumberField(title: "Size of a glass", value: $input.waterGlass, unit: "ml")
                } header: {
                    Text("Water")
                } footer: {
                    if input.waterGoal == nil, let recommended = profile.waterRecommended {
                        Text("Recommended for your body: \(Format.number(recommended, decimals: 0)) ml a day. Leave the goal empty to use it.")
                    }
                }
                Section("Computed") {
                    ValueRow(title: "BMR", value: Format.kcal(profile.bmr))
                    ValueRow(title: "TDEE", value: Format.kcal(profile.tdee))
                    ValueRow(title: "Daily limit", value: Format.kcal(profile.limit))
                    if let balance = profile.balance { ValueRow(title: "Balance", value: Format.kcal(balance)) }
                    if let target = profile.targetDay { ValueRow(title: "Target weight on", value: target) }
                    if profile.targetUnreachable { Text("The target can't be reached at this pace.").foregroundStyle(.orange) }
                    ForEach(profile.equations, id: \.formula) { equation in
                        ValueRow(title: formulaName(equation.formula), value: Format.kcal(equation.kcal))
                    }
                }
            } else {
                ProgressView()
            }
        }
        .navigationTitle("Body and energy")
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                AsyncButton("Save") {
                    await model.attempt {
                        set(try await model.api.saveProfile(sent))
                        changed = false
                    }
                }
                .disabled(!changed)
            }
        }
        .task { await load() }
        .task(id: changed ? "\(input)\(manualLimit ?? -1)" : "") {
            guard changed else { return }
            try? await Task.sleep(for: .milliseconds(500))
            guard !Task.isCancelled, let preview = try? await model.api.previewProfile(sent) else { return }
            profile = preview
        }
        .onChange(of: "\(input)\(manualLimit ?? -1)") { old, _ in
            if profile != nil && !old.isEmpty { changed = true }
        }
        .sheet(isPresented: $weighing, onDismiss: { Task { await load() } }) { WeightSheet() }
    }

    private var sent: ProfileInput {
        var sent = input
        sent.manualLimit = input.automaticCalories == true ? nil : manualLimit
        // an empty field clears the setting: the server reads 0 as "none" (a field left out keeps its value)
        sent.waterGoal = input.waterGoal ?? 0
        sent.waterGlass = input.waterGlass ?? 0
        return sent
    }

    /// The name of a BMR formula in the user's language.
    private func formulaName(_ code: String) -> String {
        model.catalog?.bmrFormulas.first { $0.code == code }?.name ?? code
    }

    private func choice(_ title: LocalizedStringKey, _ choices: [Choice], _ value: Binding<String?>) -> some View {
        Picker(title, selection: value) {
            Text("–").tag(String?.none)
            ForEach(choices, id: \.code) { Text($0.name).tag(Optional($0.code)) }
        }
    }

    private func intBinding(_ value: Binding<Int?>) -> Binding<Double?> {
        Binding(get: { value.wrappedValue.map(Double.init) }, set: { value.wrappedValue = $0.map { Int($0.rounded()) } })
    }

    private func boolBinding(_ value: Binding<Bool?>) -> Binding<Bool> {
        Binding(get: { value.wrappedValue ?? false }, set: { value.wrappedValue = $0 })
    }

    private func load() async {
        do { set(try await model.api.profile()) } catch { model.report(error) }
    }

    private func set(_ profile: Profile) {
        self.profile = profile
        input = ProfileInput(sex: profile.sex, age: profile.age, height: profile.height, heightUnit: profile.heightUnit,
                             weightUnit: profile.weightUnit, targetWeight: profile.targetWeight, leanMass: profile.leanMass, bmrFormula: profile.bmrFormula,
                             customBmr: profile.customBmr, computeTdee: profile.computeTdee, activityLevel: profile.activityLevel,
                             exerciseNotBudgeted: profile.exerciseNotBudgeted, automaticCalories: profile.automaticCalories,
                             calorieChange: profile.calorieChange, waterGoal: profile.waterGoal,
                             waterGlass: profile.waterGlass == 250 ? nil : profile.waterGlass)
        manualLimit = profile.automaticCalories ? nil : profile.limit
        changed = false
    }
}

/// Records the weight (kg) and the body fat measured now.
struct WeightSheet: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var weight: Double?
    @State private var fat: Double?

    var body: some View {
        NomdNavigation {
            Form {
                NumberField(title: "Weight", value: $weight, unit: "kg")
                NumberField(title: "Body fat", value: $fat, unit: "%")
            }
            .navigationTitle("Weight")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") {
                        guard let weight else { return }
                        if await model.attempt({ _ = try await model.api.recordWeight(WeightInput(weight: weight, bodyFat: fat)) }) {
                            model.diaryChanged()
                            dismiss()
                        }
                    }
                    .disabled(weight == nil)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

// MARK: targets

/// The nutrient targets (set in the web): minimum, maximum and the upper limit.
struct TargetsView: View {
    @Environment(AppModel.self) private var model
    @State private var targets: [Target] = []

    var body: some View {
        List(targets, id: \.nutrient) { target in
            VStack(alignment: .leading, spacing: 2) {
                Text(model.nutrientName(target.nutrient))
                let unit = " " + model.nutrientUnit(target.nutrient)
                Text([target.minimum.map { String(localized: "min \(Format.number($0) + unit)") }, target.maximum.map { String(localized: "max \(Format.number($0) + unit)") },
                      target.upperLimit.map { String(localized: "upper limit \(Format.number($0) + unit)") }].compactMap { $0 }.joined(separator: " · "))
                    .font(.caption).foregroundStyle(.secondary)
            }
        }
        .overlay {
            if targets.isEmpty { ContentUnavailableView("No targets", systemImage: "target", description: Text("Targets are set in the web.")) }
        }
        .navigationTitle("Nutrient targets")
        .task {
            do { targets = try await model.api.targets() } catch { model.report(error) }
        }
    }
}

// MARK: statistics

struct StatisticsView: View {
    @Environment(AppModel.self) private var model
    @State private var range = 30
    @State private var nutrient = "energy"
    @State private var nutrients: Series?
    @State private var trend: WeightTrend?
    @State private var burned: Series?
    @State private var streaks: Streaks?
    @State private var limit: Double?

    var body: some View {
        NomdNavigation {
            List {
                Picker("Range", selection: $range) {
                    Text("Week").tag(7)
                    Text("Month").tag(30)
                    Text("3 months").tag(90)
                    Text("Year").tag(365)
                }
                .pickerStyle(.segmented)
                .listRowBackground(Color.clear)
                .listRowInsets(EdgeInsets())
                Section {
                    NavigationLink {
                        ReviewsView()
                    } label: {
                        Label("Reviews", systemImage: "text.magnifyingglass")
                    }
                }
                if let streaks {
                    Section {
                        HStack {
                            stat("\(streaks.current)", "days in a row")
                            stat("\(streaks.longest)", "longest run")
                            stat("\(streaks.finished)", "days finished")
                        }
                    }
                }
                Section {
                    Picker("Nutrient", selection: $nutrient) {
                        ForEach((model.catalog?.nutrients ?? []).filter { $0.own != true }, id: \.code) { Text($0.name).tag($0.code) }
                    }
                    if let points = nutrients?.points, !points.isEmpty {
                        let unit = model.nutrientUnit(nutrient)
                        Chart {
                            ForEach(points, id: \.day) { point in
                                BarMark(x: .value("Day", Days.picker(point.day), unit: .day), y: .value(unit, point.value))
                                    .cornerRadius(3)
                            }
                            if nutrient == "energy", let limit {
                                RuleMark(y: .value("Limit", limit)).lineStyle(StrokeStyle(lineWidth: 1, dash: [4]))
                                    .foregroundStyle(.secondary)
                                    .annotation(position: .top, alignment: .leading) {
                                        Text("limit").font(.caption2).foregroundStyle(.secondary)
                                    }
                            }
                        }
                        .frame(height: 200)
                        Text("Average \(Format.number(points.map(\.value).reduce(0, +) / Double(points.count))) \(unit) a day logged")
                            .font(.caption).foregroundStyle(.secondary)
                    } else {
                        Text("Nothing logged in this range.").foregroundStyle(.secondary)
                    }
                } header: {
                    Text("Nutrients")
                }
                if let trend, trend.trend != nil {
                    WeightTrendSection(trend: trend)
                }
                if let points = burned?.points, points.contains(where: { $0.value > 0 }) {
                    Section("Exercise") {
                        Chart(points, id: \.day) { point in
                            BarMark(x: .value("Day", Days.picker(point.day), unit: .day), y: .value("kcal", point.value)).cornerRadius(3)
                        }
                        .foregroundStyle(.orange)
                        .frame(height: 160)
                    }
                }
            }
            .navigationTitle("Statistics")
            .refreshable { await load() }
            .task(id: "\(range)\(nutrient)") { await load() }
        }
    }

    private func stat(_ value: String, _ label: LocalizedStringKey) -> some View {
        VStack {
            Text(value).font(.title2.bold()).monospacedDigit()
            Text(label).font(.caption2).foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
    }

    private func load() async {
        let to = Days.local(Date())
        let from = Days.adding(-(range - 1), to: to)
        do {
            nutrients = try await model.api.nutrientStatistics(from: from, to: to, nutrients: [nutrient]).series.first
            trend = try await model.api.weightTrend(from: from, to: to)
            burned = try await model.api.burnedStatistics(from: from, to: to)
            streaks = try await model.api.streaks()
            if limit == nil { limit = try? await model.api.profile().limit }
        } catch {
            model.report(error)
        }
    }
}

/// The weight trend of the statistics: the weigh-ins and their trend, the trend today, the change a week, the energy
/// really spent (from the trend and the finished days) next to the equation's, what eating the limit does, the weeks.
struct WeightTrendSection: View {
    let trend: WeightTrend

    var body: some View {
        Section {
            if trend.points.contains(where: { $0.reading != nil }) {
                chart
            } else {
                Text("No weigh-ins in this range.").foregroundStyle(.secondary)
            }
            LabeledContent {
                Text(Self.kg(trend.trend))
            } label: {
                Text("Trend")
                if let last = trend.lastReading {
                    Text("Last weigh-in \(Days.picker(last).formatted(date: .abbreviated, time: .omitted))")
                }
            }
            LabeledContent("Change per week") {
                if let change = trend.weeklyChange {
                    Text(Self.kg(change, signed: true))
                } else {
                    Text("Needs 4 weigh-ins over two weeks in the last four weeks").foregroundStyle(.secondary)
                }
            }
            if let estimate = trend.estimate {
                LabeledContent {
                    Text(Format.kcal(estimate.dailyEnergy))
                } label: {
                    Text("Daily energy from the trend")
                    Text("\(estimate.finishedDays) finished days, eaten \(Format.kcal(estimate.averageEaten)) a day")
                }
            } else {
                LabeledContent {
                    Text("–")
                } label: {
                    Text("Daily energy from the trend")
                    Text("Needs 10 finished days and 4 weigh-ins over two weeks in the last 28 days")
                }
            }
            if let equation = trend.equationDailyEnergy {
                LabeledContent("Daily energy by the equation", value: Format.kcal(equation))
            }
            if let limit = trend.limit, let change = trend.limitWeeklyChange {
                Text("Eating your limit of \(Format.kcal(limit)) a day changes your weight by \(Self.kg(change, signed: true)) a week, by the trend.")
                    .font(.caption).foregroundStyle(.secondary)
            }
            if !trend.weeks.isEmpty {
                NavigationLink("Weeks") { TrendWeeksView(weeks: trend.weeks) }
            }
        } header: {
            Text("Weight trend")
        } footer: {
            Text("The trend smooths the daily weigh-ins: each day it moves a tenth of the way to that day's reading. The daily energy from the trend is what you ate on the finished days of the last four weeks, less the energy the trend's change stands for (about 7,700 kcal a kilogram).")
        }
    }

    private var chart: some View {
        Chart {
            ForEach(trend.points.filter { $0.reading != nil }, id: \.day) { point in
                PointMark(x: .value("Day", Days.picker(point.day), unit: .day), y: .value("kg", point.reading ?? 0))
                    .symbolSize(18)
                    .foregroundStyle(by: .value("Series", String(localized: "Weigh-ins")))
            }
            ForEach(trend.points, id: \.day) { point in
                LineMark(x: .value("Day", Days.picker(point.day), unit: .day), y: .value("kg", point.trend))
                    .lineStyle(StrokeStyle(lineWidth: 2))
                    .foregroundStyle(by: .value("Series", String(localized: "Trend")))
            }
        }
        .chartYScale(domain: .automatic(includesZero: false))
        .frame(height: 200)
    }

    static func kg(_ value: Double?, signed: Bool = false) -> String {
        guard let value else { return "–" }
        let text = value.formatted(.number.precision(.fractionLength(signed ? 2 : 1))) + " kg"
        return signed && value > 0.005 ? "+" + text : text
    }
}

/// The weeks of the weight trend, the latest first.
struct TrendWeeksView: View {
    let weeks: [TrendWeek]

    var body: some View {
        List(weeks, id: \.start) { week in
            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text(Days.picker(week.start), format: .dateTime.day().month().year()).font(.headline)
                    Spacer()
                    Text(WeightTrendSection.kg(week.trend))
                    if let change = week.change {
                        Text(WeightTrendSection.kg(change, signed: true)).foregroundStyle(.secondary)
                    }
                }
                HStack {
                    Text("\(week.finishedDays) of 7 days finished")
                    Spacer()
                    if let eaten = week.averageEaten {
                        Text("eaten \(Format.kcal(eaten)) a day")
                    }
                }
                .font(.caption).foregroundStyle(.secondary)
                if let energy = week.dailyEnergy {
                    Text("Daily energy from the trend: \(Format.kcal(energy))").font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        .navigationTitle("Weeks")
    }
}
