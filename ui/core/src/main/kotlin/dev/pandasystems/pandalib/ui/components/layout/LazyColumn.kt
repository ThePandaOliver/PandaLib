package dev.pandasystems.pandalib.ui.components.layout

import dev.pandasystems.pandalib.ui.dsl.emitGroup
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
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
import dev.pandasystems.pandalib.ui.render.PandaTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Constraints
import kotlin.math.max
import kotlin.math.roundToInt

class LazyListState(
	initialScrollOffset: Int = 0,
	internal val estimatedItemHeight: Int = 20
) {
	var scrollOffset: Int by mutableStateOf(initialScrollOffset.coerceAtLeast(0))
		internal set

	var maxScrollOffset: Int by mutableStateOf(0)
		internal set

	var viewportHeight: Int by mutableStateOf(0)
		internal set

	var totalContentHeight: Int by mutableStateOf(0)
		internal set

	internal val measuredHeights = HashMap<Any, Int>()

	fun scrollTo(offset: Int) {
		scrollOffset = offset.coerceIn(0, maxScrollOffset)
	}

	fun scrollBy(delta: Int) {
		scrollTo(scrollOffset + delta)
	}
}

@Composable
fun UiScope.rememberLazyListState(
	initialScrollOffset: Int = 0,
	estimatedItemHeight: Int = 20
): LazyListState = remember { LazyListState(initialScrollOffset, estimatedItemHeight) }

interface LazyListScope {
	fun item(key: Any? = null, content: @Composable UiScope.() -> Unit)

	fun items(
		count: Int,
		key: ((index: Int) -> Any)? = null,
		itemContent: @Composable UiScope.(index: Int) -> Unit
	)
}

inline fun <T> LazyListScope.items(
	items: List<T>,
	noinline key: ((item: T) -> Any)? = null,
	crossinline itemContent: @Composable UiScope.(item: T) -> Unit
) {
	items(
		count = items.size,
		key = key?.let { k -> { index: Int -> k(items[index]) } }
	) { index ->
		itemContent(items[index])
	}
}

internal class LazyItemDescriptor(
	val resolvedKey: Any,
	val content: @Composable UiScope.() -> Unit
)

private class LazyListScopeCollector : LazyListScope {
	val descriptors = ArrayList<LazyItemDescriptor>()

	override fun item(key: Any?, content: @Composable UiScope.() -> Unit) {
		val index = descriptors.size
		descriptors.add(LazyItemDescriptor(key ?: IndexKey(index), content))
	}

	override fun items(
		count: Int,
		key: ((index: Int) -> Any)?,
		itemContent: @Composable UiScope.(index: Int) -> Unit
	) {
		for (i in 0 until count) {
			val k = key?.invoke(i) ?: IndexKey(descriptors.size)
			descriptors.add(LazyItemDescriptor(k) { itemContent(i) })
		}
	}

	private data class IndexKey(val index: Int)
}

private object LazyColumnTypeKey
private const val LAZY_SCROLLBAR_WIDTH = 5
private const val LAZY_WHEEL_STEP = 18

