package dev.pandasystems.pandalib.config.codecs

import dev.eav.tomlkt.Toml
import dev.eav.tomlkt.TomlArray
import dev.eav.tomlkt.TomlComment
import dev.eav.tomlkt.TomlElement
import dev.eav.tomlkt.TomlLiteral
import dev.eav.tomlkt.TomlNull
import dev.eav.tomlkt.TomlTable
import dev.eav.tomlkt.toBoolean
import dev.eav.tomlkt.toDouble
import dev.eav.tomlkt.toLong
import dev.pandasystems.pandalib.config.document.ConfigArray
import dev.pandasystems.pandalib.config.document.ConfigBoolean
import dev.pandasystems.pandalib.config.document.ConfigDouble
import dev.pandasystems.pandalib.config.document.ConfigLong
import dev.pandasystems.pandalib.config.document.ConfigNode
import dev.pandasystems.pandalib.config.document.ConfigNull
import dev.pandasystems.pandalib.config.document.ConfigObject
import dev.pandasystems.pandalib.config.document.ConfigString
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy

class TomlConfigCodec(
    private val toml: Toml = Toml {
        ignoreUnknownKeys = true
    },
) : DocumentConfigCodec {
    override val formatName: String = "toml"

    override fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
    ): ByteArray =
        toml.encodeToString(
            withConfigComments(serializer) { TomlComment(it.joinToString("\n")) },
            value,
        ).encodeToByteArray()

    override fun <T> decode(
        deserializer: DeserializationStrategy<T>,
        bytes: ByteArray,
    ): T = toml.decodeFromString(deserializer, bytes.decodeToString())

    override fun parseDocument(bytes: ByteArray): ConfigObject =
        toml.parseToTomlTable(bytes.decodeToString()).toConfigObject()
}

private fun TomlTable.toConfigObject(): ConfigObject = ConfigObject(
    entries.associateTo(linkedMapOf()) { (key, value) ->
        key to value.toConfigNode()
    },
)

private fun TomlElement.toConfigNode(): ConfigNode = when (this) {
    is TomlTable -> toConfigObject()
    is TomlArray -> ConfigArray(mapTo(mutableListOf()) { it.toConfigNode() })
    TomlNull -> ConfigNull
    is TomlLiteral -> when (type) {
        TomlLiteral.Type.Boolean -> ConfigBoolean(toBoolean())
        TomlLiteral.Type.Integer -> ConfigLong(toLong())
        TomlLiteral.Type.Float -> ConfigDouble(toDouble())
        TomlLiteral.Type.String,
        TomlLiteral.Type.LocalDateTime,
        TomlLiteral.Type.OffsetDateTime,
        TomlLiteral.Type.LocalDate,
        TomlLiteral.Type.LocalTime -> ConfigString(content)
    }
}