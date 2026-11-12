package dev.pandasystems.pandalib.ui.unit

interface PaddingValues {
	fun calculateLeftPadding(): Int
	fun calculateTopPadding(): Int
	fun calculateRightPadding(): Int
	fun calculateBottomPadding(): Int

	val horizontal: Int get() = calculateLeftPadding() + calculateRightPadding()
	val vertical: Int get() = calculateTopPadding() + calculateBottomPadding()
}

data class PaddingValuesImpl(
	val left: Int = 0,
	val top: Int = 0,
	val right: Int = 0,
	val bottom: Int = 0
) : PaddingValues {
	init {
		require(left >= 0 && top >= 0 && right >= 0 && bottom >= 0) {
			"Padding must be non-negative ($left, $top, $right, $bottom)"
		}
	}

	override fun calculateLeftPadding(): Int = left
	override fun calculateTopPadding(): Int = top
	override fun calculateRightPadding(): Int = right
	override fun calculateBottomPadding(): Int = bottom
}

fun PaddingValues(all: Int): PaddingValues = PaddingValuesImpl(all, all, all, all)

fun PaddingValues(horizontal: Int = 0, vertical: Int = 0): PaddingValues =
	PaddingValuesImpl(horizontal, vertical, horizontal, vertical)

fun PaddingValues(
	left: Int = 0,
	top: Int = 0,
	right: Int = 0,
	bottom: Int = 0
): PaddingValues = PaddingValuesImpl(left, top, right, bottom)
