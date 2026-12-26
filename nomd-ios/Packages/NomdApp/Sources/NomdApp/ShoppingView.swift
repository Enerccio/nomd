#if canImport(UIKit)
import AudioToolbox
import NomdClient
import NomdProtocol
import SwiftUI
import Vision
import VisionKit

/// The shopping: the camera scans one barcode after another, what is scanned goes into the basket, and a product nobody
/// knows is photographed with the same camera. Everything is kept on the phone first (`ShoppingBasket`), so nothing waits
/// for the network. At the end it all waits at home to be put away.
struct ShoppingView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var camera = LiveScanner()
    /// The line scanned last, shown under the camera with its count and Undo.
    @State private var last: String?
    /// The unknown product photographed now; its own code is not counted again meanwhile.
    @State private var photographing: String?
    @State private var typed = ""
    @State private var loose = false
    @State private var finishing = false
    @State private var dropping = false
    @State private var flash = false
    /// The row of the list whose brand is asked for.
    @State private var another: ShoppingItem?

    private var lines: [BasketLine] { model.basketStatus.lines }

    var body: some View {
        NomdNavigation {
            VStack(spacing: 0) {
                scanner
                lastScan
                Divider()
                basket
            }
            .navigationTitle("Shopping")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Shopping done") { finishing = true }.disabled(lines.isEmpty)
                }
            }
            .confirmationDialog("The \(model.basketStatus.count) in the basket then wait to be put away.", isPresented: $finishing, titleVisibility: .visible) {
                Button("Shopping done") { run { await $0.done() }; dismiss() }
            }
            .confirmationDialog("Drop this shopping trip with everything in its basket?", isPresented: $dropping, titleVisibility: .visible) {
                Button("Drop the trip", role: .destructive) { run { await $0.drop() }; dismiss() }
            }
            .sheet(item: $another) { WhichInBasketView(row: $0, lines: free) }
            .sheet(isPresented: $loose) {
                LooseGoodsView { food, name in
                    run { basket in
                        let line = await basket.loose(food: food, name: name)
                        await MainActor.run { last = line.id; photographing = nil }
                    }
                }
            }
            .task {
                camera.found = { scanned($0) }
                await model.basket?.refresh()
                if model.basketStatus.waiting > 0 { model.sendBasket() }
            }
            .onChange(of: lines) { _, now in
                // the server's answer: nobody knows the product scanned last, so its photos are asked for
                if let line = now.first(where: { $0.id == last }), line.wantsPhotos, photographing != line.id, line.photos.isEmpty,
                   !skipped.contains(line.id) {
                    photographing = line.id
                    UINotificationFeedbackGenerator().notificationOccurred(.warning)
                }
            }
        }
    }

    /// Unknown products the user did not want to photograph.
    @State private var skipped: Set<String> = []

    // MARK: the camera

    @ViewBuilder private var scanner: some View {
        if LiveScanner.available {
            LiveScannerView(scanner: camera)
                .frame(maxHeight: 320)
                .overlay { if flash { Color.white.opacity(0.7) } }
                .overlay(alignment: .top) {
                    if photographing != nil {
                        Text("Photograph the package").font(.callout.weight(.semibold))
                            .padding(.horizontal, 12).padding(.vertical, 6)
                            .background(.regularMaterial, in: Capsule()).padding(8)
                    }
                }
        } else {
            // the Simulator, an old iPhone or no permission: the code is typed
            VStack(spacing: 8) {
                Label("No camera scanner", systemImage: "camera").foregroundStyle(.secondary)
                HStack {
                    TextField("Barcode", text: $typed).textFieldStyle(.roundedBorder).keyboardType(.numberPad)
                    Button("Add") {
                        scanned(typed.trimmingCharacters(in: .whitespaces))
                        typed = ""
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(typed.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .padding()
        }
    }

    private func scanned(_ code: String) {
        guard !code.isEmpty, !finishing, !dropping, !loose else { return }
        // the package turned around for its photos shows its code again
        if let photographing, lines.first(where: { $0.id == photographing })?.isOf(code) == true { return }
        photographing = nil
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        AudioServicesPlaySystemSound(1057)
        run { basket in
            let line = await basket.scan(code)
            await MainActor.run { last = line.id }
        }
    }

    // MARK: the last scan

    @ViewBuilder private var lastScan: some View {
        if let line = lines.first(where: { $0.id == (photographing ?? last) }) {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(line.title).font(.headline).lineLimit(2)
                        line.stateText?.font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Text(line.amountText).font(.title3.bold()).monospacedDigit()
                    Button("Undo") {
                        run { await $0.count(line.id, by: -1) }
                        photographing = nil
                    }
                    .buttonStyle(.bordered)
                }
                if photographing == line.id { shutters(line) }
            }
            .padding(12)
            .background(line.wantsPhotos ? Color.orange.opacity(0.12) : Color.green.opacity(0.12))
        } else {
            Text("Scan one product after another. A code scanned again counts one more.")
                .font(.footnote).foregroundStyle(.secondary).padding(12)
        }
    }

    /// One button for each photo of the package, taken at once with the camera that scans.
    private func shutters(_ line: BasketLine) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            if LiveScanner.available {
                HStack {
                    ForEach([ProductPhoto.front, .label, .date], id: \.self) { kind in
                        AsyncButton {
                            guard let photo = await camera.photo() else { return }
                            withAnimation(.easeOut(duration: 0.1)) { flash = true }
                            withAnimation(.easeIn(duration: 0.3).delay(0.1)) { flash = false }
                            await model.basket?.photo(line.id, kind, photo)
                            model.sendBasket()
                        } label: {
                            ProductPhotoLabel(kind: kind, taken: line.photos.contains(kind))
                        }
                        .buttonStyle(.borderedProminent).buttonBorderShape(.roundedRectangle(radius: 12))
                        .tint(line.photos.contains(kind) ? .green : .accentColor)
                    }
                }
            } else {
                ProductPhotoRow(has: { line.photos.contains($0) }) { kind, photo in
                    run { await $0.photo(line.id, kind, photo) }
                }
            }
            HStack {
                Text("The date can wait until you put it away.").font(.caption).foregroundStyle(.secondary)
                Spacer()
                Button(line.photos.isEmpty ? "Without photos" : "Go on") {
                    skipped.insert(line.id)
                    photographing = nil
                }
                .font(.callout)
            }
        }
    }

    // MARK: the basket

    /// What is in the basket for nothing on the list.
    private var free: [BasketLine] {
        let used = Set(model.basketStatus.ticked.compactMap(\.item))
        return lines.filter { $0.item.map { !used.contains($0) } ?? true }
    }

    private var basket: some View {
        List {
            if model.basketStatus.waiting > 0 {
                Label(model.basketStatus.offline ? "No connection: \(model.basketStatus.waiting) kept on this phone, sent later."
                      : "Sending \(model.basketStatus.waiting)…",
                      systemImage: model.basketStatus.offline ? "wifi.slash" : "arrow.up.circle")
                    .font(.footnote).foregroundStyle(.secondary)
            }
            if !model.basketStatus.toBuy.isEmpty {
                Section("To buy") {
                    ForEach(model.basketStatus.toBuy) { row in ShoppingRow(row: row, another: free.isEmpty ? nil : { another = row }) }
                }
            }
            Section {
                ForEach(lines) { line in
                    HStack {
                        if let food = line.food, food.hasPhoto { ServerPhoto(source: .foodSmall(food.id), size: 36) }
                        VStack(alignment: .leading, spacing: 2) {
                            Text(line.title).lineLimit(2)
                            if let state = line.stateText {
                                state.font(.caption).foregroundStyle(line.wantsPhotos && line.photos.isEmpty ? .orange : .secondary)
                            }
                        }
                        Spacer()
                        if line.wantsPhotos {
                            Button { photographing = line.id } label: { Image(systemName: "camera") }
                                .buttonStyle(.borderless).accessibilityLabel("Photograph the package")
                        }
                        if line.byWeight {
                            Text(line.amountText).monospacedDigit()
                        } else {
                            Button { run { await $0.count(line.id, by: -1) } } label: { Image(systemName: "minus.circle") }
                                .buttonStyle(.borderless).accessibilityLabel("One fewer")
                            Text(line.amountText).monospacedDigit().frame(minWidth: 24)
                            Button { run { await $0.count(line.id, by: 1) } } label: { Image(systemName: "plus.circle") }
                                .buttonStyle(.borderless).accessibilityLabel("One more")
                        }
                    }
                    .swipeActions {
                        Button("Delete", role: .destructive) { run { await $0.count(line.id, by: -line.amount) } }
                    }
                }
                Button { loose = true } label: { Label("Loose goods", systemImage: "carrot") }
            } header: {
                Text("\(model.basketStatus.count) in the basket")
            }
            // ticked: what is taken by mistake goes back to the list
            if !model.basketStatus.ticked.isEmpty {
                Section("Shopping list") { ForEach(model.basketStatus.ticked) { ShoppingRow(row: $0) } }
            }
            if model.basketStatus.open {
                Button("Drop the trip", role: .destructive) { dropping = true }
            }
        }
        .listStyle(.plain)
    }

    /// Changes the basket, then sends what waits.
    private func run(_ work: @escaping (ShoppingBasket) async -> Void) {
        guard let basket = model.basket else { return }
        Task {
            await work(basket)
            model.sendBasket()
        }
    }
}

