import Foundation
import NomdProtocol

/// Something in the basket of the shopping trip, as the phone shows it: the server's lot once it answered, else what was
/// scanned here.
public struct BasketLine: Codable, Sendable, Identifiable, Equatable {
    public enum State: String, Codable, Sendable {
        /// The server has not answered yet.
        case sending
        case known
        /// Nobody knows the barcode: photos of the package say what it is.
        case unknown
        /// Not known here, and Open Food Facts could not be asked.
        case unreachable
    }

    /// The key of its first scan, or the lot's id for one that came from the server.
    public let id: String
    /// The lot on the server, once it is known.
    public var item: String?
    public var barcode: String?
    public var name: String?
    public var food: FoodSummary?
    public var amount: Double
    /// Goods the shop weighed: the amount is grams.
    public var byWeight = false
    /// Of one package, in grams.
    public var size: Double?
    public var state: State
    public var photos: [ProductPhoto] = []

    public init(id: String, item: String? = nil, barcode: String? = nil, name: String? = nil, food: FoodSummary? = nil,
                amount: Double = 1, state: State) {
        self.id = id
        self.item = item
        self.barcode = barcode
        self.name = name
        self.food = food
        self.amount = amount
        self.state = state
    }

    /// Whether photos of the package are wanted: nobody knows what it is.
    public var wantsPhotos: Bool { state == .unknown || state == .unreachable }

    /// Whether a code scanned is of these goods: a shop's own code says so with its first seven digits, all that the
    /// server keeps of it.
    public func isOf(_ code: String) -> Bool {
        func goods(_ code: String) -> Substring { code.count == 13 && code.hasPrefix("2") ? code.prefix(7) : code[...] }
        return barcode.map { goods($0) == goods(code) } ?? false
    }
}

/// What the app shows of the basket.
public struct BasketStatus: Sendable, Equatable {
    public var lines: [BasketLine] = []
    /// Calls not on the server yet (scans, counts, photos).
    public var waiting = 0
    /// The server could not be reached at the last call.
    public var offline = false
    /// A trip goes on (here or on the server).
    public var open = false
    /// The shopping list as the server had it last, with what was ticked here since; nil before it was read.
    public var list: ShoppingList?
    public init() {}

    /// The rows of the shopping list still to be bought.
    public var toBuy: [ShoppingItem] { (list?.items ?? []).filter { !$0.ticked } }

    /// The rows of the shopping list that are ticked.
    public var ticked: [ShoppingItem] { (list?.items ?? []).filter(\.ticked) }

    /// How many things are in it: packages, a weighed thing counts one.
    public var count: Int { lines.reduce(0) { $0 + ($1.byWeight ? 1 : Int($1.amount.rounded())) } }
}

