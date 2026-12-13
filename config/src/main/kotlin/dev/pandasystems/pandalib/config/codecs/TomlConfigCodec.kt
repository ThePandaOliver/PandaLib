package dev.pandasystems.pandalib.config.codecs

import dev.eav.tomlkt.*
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.*
import kotlinx.serialization.modules.SerializersModule

class TomlConfigCodec(
    private val toml: Toml = Toml {
        ignoreUnknownKeys = true
    },
) : ConfigCodec {
    override val formatName: String = "toml"
    override val supportsComments: Boolean = true
    override val schemaPlacement: SchemaPlacement = SchemaPlacement.COMMENT_HEADER
    override val supportsDocumentParsing: Boolean = true
    override val serializersModule: SerializersModule
        get() = toml.serializersModule

    override fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
        options: EncodeOptions,
    ): ByteArray {
        val targetSerializer = if (options.inlineComments) {
            withConfigComments(serializer) { TomlComment(it.joinToString("\n")) }
        } else {
            serializer
        }
        val body = toml.encodeToString(targetSerializer, value)
        val output = if (options.schemaReference != null) {
            "#:schema ${options.schemaReference}\n$body"
        } else {
            body
        }
        return output.encodeToByteArray()
    }

    override fun <T> decode(
        deserializer: DeserializationStrategy<T>,
        bytes: ByteArray,
    ): T = toml.decodeFromString(deserializer, bytes.decodeToString())

    override fun parseDocument(bytes: ByteArray): JsonObject =
        toml.parseToTomlTable(bytes.decodeToString()).toJsonObject()
}

private fun TomlTable.toJsonObject(): JsonObject = JsonObject(
    entries.associateTo(linkedMapOf()) { (key, value) ->
        key to value.toJsonElement()
    },
)

private fun TomlElement.toJsonElement(): JsonElement = when (this) {
    is TomlTable -> toJsonObject()
    is TomlArray -> JsonArray(map { it.toJsonElement() })
    TomlNull -> JsonNull
    is TomlLiteral -> when (type) {
        TomlLiteral.Type.Boolean -> JsonPrimitive(toBoolean())
        TomlLiteral.Type.Integer -> JsonPrimitive(toLong())
        TomlLiteral.Type.Float -> JsonPrimitive(toDouble())
        TomlLiteral.Type.String,
        TomlLiteral.Type.LocalDateTime,
        TomlLiteral.Type.OffsetDateTime,
        TomlLiteral.Type.LocalDate,
        TomlLiteral.Type.LocalTime -> JsonPrimitive(content)
    }
}
