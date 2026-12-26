import NomdClient
import NomdProtocol
import SwiftUI
#if canImport(QuickLook)
import QuickLook
#endif

extension Receipt {
    /// Whether the server is still to read it.
    var reading: Bool { status == .waiting || status == .running }
}

enum ReceiptTexts {
    /// Its shop and day, or only that it is a receipt.
    static func name(_ receipt: Receipt) -> String {
        [receipt.shop ?? String(localized: "Receipt"), receipt.day.map(StockText.day)].compactMap { $0 }.joined(separator: " · ")
    }

    /// The receipt this one repeats, which is of the same day.
    static func repeated(_ repeats: ReceiptRepeated, _ receipt: Receipt) -> String {
        receipt.day.map { repeats.name.replacingOccurrences(of: $0, with: StockText.day($0)) } ?? repeats.name
    }

    static func state(_ receipt: Receipt) -> LocalizedStringKey {
        receipt.reading ? "The receipt is being read…" : receipt.status == .failed ? "No receipt could be read from it."
            : "A receipt waits to be checked"
    }

    static func match(_ match: ReceiptMatch) -> LocalizedStringKey {
        switch match {
        case .remembered: "Remembered"
        case .scanned: "Scanned"
        case .proposed: "Proposed"
        default: "Picked by you"
        }
    }

    static func effect(_ effect: ReceiptEffect) -> LocalizedStringKey {
        switch effect {
        case .adds: "Will be added"
        case .prices: "Gets its price"
        case .weighs: "Gets its weight and price"
        case .addsRest: "Fewer were scanned: the rest is added"
        case .fewer: "More were scanned than paid for"
        default: "Left out"
        }
    }

    /// How much was bought: "2 × 250 g", "512 g", "6 pcs".
    static func amount(_ line: ReceiptLine) -> String {
        if line.unit == .package, let size = line.size { return Format.number(line.amount) + " × " + StockText.measure(size, line.food) }
        return StockText.count(line.amount, line.unit)
    }

    static func label(_ line: ReceiptLine) -> String {
        line.name ?? line.text ?? String(localized: "Unreadable")
    }
}

/// The receipts: a new one from photos or a PDF, those this phone still has to send, and the ones on the server.
struct ReceiptsView: View {
    @Environment(AppModel.self) private var model
    @State private var receipts: [Receipt]?
    @State private var adding = false
    @State private var unreachable = false

    var body: some View {
        List {
            Section {
                #if os(iOS)
                Button { adding = true } label: { Label("Add a receipt", systemImage: "doc.viewfinder") }
                #endif
                NavigationLink { ReceiptTextsView() } label: { Label("Remembered texts", systemImage: "text.magnifyingglass") }
            }
            if unreachable, model.receiptStatus.receipts.isEmpty {
                Label("No connection. A new receipt is kept on this phone and sent when the server can be reached.", systemImage: "wifi.slash")
                    .font(.footnote).foregroundStyle(.secondary)
            }
            if !model.receiptStatus.receipts.isEmpty {
                Section {
                    ForEach(model.receiptStatus.receipts) { waiting in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(waiting.added.formatted(date: .abbreviated, time: .shortened))
                            if let refused = waiting.refused {
                                Text(refused).font(.caption).foregroundStyle(.red)
                                AsyncButton("Try again") { await model.receipts?.retry(waiting.id); await load() }.buttonStyle(.bordered)
                            } else if !model.receiptStatus.offline {
                                Text("Sending…").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        .swipeActions {
                            Button("Delete", role: .destructive) { Task { await model.receipts?.remove(waiting.id) } }
                        }
                    }
                } header: {
                    Text("Only on this phone")
                } footer: {
                    if model.receiptStatus.offline {
                        Text("No connection. The photos are kept on this phone and sent when the server can be reached.")
                    }
                }
            }
            if let receipts {
                Section {
                    if receipts.isEmpty { Text("No receipts yet.").foregroundStyle(.secondary) }
                    ForEach(receipts, id: \.id) { receipt in
                        NavigationLink { ReceiptView(id: receipt.id) } label: { ReceiptRow(receipt: receipt) }
                    }
                }
            }
        }
        .overlay { if receipts == nil, !unreachable { ProgressView() } }
        .navigationTitle("Receipts")
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { model.sendReceipts(); await load() }
        .task(id: model.inventoryVersion) { await load() }
        .onAppear { model.sendReceipts(); Task { await load() } }
        .task(id: receipts?.contains(where: \.reading)) {
            while receipts?.contains(where: \.reading) == true, !Task.isCancelled {
                try? await Task.sleep(for: .seconds(3))
                if let read = try? await model.api.receipts() { receipts = read }
            }
        }
        #if os(iOS)
        .sheet(isPresented: $adding) { ReceiptAddView() }
        #endif
    }

    private func load() async {
        do {
            receipts = try await model.api.receipts()
            unreachable = false
        } catch is URLError {
            // the page still takes a new one
            unreachable = true
        } catch {
            model.report(error)
        }
    }
}

private struct ReceiptRow: View {
    let receipt: Receipt

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(ReceiptTexts.name(receipt))
                if receipt.status != .done {
                    Text(ReceiptTexts.state(receipt)).font(.caption).foregroundStyle(receipt.reading ? Color.secondary : Color.orange)
                }
            }
            Spacer()
            if let total = receipt.total { Text(StockText.money(total, receipt.currency)).font(.callout).monospacedDigit() }
        }
    }
}

