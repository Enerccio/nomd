import SwiftUI

/// The sync with Apple Health: on or off, the first day read, writing the nutrition, the last sync.
struct HealthView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let health = model.health
        Form {
            Section {
                Toggle("Sync with Apple Health", isOn: Binding(get: { health.enabled }, set: { on in
                    Task { await health.setEnabled(on) }
                }))
            } footer: {
                Text("Weight, body fat, blood pressure, heart rate, HRV, blood oxygen, breathing, sleep and workouts are read from Health and kept in nomd, also what Garmin Connect, a watch or a scale write there. Changes in Health follow for a week.")
            }
            if health.enabled {
                Section {
                    DatePicker("Read from", selection: Binding(get: { health.since }, set: { health.setSince($0) }),
                               in: ...Date(), displayedComponents: .date)
                } footer: {
                    Text("Data before this day is not read. Keep it after the last day of an import (Cronometer) so measurements are not there twice.")
                }
                Section {
                    Toggle("Write nutrition to Health", isOn: Binding(get: { health.writesNutrition }, set: { on in
                        Task { await health.setWritesNutrition(on) }
                    }))
                } footer: {
                    Text("Each day's energy, macronutrients, vitamins and minerals, for other apps; each sync writes the last two weeks.")
                }
                Section {
                    AsyncButton("Sync now") { await health.sync(interactive: true) }
                        .disabled(health.syncing)
                    if let last = health.lastSync {
                        ValueRow(title: "Last sync", value: last.formatted(date: .abbreviated, time: .shortened))
                    }
                    if let result = health.lastResult {
                        Text(result).font(.caption).foregroundStyle(.secondary)
                    }
                    if let error = health.lastError {
                        Text(error).font(.caption).foregroundStyle(.red)
                    }
                }
            }
        }
        .navigationTitle("Apple Health")
    }
}
