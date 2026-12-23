package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.ChatMessage
import io.github.enerccio.nomd.protocol.ChatRequest
import io.github.enerccio.nomd.protocol.LogRequest
import io.github.enerccio.nomd.protocol.NomdJson
import io.github.enerccio.nomd.protocol.ShareAccept
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class NomdClientTest {
    private val server = "http://nomd.test:8080/"
    private val tokens = """{"access_token":"a1","token_type":"Bearer","expires_in":3600,"refresh_token":"r1"}"""
    private val profile = """{"computeTdee":true,"exerciseNotBudgeted":false,"automaticCalories":false,"targetUnreachable":false,"automaticPossible":true,"exerciseAdds":true,"equations":[]}"""

    private fun client(fake: FakeServer, store: CredentialStore = MemoryCredentialStore(Credentials(token = "k"))) = NomdClient(server, store, fake)

    @Test fun aPasswordLoginKeepsTheTokensAndCallsCarryThem() = runBlocking {
        val fake = FakeServer()
        val store = MemoryCredentialStore()
        fake.on("POST", "/oauth/token", body = tokens)
        fake.on("GET", "/api/v1/foods/search", body = """[{"id":"f1","name":"Apple","kind":"food","own":false,"perUnit":false,"portions":[],"hasPhoto":false}]""")
        val client = client(fake, store)
        client.logIn("anna", "secret word")
        assertEquals("a1", store.load().accessToken)
        assertEquals("r1", store.load().refreshToken)
        val form = fake.requests[0].form
        assertEquals("password", form["grant_type"])
        assertEquals("anna", form["username"])
        assertEquals("secret word", form["password"])
        assertEquals("nomd-android", form["client_id"])
        assertEquals("Apple", client.search("green apple", limit = 5).first().name)
        assertEquals("Bearer a1", fake.requests[1].headers["Authorization"])
        assertEquals("http://nomd.test:8080/api/v1/foods/search?limit=5&q=green%20apple", fake.requests[1].url)
    }

    @Test fun aWrongPasswordIsTheServersWords() = runBlocking<Unit> {
        val fake = FakeServer()
        fake.on("POST", "/oauth/token", 400, """{"error":"invalid_grant","error_description":"Wrong login or password"}""")
        val error = assertFailsWith<ServerError> { client(fake, MemoryCredentialStore()).logIn("anna", "no") }
        assertEquals(ServerError(400, "invalid_grant", "Wrong login or password"), error)
    }

    @Test fun aPairingOfferLogsInWithoutWaiting() = runBlocking {
        val fake = FakeServer()
        val store = MemoryCredentialStore()
        fake.on("POST", "/oauth/device_authorization",
            body = """{"device_code":"d1","user_code":"AB-CD","verification_uri":"v","verification_uri_complete":"v","expires_in":600,"interval":5}""")
        fake.on("POST", "/oauth/token", body = tokens)
        val link = assertNotNull(PairingLink.of("nomd://pair?server=http%3A%2F%2Fnomd.test%3A8080&offer=xyz"))
        assertEquals("http://nomd.test:8080", link.server)
        client(fake, store).pair(link.offer)
        assertEquals("xyz", fake.requests[0].form["pairing_offer"])
        assertEquals("d1", fake.requests[1].form["device_code"])
        assertEquals("a1", store.load().accessToken)
    }

    @Test fun pairingLinksOfOtherAppsAreNotOnes() {
        assertNull(PairingLink.of("joi://pair?server=x&offer=y"))
        assertNull(PairingLink.of("nomd://pair?server=x"))
        assertNull(PairingLink.of("not a link"))
        assertEquals(PairingLink(null, "y"), PairingLink.of("nomd://pair?server=-&offer=y"))
        assertEquals("http://192.168.1.5:8080", PairingLink.of("nomd://pair?server=192.168.1.5:8080&offer=y")?.server)
    }

    @Test fun anEndedTokenIsRefreshedOnceAndTheCallMadeAgain() = runBlocking {
        val fake = FakeServer()
        val store = MemoryCredentialStore(Credentials(accessToken = "old", refreshToken = "r0", accessExpires = System.currentTimeMillis() + 3_600_000))
        fake.on("GET", "/api/v1/profile", 401, """{"error":"no"}""")
        fake.on("GET", "/api/v1/profile", body = profile)
        fake.on("POST", "/oauth/token", body = tokens)
        assertTrue(client(fake, store).profile().computeTdee)
        assertEquals(listOf("/api/v1/profile", "/oauth/token", "/api/v1/profile"), fake.requests.map { it.path })
        assertEquals("Bearer a1", fake.requests[2].headers["Authorization"])
    }

    @Test fun callsAtOnceShareOneRefresh() = runBlocking {
        val fake = FakeServer()
        val store = MemoryCredentialStore(Credentials(accessToken = "old", refreshToken = "r0", accessExpires = 1))
        fake.on("GET", "/api/v1/profile", body = profile)
        fake.on("POST", "/oauth/token", body = tokens)
        val client = client(fake, store)
        (1..5).map { async { client.profile() } }.awaitAll()
        assertEquals(1, fake.requests.count { it.path == "/oauth/token" })
        assertTrue(fake.requests.filter { it.path == "/api/v1/profile" }.all { it.headers["Authorization"] == "Bearer a1" })
    }

    @Test fun aRefusedRefreshEndsTheLogin() = runBlocking {
        val fake = FakeServer()
        val store = MemoryCredentialStore(Credentials(accessToken = "old", refreshToken = "r0", accessExpires = 1))
        fake.on("POST", "/oauth/token", 400, """{"error":"invalid_grant"}""")
        val client = client(fake, store)
        assertFailsWith<ServerError> { client.profile() }
        assertEquals(false, client.signedIn)
    }

    @Test fun anErrorOfTheApiCarriesItsMessageAndAMissingPhotoIsNull() = runBlocking {
        val fake = FakeServer()
        fake.on("POST", "/api/v1/assistant/log", 409, """{"error":"No language model is set up"}""")
        val client = client(fake)
        val error = assertFailsWith<ServerError> { client.assistantLog(LogRequest("2026-12-04", messages = listOf(ChatMessage("user", "an apple")))) }
        assertEquals(ServerError(409, "http_409", "No language model is set up"), error)
        assertNull(client.foodPhoto("f1"))
        assertEquals(NomdClient.ASSISTANT_TIMEOUT, fake.requests[0].timeoutSeconds)
        assertEquals("2026-12-04", NomdJson.parseToJsonElement(fake.requests[0].text).jsonObject["day"]?.jsonPrimitive?.content)
    }

    @Test fun aTurnWhoseConnectionWasLostIsSentAgainWithItsKey() = runBlocking {
        val fake = FakeServer()
        fake.on("POST", "/api/v1/assistant/chat", body = """{"text":"Fine."}""")
        val client = client(fake)
        client.turnRetryDelay = 1.milliseconds
        val request = ChatRequest("2026-12-04", listOf(ChatMessage("user", "ok?")))
        fake.drop(ConnectionError.Kind.LOST, ConnectionError.Kind.UNDELIVERED)
        assertEquals("Fine.", client.assistantChat(request).text)
        val turns = fake.requests.map { it.query["turn"] }
        assertEquals(3, turns.size)
        assertNotNull(turns[0])
        assertTrue(turns.all { it == turns[0] })
        fake.requests.forEach { assertContentEquals(fake.requests[0].body, it.body) }

        // a turn that ran out of time is not sent again, and a new turn has a new key
        fake.drop(ConnectionError.Kind.TIMED_OUT)
        assertFailsWith<ConnectionError> { client.assistantChat(request) }
        assertEquals(4, fake.requests.size)
        assertNotEquals(turns[0], fake.requests[3].query["turn"])
    }

    @Test fun anOfferIsLookedAtAndAccepted() = runBlocking {
        val fake = FakeServer()
        val share = """{"id":"s1","kind":"recipe","status":"pending","name":"Soup","person":{"login":"anna","name":"Anna"},"update":false}"""
        fake.on("GET", "/api/v1/shares", body = """{"received":[$share],"sent":[],"people":[{"login":"anna","name":"Anna"}]}""")
        fake.on("GET", "/api/v1/shares/s1", body = """{"share":$share,"perUnit":false,"nutrients":[],"parts":[{"name":"Leek","amount":200,"perUnit":false,"copied":true}],"copied":1}""")
        fake.on("POST", "/api/v1/shares/s1/accept", body = """{"food":"f9"}""")
        val client = client(fake, MemoryCredentialStore()).apply { useKey("k") }
        assertEquals("Anna", client.shares().received.first().person.name)
        val look = client.lookAtShare("s1")
        assertTrue(look.parts.first().copied)
        assertNull(look.mine)
        assertEquals("f9", client.acceptShare("s1", ShareAccept(update = true)).food)
        assertEquals("POST", fake.requests.last().method)
    }
}
