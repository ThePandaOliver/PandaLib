package dev.pandasystems.pandalib.ui.inspector.overlay

import dev.pandasystems.pandalib.ui.hotreload.HotReload
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.inspector.Inspection
import dev.pandasystems.pandalib.ui.inspector.InspectorHooks
import dev.pandasystems.pandalib.ui.inspector.SourceLocation
import dev.pandasystems.pandalib.ui.inspector.packageHashOf
import dev.pandasystems.pandalib.ui.node.UiNode
import java.util.WeakHashMap

/** What happened to a node while the inspector watched it. */
class NodeStats {
	var updates: Int = 0
	var relayouts: Int = 0
	var redraws: Int = 0

	/** When a composition last touched the node, or null if never. */
	var changedAt: Long? = null
}

/**
 * Identifies a node across compositions, which a hot reload replaces: by the line it comes from and its position in the
 * tree.
 */
data class SelectionKey(val source: SourceLocation?, val path: List<Int>)

/** What the inspector knows about the UI on screen. All on the render thread. */
class InspectorModel(private val clock: () -> Long = System::nanoTime) : InspectorHooks {
	/** Only count while the inspector is open. */
	var recording: Boolean = false

	/** The trees drawn in the last frame, the topmost last. */
	var roots: List<UiNode> = emptyList()
		private set

	var selected: UiNode? = null
		private set

	private var selectionKey: SelectionKey? = null
	private var drawing = LinkedHashSet<UiNode>()
	private val stats = WeakHashMap<UiNode, NodeStats>()
	private val inspections = WeakHashMap<UiNode, CachedInspection>()
	private var version = 0
	private val walkedUpFrom = ArrayList<UiNode>()

	private var seenReload: List<String> = HotReload.lastReloaded
	private var reloadedFiles: Set<Pair<String, String>> = emptySet()
	private var reloadedAt: Long? = null

	private class CachedInspection(val inspection: Inspection?, val version: Int, val time: Long)

	fun statsOf(node: UiNode): NodeStats = stats.getOrPut(node) { NodeStats() }

	override fun onNodeInserted(parent: UiNode, node: UiNode) {
		version++
		if (recording) statsOf(node).changedAt = clock()
	}

	override fun onNodeUpdated(node: UiNode) {
		version++
		if (!recording) return
		statsOf(node).apply {
			updates++
			changedAt = clock()
		}
	}

	override fun onNodeRemoved(parent: UiNode, node: UiNode) {
		version++
	}

	override fun onNodeMeasured(node: UiNode) {
		if (recording && node.needsLayout) statsOf(node).relayouts++
	}

	override fun onNodeDrawn(node: UiNode) {
		if (recording && node.needsDraw) statsOf(node).redraws++
	}

	override fun onDrawPass(root: UiNode) {
		drawing.add(root)
	}

	/** Call once per frame, after the UI was drawn. */
	fun endFrame() {
		roots = drawing.toList()
		drawing = LinkedHashSet()

		if (seenReload !== HotReload.lastReloaded) {
			seenReload = HotReload.lastReloaded
			reloadedFiles = seenReload.mapNotNull(::sourceFileOf).toSet()
			reloadedAt = clock()
		}

		// The selected node can disappear, for example with the composition a reload replaces
		val node = selected
		if (node != null && (!node.isAttached || rootOf(node) !in roots)) {
			selected = null
			walkedUpFrom.clear()
		}
		if (selected == null) selected = selectionKey?.let(::find)
	}

	fun select(node: UiNode?) {
		selected = node
		selectionKey = node?.let(::keyOf)
		walkedUpFrom.clear()
	}

	/** Moves the selection one level up. Without a selection, starts from [fallback]. */
	fun selectParent(fallback: UiNode? = null) {
		val node = selected ?: fallback ?: return
		// The root of a composition is not a component
		val parent = node.parent?.takeIf { it.parent != null }
		if (parent == null) {
			if (selected == null) select(node)
			return
		}
		selected = parent
		selectionKey = keyOf(parent)
		walkedUpFrom.add(node)
	}

	/** Goes back down the way [selectParent] came up. */
	fun selectChild() {
		val child = walkedUpFrom.removeLastOrNull() ?: return
		selected = child
		selectionKey = keyOf(child)
	}

	/** The topmost node at a point. */
	fun pick(x: Double, y: Double): UiNode? {
		val hitTest = InputDispatcher()
		return roots.asReversed().firstNotNullOfOrNull { root -> hitTest.nodesAt(root, x, y).firstOrNull { it !== root } }
	}

	/** The composable calls of the tree under [root]. Recomputed at most a few times a second while it changes. */
	fun inspectionOf(root: UiNode): Inspection? {
		val cached = inspections[root]
		val now = clock()
		if (cached != null && (cached.version == version || now - cached.time < 250_000_000)) return cached.inspection
		val inspection = runCatching { root.compositionHost?.inspect() }.getOrNull()
		inspections[root] = CachedInspection(inspection, version, now)
		return inspection
	}

	fun sourceOf(node: UiNode): SourceLocation? = inspectionOf(rootOf(node))?.userCall(node)?.callSite

	/** Nodes that come from files of the last reload, for a moment after it. */
	fun recentlyReloaded(): List<UiNode> {
		val at = reloadedAt ?: return emptyList()
		if (clock() - at > 2_000_000_000) return emptyList()
		return allNodes().filter { node ->
			val source = sourceOf(node) ?: return@filter false
			(source.fileName to source.packageHash) in reloadedFiles
		}.toList()
	}

	fun allNodes(): Sequence<UiNode> = roots.asSequence().flatMap { descendants(it) }

	fun keyOf(node: UiNode): SelectionKey {
		val path = generateSequence(node) { it.parent }
			.mapNotNull { child -> child.parent?.children?.indexOf(child) }
			.toList().asReversed()
		return SelectionKey(sourceOf(node), path)
	}

	fun rootOf(node: UiNode): UiNode = generateSequence(node) { it.parent }.last()

	/** The node that best matches [key]. Lines move with edits, so the position may have to do. */
	private fun find(key: SelectionKey): UiNode? {
		val candidates = allNodes().map { it to keyOf(it) }.toList()
		val source = key.source
		return (candidates.firstOrNull { it.second == key }
			?: candidates.firstOrNull { it.second.path == key.path && it.second.source?.fileName == source?.fileName }
			?: candidates.firstOrNull { source != null && it.second.source == source })?.first
	}

	private fun descendants(node: UiNode): Sequence<UiNode> =
		node.children.asSequence().flatMap { sequenceOf(it) + descendants(it) }
}

/** The source file a class most likely comes from, and the hash of its package. */
internal fun sourceFileOf(className: String): Pair<String, String>? {
	val simple = className.substringAfterLast('.')
	if (simple.startsWith("ComposableSingletons$")) return null
	val file = simple.substringBefore('$').removeSuffix("Kt")
	return "$file.kt" to packageHashOf(className.substringBeforeLast('.', ""))
}
