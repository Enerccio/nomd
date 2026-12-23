import Charts
import NomdProtocol
import SwiftUI
#if canImport(QuickLook)
import QuickLook
#endif

/// Bloodwork: the blood test reports, the latest first, and the markers measured, each opening its history. A report
/// is entered by hand or read from photos or the lab's PDF by the language model, then checked and saved.
struct BloodworkView: View {
    @Environment(AppModel.self) private var model
    @State private var reports: [LabReport]?
    @State private var markers: [LabMarker] = []
    @State private var editing = false
    @State private var reading = false

    var body: some View {
        List {
            if let reports {
                if reports.isEmpty {
                    Text("No reports yet. Enter one by hand or read it from photos or the lab's PDF.")
                        .foregroundStyle(.secondary)
                } else {
                    Section("Reports") {
                        ForEach(reports, id: \.id) { report in
                            NavigationLink {
                                LabReportView(id: report.id ?? "", markers: markers) { await load() }
                            } label: {
                                LabReportRow(report: report)
                            }
                        }
                    }
                }
                let measured = markers.filter(\.measured)
                if !measured.isEmpty {
                    Section("Markers") {
                        ForEach(measured, id: \.code) { marker in
                            NavigationLink {
                                LabHistoryView(marker: marker)
                            } label: {
                                LabeledContent(marker.name, value: marker.categoryName)
                            }
                        }
                    }
                }
            } else {
                ProgressView()
            }
        }
        .navigationTitle("Bloodwork")
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Menu {
                    Button { editing = true } label: { Label("Enter by hand", systemImage: "square.and.pencil") }
                    Button { reading = true } label: { Label("Read from photos or a PDF", systemImage: "doc.viewfinder") }
                } label: {
                    Image(systemName: "plus")
                }
                .accessibilityLabel("Add a report")
            }
        }
        .sheet(isPresented: $editing) {
            NavigationStack {
                LabReportEditor(id: nil, report: nil, files: [], markers: markers) { _ in await load() }
            }
        }
        .sheet(isPresented: $reading) {
            NavigationStack {
                BloodworkReadView(markers: markers) { await load() }
            }
        }
        .refreshable { await load() }
        .task { await load() }
    }

    private func load() async {
        do {
            async let list = model.api.labReports()
            async let all = model.api.labMarkers()
            reports = try await list
            markers = try await all
        } catch {
            model.report(error)
        }
    }
}

/// A report in the list: the day, the lab, how many results and how many outside their range.
struct LabReportRow: View {
    let report: LabReport

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(Lab.day(report.day, time: report.time))
            HStack {
                if let lab = report.lab { Text(lab) }
                Text("\(report.resultCount) results")
                if report.outOfRange > 0 {
                    Text("\(report.outOfRange) out of range").foregroundStyle(.red)
                }
            }
            .font(.caption).foregroundStyle(.secondary)
        }
    }
}

/// Formatting of the bloodwork screens.
enum Lab {
    static func day(_ day: String?, time: String? = nil) -> String {
        guard let day else { return String(localized: "No day") }
        let date = Days.picker(day).formatted(date: .abbreviated, time: .omitted)
        return time.map { date + " " + $0 } ?? date
    }

    /// "143 mmol/L", or the text of a result that is not a number.
    static func value(_ value: Double?, _ text: String?, _ unit: String?) -> String {
        if let value { return [Format.number(value), unit].compactMap { $0 }.joined(separator: " ") }
        return text ?? "–"
    }

    /// "137–145", "< 5", "> 1", nil for no range.
    static func range(_ low: Double?, _ high: Double?) -> String? {
        switch (low, high) {
        case let (low?, high?): return Format.number(low) + "–" + Format.number(high)
        case let (low?, nil): return "> " + Format.number(low)
        case let (nil, high?): return "< " + Format.number(high)
        default: return nil
        }
    }

    static func color(_ flag: String) -> Color {
        flag == "low" || flag == "high" ? .red : .primary
    }
}

