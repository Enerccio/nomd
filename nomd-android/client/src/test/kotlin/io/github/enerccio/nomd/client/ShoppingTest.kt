package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.Inventory
import io.github.enerccio.nomd.protocol.ProductPhoto
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.StockSettings
import io.github.enerccio.nomd.protocol.StockUnit
import io.github.enerccio.nomd.protocol.StoragePlace
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The basket of a shopping trip on the phone: what is scanned is kept, sent in its order and survives the app's end. */
class ShoppingTest {
    private val scanPath = "/api/v1/shopping/trips/open/scan"
    private val fake = FakeServer()
    private val folder: File = Files.createTempDirectory("nomd-basket").toFile()
    private var keys = 0

    private fun basket(): ShoppingBasket {
        val store = MemoryCredentialStore()
        store.save(Credentials(token = "key"))
        return ShoppingBasket(NomdClient("http://nomd.test:8080", store, fake), folder, { "k${++keys}" })
    }

    private fun item(id: String, name: String? = null, barcode: String? = null, left: Double = 1.0, unit: String = "package"): String {
        val food = name?.let { """"food":{"id":"f-$it","name":"$it","kind":"food","own":true,"perUnit":false,"portions":[],"hasPhoto":false},""" }.orEmpty()
        val code = barcode?.let { """"barcode":"$it",""" }.orEmpty()
        return """{$food$code"id":"$id","waiting":false,"unit":"$unit","left":$left}"""
    }

    private fun answer(lookup: String, item: String, more: Boolean = false) = """{"lookup":"$lookup","more":$more,"item":$item}"""

    private val HttpRequest.json: JsonObject get() = Json.parseToJsonElement(text).jsonObject
    private val HttpRequest.key: String get() = json.getValue("key").jsonPrimitive.content
    private val HttpRequest.last: String get() = path.substringAfterLast('/')

    @Test fun aScanIsShownAtOnceAndAnsweredByTheServer() = runBlocking {
        fake.on("POST", scanPath, 200, answer("found", item("i1", "Oat flakes", "4006381333931")))
        fake.on("POST", scanPath, 200, answer("found", item("i1", "Oat flakes", "4006381333931", 2.0), true))
        fake.on("POST", "/api/v1/shopping/scans/k1/count", 200, item("i1", "Oat flakes", "4006381333931", 1.0))
        val basket = basket()
        basket.scan("4006381333931")
        assertEquals(BasketLine.State.SENDING, basket.status.value.lines[0].state)
        basket.scan("4006381333931")
        assertEquals(listOf(2.0), basket.status.value.lines.map { it.amount })
        basket.send()
        assertEquals("Oat flakes", basket.status.value.lines[0].name)
        assertEquals(BasketLine.State.KNOWN, basket.status.value.lines[0].state)
        assertEquals(2, basket.status.value.count)
        assertEquals(0, basket.status.value.waiting)
        assertEquals(listOf("k1", "k2"), fake.requests.map { it.key })
        basket.count("k1", -1.0)
        basket.send()
        assertEquals(1, basket.status.value.count)
        assertEquals(-1.0, fake.requests[2].json.getValue("amount").jsonPrimitive.double)
    }

