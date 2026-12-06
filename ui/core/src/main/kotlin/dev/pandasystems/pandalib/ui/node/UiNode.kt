package dev.pandasystems.pandalib.ui.node

import dev.pandasystems.pandalib.ui.dev.SourceTrace
import dev.pandasystems.pandalib.ui.modifier.LayoutModifier
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.ParentDataModifier
import dev.pandasystems.pandalib.ui.render.DrawScope
import dev.pandasystems.pandalib.ui.unit.Constraints
import dev.pandasystems.pandalib.ui.unit.IntOffset
import dev.pandasystems.pandalib.ui.unit.IntRect

class UiNode(
	internal val typeKey: Any,
	internal val key: Any? = null,
	measurePolicy: MeasurePolicy = EmptyMeasurePolicy
) : Measurable {
	var parent: UiNode? = null
		internal set

	private val _children = ArrayList<UiNode>()
	val children: List<UiNode> get() = _children

	var isAttached: Boolean = false
		internal set

	/** Where this node was created. Only recorded while dev tools need it (inspect, layout bounds). */
	internal var debugSource: SourceTrace? = null

	var modifier: Modifier = Modifier
		set(value) {
			if (field != value) {
				field = value
				rebuildModifierChain()
				markNeedsLayout()
			}
		}

	var measurePolicy: MeasurePolicy = measurePolicy
		set(value) {
			if (field != value) {
				field = value
				markNeedsLayout()
			}
		}

	var drawCallback: (DrawScope.() -> Unit)? = null
		set(value) {
			if (field != value) {
				field = value
				markNeedsDraw()
			}
		}

	override var parentData: Any? = null
		private set

	var x: Int = 0
		private set
	var y: Int = 0
		private set
	var width: Int = 0
		private set
	var height: Int = 0
		private set

	/** Offset from this node's outer top-left to its inner content origin (sum of LayoutModifier placements). */
	var contentOffset: IntOffset = IntOffset.Zero
		private set

	var needsLayout: Boolean = true
		internal set
	var needsDraw: Boolean = true
		internal set

	internal var lastConstraints: Constraints? = null
		private set

	private val innerCoordinator = InnerCoordinator()
	private var outerCoordinator: NodeCoordinator = innerCoordinator

	val coordinatorChain: NodeCoordinator get() = outerCoordinator
	val innerNodeCoordinator: NodeCoordinator get() = innerCoordinator

	val boundsInParent: IntRect
		get() = IntRect.fromSize(x, y, width, height)

	val boundsInRoot: IntRect
		get() {
			var rx = x
			var ry = y
			var p = parent
			while (p != null) {
				rx += p.x + p.contentOffset.x
				ry += p.y + p.contentOffset.y
				p = p.parent
			}
			return IntRect.fromSize(rx, ry, width, height)
		}

	val positionInRoot: IntOffset
		get() {
			var rx = x
			var ry = y
			var p = parent
			while (p != null) {
				rx += p.x + p.contentOffset.x
				ry += p.y + p.contentOffset.y
				p = p.parent
			}
			return IntOffset(rx, ry)
		}

	internal fun replaceChildren(newChildren: List<UiNode>) {
		val oldSet = _children.toHashSet()
		val newSet = newChildren.toHashSet()

		for (oldChild in oldSet) {
			if (oldChild !in newSet) {
				oldChild.parent = null
				if (oldChild.isAttached) {
					oldChild.detach()
				}
			}
		}

		_children.clear()
		for (child in newChildren) {
			child.parent = this
			_children.add(child)
			if (isAttached && !child.isAttached) {
				child.attach()
			}
		}
		markNeedsLayout()
	}

	internal fun attach() {
		if (isAttached) return
		isAttached = true
		for (child in _children) {
			child.attach()
		}
	}

	internal fun detach() {
		if (!isAttached) return
		isAttached = false
		for (child in _children) {
			child.detach()
		}
	}

	fun markNeedsLayout() {
		var current: UiNode? = this
		while (current != null) {
			if (current.needsLayout) break
			current.needsLayout = true
			current.needsDraw = true
			current = current.parent
		}
	}

	fun markNeedsDraw() {
		var current: UiNode? = this
		while (current != null) {
			if (current.needsDraw) break
			current.needsDraw = true
			current = current.parent
		}
	}

	override fun measure(constraints: Constraints): Placeable {
		lastConstraints = constraints
		return outerCoordinator.measure(constraints)
	}

	fun placeAt(x: Int, y: Int) {
		outerCoordinator.placeAt(x, y)
	}

	private fun rebuildModifierChain() {
		parentData = modifier.foldOut<Any?>(null) { element, acc ->
			if (element is ParentDataModifier) element.modifyParentData(acc) else acc
		}

		var head: NodeCoordinator = innerCoordinator
		head = modifier.foldOut(head) { element, next ->
			ModifierElementCoordinator(element, next)
		}
		outerCoordinator = head
	}

	sealed class NodeCoordinator : Placeable(), Measurable {
		abstract val element: Modifier.Element?
		abstract val next: NodeCoordinator?
		var offsetInParentCoordinator: IntOffset = IntOffset.Zero
			internal set
	}

	private inner class ModifierElementCoordinator(
		override val element: Modifier.Element,
		override val next: NodeCoordinator
	) : NodeCoordinator() {
		private var currentResult: MeasureResult? = null

		override val parentData: Any?
			get() = this@UiNode.parentData

		override fun measure(constraints: Constraints): Placeable {
			val result = if (element is LayoutModifier) {
				with(element) {
					DefaultMeasureScope.measure(next, constraints)
				}
			} else {
				val nextPlaceable = next.measure(constraints)
				DefaultMeasureScope.layout(nextPlaceable.width, nextPlaceable.height) {
					nextPlaceable.place(0, 0)
				}
			}
			currentResult = result
			setMeasuredSize(result.width, result.height)
			return this
		}

		override fun placeAt(x: Int, y: Int) {
			super.placeAt(x, y)
			if (this === outerCoordinator) {
				this@UiNode.x = x
				this@UiNode.y = y
				this@UiNode.width = width
				this@UiNode.height = height
			} else {
				offsetInParentCoordinator = IntOffset(x, y)
			}
			currentResult?.placeChildren()
		}
	}

	private inner class InnerCoordinator : NodeCoordinator() {
		private var currentResult: MeasureResult? = null

		override val element: Modifier.Element? = null
		override val next: NodeCoordinator? = null
		override val parentData: Any?
			get() = this@UiNode.parentData

		override fun measure(constraints: Constraints): Placeable {
			val result = with(measurePolicy) {
				DefaultMeasureScope.measure(_children, constraints)
			}
			currentResult = result
			setMeasuredSize(result.width, result.height)
			return this
		}

		override fun placeAt(x: Int, y: Int) {
			super.placeAt(x, y)
			if (this === outerCoordinator) {
				this@UiNode.x = x
				this@UiNode.y = y
				this@UiNode.width = width
				this@UiNode.height = height
				this@UiNode.contentOffset = IntOffset.Zero
			} else {
				offsetInParentCoordinator = IntOffset(x, y)
				var ox = 0
				var oy = 0
				var cur: NodeCoordinator? = outerCoordinator
				while (cur != null && cur !== this) {
					val nextCoord = cur.next
					if (nextCoord != null) {
						ox += nextCoord.offsetInParentCoordinator.x
						oy += nextCoord.offsetInParentCoordinator.y
					}
					cur = nextCoord
				}
				this@UiNode.contentOffset = IntOffset(ox, oy)
			}
			currentResult?.placeChildren()
			this@UiNode.needsLayout = false
		}
	}

	companion object {
		val EmptyMeasurePolicy: MeasurePolicy = MeasurePolicy { _, constraints ->
			layout(constraints.minWidth, constraints.minHeight) {}
		}
	}
}
