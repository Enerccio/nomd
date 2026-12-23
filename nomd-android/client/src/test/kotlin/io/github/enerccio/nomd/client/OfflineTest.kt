package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.DayChange
import io.github.enerccio.nomd.protocol.EntryChange
import io.github.enerccio.nomd.protocol.EntryInput
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.MealSkip
import io.github.enerccio.nomd.protocol.NomdJson
import io.github.enerccio.nomd.protocol.Portion
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Working without a connection: the days read before, the changes kept and sent later in their order. */
class OfflineTest {
    private val day = "2026-12-10"
    private val dayJson = """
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
    """
    private val banana = FoodSummary(id = "f3", name = "Banana", kind = FoodKind.FOOD, own = true, perUnit = false, energy = 89.0, protein = 1.1,
        carbs = 23.0, fat = 0.3, portions = listOf(Portion(key = "medium", name = "medium", grams = 118.0)), hasPhoto = false)
    private val folder: File = Files.createTempDirectory("nomd-offline").toFile()

    @AfterTest fun removeFolder() {
        folder.deleteRecursively()
    }

    private fun client(fake: FakeServer, offlineFolder: File? = folder) = NomdClient(
        "http://nomd.test:8080/", MemoryCredentialStore(Credentials(token = "key")), fake, offlineFolder = offlineFolder,
        now = { Instant.parse("2026-12-10T12:00:00Z") }, zone = { ZoneOffset.UTC },
    )

    private suspend fun queued(work: suspend () -> Unit) = assertFailsWith<OfflineQueued> { work() }

    @Test fun anEntryLoggedOfflineIsOnTheDayAndSentWhenTheServerIsBack() = runBlocking {
        val fake = FakeServer()
        fake.on("GET", "/api/v1/days/$day", body = dayJson)
        val client = client(fake)
        client.day(day)

        fake.down(ConnectionError.Kind.UNDELIVERED)
        queued { client.addEntry(day, EntryInput(food = "f3", amount = 1.0, portion = "medium", mealGroup = "breakfast"), banana) }
        queued { client.changeDay(day, DayChange(waterAdd = 250.0)) }
        queued { client.eatEntry("e2") }
        queued { client.takeStack(day, "s1", true) }
        assertTrue(client.status.value.offline)
        assertEquals(4, client.status.value.pending.size)

        val shown = client.day(day)
        val added = assertNotNull(shown.entries.firstOrNull { it.food.id == "f3" })
        assertTrue(PendingChange.isPending(added.id))
        assertEquals(118.0, added.grams)
        assertEquals(105.02, added.energy!!, 0.01)
        assertEquals("1 × medium", added.unitLabel)
        assertEquals(385.02, shown.totals.first { it.code == "energy" }.value, 0.01)
        assertEquals(1720 - 105.02, shown.budget.left!!, 0.01)
        assertEquals(750.0, shown.water.amount)
        assertNull(shown.entries.first { it.id == "e2" }.planned)
        assertTrue(shown.stacks[0].taken)

        // back: the next call sends the changes first, in their order
        fake.down(null)
        fake.on("POST", "/api/v1/days/$day/entries", body = "{}")
        fake.on("PUT", "/api/v1/days/$day", body = "{}")
        fake.on("POST", "/api/v1/entries/e2/eaten", body = "{}")
        fake.on("PUT", "/api/v1/days/$day/stacks/s1", body = "{}")
        client.day(day)
        val sent = fake.requests.takeLast(5)
        assertEquals(listOf("POST /api/v1/days/$day/entries", "PUT /api/v1/days/$day", "POST /api/v1/entries/e2/eaten",
            "PUT /api/v1/days/$day/stacks/s1", "GET /api/v1/days/$day"), sent.map { it.method + " " + it.path })
        val body = NomdJson.decodeFromString(EntryInput.serializer(), sent.first().text)
        assertEquals("f3" to "medium", body.food to body.portion)
        assertEquals(OfflineStatus(), client.status.value)
    }

