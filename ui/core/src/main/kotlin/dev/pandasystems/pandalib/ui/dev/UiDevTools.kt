package dev.pandasystems.pandalib.ui.dev

import dev.pandasystems.pandalib.ui.node.UiNode

/** Hooks for tools that look at a UI from outside, such as the preview's inspector. */
object UiDevTools {
	/** Whether nodes remember the source line that created them. Off by default because it costs a stack walk per node. */
	var recordSourceLocations: Boolean
		get() = SourceTrace.capturing
		set(value) {
			SourceTrace.capturing = value
		}

	/** Where [node] was created, innermost first. Empty unless [recordSourceLocations] was on when it was built. */
	fun sourceLocations(node: UiNode): List<SourceFrame> = node.debugSource?.frames.orEmpty()

	/** A readable name for the kind of [node]: `Column`, `Text`, ... */
	fun nameOf(node: UiNode): String =
		node.typeKey.let { if (it is Class<*>) it.simpleName else it::class.java.simpleName }.removeSuffix("TypeKey").ifBlank { "Node" }
}
