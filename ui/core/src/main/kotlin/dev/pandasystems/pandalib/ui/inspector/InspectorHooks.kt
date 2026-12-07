package dev.pandasystems.pandalib.ui.inspector

import dev.pandasystems.pandalib.ui.node.UiNode

/**
 * Events of the UI, for an inspector. All are called on the render thread. While [current] is null each place that
 * would report an event does nothing but check that.
 *
 * Install before the UI to inspect is created: only compositions made while hooks are installed record what is needed
 * to map their nodes back to source code.
 */
interface InspectorHooks {
	fun onNodeInserted(parent: UiNode, node: UiNode) {}

	/** A composition changed or refreshed a property of [node]. It may not have joined its tree yet. */
	fun onNodeUpdated(node: UiNode) {}

	fun onNodeRemoved(parent: UiNode, node: UiNode) {}

	/** [node] is about to be measured. [UiNode.needsLayout] says whether something asked for it. */
	fun onNodeMeasured(node: UiNode) {}

	/** The tree under [root] was measured and placed. */
	fun onLayoutPass(root: UiNode) {}

	/** [node] is about to be drawn. [UiNode.needsDraw] says whether it changed since last time. */
	fun onNodeDrawn(node: UiNode) {}

	/** The tree under [root] was drawn: it is on screen in this frame. */
	fun onDrawPass(root: UiNode) {}

	companion object {
		var current: InspectorHooks? = null

		/** Runs [block] without reporting anything, for compositions that are not to be inspected. */
		internal inline fun <T> hidden(hide: Boolean, block: () -> T): T {
			if (!hide) return block()
			val hooks = current
			current = null
			try {
				return block()
			} finally {
				current = hooks
			}
		}
	}
}
