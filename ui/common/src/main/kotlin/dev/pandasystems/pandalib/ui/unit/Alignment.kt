package dev.pandasystems.pandalib.ui.unit

import kotlin.math.roundToInt

fun interface Alignment {
	fun align(size: IntSize, space: IntSize): IntOffset

	fun interface Horizontal {
		fun align(size: Int, space: Int): Int
	}

	fun interface Vertical {
		fun align(size: Int, space: Int): Int
	}

	companion object {
		val TopStart: Alignment = BiasAlignment(-1f, -1f)
		val TopCenter: Alignment = BiasAlignment(0f, -1f)
		val TopEnd: Alignment = BiasAlignment(1f, -1f)
		val CenterStart: Alignment = BiasAlignment(-1f, 0f)
		val Center: Alignment = BiasAlignment(0f, 0f)
		val CenterEnd: Alignment = BiasAlignment(1f, 0f)
		val BottomStart: Alignment = BiasAlignment(-1f, 1f)
		val BottomCenter: Alignment = BiasAlignment(0f, 1f)
		val BottomEnd: Alignment = BiasAlignment(1f, 1f)

		val Top: Vertical = BiasAlignment.Vertical(-1f)
		val CenterVertically: Vertical = BiasAlignment.Vertical(0f)
		val Bottom: Vertical = BiasAlignment.Vertical(1f)

		val Start: Horizontal = BiasAlignment.Horizontal(-1f)
		val CenterHorizontally: Horizontal = BiasAlignment.Horizontal(0f)
		val End: Horizontal = BiasAlignment.Horizontal(1f)
	}
}

data class BiasAlignment(
	val horizontalBias: Float,
	val verticalBias: Float
) : Alignment {
	override fun align(size: IntSize, space: IntSize): IntOffset {
		val centerX = (space.width - size.width) / 2f
		val centerY = (space.height - size.height) / 2f
		val x = (centerX * (1f + horizontalBias)).roundToInt()
		val y = (centerY * (1f + verticalBias)).roundToInt()
		return IntOffset(x, y)
	}

	data class Horizontal(val bias: Float) : Alignment.Horizontal {
		override fun align(size: Int, space: Int): Int {
			val center = (space - size) / 2f
			return (center * (1f + bias)).roundToInt()
		}
	}

	data class Vertical(val bias: Float) : Alignment.Vertical {
		override fun align(size: Int, space: Int): Int {
			val center = (space - size) / 2f
			return (center * (1f + bias)).roundToInt()
		}
	}
}
