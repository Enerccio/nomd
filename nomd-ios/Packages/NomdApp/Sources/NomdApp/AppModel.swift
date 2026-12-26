import Foundation
import Network
import NomdClient
import NomdProtocol
import Observation

/// The session of the app: the server, the login, the catalog (names and units) and the errors to show.
@MainActor @Observable
public final class AppModel {
    /// The server's address, kept between launches.
    public private(set) var server: URL?
    public private(set) var client: NomdClient?
    public private(set) var signedIn = false
    /// Names and units of nutrients, measurements, meal groups and the profile's choices; loaded after the login.
    public private(set) var catalog: Catalog?
    /// An error for the user (an alert at the root).
    public var error: String?
    /// Something said in passing, shown for a moment by the topmost screen.
    var notice: String?
    /// The screens that can show an error, the topmost last (see `NomdNavigation`).
    var errorHosts: [UUID] = []
    /// A pairing link that arrived (the camera opened it, or it was scanned) whose server is not known: the login asks for one.
    public var pendingPairing: PairingLink?
    /// While a login runs.
    public private(set) var loggingIn = false
    /// Bumped when the diary should load again (an entry was logged elsewhere).
    public private(set) var diaryVersion = 0
    /// How many foods, recipes and meals other users offer, waiting for an answer (the badge of More).
    public var offersWaiting = 0
    /// The day the diary shows, and the server's today when it showed it (see `diaryDay(today:)`).
    public private(set) var diaryShown: String?
    private var diaryShownToday: String?
    /// The sync with Apple Health.
    public let health: AppleHealth
    /// The server could not be reached at the last call: the diary shows what was read last, with the changes kept here.
    public private(set) var offline = false
    /// Changes of the diary made without a connection, sent in their order when the server can be reached.
    public private(set) var pending: [PendingChange] = []
    /// The basket of the shopping trip on this phone (see `ShoppingBasket`), and what it holds.
    public private(set) var basket: ShoppingBasket?
    public private(set) var basketStatus = BasketStatus()
    /// The receipts photographed on this phone that the server does not have yet.
    public private(set) var receipts: ReceiptQueue?
    public private(set) var receiptStatus = ReceiptQueueStatus()
    /// Bumped when the inventory should load again (an entry took from it, a trip ended).
    public private(set) var inventoryVersion = 0
    /// How many foods wait to be put away (the badge of Inventory).
    public private(set) var waitingFoods = 0
    /// The reminders of the inventory.
    let reminders: StockNotifications
    private let network = NWPathMonitor()

    private let store: CredentialStore
    private let defaults: UserDefaults
    private let transport: HTTPTransport
    private var photos: [String: Data] = [:]

    public init(store: CredentialStore = KeychainCredentialStore(), defaults: UserDefaults = .standard,
                transport: HTTPTransport = URLSessionTransport()) {
        self.store = store
        self.defaults = defaults
        self.transport = transport
        health = AppleHealth(defaults: defaults)
        reminders = StockNotifications(defaults: defaults)
        if let text = defaults.string(forKey: "server"), let url = URL(string: text) {
            server = url
            let client = makeClient(url)
            self.client = client
            signedIn = store.load().authorization != nil
        }
        health.model = self
        // the network is back: the changes waiting go
        network.pathUpdateHandler = { [weak self] path in
            guard path.status == .satisfied else { return }
            Task { @MainActor in
                await self?.sendWaiting()
                self?.sendBasket()
                self?.sendReceipts()
            }
        }
        network.start(queue: DispatchQueue(label: "nomd.network"))
    }

    /// The client of a signed-in session.
    public var api: NomdClient {
        guard let client else { fatalError("no server: the screens after the login only") }
        return client
    }

    private func makeClient(_ url: URL) -> NomdClient {
        Drafts.folder = Drafts.folder(for: url)
        let client = NomdClient(server: url, store: store, transport: transport, clientID: "nomd-ios", clientName: Self.deviceName,
                                offlineFolder: Self.folder("offline", url))
        Task { [weak self] in
            await client.onStatus { status in
                Task { @MainActor in self?.show(status, of: client) }
            }
        }
        basketStatus = BasketStatus()
        basket = Self.folder("basket", url).map { ShoppingBasket(client: client, folder: $0) }
        if let basket {
            Task { [weak self] in
                await basket.onStatus { status in
                    Task { @MainActor in self?.show(status, of: basket) }
                }
            }
        }
        receiptStatus = ReceiptQueueStatus()
        receipts = Self.folder("receipts", url).map { ReceiptQueue(client: client, folder: $0) }
        if let receipts {
            Task { [weak self] in
                await receipts.onStatus { status in
                    Task { @MainActor in self?.show(status, of: receipts) }
                }
            }
        }
        return client
    }

