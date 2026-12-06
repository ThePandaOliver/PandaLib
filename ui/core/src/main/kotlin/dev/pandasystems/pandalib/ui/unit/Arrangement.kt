package dev.pandasystems.pandalib.ui.unit

import kotlin.math.roundToInt

object Arrangement {
	interface Horizontal {
		val spacing: Int get() = 0
		fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray)
	}

	interface Vertical {
		val spacing: Int get() = 0
		fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray)
	}

	interface HorizontalOrVertical : Horizontal, Vertical {
		override val spacing: Int get() = 0
	}

	val Start: Horizontal = object : Horizontal {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			placeLeftOrTop(sizes, outPositions)
		}
	}

	val End: Horizontal = object : Horizontal {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			placeRightOrBottom(totalSize, sizes, outPositions)
		}
	}

	val Top: Vertical = object : Vertical {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			placeLeftOrTop(sizes, outPositions)
		}
	}

	val Bottom: Vertical = object : Vertical {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			placeRightOrBottom(totalSize, sizes, outPositions)
		}
	}

	val Center: HorizontalOrVertical = object : HorizontalOrVertical {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			val consumed = sizes.sum()
			var current = ((totalSize - consumed) / 2f).roundToInt()
			for (i in sizes.indices) {
				outPositions[i] = current
				current += sizes[i]
			}
		}
	}

	val SpaceBetween: HorizontalOrVertical = object : HorizontalOrVertical {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			if (sizes.isEmpty()) return
			if (sizes.size == 1) {
				outPositions[0] = 0
				return
			}
			val consumed = sizes.sum()
			val gap = (totalSize - consumed).toFloat() / (sizes.size - 1)
			var current = 0f
			for (i in sizes.indices) {
				outPositions[i] = current.roundToInt()
				current += sizes[i] + gap
			}
		}
	}

	val SpaceEvenly: HorizontalOrVertical = object : HorizontalOrVertical {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			if (sizes.isEmpty()) return
			val consumed = sizes.sum()
			val gap = (totalSize - consumed).toFloat() / (sizes.size + 1)
			var current = gap
			for (i in sizes.indices) {
				outPositions[i] = current.roundToInt()
				current += sizes[i] + gap
			}
		}
	}

	val SpaceAround: HorizontalOrVertical = object : HorizontalOrVertical {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			if (sizes.isEmpty()) return
			val consumed = sizes.sum()
			val gap = (totalSize - consumed).toFloat() / sizes.size
			var current = gap / 2f
			for (i in sizes.indices) {
				outPositions[i] = current.roundToInt()
				current += sizes[i] + gap
			}
		}
	}

	fun spacedBy(space: Int): HorizontalOrVertical = SpacedAligned(space) { size, spaceAvailable ->
		BiasAlignment.Horizontal(-1f).align(size, spaceAvailable)
	}

	fun spacedBy(space: Int, alignment: Alignment.Horizontal): Horizontal =
		SpacedAligned(space) { size, spaceAvailable -> alignment.align(size, spaceAvailable) }

	fun spacedBy(space: Int, alignment: Alignment.Vertical): Vertical =
		SpacedAligned(space) { size, spaceAvailable -> alignment.align(size, spaceAvailable) }

	fun aligned(alignment: Alignment.Horizontal): Horizontal = SpacedAligned(0) { size, spaceAvailable ->
		alignment.align(size, spaceAvailable)
	}

	fun aligned(alignment: Alignment.Vertical): Vertical = SpacedAligned(0) { size, spaceAvailable ->
		alignment.align(size, spaceAvailable)
	}

	private class SpacedAligned(
		override val spacing: Int,
		private val alignment: (size: Int, space: Int) -> Int
	) : HorizontalOrVertical {
		override fun arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
			if (sizes.isEmpty()) return
			var current = 0
			var lastIndex = -1
			for (i in sizes.indices) {
				outPositions[i] = current
				current += sizes[i] + spacing
				lastIndex = i
			}
			val occupied = if (lastIndex >= 0) current - spacing else 0
			val offset = alignment(occupied, totalSize)
			if (offset != 0) {
				for (i in sizes.indices) {
					outPositions[i] += offset
				}
			}
		}
	}

	private fun placeLeftOrTop(sizes: IntArray, outPositions: IntArray) {
		var current = 0
		for (i in sizes.indices) {
			outPositions[i] = current
			current += sizes[i]
		}
	}

	private fun placeRightOrBottom(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
		val consumed = sizes.sum()
		var current = totalSize - consumed
		for (i in sizes.indices) {
			outPositions[i] = current
			current += sizes[i]
		}
	}
}
