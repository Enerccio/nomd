#if canImport(UIKit)
import PhotosUI
import SwiftUI
import UIKit
import Vision
import VisionKit

/// Adds photos: the camera (where the phone has one) or the library. Gives the photos ready to send (JPEG, scaled).
struct PhotoButton<Label: View>: View {
    var multiple = true
    let add: ([Data]) -> Void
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
                    if let data = try? await item.loadTransferable(type: Data.self), let photo = Photos.prepared(data) {
                        photos.append(photo)
                    }
                }
                if !photos.isEmpty { add(photos) }
            }
        }
        .fullScreenCover(isPresented: $camera) {
            CameraView { image in
                camera = false
                if let image, let photo = Photos.prepared(image) { add([photo]) }
            }
            .ignoresSafeArea()
        }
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

/// Photos to send, small, each with a button that removes it.
struct PhotoStrip: View {
    @Binding var photos: [Data]

    var body: some View {
        if !photos.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack {
                    ForEach(Array(photos.enumerated()), id: \.offset) { index, data in
                        if let image = UIImage(data: data) {
                            Image(uiImage: image).resizable().scaledToFill()
                                .frame(width: 64, height: 64)
                                .clipShape(RoundedRectangle(cornerRadius: 8))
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
}
#endif
