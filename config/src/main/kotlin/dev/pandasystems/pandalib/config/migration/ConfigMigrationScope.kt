package dev.pandasystems.pandalib.config.migration

import dev.pandasystems.pandalib.config.document.ConfigArray
import dev.pandasystems.pandalib.config.document.ConfigNode
import dev.pandasystems.pandalib.config.document.ConfigObject
import dev.pandasystems.pandalib.config.document.ConfigPrimitive
import dev.pandasystems.pandalib.config.document.configValue

@DslMarker
annotation class ConfigMigrationDsl

@ConfigMigrationDsl
class ConfigMigrationScope(
    val root: ConfigObject,
) {
    operator fun contains(path: String): Boolean = get(path) != null

    operator fun get(path: String): ConfigNode? {
        val segments = splitPath(path)
        val parent = resolveParentForRead(segments) ?: return null
        return parent[segments.last()]
    }

    fun getObject(path: String): ConfigObject? = when (val node = get(path)) {
        null -> null
        is ConfigObject -> node
        else -> error("Expected object at '$path', found $node")
    }

    fun getArray(path: String): ConfigArray? = when (val node = get(path)) {
        null -> null
        is ConfigArray -> node
        else -> error("Expected array at '$path', found $node")
    }

    fun getString(path: String): String? = getPrimitive(path)?.asString()

    fun getInt(path: String): Int? = getPrimitive(path)?.asInt()

    fun getLong(path: String): Long? = getPrimitive(path)?.asLong()

    fun getDouble(path: String): Double? = getPrimitive(path)?.asDouble()

    fun getBoolean(path: String): Boolean? = getPrimitive(path)?.asBoolean()

    fun value(value: String?): ConfigNode = configValue(value)

    fun value(value: Int?): ConfigNode = configValue(value)

    fun value(value: Long?): ConfigNode = configValue(value)

    fun value(value: Float?): ConfigNode = configValue(value)

    fun value(value: Double?): ConfigNode = configValue(value)

    fun value(value: Boolean?): ConfigNode = configValue(value)

    operator fun set(path: String, value: ConfigNode) {
        val segments = splitPath(path)
        val parent = resolveParentForWrite(segments, path)
        parent[segments.last()] = value
    }

    fun set(path: String, value: String?) = set(path, configValue(value))

    fun set(path: String, value: Int?) = set(path, configValue(value))

    fun set(path: String, value: Long?) = set(path, configValue(value))

    fun set(path: String, value: Float?) = set(path, configValue(value))

    fun set(path: String, value: Double?) = set(path, configValue(value))

    fun set(path: String, value: Boolean?) = set(path, configValue(value))

    fun setIfAbsent(path: String, value: ConfigNode): Boolean {
        val segments = splitPath(path)
        val existingParent = resolveParentForRead(segments)
        if (existingParent != null && segments.last() in existingParent) {
            return false
        }
        val parent = resolveParentForWrite(segments, path)
        parent[segments.last()] = value
        return true
    }

    fun setIfAbsent(path: String, value: String?): Boolean = setIfAbsent(path, configValue(value))

    fun setIfAbsent(path: String, value: Int?): Boolean = setIfAbsent(path, configValue(value))

    fun setIfAbsent(path: String, value: Long?): Boolean = setIfAbsent(path, configValue(value))

    fun setIfAbsent(path: String, value: Float?): Boolean = setIfAbsent(path, configValue(value))

    fun setIfAbsent(path: String, value: Double?): Boolean = setIfAbsent(path, configValue(value))

    fun setIfAbsent(path: String, value: Boolean?): Boolean = setIfAbsent(path, configValue(value))

    fun remove(path: String): ConfigNode? {
        val segments = splitPath(path)
        val parent = resolveParentForRead(segments) ?: return null
        return parent.remove(segments.last())
    }

    fun move(fromPath: String, toPath: String, overwrite: Boolean = false): Boolean {
        splitPath(fromPath)
        splitPath(toPath)
        if (fromPath == toPath) return contains(fromPath)
        val existing = get(fromPath) ?: return false
        if (!overwrite && contains(toPath)) return false

        remove(fromPath)
        set(toPath, existing)
        return true
    }

    fun rename(fromPath: String, toPath: String, overwrite: Boolean = false): Boolean =
        move(fromPath, toPath, overwrite)

    fun copy(fromPath: String, toPath: String, overwrite: Boolean = false): Boolean {
        splitPath(toPath)
        val existing = get(fromPath) ?: return false
        if (!overwrite && contains(toPath)) return false

        set(toPath, existing.deepCopy())
        return true
    }

    fun transform(path: String, mapper: (ConfigNode) -> ConfigNode?): Boolean {
        val current = get(path) ?: return false
        val updated = mapper(current)
        if (updated == null) {
            remove(path)
        } else {
            set(path, updated)
        }
        return true
    }

    fun transformString(path: String, mapper: (String) -> ConfigNode?): Boolean =
        transformPrimitive(path, { it.asString() }, mapper)

    fun transformInt(path: String, mapper: (Int) -> ConfigNode?): Boolean =
        transformPrimitive(path, { it.asInt() }, mapper)

    fun transformLong(path: String, mapper: (Long) -> ConfigNode?): Boolean =
        transformPrimitive(path, { it.asLong() }, mapper)

    fun transformDouble(path: String, mapper: (Double) -> ConfigNode?): Boolean =
        transformPrimitive(path, { it.asDouble() }, mapper)

    fun transformBoolean(path: String, mapper: (Boolean) -> ConfigNode?): Boolean =
        transformPrimitive(path, { it.asBoolean() }, mapper)

    fun transformObject(path: String, block: ConfigMigrationScope.() -> Unit): Boolean {
        val obj = getObject(path) ?: return false
        ConfigMigrationScope(obj).block()
        return true
    }

    fun transformArray(path: String, block: (MutableList<ConfigNode>) -> Unit): Boolean {
        val array = getArray(path) ?: return false
        block(array.elements)
        return true
    }

    private inline fun <V> transformPrimitive(
        path: String,
        crossinline extractor: (ConfigPrimitive) -> V,
        crossinline mapper: (V) -> ConfigNode?,
    ): Boolean = transform(path) { node ->
        val primitive = node as? ConfigPrimitive
            ?: error("Expected primitive config value at '$path', found $node")
        mapper(extractor(primitive))
    }

    private fun getPrimitive(path: String): ConfigPrimitive? = when (val node = get(path)) {
        null -> null
        is ConfigPrimitive -> node
        else -> error("Expected primitive config value at '$path', found $node")
    }

    private fun splitPath(path: String): List<String> {
        require(path.isNotEmpty()) { "Config path must not be empty" }
        val segments = path.split('.')
        require(segments.none { it.isBlank() }) { "Config path contains blank segment: '$path'" }
        return segments
    }

    private fun resolveParentForRead(segments: List<String>): ConfigObject? {
        var current = root
        for (index in 0 until segments.lastIndex) {
            current = current[segments[index]] as? ConfigObject ?: return null
        }
        return current
    }

    private fun resolveParentForWrite(segments: List<String>, fullPath: String): ConfigObject {
        var current = root
        for (index in 0 until segments.lastIndex) {
            val segment = segments[index]
            val existing = current[segment]
            current = when (existing) {
                null -> ConfigObject().also { current[segment] = it }
                is ConfigObject -> existing
                else -> error(
                    "Expected object at segment '$segment' while resolving '$fullPath', found $existing",
                )
            }
        }
        return current
    }
}