#if os(iOS)
/// A new receipt: the photos of its parts from top to bottom, or its PDF. It is kept on the phone and sent; the server reads it.
struct ReceiptAddView: View {
    private struct Part: Identifiable {
        let id = UUID()
        let file: ReceiptFileInput
        let photo: Bool
    }

    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var parts: [Part] = []

    var body: some View {
        NomdNavigation {
            List {
                Section {
                    PhotoButton(add: { photos in photos.forEach { add(ReceiptFileInput(data: $0), photo: true) } },
                                addDocuments: { add($0) }, prepare: { Photos.receipt($0) }) {
                        Label(parts.isEmpty ? "Add photos" : "Add the next part", systemImage: "camera")
                    }
                    DocumentButton(add: { add($0) }) { Label("Add a PDF", systemImage: "doc.text") }
                } footer: {
                    Text("Photos of one receipt (a long one in parts, from top to bottom) or its PDF. The server reads it: you can close the app.")
                }
                .disabled(parts.count >= ReceiptQueue.maxFiles)
                if !parts.isEmpty {
                    Section {
                        ForEach(Array(parts.enumerated()), id: \.element.id) { index, part in
                            HStack {
                                if part.photo { PhotoThumbnail(data: part.file.data, side: 56) } else { Image(systemName: "doc.text").frame(width: 56) }
                                Text(part.file.name ?? String(localized: "Part \(index + 1)")).lineLimit(1)
                                Spacer()
                                Button { parts.removeAll { $0.id == part.id } } label: { Image(systemName: "xmark.circle.fill") }
                                    .buttonStyle(.plain).foregroundStyle(.secondary).accessibilityLabel("Remove")
                            }
                        }
                        .onMove { parts.move(fromOffsets: $0, toOffset: $1) }
                    } footer: {
                        if tooLarge { Text("Together they are too large to send. Remove one, or take fewer photos.").foregroundStyle(.red) }
                    }
                }
            }
            .navigationTitle("Add a receipt")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Send") { await send() }.disabled(parts.isEmpty || tooLarge)
                }
            }
            .interactiveDismissDisabled(!parts.isEmpty)
        }
    }

    private var tooLarge: Bool { parts.reduce(0) { $0 + $1.file.data.count } > ReceiptQueue.maxBytes }

    private func add(_ file: ReceiptFileInput, photo: Bool) {
        if parts.count < ReceiptQueue.maxFiles { parts.append(Part(file: file, photo: photo)) }
    }

    private func add(_ documents: [DocumentInput]) {
        documents.forEach { add(ReceiptFileInput(name: $0.name, data: $0.data), photo: false) }
    }

    private func send() async {
        guard let queue = model.receipts else { return }
        do {
            try await queue.add(parts.map(\.file))
            model.sendReceipts()
            dismiss()
        } catch {
            model.report(error)
        }
    }
}
#endif