    @Test fun scansAndPhotosWithoutAConnectionAreSentAfterTheAppWasClosed() = runBlocking {
        fake.down(ConnectionError.Kind.UNDELIVERED)
        var basket = basket()
        val line = basket.scan("2000000000015")
        basket.photo(line.id, ProductPhoto.FRONT, Bytes(byteArrayOf(1, 2, 3)))
        basket.photo(line.id, ProductPhoto.DATE, Bytes(byteArrayOf(4)))
        basket.loose(name = "Lemons")
        basket.send()
        assertTrue(basket.status.value.offline)
        assertEquals(4, basket.status.value.waiting)

        basket = basket()
        assertEquals(listOf("Lemons", null), basket.status.value.lines.map { it.name })
        assertEquals(listOf(ProductPhoto.FRONT, ProductPhoto.DATE), basket.status.value.lines[1].photos)
        fake.down(null)
        fake.on("POST", scanPath, 200, answer("not_found", item("i1", barcode = "2000000")))
        fake.on("PUT", "/api/v1/shopping/scans/k1/photos/front", 200, item("i1", barcode = "2000000"))
        fake.on("PUT", "/api/v1/shopping/scans/k1/photos/date", 200, item("i1", barcode = "2000000"))
        fake.on("POST", scanPath, 200, answer("found", item("i2")))
        basket.send()
        assertEquals(0, basket.status.value.waiting)
        assertFalse(basket.status.value.offline)
        assertEquals(listOf<String?>("i2", "i1"), basket.status.value.lines.map { it.item })
        assertTrue(basket.status.value.lines[1].wantsPhotos)
        assertEquals(listOf("scan", "front", "date", "scan"), fake.requests.map { it.last })
        assertEquals(listOf("basket.json"), folder.list()?.toList())
    }

    @Test fun theBasketIsKeptAlsoAfterItsFolderWasCleared() = runBlocking {
        val basket = basket()
        basket.scan("4006381333931")
        basket.clear()
        val line = basket.scan("4006381333948")
        basket.photo(line.id, ProductPhoto.FRONT, Bytes(byteArrayOf(1)))
        val again = basket().status.value
        assertEquals(listOf<String?>("4006381333948"), again.lines.map { it.barcode })
        assertEquals(listOf(ProductPhoto.FRONT), again.lines[0].photos)
        assertEquals(2, again.waiting)
    }

    @Test fun aLostAnswerIsAskedForAgainWithTheSameKey() = runBlocking {
        fake.drop(ConnectionError.Kind.LOST)
        fake.on("POST", scanPath, 200, answer("found", item("i1", "Rice")))
        val basket = basket()
        basket.scan("4006381333931")
        basket.send()
        assertEquals(1, basket.status.value.waiting)
        basket.send()
        assertEquals(0, basket.status.value.waiting)
        assertEquals(listOf("k1", "k1"), fake.requests.map { it.key })
    }

    @Test fun weighedGoodsOfOneCodeAreOneLine() = runBlocking {
        fake.on("POST", scanPath, 200, answer("not_found", item("i1", barcode = "2812345", left = 250.0, unit = "grams")))
        fake.on("POST", scanPath, 200, answer("not_found", item("i1", barcode = "2812345", left = 600.0, unit = "grams"), true))
        val basket = basket()
        basket.scan("2812345002504")
        basket.scan("2812345003501")
        basket.send()
        assertEquals(listOf(600.0), basket.status.value.lines.map { it.amount })
        assertEquals(1, basket.status.value.count)
    }

    @Test fun doneEmptiesTheBasketAndTheServersTripIsShown() = runBlocking {
        fake.on("GET", "/api/v1/shopping/trips/open", 200, """{"id":"t1","open":true,"items":[${item("i7", "Milk", left = 2.0)},${item("i8", barcode = "4006381333948")}]}""")
        fake.on("POST", "/api/v1/shopping/trips/open/done", 200, """{"id":"t1","open":false,"items":[]}""")
        val basket = basket()
        basket.refresh()
        assertTrue(basket.status.value.open)
        assertEquals(listOf("Milk", null), basket.status.value.lines.map { it.name })
        assertEquals(listOf(BasketLine.State.KNOWN, BasketLine.State.UNKNOWN), basket.status.value.lines.map { it.state })
        basket.done()
        assertTrue(basket.status.value.lines.isEmpty())
        assertFalse(basket.status.value.open)
        basket.send()
        assertEquals(0, basket.status.value.waiting)
        assertEquals(listOf("open", "list", "done"), fake.requests.map { it.last })
    }

    private val listPath = "/api/v1/shopping/list"

    private fun row(id: String, name: String, ticked: Boolean = false, barcode: String? = null, notFood: Boolean = false) =
        """{"id":"$id","name":"$name","unit":"package","amount":2,"origin":"hand","own":false,"notFood":$notFood,"ticked":$ticked,"plans":[],"barcodes":[${barcode?.let { "\"$it\"" }.orEmpty()}]}"""