/// A report: its day, lab and note, the results with their ranges (out of range in red, a marker opens its history),
/// the files (opened in Quick Look); edited or moved to the trash.
struct LabReportView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let id: String
    let markers: [LabMarker]
    let changed: () async -> Void
    @State private var report: LabReport?
    @State private var editing = false
    @State private var removing = false
    @State private var preview: URL?

    var body: some View {
        List {
            if let report {
                Section {
                    LabeledContent("Day", value: Lab.day(report.day, time: report.time))
                    if let lab = report.lab { LabeledContent("Lab", value: lab) }
                    if let note = report.note { Text(note) }
                }
                Section("Results") {
                    ForEach(Array((report.results ?? []).enumerated()), id: \.offset) { _, result in
                        if let marker = markers.first(where: { $0.code == result.marker }) {
                            NavigationLink { LabHistoryView(marker: marker) } label: { LabResultRow(result: result) }
                        } else {
                            LabResultRow(result: result)
                        }
                    }
                }
                if let files = report.files, !files.isEmpty {
                    Section("Files") {
                        ForEach(files, id: \.id) { file in
                            Button {
                                Task { await open(file) }
                            } label: {
                                Label(file.name ?? String(localized: "File"),
                                      systemImage: file.type == "application/pdf" ? "doc.text" : "photo")
                            }
                        }
                        .onDelete { offsets in
                            Task { await removeFiles(offsets.map { files[$0] }) }
                        }
                    }
                }
            } else {
                ProgressView()
            }
        }
        .navigationTitle("Report")
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Menu {
                    Button { editing = true } label: { Label("Edit", systemImage: "pencil") }
                    Button(role: .destructive) { removing = true } label: { Label("Delete", systemImage: "trash") }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
                .disabled(report == nil)
            }
        }
        .confirmationDialog("Move this report to the trash?", isPresented: $removing, titleVisibility: .visible) {
            Button("Delete", role: .destructive) { Task { await remove() } }
        }
        .sheet(isPresented: $editing) {
            if let report {
                NavigationStack {
                    LabReportEditor(id: id, report: report, files: [], markers: markers) { saved in
                        self.report = saved
                        await changed()
                    }
                }
            }
        }
        #if canImport(QuickLook)
        .quickLookPreview($preview)
        #endif
        .task { await load() }
    }

    private func load() async {
        do {
            report = try await model.api.labReport(id)
        } catch {
            model.report(error)
        }
    }

    /// Fetches the file into a temporary one and shows it.
    private func open(_ file: LabFile) async {
        await model.attempt {
            guard let data = try await model.api.labFile(report: id, file: file.id) else { return }
            let pdf = file.type == "application/pdf"
            let name = (file.name ?? file.id) + (pdf ? (file.name?.hasSuffix(".pdf") == true ? "" : ".pdf") : "")
            let url = FileManager.default.temporaryDirectory.appendingPathComponent(name)
            try data.write(to: url)
            preview = url
        }
    }

    private func removeFiles(_ files: [LabFile]) async {
        await model.attempt {
            for file in files {
                report = try await model.api.removeLabFile(report: id, file: file.id)
            }
        }
    }

    private func remove() async {
        if await model.attempt({ try await model.api.removeLabReport(id) }) {
            await changed()
            dismiss()
        }
    }
}

/// A result: the marker's name (or the name the report prints), the value and the range.
struct LabResultRow: View {
    let result: LabResult

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(result.markerName ?? result.name ?? "–")
                if let name = result.name, name != result.markerName {
                    Text(name).font(.caption).foregroundStyle(.secondary)
                }
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 2) {
                Text(Lab.value(result.value, result.text, result.unit)).monospacedDigit()
                    .foregroundStyle(Lab.color(result.flag))
                if let range = Lab.range(result.low, result.high) {
                    Text(range).font(.caption).foregroundStyle(.secondary).monospacedDigit()
                }
            }
        }
    }
}

/// A marker's results over time: the values on a chart with the latest reference range, then each report's.
struct LabHistoryView: View {
    @Environment(AppModel.self) private var model
    let marker: LabMarker
    @State private var points: [LabHistoryPoint]?

