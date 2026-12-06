package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.render.StyledChar
import dev.pandasystems.pandalib.ui.render.TextMeasurer
import java.awt.image.BufferedImage

/**
 * Minecraft's default font, read from `ascii.png` the way the game does: a glyph is as wide as its rightmost pixel
 * plus a one pixel gap. Characters outside ASCII are drawn as `?`.
 */
internal object PreviewFont : TextMeasurer {
	private const val CELL = 8
	private const val SPACE_ADVANCE = 4
	private const val FALLBACK = '?'.code

	override val lineHeight: Int get() = 9

	private val atlas: BufferedImage by lazy {
		PreviewAssets.image("minecraft", "textures/font/ascii.png")
			?: error("Minecraft's font texture is not on the class path, so the preview has nothing to draw text with.")
	}

	private val glyphWidths = HashMap<Int, Int>()
	private val tinted = HashMap<Long, BufferedImage>()

	private fun glyphCode(codePoint: Int) = if (codePoint in 33..126) codePoint else FALLBACK

	private fun glyphWidth(codePoint: Int): Int = glyphWidths.getOrPut(glyphCode(codePoint)) {
		val code = glyphCode(codePoint)
		val x0 = (code % 16) * CELL
		val y0 = (code / 16) * CELL
		var width = 0
		for (x in 0 until CELL) for (y in 0 until CELL) {
			if ((atlas.getRGB(x0 + x, y0 + y) ushr 24) != 0) width = x + 1
		}
		width
	}

	fun advance(codePoint: Int, bold: Boolean = false): Int =
		if (codePoint == ' '.code) SPACE_ADVANCE else glyphWidth(codePoint) + 1 + if (bold) 1 else 0

	fun advance(chars: List<StyledChar>): Int = chars.sumOf { advance(it.codePoint, it.style.bold) }

	/** The glyph of [codePoint] in [argb], or null for a space. */
	fun glyph(codePoint: Int, argb: Int): BufferedImage? {
		if (codePoint == ' '.code) return null
		val code = glyphCode(codePoint)
		return tinted.getOrPut((code.toLong() shl 32) or (argb.toLong() and 0xFFFFFFFFL)) {
			val width = glyphWidth(code).coerceAtLeast(1)
			val image = BufferedImage(width, CELL, BufferedImage.TYPE_INT_ARGB)
			val x0 = (code % 16) * CELL
			val y0 = (code / 16) * CELL
			val alpha = argb ushr 24
			for (x in 0 until width) for (y in 0 until CELL) {
				val source = atlas.getRGB(x0 + x, y0 + y)
				if ((source ushr 24) != 0) image.setRGB(x, y, (alpha shl 24) or (argb and 0xFFFFFF))
			}
			image
		}
	}

	override fun width(text: String, bold: Boolean): Int = text.codePoints().toArray().sumOf { advance(it, bold) }
}