/// One receipt: how far its reading is, then its lines to correct and confirm; a confirmed one shows what it was.
struct ReceiptView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let id: String
    @State private var receipt: Receipt?
    @State private var line: ReceiptLine?
    @State private var editing = false
    @State private var removing = false
    @State private var rereading = false
    @State private var removingFiles = false
    @State private var sameOpen = false
    @State private var outOpen = false
    @State private var preview: URL?

    var body: some View {
        List {
            if let receipt { content(receipt) }
        }
        .overlay { if receipt == nil { ProgressView() } }
        .navigationTitle(receipt.map(ReceiptTexts.name) ?? "")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Menu {
                    if let receipt, !receipt.reading, receipt.status != .done, receipt.files?.isEmpty == false {
                        Button { rereading = true } label: { Label("Read again", systemImage: "arrow.clockwise") }
                    }
                    if let receipt, !receipt.reading, receipt.files?.isEmpty == false {
                        Button { removingFiles = true } label: { Label("Remove the photos", systemImage: "photo.badge.minus") }
                    }
                    Button(role: .destructive) { removing = true } label: { Label("Delete", systemImage: "trash") }
                } label: { Image(systemName: "ellipsis.circle") }
                    .accessibilityLabel("More")
            }
        }
        .task { await load() }
        .refreshable { await load() }
        .task(id: receipt?.reading) {
            while receipt?.reading == true, !Task.isCancelled {
                try? await Task.sleep(for: .seconds(2))
                if let read = try? await model.api.receipt(id) { receipt = read }
            }
        }
        .confirmationDialog("Delete the receipt? The food it brought stays in the inventory.", isPresented: $removing, titleVisibility: .visible) {
            Button("Delete", role: .destructive) { Task { await remove() } }
        }
        .confirmationDialog("Read it again? Your corrections are lost.", isPresented: $rereading, titleVisibility: .visible) {
            Button("Read again") { Task { await change { try await model.api.readReceipt(id) } } }
        }
        .confirmationDialog("Remove the photos? What was read from them stays.", isPresented: $removingFiles, titleVisibility: .visible) {
            Button("Remove the photos", role: .destructive) { Task { await change { try await model.api.removeReceiptFiles(id) } } }
        }
        .sheet(item: $line) { line in
            ReceiptLineView(line: line, currency: receipt?.currency) { sent in
                await change { try await model.api.changeReceipt(id, line: line.number, sent) }
            }
        }
        .sheet(isPresented: $editing) {
            if let receipt { ReceiptHeadView(receipt: receipt) { sent in await change { try await model.api.changeReceipt(id, sent) } } }
        }
        #if canImport(QuickLook)
        .quickLookPreview($preview)
        #endif
    }

    @ViewBuilder private func content(_ receipt: Receipt) -> some View {
        if receipt.reading {
            HStack(spacing: 12) { ProgressView(); Text("The receipt is being read…").foregroundStyle(.secondary) }
        } else if receipt.status == .failed {
            Section {
                Label("No receipt could be read from it.", systemImage: "exclamationmark.triangle").foregroundStyle(.orange)
                if let error = receipt.error { Text(error).font(.footnote).foregroundStyle(.secondary) }
                if receipt.files?.isEmpty == false {
                    AsyncButton("Read again") { await change { try await model.api.readReceipt(id) } }
                }
            }
        } else {
            head(receipt)
            lines(receipt)
        }
        if let files = receipt.files, !files.isEmpty {
            Section("Files") {
                ForEach(files, id: \.id) { file in
                    Button { Task { await open(file) } } label: {
                        Label(file.name ?? String(localized: "File"), systemImage: file.type == "application/pdf" ? "doc.text" : "photo")
                    }
                }
            }
        }
    }

    @ViewBuilder private func head(_ receipt: Receipt) -> some View {
        let draft = receipt.status == .draft
        Section {
            if let repeats = receipt.repeats {
                Label("You have added this receipt before (\(ReceiptTexts.repeated(repeats, receipt))). Nothing is added unless you say so.", systemImage: "exclamationmark.triangle")
                    .font(.callout).foregroundStyle(.orange)
            }
            if let difference = receipt.difference, let total = receipt.total {
                Label("The lines add up to \(StockText.money(total + difference, receipt.currency)), the receipt says \(StockText.money(total, receipt.currency)): something may be missing or misread.",
                      systemImage: "exclamationmark.triangle")
                    .font(.callout).foregroundStyle(.orange)
            }
            if draft, receipt.trip != nil {
                Text("It completes your shopping: what you scanned gets its price, only what is missing is added.")
                    .font(.footnote).foregroundStyle(.secondary)
            }
            if draft, let words = receipt.words, !words.isEmpty { Text(words).font(.footnote).foregroundStyle(.secondary) }
            Button { editing = true } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(receipt.shop ?? String(localized: "Shop")).foregroundStyle(receipt.shop == nil ? .secondary : .primary)
                        Text([receipt.day.map(StockText.day), receipt.time].compactMap { $0 }.joined(separator: ", ")).font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    if let total = receipt.total { Text(StockText.money(total, receipt.currency)).monospacedDigit() }
                    if draft { Image(systemName: "pencil").foregroundStyle(.tint) }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(!draft)
            if draft {
                AsyncButton { await confirm(again: receipt.repeats != nil) } label: {
                    Text(receipt.repeats == nil ? "Add to the inventory" : "Add it again").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
            }
        }
    }

    @ViewBuilder private func lines(_ receipt: Receipt) -> some View {
        let draft = receipt.status == .draft
        let all = receipt.lines ?? []
        // what could not be read is not hidden: it may be food
        let out = all.filter { $0.out && $0.kind != .unreadable }
        let same = all.filter { draft && !$0.out && $0.effect == .prices }
        let first = all.filter { line in !out.contains { $0.number == line.number } && !same.contains { $0.number == line.number } }
        if !first.isEmpty { Section { ForEach(first, id: \.number) { row($0, receipt) } } }
        if !same.isEmpty {
            Section {
                DisclosureGroup("As scanned (\(same.count))", isExpanded: Binding(get: { sameOpen || first.isEmpty }, set: { sameOpen = $0 })) {
                    ForEach(same, id: \.number) { row($0, receipt) }
                }
            }
        }
        if !out.isEmpty {
            Section {
                DisclosureGroup("Left out (\(out.count))", isExpanded: $outOpen) { ForEach(out, id: \.number) { row($0, receipt) } }
            }
        }
        if let missing = receipt.notPaid, !missing.isEmpty {
            Section("Scanned, not on the receipt") {
                ForEach(missing, id: \.item) { LabeledContent($0.name ?? "", value: StockText.count($0.amount, $0.unit)) }
            }
        }
    }

    private func row(_ line: ReceiptLine, _ receipt: Receipt) -> some View {
        let draft = receipt.status == .draft
        return HStack(alignment: .top, spacing: 12) {
            if draft {
                Button {
                    Task { await change { try await model.api.changeReceipt(id, line: line.number, ReceiptLineChange(out: !line.out)) } }
                } label: {
                    Image(systemName: line.out ? "circle" : "checkmark.circle.fill").font(.title3)
                        .foregroundStyle(line.out ? AnyShapeStyle(.secondary) : AnyShapeStyle(.tint))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(line.out ? "Left out" : "Will be added")
            }
            Button { self.line = line } label: {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(alignment: .firstTextBaseline) {
                        Text(ReceiptTexts.label(line)).multilineTextAlignment(.leading)
                        Spacer()
                        if let price = line.price { Text(StockText.money(price, receipt.currency)).font(.callout).monospacedDigit() }
                    }
                    HStack(spacing: 6) {
                        switch line.kind {
                        case .deposit: Text("Deposit")
                        case .notFood: Text("Not food")
                        case .unreadable: Text("Unreadable").foregroundStyle(.orange)
                        default: Text(ReceiptTexts.amount(line)).fontWeight(.semibold)
                        }
                        if draft, !line.out {
                            if let match = line.match { Text(ReceiptTexts.match(match)).foregroundStyle(match == .proposed ? .orange : .secondary) }
                        }
                    }
                    .font(.caption)
                    if draft, !line.out, let effect = line.effect { Text(ReceiptTexts.effect(effect)).font(.caption).foregroundStyle(.blue) }
                    if let text = line.text, text != line.name { Text(text).font(.caption2.monospaced()).foregroundStyle(.secondary) }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(!draft)
        }
    }

    private func load() async {
        do { receipt = try await model.api.receipt(id) } catch { model.report(error) }
    }

    @discardableResult
    private func change(_ work: () async throws -> Receipt) async -> Bool {
        await model.attempt { receipt = try await work() }
    }

    private func confirm(again: Bool) async {
        if await change({ try await model.api.confirmReceipt(id, again: again) }) {
            model.inventoryChanged()
            dismiss()
        } else {
            // it may have been confirmed or changed elsewhere
            if let read = try? await model.api.receipt(id) { receipt = read }
        }
    }

    private func remove() async {
        if await model.attempt({ try await model.api.removeReceipt(id) }) {
            model.inventoryChanged()
            dismiss()
        }
    }

    /// Fetches the file into a temporary one and shows it.
    private func open(_ file: ReceiptFile) async {
        await model.attempt {
            guard let data = try await model.api.receiptFile(id, file: file.id) else { return }
            let name = file.id + (file.type == "application/pdf" ? ".pdf" : ".jpg")
            let url = FileManager.default.temporaryDirectory.appendingPathComponent(name)
            try data.write(to: url)
            preview = url
        }
    }
}

extension ReceiptLine: @retroactive Identifiable {
    public var id: Int { number }
}

/// Corrects a line: which food it is (or only its name), how much of it, the size of one and the price.
private struct ReceiptLineView: View {
    @Environment(\.dismiss) private var dismiss
    let line: ReceiptLine
    let currency: String?
    let save: (ReceiptLineChange) async -> Bool
    @State private var food: FoodSummary?
    @State private var name: String
    @State private var unit: StockUnit
    @State private var amount: Double?
    @State private var size: Double?
    @State private var price: Double?
    @State private var searching = false

    init(line: ReceiptLine, currency: String?, save: @escaping (ReceiptLineChange) async -> Bool) {
        self.line = line
        self.currency = currency
        self.save = save
        _food = State(initialValue: line.food)
        _name = State(initialValue: line.name ?? "")
        _unit = State(initialValue: line.unit)
        _amount = State(initialValue: line.amount)
        _size = State(initialValue: line.size)
        _price = State(initialValue: line.price)
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    if let text = line.text { Text(text).font(.callout.monospaced()).foregroundStyle(.secondary) }
                    Button { searching = true } label: {
                        if let food { FoodRow(food: food) } else { Label("Pick the food", systemImage: "magnifyingglass") }
                    }
                    if food != nil {
                        Button("No food, only a name") { food = nil }
                    } else {
                        TextField("Or only a name", text: $name)
                    }
                } footer: {
                    if food == nil { Text("Without a food it is added by its name; you can say later what it is.") }
                }
                Section {
                    Picker("Amount", selection: $unit) {
                        Text("Packages").tag(StockUnit.package)
                        Text("By weight").tag(StockUnit.grams)
                        Text("Pieces").tag(StockUnit.piece)
                    }
                    NumberField(title: "How many", value: $amount, unit: unit == .grams ? "g" : nil)
                    if unit != .grams { NumberField(title: "Size of one", value: $size, unit: food?.baseUnit ?? "g") }
                    NumberField(title: "Price", value: $price, unit: currency)
                }
            }
            .navigationTitle(ReceiptTexts.label(line))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { if await save(change) { dismiss() } }
                        .disabled((amount ?? 0) <= 0 || food == nil && typed.isEmpty)
                }
            }
            .sheet(isPresented: $searching) {
                FoodSearchView(mode: .choose(title: "Pick the food") { picked in food = picked })
            }
        }
    }

    private var typed: String { name.trimmingCharacters(in: .whitespaces) }

    private var change: ReceiptLineChange {
        ReceiptLineChange(food: food?.id == line.food?.id ? nil : food?.id,
                          name: food == nil && (line.food != nil || typed != line.name) ? typed : nil,
                          unit: unit, amount: amount, size: unit == .grams ? nil : size ?? 0, price: price, out: false)
    }
}

