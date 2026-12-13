package dev.pandasystems.pandalib.config.document

sealed interface ConfigNode {
    fun deepCopy(): ConfigNode
}

class ConfigObject(
    val entries: MutableMap<String, ConfigNode> = linkedMapOf(),
) : ConfigNode {
    operator fun get(key: String): ConfigNode? = entries[key]

    operator fun set(key: String, value: ConfigNode) {
        entries[key] = value
    }

    operator fun contains(key: String): Boolean = key in entries

    fun remove(key: String): ConfigNode? = entries.remove(key)

    override fun deepCopy(): ConfigObject {
        val copy = linkedMapOf<String, ConfigNode>()
        entries.forEach { (key, value) ->
            copy[key] = value.deepCopy()
        }
        return ConfigObject(copy)
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is ConfigObject && entries == other.entries)

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = "ConfigObject($entries)"
}

class ConfigArray(
    val elements: MutableList<ConfigNode> = mutableListOf(),
) : ConfigNode {
    override fun deepCopy(): ConfigArray =
        ConfigArray(elements.mapTo(mutableListOf()) { it.deepCopy() })

    override fun equals(other: Any?): Boolean =
        this === other || (other is ConfigArray && elements == other.elements)

    override fun hashCode(): Int = elements.hashCode()

    override fun toString(): String = "ConfigArray($elements)"
}

sealed interface ConfigPrimitive : ConfigNode {
    val content: String

    fun asStringOrNull(): String? = when (this) {
        is ConfigString -> value
        is ConfigRawScalar -> content
        is ConfigLong, is ConfigDouble, is ConfigBoolean -> null
    }

    fun asIntOrNull(): Int? = when (this) {
        is ConfigLong -> value.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
        is ConfigRawScalar -> content.toIntOrNull()
        is ConfigString, is ConfigDouble, is ConfigBoolean -> null
    }

    fun asLongOrNull(): Long? = when (this) {
        is ConfigLong -> value
        is ConfigRawScalar -> content.toLongOrNull()
        is ConfigString, is ConfigDouble, is ConfigBoolean -> null
    }

    fun asDoubleOrNull(): Double? = when (this) {
        is ConfigDouble -> value
        is ConfigLong -> value.toDouble()
        is ConfigRawScalar -> content.toDoubleOrNull()
        is ConfigString, is ConfigBoolean -> null
    }

    fun asBooleanOrNull(): Boolean? = when (this) {
        is ConfigBoolean -> value
        is ConfigRawScalar -> when (content.lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }
        is ConfigString, is ConfigLong, is ConfigDouble -> null
    }

    fun asString(): String =
        asStringOrNull() ?: error("Expected string config value, found $this")

    fun asInt(): Int =
        asIntOrNull() ?: error("Expected int config value, found $this")

    fun asLong(): Long =
        asLongOrNull() ?: error("Expected long config value, found $this")

    fun asDouble(): Double =
        asDoubleOrNull() ?: error("Expected double config value, found $this")

    fun asBoolean(): Boolean =
        asBooleanOrNull() ?: error("Expected boolean config value, found $this")
}

data class ConfigString(val value: String) : ConfigPrimitive {
    override val content: String
        get() = value

    override fun deepCopy(): ConfigString = this
}

data class ConfigLong(val value: Long) : ConfigPrimitive {
    override val content: String
        get() = value.toString()

    override fun deepCopy(): ConfigLong = this
}

data class ConfigDouble(val value: Double) : ConfigPrimitive {
    override val content: String
        get() = value.toString()

    override fun deepCopy(): ConfigDouble = this
}

data class ConfigBoolean(val value: Boolean) : ConfigPrimitive {
    override val content: String
        get() = value.toString()

    override fun deepCopy(): ConfigBoolean = this
}

data class ConfigRawScalar(override val content: String) : ConfigPrimitive {
    override fun deepCopy(): ConfigRawScalar = this
}

data object ConfigNull : ConfigNode {
    override fun deepCopy(): ConfigNull = this
}

fun configValue(value: String?): ConfigNode = value?.let(::ConfigString) ?: ConfigNull

fun configValue(value: Int?): ConfigNode = value?.let { ConfigLong(it.toLong()) } ?: ConfigNull

fun configValue(value: Long?): ConfigNode = value?.let(::ConfigLong) ?: ConfigNull

fun configValue(value: Float?): ConfigNode = value?.let { ConfigDouble(it.toDouble()) } ?: ConfigNull

fun configValue(value: Double?): ConfigNode = value?.let(::ConfigDouble) ?: ConfigNull

fun configValue(value: Boolean?): ConfigNode = value?.let(::ConfigBoolean) ?: ConfigNull

fun configObject(block: ConfigObject.() -> Unit = {}): ConfigObject = ConfigObject().apply(block)

fun configArray(vararg elements: ConfigNode): ConfigArray = ConfigArray(elements.toMutableList())
