package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.ReceiptFileInput
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Receipts photographed on the phone: kept until the server has them, sent once, never lost. */
class ReceiptQueueTest {
    private val path = "/api/v1/receipts"
    private val fake = FakeServer()
    private val folder: File = Files.createTempDirectory("nomd-receipts").toFile()

    private fun queue(): ReceiptQueue {
        val store = MemoryCredentialStore()
        store.save(Credentials(token = "key"))
        return ReceiptQueue(NomdClient("http://nomd.test:8080", store, fake), folder, { "r1" })
    }

    @Test fun aReceiptIsKeptUntilTheServerHasIt() = runBlocking {
        fake.down(ConnectionError.Kind.UNDELIVERED)
        val first = queue()
        first.add(listOf(ReceiptFileInput("part-1.jpg", Bytes(byteArrayOf(1))), ReceiptFileInput("part-2.jpg", Bytes(byteArrayOf(2)))))
        first.send()
        assertTrue(first.status.value.offline)
        assertEquals(listOf(2), first.status.value.receipts.map { it.parts.size })

        // the app was closed in the meantime
        fake.down(null)
        fake.on("POST", path, 200, """{"id":"s1","status":"waiting"}""")
        val second = queue()
        assertTrue(second.status.value.waiting)
        second.send()
        assertEquals(emptyList(), second.status.value.receipts)
        val sent = Json.parseToJsonElement(fake.requests.last().text).jsonObject
        assertEquals("r1", sent.getValue("key").jsonPrimitive.content)
        assertEquals(listOf("AQ==", "Ag=="), sent.getValue("files").jsonArray.map { it.jsonObject.getValue("data").jsonPrimitive.content })
        assertEquals(listOf("receipts.json"), folder.list()!!.toList())
    }

    @Test fun aRefusedReceiptStaysAndSaysWhy() = runBlocking {
        fake.on("POST", path, 400, """{"error":"Not a PDF"}""")
        fake.on("POST", path, 200, """{"id":"s1","status":"waiting"}""")
        val queue = queue()
        queue.add(listOf(ReceiptFileInput(data = Bytes(byteArrayOf(1)))))
        queue.send()
        assertNotNull(queue.status.value.receipts.single().refused)
        assertFalse(queue.status.value.waiting)
        queue.send()
        assertEquals(1, fake.requests.size)
        queue.retry("r1")
        assertEquals(emptyList(), queue.status.value.receipts)
        queue.add(listOf(ReceiptFileInput(data = Bytes(byteArrayOf(1)))))
        queue.remove("r1")
        assertEquals(emptyList(), queue.status.value.receipts)
    }
}
