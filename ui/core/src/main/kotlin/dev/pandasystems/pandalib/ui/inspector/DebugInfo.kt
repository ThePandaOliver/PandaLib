package dev.pandasystems.pandalib.ui.inspector

/** What a modifier says about itself to development tools. Nothing here is used unless something asks. */
interface DebugInfo {
	/** Usually the name of the function that adds the modifier. */
	val debugName: String
		get() = javaClass.simpleName.removeSuffix("Modifier").replaceFirstChar { it.lowercase() }.ifEmpty { "modifier" }

	/** What the modifier was configured with, in the order worth reading. */
	val debugProperties: Map<String, Any?>
		get() = emptyMap()
}

/** For example `padding(horizontal=4, vertical=8)`. */
fun DebugInfo.describe(): String {
	val properties = debugProperties
	if (properties.isEmpty()) return debugName
	return properties.entries.joinToString(", ", "$debugName(", ")") { "${it.key}=${it.value}" }
}

internal fun hexColor(color: Int): String = "#%08X".format(color)
