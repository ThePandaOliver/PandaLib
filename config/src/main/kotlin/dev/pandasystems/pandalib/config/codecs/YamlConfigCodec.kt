package dev.pandasystems.pandalib.config.codecs

import com.charleskorn.kaml.EmptyYamlDocumentException
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlComment
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlList
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlNull
import com.charleskorn.kaml.YamlScalar
import com.charleskorn.kaml.YamlTaggedNode
import dev.pandasystems.pandalib.config.document.ConfigArray
import dev.pandasystems.pandalib.config.document.ConfigNode
import dev.pandasystems.pandalib.config.document.ConfigNull
import dev.pandasystems.pandalib.config.document.ConfigObject
import dev.pandasystems.pandalib.config.document.ConfigRawScalar
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy

class YamlConfigCodec(
    private val yaml: Yaml = Yaml(
        configuration = YamlConfiguration(
            strictMode = false,
            encodeDefaults = true,
        ),
    ),
) : DocumentConfigCodec {
    override val formatName: String = "yaml"

    override fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
    ): ByteArray =
        yaml.encodeToString(
            withConfigComments(serializer) { YamlComment(*it.toTypedArray()) },
            value,
        ).encodeToByteArray()

    override fun <T> decode(
        deserializer: DeserializationStrategy<T>,
        bytes: ByteArray,
    ): T = yaml.decodeFromString(deserializer, bytes.decodeToString())

    override fun parseDocument(bytes: ByteArray): ConfigObject {
        val text = bytes.decodeToString()
        if (text.isBlank()) return ConfigObject()
        val root = try {
            yaml.parseToYamlNode(text)
        } catch (_: EmptyYamlDocumentException) {
            return ConfigObject()
        }
        return when (val unwrapped = root.unwrapTags()) {
            is YamlNull -> ConfigObject()
            is YamlMap -> unwrapped.toConfigObject()
            else -> throw SerializationException("Expected root $formatName document to be a map")
        }
    }
}

private tailrec fun YamlNode.unwrapTags(): YamlNode =
    if (this is YamlTaggedNode) innerNode.unwrapTags() else this

private fun YamlMap.toConfigObject(): ConfigObject = ConfigObject(
    entries.entries.associateTo(linkedMapOf()) { (key, value) ->
        key.content to value.toConfigNode()
    },
)

private fun YamlNode.toConfigNode(): ConfigNode = when (val node = unwrapTags()) {
    is YamlNull -> ConfigNull
    is YamlMap -> node.toConfigObject()
    is YamlList -> ConfigArray(node.items.mapTo(mutableListOf()) { it.toConfigNode() })
    is YamlScalar -> ConfigRawScalar(node.content)
    is YamlTaggedNode -> error("Unreachable tagged node after unwrapTags")
}