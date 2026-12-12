package dev.pandasystems.pandalib.config.codecs

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlComment
import com.charleskorn.kaml.YamlConfiguration
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy

class YamlConfigCodec(
    private val yaml: Yaml = Yaml(
        configuration = YamlConfiguration(
            strictMode = false,
            encodeDefaults = true,
        ),
    ),
) : ConfigCodec {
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
}