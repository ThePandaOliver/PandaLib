package dev.pandasystems.pandalib.config.codecs

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.modules.SerializersModule

class JsoncConfigCodec(
    private val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = false
        allowComments = true
        allowTrailingComma = true
    },
) : ConfigCodec {
    override val formatName: String = "jsonc"
    override val supportsDocumentParsing: Boolean = true
    override val serializersModule: SerializersModule
        get() = json.serializersModule

    override fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
    ): ByteArray = json.encodeToString(serializer, value).encodeToByteArray()

    override fun <T> decode(
        deserializer: DeserializationStrategy<T>,
        bytes: ByteArray,
    ): T = json.decodeFromString(deserializer, bytes.decodeToString())

    override fun parseDocument(bytes: ByteArray): JsonObject =
        json.parseToJsonElement(bytes.decodeToString()) as? JsonObject
            ?: throw SerializationException("Expected root $formatName document to be an object")
}
