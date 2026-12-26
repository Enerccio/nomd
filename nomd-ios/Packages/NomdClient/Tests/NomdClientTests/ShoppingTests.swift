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

    private let listPath = "/api/v1/shopping/list"

    private func row(_ id: String, _ name: String, ticked: Bool = false, barcode: String? = nil, notFood: Bool = false) -> String {
        let codes = barcode.map { "\"\($0)\"" } ?? ""
        return #"{"id":"\#(id)","name":"\#(name)","unit":"package","amount":2,"origin":"hand","own":false,"notFood":\#(notFood),"ticked":\#(ticked),"plans":[],"barcodes":[\#(codes)]}"#
    }

    private func list(_ rows: String...) -> String {
        "{\"items\":[\(rows.joined(separator: ","))],\"offers\":[],\"plans\":[]}"
    }

    @Test func rowsTickedWithoutAConnectionAreSentInTheirOrderAfterTheAppWasClosed() async throws {
        let fake = FakeServer()
        let code = "4006381333931"
        let done = list(row("r1", "Rice", ticked: true), row("r2", "Lemons", ticked: true), row("r3", "Candles"))
        fake.on("GET", listPath, 200, list(row("r1", "Rice", barcode: code), row("r2", "Lemons"), row("r3", "Candles", notFood: true)))
        fake.on("GET", listPath, 200, done)
        let folder = folder()
        let keys = Keys()
        var basket = basket(fake, folder: folder, keys: keys)
        await basket.refresh()
        let rows = await basket.status.toBuy
        try #require(rows.map(\.name) == ["Rice", "Lemons", "Candles"])
        fake.down(.notConnectedToInternet)
        let before = fake.requests.count
        await basket.tick(rows[2])
        #expect(await !basket.status.open)
        await basket.tick(rows[1])
        #expect(await basket.status.open)
        // a scan ticks its row at once too
        await basket.scan(code)
        #expect(await basket.status.toBuy.isEmpty)
        await basket.untick(rows[2])
        await basket.send()
        #expect(await basket.status.waiting == 4)

        basket = self.basket(fake, folder: folder, keys: keys)
        #expect(await basket.status.ticked.map(\.name) == ["Rice", "Lemons"])
        fake.down(nil)
        // the first answer is lost: the tick is sent again with its key
        fake.drop(.networkConnectionLost)
        fake.on("POST", listPath + "/r3/tick", 200, list(row("r1", "Rice"), row("r2", "Lemons"), row("r3", "Candles", ticked: true)))
        fake.on("POST", listPath + "/r3/tick", 200, done)
        fake.on("POST", listPath + "/r2/tick", 200, list(row("r1", "Rice", barcode: code), row("r2", "Lemons", ticked: true), row("r3", "Candles", ticked: true)))
        fake.on("POST", scanPath, 200, answer("found", item("i1", name: "Rice", barcode: code)))
        fake.on("GET", "/api/v1/shopping/trips/open", 200,
                "{\"id\":\"t1\",\"open\":true,\"items\":[\(item("i1", name: "Rice", barcode: code)),\(item("i2", name: "Lemons"))]}")
        await basket.send()
        await basket.send()
        #expect(await basket.status.waiting == 0)
        let sent = fake.requests.dropFirst(before).filter { $0.httpMethod == "POST" }.map(body)
        #expect(sent.map { $0["key"] as? String } == ["k1", "k1", "k2", "k3", "k4"])
        #expect(sent.last?["of"] as? String == "k1")
        #expect(sent[2]["name"] as? String == "Lemons")
        #expect(await basket.status.toBuy.map(\.name) == ["Candles"])
        // the loose goods ticked are in the basket
        #expect(await Set(basket.status.lines.compactMap(\.name)) == ["Rice", "Lemons"])
    }

    @Test func aRowIsAnotherBrandInTheBasketAndDoneTakesWhatIsTickedOffTheList() async throws {
        let fake = FakeServer()
        fake.on("GET", listPath, 200, list(row("r1", "Rice"), row("r2", "Oil")))
        fake.on("POST", scanPath, 200, answer("found", item("i1", name: "Basmati rice", barcode: "4006381333931")))
        fake.on("POST", listPath + "/r1/tick", 200, list(row("r1", "Rice", ticked: true), row("r2", "Oil")))
        fake.on("POST", "/api/v1/shopping/trips/open/done", 200, #"{"id":"t1","open":false,"items":[]}"#)
        let basket = basket(fake, folder: folder(), keys: Keys())
        await basket.refresh()
        let line = await basket.scan("4006381333931")
        let rice = try #require(await basket.status.toBuy.first)
        await basket.tick(rice, scanned: line, remember: true)
        #expect(await basket.status.toBuy.map(\.name) == ["Oil"])
        await basket.done()
        #expect(await basket.status.list?.items.map(\.name) == ["Oil"])
        await basket.send()
        let calls = fake.requests.filter { $0.httpMethod == "POST" }
        #expect(calls.map { $0.url?.lastPathComponent } == ["scan", "tick", "done"])
        #expect(body(calls[1])["scan"] as? String == line.id)
        #expect(body(calls[1])["remember"] as? Bool == true)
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
