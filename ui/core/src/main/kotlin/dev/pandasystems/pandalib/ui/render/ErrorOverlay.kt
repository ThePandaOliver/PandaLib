package dev.pandasystems.pandalib.ui.render

private const val Margin = 4

/** Shows [error] and its stack trace over an area of [width] by [height], without needing a composition. */
fun DrawScope.drawErrorOverlay(
	error: Throwable,
	width: Int,
	height: Int,
	textMeasurer: TextMeasurer = UiPlatform.textMeasurer
) {
	fillRect(0, 0, width, height, 0xE0200000.toInt())
	val lineHeight = textMeasurer.lineHeight + 1
	var y = Margin

	fun line(text: String, color: Int): Boolean {
		if (y + lineHeight > height - Margin) return false
		drawText(text, Margin, y, color, shadow = false)
		y += lineHeight
		return true
	}

	line("The UI crashed. Save a fix to reload it.", 0xFFFF5555.toInt())
	y += Margin
	val available = width - Margin * 2
	for (raw in error.stackTraceToString().lineSequence()) {
		var rest = raw.replace("\t", "    ").trimEnd()
		while (rest.isNotEmpty()) {
			var end = rest.length
			while (end > 1 && textMeasurer.width(rest.substring(0, end), false) > available) end--
			if (!line(rest.substring(0, end), -1)) return
			rest = rest.substring(end)
		}
	}
}
