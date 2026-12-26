package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.PlannerChoice
import io.github.enerccio.nomd.protocol.PlannerConfirm
import io.github.enerccio.nomd.protocol.PlannerDishChange
import io.github.enerccio.nomd.protocol.PlannerQuestion
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The conversations with the cooking planner. */
class PlannerTest {
    private val fake = FakeServer()
    private val client = NomdClient("http://nomd.test:8080", MemoryCredentialStore(Credentials(token = "key")), fake)
    private val path = "/api/v1/assistant/planner"

    private fun chat(working: Boolean = false, dish: String = "") =
        """{"id":"c1","title":"Goulash","working":$working,"unanswered":$working,"messages":[{"role":"user","text":"Goulash","photos":0,"at":"2026-07-02T10:00:00Z"}],"questions":[],"dishes":[$dish]}"""

    private fun dish(state: String) =
        """{"number":1,"state":"$state","name":"Goulash","origin":"web","source":"https://example.org/goulash","asItIs":false,"portions":4,"items":[],"standIns":[],"unknown":[]}"""

    @Test fun answersToSeveralQuestionsGoTogether() {
        val page = PlannerChoice("Beef goulash", url = "https://example.org/goulash")
        val four = PlannerChoice("4")
        val questions = listOf(PlannerQuestion("Which recipe?", listOf(page), false), PlannerQuestion("For how many?", listOf(PlannerChoice("2"), four), false))
        assertEquals("", questions.answers(listOf(emptySet(), emptySet())))
        assertEquals("Which recipe? Beef goulash (https://example.org/goulash)\n\nFor how many? 4", questions.answers(listOf(setOf(page), setOf(four))))
        assertEquals("For how many? 4", questions.answers(listOf(emptySet(), setOf(four))))
        assertEquals("4", questions.drop(1).answers(listOf(setOf(four))))
    }

    @Test fun aConversationIsBegunReadAndItsDishConfirmed() = runBlocking {
        fake.on("POST", path, body = chat(working = true))
        fake.on("GET", "$path/c1", body = chat(dish = dish("proposed")))
        fake.on("PUT", "$path/c1/dishes/1", body = chat(dish = dish("proposed")))
        fake.on("POST", "$path/c1/dishes/1/confirm", body = chat(dish = dish("confirmed")))
        val begun = client.beginPlanner("c1", "Goulash")
        assertEquals("c1", Json.parseToJsonElement(fake.requests.last().text).jsonObject.getValue("id").jsonPrimitive.content)
        assertTrue(begun.working && begun.isOpen && begun.hasSaid("Goulash "))
        assertFalse(begun.hasSaid("Soup"))
        assertTrue(client.plannerChat("c1").isOpen)
        client.changeDish("c1", 1, PlannerDishChange(portions = 6.0))
        assertFalse(client.confirmDish("c1", 1, PlannerConfirm(plan = true, shopping = false)).isOpen)
        assertEquals("false", Json.parseToJsonElement(fake.requests.last().text).jsonObject.getValue("shopping").jsonPrimitive.content)
    }
}
