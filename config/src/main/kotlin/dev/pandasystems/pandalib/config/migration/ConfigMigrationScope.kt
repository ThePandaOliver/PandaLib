package dev.pandasystems.pandalib.config.migration

import kotlinx.serialization.json.*

@DslMarker
annotation class ConfigMigrationDsl

@ConfigMigrationDsl
class ConfigMigrationScope(
    var root: JsonObject,
) {
    operator fun contains(path: String): Boolean = get(path) != null

    operator fun get(path: String): JsonElement? {
        val segments = splitPath(path)
        var current = root
        for (index in 0 until segments.lastIndex) {
            current = current[segments[index]] as? JsonObject ?: return null
        }
        return current[segments.last()]
    }

    fun getObject(path: String): JsonObject? = when (val node = get(path)) {
        null -> null
        is JsonObject -> node
        else -> error("Expected object at '$path', found $node")
    }

    fun getArray(path: String): JsonArray? = when (val node = get(path)) {
        null -> null
        is JsonArray -> node
        else -> error("Expected array at '$path', found $node")
    }

    fun getString(path: String): String? = getPrimitive(path)?.content

    fun getInt(path: String): Int? = getPrimitive(path)?.let { primitive ->
        primitive.content.toIntOrNull()
            ?: error("Expected int config value at '$path', found $primitive")
    }

    fun getLong(path: String): Long? = getPrimitive(path)?.let { primitive ->
        primitive.content.toLongOrNull()
            ?: error("Expected long config value at '$path', found $primitive")
    }

    fun getDouble(path: String): Double? = getPrimitive(path)?.let { primitive ->
        primitive.content.toDoubleOrNull()
            ?: error("Expected double config value at '$path', found $primitive")
    }

    fun getBoolean(path: String): Boolean? = getPrimitive(path)?.let { primitive ->
        when (primitive.content.lowercase()) {
            "true" -> true
            "false" -> false
            else -> error("Expected boolean config value at '$path', found $primitive")
        }
    }

    fun value(value: String?): JsonElement = value?.let(::JsonPrimitive) ?: JsonNull

    fun value(value: Number?): JsonElement = value?.let(::JsonPrimitive) ?: JsonNull

    fun value(value: Boolean?): JsonElement = value?.let(::JsonPrimitive) ?: JsonNull

    operator fun set(path: String, value: JsonElement) {
        val segments = splitPath(path)
        root = setAt(root, segments, 0, value, path)
    }

    fun set(path: String, value: String?) = set(path, value(value))

    fun set(path: String, value: Number?) = set(path, value(value))

    fun set(path: String, value: Boolean?) = set(path, value(value))

    fun setIfAbsent(path: String, value: JsonElement): Boolean {
        if (contains(path)) return false
        set(path, value)
        return true
    }

    fun setIfAbsent(path: String, value: String?): Boolean = setIfAbsent(path, value(value))

    fun setIfAbsent(path: String, value: Number?): Boolean = setIfAbsent(path, value(value))

    fun setIfAbsent(path: String, value: Boolean?): Boolean = setIfAbsent(path, value(value))

    fun remove(path: String): JsonElement? {
        val segments = splitPath(path)
        val (updated, removed) = removeAt(root, segments, 0)
        root = updated
        return removed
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

        set(toPath, existing)
        return true
    }

    fun transform(path: String, mapper: (JsonElement) -> JsonElement?): Boolean {
        val current = get(path) ?: return false
        val updated = mapper(current)
        if (updated == null) {
            remove(path)
        } else {
            set(path, updated)
        }
        return true
    }

    fun transformObject(path: String, block: ConfigMigrationScope.() -> Unit): Boolean {
        val obj = getObject(path) ?: return false
        val nested = ConfigMigrationScope(obj).apply(block)
        set(path, nested.root)
        return true
    }

    fun transformArray(path: String, block: (MutableList<JsonElement>) -> Unit): Boolean {
        val array = getArray(path) ?: return false
        val elements = array.toMutableList()
        block(elements)
        set(path, JsonArray(elements))
        return true
    }

    private fun getPrimitive(path: String): JsonPrimitive? = when (val node = get(path)) {
        null -> null
        JsonNull -> error("Expected primitive config value at '$path', found null")
        is JsonPrimitive -> node
        else -> error("Expected primitive config value at '$path', found $node")
    }

    private fun splitPath(path: String): List<String> {
        require(path.isNotEmpty()) { "Config path must not be empty" }
        val segments = path.split('.')
        require(segments.none { it.isBlank() }) { "Config path contains blank segment: '$path'" }
        return segments
    }

    private fun setAt(
        obj: JsonObject,
        segments: List<String>,
        index: Int,
        value: JsonElement,
        fullPath: String,
    ): JsonObject {
        val segment = segments[index]
        val updated = LinkedHashMap(obj)
        if (index == segments.lastIndex) {
            updated[segment] = value
        } else {
            val child = when (val existing = obj[segment]) {
                null -> JsonObject(emptyMap())
                is JsonObject -> existing
                else -> error("Expected object at segment '$segment' while resolving '$fullPath', found $existing")
            }
            updated[segment] = setAt(child, segments, index + 1, value, fullPath)
        }
        return JsonObject(updated)
    }

    private fun removeAt(
        obj: JsonObject,
        segments: List<String>,
        index: Int,
    ): Pair<JsonObject, JsonElement?> {
        val segment = segments[index]
        if (index == segments.lastIndex) {
            if (segment !in obj) return obj to null
            val updated = LinkedHashMap(obj)
            val removed = updated.remove(segment)
            return JsonObject(updated) to removed
        }
        val child = obj[segment] as? JsonObject ?: return obj to null
        val (updatedChild, removed) = removeAt(child, segments, index + 1)
        if (removed == null) return obj to null
        val updated = LinkedHashMap(obj)
        updated[segment] = updatedChild
        return JsonObject(updated) to removed
    }
}