/// The shopping trip on the phone: every scan, count and photo is kept in a queue on the device first and sent in its
/// order in the background, so the shopping goes on without a connection and after the app was closed. The rows ticked on
/// the shopping list go the same way. Everything has a key of its own: a call sent again (its answer was lost) changes nothing on the server.
public actor ShoppingBasket {
    struct Call: Codable, Sendable, Equatable {
        enum Kind: String, Codable, Sendable { case scan, count, photo, tick, done, drop }
        var kind: Kind
        var line: String
        /// The key the server knows the call by.
        var key: String
        var barcode: String?
        var food: String?
        var name: String?
        var amount: Double?
        var photo: ProductPhoto?
        /// The photo's file in the folder.
        var file: String?
        /// The tick of the shopping list's row `line`, or its taking back.
        var tick: ShoppingTick?
    }

    private struct Kept: Codable {
        var lines: [BasketLine] = []
        var calls: [Call] = []
        var open = false
        /// The names of the barcodes scanned before, to show one without a connection.
        var names: [String: String] = [:]
        /// The shopping list as the server had it last.
        var list: ShoppingList?
    }

    private let client: NomdClient
    private let folder: URL
    private var kept = Kept()
    private var offline = false
    private var flushing = false
    private var handler: (@Sendable (BasketStatus) -> Void)?
    private let encoder = NomdJSON.makeEncoder()
    private let decoder = NomdJSON.makeDecoder()
    private let newKey: @Sendable () -> String
    private static let namesKept = 500

    public init(client: NomdClient, folder: URL, newKey: @escaping @Sendable () -> String = { UUID().uuidString.lowercased() }) {
        self.client = client
        self.folder = folder
        self.newKey = newKey
        if let data = try? Data(contentsOf: folder.appendingPathComponent("basket.json")),
           let read = try? decoder.decode(Kept.self, from: data) {
            kept = read
        }
    }

    public func onStatus(_ handler: @escaping @Sendable (BasketStatus) -> Void) {
        self.handler = handler
        handler(status)
    }

    public var status: BasketStatus {
        var status = BasketStatus()
        status.lines = kept.lines
        status.waiting = kept.calls.count
        status.offline = offline
        status.open = kept.open
        status.list = kept.list
        status.list?.items = ticked(kept.list?.items ?? [])
        return status
    }

    /// The rows with what waits here done to them, as the server will do it.
    private func ticked(_ rows: [ShoppingItem]) -> [ShoppingItem] {
        var rows = rows
        for call in kept.calls {
            switch call.kind {
            case .tick:
                for index in rows.indices where rows[index].id == call.line { rows[index].ticked = call.tick?.ticked != false }
            case .scan:
                if let code = call.barcode, let index = rows.firstIndex(where: { !$0.ticked && $0.barcodes.contains(code) }) {
                    rows[index].ticked = true
                }
            case .done: rows.removeAll(where: \.ticked)
            case .drop: for index in rows.indices { rows[index].ticked = false }
            case .count, .photo: break
            }
        }
        return rows
    }

    // MARK: what the user does

    /// A barcode scanned: one more of what is in the basket, else a new line at its top.
    @discardableResult
    public func scan(_ barcode: String) -> BasketLine {
        let key = newKey()
        kept.open = true
        let known = kept.lines.firstIndex { $0.barcode == barcode && !$0.byWeight && !Self.weighed(barcode) }
        var line: BasketLine
        if let known {
            line = kept.lines.remove(at: known)
            line.amount += 1
        } else {
            line = BasketLine(id: key, barcode: barcode, name: kept.names[barcode], state: .sending)
        }
        kept.lines.insert(line, at: 0)
        kept.calls.append(Call(kind: .scan, line: line.id, key: key, barcode: barcode))
        save()
        return line
    }

    /// Loose goods: a food, or only a name. Weighed at home.
    @discardableResult
    public func loose(food: FoodSummary? = nil, name: String? = nil) -> BasketLine {
        let key = newKey()
        kept.open = true
        let line = BasketLine(id: key, name: food?.name ?? name, food: food, state: .sending)
        kept.lines.insert(line, at: 0)
        kept.calls.append(Call(kind: .scan, line: key, key: key, food: food?.id, name: food == nil ? name : nil))
        save()
        return line
    }

    /// One more or fewer of a line; the last one taken out removes it.
    public func count(_ id: String, by amount: Double) {
        guard let index = kept.lines.firstIndex(where: { $0.id == id }) else { return }
        // a weighed thing goes as a whole
        let change = kept.lines[index].byWeight && amount < 0 ? -kept.lines[index].amount : amount
        kept.lines[index].amount += change
        kept.calls.append(Call(kind: .count, line: id, key: newKey(), amount: change))
        if kept.lines[index].amount <= 0 { kept.lines.remove(at: index) }
        save()
    }

    /// A photo of a product nobody knows; one of the same kind is replaced.
    public func photo(_ id: String, _ kind: ProductPhoto, _ data: Data) {
        guard let index = kept.lines.firstIndex(where: { $0.id == id }) else { return }
        let file = newKey() + ".jpg"
        guard write(data, to: file) else { return }
        if !kept.lines[index].photos.contains(kind) { kept.lines[index].photos.append(kind) }
        kept.calls.append(Call(kind: .photo, line: id, key: file, photo: kind, file: file))
        save()
    }

    /// Ticks a row of the shopping list: loose goods come into the basket by it. With `scanned` it is that line of the basket
    /// (another brand of it), which `remember` keeps for the next time.
    public func tick(_ row: ShoppingItem, scanned: BasketLine? = nil, remember: Bool = false) {
        let key = newKey()
        // with what the row says: it may be gone from the server when this arrives
        let tick = ShoppingTick(key: key, ticked: true, scan: scanned?.id, remember: remember ? true : nil, food: row.food?.id, name: row.name,
                                unit: row.unit, amount: row.amount, size: row.size, notFood: row.notFood ? true : nil)
        kept.calls.append(Call(kind: .tick, line: row.id, key: key, tick: tick))
        if !row.notFood { kept.open = true }
        save()
    }

    /// Takes the tick of a row back.
    public func untick(_ row: ShoppingItem) {
        let key = newKey()
        let of = kept.calls.last { $0.kind == .tick && $0.line == row.id && $0.tick?.ticked != false }?.key
        kept.calls.append(Call(kind: .tick, line: row.id, key: key, tick: ShoppingTick(key: key, ticked: false, of: of)))
        save()
    }

    /// The shopping list as the server answered a change of it.
    public func listed(_ list: ShoppingList) {
        kept.list = list
        save()
    }

    /// The shopping is done: what is in the basket waits to be put away once the server has it.
    public func done() {
        kept.calls.append(Call(kind: .done, line: "", key: newKey()))
        kept.lines = []
        kept.open = false
        save()
    }

    /// Drops the trip with its basket.
    public func drop() {
        for call in kept.calls { remove(call.file) }
        kept.calls = [Call(kind: .drop, line: "", key: newKey())]
        kept.lines = []
        kept.open = false
        save()
    }

    /// Forgets everything (the user logged out).
    public func clear() {
        kept = Kept()
        try? FileManager.default.removeItem(at: folder)
        handler?(status)
    }

    // MARK: sending

    /// Sends what waits, in its order; stops at the first call the server cannot be reached for.
    public func send() async {
        guard !flushing else { return }
        flushing = true
        defer { flushing = false }
        // what was sent changed the list, a tick also the basket
        var listChanged = false
        var basketChanged = false
        while let call = kept.calls.first {
            do {
                let answer = try await deliver(call)
                offline = false
                sent(call)
                apply(answer, to: call)
                if call.kind == .tick { basketChanged = true } else if call.kind != .photo { listChanged = true }
            } catch let error as ServerError where (400..<500).contains(error.status) && error.status != 401 && error.status != 429 {
                // refused (removed elsewhere, the trip ended): nothing to try again
                offline = false
                listChanged = true
                sent(call)
                if call.kind == .scan, let line = kept.lines.firstIndex(where: { $0.id == call.line && $0.item == nil }) {
                    kept.lines[line].state = .unreachable
                }
            } catch {
                offline = Offline.unreachable(error)
                handler?(status)
                return
            }
            save()
        }
        if basketChanged { await readTrip() }
        if listChanged, kept.list != nil { await readList() }
    }

    /// Shows the trip as the server has it, once nothing waits here (another device may have added to it).
    public func refresh() async {
        await send()
        await readTrip()
        await readList()
    }

    private func readList() async {
        guard kept.calls.isEmpty else { return }
        do {
            let data = try await client.deliver("GET", "/shopping/list", body: nil, timeout: 30)
            // ticked meanwhile: what waits is shown over it, and it is read again after it
            kept.list = try decoder.decode(ShoppingList.self, from: data)
            save()
        } catch let error as ServerError where error.status == 404 {
            // a server without a list
        } catch {
            offline = Offline.unreachable(error)
            handler?(status)
        }
    }

    private func readTrip() async {
        guard kept.calls.isEmpty else { return }
        do {
            let data = try await client.deliver("GET", "/shopping/trips/open", body: nil, timeout: 30)
            let trip = try decoder.decode(ShoppingTrip.self, from: data)
            guard kept.calls.isEmpty else { return }
            offline = false
            kept.open = trip.open
            var lines: [BasketLine] = []
            for item in trip.items where item.left > 0 {
                var line = kept.lines.first { $0.item == item.id } ?? BasketLine(id: item.id, item: item.id, state: .known)
                Self.show(item, on: &line, amount: true)
                line.state = item.food != nil || item.barcode == nil ? .known : line.state == .unreachable ? .unreachable : .unknown
                lines.append(line)
            }
            // the order of the scans here, what came from elsewhere after it
            let order = Dictionary(uniqueKeysWithValues: kept.lines.enumerated().map { ($1.id, $0) })
            kept.lines = lines.enumerated().sorted {
                (order[$0.element.id] ?? 1000 + $0.offset) < (order[$1.element.id] ?? 1000 + $1.offset)
            }.map(\.element)
            save()
        } catch let error as ServerError where error.status == 404 {
            guard kept.calls.isEmpty else { return }
            offline = false
            kept.lines = []
            kept.open = false
            save()
        } catch {
            offline = Offline.unreachable(error)
            handler?(status)
        }
    }

    private func deliver(_ call: Call) async throws -> Data {
        switch call.kind {
        case .scan:
            let input = ScanInput(key: call.key, barcode: call.barcode, food: call.food, name: call.name)
            return try await client.deliver("POST", "/shopping/trips/open/scan", body: try encoder.encode(input), timeout: 60)
        case .count:
            let input = ScanCount(key: call.key, amount: call.amount ?? 0)
            return try await client.deliver("POST", "/shopping/scans/" + call.line + "/count", body: try encoder.encode(input), timeout: 30)
        case .photo:
            guard let file = call.file, let data = try? Data(contentsOf: folder.appendingPathComponent(file)) else {
                throw ServerError(status: 404, code: "no_photo", message: "The photo is gone")
            }
            let path = "/shopping/scans/" + call.line + "/photos/" + (call.photo ?? .front).rawValue
            return try await client.deliver("PUT", path, body: try encoder.encode(PhotoInput(photo: data)), timeout: 120)
        case .tick:
            let input = call.tick ?? ShoppingTick(key: call.key)
            return try await client.deliver("POST", "/shopping/list/" + call.line + "/tick", body: try encoder.encode(input), timeout: 60)
        case .done:
            return try await client.deliver("POST", "/shopping/trips/open/done", body: Data("{}".utf8), timeout: 60)
        case .drop:
            return try await client.deliver("DELETE", "/shopping/trips/open", body: nil, timeout: 30)
        }
    }

    private func sent(_ call: Call) {
        remove(call.file)
        if let index = kept.calls.firstIndex(where: { $0.key == call.key && $0.kind == call.kind }) { kept.calls.remove(at: index) }
    }

    private func remove(_ file: String?) {
        if let file { try? FileManager.default.removeItem(at: folder.appendingPathComponent(file)) }
    }

    private func apply(_ data: Data, to call: Call) {
        if call.kind == .tick {
            if let list = try? decoder.decode(ShoppingList.self, from: data) { kept.list = list }
            return
        }
        guard let index = kept.lines.firstIndex(where: { $0.id == call.line }) else { return }
        var item: StockItem?
        if call.kind == .scan, let answer = try? decoder.decode(ScanAnswer.self, from: data) {
            item = answer.item
            kept.lines[index].state = switch answer.lookup {
            case .found: .known
            case .unreachable: .unreachable
            default: .unknown
            }
        } else if call.kind == .count || call.kind == .photo {
            item = try? decoder.decode(StockItem.self, from: data)
        }
        guard let item else { return }
        // the same goods under another code (a weighed thing, a UPC and its EAN): one lot on the server, one line here
        if let other = kept.lines.firstIndex(where: { $0.item == item.id && $0.id != call.line }) {
            let gone = kept.lines[other].id
            for at in kept.calls.indices where kept.calls[at].line == gone { kept.calls[at].line = call.line }
            kept.lines[index].photos = Array(Set(kept.lines[index].photos + kept.lines[other].photos))
            kept.lines.remove(at: other)
        }
        guard let index = kept.lines.firstIndex(where: { $0.id == call.line }) else { return }
        let counted = kept.calls.contains { $0.line == call.line && ($0.kind == .scan || $0.kind == .count) }
        Self.show(item, on: &kept.lines[index], amount: !counted)
        if let code = kept.lines[index].barcode, let name = item.food?.name, kept.names[code] != name {
            if kept.names.count >= Self.namesKept { kept.names = [:] }
            kept.names[code] = name
        }
    }

    private static func show(_ item: StockItem, on line: inout BasketLine, amount: Bool) {
        line.item = item.id
        line.food = item.food
        line.name = item.food?.name ?? item.name ?? line.name
        line.barcode = line.barcode ?? item.barcode
        line.byWeight = item.unit == .grams
        line.size = item.size
        if amount { line.amount = item.left }
        for photo in item.photos ?? [] where !line.photos.contains(photo) { line.photos.append(photo) }
    }

    /// The shop's own codes (weighed goods): each has its own weight, so the server says whether they are the same.
    private static func weighed(_ barcode: String) -> Bool {
        barcode.count == 13 && barcode.hasPrefix("2")
    }

    private func save() {
        if let data = try? encoder.encode(kept) { write(data, to: "basket.json") }
        handler?(status)
    }

    @discardableResult
    private func write(_ data: Data, to file: String) -> Bool {
        do {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            try data.write(to: folder.appendingPathComponent(file), options: .atomic)
            return true
        } catch {
            return false
        }
    }
}
