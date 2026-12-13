package dev.pandasystems.pandalib.config.codecs

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.modules.EmptySerializersModule
import kotlinx.serialization.modules.SerializersModule

enum class SchemaPlacement {
    PROPERTY,
    COMMENT_HEADER,
    NONE,
}

data class EncodeOptions(
    val inlineComments: Boolean = true,
    val schemaReference: String? = null,
)

interface ConfigCodec {
    val formatName: String

    val supportsComments: Boolean
        get() = false

    val schemaPlacement: SchemaPlacement
        get() = SchemaPlacement.NONE

    val supportsDocumentParsing: Boolean
        get() = false

    val serializersModule: SerializersModule
        get() = EmptySerializersModule()

    fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
        options: EncodeOptions = EncodeOptions(),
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
