import Foundation
import Testing
import NomdProtocol
@testable import NomdClient

/// Receipts photographed on the phone: kept until the server has them, sent once, never lost.
@Suite struct ReceiptQueueTests {
    private let path = "/api/v1/receipts"

    private func queue(_ fake: FakeServer, folder: URL, key: String = "r1") -> ReceiptQueue {
        let store = MemoryCredentialStore()
        store.save(Credentials(token: "key"))
        let client = NomdClient(server: URL(string: "http://nomd.test:8080/")!, store: store, transport: fake)
        return ReceiptQueue(client: client, folder: folder, newKey: { key })
    }

    private func folder() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent("nomd-receipts-" + UUID().uuidString)
    }

    private func body(_ request: URLRequest) -> [String: Any] {
        (try? JSONSerialization.jsonObject(with: request.httpBody ?? Data())) as? [String: Any] ?? [:]
    }

    @Test func aReceiptIsKeptUntilTheServerHasIt() async throws {
        let folder = folder()
        let away = FakeServer()
        away.down(.notConnectedToInternet)
        let first = queue(away, folder: folder)
        try await first.add([ReceiptFileInput(name: "part-1.jpg", data: Data([1])), ReceiptFileInput(name: "part-2.jpg", data: Data([2]))])
        await first.send()
        #expect(await first.status.offline)
        #expect(await first.status.receipts.map(\.count) == [2])

        // the app was closed in the meantime
        let fake = FakeServer()
        fake.on("POST", path, 200, #"{"id":"s1","status":"waiting"}"#)
        let second = queue(fake, folder: folder)
        #expect(await second.status.waiting)
        await second.send()
        #expect(await second.status.receipts.isEmpty)
        let sent = body(fake.requests[0])
        #expect(sent["key"] as? String == "r1")
        #expect((sent["files"] as? [[String: Any]])?.map { $0["data"] as? String } == ["AQ==", "Ag=="])
        #expect(try FileManager.default.contentsOfDirectory(atPath: folder.path) == ["receipts.json"])
    }

    @Test func aRefusedReceiptStaysAndSaysWhy() async throws {
        let fake = FakeServer()
        fake.on("POST", path, 400, #"{"error":"Not a PDF"}"#)
        fake.on("POST", path, 200, #"{"id":"s1","status":"waiting"}"#)
        let queue = queue(fake, folder: folder())
        try await queue.add([ReceiptFileInput(data: Data([1]))])
        await queue.send()
        #expect(await queue.status.receipts.first?.refused != nil)
        #expect(await !queue.status.waiting)
        await queue.send()
        #expect(fake.requests.count == 1)
        await queue.retry("r1")
        #expect(await queue.status.receipts.isEmpty)
        try await queue.add([ReceiptFileInput(data: Data([1]))])
        await queue.remove("r1")
        #expect(await queue.status.receipts.isEmpty)
    }
}
