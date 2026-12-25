import Foundation
import Testing
import NomdProtocol
@testable import NomdClient

/// The basket of a shopping trip on the phone: what is scanned is kept, sent in its order and survives the app's end.
@Suite struct ShoppingTests {
    private let scanPath = "/api/v1/shopping/trips/open/scan"

    private final class Keys: @unchecked Sendable {
        private let lock = NSLock()
        private var next = 0
        func key() -> String { lock.withLock { next += 1; return "k\(next)" } }
    }

    private func basket(_ fake: FakeServer, folder: URL, keys: Keys) -> ShoppingBasket {
        let store = MemoryCredentialStore()
        store.save(Credentials(token: "key"))
        let client = NomdClient(server: URL(string: "http://nomd.test:8080/")!, store: store, transport: fake)
        return ShoppingBasket(client: client, folder: folder, newKey: { keys.key() })
    }

    private func folder() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent("nomd-basket-" + UUID().uuidString)
    }

    private func item(_ id: String, name: String? = nil, barcode: String? = nil, left: Double = 1, unit: String = "package") -> String {
        let food = name.map { #""food":{"id":"f-\#($0)","name":"\#($0)","kind":"food","own":true,"perUnit":false,"portions":[],"hasPhoto":false},"# } ?? ""
        let code = barcode.map { #""barcode":"\#($0)","# } ?? ""
        return "{\(food)\(code)\"id\":\"\(id)\",\"waiting\":false,\"unit\":\"\(unit)\",\"left\":\(left)}"
    }

    private func answer(_ lookup: String, more: Bool = false, _ item: String) -> String {
        "{\"lookup\":\"\(lookup)\",\"more\":\(more),\"item\":\(item)}"
    }

    private func body(_ request: URLRequest) -> [String: Any] {
        (try? JSONSerialization.jsonObject(with: request.httpBody ?? Data())) as? [String: Any] ?? [:]
    }

    @Test func aScanIsShownAtOnceAndAnsweredByTheServer() async {
        let fake = FakeServer()
        fake.on("POST", scanPath, 200, answer("found", item("i1", name: "Oat flakes", barcode: "4006381333931")))
        fake.on("POST", scanPath, 200, answer("found", more: true, item("i1", name: "Oat flakes", barcode: "4006381333931", left: 2)))
        fake.on("POST", "/api/v1/shopping/scans/k1/count", 200, item("i1", name: "Oat flakes", barcode: "4006381333931", left: 1))
        let basket = basket(fake, folder: folder(), keys: Keys())
        await basket.scan("4006381333931")
        #expect(await basket.status.lines.first?.state == .sending)
        await basket.scan("4006381333931")
        #expect(await basket.status.lines.map(\.amount) == [2])
        await basket.send()
        #expect(await basket.status.lines.first?.name == "Oat flakes")
        #expect(await basket.status.lines.first?.state == .known)
        #expect(await basket.status.count == 2)
        #expect(await basket.status.waiting == 0)
        #expect(fake.requests.map { body($0)["key"] as? String } == ["k1", "k2"])
        await basket.count("k1", by: -1)
        await basket.send()
        #expect(await basket.status.count == 1)
        #expect(body(fake.requests[2])["amount"] as? Double == -1)
    }

    @Test func scansAndPhotosWithoutAConnectionAreSentAfterTheAppWasClosed() async {
        let fake = FakeServer()
        fake.down(.notConnectedToInternet)
        let folder = folder()
        let keys = Keys()
        var basket = basket(fake, folder: folder, keys: keys)
        let line = await basket.scan("2000000000015")
        await basket.photo(line.id, .front, Data([1, 2, 3]))
        await basket.photo(line.id, .date, Data([4]))
        await basket.loose(name: "Lemons")
        await basket.send()
        #expect(await basket.status.offline)
        #expect(await basket.status.waiting == 4)

        basket = self.basket(fake, folder: folder, keys: keys)
        #expect(await basket.status.lines.map(\.name) == ["Lemons", nil])
        #expect(await basket.status.lines.last?.photos == [.front, .date])
        fake.down(nil)
        fake.on("POST", scanPath, 200, answer("not_found", item("i1", barcode: "2000000")))
        fake.on("PUT", "/api/v1/shopping/scans/k1/photos/front", 200, item("i1", barcode: "2000000"))
        fake.on("PUT", "/api/v1/shopping/scans/k1/photos/date", 200, item("i1", barcode: "2000000"))
        fake.on("POST", scanPath, 200, answer("found", item("i2")))
        await basket.send()
        #expect(await basket.status.waiting == 0)
        #expect(await basket.status.offline == false)
        #expect(await basket.status.lines.map(\.item) == ["i2", "i1"])
        #expect(await basket.status.lines.last?.wantsPhotos == true)
        #expect(fake.requests.map { $0.url!.lastPathComponent } == ["scan", "front", "date", "scan"])
        #expect((try? FileManager.default.contentsOfDirectory(atPath: folder.path)) == ["basket.json"])
    }

    @Test func theBasketIsKeptAlsoAfterItsFolderWasCleared() async {
        let folder = folder()
        let keys = Keys()
        let basket = basket(FakeServer(), folder: folder, keys: keys)
        await basket.scan("4006381333931")
        await basket.clear()
        let line = await basket.scan("4006381333948")
        await basket.photo(line.id, .front, Data([1]))
        let again = self.basket(FakeServer(), folder: folder, keys: keys)
        #expect(await again.status.lines.map(\.barcode) == ["4006381333948"])
        #expect(await again.status.lines.first?.photos == [.front])
        #expect(await again.status.waiting == 2)
    }

    @Test func aLostAnswerIsAskedForAgainWithTheSameKey() async {
        let fake = FakeServer()
        fake.drop(.networkConnectionLost)
        fake.on("POST", scanPath, 200, answer("found", item("i1", name: "Rice")))
        let basket = basket(fake, folder: folder(), keys: Keys())
        await basket.scan("4006381333931")
        await basket.send()
        #expect(await basket.status.waiting == 1)
        await basket.send()
        #expect(await basket.status.waiting == 0)
        #expect(fake.requests.map { body($0)["key"] as? String } == ["k1", "k1"])
    }

    @Test func weighedGoodsOfOneCodeAreOneLine() async {
        let fake = FakeServer()
        fake.on("POST", scanPath, 200, answer("not_found", item("i1", barcode: "2812345", left: 250, unit: "grams")))
        fake.on("POST", scanPath, 200, answer("not_found", more: true, item("i1", barcode: "2812345", left: 600, unit: "grams")))
        let basket = basket(fake, folder: folder(), keys: Keys())
        await basket.scan("2812345002504")
        await basket.scan("2812345003501")
        await basket.send()
        #expect(await basket.status.lines.map(\.amount) == [600])
        #expect(await basket.status.count == 1)
    }

    @Test func doneEmptiesTheBasketAndTheServersTripIsShown() async {
        let fake = FakeServer()
        fake.on("GET", "/api/v1/shopping/trips/open", 200,
                "{\"id\":\"t1\",\"open\":true,\"items\":[\(item("i7", name: "Milk", left: 2)),\(item("i8", barcode: "4006381333948"))]}")
        fake.on("POST", "/api/v1/shopping/trips/open/done", 200, #"{"id":"t1","open":false,"items":[]}"#)
        let basket = basket(fake, folder: folder(), keys: Keys())
        await basket.refresh()
        #expect(await basket.status.open)
        #expect(await basket.status.lines.map(\.name) == ["Milk", nil])
        #expect(await basket.status.lines.map(\.state) == [.known, .unknown])
        await basket.done()
        #expect(await basket.status.lines.isEmpty)
        #expect(await basket.status.open == false)
        await basket.send()
        #expect(await basket.status.waiting == 0)
        #expect(fake.requests.last?.url?.lastPathComponent == "done")
    }

    @Test func aRefusedCallDoesNotStopTheOthers() async {
        let fake = FakeServer()
        fake.on("POST", scanPath, 200, answer("not_found", item("i1", barcode: "4006381333931")))
        fake.on("PUT", "/api/v1/shopping/scans/k1/photos/front", 400, #"{"error":"Not a picture"}"#)
        fake.on("POST", scanPath, 200, answer("found", item("i2", name: "Lemons")))
        let basket = basket(fake, folder: folder(), keys: Keys())
        await basket.scan("4006381333931")
        await basket.photo("k1", .front, Data([1]))
        await basket.loose(name: "Lemons")
        await basket.send()
        #expect(await basket.status.waiting == 0)
        #expect(await basket.status.lines.count == 2)
    }

    @Test func aShopsOwnCodeIsOfTheGoodsItsFirstDigitsName() {
        let line = BasketLine(id: "a", barcode: "2966666", state: .unknown)
        #expect(line.isOf("2966666001233"))
        #expect(!line.isOf("2955555001238"))
        #expect(BasketLine(id: "b", barcode: "5901234123457", state: .known).isOf("5901234123457"))
        #expect(!BasketLine(id: "b", barcode: "5901234123457", state: .known).isOf("5901234999999"))
        #expect(!BasketLine(id: "c", state: .known).isOf("5901234123457"))
    }
}

@Suite struct StockRemindersTests {
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }

    private func item(_ name: String, until: String? = nil, waiting: Bool = false, cold: StoragePlace? = nil, added: String? = nil,
                      left: Double = 1) -> StockItem {
        StockItem(id: name, name: name, waiting: waiting, unit: .package, left: left, until: until, addedAt: added, coldPlace: cold)
    }

    @Test func foodIsRemindedWhenItsWarningBeginsAndOnItsLastDay() {
        let now = ISO8601DateFormatter().date(from: "2026-12-10T12:00:00Z")!
        let inventory = Inventory(today: "2026-12-10", settings: StockSettings(warnDays: 3), places: [], items: [
            item("Yogurt", until: "2026-12-15"), item("Ham", until: "2026-12-15"), item("Milk", until: "2026-12-11"),
            item("Old", until: "2026-12-01"), item("Eaten", until: "2026-12-15", left: 0), item("Rice"),
        ], stored: [])
        let plan = StockReminders.plan(inventory, now: now, calendar: calendar)
        #expect(plan.map(\.id) == ["stock-2026-12-11", "stock-2026-12-12", "stock-2026-12-15"])
        #expect(plan.map(\.names) == [["Milk"], ["Yogurt", "Ham"], ["Yogurt", "Ham"]])
        #expect(plan[0].at == ISO8601DateFormatter().date(from: "2026-12-11T09:00:00Z"))
    }

    @Test func chilledFoodStillWaitingIsRemindedAfterTwoHours() {
        let now = ISO8601DateFormatter().date(from: "2026-12-10T12:00:00Z")!
        let waiting = [item("Fish", waiting: true, cold: .fridge, added: "2026-12-10T12:30:00+01:00"),
                       item("Peas", waiting: true, cold: .freezer, added: "2026-12-10T12:45:00+01:00"),
                       item("Rice", waiting: true, added: "2026-12-10T10:00:00+01:00")]
        let plan = StockReminders.plan(Inventory(today: "2026-12-10", settings: StockSettings(), places: [], items: waiting, stored: []),
                                       now: now, calendar: calendar)
        #expect(plan == [StockReminder(id: "stock-cold", kind: .cold, at: ISO8601DateFormatter().date(from: "2026-12-10T13:30:00Z")!,
                                       names: ["Fish", "Peas"])])
        #expect(StockReminders.plan(Inventory(today: "2026-12-10", settings: StockSettings(), places: [], items: waiting, stored: []),
                                    now: now.addingTimeInterval(7200), calendar: calendar).isEmpty)
    }
}
