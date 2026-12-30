import Foundation
import NomdProtocol

/// The HTTP API of a nomd server (`/api/v1`, `openapi.yaml` of nomd-protocol) and the login of this device (the platform's
/// OAuth: login and password, the pairing QR, the refresh of the tokens).
///
/// An access token that ends is made again from the refresh token before a call, and after a 401; there is **one refresh at
/// a time** (a second one would use up the refresh token the first one already replaced, which ends the login).
public actor NomdClient {
    public let server: URL
    private let store: CredentialStore
    private let transport: HTTPTransport
    private let clientID: String
    private let clientName: String
    private let decoder = NomdJSON.makeDecoder()
    private let encoder = NomdJSON.makeEncoder()
    private var refreshing: Task<Void, Error>?
    private let now: @Sendable () -> Date
    /// The copy for working offline (the reads' answers, the changes waiting); none: every call needs the server.
    private let offline: OfflineStore?
    private var unreachable = false
    private var flushing = false
    private var refused: [RefusedChange] = []
    private var statusHandler: (@Sendable (OfflineStatus) -> Void)?

    /// Seconds a call of the language model may take (a photo, a recipe turn): far more than a call of the diary.
    public static let assistantTimeout: TimeInterval = 300

    /// How often a turn of the language model is sent again after its connection was lost.
    static let turnRetries = 5

    /// The wait before the first repeat of a turn (the next ones wait twice, three times as long...).
    private var turnRetryDelay: Duration = .seconds(1)

    /// For tests: a shorter wait before a turn is sent again.
    func setTurnRetryDelay(_ delay: Duration) {
        turnRetryDelay = delay
    }

    /// - Parameters:
    ///   - server: its address (`https://nomd.example.com`), without the path of the API.
    ///   - clientID: what the server lists the device under (the OAuth `client_id`).
    ///   - clientName: what the user sees in their list of devices (`nomd on iPhone`).
    ///   - offlineFolder: where the device keeps what it read and the changes made without a connection; none: no offline work.
    public init(server: URL, store: CredentialStore, transport: HTTPTransport = URLSessionTransport(), clientID: String = "nomd-ios",
                clientName: String = "nomd iOS", offlineFolder: URL? = nil, now: @escaping @Sendable () -> Date = { Date() }) {
        self.server = server
        self.store = store
        self.transport = transport
        self.clientID = clientID
        self.clientName = clientName
        self.now = now
        offline = offlineFolder.map { OfflineStore(folder: $0) }
    }

    // MARK: the diary

    /// A day: entries, exercise, measurements, supplements (stacks that log themselves are logged when it is read), totals, budget.
    ///
    /// Without a connection, the day as it was read last (a day never read: empty, in the frame of the last day read), with
    /// the changes waiting put onto it (`OfflineOverlay`).
    public func day(_ day: String) async throws -> DiaryDay {
        let path = "/days/" + escaped(day)
        do {
            let data = try await read(path)
            offline?.keepLastDay(data)
            return try decoder.decode(DiaryDay.self, from: data)
        } catch let error where offline != nil && Offline.unreachable(error) {
            noConnection()
            let pending = offline?.pending ?? []
            if let data = offline?.answer(for: path), let read = try? decoder.decode(DiaryDay.self, from: data) {
                return OfflineOverlay.apply(read, pending, now: now())
            }
            if let data = offline?.lastDay(), let frame = try? decoder.decode(DiaryDay.self, from: data) {
                return OfflineOverlay.apply(Self.empty(frame, day: day), pending, now: now())
            }
            throw error
        }
    }

    /// A day nothing is known of, in the frame of another: its meals, water goal and budget.
    private static func empty(_ frame: DiaryDay, day: String) -> DiaryDay {
        var empty = frame
        empty.day = day
        empty.completed = false
        empty.note = nil
        empty.country = nil
        empty.aiNote = nil
        empty.opinion = nil
        empty.entries = []
        // left out by a server that does not know of skipping
        empty.skippedMeals = frame.skippedMeals.map { _ in [] }
        empty.exercises = []
        empty.biometrics = []
        empty.stacks = []
        empty.totals = []
        empty.mark(holiday: false)
        empty.budget.eaten = 0
        empty.budget.burned = 0
        empty.budget.left = empty.budget.limit
        empty.budget.budget = empty.budget.limit
        empty.water.amount = 0
        empty.water.food = nil
        empty.water.estimated = nil
        return empty
    }

    /// Finishes or reopens a day, sets its note or its water. Kept to be sent later without a connection.
    public func changeDay(_ day: String, _ change: DayChange) async throws -> DiaryDay {
        try await mutate(.changeDay, "PUT", "/days/" + escaped(day), body: change, day: day)
    }

    /// The days logged and finished between `from` and `to` (days, ISO).
    public func calendar(from: String, to: String) async throws -> DiaryCalendar {
        try await get("/calendar" + query(["from": from, "to": to]))
    }

    /// A search of the diary's entries; every part may be left out. `mealGroup` "Other" is food of no group;
    /// `forward` searches from `from` (else today) onwards, else back from `to` (else today); `sort` is "date" or "name".
    public struct DiarySearch: Sendable, Equatable {
        public var text = ""
        public var from: String?
        public var to: String?
        public var mealGroup: String?
        public var nutrient: String?
        public var min: Double?
        public var max: Double?
        public var forward = false
        public var sort = "date"
        public var limit = 100

        public init() {}
    }

    /// The entries the search finds, each with its day.
    public func searchDiary(_ search: DiarySearch) async throws -> [DiaryEntry] {
        try await get("/diary/search" + query([
            "q": search.text.trimmingCharacters(in: .whitespaces), "from": search.from, "to": search.to,
            "mealGroup": search.mealGroup, "nutrient": search.nutrient, "min": search.min.map { String($0) },
            "max": search.max.map { String($0) }, "forward": search.forward ? "true" : nil, "sort": search.sort,
            "limit": String(search.limit),
        ]))
    }

    /// A search of the user's own foods; every part may be left out. `kinds` empty for every kind; `forward` searches
    /// from `from` (else the first food) onwards, the oldest first, else back from `to` (else today); `sort` is "date"
    /// (the newest first) or "name".
    public struct FoodFind: Sendable, Equatable {
        public var text = ""
        public var kinds: [FoodKind] = []
        public var category: String?
        public var from: String?
        public var to: String?
        public var nutrient: String?
        public var min: Double?
        public var max: Double?
        public var hasNote = false
        public var forward = false
        public var sort = "date"
        public var limit = 200

        public init() {}
    }

    /// The user's own foods the search finds (words of the name, brand, category, aliases or notes).
    public func findFoods(_ search: FoodFind) async throws -> [FoodSummary] {
        try await get("/foods/find" + query([
            "q": search.text.trimmingCharacters(in: .whitespaces),
            "kind": search.kinds.isEmpty ? nil : search.kinds.map(\.rawValue).joined(separator: ","),
            "category": search.category, "from": search.from, "to": search.to, "nutrient": search.nutrient,
            "min": search.min.map { String($0) }, "max": search.max.map { String($0) },
            "hasNote": search.hasNote ? "true" : nil, "forward": search.forward ? "true" : nil, "sort": search.sort,
            "limit": String(search.limit),
        ]))
    }

    /// Logs a food; without a connection kept to be sent later (`food` shows it on the day meanwhile).
    public func addEntry(_ day: String, _ entry: EntryInput, food: FoodSummary? = nil) async throws -> DiaryEntry {
        try await mutate(.addEntry, "POST", "/days/" + escaped(day) + "/entries", body: entry, day: day, food: food)
    }

    /// Logs a stored recipe by what is left (`remaining` of the input: the amount is the scale with the container); the
    /// server counts the difference, so it is never kept offline.
    public func logRemaining(_ day: String, _ entry: EntryInput) async throws -> DiaryEntry {
        var input = entry
        input.remaining = true
        return try await call("POST", "/days/" + escaped(day) + "/entries", body: input)
    }

    /// Changes an entry; without a connection kept to be sent later (an entry still waiting itself takes the change).
    public func changeEntry(_ id: String, _ change: EntryChange) async throws -> DiaryEntry {
        if PendingChange.isPending(id) {
            try changePending(id) { input in
                if let amount = change.amount { input.amount = amount }
                if let portion = change.portion { input.portion = portion.isEmpty ? nil : portion }
                if let time = change.time { input.time = time.isEmpty ? nil : time }
                if let group = change.mealGroup { input.mealGroup = group }
                if let planned = change.planned { input.planned = planned ? true : nil }
            }
        }
        return try await mutate(.changeEntry, "PUT", "/entries/" + escaped(id), body: change, target: id)
    }

    /// Marks a planned entry eaten, at the time now when its day is today; without a connection kept to be sent later.
    public func eatEntry(_ id: String) async throws -> DiaryEntry {
        if PendingChange.isPending(id) {
            let clock = OfflineOverlay.clock(now())
            let today = Self.isoDay(now())
            try changePending(id) { input in
                input.planned = nil
                if input.time == nil { input.time = clock }
            } day: { $0 == today }
        }
        return try await mutate(.eatEntry, "POST", "/entries/" + escaped(id) + "/eaten", body: EmptyBody?.none, target: id)
    }

    /// Removes an entry; without a connection kept to be sent later (an entry still waiting is just dropped).
    public func removeEntry(_ id: String) async throws {
        if PendingChange.isPending(id), let offline {
            guard offline.pending.contains(where: { $0.id == id }) else { throw Self.sentMeanwhile }
            offline.setPending(offline.pending.filter { $0.id != id })
            statusChanged()
            return
        }
        let _: Done = try await mutate(.removeEntry, "DELETE", "/entries/" + escaped(id), body: EmptyBody?.none, target: id)
    }

    /// Copies entries to a day (and a group; none keeps each one's).
    public func copyEntries(_ copy: EntryCopy) async throws -> [DiaryEntry] {
        try await call("POST", "/entries/copy", body: copy)
    }

    /// Replaces the food of entries with another, each keeping its weight.
    public func replaceFood(_ replace: EntryReplace) async throws -> [DiaryEntry] {
        try await call("POST", "/entries/replace", body: replace)
    }

    /// Puts entries of the day into a group in this order (they may come from other groups); the answer is the day.
    public func arrangeEntries(_ day: String, _ arrange: EntryArrange) async throws -> DiaryDay {
        try await call("POST", "/days/" + escaped(day) + "/arrange", body: arrange)
    }

    /// Groups entries of a meal as one dish (entries in a group bring it whole); the answer is the day.
    public func bundleEntries(_ day: String, _ bundle: EntryBundle) async throws -> DiaryDay {
        try await call("POST", "/days/" + escaped(day) + "/bundles", body: bundle)
    }

    /// Names a group of entries (none or empty: no name); the answer is the day.
    public func renameBundle(_ day: String, _ bundle: String, _ change: BundleChange) async throws -> DiaryDay {
        try await call("PUT", "/days/" + escaped(day) + "/bundles/" + escaped(bundle), body: change)
    }

    /// Disbands a group of entries (they stay in the meal); the answer is the day.
    public func disbandBundle(_ day: String, _ bundle: String) async throws -> DiaryDay {
        try await call("DELETE", "/days/" + escaped(day) + "/bundles/" + escaped(bundle), body: EmptyBody?.none)
    }

    /// Takes entries out of their groups; the answer is the day.
    public func unbundleEntries(_ day: String, _ unbundle: EntryUnbundle) async throws -> DiaryDay {
        try await call("POST", "/days/" + escaped(day) + "/unbundle", body: unbundle)
    }

    /// Logs exercise; without a connection kept to be sent later.
    public func addExercise(_ day: String, _ exercise: ExerciseInput) async throws -> Exercise {
        try await mutate(.addExercise, "POST", "/days/" + escaped(day) + "/exercises", body: exercise, day: day)
    }

    public func changeExercise(_ id: String, _ exercise: ExerciseInput) async throws -> Exercise {
        try await call("PUT", "/exercises/" + escaped(id), body: exercise)
    }

    public func removeExercise(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/exercises/" + escaped(id), body: EmptyBody?.none)
    }

    /// Records a measurement; without a connection kept to be sent later.
    public func addBiometric(_ day: String, _ biometric: BiometricInput) async throws -> Biometric {
        try await mutate(.addBiometric, "POST", "/days/" + escaped(day) + "/biometrics", body: biometric, day: day)
    }

    public func changeBiometric(_ id: String, _ biometric: BiometricInput) async throws -> Biometric {
        try await call("PUT", "/biometrics/" + escaped(id), body: biometric)
    }

    /// The photo of a body photo's measurement (an image file), nil when it has none.
    public func biometricPhoto(_ id: String) async throws -> Data? {
        try await image("/biometrics/" + escaped(id) + "/photo")
    }

    public func removeBiometric(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/biometrics/" + escaped(id), body: EmptyBody?.none)
    }

    /// Ticks (taken) or unticks a supplement stack on a day; the day as it is then.
    /// Without a connection kept to be sent later.
    public func takeStack(_ day: String, stack: String, taken: Bool) async throws -> DiaryDay {
        try await mutate(.takeStack, "PUT", "/days/" + escaped(day) + "/stacks/" + escaped(stack), body: StackTake(taken: taken),
                         day: day, target: stack)
    }

    // MARK: foods

    /// The user's foods and the databases' with the words of `text`.
    /// Foods with the words; `hideExpired` leaves out the user's recipes past their use-by day or thrown away (as the
    /// diary searches).
    public func search(_ text: String, limit: Int = 50, hideExpired: Bool = false) async throws -> [FoodSummary] {
        try await get("/foods/search" + query(["q": text, "limit": String(limit), "hideExpired": hideExpired ? "true" : nil]))
    }

    public func barcode(_ code: String) async throws -> [FoodSummary] {
        try await get("/foods/barcode/" + escaped(code))
    }

    /// The user's own foods, of one kind or all.
    public func ownFoods(kind: FoodKind? = nil) async throws -> [FoodSummary] {
        try await get("/foods" + query(["kind": kind?.rawValue]))
    }

    public func foodNames() async throws -> FoodNames {
        try await get("/foods/names")
    }

    public func food(_ id: String) async throws -> Food {
        try await get("/foods/" + escaped(id))
    }

    public func createFood(_ food: FoodInput) async throws -> Food {
        try await call("POST", "/foods", body: food)
    }

    public func changeFood(_ id: String, _ food: FoodInput) async throws -> Food {
        try await call("PUT", "/foods/" + escaped(id), body: food)
    }

    public func removeFood(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/foods/" + escaped(id), body: EmptyBody?.none)
    }

    /// A copy of a food (a shared one too) as the user's own.
    public func duplicateFood(_ id: String, name: String? = nil) async throws -> Food {
        try await call("POST", "/foods/" + escaped(id) + "/duplicate", body: DuplicateInput(name: name))
    }

    /// The user's own version of a database's food to edit, made when they have none; their entries and recipes move to it.
    public func foodVersion(_ id: String) async throws -> Food {
        try await call("POST", "/foods/" + escaped(id) + "/version", body: EmptyBody?.none)
    }

    /// Back from the user's version to the original (returned): entries and recipes move back, the version goes to the trash.
    public func revertFoodVersion(_ id: String) async throws -> Food {
        try await call("DELETE", "/foods/" + escaped(id) + "/version", body: EmptyBody?.none)
    }

    /// The food's photo (an image file), nil when it has none; `small` for a list (a thumbnail of a product's).
    public func foodPhoto(_ id: String, small: Bool = false) async throws -> Data? {
        try await image("/foods/" + escaped(id) + "/photo" + (small ? "?size=small" : ""))
    }

    /// Open Food Facts' photo of the product's nutrition table, nil when there is none.
    public func foodLabelPhoto(_ id: String) async throws -> Data? {
        try await image("/foods/" + escaped(id) + "/label-photo")
    }

    /// One of the food's photos (an id of `Food.photos`).
    public func foodPhoto(_ id: String, photo: String) async throws -> Data? {
        try await image("/foods/" + escaped(id) + "/photos/" + escaped(photo))
    }

    /// Adds a photo to the food's photos (its label, the ingredients); the server scales it.
    public func addFoodPhoto(_ id: String, photo: Data) async throws -> Food {
        try await call("POST", "/foods/" + escaped(id) + "/photos", body: PhotoInput(photo: photo), timeout: 120)
    }

    /// Takes one of the food's photos away.
    public func removeFoodPhoto(_ id: String, photo: String) async throws -> Food {
        try await call("DELETE", "/foods/" + escaped(id) + "/photos/" + escaped(photo), body: EmptyBody?.none)
    }

    /// Sets the food's photo (the server scales it); nil removes it.
    public func setFoodPhoto(_ id: String, photo: Data?) async throws {
        let _: Done = try await call("PUT", "/foods/" + escaped(id) + "/photo", body: PhotoInput(photo: photo), timeout: 120)
    }

    /// Creates a recipe; `adoptChat` gives it the conversation with the assistant held while it was not saved.
    public func createRecipe(_ recipe: RecipeInput, adoptChat: Bool = false) async throws -> Food {
        try await call("POST", "/recipes" + (adoptChat ? "?chat=adopt" : ""), body: recipe)
    }

    public func changeRecipe(_ id: String, _ recipe: RecipeInput) async throws -> Food {
        try await call("PUT", "/recipes/" + escaped(id), body: recipe)
    }

    /// The values a recipe would have, not saved.
    public func previewRecipe(_ recipe: RecipeInput) async throws -> RecipePreview {
        try await call("POST", "/recipes/preview", body: recipe)
    }

    // MARK: supplements and kitchenware

    public func stacks() async throws -> [Stack] {
        try await get("/stacks")
    }

    public func createStack(_ stack: StackInput) async throws -> Stack {
        try await call("POST", "/stacks", body: stack)
    }

    public func changeStack(_ id: String, _ stack: StackInput) async throws -> Stack {
        try await call("PUT", "/stacks/" + escaped(id), body: stack)
    }

    public func removeStack(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/stacks/" + escaped(id), body: EmptyBody?.none)
    }

    public func cookware() async throws -> [Cookware] {
        try await get("/cookware")
    }

    public func createCookware(_ piece: CookwareInput) async throws -> Cookware {
        try await call("POST", "/cookware", body: piece, timeout: 120)
    }

    public func changeCookware(_ id: String, _ piece: CookwareInput) async throws -> Cookware {
        try await call("PUT", "/cookware/" + escaped(id), body: piece, timeout: 120)
    }

    public func removeCookware(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/cookware/" + escaped(id), body: EmptyBody?.none)
    }

    public func cookwarePhoto(_ id: String) async throws -> Data? {
        try await image("/cookware/" + escaped(id) + "/photo")
    }

    /// One of the piece's photos (an id of `Cookware.photos`).
    public func cookwarePhoto(_ id: String, photo: String) async throws -> Data? {
        try await image("/cookware/" + escaped(id) + "/photos/" + escaped(photo))
    }

    // MARK: the inventory

    /// What is at home: the places, the food with what is left and its dates, the stored recipes, the trip that goes on.
    public func inventory() async throws -> Inventory {
        try await get("/inventory")
    }

    /// Changes the settings of the inventory (a field left out keeps its value).
    public func saveStockSettings(_ settings: StockSettings) async throws -> StockSettings {
        try await call("PUT", "/inventory/settings", body: settings)
    }

    /// Adds a place, or renames one.
    public func savePlace(_ id: String?, _ place: StockPlaceInput) async throws -> StockPlace {
        if let id { return try await call("PUT", "/inventory/places/" + escaped(id), body: place) }
        return try await call("POST", "/inventory/places", body: place)
    }

    /// Removes a place; what is there waits to be put away.
    public func removePlace(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/inventory/places/" + escaped(id), body: EmptyBody?.none)
    }

    public func arrangePlaces(_ ids: [String]) async throws -> [StockPlace] {
        try await call("POST", "/inventory/places/arrange", body: StockPlaceOrder(places: ids))
    }

    /// Foods without a barcode the user has had, the most often bought first.
    public func looseFoods() async throws -> [FoodSummary] {
        try await get("/inventory/loose")
    }

    /// The food of a barcode: the user's, the databases', or one Open Food Facts has (asked online by the server).
    public func findBarcode(_ code: String) async throws -> FoundBarcode {
        try await get("/inventory/barcode/" + escaped(code))
    }

    /// A food in the inventory: its lots, the one taken first in front, and how it was kept the last time.
    public func stock(food: String) async throws -> FoodStock {
        try await get("/foods/" + escaped(food) + "/stock")
    }

    public func addStock(_ input: StockInput) async throws -> StockItem {
        try await call("POST", "/inventory/items", body: input)
    }

    public func stockItem(_ id: String) async throws -> StockItem {
        try await get("/inventory/items/" + escaped(id))
    }

    /// Changes a lot (a field left out keeps its value).
    public func changeStock(_ id: String, _ change: StockChange) async throws -> StockItem {
        try await call("PUT", "/inventory/items/" + escaped(id), body: change)
    }

    /// Removes a lot added by mistake.
    public func removeStock(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/inventory/items/" + escaped(id), body: EmptyBody?.none)
    }

    public func stockMoves(_ id: String) async throws -> [StockMove] {
        try await get("/inventory/items/" + escaped(id) + "/moves")
    }

    /// The foods the user had and has no more, the latest lot of each.
    public func usedUpStock() async throws -> [StockItem] {
        try await get("/inventory/used-up")
    }

    /// What can be done to a lot with an amount (none: all of it, or no amount is needed).
    public enum StockAction: String, Sendable {
        case close, take, discard, ranout, restore, lookup, read, drop
    }

    public func stock(_ id: String, _ action: StockAction, amount: Double? = nil) async throws -> StockItem {
        try await call("POST", "/inventory/items/" + escaped(id) + "/" + action.rawValue, body: StockAmount(amount: amount))
    }

    /// Opens a package: one of several becomes a lot of its own, the answer.
    public func openStock(_ id: String) async throws -> StockItem {
        try await call("POST", "/inventory/items/" + escaped(id) + "/open", body: StockOpen())
    }

    /// Moves a lot, or a part of it, to another place.
    public func moveStock(_ id: String, _ put: StockPut) async throws -> StockItem {
        try await call("POST", "/inventory/items/" + escaped(id) + "/move", body: put)
    }

    /// Puts a waiting lot, or a part of it, away with its date.
    public func putAway(_ id: String, _ put: StockPut) async throws -> StockItem {
        try await call("POST", "/inventory/items/" + escaped(id) + "/put", body: put)
    }

    /// A turn of estimating how long the food keeps where it is.
    public func estimateStock(_ id: String, _ messages: [ChatMessage]) async throws -> KeepingAnswer {
        try await turn("/inventory/items/" + escaped(id) + "/estimate", body: KeepingRequest(messages: messages))
    }

    public func stockPhoto(_ id: String, _ photo: ProductPhoto) async throws -> Data? {
        try await image("/inventory/items/" + escaped(id) + "/photos/" + photo.rawValue)
    }

    public func setStockPhoto(_ id: String, _ kind: ProductPhoto, photo: Data) async throws -> StockItem {
        try await call("PUT", "/inventory/items/" + escaped(id) + "/photos/" + kind.rawValue, body: PhotoInput(photo: photo), timeout: 120)
    }

    /// Confirms what was read from the photos of an unknown product, as the user corrected it.
    public func confirmStock(_ id: String, _ confirm: ProductConfirm) async throws -> StockItem {
        try await call("POST", "/inventory/items/" + escaped(id) + "/confirm", body: confirm)
    }

    /// Reads the dates of packages from photos and says which lots they are; nothing is set.
    public func readDates(_ request: DatesRequest) async throws -> DatesAnswer {
        try await turn("/inventory/dates", body: request)
    }

    /// Whether an entry is taken off the inventory; off puts back what it took. Without a connection kept to be sent later.
    public func setFromStock(_ entry: String, _ fromStock: Bool) async throws -> DiaryEntry {
        if PendingChange.isPending(entry) {
            try changePending(entry) { $0.fromStock = fromStock ? nil : false }
        }
        return try await mutate(.fromStock, "PUT", "/entries/" + escaped(entry) + "/stock", body: EntryStockInput(fromStock: fromStock),
                                target: entry)
    }

    /// The food thrown away between two days.
    public func wasted(from: String, to: String) async throws -> Wasted {
        try await get("/statistics/wasted" + query(["from": from, "to": to]))
    }

    /// A call of the basket's queue: its body as it was kept, the answer as it came.
    func deliver(_ method: String, _ path: String, body: Data?, timeout: TimeInterval) async throws -> Data {
        let used = try await authorization()
        var (data, response) = try await exchange(method, NomdProtocolInfo.api + path, data: body, authorization: used, timeout: timeout)
        if response.statusCode == 401, try await refreshAfter(used) {
            (data, response) = try await exchange(method, NomdProtocolInfo.api + path, data: body,
                                                  authorization: store.load().authorization, timeout: timeout)
        }
        guard (200..<300).contains(response.statusCode) else { throw apiError(data, response) }
        return data
    }

    // MARK: storage

    /// The stored recipes: what is in the fridge and the freezer.
    public func stored() async throws -> [Storage] {
        try await get("/storage")
    }

    /// Stores a recipe (made today when `madeOn` is none); its storage when it is stored already.
    public func store(_ recipe: String, madeOn: String? = nil) async throws -> Storage {
        try await call("POST", "/foods/" + escaped(recipe) + "/storage", body: StoreInput(madeOn: madeOn))
    }

    /// Sets the storage: the container and the days it keeps as given (none: none, not known).
    public func changeStorage(_ recipe: String, _ input: StorageInput) async throws -> Storage {
        try await call("PUT", "/foods/" + escaped(recipe) + "/storage", body: input)
    }

    /// Weighs what is left in its container (or in `moveTo`, the piece it went into); nothing is logged.
    public func weighStorage(_ recipe: String, _ weigh: StorageWeigh) async throws -> Storage {
        try await call("POST", "/foods/" + escaped(recipe) + "/storage/weigh", body: weigh)
    }

    /// Eaten up (`finished`) or thrown away (`discarded`).
    public func closeStorage(_ recipe: String, _ status: String) async throws -> Storage {
        try await call("POST", "/foods/" + escaped(recipe) + "/storage/close", body: StorageClose(status: status))
    }

    /// Marks the user's recipe eaten up or not, stored or never stored; answers with the recipe.
    public func setEatenUp(_ recipe: String, _ eaten: Bool) async throws -> Food {
        try await call("PUT", "/foods/" + escaped(recipe) + "/eaten", body: EatenInput(eaten: eaten))
    }

    // MARK: profile, targets, statistics

    public func profile() async throws -> Profile {
        try await get("/profile")
    }

    public func saveProfile(_ profile: ProfileInput) async throws -> Profile {
        try await call("PUT", "/profile", body: profile)
    }

    /// What changed settings would compute (BMR, TDEE, the limit), not saved.
    public func previewProfile(_ profile: ProfileInput) async throws -> Profile {
        try await call("POST", "/profile/preview", body: profile)
    }

    /// Records the weight (kg) and body fat (%) measured now.
    public func recordWeight(_ weight: WeightInput) async throws -> Profile {
        try await call("POST", "/profile/weight", body: weight)
    }

    public func targets() async throws -> [Target] {
        try await get("/targets")
    }

    /// Nutrients by day (codes: `energy`, `protein`...).
    public func nutrientStatistics(from: String, to: String, nutrients: [String]) async throws -> NutrientSeries {
        try await get("/statistics/nutrients" + query(["from": from, "to": to, "nutrients": nutrients.joined(separator: ",")]))
    }

    /// A measurement by day (`weight`, `body_fat`...).
    public func metricStatistics(from: String, to: String, metric: String) async throws -> Series {
        try await get("/statistics/metric" + query(["from": from, "to": to, "metric": metric]))
    }

    public func burnedStatistics(from: String, to: String) async throws -> Series {
        try await get("/statistics/burned" + query(["from": from, "to": to]))
    }

    public func streaks() async throws -> Streaks {
        try await get("/statistics/streaks")
    }

    /// The weight trend and the energy spent; the points and weeks of the days from and to.
    public func weightTrend(from: String, to: String) async throws -> WeightTrend {
        try await get("/statistics/trend" + query(["from": from, "to": to]))
    }

    /// The nutrients below their target minimum on the finished days of the last days, with the foods that close them.
    public func nutrientGaps(days: Int) async throws -> NutrientGaps {
        try await get("/statistics/gaps" + query(["days": String(days)]))
    }

    /// The foods that gave a nutrient from and to, the most first.
    public func nutrientSources(_ nutrient: String, from: String, to: String) async throws -> [NutrientSource] {
        try await get("/statistics/sources" + query(["nutrient": nutrient, "from": from, "to": to]))
    }

    // MARK: reviews

    /// How long a review may take: the model looks into many days.
    public static let reviewTimeout: TimeInterval = 600

    /// The reviews written, the latest period first.
    public func reviews() async throws -> [Review] {
        try await get("/reviews")
    }

    /// Asks the model for a review of a week, a month or days; waits for it (the server keeps it even when this gives up).
    public func review(_ request: ReviewRequest) async throws -> Review {
        try await call("POST", "/reviews", body: request, timeout: Self.reviewTimeout)
    }

    /// Moves a review to the trash.
    public func removeReview(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/reviews/" + escaped(id), body: EmptyBody?.none)
    }

    // MARK: sharing

    /// The offers waiting for the user's answer, what they offered, and the people they shared with before.
    public func shares() async throws -> Shares {
        try await get("/shares")
    }

    /// Offers a food, a recipe or a meal to another user; a food offered to them before is offered again as it is now.
    public func share(_ input: ShareInput) async throws -> Share {
        try await call("POST", "/shares", body: input)
    }

    /// What accepting an offer would do.
    public func lookAtShare(_ id: String) async throws -> ShareLook {
        try await get("/shares/" + escaped(id))
    }

    public func acceptShare(_ id: String, _ accept: ShareAccept) async throws -> ShareAccepted {
        try await call("POST", "/shares/" + escaped(id) + "/accept", body: accept)
    }

    public func declineShare(_ id: String) async throws {
        let _: Done = try await call("POST", "/shares/" + escaped(id) + "/decline", body: EmptyBody?.none)
    }

    /// Takes back an offer of the user's, or an answered one off the list.
    public func withdrawShare(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/shares/" + escaped(id), body: EmptyBody?.none)
    }

    // MARK: receipts

    /// The receipts, the latest first (without their lines).
    public func receipts() async throws -> [Receipt] {
        try await get("/receipts")
    }

    /// A receipt with its lines and what confirming it does.
    public func receipt(_ id: String) async throws -> Receipt {
        try await get("/receipts/" + escaped(id))
    }

    /// Corrects what a draft says of the shop and the purchase.
    public func changeReceipt(_ id: String, _ change: ReceiptChange) async throws -> Receipt {
        try await call("PUT", "/receipts/" + escaped(id), body: change)
    }

    /// Corrects a line of a draft.
    public func changeReceipt(_ id: String, line: Int, _ change: ReceiptLineChange) async throws -> Receipt {
        try await call("PUT", "/receipts/" + escaped(id) + "/lines/\(line)", body: change)
    }

    /// Has a receipt read again; its corrections are lost.
    public func readReceipt(_ id: String) async throws -> Receipt {
        try await call("POST", "/receipts/" + escaped(id) + "/read", body: ReceiptConfirm())
    }

    /// Confirms a draft; `again`: also when it was confirmed before.
    public func confirmReceipt(_ id: String, again: Bool) async throws -> Receipt {
        try await call("POST", "/receipts/" + escaped(id) + "/confirm", body: ReceiptConfirm(again: again))
    }

    /// Removes a receipt with its files; the food it brought stays.
    public func removeReceipt(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/receipts/" + escaped(id), body: EmptyBody?.none)
    }

    /// A photo of a receipt or its PDF, nil when it is gone.
    public func receiptFile(_ id: String, file: String) async throws -> Data? {
        try await image("/receipts/" + escaped(id) + "/files/" + escaped(file))
    }

    /// Removes the photos or the PDF of a receipt; what was read stays.
    public func removeReceiptFiles(_ id: String) async throws -> Receipt {
        try await call("DELETE", "/receipts/" + escaped(id) + "/files", body: EmptyBody?.none)
    }

    /// The foods remembered for the texts of the shops' receipts.
    public func receiptTexts() async throws -> [ReceiptText] {
        try await get("/receipts/links")
    }

    /// Forgets the food of a shop's text.
    public func forgetReceiptText(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/receipts/links/" + escaped(id), body: EmptyBody?.none)
    }

    // MARK: bloodwork

    /// The markers a result can have: the catalog's and the user's own, by category.
    public func labMarkers() async throws -> [LabMarker] {
        try await get("/lab/markers")
    }

    /// The blood test reports, the latest day first (without their results).
    public func labReports() async throws -> [LabReport] {
        try await get("/lab/reports")
    }

    /// A report with its results and files.
    public func labReport(_ id: String) async throws -> LabReport {
        try await get("/lab/reports/" + escaped(id))
    }

    /// Saves a new report, or changes one (`id`): results given replace them, files given are added.
    public func saveLabReport(_ id: String?, _ input: LabReportInput) async throws -> LabReport {
        if let id {
            return try await call("PUT", "/lab/reports/" + escaped(id), body: input, timeout: 120)
        }
        return try await call("POST", "/lab/reports", body: input, timeout: 120)
    }

    /// Moves a report to the trash.
    public func removeLabReport(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/lab/reports/" + escaped(id), body: EmptyBody?.none)
    }

    /// A file of a report (the PDF or the image), nil when it is gone.
    public func labFile(report: String, file: String) async throws -> Data? {
        try await image("/lab/reports/" + escaped(report) + "/files/" + escaped(file))
    }

    /// Takes a file off a report: the report as it is now.
    public func removeLabFile(report: String, file: String) async throws -> LabReport {
        try await call("DELETE", "/lab/reports/" + escaped(report) + "/files/" + escaped(file), body: EmptyBody?.none)
    }

    /// A marker's results in the reports, the earliest day first.
    public func labHistory(_ marker: String) async throws -> [LabHistoryPoint] {
        try await get("/lab/history/" + escaped(marker))
    }

    /// Reads a report from photos or PDFs: the model's answer and the report it filled (not saved).
    public func assistantBloodwork(_ request: BloodworkRequest) async throws -> BloodworkAnswer {
        try await turn("/assistant/bloodwork", body: request)
    }

    /// Names and units: nutrients, measurements, meal groups, the choices of the profile.
    public func catalog() async throws -> Catalog {
        try await get("/catalog")
    }

    /// Sends what the phone's health store has for a window: the server makes its rows of that source the same.
    public func syncHealth(_ sync: HealthSync) async throws -> HealthSyncResult {
        try await call("POST", "/health/sync", body: sync, timeout: 120)
    }

    /// Activities of exercise whose name has the words of `text`.
    public func activities(_ text: String) async throws -> [Activity] {
        try await get("/activities" + query(["q": text]))
    }

    // MARK: the assistant (the language model; 409 when none is set up or it can't see photos)

    /// Logging from words and photos: the model's answer and its proposal (nothing is logged yet).
    public func assistantLog(_ request: LogRequest) async throws -> LogAnswer {
        try await turn("/assistant/log", body: request)
    }

    /// Logs a proposal (as the user changed it) on a day.
    public func acceptProposal(_ request: AcceptRequest) async throws -> [DiaryEntry] {
        try await call("POST", "/assistant/log/accept", body: request)
    }

    /// Foods from label photos: the model finds or creates them.
    public func assistantFoods(_ request: FoodsRequest) async throws -> FoodsAnswer {
        try await turn("/assistant/foods", body: request)
    }

    /// A turn of finding the user's own foods from a description: the model's answer or question, and the foods it shows.
    public func assistantFind(_ request: FindRequest) async throws -> FindAnswer {
        try await turn("/assistant/find", body: request)
    }

    /// The model's estimate of a deep frying's crumbs left in the oil and the oil lost otherwise (nothing is saved).
    public func assistantFrying(_ request: FryingRequest) async throws -> FryingEstimate {
        try await turn("/assistant/frying", body: request)
    }

    /// A turn of the recipe assistant: the recipe as the model changed it (not saved).
    public func assistantRecipe(_ request: RecipeRequest) async throws -> RecipeAnswer {
        try await turn("/assistant/recipe", body: request)
    }

    /// The conversation with the recipe assistant the server kept about a recipe (nil: a recipe not saved yet).
    public func recipeChat(_ recipe: String?) async throws -> RecipeChat {
        try await call("GET", "/assistant/recipe/chat/" + escaped(recipe ?? "new"), body: EmptyBody?.none)
    }

    /// Forgets that conversation.
    public func clearRecipeChat(_ recipe: String?) async throws {
        let _: Done = try await call("DELETE", "/assistant/recipe/chat/" + escaped(recipe ?? "new"), body: EmptyBody?.none)
    }

    /// A piece of kitchenware from a photo and its weights in words (saved by the model).
    public func assistantCookware(_ request: CookwareRequest) async throws -> CookwareAnswer {
        try await turn("/assistant/cookware", body: request)
    }

    /// A turn of gauging how long a stored recipe keeps (the model sets the days).
    public func assistantStorage(_ request: StorageRequest) async throws -> StorageAnswer {
        try await turn("/assistant/storage", body: request)
    }

    /// A question about the diary of a day.
    public func assistantChat(_ request: ChatRequest) async throws -> ChatAnswer {
        try await turn("/assistant/chat", body: request)
    }

    /// What should I eat? The model's suggestions of the food at home (nothing is logged).
    public func eat(_ request: EatRequest) async throws -> EatAnswer {
        try await turn("/assistant/eat", body: request)
    }

    /// What can I cook? The user's recipes the model picks for the food at home.
    public func cook(_ wish: String?) async throws -> CookAnswer {
        try await turn("/assistant/cook", body: CookRequest(wish: wish))
    }

    /// The user's recipes that use food at home, the best match first; no model is asked.
    public func cookable() async throws -> RecipeMatches {
        try await get("/inventory/cookable")
    }

    // MARK: the cooking planner: the model answers in the background, the conversation is read again while it is working

    /// The conversations kept, and what the planner can use.
    public func planner() async throws -> PlannerHome {
        try await get("/assistant/planner")
    }

    public func plannerChat(_ chat: String) async throws -> PlannerChat {
        try await get("/assistant/planner/" + escaped(chat))
    }

    /// Begins the conversation `chat` (the app's own new id).
    public func beginPlanner(_ chat: String, _ text: String) async throws -> PlannerChat {
        try await call("POST", "/assistant/planner", body: PlannerMessage(id: chat, text: text))
    }

    /// Says something in a conversation; without words the last message is asked again.
    public func sayToPlanner(_ chat: String, _ text: String?) async throws -> PlannerChat {
        try await call("POST", "/assistant/planner/" + escaped(chat), body: PlannerMessage(text: text))
    }

    public func stopPlanner(_ chat: String) async throws -> PlannerChat {
        try await call("POST", "/assistant/planner/" + escaped(chat) + "/stop", body: EmptyBody?.none)
    }

    /// Forgets a conversation; what was confirmed in it stays.
    public func forgetPlannerChat(_ chat: String) async throws {
        let _: Done = try await call("DELETE", "/assistant/planner/" + escaped(chat), body: EmptyBody?.none)
    }

    public func changeDish(_ chat: String, _ dish: Int, _ change: PlannerDishChange) async throws -> PlannerChat {
        try await call("PUT", "/assistant/planner/" + escaped(chat) + "/dishes/\(dish)", body: change)
    }

    public func dropDish(_ chat: String, _ dish: Int) async throws -> PlannerChat {
        try await call("DELETE", "/assistant/planner/" + escaped(chat) + "/dishes/\(dish)", body: EmptyBody?.none)
    }

    /// Saves the dish's recipe, plans it and lets the shopping list follow, all of it or nothing; sent again it does nothing more.
    public func confirmDish(_ chat: String, _ dish: Int, _ confirm: PlannerConfirm) async throws -> PlannerChat {
        try await call("POST", "/assistant/planner/" + escaped(chat) + "/dishes/\(dish)/confirm", body: confirm)
    }

    /// Does the changes of the inventory the user confirmed, all of them or none.
    public func confirm(_ proposals: [StockProposal]) async throws -> [StockItem] {
        try await turn("/inventory/proposals", body: StockProposals(proposals: proposals.map(\.input)))
    }

    // MARK: cooking

    /// What cooking so much of the user's recipe takes off the inventory, and what is missing; nothing is changed.
    public func cookingPlan(_ recipe: String, amount: Double, portion: String?) async throws -> CookingPlan {
        try await get("/foods/" + escaped(recipe) + "/cooking?amount=" + escaped(String(amount))
                      + (portion.map { "&portion=" + escaped($0) } ?? ""))
    }

    /// The recipe was cooked; the same key again cooks nothing.
    public func cooked(_ recipe: String, _ input: CookingInput) async throws -> Cooking {
        try await call("POST", "/foods/" + escaped(recipe) + "/cooking", body: input)
    }

    /// Takes a cooking back: what it took is in the inventory again.
    public func undoCooking(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/cookings/" + escaped(id), body: EmptyBody?.none)
    }

    // MARK: recipes planned to cook, and the shopping list (its ticks go through `ShoppingBasket`)

    /// The recipes to be cooked, by day, those without a day last.
    public func plans() async throws -> [PlannedRecipe] {
        try await get("/plans")
    }

    /// Plans one of the user's recipes; the same key again plans nothing.
    public func plan(_ input: PlannedRecipeInput) async throws -> PlannedRecipe {
        try await call("POST", "/plans", body: input)
    }

    public func changePlan(_ id: String, _ change: PlannedRecipeChange) async throws -> PlannedRecipe {
        try await call("PUT", "/plans/" + escaped(id), body: change)
    }

    public func cancelPlan(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/plans/" + escaped(id), body: EmptyBody?.none)
    }

    /// The planned recipe was cooked today, as much as was planned; sent again it cooks nothing more.
    public func cookPlan(_ id: String, key: String) async throws -> Cooking {
        try await call("POST", "/plans/" + escaped(id) + "/cooked", body: PlannedRecipeCooked(key: key))
    }

    public func shoppingList() async throws -> ShoppingList {
        try await get("/shopping/list")
    }

    /// Puts a food, or words, on the shopping list; the same key again adds nothing.
    public func addToList(_ input: ShoppingItemInput) async throws -> ShoppingList {
        try await call("POST", "/shopping/list", body: input)
    }

    /// Changes a row: it is the user's from now on.
    public func changeOnList(_ id: String, _ change: ShoppingItemChange) async throws -> ShoppingList {
        try await call("PUT", "/shopping/list/" + escaped(id), body: change)
    }

    public func removeFromList(_ id: String) async throws -> ShoppingList {
        try await call("DELETE", "/shopping/list/" + escaped(id), body: EmptyBody?.none)
    }

    /// The foods at home that stand for a food recipes name.
    public func standIns() async throws -> [StandIn] {
        try await get("/inventory/stand-ins")
    }

    /// Remembers that a food at home stands for a food recipes name.
    public func standFor(_ food: String, atHome: String) async throws -> StandIn {
        try await call("POST", "/inventory/stand-ins", body: StandInInput(food: food, atHome: atHome))
    }

    public func forgetStandIn(_ id: String) async throws {
        let _: Done = try await call("DELETE", "/inventory/stand-ins/" + escaped(id), body: EmptyBody?.none)
    }

    /// The model's evaluation of a day (kept as the day's note).
    public func evaluate(_ day: String) async throws -> TextAnswer {
        try await turn("/days/" + escaped(day) + "/evaluate", body: EmptyBody?.none)
    }

    // MARK: credentials

    /// The `Authorization` header now, after making an access token that ends again; nil for none.
    public func authorization() async throws -> String? {
        let credentials = store.load()
        if credentials.token == nil, credentials.refreshToken != nil,
           credentials.accessToken == nil || now() > (credentials.accessExpires ?? .distantPast).addingTimeInterval(-60) {
            try await refresh()
        }
        return store.load().authorization
    }

    /// Whether the app has credentials.
    public var signedIn: Bool {
        store.load().authorization != nil
    }

    /// Forgets the credentials (the server keeps the device listed until the user removes it in the web), and the device's
    /// copy for working offline with the changes still waiting.
    public func signOut() {
        store.save(Credentials())
        offline?.clear()
        unreachable = false
        statusChanged()
    }

    /// Uses an API key the user made in the server's settings.
    public func useKey(_ key: String) {
        store.save(Credentials(token: key))
    }

    // MARK: logging in

    /// Logs in with the user's login and password (the platform's `password` grant): the server gives this device its tokens.
    public func logIn(username: String, password: String) async throws {
        let (data, response) = try await post(AuthProtocolInfo.token, [
            "grant_type": AuthProtocolInfo.passwordGrant, "username": username, "password": password,
            "client_id": clientID, "client_name": clientName,
        ])
        guard response.statusCode == 200 else { throw oauthError(data, response) }
        try keep(try decoder.decode(TokenResponse.self, from: data))
    }

    /// Logs in with the pairing QR of the server's settings (API keys → Pair a device): the offer approves the device by
    /// itself, so it only waits for the server to see it.
    public func pair(offer: String) async throws {
        let grant = try await startDeviceGrant(offer: offer)
        try await waitForApproval(grant, askAtOnce: true)
    }

    /// Asks for a code the user approves in the server's web (the link it gives); with a pairing offer it is approved by itself.
    public func startDeviceGrant(offer: String? = nil) async throws -> DeviceAuthorization {
        var form = ["client_id": clientID, "client_name": clientName]
        if let offer { form[AuthProtocolInfo.pairingOffer] = offer }
        let (data, response) = try await post(AuthProtocolInfo.deviceAuthorization, form)
        guard response.statusCode == 200 else { throw oauthError(data, response) }
        return try decoder.decode(DeviceAuthorization.self, from: data)
    }

    /// Asks once whether the user approved the code: true when the tokens are kept, false while it waits.
    public func pollDeviceGrant(_ deviceCode: String) async throws -> Bool {
        let (data, response) = try await post(AuthProtocolInfo.token, [
            "grant_type": AuthProtocolInfo.deviceCodeGrant, "device_code": deviceCode, "client_id": clientID,
        ])
        if response.statusCode == 200 {
            try keep(try decoder.decode(TokenResponse.self, from: data))
            return true
        }
        let error = oauthError(data, response)
        if error.code == "authorization_pending" || error.code == "slow_down" {
            return false
        }
        throw error
    }

    /// Polls as often as the server wants until the user approves or the code ends. Cancel the task to stop.
    public func waitForApproval(_ grant: DeviceAuthorization, askAtOnce: Bool = false) async throws {
        var interval = max(1, grant.interval)
        let end = now().addingTimeInterval(TimeInterval(grant.expiresIn))
        var first = askAtOnce
        while now() < end {
            if first { first = false } else { try await Task.sleep(for: .seconds(interval)) }
            do {
                if try await pollDeviceGrant(grant.deviceCode) { return }
            } catch let error as ServerError where error.code == "slow_down" {
                interval += 5
            }
        }
        throw ServerError(status: 400, code: "expired_token", message: "The code was not approved in time")
    }

    // MARK: working offline

    /// Calls `handler` whenever the connection or the changes waiting change.
    public func onStatus(_ handler: @escaping @Sendable (OfflineStatus) -> Void) {
        statusHandler = handler
        handler(status)
    }

    public var status: OfflineStatus {
        OfflineStatus(offline: unreachable, pending: offline?.pending ?? [])
    }

    /// The changes made offline that the server refused when they were sent, each told once.
    public func takeRefused() -> [RefusedChange] {
        defer { refused = [] }
        return refused
    }

    /// Sends the changes waiting, in the order they were made, until one can't be sent: without a connection it stays first;
    /// one the server refuses (the day was finished meanwhile) is dropped and told (`takeRefused`); after a server's error
    /// or an ended login they wait for the next try.
    public func sendWaiting() async {
        guard let offline, !offline.pending.isEmpty, !flushing else { return }
        flushing = true
        defer { flushing = false }
        while let next = offline.pending.first {
            do {
                let used = try await authorization()
                var (data, response) = try await exchange(next.method, NomdProtocolInfo.api + next.path, data: next.body,
                                                          authorization: used, timeout: 30)
                if response.statusCode == 401, try await refreshAfter(used) {
                    (data, response) = try await exchange(next.method, NomdProtocolInfo.api + next.path, data: next.body,
                                                          authorization: store.load().authorization, timeout: 30)
                }
                if !(200..<300).contains(response.statusCode) {
                    let error = apiError(data, response)
                    guard (400..<500).contains(response.statusCode), response.statusCode != 401 else { return }
                    refused.append(RefusedChange(change: next, message: error.message))
                }
                offline.setPending(Array(offline.pending.dropFirst()))
                connected()
                statusChanged()
            } catch {
                if Offline.unreachable(error) { noConnection() }
                return
            }
        }
    }

    /// A change of the diary: sent at once, or, when the server can't be reached (or changes made before still wait), kept
    /// to be sent later; then `OfflineQueued` is thrown instead of the answer.
    private func mutate<T: Decodable, B: Encodable>(_ kind: PendingChange.Kind, _ method: String, _ path: String, body: B?,
                                                   day: String = "", food: FoodSummary? = nil, target: String? = nil) async throws -> T {
        guard let offline else { return try await call(method, path, body: body) }
        let keep = { () throws -> Never in
            let change = PendingChange(kind: kind, method: method, path: path, body: try body.map { try self.encoder.encode($0) },
                                       day: day, made: self.now(), food: food, target: target)
            offline.setPending(offline.pending + [change])
            self.statusChanged()
            throw OfflineQueued(change: change.id)
        }
        await sendWaiting()
        if !offline.pending.isEmpty { try keep() }
        do {
            let answer: T = try await call(method, path, body: body)
            connected()
            return answer
        } catch let error where Offline.undelivered(error) {
            noConnection()
            try keep()
        }
    }

    /// Changes the entry a change waiting adds (the server does not know it yet), then throws `OfflineQueued`.
    private func changePending(_ id: String, _ edit: (inout EntryInput) -> Void, day: (String) -> Bool = { _ in true }) throws -> Never {
        guard let offline, let index = offline.pending.firstIndex(where: { $0.id == id }),
              let body = offline.pending[index].body, var input = try? decoder.decode(EntryInput.self, from: body) else {
            throw Self.sentMeanwhile
        }
        let before = input.time
        edit(&input)
        if !day(offline.pending[index].day) { input.time = before }
        var list = offline.pending
        list[index].body = try encoder.encode(input)
        offline.setPending(list)
        statusChanged()
        throw OfflineQueued(change: id)
    }

    /// A change of an entry made offline that was sent meanwhile: the diary shows it again with the server's id.
    private static let sentMeanwhile = ServerError(status: 409, code: "sent_meanwhile",
                                                   message: "The entry was just sent to the server. Try again.")

    private static func isoDay(_ date: Date) -> String {
        let parts = Calendar.current.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
    }

    private func noConnection() {
        guard !unreachable else { return }
        unreachable = true
        statusChanged()
    }

    private func connected() {
        guard unreachable else { return }
        unreachable = false
        statusChanged()
    }

    private func statusChanged() {
        statusHandler?(status)
    }

    // MARK: the machinery

    private func url(_ path: String) -> URL {
        // the server's own path (a reverse proxy under /nomd) comes first
        URL(string: server.absoluteString.trimmingSlashes + path)!
    }

    private func escaped(_ part: String) -> String {
        part.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed.subtracting(CharacterSet(charactersIn: "/?&=#+"))) ?? part
    }

    private func query(_ parameters: [String: String?]) -> String {
        let unreserved = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-._~,"))
        let parts = parameters.compactMap { key, value in
            value.flatMap { $0.isEmpty ? nil : key + "=" + ($0.addingPercentEncoding(withAllowedCharacters: unreserved) ?? $0) }
        }.sorted()
        return parts.isEmpty ? "" : "?" + parts.joined(separator: "&")
    }

    /// A read: without a connection, its answer as read last (when there is one).
    private func get<T: Decodable>(_ path: String) async throws -> T {
        do {
            return try decoder.decode(T.self, from: try await read(path))
        } catch let error where offline != nil && Offline.unreachable(error) {
            noConnection()
            guard let data = offline?.answer(for: path), let kept = try? decoder.decode(T.self, from: data) else { throw error }
            return kept
        }
    }

    /// A read from the server (the changes waiting are sent first), whose answer is kept for working offline.
    private func read(_ path: String) async throws -> Data {
        await sendWaiting()
        let (data, _) = try await authorized("GET", NomdProtocolInfo.api + path, body: EmptyBody?.none, timeout: 30)
        offline?.keep(data, for: path)
        connected()
        return data
    }

    /// A turn of the language model: a POST sent with a key of its own (`?turn=`). iOS cuts the connection of an app that
    /// goes to the background while the server still works on the turn; the same request with the same key, sent again
    /// when the connection was lost, gets the turn's answer (the server keeps it, or waits for it), not a second turn.
    private func turn<T: Decodable, B: Encodable>(_ path: String, body: B?) async throws -> T {
        let keyed = path + (path.contains("?") ? "&" : "?") + "turn=" + UUID().uuidString
        var attempt = 0
        while true {
            do {
                return try await call("POST", keyed, body: body, timeout: Self.assistantTimeout)
            } catch let error where Offline.lost(error) && attempt < Self.turnRetries {
                attempt += 1
                try await Task.sleep(for: turnRetryDelay * attempt)
            }
        }
    }

    private func call<T: Decodable, B: Encodable>(_ method: String, _ path: String, body: B?, timeout: TimeInterval = 30) async throws -> T {
        let (data, _) = try await authorized(method, NomdProtocolInfo.api + path, body: body, timeout: timeout)
        return try decoder.decode(T.self, from: data)
    }

    /// An image, nil for a 404 (the food has no photo).
    private func image(_ path: String) async throws -> Data? {
        do {
            return try await authorized("GET", NomdProtocolInfo.api + path, body: EmptyBody?.none, timeout: 60).0
        } catch let error as ServerError where error.status == 404 {
            return nil
        }
    }

    private func authorized<B: Encodable>(_ method: String, _ path: String, body: B?, timeout: TimeInterval) async throws -> (Data, HTTPURLResponse) {
        // an access token that ended is made again before the call, not after its 401
        let used = try await authorization()
        var (data, response) = try await exchange(method, path, body: body, authorization: used, timeout: timeout)
        if response.statusCode == 401, try await refreshAfter(used) {
            (data, response) = try await exchange(method, path, body: body, authorization: store.load().authorization, timeout: timeout)
        }
        guard (200..<300).contains(response.statusCode) else { throw apiError(data, response) }
        return (data, response)
    }

    private func exchange<B: Encodable>(_ method: String, _ path: String, body: B?, authorization: String?,
                                        timeout: TimeInterval) async throws -> (Data, HTTPURLResponse) {
        try await exchange(method, path, data: try body.map { try encoder.encode($0) }, authorization: authorization, timeout: timeout)
    }

    private func exchange(_ method: String, _ path: String, data: Data?, authorization: String?,
                          timeout: TimeInterval) async throws -> (Data, HTTPURLResponse) {
        var request = URLRequest(url: url(path), timeoutInterval: timeout)
        request.httpMethod = method
        if let authorization { request.setValue(authorization, forHTTPHeaderField: "Authorization") }
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let data {
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = data
        }
        return try await transport.send(request)
    }

    private func post(_ path: String, _ form: [String: String]) async throws -> (Data, HTTPURLResponse) {
        var request = URLRequest(url: url(path), timeoutInterval: 30)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        let unreserved = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-._~"))
        request.httpBody = Data(form.sorted { $0.key < $1.key }.map {
            $0.key.addingPercentEncoding(withAllowedCharacters: unreserved)! + "=" + $0.value.addingPercentEncoding(withAllowedCharacters: unreserved)!
        }.joined(separator: "&").utf8)
        return try await transport.send(request)
    }

    /// After a 401 to a call made with `used`: refreshes, unless another call did meanwhile. Returns whether to call again.
    private func refreshAfter(_ used: String?) async throws -> Bool {
        guard store.load().refreshToken != nil else { return false }
        if store.load().authorization == used {
            try await refresh()
        }
        return true
    }

    /// One refresh at a time: whoever comes while one runs waits for that one.
    private func refresh() async throws {
        if let running = refreshing {
            return try await running.value
        }
        let task = Task { try await self.refreshNow() }
        refreshing = task
        defer { refreshing = nil }
        try await task.value
    }

    private func refreshNow() async throws {
        var credentials = store.load()
        guard let refreshToken = credentials.refreshToken else { return }
        let (data, response) = try await post(AuthProtocolInfo.token, [
            "grant_type": AuthProtocolInfo.refreshTokenGrant, "refresh_token": refreshToken, "client_id": clientID,
        ])
        guard response.statusCode == 200 else {
            // a refused refresh token ends the login (a network error does not: it is thrown before this)
            if response.statusCode == 400 || response.statusCode == 401 {
                credentials.accessToken = nil
                credentials.refreshToken = nil
                credentials.accessExpires = nil
                store.save(credentials)
            }
            throw oauthError(data, response)
        }
        try keep(try decoder.decode(TokenResponse.self, from: data))
    }

    private func keep(_ tokens: TokenResponse) throws {
        store.save(Credentials(accessToken: tokens.accessToken, refreshToken: tokens.refreshToken,
                               accessExpires: now().addingTimeInterval(TimeInterval(tokens.expiresIn))))
        if let failure = store.saveFailure {
            throw ServerError(status: 0, code: "credentials_not_kept", message: "The login worked, but \(failure).")
        }
    }

    private func apiError(_ data: Data, _ response: HTTPURLResponse) -> ServerError {
        if let error = try? decoder.decode(ApiError.self, from: data) {
            return ServerError(status: response.statusCode, code: "http_\(response.statusCode)", message: error.error)
        }
        return ServerError(status: response.statusCode, code: "http_\(response.statusCode)", message: "HTTP \(response.statusCode)")
    }

    private func oauthError(_ data: Data, _ response: HTTPURLResponse) -> ServerError {
        if let error = try? decoder.decode(OAuthError.self, from: data) {
            return ServerError(status: response.statusCode, code: error.error, message: error.errorDescription ?? "HTTP \(response.statusCode)")
        }
        return ServerError(status: response.statusCode, code: "http_\(response.statusCode)", message: "HTTP \(response.statusCode)")
    }
}

private struct EmptyBody: Encodable {}

extension String {
    var trimmingSlashes: String {
        var text = self
        while text.hasSuffix("/") { text.removeLast() }
        return text
    }
}

/// The pairing link of the server's QR code: `nomd://pair?server=<address>&offer=<secret>`.
public struct PairingLink: Equatable, Sendable {
    public let server: URL?
    public let offer: String

    /// The link of a text (a scanned QR code, a link the system opened), nil when it is not one.
    public init?(_ text: String) {
        guard let parts = URLComponents(string: text.trimmingCharacters(in: .whitespacesAndNewlines)),
              parts.scheme?.lowercased() == NomdProtocolInfo.pairScheme, parts.host == "pair",
              let offer = parts.queryItems?.first(where: { $0.name == "offer" })?.value, !offer.isEmpty else {
            return nil
        }
        self.offer = offer
        // "-": the server did not know an address a phone can reach; the app asks for one
        let server = parts.queryItems?.first(where: { $0.name == "server" })?.value ?? "-"
        self.server = server == "-" ? nil : URL(string: server.contains("://") ? server : "http://" + server)
    }
}
