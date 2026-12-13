package dev.pandasystems.pandalib.config.codecs

import dev.pandasystems.pandalib.config.document.ConfigObject
import io.github.xn32.json5k.Json5
import io.github.xn32.json5k.SerialComment
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json

class JsoncConfigCodec(
    private val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = false
        allowComments = true
        allowTrailingComma = true
    },
    private val json5: Json5 = Json5 {
        prettyPrint = true
        quoteMemberNames = true
        useSingleQuotes = false
        encodeDefaults = true
    },
) : DocumentConfigCodec {
    override val formatName: String = "jsonc"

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
    ): T = json.decodeFromString(deserializer, bytes.decodeToString())

    override fun parseDocument(bytes: ByteArray): ConfigObject =
        json.parseToJsonElement(bytes.decodeToString()).toRootConfigObject(formatName)
}