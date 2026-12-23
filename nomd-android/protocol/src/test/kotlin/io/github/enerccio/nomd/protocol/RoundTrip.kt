package io.github.enerccio.nomd.protocol

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlin.test.assertEquals

/** The JSON decoded to its type and written again is the same JSON, and decodes to an equal value. */
fun <T> roundTrip(serializer: KSerializer<T>, json: String) {
    val value = NomdJson.decodeFromString(serializer, json)
    val again = NomdJson.encodeToString(serializer, value)
    assertEquals(
        NomdJson.decodeFromString(JsonElement.serializer(), json).normalized(),
        NomdJson.decodeFromString(JsonElement.serializer(), again).normalized(),
    )
    assertEquals(value, NomdJson.decodeFromString(serializer, again))
}
