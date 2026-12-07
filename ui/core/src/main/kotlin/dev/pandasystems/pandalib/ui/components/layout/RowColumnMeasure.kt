package dev.pandasystems.pandalib.ui.components.layout

import dev.pandasystems.pandalib.ui.node.Measurable
import dev.pandasystems.pandalib.ui.node.MeasureResult
import dev.pandasystems.pandalib.ui.node.MeasureScope
import dev.pandasystems.pandalib.ui.node.Placeable
import dev.pandasystems.pandalib.ui.unit.Constraints
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class LayoutOrientation {
	Horizontal,
	Vertical
}

internal data class RowColumnParentData(
	val weight: Float = 0f,
	val fill: Boolean = true,
	val crossAxisAlignment: CrossAxisAlignment? = null
)

internal fun interface CrossAxisAlignment {
	fun align(size: Int, space: Int): Int
}

internal fun MeasureScope.measureRowColumn(
	orientation: LayoutOrientation,
	measurables: List<Measurable>,
	constraints: Constraints,
	arrangementSpacing: Int,
	arrange: (totalSize: Int, sizes: IntArray, outPositions: IntArray) -> Unit,
	defaultCrossAlign: CrossAxisAlignment
): MeasureResult {
	if (measurables.isEmpty()) {
		return layout(constraints.minWidth, constraints.minHeight) {}
	}

	val mainMin = if (orientation == LayoutOrientation.Horizontal) constraints.minWidth else constraints.minHeight
	val mainMax = if (orientation == LayoutOrientation.Horizontal) constraints.maxWidth else constraints.maxHeight
	val crossMin = if (orientation == LayoutOrientation.Horizontal) constraints.minHeight else constraints.minWidth
	val crossMax = if (orientation == LayoutOrientation.Horizontal) constraints.maxHeight else constraints.maxWidth

	val count = measurables.size
	val placeables = arrayOfNulls<Placeable>(count)
	val childDataList = Array(count) { measurables[it].parentData as? RowColumnParentData }

	val totalSpacing = arrangementSpacing * (count - 1).coerceAtLeast(0)
	var fixedSpace = 0
	var weightSum = 0f
	var maxCross = 0

	// 1. Measure non-weighted children first
	for (i in 0 until count) {
		val data = childDataList[i]
		val weight = data?.weight ?: 0f
		if (weight > 0f) {
			weightSum += weight
		} else {
			val remaining = if (mainMax == Constraints.Infinity) {
				Constraints.Infinity
			} else {
				(mainMax - fixedSpace - totalSpacing).coerceAtLeast(0)
			}
			val childConstraints = createAxisConstraints(
				orientation = orientation,
				mainMin = 0,
				mainMax = remaining,
				crossMin = 0,
				crossMax = crossMax
			)
			val placeable = measurables[i].measure(childConstraints)
			placeables[i] = placeable
			val childMain = placeable.mainSize(orientation)
			val childCross = placeable.crossSize(orientation)
			fixedSpace += childMain
			maxCross = max(maxCross, childCross)
		}
	}

	// 2. Measure weighted children using remaining main-axis space
	if (weightSum > 0f) {
		val targetTotalMain = if (mainMax == Constraints.Infinity) {
			Constraints.Infinity
		} else {
			mainMax
		}
		val remainingForWeights = if (targetTotalMain == Constraints.Infinity) {
			Constraints.Infinity
		} else {
			(targetTotalMain - fixedSpace - totalSpacing).coerceAtLeast(0)
		}

		var allocatedWeightSpace = 0
		var remainingWeight = weightSum
		for (i in 0 until count) {
			val data = childDataList[i]
			val weight = data?.weight ?: 0f
			if (weight <= 0f) continue

			val childMainMax: Int
			val childMainMin: Int
			if (remainingForWeights == Constraints.Infinity) {
				childMainMin = 0
				childMainMax = Constraints.Infinity
			} else {
				val isLastWeighted = (remainingWeight - weight) <= 1e-4f
				val share = if (isLastWeighted) {
					(remainingForWeights - allocatedWeightSpace).coerceAtLeast(0)
				} else {
					((remainingForWeights * (weight / weightSum)).roundToInt())
						.coerceIn(0, (remainingForWeights - allocatedWeightSpace).coerceAtLeast(0))
				}
				allocatedWeightSpace += share
				remainingWeight -= weight
				childMainMax = share
				childMainMin = if (data?.fill != false) share else 0
			}

			val childConstraints = createAxisConstraints(
				orientation = orientation,
				mainMin = childMainMin,
				mainMax = childMainMax,
				crossMin = 0,
				crossMax = crossMax
			)
			val placeable = measurables[i].measure(childConstraints)
			placeables[i] = placeable
			fixedSpace += placeable.mainSize(orientation)
			maxCross = max(maxCross, placeable.crossSize(orientation))
		}
	}

	val mainSizes = IntArray(count) { placeables[it]!!.mainSize(orientation) }
	val occupiedMain = fixedSpace + totalSpacing
	val layoutMainSize = occupiedMain.coerceIn(mainMin, mainMax)
	val layoutCrossSize = maxCross.coerceIn(crossMin, crossMax)

	val mainPositions = IntArray(count)
	arrange(layoutMainSize, mainSizes, mainPositions)

	val layoutWidth = if (orientation == LayoutOrientation.Horizontal) layoutMainSize else layoutCrossSize
	val layoutHeight = if (orientation == LayoutOrientation.Horizontal) layoutCrossSize else layoutMainSize

	return layout(layoutWidth, layoutHeight) {
		for (i in 0 until count) {
			val placeable = placeables[i]!!
			val align = childDataList[i]?.crossAxisAlignment ?: defaultCrossAlign
			val crossPos = align.align(placeable.crossSize(orientation), layoutCrossSize)
			if (orientation == LayoutOrientation.Horizontal) {
				placeable.place(mainPositions[i], crossPos)
			} else {
				placeable.place(crossPos, mainPositions[i])
			}
		}
	}
}

private fun createAxisConstraints(
	orientation: LayoutOrientation,
	mainMin: Int,
	mainMax: Int,
	crossMin: Int,
	crossMax: Int
): Constraints = if (orientation == LayoutOrientation.Horizontal) {
	Constraints(minWidth = mainMin, maxWidth = mainMax, minHeight = crossMin, maxHeight = crossMax)
} else {
	Constraints(minWidth = crossMin, maxWidth = crossMax, minHeight = mainMin, maxHeight = mainMax)
}

private fun Placeable.mainSize(orientation: LayoutOrientation): Int =
	if (orientation == LayoutOrientation.Horizontal) width else height

private fun Placeable.crossSize(orientation: LayoutOrientation): Int =
	if (orientation == LayoutOrientation.Horizontal) height else width
