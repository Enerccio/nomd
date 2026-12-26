#if canImport(UIKit)
import PhotosUI
import SwiftUI
import UIKit
import NomdProtocol
import UniformTypeIdentifiers
import Vision
import VisionKit

/// Adds photos: the camera (where the phone has one), the library or the clipboard (the system's Paste).
/// Gives the photos ready to send (JPEG, scaled). With `addDocuments` its Paste also takes a copied PDF; PDFs from
/// Files are picked with `DocumentButton`.
struct PhotoButton<Label: View>: View {
    var multiple = true
    let add: ([Data]) -> Void
    var addDocuments: (([DocumentInput]) -> Void)? = nil
    /// Makes a photo ready to send.
    var prepare: (UIImage) -> Data? = { Photos.prepared($0) }
    @ViewBuilder let label: () -> Label
    @State private var camera = false
    @State private var library = false
    @State private var picked: [PhotosPickerItem] = []

    var body: some View {
        Menu {
            if UIImagePickerController.isSourceTypeAvailable(.camera) {
                Button { camera = true } label: { SwiftUI.Label("Take a photo", systemImage: "camera") }
            }
            Button { library = true } label: { SwiftUI.Label(multiple ? "Choose photos" : "Choose a photo", systemImage: "photo.on.rectangle") }
            // the system's paste button: it reads the clipboard without iOS asking to allow pasting, and is off
            // while the clipboard holds nothing it takes
            PasteButton(supportedContentTypes: addDocuments == nil ? [.image] : [.image, .pdf]) { providers in
                Task { await paste(providers) }
            }
        } label: {
            label()
        }
        .photosPicker(isPresented: $library, selection: $picked, maxSelectionCount: multiple ? 6 : 1, matching: .images)
        .onChange(of: picked) { _, items in
            guard !items.isEmpty else { return }
            picked = []
            Task {
                var photos: [Data] = []
                for item in items {
                    if let data = try? await item.loadTransferable(type: Data.self), let photo = UIImage(data: data).flatMap(prepare) {
                        photos.append(photo)
                    }
                }
                if !photos.isEmpty { add(photos) }
            }
        }
        .fullScreenCover(isPresented: $camera) {
            CameraView { image in
                camera = false
                if let image, let photo = prepare(image) { add([photo]) }
            }
            .ignoresSafeArea()
        }
    }

    /// Adds the pictures (and PDFs) pasted.
    private func paste(_ providers: [NSItemProvider]) async {
        var photos: [Data] = []
        var documents: [DocumentInput] = []
        for provider in providers {
            if addDocuments != nil, provider.hasItemConformingToTypeIdentifier(UTType.pdf.identifier) {
                if let data = await Self.load(provider, .pdf), data.count <= Documents.maxBytes,
                   data.starts(with: Array("%PDF".utf8)) {
                    let name = provider.suggestedName.map { $0.hasSuffix(".pdf") ? $0 : $0 + ".pdf" }
                        ?? (documents.isEmpty ? "pasted.pdf" : "pasted-\(documents.count + 1).pdf")
                    documents.append(DocumentInput(name: name, data: data))
                }
            } else if let data = await Self.load(provider, .image), let photo = UIImage(data: data).flatMap(prepare) {
                photos.append(photo)
            }
        }
        if !multiple { photos = Array(photos.prefix(1)) }
        await MainActor.run {
            if !photos.isEmpty { add(photos) }
            if !documents.isEmpty { addDocuments?(documents) }
        }
    }

    private static func load(_ provider: NSItemProvider, _ type: UTType) async -> Data? {
        await withCheckedContinuation { continuation in
            _ = provider.loadDataRepresentation(for: type) { data, _ in continuation.resume(returning: data) }
        }
    }
}

/// Picks PDFs from Files (a restaurant's nutrition table), ready to send.
struct DocumentButton<Label: View>: View {
    let add: ([DocumentInput]) -> Void
    @ViewBuilder let label: () -> Label
    @State private var files = false

    var body: some View {
        Button { files = true } label: { label() }
            .fileImporter(isPresented: $files, allowedContentTypes: [.pdf], allowsMultipleSelection: true) { result in
                guard let urls = try? result.get() else { return }
                let documents = urls.compactMap(Documents.read)
                if !documents.isEmpty { add(documents) }
            }
    }
}

/// The text field of a chat whose Paste (the edit menu, ⌘V) also takes the clipboard's pictures, and PDFs with
/// `pasteDocuments`, beside text: SwiftUI's field pastes text only. 1 to 5 lines, then it scrolls.
struct ChatTextField: View {
    let placeholder: LocalizedStringKey
    @Binding var text: String
    @Binding var focused: Bool
    var pastePhotos: (([Data]) -> Void)? = nil
    var pasteDocuments: (([DocumentInput]) -> Void)? = nil

