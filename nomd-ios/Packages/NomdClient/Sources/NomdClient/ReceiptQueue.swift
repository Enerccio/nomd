import Foundation
import NomdProtocol

/// A receipt on the phone that the server does not have yet.
public struct WaitingReceipt: Codable, Sendable, Identifiable, Equatable {
    struct Part: Codable, Sendable, Equatable {
        var name: String?
        /// The file in the folder.
        var file: String
    }

    /// The key the server knows it by: sent again, it is added once.
    public let id: String
    var parts: [Part]
    public var added: Date
    /// Why the server did not take it; it stays here until the user removes or sends it again.
    public var refused: String?

    /// How many photos or PDFs it has.
    public var count: Int { parts.count }
}

public struct ReceiptQueueStatus: Sendable, Equatable {
    public var receipts: [WaitingReceipt] = []
    /// The server could not be reached at the last try.
    public var offline = false
    public init() {}

    /// Whether something is still to be sent.
    public var waiting: Bool { receipts.contains { $0.refused == nil } }
}

/// The receipts photographed on this phone: each is kept on the device first and sent in the background, so nothing is lost
/// without a connection or when the app is closed. The server reads them.
public actor ReceiptQueue {
    /// The most that goes in one request, before base64: the server takes 16 MB.
    public static let maxBytes = 11 * 1024 * 1024
    /// The most photos or PDFs of one receipt.
    public static let maxFiles = 12

    private let client: NomdClient
    private let folder: URL
    private var receipts: [WaitingReceipt] = []
    private var offline = false
    private var sending = false
    private var handler: (@Sendable (ReceiptQueueStatus) -> Void)?
    private let encoder = NomdJSON.makeEncoder()
    private let newKey: @Sendable () -> String
    private var list: URL { folder.appendingPathComponent("receipts.json") }

    public init(client: NomdClient, folder: URL, newKey: @escaping @Sendable () -> String = { UUID().uuidString.lowercased() }) {
        self.client = client
        self.folder = folder
        self.newKey = newKey
        if let data = try? Data(contentsOf: folder.appendingPathComponent("receipts.json")),
           let read = try? NomdJSON.makeDecoder().decode([WaitingReceipt].self, from: data) {
            receipts = read
        }
    }

    public func onStatus(_ handler: @escaping @Sendable (ReceiptQueueStatus) -> Void) {
        self.handler = handler
        handler(status)
    }

    public var status: ReceiptQueueStatus {
        var status = ReceiptQueueStatus()
        status.receipts = receipts
        status.offline = offline
        return status
    }

    /// Keeps a receipt's photos or PDF. Throws when they cannot be written: then nothing is kept.
    @discardableResult
    public func add(_ files: [ReceiptFileInput]) throws -> WaitingReceipt {
        let key = newKey()
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        var parts: [WaitingReceipt.Part] = []
        do {
            for (index, file) in files.enumerated() {
                let name = key + "-\(index)"
                try file.data.write(to: folder.appendingPathComponent(name), options: .atomic)
                parts.append(.init(name: file.name, file: name))
            }
            let receipt = WaitingReceipt(id: key, parts: parts, added: Date())
            try write(receipts + [receipt])
            receipts.append(receipt)
            handler?(status)
            return receipt
        } catch {
            for part in parts { try? FileManager.default.removeItem(at: folder.appendingPathComponent(part.file)) }
            throw error
        }
    }

    /// Tries a refused receipt again.
    public func retry(_ id: String) async {
        if let index = receipts.firstIndex(where: { $0.id == id }) { receipts[index].refused = nil }
        save()
        await send()
    }

    public func remove(_ id: String) {
        for receipt in receipts where receipt.id == id {
            for part in receipt.parts { try? FileManager.default.removeItem(at: folder.appendingPathComponent(part.file)) }
        }
        receipts.removeAll { $0.id == id }
        save()
    }

    /// Forgets everything (the user logged out).
    public func clear() {
        receipts = []
        try? FileManager.default.removeItem(at: folder)
        handler?(status)
    }

    /// Sends what waits, the oldest first; stops when the server cannot be reached.
    public func send() async {
        guard !sending else { return }
        sending = true
        defer { sending = false }
        while let receipt = receipts.first(where: { $0.refused == nil }) {
            do {
                let files = receipt.parts.compactMap { part in
                    (try? Data(contentsOf: folder.appendingPathComponent(part.file))).map { ReceiptFileInput(name: part.name, data: $0) }
                }
                let body = try encoder.encode(ReceiptInput(key: receipt.id, files: files))
                _ = try await client.deliver("POST", "/receipts", body: body, timeout: 180)
                offline = false
                remove(receipt.id)
            } catch let error as ServerError where (400..<500).contains(error.status) && ![401, 408, 429].contains(error.status) {
                offline = false
                if let index = receipts.firstIndex(where: { $0.id == receipt.id }) { receipts[index].refused = error.message }
                save()
            } catch {
                offline = Offline.unreachable(error)
                handler?(status)
                return
            }
        }
    }

    private func write(_ receipts: [WaitingReceipt]) throws {
        try encoder.encode(receipts).write(to: list, options: .atomic)
    }

    private func save() {
        try? write(receipts)
        handler?(status)
    }
}
