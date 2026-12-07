package dev.pandasystems.pandalib.ui.render

/** How a run of text looks. [color] is `0xRRGGBB`, or null for the colour the text is drawn with. */
data class TextStyle(
	val color: Int? = null,
	val bold: Boolean = false,
	val italic: Boolean = false,
	val underlined: Boolean = false,
	val strikethrough: Boolean = false
) {
	companion object {
		val Plain = TextStyle()
	}
}

/** One character with its style. */
class StyledChar(val codePoint: Int, val style: TextStyle)

/** Text made of runs that can each have their own [TextStyle]. The UI's own type, so it needs no game classes. */
class UiText private constructor(val chars: List<StyledChar>) {
	val plain: String get() = buildString { chars.forEach { appendCodePoint(it.codePoint) } }
	val isEmpty: Boolean get() = chars.isEmpty()

	/** The text as runs of one style each, in order. */
	val spans: List<Pair<String, TextStyle>>
		get() {
			val out = ArrayList<Pair<String, TextStyle>>()
			var builder = StringBuilder()
			var style: TextStyle? = null
			for (char in chars) {
				if (style != null && style != char.style) {
					out.add(builder.toString() to style)
					builder = StringBuilder()
				}
				style = char.style
				builder.appendCodePoint(char.codePoint)
			}
			if (style != null) out.add(builder.toString() to style)
			return out
		}

	operator fun plus(other: UiText) = UiText(chars + other.chars)

	override fun toString() = plain
	override fun equals(other: Any?) = other is UiText && plain == other.plain && spans == other.spans
	override fun hashCode() = plain.hashCode()

	companion object {
		val Empty = UiText(emptyList())

		fun of(text: String, style: TextStyle = TextStyle.Plain) =
			UiText(text.codePoints().toArray().map { StyledChar(it, style) })

		fun ofChars(chars: List<StyledChar>) = UiText(chars)

		/** Joins runs: `UiText.of("Hello ") + UiText.of("world", TextStyle(bold = true))` reads the same. */
		fun of(vararg parts: UiText) = parts.fold(Empty) { acc, part -> acc + part }
	}
}