    var body: some View {
        List {
            if let points {
                let numbers = points.filter { $0.value != nil }
                if numbers.count > 1 {
                    Section {
                        Chart {
                            ForEach(Array(numbers.enumerated()), id: \.offset) { _, point in
                                LineMark(x: .value("Day", Days.picker(point.day), unit: .day),
                                         y: .value(marker.name, point.value ?? 0))
                                PointMark(x: .value("Day", Days.picker(point.day), unit: .day),
                                          y: .value(marker.name, point.value ?? 0))
                                    .foregroundStyle(Lab.color(point.flag) == .red ? Color.red : Color.accentColor)
                            }
                            if let low = numbers.last?.low {
                                RuleMark(y: .value("Low", low)).lineStyle(StrokeStyle(lineWidth: 1, dash: [4]))
                                    .foregroundStyle(.secondary)
                            }
                            if let high = numbers.last?.high {
                                RuleMark(y: .value("High", high)).lineStyle(StrokeStyle(lineWidth: 1, dash: [4]))
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .frame(height: 220)
                    }
                }
                Section {
                    if points.isEmpty {
                        Text("No results of this marker yet.").foregroundStyle(.secondary)
                    }
                    ForEach(Array(points.reversed().enumerated()), id: \.offset) { _, point in
                        HStack {
                            Text(Lab.day(point.day))
                            Spacer()
                            VStack(alignment: .trailing, spacing: 2) {
                                Text(Lab.value(point.value, point.text, point.unit)).monospacedDigit()
                                    .foregroundStyle(Lab.color(point.flag))
                                if let range = Lab.range(point.low, point.high) {
                                    Text(range).font(.caption).foregroundStyle(.secondary).monospacedDigit()
                                }
                            }
                        }
                    }
                }
            } else {
                ProgressView()
            }
        }
        .navigationTitle(marker.name)
        .task {
            do {
                points = try await model.api.labHistory(marker.code)
            } catch {
                model.report(error)
            }
        }
    }
}

/// A result as it is edited.
struct EditedResult: Identifiable, Hashable {
    let id = UUID()
    var marker: String?
    var name = ""
    var value: Double?
    var text = ""
    var unit = ""
    var low: Double?
    var high: Double?

    init(marker: String? = nil, name: String = "", value: Double? = nil, text: String = "", unit: String = "",
         low: Double? = nil, high: Double? = nil) {
        self.marker = marker
        self.name = name
        self.value = value
        self.text = text
        self.unit = unit
        self.low = low
        self.high = high
    }

    init(_ result: LabResult) {
        self.init(marker: result.marker, name: result.name ?? "", value: result.value, text: result.text ?? "",
                  unit: result.unit ?? "", low: result.low, high: result.high)
    }

    var input: LabResultInput {
        LabResultInput(marker: marker, name: name.isEmpty ? nil : name, value: value, text: text.isEmpty ? nil : text,
                       unit: unit.isEmpty ? nil : unit, low: low, high: high)
    }

    var empty: Bool { value == nil && text.isEmpty }
}

/// Enters or changes a report: the day and time, the lab, a note and the results; files read with it (the photos, the
/// PDF) are saved with it.
struct LabReportEditor: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let id: String?
    let markers: [LabMarker]
    let files: [LabFileInput]
    let saved: (LabReport) async -> Void
    @State private var day: Date
    @State private var timed: Bool
    @State private var time: Date
    @State private var lab: String
    @State private var note: String
    @State private var results: [EditedResult]
    @State private var saving = false

    init(id: String?, report: LabReport?, files: [LabFileInput], markers: [LabMarker],
         saved: @escaping (LabReport) async -> Void) {
        self.id = id
        self.markers = markers
        self.files = files
        self.saved = saved
        _day = State(initialValue: report?.day.map(Days.picker) ?? Date())
        _timed = State(initialValue: report?.time != nil)
        _time = State(initialValue: report?.time.flatMap(Self.parse) ?? Date())
        _lab = State(initialValue: report?.lab ?? "")
        _note = State(initialValue: report?.note ?? "")
        _results = State(initialValue: (report?.results ?? []).map(EditedResult.init))
    }

    var body: some View {
        Form {
            Section {
                DatePicker("Day", selection: $day, displayedComponents: .date)
                Toggle("Time of the draw", isOn: $timed)
                if timed {
                    DatePicker("Time", selection: $time, displayedComponents: .hourAndMinute)
                }
                LabeledContent("Lab") {
                    TextField("Lab", text: $lab).multilineTextAlignment(.trailing)
                }
                TextField("Note", text: $note, axis: .vertical)
            }
            Section {
                ForEach($results) { $result in
                    NavigationLink {
                        LabResultEditor(result: $result, markers: markers)
                    } label: {
                        HStack {
                            Text(markerName(result))
                            Spacer()
                            Text(Lab.value(result.value, result.text.isEmpty ? nil : result.text,
                                           result.unit.isEmpty ? nil : result.unit))
                                .foregroundStyle(.secondary).monospacedDigit()
                        }
                    }
                }
                .onDelete { results.remove(atOffsets: $0) }
                Button {
                    results.append(EditedResult())
                } label: {
                    Label("Add a result", systemImage: "plus")
                }
            } header: {
                Text("Results")
            } footer: {
                Text("A result without a value or a text is left out.")
            }
            if !files.isEmpty {
                Section {
                    Text("\(files.count) files are saved with the report.").foregroundStyle(.secondary)
                }
            }
        }
        .navigationTitle(id == nil ? "New report" : "Edit report")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("Cancel") { dismiss() }
            }
            ToolbarItem(placement: .confirmationAction) {
                Button("Save") { Task { await save() } }.disabled(saving)
            }
        }
    }

    private func markerName(_ result: EditedResult) -> String {
        if let code = result.marker, let marker = markers.first(where: { $0.code == code }) { return marker.name }
        return result.name.isEmpty ? String(localized: "Pick a marker") : result.name
    }

    private static func parse(_ text: String) -> Date? {
        let parts = text.split(separator: ":").compactMap { Int($0) }
        guard parts.count >= 2 else { return nil }
        return Foundation.Calendar.current.date(bySettingHour: parts[0], minute: parts[1], second: 0, of: Date())
    }

    private func save() async {
        saving = true
        defer { saving = false }
        let parts = Foundation.Calendar.current.dateComponents([.hour, .minute], from: time)
        let input = LabReportInput(day: Days.local(day),
                                   time: timed ? String(format: "%02d:%02d", parts.hour ?? 0, parts.minute ?? 0) : "",
                                   lab: lab, note: note, results: results.filter { !$0.empty }.map(\.input),
                                   files: files.isEmpty ? nil : files)
        var result: LabReport?
        if await model.attempt({ result = try await model.api.saveLabReport(id, input) }), let result {
            await saved(result)
            dismiss()
        }
    }
}

