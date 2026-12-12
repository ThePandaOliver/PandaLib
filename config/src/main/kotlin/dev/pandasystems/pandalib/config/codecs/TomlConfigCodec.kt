package dev.pandasystems.pandalib.config.codecs

import dev.eav.tomlkt.Toml
import dev.eav.tomlkt.TomlComment
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy

class TomlConfigCodec(
    private val toml: Toml = Toml {
        ignoreUnknownKeys = true
    },
) : ConfigCodec {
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
}