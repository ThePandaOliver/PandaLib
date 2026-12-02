package dev.pandasystems.pandalib.ui.components.layout

import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.PointerEvent
import dev.pandasystems.pandalib.ui.input.pointerInput
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.clipToBounds
import dev.pandasystems.pandalib.ui.modifier.drawWithContent
import dev.pandasystems.pandalib.ui.node.Measurable
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.node.MeasureResult
import dev.pandasystems.pandalib.ui.node.MeasureScope
import dev.pandasystems.pandalib.ui.node.Placeable
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.state.getValue
import dev.pandasystems.pandalib.ui.state.mutableStateOf
import dev.pandasystems.pandalib.ui.state.setValue
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Arrangement
import dev.pandasystems.pandalib.ui.unit.Constraints
import kotlin.math.max
import kotlin.math.roundToInt

class ScrollState(initial: Int = 0) {
	private var current: Int by mutableStateOf(initial.coerceAtLeast(0))

	/** The node being scrolled. Measure is not state-tracked, so scrolling must request layout itself. */
	internal var layoutNode: UiNode? = null

	val value: Int
		get() = current

	var maxValue: Int by mutableStateOf(0)
		internal set

	var viewportSize: Int by mutableStateOf(0)
		internal set

	var contentSize: Int by mutableStateOf(0)
		internal set

	fun scrollTo(offset: Int) {
		val target = offset.coerceIn(0, maxValue)
		if (target != current) {
			current = target
			layoutNode?.markNeedsLayout()
		}
	}

	fun scrollBy(delta: Int) {
		scrollTo(value + delta)
	}

	internal fun updateBounds(viewport: Int, content: Int) {
		viewportSize = viewport.coerceAtLeast(0)
		contentSize = content.coerceAtLeast(0)
		val newMax = (contentSize - viewportSize).coerceAtLeast(0)
		maxValue = newMax
		if (current > newMax) {
			current = newMax
		}
	}
}

fun UiScope.rememberScrollState(initial: Int = 0): ScrollState =
	remember { ScrollState(initial) }

private object ScrollableColumnTypeKey
private const val SCROLLBAR_WIDTH = 5
private const val SCROLL_WHEEL_STEP = 18

fun UiScope.ScrollableColumn(
	modifier: Modifier = Modifier,
	state: ScrollState = rememberScrollState(),
	verticalArrangement: Arrangement.Vertical = Arrangement.Top,
	horizontalAlignment: Alignment.Horizontal = Alignment.Start,
	showScrollbar: Boolean = true,
	content: ColumnScope.() -> Unit
) {
	var draggingScrollbar by remember { mutableStateOf(false) }
	var dragStartY by remember { mutableStateOf(0.0) }
	var dragStartScroll by remember { mutableStateOf(0) }

	val policy = remember(state, verticalArrangement, horizontalAlignment, showScrollbar) {
		ScrollableColumnMeasurePolicy(
			scrollState = state,
			verticalArrangement = verticalArrangement,
			horizontalAlignment = horizontalAlignment,
			scrollbarReserve = if (showScrollbar) SCROLLBAR_WIDTH + 2 else 0
		)
	}

	val scrollModifier = modifier
		.clipToBounds()
		.pointerInput { event, bounds ->
			when (event) {
				is PointerEvent.Scroll -> {
					if (state.maxValue > 0 && event.scrollY != 0.0) {
						state.scrollBy((-event.scrollY * SCROLL_WHEEL_STEP).roundToInt())
						true
					} else {
						false
					}
				}
				is PointerEvent.Press -> {
					if (showScrollbar && state.maxValue > 0 && event.button == MouseButtons.LEFT && event.x >= bounds.right - SCROLLBAR_WIDTH - 2) {
						draggingScrollbar = true
						dragStartY = event.y
						dragStartScroll = state.value
						true
					} else {
						false
					}
				}
				is PointerEvent.Drag -> {
					if (draggingScrollbar && event.button == MouseButtons.LEFT && state.viewportSize > 0 && state.contentSize > state.viewportSize) {
						val trackHeight = state.viewportSize.toDouble()
						val thumbHeight = ((state.viewportSize.toDouble() / state.contentSize) * trackHeight)
							.coerceIn(minOf(16.0, trackHeight), trackHeight)
						val travel = (trackHeight - thumbHeight).coerceAtLeast(1.0)
						val dy = event.y - dragStartY
						val target = dragStartScroll + ((dy / travel) * state.maxValue).roundToInt()
						state.scrollTo(target)
						true
					} else {
						false
					}
				}
				is PointerEvent.Release -> {
					if (draggingScrollbar && event.button == MouseButtons.LEFT) {
						draggingScrollbar = false
						true
					} else {
						false
					}
				}
				else -> false
			}
		}
		.drawWithContent {
			drawContent()
			if (showScrollbar && state.maxValue > 0 && size.height > 0 && state.contentSize > size.height) {
				val trackX = size.width - SCROLLBAR_WIDTH
				fillRect(trackX, 0, SCROLLBAR_WIDTH, size.height, PandaTheme.Colors.ScrollbarTrack)
				val minThumbH = size.height.coerceAtMost(16)
				val thumbH = ((size.height.toFloat() / state.contentSize) * size.height).roundToInt().coerceIn(minThumbH, size.height)
				val maxThumbY = (size.height - thumbH).coerceAtLeast(0)
				val thumbY = ((state.value.toFloat() / state.maxValue) * maxThumbY).roundToInt()
				fillRect(trackX, thumbY, SCROLLBAR_WIDTH, thumbH, PandaTheme.Colors.ScrollbarThumb)
			}
		}

	val node = emitGroup(
		typeKey = ScrollableColumnTypeKey,
		modifier = scrollModifier,
		measurePolicy = policy
	) {
		ScrollableColumnScopeInstance(this).content()
	}
	state.layoutNode = node
}