/// Corrects what the receipt says of itself.
private struct ReceiptHeadView: View {
    @Environment(\.dismiss) private var dismiss
    let save: (ReceiptChange) async -> Bool
    @State private var shop: String
    @State private var day: Date
    @State private var hasTime: Bool
    @State private var time: Date
    @State private var total: Double?
    @State private var currency: String

    init(receipt: Receipt, save: @escaping (ReceiptChange) async -> Bool) {
        self.save = save
        _shop = State(initialValue: receipt.shop ?? "")
        _day = State(initialValue: receipt.day.map(Days.picker) ?? Date())
        let parts = receipt.time?.split(separator: ":").compactMap { Int($0) } ?? []
        _hasTime = State(initialValue: parts.count == 2)
        _time = State(initialValue: Calendar.current.date(bySettingHour: parts.first ?? 12, minute: parts.last ?? 0, second: 0, of: Date()) ?? Date())
        _total = State(initialValue: receipt.total)
        _currency = State(initialValue: receipt.currency ?? "")
    }

    var body: some View {
        NomdNavigation {
            Form {
                LabeledContent("Shop") { TextField("Shop", text: $shop).multilineTextAlignment(.trailing) }
                DatePicker("Day", selection: $day, displayedComponents: .date)
                Toggle(isOn: $hasTime) {
                    HStack {
                        Text("Time")
                        Spacer()
                        if hasTime { DatePicker("Time", selection: $time, displayedComponents: .hourAndMinute).labelsHidden() }
                    }
                }
                NumberField(title: "Total", value: $total, unit: nil)
                LabeledContent("Currency") {
                    TextField("Currency", text: $currency).multilineTextAlignment(.trailing)
                        #if os(iOS)
                        .textInputAutocapitalization(.characters)
                        #endif
                }
            }
            .navigationTitle("Receipt")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { if await save(change) { dismiss() } }
                }
            }
        }
    }

    private var change: ReceiptChange {
        let clock = Calendar.current.dateComponents([.hour, .minute], from: time)
        return ReceiptChange(shop: shop.trimmingCharacters(in: .whitespaces), day: Days.local(day),
                             time: hasTime ? String(format: "%02d:%02d", clock.hour ?? 0, clock.minute ?? 0) : "",
                             total: total, currency: currency.trimmingCharacters(in: .whitespaces))
    }
}

