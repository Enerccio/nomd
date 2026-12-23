package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.DiaryEntry
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.HealthSample
import io.github.enerccio.nomd.protocol.HealthSync
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.SocketTimeoutException
import java.security.cert.CertificateException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import javax.net.ssl.SSLHandshakeException
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun summary(name: String, brand: String? = null, category: String? = null, energy: Double? = null, created: String? = null, modified: String? = null) =
    FoodSummary(id = name, name = name, brand = brand, kind = FoodKind.FOOD, own = true, perUnit = false, energy = energy, portions = emptyList(),
        hasPhoto = false, category = category, created = created, modified = modified)

class FoodOrderTest {
    @BeforeTest fun english() = Locale.setDefault(Locale.ENGLISH)

    private fun names(order: FoodOrder, vararg foods: FoodSummary) = order.sorted(foods.toList()).map { it.name }

    @Test fun byNameEitherWay() {
        val foods = arrayOf(summary("pear"), summary("Apple"), summary("banana 10"), summary("banana 9"))
        assertEquals(listOf("Apple", "banana 9", "banana 10", "pear"), names(FoodOrder(FoodOrder.Key.NAME), *foods))
        assertEquals(listOf("pear", "banana 10", "banana 9", "Apple"), names(FoodOrder(FoodOrder.Key.NAME, true), *foods))
    }

    @Test fun aMissingValueComesLastEitherWay() {
        val foods = arrayOf(summary("a", energy = 300.0), summary("b"), summary("c", energy = 50.0), summary("d", energy = 50.0))
        assertEquals(listOf("c", "d", "a", "b"), names(FoodOrder(FoodOrder.Key.ENERGY), *foods))
        assertEquals(listOf("a", "c", "d", "b"), names(FoodOrder(FoodOrder.Key.ENERGY, true), *foods))
        assertEquals(listOf("z", "y", "x"),
            names(FoodOrder(FoodOrder.Key.BRAND), summary("x", brand = ""), summary("y", brand = "Zeta"), summary("z", brand = "Alpha")))
    }

    @Test fun aLongListSortsAtOnce() {
        val foods = (0 until 5000).map { i ->
            summary("recipe $i", created = "2026-0${i % 9 + 1}-1${i % 9}T10:00:${10 + i % 50}Z", modified = "2026-11-0${i % 9 + 1}T10:00:00.${100 + i % 900}Z")
        }
        val start = System.nanoTime()
        for (key in listOf(FoodOrder.Key.MODIFIED, FoodOrder.Key.CREATED, FoodOrder.Key.NAME, FoodOrder.Key.ENERGY)) {
            assertEquals(5000, FoodOrder(key, true).sorted(foods).size)
        }
        assertTrue(System.nanoTime() - start < 4_000_000_000)
    }

    @Test fun byDate() {
        val foods = arrayOf(summary("old", created = "2026-01-02T10:00:00Z", modified = "2026-12-01T10:00:00.250Z"),
            summary("new", created = "2026-11-02T10:00:00.5Z", modified = "2026-11-03T10:00:00Z"), summary("none"))
        assertEquals(listOf("new", "old", "none"), names(FoodOrder(FoodOrder.Key.CREATED, true), *foods))
        assertEquals(listOf("old", "new", "none"), names(FoodOrder(FoodOrder.Key.MODIFIED, true), *foods))
        assertEquals(listOf("a", "b"), names(FoodOrder(FoodOrder.Key.CATEGORY), summary("b", category = "Fruit"), summary("a", category = "Dairy")))
    }

    @Test fun theServersOrderIsKept() {
        assertEquals(listOf("b", "a", "c"), names(FoodOrder(FoodOrder.Key.MATCH), summary("b"), summary("a"), summary("c")))
    }

    @Test fun keptAsText() {
        val fallback = FoodOrder(FoodOrder.Key.NAME)
        assertEquals("energy:desc", FoodOrder(FoodOrder.Key.ENERGY, true).stored)
        assertEquals(FoodOrder(FoodOrder.Key.ENERGY, true), FoodOrder.of("energy:desc", fallback))
        assertEquals(FoodOrder(FoodOrder.Key.MODIFIED), FoodOrder.of("modified:asc", fallback))
        assertEquals(fallback, FoodOrder.of(null, fallback))
        assertEquals(fallback, FoodOrder.of("colour:asc", fallback))
    }
}

class EntryUnitsTest {
    private fun entry(id: String, bundle: String? = null, name: String? = null) =
        DiaryEntry(id = id, day = "2026-12-09", food = summary(id), bundle = bundle, bundleName = name)

    @Test fun aGroupStandsAtItsFirstEntryWithItsEntriesUnderIt() {
        val units = EntryUnit.units(listOf(entry("a", "s", "Salad"), entry("b"), entry("c", "s", "Salad")))
        assertEquals(listOf("bundle-s", "b"), units.map { it.id })
        val bundle = units[0] as EntryUnit.Bundle
        assertEquals("Salad", bundle.name)
        assertEquals(listOf("a", "c"), bundle.entries.map { it.id })
    }

