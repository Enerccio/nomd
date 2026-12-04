import Foundation
import Testing
import NomdProtocol
@testable import NomdClient

@Suite struct HealthSyncLogicTests {
    let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Prague")!
        return calendar
    }()

    func date(_ text: String) -> Date {
        let formatter = ISO8601DateFormatter()
        return formatter.date(from: text)!
    }

    @Test func theFirstSyncStartsAtSinceAndLaterOnesAWeekBack() {
        let now = date("2026-12-04T10:00:00+01:00")
        let first = HealthSyncLogic.window(since: date("2026-11-01T15:00:00+01:00"), lastSync: nil, now: now, calendar: calendar)
        #expect(first.start == date("2026-11-01T00:00:00+01:00"))
        #expect(first.end == date("2026-12-05T00:00:00+01:00"))
        let later = HealthSyncLogic.window(since: date("2026-11-01T15:00:00+01:00"), lastSync: date("2026-12-03T22:00:00+01:00"),
                                           now: now, calendar: calendar)
        #expect(later.start == date("2026-11-26T00:00:00+01:00"))
        #expect(HealthSyncLogic.days(of: later, calendar: calendar).count == 9)
        // since moved past the last sync's week: since wins
        let moved = HealthSyncLogic.window(since: date("2026-12-02T00:00:00+01:00"), lastSync: date("2026-12-03T22:00:00+01:00"),
                                           now: now, calendar: calendar)
        #expect(moved.start == date("2026-12-02T00:00:00+01:00"))
    }

    @Test func timesCarryThePhonesOffset() {
        let moment = date("2026-07-02T05:30:00Z")
        #expect(HealthSyncLogic.instantText(moment, calendar: calendar) == "2026-07-02T07:30:00+02:00")
        #expect(HealthSyncLogic.dayText(moment, calendar: calendar) == "2026-07-02")
        #expect(HealthSyncLogic.timeText(moment, calendar: calendar) == "07:30")
    }

    @Test func aNightBelongsToTheMorningAndSourcesAreNotAddedUp() {
        let watch = [
            HealthSyncLogic.SleepSpan(start: date("2026-12-03T23:00:00+01:00"), end: date("2026-12-04T03:00:00+01:00"), source: "watch"),
            HealthSyncLogic.SleepSpan(start: date("2026-12-04T02:30:00+01:00"), end: date("2026-12-04T06:30:00+01:00"), source: "watch"),
        ]
        let phone = [
            HealthSyncLogic.SleepSpan(start: date("2026-12-03T23:30:00+01:00"), end: date("2026-12-04T06:00:00+01:00"), source: "phone"),
        ]
        let hours = HealthSyncLogic.sleepHours(watch + phone, calendar: calendar)
        // the watch's overlapping stretches merge to 7.5 h; the phone saw 6.5 h: the watch counts
        #expect(hours == [date("2026-12-04T00:00:00+01:00"): 7.5])
    }

    @Test func nutrientsGoToHealthInItsUnits() {
        #expect(HealthSyncLogic.nutrients["vitamin_d"]?.factor == 1.0 / 40)
        #expect(HealthSyncLogic.nutrients["energy"]?.identifier == "HKQuantityTypeIdentifierDietaryEnergyConsumed")
        #expect(HealthSyncLogic.nutrients["water"] == nil)
        #expect(HealthSyncLogic.syncIdentifier(day: "2026-12-04", nutrient: "protein") == "nomd.2026-12-04.protein")
    }

    @Test func aSyncIsPostedAndItsCountsRead() async throws {
        let fake = FakeServer()
        let store = MemoryCredentialStore()
        store.save(Credentials(token: "k1"))
        fake.on("POST", "/api/v1/health/sync", 200, #"{"biometrics":{"added":2,"changed":0,"removed":1,"kept":0}}"#)
        let client = NomdClient(server: URL(string: "http://nomd.test:8080/")!, store: store, transport: fake)
        let result = try await client.syncHealth(HealthSync(from: "2026-12-01T00:00:00+01:00", to: "2026-12-05T00:00:00+01:00",
                                                            metrics: ["weight"], samples: [HealthSample(metric: "weight", value: 80, at: "2026-12-02T07:00:00+01:00")]))
        #expect(result.biometrics.added == 2)
        #expect(result.workouts == nil)
        let sent = try JSONSerialization.jsonObject(with: fake.requests[0].httpBody ?? Data()) as? [String: Any]
        #expect(sent?["metrics"] as? [String] == ["weight"])
    }
}
