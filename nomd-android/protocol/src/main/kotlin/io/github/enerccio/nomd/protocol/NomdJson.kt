package io.github.enerccio.nomd.protocol

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Base64

/**
 * The JSON of the protocol: a field this version does not know is ignored (minor versions only add things), a null is not written
 * (the protocol takes a missing field and a null one alike).
 */
public val NomdJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = false
}

/** Binary (a photo, a PDF), Base64 in JSON. Equal by its content, so the messages that carry it compare as values. */
@Serializable(with = BytesSerializer::class)
public class Bytes(public val data: ByteArray) {
    public val size: Int get() = data.size

    override fun equals(other: Any?): Boolean = this === other || other is Bytes && data.contentEquals(other.data)

    override fun hashCode(): Int = data.contentHashCode()

    override fun toString(): String = "Bytes($size)"
}

/** [Bytes] as Base64. */
public object BytesSerializer : KSerializer<Bytes> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Bytes", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Bytes = try {
        Bytes(Base64.getDecoder().decode(decoder.decodeString()))
    } catch (e: IllegalArgumentException) {
        throw SerializationException("not Base64", e)
    }

    override fun serialize(encoder: Encoder, value: Bytes) {
        encoder.encodeString(Base64.getEncoder().encodeToString(value.data))
    }
}

/** The same value without the object keys that are null, and numbers compared by value (`1` and `1.0` alike). */
public fun JsonElement.normalized(): JsonElement = when (this) {
    is JsonObject -> JsonObject(filterValues { it != JsonNull }.mapValues { it.value.normalized() })
    is JsonArray -> JsonArray(map { it.normalized() })
    is JsonPrimitive -> {
        val number = if (isString || this == JsonNull) null else content.toDoubleOrNull()
        if (number == null) this else JsonPrimitive(number)
    }
}
