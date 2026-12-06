package dev.pandasystems.pandalib.ui.input

import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.UiCursor
import dev.pandasystems.pandalib.ui.render.UiPlatform
import dev.pandasystems.pandalib.ui.render.UiText
import dev.pandasystems.pandalib.ui.render.ClipModifier
import dev.pandasystems.pandalib.ui.unit.IntRect

sealed interface PointerEvent {
	val x: Double
	val y: Double

	data class Press(
		override val x: Double,
		override val y: Double,
		val button: Int,
		val doubleClick: Boolean = false,
		val modifiers: Int = 0
	) : PointerEvent

	data class Release(
		override val x: Double,
		override val y: Double,
		val button: Int,
		val modifiers: Int = 0
	) : PointerEvent

	data class Drag(
		override val x: Double,
		override val y: Double,
		val button: Int,
		val deltaX: Double,
		val deltaY: Double,
		val modifiers: Int = 0
	) : PointerEvent

	data class Move(
		override val x: Double,
		override val y: Double
	) : PointerEvent

	data class Scroll(
		override val x: Double,
		override val y: Double,
		val scrollX: Double,
		val scrollY: Double
	) : PointerEvent
}

class PointerInputModifier(
	val cursorType: UiCursor? = null,
	val onHoverChanged: ((Boolean) -> Unit)? = null,
	val onPointerEvent: ((PointerEvent, IntRect) -> Boolean)? = null
) : Modifier.Element

class TooltipModifier(
	val linesProvider: () -> List<UiText>
) : Modifier.Element

fun Modifier.pointerInput(
	cursorType: UiCursor? = null,
	onHoverChanged: ((Boolean) -> Unit)? = null,
	onPointerEvent: (PointerEvent, IntRect) -> Boolean
): Modifier = this then PointerInputModifier(
	cursorType = cursorType,
	onHoverChanged = onHoverChanged,
	onPointerEvent = onPointerEvent
)

fun Modifier.hoverable(
	onHoverChanged: (Boolean) -> Unit
): Modifier = this then PointerInputModifier(onHoverChanged = onHoverChanged)

fun Modifier.cursor(cursorType: UiCursor): Modifier =
	this then PointerInputModifier(cursorType = cursorType)

fun Modifier.tooltip(text: String): Modifier =
	tooltip { listOf(UiText.of(text)) }

fun Modifier.tooltip(text: UiText): Modifier =
	tooltip { listOf(text) }

fun Modifier.tooltip(linesProvider: () -> List<UiText>): Modifier =
	this then TooltipModifier(linesProvider)

fun Modifier.clickable(
	enabled: Boolean = true,
	playClickSound: Boolean = true,
	onHoverChanged: ((Boolean) -> Unit)? = null,
	onClick: () -> Unit
): Modifier = this then PointerInputModifier(
	cursorType = if (enabled) UiCursor.PointingHand else null,
	onHoverChanged = onHoverChanged,
	onPointerEvent = { event, bounds ->
		if (!enabled) return@PointerInputModifier false
		when (event) {
			is PointerEvent.Press -> event.button == MouseButtons.LEFT
			is PointerEvent.Release -> {
				if (event.button == MouseButtons.LEFT && bounds.contains(event.x, event.y)) {
					if (playClickSound) {
						UiSoundFeedback.playClick()
					}
					onClick()
					true
				} else {
					false
				}
			}
			else -> false
		}
	}
)

internal object UiSoundFeedback {
	fun playClick() {
		UiPlatform.clickSound()
	}
}