    @Test fun aGroupOfOneIsNone() {
        assertEquals(listOf("a", "b"), EntryUnit.units(listOf(entry("a", "s"), entry("b"))).map { it.id })
    }

    @Test fun movingEntriesGoAsOneBlockBeforeTheUnit() {
        val units = EntryUnit.units(listOf(entry("a"), entry("b", "s"), entry("c", "s"), entry("d")))
        assertEquals(listOf("a", "d", "b", "c"), EntryUnit.placed(units, listOf("d"), 1))
        assertEquals(listOf("b", "c", "a", "d"), EntryUnit.placed(units, listOf("b", "c"), 0))
        assertEquals(listOf("a", "b", "c", "d", "x"), EntryUnit.placed(units, listOf("x"), 9))
    }

    @Test fun entriesDroppedIntoAGroupGoInItsPlace() {
        val units = EntryUnit.units(listOf(entry("a"), entry("b", "s"), entry("c", "s"), entry("d")))
        assertEquals(listOf("a", "b", "d", "c"), EntryUnit.joined(units, listOf("d"), "s", 1))
        assertEquals(listOf("a", "c", "b", "d"), EntryUnit.joined(units, listOf("a", "c"), "s", 0))
    }
}

class FormulaTest {
    @Test fun plainNumbersAndCalculations() {
        val expected = mapOf("12" to 12.0, "2,5" to 2.5, "144/30" to 4.8, "3*60" to 180.0, "3 × 60" to 180.0, "(250-12)/2" to 119.0, "2,5*4" to 10.0,
            "1+2*3" to 7.0, "-5+10" to 5.0, "10−4" to 6.0, "100÷4" to 25.0)
        for ((text, value) in expected) assertEquals(value, Formula.evaluate(text), text)
    }

    @Test fun whatIsNotANumber() {
        for (text in listOf("", "144/", "1/0", "(2+3", "abc", "1,2,3")) assertNull(Formula.evaluate(text), text)
    }

    @Test fun aCalculationIsTold() {
        assertFalse(Formula.isCalculation("12,5"))
        assertFalse(Formula.isCalculation("-3"))
        assertTrue(Formula.isCalculation("3*60"))
        assertTrue(Formula.isCalculation("144/30"))
    }
}

/** A redirect (http to https at a proxy) keeps the login's POST and form, and the credentials stay on the same host. */
class HttpTest {
    private fun post(url: String) = HttpRequest("POST", url, mapOf("Content-Type" to "application/x-www-form-urlencoded", "Authorization" to "Bearer k1"),
        "grant_type=password".encodeToByteArray())

    @Test fun aRedirectOnTheSameHostKeepsTheRequest() {
        val followed = Redirects.follow(post("http://nomd.example/oauth/token"), "https://nomd.example/oauth/token")!!
        assertEquals("https://nomd.example/oauth/token", followed.url)
        assertEquals("POST", followed.method)
        assertContentEquals("grant_type=password".encodeToByteArray(), followed.body)
        assertEquals("Bearer k1", followed.headers["Authorization"])
        assertEquals("http://nomd.example/oauth/token/", Redirects.follow(post("http://nomd.example/oauth/token"), "/oauth/token/")?.url)
    }

    @Test fun anotherHostDoesNotGetTheCredentials() {
        val followed = Redirects.follow(post("https://nomd.example/api/v1/days/2026-12-04"), "https://elsewhere.example/days")!!
        assertEquals("POST", followed.method)
        assertNull(followed.headers["Authorization"])
        assertEquals("application/x-www-form-urlencoded", followed.headers["Content-Type"])
    }

    @Test fun whatAFailedCallWas() {
        assertEquals(ConnectionError.Kind.UNDELIVERED, OkHttpTransport.kind(SocketTimeoutException("connect"), sent = false))
        assertEquals(ConnectionError.Kind.TIMED_OUT, OkHttpTransport.kind(SocketTimeoutException("read"), sent = true))
        assertEquals(ConnectionError.Kind.LOST, OkHttpTransport.kind(IOException("unexpected end of stream"), sent = true))
        val untrusted = SSLHandshakeException("no").apply { initCause(CertificateException("not trusted")) }
        assertEquals(ConnectionError.Kind.UNTRUSTED, OkHttpTransport.kind(untrusted, sent = false))
        assertEquals(ConnectionError.Kind.UNDELIVERED, OkHttpTransport.kind(SSLHandshakeException("reset"), sent = false))
    }

    @Test fun aServerThatIsNotThereIsUndelivered() = runBlocking {
        val error = runCatching { OkHttpTransport().send(HttpRequest("GET", "http://127.0.0.1:1/")) }.exceptionOrNull()
        assertEquals(ConnectionError.Kind.UNDELIVERED, (error as ConnectionError).kind)
    }
}