extension BasketLine {
    var title: String {
        name ?? [state == .sending ? nil : String(localized: "Unknown product"), barcode].compactMap { $0 }.joined(separator: " ")
    }

    var amountText: String {
        byWeight ? Format.grams(amount) : Format.number(amount)
    }

    /// How far a line is looked up, else the product's brand and size, if any is known.
    @MainActor var stateText: Text? {
        switch state {
        case .sending: return Text("Not looked up yet")
        case .unknown: return photos.isEmpty ? Text("Nobody knows this barcode") : Text("Photos kept")
        case .unreachable: return Text("Open Food Facts cannot be asked now.")
        case .known:
            let about = [food?.brand, size.map { StockText.measure($0, food) }].compactMap { $0 }
            return about.isEmpty ? nil : Text(about.joined(separator: " · "))
        }
    }
}

/// Goods without a barcode (fruit, bread, meat of the counter): one bought before, or a name; they are weighed at home.
struct LooseGoodsView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let picked: (FoodSummary?, String?) -> Void
    @State private var query = ""
    @State private var before: [FoodSummary] = []
    @State private var found: [FoodSummary] = []

    var body: some View {
        NomdNavigation {
            List {
                let name = query.trimmingCharacters(in: .whitespaces)
                if !name.isEmpty {
                    Button {
                        picked(nil, name)
                        dismiss()
                    } label: { Label("Only as “\(name)”", systemImage: "text.cursor") }
                }
                Section {
                    ForEach(name.isEmpty ? before : found, id: \.id) { food in
                        Button {
                            picked(food, nil)
                            dismiss()
                        } label: { FoodRow(food: food) }
                            .buttonStyle(.plain)
                    }
                } header: {
                    if name.isEmpty && !before.isEmpty { Text("Bought before") }
                }
            }
            .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "What is it?")
            .navigationTitle("Loose goods")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
            .task { before = (try? await model.api.looseFoods()) ?? [] }
            .task(id: query) {
                let words = query.trimmingCharacters(in: .whitespaces)
                guard !words.isEmpty else { return }
                // at once what was bought before, then the search of the server
                found = before.filter { $0.name.localizedCaseInsensitiveContains(words) }
                try? await Task.sleep(for: .milliseconds(350))
                guard !Task.isCancelled, let foods = try? await model.api.search(words, limit: 30), !Task.isCancelled else { return }
                found = foods
            }
        }
    }
}