/// What the shops' short texts mean, and which food at home stands for another one, as the user confirmed it; each can be
/// forgotten.
struct ReceiptTextsView: View {
    @Environment(AppModel.self) private var model
    @State private var texts: [ReceiptText]?

    var body: some View {
        List {
            if let texts {
                Section {
                    if texts.isEmpty { Text("Nothing is remembered yet.").foregroundStyle(.secondary) }
                    ForEach(texts, id: \.id) { text in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(text.food.name + (text.size.map { " · " + StockText.measure($0, text.food) } ?? ""))
                            Text([text.text, text.shop].compactMap { $0 }.joined(separator: " · ")).font(.caption.monospaced()).foregroundStyle(.secondary)
                        }
                        .swipeActions {
                            Button("Forget", role: .destructive) { Task { await forget(text) } }
                        }
                    }
                } footer: {
                    Text("What the shops’ short texts mean, as you confirmed it.")
                }
                StandInsSection()
            }
        }
        .overlay { if texts == nil { ProgressView() } }
        .navigationTitle("Remembered texts")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
        .refreshable { await load() }
    }

    private func load() async {
        do { texts = try await model.api.receiptTexts() } catch { model.report(error); texts = texts ?? [] }
    }

    private func forget(_ text: ReceiptText) async {
        if await model.attempt({ try await model.api.forgetReceiptText(text.id) }) { texts?.removeAll { $0.id == text.id } }
    }
}
