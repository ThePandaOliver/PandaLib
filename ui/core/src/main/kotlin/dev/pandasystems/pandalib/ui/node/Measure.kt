package dev.pandasystems.pandalib.ui.node

import dev.pandasystems.pandalib.ui.unit.Constraints
import dev.pandasystems.pandalib.ui.unit.IntOffset
import dev.pandasystems.pandalib.ui.unit.IntSize

interface Measurable {
	val parentData: Any?
	fun measure(constraints: Constraints): Placeable
}

abstract class Placeable {
	var width: Int = 0
		protected set
	var height: Int = 0
		protected set
	var measuredSize: IntSize = IntSize.Zero
		protected set

	internal var position: IntOffset = IntOffset.Zero
		private set

	protected fun setMeasuredSize(width: Int, height: Int) {
		val w = width.coerceAtLeast(0)
		val h = height.coerceAtLeast(0)
		this.width = w
		this.height = h
		this.measuredSize = IntSize(w, h)
	}

	open fun placeAt(x: Int, y: Int) {
		position = IntOffset(x, y)
	}
}

interface MeasureResult {
	val width: Int
	val height: Int
	fun placeChildren()
}

interface MeasureScope {
	fun layout(
		width: Int,
		height: Int,
		placementBlock: PlacementScope.() -> Unit = {}
	): MeasureResult = object : MeasureResult {
		override val width: Int = width.coerceAtLeast(0)
		override val height: Int = height.coerceAtLeast(0)
		override fun placeChildren() {
			DefaultPlacementScope.placementBlock()
		}
	}
}

open class PlacementScope {
	fun Placeable.place(x: Int, y: Int) {
		placeAt(x, y)
	}

	fun Placeable.place(position: IntOffset) {
		placeAt(position.x, position.y)
	}
}

internal object DefaultPlacementScope : PlacementScope()
internal object DefaultMeasureScope : MeasureScope

fun interface MeasurePolicy {
	fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult
}
