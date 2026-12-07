package dev.pandasystems.pandalib.ui.modifier

import dev.pandasystems.pandalib.ui.node.Measurable
import dev.pandasystems.pandalib.ui.node.MeasureResult
import dev.pandasystems.pandalib.ui.node.MeasureScope
import dev.pandasystems.pandalib.ui.unit.Alignment
import dev.pandasystems.pandalib.ui.unit.Constraints
import dev.pandasystems.pandalib.ui.unit.IntOffset
import dev.pandasystems.pandalib.ui.unit.IntSize
import dev.pandasystems.pandalib.ui.unit.PaddingValues
import kotlin.math.roundToInt

fun Modifier.padding(all: Int): Modifier = this then PaddingModifier(all, all, all, all)

fun Modifier.padding(horizontal: Int = 0, vertical: Int = 0): Modifier =
	this then PaddingModifier(horizontal, vertical, horizontal, vertical)

fun Modifier.padding(
	left: Int = 0,
	top: Int = 0,
	right: Int = 0,
	bottom: Int = 0
): Modifier = this then PaddingModifier(left, top, right, bottom)

fun Modifier.padding(paddingValues: PaddingValues): Modifier = this then PaddingModifier(
	left = paddingValues.calculateLeftPadding(),
	top = paddingValues.calculateTopPadding(),
	right = paddingValues.calculateRightPadding(),
	bottom = paddingValues.calculateBottomPadding()
)

fun Modifier.size(size: Int): Modifier = size(size, size)

fun Modifier.size(width: Int, height: Int): Modifier = this then SizeModifier(
	minWidth = width,
	maxWidth = width,
	minHeight = height,
	maxHeight = height
)

fun Modifier.width(width: Int): Modifier = this then SizeModifier(
	minWidth = width,
	maxWidth = width
)

fun Modifier.height(height: Int): Modifier = this then SizeModifier(
	minHeight = height,
	maxHeight = height
)

fun Modifier.sizeIn(
	minWidth: Int = 0,
	maxWidth: Int = Constraints.Infinity,
	minHeight: Int = 0,
	maxHeight: Int = Constraints.Infinity
): Modifier = this then SizeModifier(
	minWidth = minWidth,
	maxWidth = maxWidth,
	minHeight = minHeight,
	maxHeight = maxHeight
)

fun Modifier.fillMaxWidth(fraction: Float = 1f): Modifier =
	this then FillModifier(FillDirection.Horizontal, fraction)

fun Modifier.fillMaxHeight(fraction: Float = 1f): Modifier =
	this then FillModifier(FillDirection.Vertical, fraction)

fun Modifier.fillMaxSize(fraction: Float = 1f): Modifier =
	this then FillModifier(FillDirection.Both, fraction)

fun Modifier.wrapContentSize(
	align: Alignment = Alignment.Center,
	unbounded: Boolean = false
): Modifier = this then WrapContentSizeModifier(align, unbounded)

fun Modifier.offset(x: Int = 0, y: Int = 0): Modifier =
	this then OffsetModifier { IntOffset(x, y) }

fun Modifier.offset(offset: () -> IntOffset): Modifier =
	this then DynamicOffsetModifier(offset)

internal data class PaddingModifier(
	val left: Int,
	val top: Int,
	val right: Int,
	val bottom: Int
) : LayoutModifier {
	init {
		require(left >= 0 && top >= 0 && right >= 0 && bottom >= 0) {
			"Padding must be non-negative ($left, $top, $right, $bottom)"
		}
	}

	override val debugName get() = "padding"
	override val debugProperties
		get() = when {
			left != right || top != bottom -> mapOf("left" to left, "top" to top, "right" to right, "bottom" to bottom)
			left == top -> mapOf("all" to left)
			else -> mapOf("horizontal" to left, "vertical" to top)
		}

	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val horizontal = left + right
		val vertical = top + bottom
		val placeable = measurable.measure(constraints.offset(-horizontal, -vertical))
		val width = constraints.constrainWidth(placeable.width + horizontal)
		val height = constraints.constrainHeight(placeable.height + vertical)
		return layout(width, height) {
			placeable.place(left, top)
		}
	}
}

