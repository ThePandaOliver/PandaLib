package dev.pandasystems.pandalib.ui.inspector.overlay

import dev.pandasystems.pandalib.ui.inspector.ComposableCall
import dev.pandasystems.pandalib.ui.inspector.describe
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.unit.Constraints

/** One line of the tree. */
data class TreeRow(val depth: Int, val label: String, val node: UiNode?, val selected: Boolean)

/** The name of a node without source information: its component's type. */
fun nodeName(node: UiNode): String =
	node.typeKey.let { it as? String ?: it.javaClass.simpleName }.removeSuffix("TypeKey").ifEmpty { "Node" }

/** The nodes as they are laid out. */
fun nodeRows(model: InspectorModel): List<TreeRow> {
	val rows = ArrayList<TreeRow>()
	fun add(node: UiNode, depth: Int) {
		val source = model.sourceOf(node)
		val label = if (source == null) nodeName(node) else "${nodeName(node)}  :${source.line}"
		rows.add(TreeRow(depth, label, node, node === model.selected))
		node.children.forEach { add(it, depth + 1) }
	}
	for (root in model.roots) root.children.forEach { add(it, 0) }
	return rows
}

/**
 * The composable calls that have nodes. A call that emitted none itself selects the first one inside it. Lines are
 * given for calls in user code only: the library's own are of no use there.
 */
fun composableRows(model: InspectorModel): List<TreeRow> {
	val rows = ArrayList<TreeRow>()
	fun firstNode(call: ComposableCall): UiNode? =
		call.nodes.firstOrNull() ?: call.children.firstNotNullOfOrNull(::firstNode)

	fun add(call: ComposableCall, depth: Int, selected: ComposableCall?) {
		// Calls without nodes are helpers such as `remember...` and `animate...`
		val node = firstNode(call) ?: return
		val line = call.callSite?.takeUnless { call.isFromLibrary }?.line
		val label = if (line == null) call.name else "${call.name}  :$line"
		rows.add(TreeRow(depth, label, node, call === selected))
		call.children.forEach { add(it, depth + 1, selected) }
	}
	for (root in model.roots) {
		val inspection = model.inspectionOf(root) ?: continue
		val selected = model.selected?.let(inspection::userCall)
		inspection.roots.forEach { add(it, 0, selected) }
	}
	return rows
}

/** Everything known about [node]. */
fun details(model: InspectorModel, node: UiNode): List<String> = buildList {
	val inspection = model.inspectionOf(model.rootOf(node))
	val call = inspection?.userCall(node)
	add(call?.name ?: nodeName(node))
	call?.callSite?.let { add(it.toString()) }
	val enclosing = inspection?.pathTo(node)?.map { it.name }?.dropLast(1)
	if (!enclosing.isNullOrEmpty()) add("in " + enclosing.joinToString(" > "))

	val bounds = node.visualBoundsInRoot
	add("bounds ${bounds.left},${bounds.top} ${bounds.width}x${bounds.height}")
	node.lastConstraints?.let { c ->
		fun limit(value: Int) = if (value == Constraints.Infinity) "inf" else "$value"
		add("constraints w ${c.minWidth}..${limit(c.maxWidth)} h ${c.minHeight}..${limit(c.maxHeight)}")
	}
	add("size ${node.measuredSize.width}x${node.measuredSize.height}")
	val padding = node.padding
	add(
		"padding l${padding.calculateLeftPadding()} t${padding.calculateTopPadding()} " +
			"r${padding.calculateRightPadding()} b${padding.calculateBottomPadding()}"
	)
	if (overflowsParent(node)) add("overflows its parent")

	val stats = model.statsOf(node)
	add("updates ${stats.updates}  relayouts ${stats.relayouts}  redraws ${stats.redraws}")

	val modifiers = node.modifierElements
	if (modifiers.isNotEmpty()) {
		add("modifiers:")
		modifiers.forEach { add("  ${runCatching { it.describe() }.getOrDefault(it.javaClass.simpleName)}") }
	}
	if (call != null && call.parameters.isNotEmpty()) {
		add("parameters:")
		call.parameters.forEach { (name, value) -> add("  $name = ${shorten(value)}") }
	}
}

private fun shorten(value: Any?): String {
	val text = when (value) {
		null -> "null"
		is String -> "\"$value\""
		is Function<*> -> "{ lambda }"
		else -> runCatching { value.toString() }.getOrDefault(value.javaClass.simpleName)
	}
	// An object without its own toString prints as its class and a hash
	val readable = if ('@' in text && value !is String) text.substringBefore('@').substringAfterLast('.') else text
	return if (readable.length > 60) readable.take(57) + "..." else readable
}
