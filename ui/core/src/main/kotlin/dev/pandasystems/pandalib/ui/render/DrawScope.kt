package dev.pandasystems.pandalib.ui.render

import dev.pandasystems.pandalib.ui.inspector.InspectorHooks
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.unit.IntSize

/** What a node draws with. The platform implements it, the game with its GUI graphics. */
interface DrawScope {
	val size: IntSize

	fun fillRect(x: Int, y: Int, width: Int, height: Int, color: Int)

	fun fillGradient(x: Int, y: Int, width: Int, height: Int, topColor: Int, bottomColor: Int)

	fun drawBorder(x: Int, y: Int, width: Int, height: Int, thickness: Int, color: Int)

	fun drawSprite(
		sprite: UiId,
		x: Int,
		y: Int,
		width: Int,
		height: Int,
		color: Int = -1
	)

	fun drawTexture(
		texture: UiId,
		x: Int,
		y: Int,
		u: Float,
		v: Float,
		width: Int,
		height: Int,
		srcWidth: Int = width,
		srcHeight: Int = height,
		textureWidth: Int = 256,
		textureHeight: Int = 256,
		color: Int = -1
	)

	fun drawText(
		text: String,
		x: Int,
		y: Int,
		color: Int,
		shadow: Boolean = true
	)

	fun drawText(
		text: UiText,
		x: Int,
		y: Int,
		color: Int,
		shadow: Boolean = true
	)

	fun drawItem(
		item: UiItem,
		x: Int,
		y: Int,
		decorations: Boolean = true,
		countText: String? = null
	)

	fun setTooltip(lines: List<UiText>, screenX: Int, screenY: Int)

	fun requestCursor(cursor: UiCursor)

	fun clipRect(x: Int, y: Int, width: Int, height: Int, block: () -> Unit)

	fun translate(dx: Float, dy: Float, block: () -> Unit)
}

interface ContentDrawScope : DrawScope {
	fun drawContent()
}

interface DrawModifier : Modifier.Element {
	fun ContentDrawScope.draw()
}

interface ClipModifier : Modifier.Element

/** A [DrawScope] that [renderUiTree] can draw a node tree into. */
interface SizedDrawScope : DrawScope {
	/** Runs [block] with [DrawScope.size] set to [size]. */
	fun withSize(size: IntSize, block: () -> Unit)
}

/** Draws a laid out tree into [drawScope]. */
fun renderUiTree(root: UiNode, drawScope: SizedDrawScope) {
	InspectorHooks.hidden(root.excludedFromInspection) {
		renderNode(root, drawScope)
		InspectorHooks.current?.onDrawPass(root)
	}
}

private fun renderNode(node: UiNode, drawScope: SizedDrawScope) {
	InspectorHooks.current?.onNodeDrawn(node)
	drawScope.translate(node.x.toFloat(), node.y.toFloat()) {
		renderCoordinator(node, node.coordinatorChain, drawScope)
	}
	node.needsDraw = false
}

private fun renderCoordinator(
	node: UiNode,
	coordinator: UiNode.NodeCoordinator,
	drawScope: SizedDrawScope
) {
	val coordSize = IntSize(coordinator.width, coordinator.height)
	val element = coordinator.element
	val next = coordinator.next

	fun drawNext() {
		if (next != null) {
			drawScope.translate(
				next.offsetInParentCoordinator.x.toFloat(),
				next.offsetInParentCoordinator.y.toFloat()
			) {
				renderCoordinator(node, next, drawScope)
			}
		} else {
			drawScope.withSize(coordSize) {
				node.drawCallback?.invoke(drawScope)
			}
			for (child in node.children) {
				renderNode(child, drawScope)
			}
		}
	}

	when (element) {
		is DrawModifier -> {
			drawScope.withSize(coordSize) {
				val contentScope = object : ContentDrawScope, DrawScope by drawScope {
					override fun drawContent() = drawNext()
				}
				with(element) {
					contentScope.draw()
				}
			}
		}

		is ClipModifier -> {
			drawScope.clipRect(0, 0, coordSize.width, coordSize.height) {
				drawNext()
			}
		}

		else -> drawNext()
	}
}
