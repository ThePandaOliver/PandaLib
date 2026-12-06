package dev.pandasystems.pandalib.ui.render

/** Measures text for layout. Each platform supplies its font's metrics. */
interface TextMeasurer {
	val lineHeight: Int

	/** The width of [text] drawn in one style. */
	fun width(text: String, bold: Boolean = false): Int
}

fun TextMeasurer.width(text: UiText): Int = text.chars.sumOf { width(Character.toString(it.codePoint), it.style.bold) }

/** Breaks [text] into lines no wider than [maxWidth], at spaces where it can and inside a word where it must. */
fun TextMeasurer.wrap(text: UiText, maxWidth: Int): List<UiText> {
	val lines = ArrayList<UiText>()
	var line = ArrayList<StyledChar>()
	var lineWidth = 0
	var wordStart = 0

	fun flush() {
		lines.add(UiText.ofChars(line))
		line = ArrayList()
		lineWidth = 0
		wordStart = 0
	}

	for (char in text.chars) {
		if (char.codePoint == '\n'.code) {
			flush()
			continue
		}
		val step = width(Character.toString(char.codePoint), char.style.bold)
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
				lineWidth = word.sumOf { width(Character.toString(it.codePoint), it.style.bold) }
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

/** A rough measure for when no platform has installed its font: every character is [charWidth] wide. */
class MonospaceTextMeasurer(private val charWidth: Int = 6, override val lineHeight: Int = 9) : TextMeasurer {
	override fun width(text: String, bold: Boolean): Int = text.codePointCount(0, text.length) * (charWidth + if (bold) 1 else 0)
}
