package dev.pandasystems.pandalib.ui.node

import androidx.compose.runtime.AbstractApplier
import dev.pandasystems.pandalib.ui.inspector.InspectorHooks

/** Applies the Compose runtime's changes to a [UiNode] tree. */
class UiApplier(root: UiNode) : AbstractApplier<UiNode>(root) {
	// Bottom up, so a subtree is complete when it joins the tree and attaches once.
	override fun insertTopDown(index: Int, instance: UiNode) = Unit

	override fun insertBottomUp(index: Int, instance: UiNode) {
		current.insertChild(index, instance)
		InspectorHooks.current?.onNodeInserted(current, instance)
	}

	override fun apply(block: UiNode.(Any?) -> Unit, value: Any?) {
		current.block(value)
		InspectorHooks.current?.onNodeUpdated(current)
	}

	override fun remove(index: Int, count: Int) = removeFrom(current, index, count)

	override fun move(from: Int, to: Int, count: Int) = current.moveChildren(from, to, count)

	override fun onClear() = removeFrom(root, 0, root.children.size)

	private fun removeFrom(parent: UiNode, index: Int, count: Int) {
		val hooks = InspectorHooks.current
		val removed = hooks?.let { parent.children.subList(index, index + count).toList() }
		parent.removeChildren(index, count)
		removed?.forEach { hooks.onNodeRemoved(parent, it) }
	}
}