private data class SizeModifier(
	val minWidth: Int = 0,
	val maxWidth: Int = Constraints.Infinity,
	val minHeight: Int = 0,
	val maxHeight: Int = Constraints.Infinity,
	val enforceIncoming: Boolean = true
) : LayoutModifier {
	override val debugName get() = "size"
	override val debugProperties
		get() = buildMap {
			if (minWidth == maxWidth) put("width", minWidth) else {
				if (minWidth > 0) put("minWidth", minWidth)
				if (maxWidth != Constraints.Infinity) put("maxWidth", maxWidth)
			}
			if (minHeight == maxHeight) put("height", minHeight) else {
				if (minHeight > 0) put("minHeight", minHeight)
				if (maxHeight != Constraints.Infinity) put("maxHeight", maxHeight)
			}
		}

	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val targetConstraints = Constraints(
			minWidth = minWidth.coerceAtLeast(0),
			maxWidth = maxWidth.coerceAtLeast(minWidth.coerceAtLeast(0)),
			minHeight = minHeight.coerceAtLeast(0),
			maxHeight = maxHeight.coerceAtLeast(minHeight.coerceAtLeast(0))
		)
		val resolved = if (enforceIncoming) {
			Constraints(
				minWidth = if (targetConstraints.minWidth > 0) targetConstraints.minWidth.coerceIn(constraints.minWidth, constraints.maxWidth) else constraints.minWidth,
				maxWidth = if (targetConstraints.maxWidth != Constraints.Infinity) targetConstraints.maxWidth.coerceIn(constraints.minWidth, constraints.maxWidth) else constraints.maxWidth,
				minHeight = if (targetConstraints.minHeight > 0) targetConstraints.minHeight.coerceIn(constraints.minHeight, constraints.maxHeight) else constraints.minHeight,
				maxHeight = if (targetConstraints.maxHeight != Constraints.Infinity) targetConstraints.maxHeight.coerceIn(constraints.minHeight, constraints.maxHeight) else constraints.maxHeight
			).let { c ->
				Constraints(
					minWidth = c.minWidth.coerceAtMost(c.maxWidth),
					maxWidth = c.maxWidth,
					minHeight = c.minHeight.coerceAtMost(c.maxHeight),
					maxHeight = c.maxHeight
				)
			}
		} else {
			targetConstraints
		}
		val placeable = measurable.measure(resolved)
		return layout(placeable.width, placeable.height) {
			placeable.place(0, 0)
		}
	}
}

/** Marks the modifiers that only move what is inside them. */
internal interface OffsetsContent

private enum class FillDirection { Horizontal, Vertical, Both }

private data class FillModifier(
	val direction: FillDirection,
	val fraction: Float
) : LayoutModifier {
	override val debugName
		get() = when (direction) {
			FillDirection.Horizontal -> "fillMaxWidth"
			FillDirection.Vertical -> "fillMaxHeight"
			FillDirection.Both -> "fillMaxSize"
		}
	override val debugProperties get() = mapOf("fraction" to fraction)

	init {
		require(fraction in 0f..1f) { "fraction ($fraction) must be in 0f..1f" }
	}

	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val minWidth: Int
		val maxWidth: Int
		if (constraints.hasBoundedWidth && direction != FillDirection.Vertical) {
			val w = (constraints.maxWidth * fraction).roundToInt().coerceIn(constraints.minWidth, constraints.maxWidth)
			minWidth = w
			maxWidth = w
		} else {
			minWidth = constraints.minWidth
			maxWidth = constraints.maxWidth
		}

		val minHeight: Int
		val maxHeight: Int
		if (constraints.hasBoundedHeight && direction != FillDirection.Horizontal) {
			val h = (constraints.maxHeight * fraction).roundToInt().coerceIn(constraints.minHeight, constraints.maxHeight)
			minHeight = h
			maxHeight = h
		} else {
			minHeight = constraints.minHeight
			maxHeight = constraints.maxHeight
		}

		val placeable = measurable.measure(Constraints(minWidth, maxWidth, minHeight, maxHeight))
		return layout(placeable.width, placeable.height) {
			placeable.place(0, 0)
		}
	}
}

private data class WrapContentSizeModifier(
	val align: Alignment,
	val unbounded: Boolean
) : LayoutModifier {
	override val debugName get() = "wrapContentSize"
	override val debugProperties get() = mapOf("align" to align, "unbounded" to unbounded)

	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val wrappedConstraints = Constraints(
			minWidth = 0,
			maxWidth = if (unbounded) Constraints.Infinity else constraints.maxWidth,
			minHeight = 0,
			maxHeight = if (unbounded) Constraints.Infinity else constraints.maxHeight
		)
		val placeable = measurable.measure(wrappedConstraints)
		val width = placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth)
		val height = placeable.height.coerceIn(constraints.minHeight, constraints.maxHeight)
		return layout(width, height) {
			val position = align.align(IntSize(placeable.width, placeable.height), IntSize(width, height))
			placeable.place(position)
		}
	}
}

private class OffsetModifier(
	private val offsetProvider: () -> IntOffset
) : LayoutModifier, OffsetsContent {
	private val cached = offsetProvider()

	override val debugName get() = "offset"
	override val debugProperties get() = mapOf("x" to cached.x, "y" to cached.y)

	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val placeable = measurable.measure(constraints)
		return layout(placeable.width, placeable.height) {
			placeable.place(cached)
		}
	}

	override fun equals(other: Any?): Boolean = other is OffsetModifier && cached == other.cached
	override fun hashCode(): Int = cached.hashCode()
}

private class DynamicOffsetModifier(
	private val offsetProvider: () -> IntOffset
) : LayoutModifier, OffsetsContent {
	override val debugName get() = "offset"
	override val debugProperties get() = offsetProvider().let { mapOf("x" to it.x, "y" to it.y) }

	override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
		val placeable = measurable.measure(constraints)
		return layout(placeable.width, placeable.height) {
			placeable.place(offsetProvider())
		}
	}
}