    @Test fun anEntryStillWaitingTakesItsChangesAndCanBeDropped() = runBlocking {
        val fake = FakeServer()
        fake.on("GET", "/api/v1/days/$day", body = dayJson)
        val client = client(fake)
        client.day(day)
        fake.down(ConnectionError.Kind.UNDELIVERED)
        queued { client.addEntry(day, EntryInput(food = "f3", amount = 100.0, mealGroup = "snacks", planned = true), banana) }
        val id = client.status.value.pending.first().id
        queued { client.changeEntry(id, EntryChange(amount = 150.0)) }
        queued { client.eatEntry(id) }
        assertEquals(1, client.status.value.pending.size)
        val entry = client.day(day).entries.first { it.id == id }
        assertEquals(150.0, entry.amount)
        assertEquals(150.0, entry.grams)
        assertNull(entry.planned)
        assertEquals("12:00", entry.time)
        assertEquals(133.5, entry.energy!!, 0.01)

        // a change of an entry the server has: amount scaled from its own values
        queued { client.changeEntry("e1", EntryChange(amount = 100.0)) }
        val changed = client.day(day).entries.first { it.id == "e1" }
        assertEquals(380.0 to 100.0, changed.energy to changed.grams)

        client.removeEntry(id)
        queued { client.removeEntry("e1") }
        assertEquals(listOf("e2"), client.day(day).entries.map { it.id })
        assertEquals(listOf(PendingChange.Kind.CHANGE_ENTRY, PendingChange.Kind.REMOVE_ENTRY), client.status.value.pending.map { it.kind })
    }

    @Test fun aMealSkippedOfflineIsMarkedOnTheDay() = runBlocking {
        val fake = FakeServer()
        fake.on("GET", "/api/v1/days/$day", body = dayJson)
        val client = client(fake)
        client.day(day)
        fake.down(ConnectionError.Kind.UNDELIVERED)
        for ((group, state) in listOf("breakfast" to "planned", "snacks" to "planned", "breakfast" to "skipped", "snacks" to "none")) {
            queued { client.changeDay(day, DayChange(skipMeal = MealSkip(group, state))) }
        }
        assertEquals(listOf(MealSkip("breakfast", "skipped")), client.day(day).skippedMeals)
    }

    @Test fun aChangeTheServerRefusesIsDroppedAndTold() = runBlocking {
        val fake = FakeServer()
        val client = client(fake)
        fake.down(ConnectionError.Kind.UNDELIVERED)
        queued { client.changeDay(day, DayChange(waterAdd = 250.0)) }
        queued { client.changeDay(day, DayChange(note = "late dinner")) }
        fake.down(null)
        fake.on("PUT", "/api/v1/days/$day", 400, """{"error":"The day is finished"}""")
        fake.on("PUT", "/api/v1/days/$day", body = "{}")
        client.sendWaiting()
        assertTrue(client.status.value.pending.isEmpty())
        assertEquals(listOf("The day is finished"), client.takeRefused().map { it.message })
        assertTrue(client.takeRefused().isEmpty())
    }

    @Test fun aChangeThatMayHaveReachedTheServerIsNotKept() = runBlocking {
        val fake = FakeServer()
        val client = client(fake)
        fake.down(ConnectionError.Kind.TIMED_OUT)
        assertFailsWith<ConnectionError> { client.changeDay(day, DayChange(waterAdd = 250.0)) }
        assertTrue(client.status.value.pending.isEmpty())
    }

    @Test fun aDayNeverReadIsEmptyInTheFrameOfTheLastOneAndTheCopyEndsWithTheLogin() = runBlocking {
        val fake = FakeServer()
        fake.on("GET", "/api/v1/days/$day", body = dayJson)
        fake.on("GET", "/api/v1/foods", body = """[{"id":"f1","name":"Oats","kind":"food","own":true,"perUnit":false,"portions":[],"hasPhoto":false}]""")
        val client = client(fake)
        client.day(day)
        client.ownFoods()
        fake.down(ConnectionError.Kind.UNDELIVERED)
        val tomorrow = client.day("2026-12-11")
        assertEquals("2026-12-11", tomorrow.day)
        assertTrue(tomorrow.entries.isEmpty())
        assertEquals(0.0, tomorrow.water.amount)
        assertEquals(2000.0, tomorrow.budget.left)
        assertEquals(listOf("breakfast", "snacks"), tomorrow.mealGroups.map { it.key })
        assertEquals(listOf("Oats"), client.ownFoods().map { it.name })

        // a new client on the same folder finds the changes waiting
        queued { client.changeDay(day, DayChange(waterAdd = 250.0)) }
        assertEquals(1, client(fake).status.value.pending.size)

        client.signOut()
        assertTrue(client.status.value.pending.isEmpty())
        assertFailsWith<ConnectionError> { client.ownFoods() }
        Unit
    }

    @Test fun noFolderNoOfflineWork() = runBlocking<Unit> {
        val fake = FakeServer()
        val client = client(fake, null)
        fake.down(ConnectionError.Kind.UNDELIVERED)
        assertFailsWith<ConnectionError> { client.changeDay(day, DayChange(waterAdd = 250.0)) }
    }
}
