package dev.pandasystems.pandalib.ui.node

import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.inspector.InspectorHooks
import dev.pandasystems.pandalib.ui.modifier.LayoutModifier
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.OffsetsContent
import dev.pandasystems.pandalib.ui.modifier.PaddingModifier
import dev.pandasystems.pandalib.ui.modifier.ParentDataModifier
import dev.pandasystems.pandalib.ui.render.DrawScope
import dev.pandasystems.pandalib.ui.unit.Constraints
import dev.pandasystems.pandalib.ui.unit.IntOffset
import dev.pandasystems.pandalib.ui.unit.IntRect
import dev.pandasystems.pandalib.ui.unit.IntSize
import dev.pandasystems.pandalib.ui.unit.PaddingValues
import dev.pandasystems.pandalib.ui.unit.PaddingValuesImpl

class UiNode(
	typeKey: Any,
	measurePolicy: MeasurePolicy = EmptyMeasurePolicy
) : Measurable {
	/** What kind of component emitted this node. */
	var typeKey: Any = typeKey
		internal set

	var parent: UiNode? = null
		internal set

	private val _children = ArrayList<UiNode>()
	val children: List<UiNode> get() = _children

	var isAttached: Boolean = false
		internal set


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

	/** The constraints of the last measure, or null if the node was never measured. */
	var lastConstraints: Constraints? = null
		private set

	/** The size after the last layout, with everything the modifiers add. */
	val measuredSize: IntSize get() = IntSize(width, height)

	/** The elements of [modifier], outermost first. */
	val modifierElements: List<Modifier.Element>
		get() = modifier.foldIn(ArrayList()) { list, element -> list.also { it.add(element) } }

	/** All padding modifiers added up. */
	val padding: PaddingValues
		get() = modifier.foldIn(PaddingValues(0)) { sum, element ->
			if (element !is PaddingModifier) sum else PaddingValuesImpl(
				sum.calculateLeftPadding() + element.left,
				sum.calculateTopPadding() + element.top,
				sum.calculateRightPadding() + element.right,
				sum.calculateBottomPadding() + element.bottom
			)
		}

	/**
	 * Where the node appears: [boundsInRoot] moved by its offset modifiers, which move what is drawn without changing
	 * the node's place in its parent.
	 */
	val visualBoundsInRoot: IntRect
		get() {
			var x = 0
			var y = 0
			var coordinator: NodeCoordinator? = outerCoordinator
			while (coordinator != null) {
				if (coordinator.element is OffsetsContent) {
					x += coordinator.next?.offsetInParentCoordinator?.x ?: 0
					y += coordinator.next?.offsetInParentCoordinator?.y ?: 0
				}
				coordinator = coordinator.next
			}
			val origin = positionInRoot
			return IntRect.fromSize(origin.x + x, origin.y + y, width, height)
		}

	/** Where the content is, inside what the modifiers add around it. */
	val contentBoundsInRoot: IntRect
		get() {
			val origin = positionInRoot
			return IntRect.fromSize(origin.x + contentOffset.x, origin.y + contentOffset.y, innerCoordinator.width, innerCoordinator.height)
		}

	/** On the root node of a composition, the host that owns it. */
	var compositionHost: CompositionHost? = null
		internal set

	/** Set on the root of a tree that inspectors should not see. */
	internal var excludedFromInspection: Boolean = false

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

	internal fun insertChild(index: Int, child: UiNode) {
		check(child.parent == null) { "node already has a parent" }
		_children.add(index, child)
		child.parent = this
		if (isAttached) child.attach()
		markNeedsLayout()
	}

	internal fun removeChildren(index: Int, count: Int) {
		val removed = _children.subList(index, index + count)
		for (child in removed) {
			child.parent = null
			child.detach()
		}
		removed.clear()
		markNeedsLayout()
	}

	/** Moves [count] children starting at [from] to before the child now at [to]. */
	internal fun moveChildren(from: Int, to: Int, count: Int) {
		if (from == to) return
		val range = _children.subList(from, from + count)
		val moved = range.toList()
		range.clear()
		_children.addAll(if (from < to) to - count else to, moved)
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
			// No early exit: a node that was never placed keeps its flag, and must not stop the change from reaching the root.
			current.needsLayout = true
			current.needsDraw = true
			current = current.parent
		}
	}

	fun markNeedsDraw() {
		var current: UiNode? = this
		while (current != null) {
			current.needsDraw = true
			current = current.parent
		}
	}

	override fun measure(constraints: Constraints): Placeable {
		InspectorHooks.current?.onNodeMeasured(this)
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
