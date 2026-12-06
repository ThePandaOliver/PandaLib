package dev.pandasystems.pandalib.ui.preview.window

import dev.pandasystems.pandalib.ui.render.TextMeasurer
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence
import java.awt.image.BufferedImage

/** One character of formatted text with the style it carries. */
internal class StyledChar(val codePoint: Int, val style: Style)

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

	fun advance(sequence: List<StyledChar>): Int = sequence.sumOf { advance(it.codePoint, it.style.isBold) }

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

	fun chars(text: FormattedCharSequence): List<StyledChar> {
		val out = ArrayList<StyledChar>()
		text.accept { _, style, codePoint -> out.add(StyledChar(codePoint, style)); true }
		return out
	}

	fun chars(text: FormattedText): List<StyledChar> {
		val out = ArrayList<StyledChar>()
		text.visit({ style, content ->
			content.codePoints().forEach { out.add(StyledChar(it, style)) }
			java.util.Optional.empty<Unit>()
		}, Style.EMPTY)
		return out
	}

	fun sequence(chars: List<StyledChar>): FormattedCharSequence = FormattedCharSequence { sink ->
		for ((index, char) in chars.withIndex()) {
			if (!sink.accept(index, char.style, char.codePoint)) return@FormattedCharSequence false
		}
		true
	}

	override fun width(text: String): Int = text.codePoints().toArray().sumOf { advance(it) }

	override fun width(text: Component): Int = advance(chars(text))

	override fun split(text: FormattedText, maxWidth: Int): List<FormattedCharSequence> {
		val lines = ArrayList<FormattedCharSequence>()
		var line = ArrayList<StyledChar>()
		var lineWidth = 0
		var wordStart = 0 // where the current word begins in `line`

		fun flush() {
			lines.add(sequence(line))
			line = ArrayList()
			lineWidth = 0
			wordStart = 0
		}

		for (char in chars(text)) {
			if (char.codePoint == '\n'.code) {
				flush()
				continue
			}
			val step = advance(char.codePoint, char.style.isBold)
			if (lineWidth + step > maxWidth && line.isNotEmpty()) {
				if (char.codePoint == ' '.code) {
					flush()
					continue
				}
				if (wordStart > 0) {
					// Move the unfinished word to the next line.
					val word = line.subList(wordStart, line.size).toList()
					line = ArrayList(line.subList(0, wordStart))
					flush()
					line.addAll(word)
					lineWidth = advance(word)
				} else {
					flush()
				}
			}
			line.add(char)
			lineWidth += step
			if (char.codePoint == ' '.code) wordStart = line.size
		}
		if (line.isNotEmpty() || lines.isEmpty()) flush()
		return lines
	}
}
