package dev.pandasystems.pandalib.ui.inspector.overlay

import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.DrawScope
import dev.pandasystems.pandalib.ui.unit.IntRect

private val Outline = 0x90FFFFFF.toInt()
private val Overflow = 0xFFFF3030.toInt()

/** Whether [node] reaches outside its parent. */
fun overflowsParent(node: UiNode): Boolean {
	// The root of a composition is the screen, not a component
	val parent = node.parent?.takeIf { it.parent != null } ?: return false
	val child = node.visualBoundsInRoot
	val outer = parent.visualBoundsInRoot
	return child.left < outer.left || child.top < outer.top || child.right > outer.right || child.bottom > outer.bottom
}

/** Shades the content of [node] and the padding around it, like a browser's box model. */
fun DrawScope.drawBoxModel(node: UiNode, outline: Int = Outline) {
	val bounds = node.visualBoundsInRoot
	val content = node.contentBoundsInRoot
	fillRect(content.left, content.top, content.width, content.height, 0x503080FF)
	drawRing(bounds, content, 0x5040C040)
	drawOutline(bounds, if (overflowsParent(node)) Overflow else outline)
}

/** Outlines every node under [root], with the ones that overflow their parent in red. */
fun DrawScope.drawBoundaries(root: UiNode) {
	for (child in root.children) {
		val bounds = child.visualBoundsInRoot
		val content = child.contentBoundsInRoot
		fillRect(content.left, content.top, content.width, content.height, 0x103080FF)
		drawRing(bounds, content, 0x3040C040)
		drawOutline(bounds, if (overflowsParent(child)) Overflow else 0x60FFFFFF)
		drawBoundaries(child)
	}
}

fun DrawScope.drawOutline(bounds: IntRect, color: Int) {
	drawBorder(bounds.left, bounds.top, bounds.width, bounds.height, 1, color)
}

/** Fills what is in [outer] but not in [inner]. */
private fun DrawScope.drawRing(outer: IntRect, inner: IntRect, color: Int) {
	if (outer == inner) return
	val top = inner.top.coerceIn(outer.top, outer.bottom)
	val bottom = inner.bottom.coerceIn(top, outer.bottom)
	val left = inner.left.coerceIn(outer.left, outer.right)
	val right = inner.right.coerceIn(left, outer.right)
	fillRect(outer.left, outer.top, outer.width, top - outer.top, color)
	fillRect(outer.left, bottom, outer.width, outer.bottom - bottom, color)
	fillRect(outer.left, top, left - outer.left, bottom - top, color)
	fillRect(right, top, outer.right - right, bottom - top, color)
}