/// One result: its marker (picked from the catalog and the user's own, or a new one by its name), the value or a text,
/// the unit and the reference range.
struct LabResultEditor: View {
    @Binding var result: EditedResult
    let markers: [LabMarker]

    var body: some View {
        Form {
            Section {
                NavigationLink {
                    LabMarkerPicker(markers: markers) { marker in
                        result.marker = marker.code
                        if result.unit.isEmpty, let unit = marker.unit { result.unit = unit }
                    }
                } label: {
                    LabeledContent("Marker", value: markers.first { $0.code == result.marker }?.name
                                   ?? String(localized: "None"))
                }
                if result.marker == nil {
                    TextField("Name (a new marker of yours)", text: $result.name)
                } else {
                    TextField("Name on the report", text: $result.name)
                }
            }
            Section {
                NumberField(title: "Value", value: $result.value, unit: result.unit.isEmpty ? nil : result.unit)
                TextField("Or a text (negative, < 0.5)", text: $result.text)
                LabeledContent("Unit") {
                    TextField("Unit", text: $result.unit).multilineTextAlignment(.trailing)
                }
            }
            Section("Reference range") {
                NumberField(title: "Low", value: $result.low, unit: result.unit.isEmpty ? nil : result.unit)
                NumberField(title: "High", value: $result.high, unit: result.unit.isEmpty ? nil : result.unit)
            }
        }
        .navigationTitle("Result")
    }
}

