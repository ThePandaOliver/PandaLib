package dev.pandasystems.pandalib.config.codecs

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.modules.EmptySerializersModule
import kotlinx.serialization.modules.SerializersModule

interface ConfigCodec {
    val formatName: String

    val supportsDocumentParsing: Boolean
        get() = false

    val serializersModule: SerializersModule
        get() = EmptySerializersModule()

    fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
    ): ByteArray

    fun <T> decode(
        deserializer: DeserializationStrategy<T>,
        bytes: ByteArray,
    ): T

    fun parseDocument(bytes: ByteArray): JsonObject {
        throw UnsupportedOperationException("${this::class.qualifiedName} does not support document parsing")
    }
}

internal fun internalDocumentJson(
    serializersModule: SerializersModule = EmptySerializersModule(),
): Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
    allowSpecialFloatingPointValues = true
    this.serializersModule = serializersModule
}