    private fun list(vararg rows: String) = """{"items":[${rows.joinToString(",")}],"offers":[],"plans":[]}"""

    @Test fun rowsTickedWithoutAConnectionAreSentInTheirOrderAfterTheAppWasClosed() = runBlocking {
        fake.on("GET", listPath, 200, list(row("r1", "Rice", barcode = "4006381333931"), row("r2", "Lemons"), row("r3", "Candles", notFood = true)))
        val done = list(row("r1", "Rice", true), row("r2", "Lemons", true), row("r3", "Candles"))
        fake.on("GET", listPath, 200, done)
        var basket = basket()
        basket.refresh()
        assertEquals(listOf("Rice", "Lemons", "Candles"), basket.status.value.toBuy.map { it.name })
        fake.down(ConnectionError.Kind.UNDELIVERED)
        val before = fake.requests.size
        val (_, lemons, candles) = basket.status.value.toBuy
        basket.tick(candles)
        assertFalse(basket.status.value.open)
        basket.tick(lemons)
        assertTrue(basket.status.value.open)
        // a scan ticks its row at once too
        basket.scan("4006381333931")
        assertTrue(basket.status.value.toBuy.isEmpty())
        basket.untick(candles)
        basket.send()
        assertEquals(4, basket.status.value.waiting)

        basket = basket()
        assertEquals(listOf("Rice", "Lemons"), basket.status.value.ticked.map { it.name })
        fake.down(null)
        // the first answer is lost: the tick is sent again with its key
        fake.drop(ConnectionError.Kind.LOST)
        fake.on("POST", "$listPath/r3/tick", 200, list(row("r1", "Rice"), row("r2", "Lemons"), row("r3", "Candles", true)))
        fake.on("POST", "$listPath/r2/tick", 200, list(row("r1", "Rice", barcode = "4006381333931"), row("r2", "Lemons", true), row("r3", "Candles", true)))
        fake.on("POST", scanPath, 200, answer("found", item("i1", "Rice", "4006381333931")))
        fake.on("POST", "$listPath/r3/tick", 200, done)
        fake.on("GET", "/api/v1/shopping/trips/open", 200, """{"id":"t1","open":true,"items":[${item("i1", "Rice", "4006381333931")},${item("i2", "Lemons")}]}""")
        basket.send()
        basket.send()
        assertEquals(0, basket.status.value.waiting)
        val sent = fake.requests.drop(before).filter { it.method == "POST" }
        assertEquals(listOf("k1", "k1", "k2", "k3", "k4"), sent.map { it.key })
        assertEquals("k1", sent.last().json.getValue("of").jsonPrimitive.content)
        assertEquals("Lemons", sent[2].json.getValue("name").jsonPrimitive.content)
        assertEquals(listOf("Candles"), basket.status.value.toBuy.map { it.name })
        // the loose goods ticked are in the basket
        assertEquals(setOf("Rice", "Lemons"), basket.status.value.lines.mapNotNull { it.name }.toSet())
    }

    @Test fun aRowIsAnotherBrandInTheBasketAndDoneTakesWhatIsTickedOffTheList() = runBlocking {
        fake.on("GET", listPath, 200, list(row("r1", "Rice"), row("r2", "Oil")))
        fake.on("POST", scanPath, 200, answer("found", item("i1", "Basmati rice", "4006381333931")))
        fake.on("POST", "$listPath/r1/tick", 200, list(row("r1", "Rice", true), row("r2", "Oil")))
        fake.on("POST", "/api/v1/shopping/trips/open/done", 200, """{"id":"t1","open":false,"items":[]}""")
        val basket = basket()
        basket.refresh()
        val line = basket.scan("4006381333931")
        basket.tick(basket.status.value.toBuy[0], line, remember = true)
        assertEquals(listOf("Oil"), basket.status.value.toBuy.map { it.name })
        basket.done()
        assertEquals(listOf("Oil"), basket.status.value.list?.items?.map { it.name })
        basket.send()
        val tick = fake.requests.first { it.last == "tick" }.json
        assertEquals(line.id, tick.getValue("scan").jsonPrimitive.content)
        assertEquals("true", tick.getValue("remember").jsonPrimitive.content)
        assertEquals(listOf("scan", "tick", "done"), fake.requests.filter { it.method == "POST" }.map { it.last })
    }

