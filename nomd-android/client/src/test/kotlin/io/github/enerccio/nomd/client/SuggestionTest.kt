package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.EatRequest
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.StockProposal
import io.github.enerccio.nomd.protocol.StockProposalKind
import io.github.enerccio.nomd.protocol.StockState
import io.github.enerccio.nomd.protocol.StockTakeReason
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** What to eat and cook, and the changes of the inventory the user confirms. */
class SuggestionTest {
    private val fake = FakeServer()
    private val client = NomdClient("http://nomd.test:8080", MemoryCredentialStore(Credentials(token = "key")), fake)

    private fun take(item: String) = StockProposal(kind = StockProposalKind.TAKE, item = item, amount = 1.0, reason = StockTakeReason.EATEN, frozen = false, text = "Eaten")

    @Test fun aChangeProposedAgainTakesThePlaceOfTheEarlierOne() {
        val honey = StockProposal(kind = StockProposalKind.ADD, name = "Honey", amount = 2.0, frozen = false, text = "Add: Honey")
        val waiting = listOf(take("a"), honey).adding(listOf(take("b"), honey.copy(name = "honey", amount = 3.0)))
        assertEquals(listOf(1.0, 1.0, 3.0), waiting.map { it.amount })
        assertEquals(listOf("a", "b", null), waiting.map { it.item })
        // two of the same in one answer are two
        assertEquals(2, emptyList<StockProposal>().adding(listOf(honey, honey)).size)
    }

    @Test fun confirmedChangesAreSentWithTheFoodsId() = runBlocking {
        fake.on("POST", "/api/v1/inventory/proposals", body = "[]")
        val bread = FoodSummary(id = "f1", name = "Bread", kind = FoodKind.FOOD, own = true, perUnit = false, portions = emptyList(), hasPhoto = false)
        client.confirm(listOf(StockProposal(kind = StockProposalKind.ADD, food = bread, amount = 1.0, frozen = false, text = "Add: Bread")))
        val sent = Json.parseToJsonElement(fake.requests.last().text).jsonObject.getValue("proposals").jsonArray.single().jsonObject
        assertEquals("f1", sent.getValue("food").jsonPrimitive.content)
        assertEquals("add", sent.getValue("kind").jsonPrimitive.content)
    }

    @Test fun suggestionsAreRead() = runBlocking {
        fake.on("POST", "/api/v1/assistant/eat", body = """{"day":"2026-07-02","state":"unused","ideas":[]}""")
        fake.on("GET", "/api/v1/inventory/cookable", body = """{"state":"food","recipes":[]}""")
        assertEquals(StockState.UNUSED, client.eat(EatRequest("2026-07-02", "warm")).state)
        assertEquals(StockState.FOOD, client.cookable().state)
    }
}