class InputDispatcher(
	private val focusManager: FocusManager = FocusManager()
) {
	private data class HitTarget(
		val node: UiNode,
		val modifier: PointerInputModifier,
		val bounds: IntRect
	)

	private var hoveredModifiers = LinkedHashSet<PointerInputModifier>()
	private var capturedTarget: HitTarget? = null
	private var capturedButton: Int = -1
	private var lastTooltipLines: List<UiText>? = null
	private var lastCursorType: UiCursor? = null

	val activeTooltipLines: List<UiText>? get() = lastTooltipLines
	val activeCursorType: UiCursor? get() = lastCursorType

	fun updateHover(root: UiNode, mouseX: Double, mouseY: Double) {
		val targets = ArrayList<HitTarget>()
		val tooltips = ArrayList<TooltipModifier>()
		collectHits(root, 0, 0, IntRect(Int.MIN_VALUE / 2, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2, Int.MAX_VALUE / 2), mouseX, mouseY, targets, tooltips)

		val newHovered = LinkedHashSet<PointerInputModifier>()
		val topNode = targets.firstOrNull()?.node
		val allowedNodes = HashSet<UiNode>()
		if (topNode != null) {
			var cur: UiNode? = topNode
			while (cur != null) {
				allowedNodes.add(cur)
				cur = cur.parent
			}
			for (target in targets) {
				if (target.node in allowedNodes) {
					newHovered.add(target.modifier)
				}
			}
		}

		for (old in hoveredModifiers) {
			if (old !in newHovered) {
				old.onHoverChanged?.invoke(false)
			}
		}
		for (entered in newHovered) {
			if (entered !in hoveredModifiers) {
				entered.onHoverChanged?.invoke(true)
			}
		}
		hoveredModifiers = newHovered

		lastCursorType = targets.firstOrNull { it.node in allowedNodes && it.modifier.cursorType != null }?.modifier?.cursorType
		lastTooltipLines = tooltips.firstOrNull()?.linesProvider?.invoke()
	}

	fun dispatchMouseMoved(root: UiNode, mouseX: Double, mouseY: Double) {
		updateHover(root, mouseX, mouseY)
		val moveEvent = PointerEvent.Move(mouseX, mouseY)
		val captured = capturedTarget
		if (captured != null) {
			captured.modifier.onPointerEvent?.invoke(moveEvent, captured.bounds)
			return
		}
		val targets = ArrayList<HitTarget>()
		collectHits(root, 0, 0, IntRect(Int.MIN_VALUE / 2, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2, Int.MAX_VALUE / 2), mouseX, mouseY, targets, null)
		for (target in targets) {
			if (target.modifier.onPointerEvent?.invoke(moveEvent, target.bounds) == true) {
				break
			}
		}
	}

	fun dispatchPress(root: UiNode, pressEvent: PointerEvent.Press): Boolean {
		val targets = ArrayList<HitTarget>()
		collectHits(root, 0, 0, IntRect(Int.MIN_VALUE / 2, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2, Int.MAX_VALUE / 2), pressEvent.x, pressEvent.y, targets, null)

		var focusTarget: UiNode? = null
		for (target in targets) {
			val focusMod = target.node.findEnabledFocusModifier()
			if (focusMod != null && focusMod.focusOnClick) {
				focusTarget = target.node
				break
			}
		}
		if (focusTarget != null) {
			focusManager.requestFocus(focusTarget)
		} else {
			focusManager.clearFocus()
		}

		for (target in targets) {
			if (target.modifier.onPointerEvent?.invoke(pressEvent, target.bounds) == true) {
				capturedTarget = target
				capturedButton = pressEvent.button
				return true
			}
		}
		return focusTarget != null
	}

	fun dispatchDrag(dragEvent: PointerEvent.Drag): Boolean {
		val captured = capturedTarget ?: return false
		if (dragEvent.button != capturedButton) return false
		return captured.modifier.onPointerEvent?.invoke(dragEvent, captured.bounds) == true
	}

	fun dispatchRelease(root: UiNode, releaseEvent: PointerEvent.Release): Boolean {
		val captured = capturedTarget
		if (captured != null && releaseEvent.button == capturedButton) {
			capturedTarget = null
			capturedButton = -1
			return captured.modifier.onPointerEvent?.invoke(releaseEvent, captured.bounds) == true
		}

		val targets = ArrayList<HitTarget>()
		collectHits(root, 0, 0, IntRect(Int.MIN_VALUE / 2, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2, Int.MAX_VALUE / 2), releaseEvent.x, releaseEvent.y, targets, null)
		for (target in targets) {
			if (target.modifier.onPointerEvent?.invoke(releaseEvent, target.bounds) == true) {
				return true
			}
		}
		return false
	}

	fun dispatchMouseScrolled(root: UiNode, x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean {
		val scrollEvent = PointerEvent.Scroll(x, y, scrollX, scrollY)
		val targets = ArrayList<HitTarget>()
		collectHits(root, 0, 0, IntRect(Int.MIN_VALUE / 2, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2, Int.MAX_VALUE / 2), x, y, targets, null)
		for (target in targets) {
			if (target.modifier.onPointerEvent?.invoke(scrollEvent, target.bounds) == true) {
				return true
			}
		}
		return false
	}

	private fun collectHits(
		node: UiNode,
		parentOriginX: Int,
		parentOriginY: Int,
		parentClip: IntRect,
		mouseX: Double,
		mouseY: Double,
		outTargets: MutableList<HitTarget>,
		outTooltips: MutableList<TooltipModifier>?
	) {
		val nodeOriginX = parentOriginX + node.x
		val nodeOriginY = parentOriginY + node.y

		val localPointers = ArrayList<HitTarget>()
		val localTooltips = if (outTooltips != null) ArrayList<TooltipModifier>() else null

		var curX = nodeOriginX
		var curY = nodeOriginY
		var currentClip = parentClip
		var coord: UiNode.NodeCoordinator? = node.coordinatorChain

		while (coord != null) {
			if (coord !== node.coordinatorChain) {
				curX += coord.offsetInParentCoordinator.x
				curY += coord.offsetInParentCoordinator.y
			}
			val bounds = IntRect.fromSize(curX, curY, coord.width, coord.height)
			val clippedBounds = bounds.intersect(currentClip)
			val element = coord.element

			if (element is ClipModifier) {
				currentClip = clippedBounds
			}

			if (clippedBounds.contains(mouseX, mouseY)) {
				if (element is PointerInputModifier) {
					localPointers.add(HitTarget(node, element, bounds))
				}
				if (element is TooltipModifier && localTooltips != null) {
					localTooltips.add(element)
				}
			}

			coord = coord.next
		}

		if (currentClip.contains(mouseX, mouseY)) {
			val children = node.children
			for (i in children.indices.reversed()) {
				collectHits(children[i], curX, curY, currentClip, mouseX, mouseY, outTargets, outTooltips)
			}
		}

		for (i in localPointers.indices.reversed()) {
			outTargets.add(localPointers[i])
		}
		if (localTooltips != null && outTooltips != null) {
			for (i in localTooltips.indices.reversed()) {
				outTooltips.add(localTooltips[i])
			}
		}
	}
}