    @Test fun aRefusedCallDoesNotStopTheOthers() = runBlocking {
        fake.on("POST", scanPath, 200, answer("not_found", item("i1", barcode = "4006381333931")))
        fake.on("PUT", "/api/v1/shopping/scans/k1/photos/front", 400, """{"error":"Not a picture"}""")
        fake.on("POST", scanPath, 200, answer("found", item("i2", "Lemons")))
        val basket = basket()
        basket.scan("4006381333931")
        basket.photo("k1", ProductPhoto.FRONT, Bytes(byteArrayOf(1)))
        basket.loose(name = "Lemons")
        basket.send()
        assertEquals(0, basket.status.value.waiting)
        assertEquals(2, basket.status.value.lines.size)
    }

    @Test fun aShopsOwnCodeIsOfTheGoodsItsFirstDigitsName() {
        val line = BasketLine("a", barcode = "2966666", state = BasketLine.State.UNKNOWN)
        assertTrue(line.isOf("2966666001233"))
        assertFalse(line.isOf("2955555001238"))
        assertTrue(line.copy(barcode = "5901234123457").isOf("5901234123457"))
        assertFalse(line.copy(barcode = "5901234123457").isOf("5901234999999"))
        assertFalse(line.copy(barcode = null).isOf("5901234123457"))
    }

    // ---- reminders

    private fun food(name: String, until: String? = null, waiting: Boolean = false, cold: StoragePlace? = null, added: String? = null, left: Double = 1.0) =
        StockItem(id = name, name = name, waiting = waiting, unit = StockUnit.PACKAGE, left = left, until = until, addedAt = added, coldPlace = cold)

    private fun inventory(vararg items: StockItem) = Inventory("2026-12-10", StockSettings(warnDays = 3), emptyList(), items.toList(), emptyList())

    @Test fun foodIsRemindedWhenItsWarningBeginsAndOnItsLastDay() {
        val plan = StockReminders.plan(inventory(
            food("Yogurt", "2026-12-15"), food("Ham", "2026-12-15"), food("Milk", "2026-12-11"), food("Old", "2026-12-01"),
            food("Eaten", "2026-12-15", left = 0.0), food("Rice"),
        ), Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC)
        assertEquals(listOf("stock-2026-12-11", "stock-2026-12-12", "stock-2026-12-15"), plan.map { it.id })
        assertEquals(listOf(listOf("Milk"), listOf("Yogurt", "Ham"), listOf("Yogurt", "Ham")), plan.map { it.names })
        assertEquals(Instant.parse("2026-12-11T09:00:00Z"), plan[0].at)
    }

    @Test fun chilledFoodStillWaitingIsRemindedAfterTwoHours() {
        val waiting = inventory(
            food("Fish", waiting = true, cold = StoragePlace.FRIDGE, added = "2026-12-10T12:30:00+01:00"),
            food("Peas", waiting = true, cold = StoragePlace.FREEZER, added = "2026-12-10T12:45:00+01:00"),
            food("Rice", waiting = true, added = "2026-12-10T10:00:00+01:00"),
        )
        val now = Instant.parse("2026-12-10T12:00:00Z")
        assertEquals(listOf(StockReminder("stock-cold", StockReminder.Kind.COLD, Instant.parse("2026-12-10T13:30:00Z"), listOf("Fish", "Peas"))),
            StockReminders.plan(waiting, now, ZoneOffset.UTC))
        assertTrue(StockReminders.plan(waiting, now.plusSeconds(7200), ZoneOffset.UTC).isEmpty())
    }
}
