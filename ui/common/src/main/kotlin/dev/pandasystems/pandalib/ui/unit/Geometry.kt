package dev.pandasystems.pandalib.ui.unit

import kotlin.math.max
import kotlin.math.min

data class IntSize(val width: Int, val height: Int) {
	companion object {
		val Zero = IntSize(0, 0)
	}
}

data class IntOffset(val x: Int, val y: Int) {
	operator fun plus(other: IntOffset): IntOffset = IntOffset(x + other.x, y + other.y)
	operator fun minus(other: IntOffset): IntOffset = IntOffset(x - other.x, y - other.y)
	operator fun unaryMinus(): IntOffset = IntOffset(-x, -y)

	companion object {
		val Zero = IntOffset(0, 0)
	}
}

data class IntRect(
	val left: Int,
	val top: Int,
	val right: Int,
	val bottom: Int
) {
	val width: Int get() = (right - left).coerceAtLeast(0)
	val height: Int get() = (bottom - top).coerceAtLeast(0)
	val isEmpty: Boolean get() = left >= right || top >= bottom

	fun contains(x: Int, y: Int): Boolean = x in left until right && y in top until bottom
	fun contains(x: Double, y: Double): Boolean = x >= left && x < right && y >= top && y < bottom

	fun translate(dx: Int, dy: Int): IntRect = IntRect(left + dx, top + dy, right + dx, bottom + dy)

	fun intersect(other: IntRect): IntRect {
		val l = max(left, other.left)
		val t = max(top, other.top)
		val r = min(right, other.right)
		val b = min(bottom, other.bottom)
		return if (l >= r || t >= b) Zero else IntRect(l, t, r, b)
	}

	companion object {
		val Zero = IntRect(0, 0, 0, 0)

		fun fromSize(x: Int, y: Int, width: Int, height: Int): IntRect =
			IntRect(x, y, x + width, y + height)
	}
}

data class Constraints(
	val minWidth: Int = 0,
	val maxWidth: Int = Infinity,
	val minHeight: Int = 0,
	val maxHeight: Int = Infinity
) {
	init {
		require(minWidth >= 0) { "minWidth ($minWidth) must be >= 0" }
		require(minHeight >= 0) { "minHeight ($minHeight) must be >= 0" }
		require(maxWidth >= minWidth) { "maxWidth ($maxWidth) must be >= minWidth ($minWidth)" }
		require(maxHeight >= minHeight) { "maxHeight ($maxHeight) must be >= minHeight ($minHeight)" }
	}

	val hasBoundedWidth: Boolean get() = maxWidth != Infinity
	val hasBoundedHeight: Boolean get() = maxHeight != Infinity
	val hasFixedWidth: Boolean get() = minWidth == maxWidth
	val hasFixedHeight: Boolean get() = minHeight == maxHeight
	val isZero: Boolean get() = maxWidth == 0 || maxHeight == 0

	fun constrainWidth(width: Int): Int = width.coerceIn(minWidth, maxWidth)
	fun constrainHeight(height: Int): Int = height.coerceIn(minHeight, maxHeight)

	fun constrain(size: IntSize): IntSize = IntSize(
		width = constrainWidth(size.width),
		height = constrainHeight(size.height)
	)

	fun constrain(other: Constraints): Constraints = Constraints(
		minWidth = other.minWidth.coerceIn(minWidth, maxWidth),
		maxWidth = other.maxWidth.coerceIn(minWidth, maxWidth),
		minHeight = other.minHeight.coerceIn(minHeight, maxHeight),
		maxHeight = other.maxHeight.coerceIn(minHeight, maxHeight)
	)

	fun offset(horizontal: Int = 0, vertical: Int = 0): Constraints = Constraints(
		minWidth = (minWidth + horizontal).coerceAtLeast(0),
		maxWidth = addMaxWithMinimum(maxWidth, horizontal),
		minHeight = (minHeight + vertical).coerceAtLeast(0),
		maxHeight = addMaxWithMinimum(maxHeight, vertical)
	)

	companion object {
		const val Infinity = Int.MAX_VALUE

		fun fixed(width: Int, height: Int): Constraints {
			require(width >= 0 && height >= 0) { "fixed size must be >= 0 ($width x $height)" }
			return Constraints(width, width, height, height)
		}

		fun fixedWidth(width: Int): Constraints {
			require(width >= 0) { "fixedWidth must be >= 0 ($width)" }
			return Constraints(minWidth = width, maxWidth = width)
		}

		fun fixedHeight(height: Int): Constraints {
			require(height >= 0) { "fixedHeight must be >= 0 ($height)" }
			return Constraints(minHeight = height, maxHeight = height)
		}

		private fun addMaxWithMinimum(max: Int, value: Int): Int {
			if (max == Infinity) return Infinity
			val result = max + value
			return result.coerceAtLeast(0)
		}
	}
}