    var body: some View {
        PastingTextView(text: $text, focused: $focused, pastePhotos: pastePhotos, pasteDocuments: pasteDocuments)
            .overlay(alignment: .topLeading) {
                if text.isEmpty {
                    Text(placeholder).foregroundStyle(.tertiary).lineLimit(1)
                        .padding(.horizontal, 9).padding(.vertical, 8)
                        .allowsHitTesting(false)
                }
            }
            .background(Color(uiColor: .systemBackground), in: RoundedRectangle(cornerRadius: 6))
            .overlay(RoundedRectangle(cornerRadius: 6).stroke(Color(uiColor: .separator), lineWidth: 0.5))
    }
}

private struct PastingTextView: UIViewRepresentable {
    @Binding var text: String
    @Binding var focused: Bool
    let pastePhotos: (([Data]) -> Void)?
    let pasteDocuments: (([DocumentInput]) -> Void)?

    final class View: UITextView {
        var pastePhotos: (([Data]) -> Void)?
        var pasteDocuments: (([DocumentInput]) -> Void)?

        /// Whether the clipboard holds something the chat takes besides text.
        private var attachable: Bool {
            let board = UIPasteboard.general
            return pastePhotos != nil && board.hasImages
                || pasteDocuments != nil && board.contains(pasteboardTypes: [UTType.pdf.identifier])
        }

        override func canPerformAction(_ action: Selector, withSender sender: Any?) -> Bool {
            if action == #selector(paste(_:)) && attachable { return true }
            return super.canPerformAction(action, withSender: sender)
        }

        override func paste(_ sender: Any?) {
            guard attachable else { return super.paste(sender) }
            let board = UIPasteboard.general
            var documents: [DocumentInput] = []
            if pasteDocuments != nil {
                for item in board.items {
                    if let data = item[UTType.pdf.identifier] as? Data, data.count <= Documents.maxBytes,
                       data.starts(with: Array("%PDF".utf8)) {
                        documents.append(DocumentInput(name: documents.isEmpty ? "pasted.pdf" : "pasted-\(documents.count + 1).pdf",
                                                       data: data))
                    }
                }
            }
            let photos = pastePhotos == nil ? [] : (board.images ?? []).compactMap { Photos.prepared($0) }
            if !photos.isEmpty { pastePhotos?(photos) }
            if !documents.isEmpty { pasteDocuments?(documents) }
            // a picture copied in Safari comes with its address: the picture is what is pasted
            if photos.isEmpty && documents.isEmpty { super.paste(sender) }
        }
    }

    final class Coordinator: NSObject, UITextViewDelegate {
        var parent: PastingTextView

        init(_ parent: PastingTextView) { self.parent = parent }

        func textViewDidChange(_ textView: UITextView) {
            parent.text = textView.text
            textView.invalidateIntrinsicContentSize()
        }

        func textViewDidBeginEditing(_ textView: UITextView) { if !parent.focused { parent.focused = true } }

        func textViewDidEndEditing(_ textView: UITextView) { if parent.focused { parent.focused = false } }
    }

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> View {
        let view = View()
        view.delegate = context.coordinator
        view.font = .preferredFont(forTextStyle: .body)
        view.adjustsFontForContentSizeCategory = true
        view.backgroundColor = .clear
        view.textContainerInset = UIEdgeInsets(top: 8, left: 4, bottom: 8, right: 4)
        view.isScrollEnabled = false
        view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        return view
    }

    func updateUIView(_ view: View, context: Context) {
        context.coordinator.parent = self
        view.pastePhotos = pastePhotos
        view.pasteDocuments = pasteDocuments
        if view.text != text { view.text = text }
        if !focused && view.isFirstResponder { view.resignFirstResponder() }
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView view: View, context: Context) -> CGSize? {
        let width = proposal.width ?? 200
        let line = view.font?.lineHeight ?? 20
        let most = line * 5 + view.textContainerInset.top + view.textContainerInset.bottom
        let height = view.sizeThatFits(CGSize(width: width, height: .greatestFiniteMagnitude)).height
        // set only when it changes: setting it lays the view out again, which would ask for its size again
        if view.isScrollEnabled != (height > most) { view.isScrollEnabled = height > most }
        return CGSize(width: width, height: min(height, most))
    }
}

/// The camera of UIKit: a photo, or nil when the user cancels.
struct CameraView: UIViewControllerRepresentable {
    let done: (UIImage?) -> Void

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = .camera
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ controller: UIImagePickerController, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator(done: done) }

    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let done: (UIImage?) -> Void

        init(done: @escaping (UIImage?) -> Void) { self.done = done }

        func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            done(info[.originalImage] as? UIImage)
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            done(nil)
        }
    }
}

/// Scans a barcode of a product or a QR code with the camera; where the phone can't (the Simulator), the code is typed.
struct CodeScanner: View {
    enum Kind { case barcode, qr }

    let kind: Kind
    let found: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var typed = ""

