package dev.pandasystems.pandalib.config.codecs

import dev.pandasystems.pandalib.config.document.ConfigObject
import io.github.xn32.json5k.Json5
import io.github.xn32.json5k.SerialComment
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy

/**
 * JSON5 decoding rejects unknown keys because json5k has no ignore-unknown-keys option.
 */
class Json5ConfigCodec(
    private val json5: Json5 = Json5 {
        prettyPrint = true
        quoteMemberNames = true
        useSingleQuotes = false
        encodeDefaults = true
    },
) : DocumentConfigCodec {
    override val formatName: String = "json5"

    override fun <T> encode(
        serializer: SerializationStrategy<T>,
        value: T,
    ): ByteArray =
        json5.encodeToString(
            withConfigComments(serializer) { SerialComment(it.joinToString("\n")) },
            value,
        ).encodeToByteArray()

    override fun <T> decode(
        deserializer: DeserializationStrategy<T>,
        bytes: ByteArray,
    ): T = json5.decodeFromString(deserializer, bytes.decodeToString())

    override fun parseDocument(bytes: ByteArray): ConfigObject =
        Json5DocumentParser.parseObject(bytes.decodeToString())
}