@Composable
fun UiScope.LazyColumn(
	modifier: Modifier = Modifier,
	state: LazyListState = rememberLazyListState(),
	itemSpacing: Int = 0,
	horizontalAlignment: Alignment.Horizontal = Alignment.Start,
	showScrollbar: Boolean = true,
	content: LazyListScope.() -> Unit
) {
	val collector = LazyListScopeCollector().apply(content)
	val descriptors = collector.descriptors

	var draggingScrollbar by remember { mutableStateOf(false) }
	var dragStartY by remember { mutableStateOf(0.0) }
	var dragStartScroll by remember { mutableStateOf(0) }

	// Compute visible window from cached/estimated heights and current scrollOffset + viewportHeight
	val offsets = IntArray(descriptors.size)
	var runningY = 0
	for (i in descriptors.indices) {
		offsets[i] = runningY
		val h = state.measuredHeights[descriptors[i].resolvedKey] ?: state.estimatedItemHeight
		runningY += h + if (i < descriptors.lastIndex) itemSpacing else 0
	}

	val estimatedTotal = runningY
	val viewport = state.viewportHeight.coerceAtLeast(state.estimatedItemHeight * 4)
	val scroll = state.scrollOffset.coerceIn(0, (estimatedTotal - state.viewportHeight).coerceAtLeast(0))

	val firstVisible = findFirstVisible(offsets, descriptors, state, scroll).coerceAtLeast(0)
	val startIdx = (firstVisible - 1).coerceAtLeast(0)
	var endIdx = firstVisible
	val visibleBottom = scroll + viewport
	while (endIdx < descriptors.size && offsets[endIdx] <= visibleBottom) {
		endIdx++
	}
	endIdx = (endIdx + 1).coerceAtMost(descriptors.size)

	val visibleItems = if (descriptors.isEmpty()) emptyList() else descriptors.subList(startIdx, endIdx)

	// The descriptors are new on every recomposition, so the policy is too.
	val policy = remember(state, itemSpacing, horizontalAlignment, showScrollbar, startIdx, descriptors) {
		LazyColumnMeasurePolicy(
			state = state,
			descriptors = descriptors,
			startIndex = startIdx,
			itemSpacing = itemSpacing,
			horizontalAlignment = horizontalAlignment,
			scrollbarReserve = if (showScrollbar) LAZY_SCROLLBAR_WIDTH + 2 else 0
		)
	}

	val lazyModifier = modifier
		.clipToBounds()
		.pointerInput { event, bounds ->
			when (event) {
				is PointerEvent.Scroll -> {
					if (state.maxScrollOffset > 0 && event.scrollY != 0.0) {
						state.scrollBy((-event.scrollY * LAZY_WHEEL_STEP).roundToInt())
						true
					} else {
						false
					}
				}
				is PointerEvent.Press -> {
					if (showScrollbar && state.maxScrollOffset > 0 && event.button == MouseButtons.LEFT && event.x >= bounds.right - LAZY_SCROLLBAR_WIDTH - 2) {
						draggingScrollbar = true
						dragStartY = event.y
						dragStartScroll = state.scrollOffset
						true
					} else {
						false
					}
				}
				is PointerEvent.Drag -> {
					if (draggingScrollbar && event.button == MouseButtons.LEFT && state.viewportHeight > 0 && state.totalContentHeight > state.viewportHeight) {
						val trackHeight = state.viewportHeight.toDouble()
						val thumbHeight = ((state.viewportHeight.toDouble() / state.totalContentHeight) * trackHeight)
							.coerceIn(minOf(16.0, trackHeight), trackHeight)
						val travel = (trackHeight - thumbHeight).coerceAtLeast(1.0)
						val dy = event.y - dragStartY
						val target = dragStartScroll + ((dy / travel) * state.maxScrollOffset).roundToInt()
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
			if (showScrollbar && state.maxScrollOffset > 0 && size.height > 0 && state.totalContentHeight > size.height) {
				val trackX = size.width - LAZY_SCROLLBAR_WIDTH
				fillRect(trackX, 0, LAZY_SCROLLBAR_WIDTH, size.height, PandaTheme.Colors.ScrollbarTrack)
				val minThumbH = size.height.coerceAtMost(16)
				val thumbH = ((size.height.toFloat() / state.totalContentHeight) * size.height).roundToInt().coerceIn(minThumbH, size.height)
				val maxThumbY = (size.height - thumbH).coerceAtLeast(0)
				val thumbY = ((state.scrollOffset.toFloat() / state.maxScrollOffset) * maxThumbY).roundToInt()
				fillRect(trackX, thumbY, LAZY_SCROLLBAR_WIDTH, thumbH, PandaTheme.Colors.ScrollbarThumb)
			}
		}

	emitGroup(
		typeKey = LazyColumnTypeKey,
		modifier = lazyModifier,
		measurePolicy = policy
	) {
		for (descriptor in visibleItems) {
			key(descriptor.resolvedKey) {
				Box(modifier = Modifier) {
					descriptor.content(this)
				}
			}
		}
	}
}

private fun findFirstVisible(
	offsets: IntArray,
	descriptors: List<LazyItemDescriptor>,
	state: LazyListState,
	scrollOffset: Int
): Int {
	for (i in descriptors.indices) {
		val h = state.measuredHeights[descriptors[i].resolvedKey] ?: state.estimatedItemHeight
		if (offsets[i] + h >= scrollOffset) {
			return i
		}
	}
	return (descriptors.size - 1).coerceAtLeast(0)
}

private class LazyColumnMeasurePolicy(
	private val state: LazyListState,
	private val descriptors: List<LazyItemDescriptor>,
	private val startIndex: Int,
	private val itemSpacing: Int,
	private val horizontalAlignment: Alignment.Horizontal,
	private val scrollbarReserve: Int
) : MeasurePolicy {
	override fun MeasureScope.measure(
		measurables: List<Measurable>,
		constraints: Constraints
	): MeasureResult {
		if (descriptors.isEmpty()) {
			state.viewportHeight = constraints.minHeight
			state.totalContentHeight = 0
			state.maxScrollOffset = 0
			state.scrollOffset = 0
			return layout(constraints.minWidth, constraints.minHeight) {}
		}

		val reserved = if (constraints.hasBoundedWidth && constraints.maxWidth > scrollbarReserve) scrollbarReserve else 0
		val childMaxWidth = if (constraints.hasBoundedWidth) (constraints.maxWidth - reserved).coerceAtLeast(0) else Constraints.Infinity
		val childConstraints = Constraints(minWidth = 0, maxWidth = childMaxWidth, minHeight = 0, maxHeight = Constraints.Infinity)

		val placeables = ArrayList<Placeable>(measurables.size)
		var maxChildWidth = 0
		for (i in measurables.indices) {
			val p = measurables[i].measure(childConstraints)
			placeables.add(p)
			maxChildWidth = max(maxChildWidth, p.width)
			val descIdx = startIndex + i
			if (descIdx in descriptors.indices) {
				state.measuredHeights[descriptors[descIdx].resolvedKey] = p.height
			}
		}

		// Recompute total height and exact item Y offsets with newly measured heights
		val offsets = IntArray(descriptors.size)
		var totalHeight = 0
		for (i in descriptors.indices) {
			offsets[i] = totalHeight
			val h = state.measuredHeights[descriptors[i].resolvedKey] ?: state.estimatedItemHeight
			totalHeight += h + if (i < descriptors.lastIndex) itemSpacing else 0
		}

		val viewportWidth = constraints.constrainWidth(maxChildWidth + reserved)
		val viewportHeight = constraints.constrainHeight(totalHeight)
		val hasScrollbar = totalHeight > viewportHeight
		val usableWidth = if (hasScrollbar) (viewportWidth - reserved).coerceAtLeast(0) else viewportWidth

		state.viewportHeight = viewportHeight
		state.totalContentHeight = totalHeight
		val maxScroll = (totalHeight - viewportHeight).coerceAtLeast(0)
		state.maxScrollOffset = maxScroll
		if (state.scrollOffset > maxScroll) {
			state.scrollOffset = maxScroll
		}
		val scroll = state.scrollOffset

		return layout(viewportWidth, viewportHeight) {
			for (i in placeables.indices) {
				val descIdx = startIndex + i
				if (descIdx !in offsets.indices) continue
				val p = placeables[i]
				val xPos = horizontalAlignment.align(p.width, usableWidth)
				p.place(xPos, offsets[descIdx] - scroll)
			}
		}
	}
}