    var body: some View {
        NomdNavigation {
            VStack(spacing: 16) {
                if DataScannerViewController.isSupported && DataScannerViewController.isAvailable {
                    ScannerView(kind: kind) { code in
                        found(code)
                        dismiss()
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                    Text(kind == .qr ? "Point the camera at the QR code of the server's settings." : "Point the camera at the barcode.")
                        .font(.footnote).foregroundStyle(.secondary)
                } else {
                    ContentUnavailableView("No camera scanner", systemImage: "camera",
                                           description: Text(kind == .qr ? "Paste the pairing link instead." : "Type the barcode instead."))
                }
                HStack {
                    TextField(kind == .qr ? "nomd://pair?..." : "Barcode", text: $typed)
                        .textFieldStyle(.roundedBorder)
                        .keyboardType(kind == .qr ? .URL : .numberPad)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                    Button("Use") {
                        found(typed.trimmingCharacters(in: .whitespacesAndNewlines))
                        dismiss()
                    }
                    .disabled(typed.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .padding()
            .navigationTitle(kind == .qr ? "Scan the QR code" : "Scan a barcode")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
            }
        }
    }
}

private struct ScannerView: UIViewControllerRepresentable {
    let kind: CodeScanner.Kind
    let found: (String) -> Void

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let symbologies: [VNBarcodeSymbology] = kind == .qr ? [.qr] : [.ean13, .ean8, .upce, .code128, .code39, .itf14]
        let scanner = DataScannerViewController(recognizedDataTypes: [.barcode(symbologies: symbologies)],
                                                qualityLevel: .balanced, isHighlightingEnabled: true)
        scanner.delegate = context.coordinator
        try? scanner.startScanning()
        return scanner
    }

    func updateUIViewController(_ controller: DataScannerViewController, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator(found: found) }

    final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        let found: (String) -> Void
        private var done = false

        init(found: @escaping (String) -> Void) { self.found = found }

        func dataScanner(_ scanner: DataScannerViewController, didAdd items: [RecognizedItem], allItems: [RecognizedItem]) {
            guard !done else { return }
            for item in items {
                if case .barcode(let code) = item, let value = code.payloadStringValue, !value.isEmpty {
                    done = true
                    scanner.stopScanning()
                    found(value)
                    return
                }
            }
        }
    }
}

/// PDFs picked to send.
enum Documents {
    /// The most a PDF may weigh.
    static let maxBytes = 20 * 1024 * 1024

    /// The PDF at the URL Files gave, `nil` when it can't be read or is too large.
    static func read(_ url: URL) -> DocumentInput? {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        guard let data = try? Data(contentsOf: url), data.count <= maxBytes, data.starts(with: Array("%PDF".utf8)) else {
            return nil
        }
        return DocumentInput(name: url.lastPathComponent, data: data)
    }
}

/// PDFs to send, each with its name and a button that removes it.
struct DocumentStrip: View {
    @Binding var documents: [DocumentInput]

    var body: some View {
        if !documents.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack {
                    ForEach(Array(documents.enumerated()), id: \.offset) { index, document in
                        HStack(spacing: 4) {
                            Image(systemName: "doc.text")
                            Text(document.name ?? "PDF").lineLimit(1)
                            Button {
                                documents.remove(at: index)
                            } label: {
                                Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                            }
                            .accessibilityLabel("Remove")
                        }
                        .font(.footnote)
                        .padding(.horizontal, 8).padding(.vertical, 6)
                        .background(Color.secondary.opacity(0.12), in: Capsule())
                    }
                }
            }
        }
    }
}

/// A photo as a small square, made from the photo's data once and off the main thread: a chat with many photos of the
/// scale would otherwise decode every full photo again on each redraw (as when the phone is unlocked).
struct PhotoThumbnail: View {
    let data: Data
    let side: CGFloat
    @State private var image: UIImage?
    @Environment(\.displayScale) private var displayScale

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                Color.secondary.opacity(0.12)
            }
        }
        .frame(width: side, height: side)
        .clipShape(RoundedRectangle(cornerRadius: 8))
        .task(id: data) {
            let pixels = side * displayScale
            let data = data
            image = await Task.detached(priority: .userInitiated) {
                // the shorter side fills the square, as scaledToFill shows it
                guard let full = UIImage(data: data), full.size.width > 0, full.size.height > 0 else { return nil }
                let scale = min(1, pixels / min(full.size.width, full.size.height))
                return full.preparingThumbnail(of: CGSize(width: (full.size.width * scale).rounded(),
                                                          height: (full.size.height * scale).rounded()))
            }.value
        }
    }
}

/// Photos to send, small, each with a button that removes it.
struct PhotoStrip: View {
    @Binding var photos: [Data]

    var body: some View {
        if !photos.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack {
                    ForEach(Array(photos.enumerated()), id: \.offset) { index, data in
                        PhotoThumbnail(data: data, side: 64)
                            .overlay(alignment: .topTrailing) {
                                Button {
                                    photos.remove(at: index)
                                } label: {
                                    Image(systemName: "xmark.circle.fill").symbolRenderingMode(.palette)
                                        .foregroundStyle(.white, .black.opacity(0.6))
                                }
                                .padding(2)
                            }
                    }
                }
            }
        }
    }
}
#endif