private class ScrollableColumnScopeInstance(
	private val delegate: UiScope
) : ColumnScope, UiScope by delegate

private class ScrollableColumnMeasurePolicy(
	private val scrollState: ScrollState,
	private val verticalArrangement: Arrangement.Vertical,
	private val horizontalAlignment: Alignment.Horizontal,
	private val scrollbarReserve: Int
) : MeasurePolicy {
	override fun MeasureScope.measure(
		measurables: List<Measurable>,
		constraints: Constraints
	): MeasureResult {
		if (measurables.isEmpty()) {
			scrollState.updateBounds(constraints.minHeight, 0)
			return layout(constraints.minWidth, constraints.minHeight) {}
		}

		val reserved = if (constraints.hasBoundedWidth && constraints.maxWidth > scrollbarReserve) {
			scrollbarReserve
		} else {
			0
		}
		val childMaxWidth = if (constraints.hasBoundedWidth) {
			(constraints.maxWidth - reserved).coerceAtLeast(0)
		} else {
			Constraints.Infinity
		}

		val childConstraints = Constraints(
			minWidth = 0,
			maxWidth = childMaxWidth,
			minHeight = 0,
			maxHeight = Constraints.Infinity
		)

		val placeables = ArrayList<Placeable>(measurables.size)
		var maxChildWidth = 0
		var contentHeight = 0
		for (i in measurables.indices) {
			val p = measurables[i].measure(childConstraints)
			placeables.add(p)
			maxChildWidth = max(maxChildWidth, p.width)
			contentHeight += p.height
		}
		contentHeight += verticalArrangement.spacing * (placeables.size - 1).coerceAtLeast(0)

		val viewportWidth = constraints.constrainWidth(maxChildWidth + reserved)
		val viewportHeight = constraints.constrainHeight(contentHeight)
		val hasScrollbar = contentHeight > viewportHeight
		val usableWidth = if (hasScrollbar) (viewportWidth - reserved).coerceAtLeast(0) else viewportWidth

		scrollState.updateBounds(viewport = viewportHeight, content = contentHeight)
		val scrollOffset = scrollState.value

		val heights = IntArray(placeables.size) { placeables[it].height }
		val yPositions = IntArray(placeables.size)
		verticalArrangement.arrange(max(viewportHeight, contentHeight), heights, yPositions)

		return layout(viewportWidth, viewportHeight) {
			for (i in placeables.indices) {
				val p = placeables[i]
				val childData = measurables[i].parentData as? RowColumnParentData
				val xPos = childData?.crossAxisAlignment?.align(p.width, usableWidth)
					?: horizontalAlignment.align(p.width, usableWidth)
				p.place(xPos, yPositions[i] - scrollOffset)
			}
		}
	}
}
