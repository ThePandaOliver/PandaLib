package dev.pandasystems.pandalib.config.codecs

import com.charleskorn.kaml.*
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.*
import kotlinx.serialization.modules.SerializersModule

class YamlConfigCodec(
    private val yaml: Yaml = Yaml(
        configuration = YamlConfiguration(
            strictMode = false,
            encodeDefaults = true,
        ),
    ),
) : ConfigCodec {
    override val formatName: String = "yaml"
    override val supportsComments: Boolean = true
    override val schemaPlacement: SchemaPlacement = SchemaPlacement.COMMENT_HEADER
    override val supportsDocumentParsing: Boolean = true
    override val serializersModule: SerializersModule
        get() = yaml.serializersModule

    override fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
        options: EncodeOptions,
    ): ByteArray {
        val targetSerializer = if (options.inlineComments) {
            withConfigComments(serializer) { YamlComment(*it.toTypedArray()) }
        } else {
            serializer
        }
        val body = yaml.encodeToString(targetSerializer, value)
        val output = if (options.schemaReference != null) {
	        $$"# yaml-language-server: $schema=$${options.schemaReference}\n$$body"
        } else {
            body
        }
        return output.encodeToByteArray()
    }

    override fun <T> decode(
        deserializer: DeserializationStrategy<T>,
        bytes: ByteArray,
    ): T = yaml.decodeFromString(deserializer, bytes.decodeToString())

    override fun parseDocument(bytes: ByteArray): JsonObject {
        val text = bytes.decodeToString()
        if (text.isBlank()) return JsonObject(emptyMap())
        val root = try {
            yaml.parseToYamlNode(text)
        } catch (_: EmptyYamlDocumentException) {
            return JsonObject(emptyMap())
        }
        return when (val unwrapped = root.unwrapTags()) {
            is YamlNull -> JsonObject(emptyMap())
            is YamlMap -> unwrapped.toJsonObject()
            else -> throw SerializationException("Expected root $formatName document to be a map")
        }
    }
}

private tailrec fun YamlNode.unwrapTags(): YamlNode =
    if (this is YamlTaggedNode) innerNode.unwrapTags() else this

private fun YamlMap.toJsonObject(): JsonObject = JsonObject(
    entries.entries.associateTo(linkedMapOf()) { (key, value) ->
        key.content to value.toJsonElement()
    },
)

private fun YamlNode.toJsonElement(): JsonElement = when (val node = unwrapTags()) {
    is YamlNull -> JsonNull
    is YamlMap -> node.toJsonObject()
    is YamlList -> JsonArray(node.items.map { it.toJsonElement() })
    is YamlScalar -> when {
        node.content == "null" -> JsonPrimitive("null")
        node.content.equals("true", ignoreCase = true) -> JsonPrimitive(true)
        node.content.equals("false", ignoreCase = true) -> JsonPrimitive(false)
        else -> JsonUnquotedLiteral(node.content)
    }
    is YamlTaggedNode -> error("Unreachable tagged node after unwrapTags")
}