// MARK: the live camera

/// The camera that scans on and on and takes photos meanwhile, without leaving its view.
@MainActor final class LiveScanner {
    static var available: Bool { DataScannerViewController.isSupported && DataScannerViewController.isAvailable }

    /// A code seen: called again for the same one only after it left the view, or after a while.
    var found: (String) -> Void = { _ in }
    fileprivate weak var controller: DataScannerViewController?
    private var seen: [String: Date] = [:]

    /// The same package held in the view flickers in and out of recognition: it counts once within this time.
    private static let quiet: TimeInterval = 2

    fileprivate func see(_ code: String) {
        let now = Date()
        defer { seen[code] = now }
        if let before = seen[code], now.timeIntervalSince(before) < Self.quiet { return }
        found(code)
    }

    /// The code is still in the view: its quiet time starts when it leaves.
    fileprivate func still(_ code: String) {
        seen[code] = Date()
    }

    /// A photo with the camera that scans, ready to send.
    func photo() async -> Data? {
        guard let controller, let image = try? await controller.capturePhoto() else { return nil }
        return Photos.prepared(image)
    }
}

private struct LiveScannerView: UIViewControllerRepresentable {
    let scanner: LiveScanner

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let controller = DataScannerViewController(
            recognizedDataTypes: [.barcode(symbologies: [.ean13, .ean8, .upce, .code128, .code39, .itf14])],
            qualityLevel: .balanced, isHighFrameRateTrackingEnabled: false, isHighlightingEnabled: true)
        controller.delegate = context.coordinator
        scanner.controller = controller
        return controller
    }

    func updateUIViewController(_ controller: DataScannerViewController, context: Context) {
        // starts again when the view comes back (a sheet closed, the app returned)
        if !controller.isScanning { try? controller.startScanning() }
    }

    static func dismantleUIViewController(_ controller: DataScannerViewController, coordinator: Coordinator) {
        controller.stopScanning()
    }

    func makeCoordinator() -> Coordinator { Coordinator(scanner: scanner) }

    final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        let scanner: LiveScanner

        init(scanner: LiveScanner) { self.scanner = scanner }

        private func codes(_ items: [RecognizedItem]) -> [String] {
            items.compactMap { item in
                guard case .barcode(let code) = item, let value = code.payloadStringValue, !value.isEmpty else { return nil }
                return value
            }
        }

        func dataScanner(_ scanner: DataScannerViewController, didAdd items: [RecognizedItem], allItems: [RecognizedItem]) {
            codes(items).forEach(self.scanner.see)
        }

        func dataScanner(_ scanner: DataScannerViewController, didUpdate items: [RecognizedItem], allItems: [RecognizedItem]) {
            codes(items).forEach(self.scanner.still)
        }

        func dataScanner(_ scanner: DataScannerViewController, didRemove items: [RecognizedItem], allItems: [RecognizedItem]) {
            codes(items).forEach(self.scanner.still)
        }
    }
}
#endif
