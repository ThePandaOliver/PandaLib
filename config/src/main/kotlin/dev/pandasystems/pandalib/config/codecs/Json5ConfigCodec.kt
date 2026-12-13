package dev.pandasystems.pandalib.config.codecs

import io.github.xn32.json5k.Json5
import io.github.xn32.json5k.SerialComment
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.modules.SerializersModule

class Json5ConfigCodec(
    private val json5: Json5 = Json5 {
        prettyPrint = true
        quoteMemberNames = true
        useSingleQuotes = false
        encodeDefaults = true
    },
) : ConfigCodec {
    override val formatName: String = "json5"
    override val supportsComments: Boolean = true
    override val schemaPlacement: SchemaPlacement = SchemaPlacement.PROPERTY
    override val supportsDocumentParsing: Boolean = true
    override val serializersModule: SerializersModule
        get() = json5.serializersModule

    override fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
        options: EncodeOptions,
    ): ByteArray {
        var targetSerializer = options.schemaReference?.let { ref ->
            prependHeaderField(serializer, HeaderField.StringField($$"$schema", ref))
        } ?: serializer
        if (options.inlineComments) {
            targetSerializer = withConfigComments(targetSerializer) { SerialComment(it.joinToString("\n")) }
        }
        return json5.encodeToString(targetSerializer, value).encodeToByteArray()
    }

    override fun <T> decode(
        deserializer: DeserializationStrategy<T>,
        bytes: ByteArray,
    ): T {
        val element = Json5Parser.parse(bytes.decodeToString())
        return internalDocumentJson(json5.serializersModule).decodeFromJsonElement(deserializer, element)
    }

    override fun parseDocument(bytes: ByteArray): JsonObject =
        Json5Parser.parseObject(bytes.decodeToString())
}