/// The markers by category, searchable; a pick goes back.
struct LabMarkerPicker: View {
    @Environment(\.dismiss) private var dismiss
    let markers: [LabMarker]
    let pick: (LabMarker) -> Void
    @State private var search = ""

    var body: some View {
        let shown = search.isEmpty ? markers
            : markers.filter { $0.name.localizedCaseInsensitiveContains(search) || $0.code.localizedCaseInsensitiveContains(search) }
        let categories = shown.reduce(into: [String]()) { if !$0.contains($1.categoryName) { $0.append($1.categoryName) } }
        List {
            ForEach(categories, id: \.self) { category in
                Section(category) {
                    ForEach(shown.filter { $0.categoryName == category }, id: \.code) { marker in
                        Button {
                            pick(marker)
                            dismiss()
                        } label: {
                            LabeledContent(marker.name, value: marker.unit ?? "")
                        }
                        .tint(.primary)
                    }
                }
            }
        }
        .searchable(text: $search)
        .navigationTitle("Marker")
    }
}

/// Reads a report from photos of its pages or the lab's PDF: the model fills it, the editor opens to check and save it
/// with the files.
struct BloodworkReadView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let markers: [LabMarker]
    let changed: () async -> Void
    @State private var photos: [Data] = []
    @State private var documents: [DocumentInput] = []
    @State private var text = ""
    @State private var working = false
    @State private var answer: String?
    @State private var filled: LabReport?

    var body: some View {
        Form {
            Section {
                #if canImport(UIKit)
                PhotoStrip(photos: $photos)
                DocumentStrip(documents: $documents)
                PhotoButton(add: { photos += $0 }, addDocuments: { documents += $0 }) {
                    Label("Add photos", systemImage: "camera")
                }
                DocumentButton(add: { documents += $0 }) {
                    Label("Add the lab's PDF", systemImage: "doc.badge.plus")
                }
                #endif
                TextField("Anything to know (optional)", text: $text, axis: .vertical)
            } footer: {
                Text("The language model reads the day, the lab and every result with its range. Check them before you save: nothing is saved until then.")
            }
            Section {
                Button {
                    Task { await read() }
                } label: {
                    if working {
                        HStack { ProgressView(); Text("Reading… this can take a few minutes.") }
                    } else {
                        Label("Read the report", systemImage: "doc.viewfinder")
                    }
                }
                .disabled(working || photos.isEmpty && documents.isEmpty)
            }
            if let answer {
                Section { MarkdownBlocks(text: answer).foregroundStyle(.secondary) }
            }
        }
        .navigationTitle("Read a report")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("Cancel") { dismiss() }
            }
        }
        .navigationDestination(item: $filled) { report in
            LabReportEditor(id: nil, report: report, files: files, markers: markers) { _ in
                await changed()
                dismiss()
            }
        }
    }

    /// The files saved with the report: the PDFs and the photos.
    private var files: [LabFileInput] {
        documents.map { LabFileInput(name: $0.name, data: $0.data) }
            + photos.enumerated().map { LabFileInput(name: "page-\($0.offset + 1).jpg", data: $0.element) }
    }

    private func read() async {
        working = true
        defer { working = false }
        let message = ChatMessage(role: "user", text: text.isEmpty ? "Transcribe this blood test report." : text,
                                  images: photos.isEmpty ? nil : photos, documents: documents.isEmpty ? nil : documents)
        await model.attempt {
            let result = try await model.api.assistantBloodwork(BloodworkRequest(messages: [message]))
            answer = result.text.isEmpty ? nil : result.text
            if let report = result.report { filled = report }
        }
    }
}