    /// A folder of the app's for a server: `offline` for its copy for working offline (the days and foods read, the changes
    /// waiting), `basket` for the shopping, `receipts` for the receipts to send.
    private static func folder(_ what: String, _ url: URL) -> URL? {
        guard let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else { return nil }
        let name = (url.host() ?? "server") + "-" + String(url.port ?? 0) + url.path().replacingOccurrences(of: "/", with: "_")
        return support.appendingPathComponent(what, isDirectory: true).appendingPathComponent(name, isDirectory: true)
    }

    private func show(_ status: OfflineStatus, of client: NomdClient) {
        guard client === self.client else { return }
        offline = status.offline
        pending = status.pending
    }

    private func show(_ status: BasketStatus, of basket: ShoppingBasket) {
        guard basket === self.basket else { return }
        basketStatus = status
    }

    private func show(_ status: ReceiptQueueStatus, of queue: ReceiptQueue) {
        guard queue === receipts else { return }
        receiptStatus = status
    }

    /// Sends the receipts that wait on this phone, also for a while after the app is left.
    public func sendReceipts() {
        guard let receipts, signedIn else { return }
        Task {
            guard await receipts.status.waiting else { return }
            let work = BackgroundWork("receipts")
            await receipts.send()
            work.end()
            inventoryChanged()
        }
    }

    /// Sends the scans, counts and photos of the shopping that wait on this phone, also for a while after the app is left.
    public func sendBasket() {
        guard let basket, signedIn else { return }
        Task {
            let before = await basket.status.waiting
            guard before > 0 else { return }
            let work = BackgroundWork("basket")
            await basket.send()
            work.end()
            if await basket.status.waiting == 0 { inventoryChanged() }
        }
    }

    /// Entries just logged: one that took the last of its food is told in passing.
    func logged(_ entries: [DiaryEntry]) {
        inventoryChanged()
        let last = entries.filter { $0.lastOne == true }
        guard !last.isEmpty else { return }
        notice = last.map { String(localized: "\($0.food.name): that was the last one.") }.joined(separator: "\n")
    }

    /// The inventory should load again.
    public func inventoryChanged() {
        inventoryVersion += 1
    }

    /// The inventory was read: its badge and its reminders follow it.
    func inventoryRead(_ inventory: Inventory) {
        waitingFoods = inventory.items.filter(\.waiting).count
        reminders.plan(inventory)
        // a trip that goes on, begun on another phone or before the login
        if inventory.trip != nil, !basketStatus.open, let basket { Task { await basket.refresh() } }
    }

    /// Reads the inventory for its badge and its reminders.
    public func lookAtInventory() async {
        guard let client, signedIn, let inventory = try? await client.inventory() else { return }
        inventoryRead(inventory)
    }

    /// Sends the changes made without a connection; the diary loads again once they are on the server, and the ones the
    /// server refused are told.
    public func sendWaiting() async {
        guard let client, signedIn, !pending.isEmpty else { return }
        await client.sendWaiting()
        let refused = await client.takeRefused()
        if !refused.isEmpty {
            let reasons = refused.map(\.message).joined(separator: "\n")
            error = String(localized: "The server refused changes made without a connection:\n\(reasons)")
        }
        if pending.isEmpty || !refused.isEmpty {
            diaryChanged()
        }
    }

    /// Whether an entry is not on the server yet, or has changes waiting.
    public func waiting(_ entry: DiaryEntry) -> Bool {
        pending.contains { $0.id == entry.id || $0.target == entry.id }
    }

    private static var deviceName: String {
        #if canImport(UIKit)
        return "nomd on " + DeviceName.current
        #else
        return "nomd"
        #endif
    }

    // MARK: login

