import Foundation
import Testing
import NomdProtocol
@testable import NomdClient

/// Working without a connection: the days read before, the changes kept and sent later in their order.
@Suite struct OfflineTests {
    let server = URL(string: "http://nomd.test:8080/")!
    let day = "2026-12-10"
    let dayJSON = #"""
    {"day":"2026-12-10","today":"2026-12-10","completed":false,"entries":[
      {"id":"e1","day":"2026-12-10","food":{"id":"f1","name":"Oats","kind":"food","own":true,"perUnit":false,"portions":[],"hasPhoto":false,"energy":380,"protein":13,"carbs":60,"fat":7},
       "amount":50,"grams":50,"mealGroup":"breakfast","energy":190,"protein":6.5,"carbs":30,"fat":3.5},
      {"id":"e2","day":"2026-12-10","food":{"id":"f2","name":"Yogurt","kind":"food","own":true,"perUnit":false,"portions":[],"hasPhoto":false,"energy":60},
       "amount":150,"grams":150,"mealGroup":"snacks","planned":true,"energy":90}],
     "exercises":[],"biometrics":[],"stacks":[{"stack":"s1","name":"Morning","autoLog":false,"taken":false,"skipped":false}],
     "totals":[{"code":"energy","value":280},{"code":"protein","value":6.5}],
     "budget":{"eaten":280,"burned":0,"limit":2000,"exerciseAdds":false,"budget":2000,"left":1720},
     "water":{"amount":500,"goal":2500,"goalAutomatic":true,"glass":250},
     "mealGroups":[{"key":"breakfast","name":"Breakfast"},{"key":"snacks","name":"Snacks"}]}
    """#
    let banana = FoodSummary(id: "f3", name: "Banana", kind: .food, own: true, perUnit: false, energy: 89, protein: 1.1, carbs: 23,
                             fat: 0.3, portions: [Portion(key: "medium", name: "medium", grams: 118)], hasPhoto: false)

    private func client(_ fake: FakeServer, folder: URL) -> NomdClient {
        let store = MemoryCredentialStore()
        store.save(Credentials(token: "key"))
        return NomdClient(server: server, store: store, transport: fake, offlineFolder: folder,
                          now: { ISO8601DateFormatter().date(from: "2026-12-10T12:00:00Z")! })
    }

    private func folder() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent("nomd-offline-" + UUID().uuidString)
    }

    @Test func anEntryLoggedOfflineIsOnTheDayAndSentWhenTheServerIsBack() async throws {
        let fake = FakeServer()
        fake.on("GET", "/api/v1/days/" + day, 200, dayJSON)
        let client = client(fake, folder: folder())
        _ = try await client.day(day)

        fake.down(.notConnectedToInternet)
        await #expect(throws: OfflineQueued.self) {
            _ = try await client.addEntry(day, EntryInput(food: "f3", amount: 1, portion: "medium", mealGroup: "breakfast"), food: banana)
        }
        await #expect(throws: OfflineQueued.self) { _ = try await client.changeDay(day, DayChange(waterAdd: 250)) }
        await #expect(throws: OfflineQueued.self) { _ = try await client.eatEntry("e2") }
        await #expect(throws: OfflineQueued.self) { _ = try await client.takeStack(day, stack: "s1", taken: true) }
        #expect(await client.status.offline)
        #expect(await client.status.pending.count == 4)

        let shown = try await client.day(day)
        let added = try #require(shown.entries.first { $0.food.id == "f3" })
        #expect(PendingChange.isPending(added.id))
        #expect(added.grams == 118)
        #expect(abs((added.energy ?? 0) - 105.02) < 0.01)
        #expect(added.unitLabel == "1 × medium")
        #expect(abs((shown.totals.value("energy") ?? 0) - 385.02) < 0.01)
        #expect(abs((shown.budget.left ?? 0) - (1720 - 105.02)) < 0.01)
        #expect(shown.water.amount == 750)
        #expect(shown.entries.first { $0.id == "e2" }?.planned == nil)
        #expect(shown.stacks[0].taken)

        // back: the next call sends the changes first, in their order
        fake.down(nil)
        fake.on("POST", "/api/v1/days/" + day + "/entries", 200, "{}")
        fake.on("PUT", "/api/v1/days/" + day, 200, "{}")
        fake.on("POST", "/api/v1/entries/e2/eaten", 200, "{}")
        fake.on("PUT", "/api/v1/days/" + day + "/stacks/s1", 200, "{}")
        _ = try await client.day(day)
        let sent = fake.requests.suffix(5).map { ($0.httpMethod ?? "") + " " + ($0.url?.path ?? "") }
        #expect(sent == ["POST /api/v1/days/\(day)/entries", "PUT /api/v1/days/\(day)", "POST /api/v1/entries/e2/eaten",
                         "PUT /api/v1/days/\(day)/stacks/s1", "GET /api/v1/days/\(day)"])
        let body = try JSONDecoder().decode(EntryInput.self, from: try #require(fake.requests.suffix(5).first?.httpBody))
        #expect(body.food == "f3" && body.portion == "medium")
        #expect(await client.status == OfflineStatus())
    }

    @Test func anEntryStillWaitingTakesItsChangesAndCanBeDropped() async throws {
        let fake = FakeServer()
        fake.on("GET", "/api/v1/days/" + day, 200, dayJSON)
        let client = client(fake, folder: folder())
        _ = try await client.day(day)
        fake.down(.cannotConnectToHost)
        await #expect(throws: OfflineQueued.self) {
            _ = try await client.addEntry(day, EntryInput(food: "f3", amount: 100, mealGroup: "snacks", planned: true), food: banana)
        }
        let id = try #require(await client.status.pending.first?.id)
        await #expect(throws: OfflineQueued.self) { _ = try await client.changeEntry(id, EntryChange(amount: 150)) }
        await #expect(throws: OfflineQueued.self) { _ = try await client.eatEntry(id) }
        #expect(await client.status.pending.count == 1)
        let entry = try #require(try await client.day(day).entries.first { $0.id == id })
        #expect(entry.amount == 150 && entry.grams == 150 && entry.planned == nil && entry.time == OfflineOverlay.clock(
            ISO8601DateFormatter().date(from: "2026-12-10T12:00:00Z")!))
        #expect(abs((entry.energy ?? 0) - 133.5) < 0.01)

        // a change of an entry the server has: amount scaled from its own values
        await #expect(throws: OfflineQueued.self) { _ = try await client.changeEntry("e1", EntryChange(amount: 100)) }
        let changed = try #require(try await client.day(day).entries.first { $0.id == "e1" })
        #expect(changed.energy == 380 && changed.grams == 100)

        try await client.removeEntry(id)
        await #expect(throws: OfflineQueued.self) { try await client.removeEntry("e1") }
        let left = try await client.day(day)
        #expect(left.entries.map(\.id) == ["e2"])
        #expect(await client.status.pending.map(\.kind) == [.changeEntry, .removeEntry])
    }

    @Test func aMealSkippedOfflineIsMarkedOnTheDay() async throws {
        let fake = FakeServer()
        fake.on("GET", "/api/v1/days/" + day, 200, dayJSON)
        let client = client(fake, folder: folder())
        _ = try await client.day(day)
        fake.down(.notConnectedToInternet)
        for (group, state) in [("breakfast", "planned"), ("snacks", "planned"), ("breakfast", "skipped"), ("snacks", "none")] {
            await #expect(throws: OfflineQueued.self) {
                _ = try await client.changeDay(day, DayChange(skipMeal: MealSkip(mealGroup: group, state: state)))
            }
        }
        #expect(try await client.day(day).skippedMeals == [MealSkip(mealGroup: "breakfast", state: "skipped")])
    }

    @Test func aChangeTheServerRefusesIsDroppedAndTold() async throws {
        let fake = FakeServer()
        fake.on("GET", "/api/v1/days/" + day, 200, dayJSON)
        let client = client(fake, folder: folder())
        fake.down(.notConnectedToInternet)
        await #expect(throws: OfflineQueued.self) { _ = try await client.changeDay(day, DayChange(waterAdd: 250)) }
        await #expect(throws: OfflineQueued.self) { _ = try await client.changeDay(day, DayChange(note: "late dinner")) }
        fake.down(nil)
        fake.on("PUT", "/api/v1/days/" + day, 400, #"{"error":"The day is finished"}"#)
        fake.on("PUT", "/api/v1/days/" + day, 200, "{}")
        await client.sendWaiting()
        #expect(await client.status.pending.isEmpty)
        let refused = await client.takeRefused()
        #expect(refused.map(\.message) == ["The day is finished"])
        #expect(await client.takeRefused().isEmpty)
    }

    @Test func aChangeThatMayHaveReachedTheServerIsNotKept() async throws {
        let fake = FakeServer()
        let client = client(fake, folder: folder())
        fake.down(.timedOut)
        await #expect(throws: URLError.self) { _ = try await client.changeDay(day, DayChange(waterAdd: 250)) }
        #expect(await client.status.pending.isEmpty)
    }

    @Test func aDayNeverReadIsEmptyInTheFrameOfTheLastOneAndTheCopyEndsWithTheLogin() async throws {
        let fake = FakeServer()
        fake.on("GET", "/api/v1/days/" + day, 200, dayJSON)
        fake.on("GET", "/api/v1/foods", 200, #"[{"id":"f1","name":"Oats","kind":"food","own":true,"perUnit":false,"portions":[],"hasPhoto":false}]"#)
        let folder = folder()
        let client = client(fake, folder: folder)
        _ = try await client.day(day)
        _ = try await client.ownFoods()
        fake.down(.notConnectedToInternet)
        let tomorrow = try await client.day("2026-12-11")
        #expect(tomorrow.day == "2026-12-11" && tomorrow.entries.isEmpty && tomorrow.water.amount == 0 && tomorrow.budget.left == 2000)
        #expect(tomorrow.mealGroups.map(\.key) == ["breakfast", "snacks"])
        #expect(try await client.ownFoods().map(\.name) == ["Oats"])

        // a new client on the same folder finds the changes waiting
        await #expect(throws: OfflineQueued.self) { _ = try await client.changeDay(day, DayChange(waterAdd: 250)) }
        #expect(await self.client(fake, folder: folder).status.pending.count == 1)

        await client.signOut()
        #expect(await client.status.pending.isEmpty)
        await #expect(throws: URLError.self) { _ = try await client.ownFoods() }
    }

    @Test func noFolderNoOfflineWork() async throws {
        let fake = FakeServer()
        let store = MemoryCredentialStore()
        store.save(Credentials(token: "key"))
        let client = NomdClient(server: server, store: store, transport: fake)
        fake.down(.notConnectedToInternet)
        await #expect(throws: URLError.self) { _ = try await client.changeDay(day, DayChange(waterAdd: 250)) }
    }
}
