package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.CookingLeftover
import io.github.enerccio.nomd.protocol.CookingLeftoverInput
import io.github.enerccio.nomd.protocol.CookingLine
import io.github.enerccio.nomd.protocol.CookingPlan
import io.github.enerccio.nomd.protocol.CookingTake
import io.github.enerccio.nomd.protocol.CookingTakeInput
import io.github.enerccio.nomd.protocol.FoodKind
import io.github.enerccio.nomd.protocol.FoodSummary
import io.github.enerccio.nomd.protocol.IngredientHave
import io.github.enerccio.nomd.protocol.StandInInput
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.StockState
import io.github.enerccio.nomd.protocol.StockUnit
import kotlinx.coroutines.runBlocking
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What cooking a recipe takes, corrected by the user. */
class CookingTest {
    private fun lot(id: String, food: String, left: Double, size: Double) = StockItem(
        id = id, food = FoodSummary(id = food, name = food, kind = FoodKind.FOOD, own = true, perUnit = false, portions = emptyList(), hasPhoto = false),
        waiting = false, unit = StockUnit.PACKAGE, left = left, size = size, measure = size * left,
    )

    private fun line(food: String, needed: Double, available: Double, takes: List<CookingTake> = emptyList(), lots: List<StockItem> = emptyList(), spoiled: List<StockItem> = emptyList(), staple: Boolean = false, leftover: CookingLeftover? = null) = CookingLine(
        food = food, name = food, needed = needed, available = available, unit = "g",
        have = if (available >= needed) IngredientHave.HAVE else if (available > 0) IngredientHave.PARTLY else IngredientHave.MISSING,
        lacking = max(0.0, needed - available), staple = staple, last = false, takes = takes, leftover = leftover, lots = lots, maybe = emptyList(), spoiled = spoiled,
    )

    private fun plan(vararg lines: CookingLine, share: Double = 1.0) = CookingPlan(recipe = "r", share = share, lines = lines.toList(), state = StockState.FOOD, portions = emptyList(), cookings = emptyList())

    @Test fun thePlanIsTakenAsItIsAndWhatTheUserCorrects() {
        val rice = line(
            "rice", 150.0, 500.0, listOf(CookingTake("a", 0.5, 100.0, false), CookingTake("b", 0.25, 50.0, false)),
            listOf(lot("a", "rice", 0.5, 200.0), lot("b", "rice", 2.0, 200.0)), listOf(lot("c", "rice", 1.0, 200.0)),
        )
        var draft = CookingDraft(plan(rice))
        assertEquals(listOf(100.0, 50.0, null), draft.rows.map { it.value })
        assertNull(draft.note(0))
        val sent = draft.input("k", 1.0, null, true)
        assertEquals(listOf(CookingTakeInput("a", 0.5), CookingTakeInput("b", 0.25)), sent.takes)
        assertEquals(true, sent.store)

        draft = draft.with(draft.rows[0], null).with(draft.rows[1], 1000.0).with(draft.rows[2], 50.0)
        assertEquals(listOf(CookingTakeInput("b", 2.0), CookingTakeInput("c", 0.25)), draft.input("k", 1.0, null, false).takes)
        val nothing = draft.rows.fold(draft) { it, row -> it.with(row, null) }
        assertEquals(CookingDraft.Note.NOTHING, nothing.note(0))
        assertEquals(emptyList(), nothing.input("k", 1.0, null, false).takes)
        assertEquals(CookingDraft.Note.LAST, draft.rows.fold(draft) { it, row -> it.with(row, 400.0) }.note(0))
    }

    @Test fun aFoodPickedForWhatIsMissingStaysWhenTheAmountChanges() {
        var draft = CookingDraft(plan(line("salt", 5.0, 0.0, staple = true), line("butter", 100.0, 0.0)))
        assertEquals(CookingDraft.Note.STAPLE, draft.note(0))
        val margarine = lot("m", "margarine", 1.0, 250.0)
        draft = draft.picking(margarine, 1).picking(margarine, 1)
        assertEquals(listOf<Double?>(100.0), draft.rows(1).map { it.value })
        draft = draft.remembering(draft.rows(1).single(), true).updated(plan(line("butter", 50.0, 0.0), share = 0.5))
        assertEquals(listOf<Double?>(50.0), draft.rows.map { it.value })
        assertTrue(draft.remembers(draft.rows.single()))
        val sent = draft.input("k", 0.5, null, false)
        assertEquals(listOf(CookingTakeInput("m", 0.2)), sent.takes)
        assertEquals(listOf(StandInInput("butter", "margarine")), sent.standIns)
    }

    @Test fun aStoredRecipeIsTakenInGrams() {
        val draft = CookingDraft(plan(line("broth", 200.0, 400.0, leftover = CookingLeftover("s", 200.0))))
        assertNull(draft.note(0))
        assertEquals(listOf(CookingLeftoverInput("s", 200.0)), draft.input("k", 1.0, null, false).leftovers)
    }

    @Test fun thePlanIsAskedForAnAmountOfAPortion() = runBlocking {
        val fake = FakeServer()
        val client = NomdClient("http://nomd.test:8080", MemoryCredentialStore(Credentials(token = "key")), fake)
        fake.on("GET", "/api/v1/foods/r/cooking", body = """{"recipe":"r","share":0.5,"lines":[],"state":"food","portions":[],"cookings":[]}""")
        assertEquals(0.5, client.cookingPlan("r", 2.0, "bowl").share)
        assertTrue(fake.requests.last().url.toString().endsWith("/cooking?amount=2.0&portion=bowl"))
    }
}