class HealthSyncLogicTest {
    private val zone = ZoneId.of("Europe/Prague")

    private fun at(text: String): Instant = OffsetDateTime.parse(text).toInstant()

    @Test fun theFirstSyncStartsAtSinceAndLaterOnesAWeekBack() {
        val now = at("2026-12-04T10:00:00+01:00")
        val first = HealthSyncLogic.window(LocalDate.parse("2026-11-01"), null, now, zone)
        assertEquals(at("2026-11-01T00:00:00+01:00"), first.start(zone))
        assertEquals(at("2026-12-05T00:00:00+01:00"), first.end(zone))
        val later = HealthSyncLogic.window(LocalDate.parse("2026-11-01"), at("2026-12-03T22:00:00+01:00"), now, zone)
        assertEquals(LocalDate.parse("2026-11-26"), later.from)
        assertEquals(9, later.days.size)
        // since moved past the last sync's week: since wins
        val moved = HealthSyncLogic.window(LocalDate.parse("2026-12-02"), at("2026-12-03T22:00:00+01:00"), now, zone)
        assertEquals(LocalDate.parse("2026-12-02"), moved.from)
        // since in the future: today
        assertEquals(LocalDate.parse("2026-12-04"), HealthSyncLogic.window(LocalDate.parse("2027-01-01"), null, now, zone).from)
    }

    @Test fun timesCarryThePhonesOffset() {
        val moment = Instant.parse("2026-07-02T05:30:00Z")
        assertEquals("2026-07-02T07:30:00+02:00", HealthSyncLogic.instantText(moment, zone))
        assertEquals("2026-07-02T05:30:00+00:00", HealthSyncLogic.instantText(moment, ZoneId.of("UTC")))
        assertEquals("2026-07-02", HealthSyncLogic.dayText(moment, zone))
        assertEquals("07:30", HealthSyncLogic.timeText(moment, zone))
    }

    @Test fun aNightBelongsToTheMorningAndSourcesAreNotAddedUp() {
        val spans = listOf(
            HealthSyncLogic.SleepSpan(at("2026-12-03T23:00:00+01:00"), at("2026-12-04T03:00:00+01:00"), "watch"),
            HealthSyncLogic.SleepSpan(at("2026-12-04T02:30:00+01:00"), at("2026-12-04T06:30:00+01:00"), "watch"),
            HealthSyncLogic.SleepSpan(at("2026-12-03T23:30:00+01:00"), at("2026-12-04T06:00:00+01:00"), "phone"),
        )
        // the watch's overlapping stretches merge to 7.5 h; the phone saw 6.5 h: the watch counts
        assertEquals(mapOf(LocalDate.parse("2026-12-04") to 7.5), HealthSyncLogic.sleepHours(spans, zone))
    }

    @Test fun nutrientsGoToHealthConnectInItsUnits() {
        assertEquals(1.0 / 40, HealthSyncLogic.nutrients["vitamin_d"]?.factor)
        assertEquals("energy", HealthSyncLogic.nutrients["energy"]?.field)
        assertNull(HealthSyncLogic.nutrients["water"])
        assertEquals("nomd.2026-12-04.nutrition", HealthSyncLogic.recordId("2026-12-04"))
    }

    @Test fun aSyncIsPostedAndItsCountsRead() = runBlocking {
        val fake = FakeServer()
        fake.on("POST", "/api/v1/health/sync", body = """{"biometrics":{"added":2,"changed":0,"removed":1,"kept":0}}""")
        val client = NomdClient("http://nomd.test:8080/", MemoryCredentialStore(Credentials(token = "k1")), fake)
        val result = client.syncHealth(HealthSync(from = "2026-12-01T00:00:00+01:00", to = "2026-12-05T00:00:00+01:00", metrics = listOf("weight"),
            samples = listOf(HealthSample("weight", 80.0, at = "2026-12-02T07:00:00+01:00"))))
        assertEquals(2, result.biometrics.added)
        assertNull(result.workouts)
        assertTrue("\"metrics\":[\"weight\"]" in fake.requests[0].text)
    }

    @Test
    fun energyOutsideTheWorkoutIsLeftOut() {
        val start = Instant.parse("2026-07-01T10:00:00Z")
        val end = Instant.parse("2026-07-01T11:00:00Z")
        val spans = listOf(
            HealthSyncLogic.EnergySpan(start, start.plusSeconds(1800), 200.0),
            HealthSyncLogic.EnergySpan(end.minusSeconds(600), end.plusSeconds(600), 100.0),
            HealthSyncLogic.EnergySpan(end.plusSeconds(60), end.plusSeconds(120), 30.0),
        )
        assertEquals(250.0, HealthSyncLogic.energyWithin(spans, start, end), 1e-9)
        assertEquals(0.0, HealthSyncLogic.energyWithin(emptyList(), start, end), 0.0)
    }
}
