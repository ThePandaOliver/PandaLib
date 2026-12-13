package dev.pandasystems.pandalib.config.codecs

import dev.pandasystems.pandalib.config.document.ConfigArray
import dev.pandasystems.pandalib.config.document.ConfigBoolean
import dev.pandasystems.pandalib.config.document.ConfigDouble
import dev.pandasystems.pandalib.config.document.ConfigLong
import dev.pandasystems.pandalib.config.document.ConfigNode
import dev.pandasystems.pandalib.config.document.ConfigNull
import dev.pandasystems.pandalib.config.document.ConfigObject
import dev.pandasystems.pandalib.config.document.ConfigRawScalar
import dev.pandasystems.pandalib.config.document.ConfigString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

internal fun JsonElement.toRootConfigObject(formatName: String): ConfigObject =
    toConfigNode() as? ConfigObject
        ?: throw SerializationException("Expected root $formatName document to be an object")

internal fun JsonElement.toConfigNode(): ConfigNode = when (this) {
    JsonNull -> ConfigNull
    is JsonObject -> ConfigObject(
        entries.associateTo(linkedMapOf()) { (key, value) ->
            key to value.toConfigNode()
        },
    )
    is JsonArray -> ConfigArray(mapTo(mutableListOf()) { it.toConfigNode() })
    is JsonPrimitive -> toConfigPrimitive()
}

private fun JsonPrimitive.toConfigPrimitive(): ConfigNode {
    if (isString) return ConfigString(content)
    booleanOrNull?.let { return ConfigBoolean(it) }
    longOrNull?.let { return ConfigLong(it) }
    doubleOrNull?.let { return ConfigDouble(it) }
    return ConfigRawScalar(content)
}