    /// The address a user typed: `nomd.example.com`, `192.168.1.5:8080`, `https://...`; nil when it is none.
    public static func serverURL(_ text: String) -> URL? {
        var text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return nil }
        if !text.contains("://") { text = "http://" + text }
        while text.hasSuffix("/") { text.removeLast() }
        guard let url = URL(string: text), let scheme = url.scheme, ["http", "https"].contains(scheme.lowercased()), url.host != nil else {
            return nil
        }
        return url
    }

    private func use(_ url: URL) -> NomdClient {
        if server != url || client == nil {
            server = url
            client = makeClient(url)
            defaults.set(url.absoluteString, forKey: "server")
        }
        return client!
    }

    /// Logs in with the login and password of the user's account on the server.
    public func logIn(server url: URL, username: String, password: String) async {
        await login(url) { try await $0.logIn(username: username, password: password) }
    }

    /// Logs in with the QR code of the server's settings (Settings → API keys → Pair a device): no password to type.
    public func pair(_ link: PairingLink, server fallback: URL? = nil) async {
        guard let url = link.server ?? fallback else {
            pendingPairing = link
            return
        }
        pendingPairing = nil
        await login(url) { try await $0.pair(offer: link.offer) }
    }

    /// Logs in with an API key the user made in the server's settings.
    public func useKey(server url: URL, key: String) async {
        await login(url) { client in
            await client.useKey(key)
            _ = try await client.catalog()
        }
    }

    private func login(_ url: URL, _ work: (NomdClient) async throws -> Void) async {
        loggingIn = true
        defer { loggingIn = false }
        let client = use(url)
        do {
            await client.signOut()
            try await work(client)
            signedIn = true
            await loadCatalog()
        } catch {
            await client.signOut()
            self.error = Self.message(error)
        }
    }

    /// A link the system opened in the app (the camera read the server's QR code).
    public func handle(url: URL) {
        guard let link = PairingLink(url.absoluteString) else { return }
        Task { await pair(link, server: server) }
    }

    public func signOut() {
        if let client {
            Task { await client.signOut() }
        }
        if let basket { Task { await basket.clear() } }
        if let receipts { Task { await receipts.clear() } }
        reminders.clear()
        waitingFoods = 0
        signedIn = false
        Drafts.clear()
        catalog = nil
        photos = [:]
        health.forgetLastSync()
    }

    // MARK: data of the session

    public func loadCatalog() async {
        guard let client else { return }
        do {
            catalog = try await client.catalog()
        } catch {
            report(error)
        }
    }

    /// The diary shows the day now (its today then).
    public func showDiary(day: String, today: String) {
        diaryShown = day
        diaryShownToday = today
    }

    /// The day the diary is on: the day it was left on, or today when it was left on today (or not opened yet); a food's Log goes
    /// there, to log tomorrow's meals ahead, say.
    public func diaryDay(today: String) -> String {
        guard let diaryShown, diaryShown != diaryShownToday else { return today }
        return diaryShown
    }

    /// The diary should load its day again.
    public func diaryChanged() {
        diaryVersion += 1
    }

    /// A photo of a food or a piece of kitchenware, kept while the app runs; nil when it has none.
    public func photo(food id: String) async -> Data? {
        await cachedPhoto("food/" + id) { try await $0.foodPhoto(id) }
    }

    /// The food's photo as lists show it.
    public func smallPhoto(food id: String) async -> Data? {
        await cachedPhoto("food-small/" + id) { try await $0.foodPhoto(id, small: true) }
    }

    /// Open Food Facts' photo of the product's nutrition table.
    public func labelPhoto(food id: String) async -> Data? {
        await cachedPhoto("food-label/" + id) { try await $0.foodLabelPhoto(id) }
    }

    public func photo(food id: String, photo: String) async -> Data? {
        await cachedPhoto("food/" + id + "/" + photo) { try await $0.foodPhoto(id, photo: photo) }
    }

    public func photo(cookware id: String) async -> Data? {
        await cachedPhoto("cookware/" + id) { try await $0.cookwarePhoto(id) }
    }

    public func photo(cookware id: String, photo: String) async -> Data? {
        await cachedPhoto("cookware/" + id + "/" + photo) { try await $0.cookwarePhoto(id, photo: photo) }
    }

    /// A photo of an unknown product in the inventory.
    public func photo(stock id: String, _ photo: ProductPhoto) async -> Data? {
        await cachedPhoto("stock/" + id + "/" + photo.rawValue) { try await $0.stockPhoto(id, photo) }
    }

    public func forgetPhoto(stock id: String, _ photo: ProductPhoto) {
        photos["stock/" + id + "/" + photo.rawValue] = nil
    }

    public func photo(biometric id: String) async -> Data? {
        await cachedPhoto("biometric/" + id) { try await $0.biometricPhoto(id) }
    }

    /// Forgets a photo that changed.
    public func forgetPhoto(food id: String) {
        photos["food/" + id] = nil
        photos["food-small/" + id] = nil
    }

    public func forgetPhoto(cookware id: String) {
        photos["cookware/" + id] = nil
    }

    private func cachedPhoto(_ key: String, _ load: (NomdClient) async throws -> Data?) async -> Data? {
        if let data = photos[key] { return data }
        guard let client, let data = try? await load(client) else { return nil }
        photos[key] = data
        return data
    }

    // MARK: names

    public func nutrientName(_ code: String) -> String {
        catalog?.nutrients.first { $0.code == code }?.name ?? code
    }

    public func nutrientUnit(_ code: String) -> String {
        catalog?.nutrients.first { $0.code == code }?.unit ?? ""
    }

    /// The unit a nutrient's values are shown and typed in: the one the user picked for it (kept on this device), else
    /// the stored one; `nil` when the nutrient has no other unit.
    public func inputUnit(_ code: String) -> InputUnit? {
        guard let units = catalog?.nutrients.first(where: { $0.code == code })?.units, !units.isEmpty else { return nil }
        let key = defaults.string(forKey: "inputUnit." + code)
        return units.first { $0.key == key } ?? units[0]
    }

    /// The units a nutrient may be shown in, the stored one first; empty when it has only that one.
    public func inputUnits(_ code: String) -> [InputUnit] {
        catalog?.nutrients.first { $0.code == code }?.units ?? []
    }

    /// The units a value only shown may be in: those it is typed in but vitamin A's IU, whose retinol factor turns the
    /// carotenes of plants into far too few (retinol alone keeps its IU).
    public func shownUnits(_ code: String) -> [InputUnit] {
        inputUnits(code).filter { !(code == "vitamin_a" && $0.key == "iu") }
    }

    /// Picks the unit a nutrient's values are shown and typed in.
    public func setInputUnit(_ code: String, _ unit: InputUnit) {
        if inputUnits(code).first?.key == unit.key {
            defaults.removeObject(forKey: "inputUnit." + code)
        } else {
            defaults.set(unit.key, forKey: "inputUnit." + code)
        }
        unitsChanged += 1
    }

    /// Changes when a unit is picked, so the screens showing values redraw.
    public private(set) var unitsChanged = 0

    /// A stored value of a nutrient as shown: in its picked unit, with the unit's symbol.
    public func nutrientValue(_ code: String, _ stored: Double?) -> String {
        _ = unitsChanged
        if let unit = inputUnit(code), shownUnits(code).contains(where: { $0.key == unit.key }) {
            return Format.number(stored.map { $0 / unit.toStored }) + " " + unit.symbol
        }
        return Format.number(stored) + " " + nutrientUnit(code)
    }

    public func metric(_ code: String) -> Metric? {
        catalog?.metrics.first { $0.code == code }
    }

    /// Asks how many offers wait; a server that can't say (no connection, an older one) changes nothing.
    public func countOffers() async {
        guard let client, signedIn, let shares = try? await client.shares() else { return }
        offersWaiting = shares.received.count
    }

    // MARK: errors

    /// Runs `work`, showing its error; returns whether it worked.
    @discardableResult
    public func attempt(_ work: () async throws -> Void) async -> Bool {
        do {
            try await work()
            return true
        } catch is OfflineQueued {
            // kept to be sent later: done for the user, and the diary shows it
            diaryChanged()
            return true
        } catch {
            report(error)
            return false
        }
    }

    /// What `work` reads, `nil` with its error shown when it fails.
    func reading<Value>(_ work: () async throws -> Value) async -> Value? {
        do { return try await work() } catch {
            if !(error is CancellationError) { report(error) }
            return nil
        }
    }

    public func report(_ error: Error) {
        // a call given up (the screen closed, the words of a search changed) is no error
        if error is CancellationError || error is OfflineQueued || (error as? URLError)?.code == .cancelled { return }
        if let error = error as? ServerError, error.status == 401 || error.code == "invalid_grant" && signedIn {
            // the login ended (removed in the web, or the refresh token was refused): log in again
            signOut()
            self.error = String(localized: "The server ended this login. Log in again.")
            return
        }
        self.error = Self.message(error)
    }

    nonisolated static func message(_ error: Error) -> String {
        if let error = error as? ServerError {
            return error.message
        }
        if let error = error as? URLError {
            switch error.code {
            case .timedOut: return String(localized: "The server did not answer in time.")
            case .cannotConnectToHost, .cannotFindHost, .notConnectedToInternet, .networkConnectionLost:
                return String(localized: "The server can't be reached: \(error.localizedDescription)")
            default: return error.localizedDescription
            }
        }
        if error is DecodingError {
            return String(localized: "The server's answer was not understood (is the app older than the server?).")
        }
        return error.localizedDescription
    }
}

#if canImport(UIKit)
import UIKit

enum DeviceName {
    @MainActor static var current: String { UIDevice.current.name }
}
#endif

/// Work the system lets finish for a while after the app is left.
@MainActor final class BackgroundWork {
    #if canImport(UIKit)
    private var task = UIBackgroundTaskIdentifier.invalid
    #endif

    init(_ name: String) {
        #if canImport(UIKit)
        task = UIApplication.shared.beginBackgroundTask(withName: name) { [weak self] in self?.end() }
        #endif
    }

    func end() {
        #if canImport(UIKit)
        guard task != .invalid else { return }
        UIApplication.shared.endBackgroundTask(task)
        task = .invalid
        #endif
    }
}
