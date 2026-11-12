package dev.pandasystems.pandalib.ui.components.display

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import dev.pandasystems.pandalib.ui.render.MinecraftTextMeasurer
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.render.TextMeasurer
import dev.pandasystems.pandalib.ui.unit.Constraints
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.util.FormattedCharSequence

private object TextTypeKey

fun UiScope.Text(
	text: String,
	modifier: Modifier = Modifier,
	color: Int = PandaTheme.Colors.TextPrimary,
	shadow: Boolean = true,
	softWrap: Boolean = true,
	maxLines: Int = Int.MAX_VALUE,
	lineSpacing: Int = 2,
	textMeasurer: TextMeasurer = MinecraftTextMeasurer
) {
	Text(
		text = Component.literal(text),
		modifier = modifier,
		color = color,
		shadow = shadow,
		softWrap = softWrap,
		maxLines = maxLines,
		lineSpacing = lineSpacing,
		textMeasurer = textMeasurer
	)
}

fun UiScope.Text(
	text: Component,
	modifier: Modifier = Modifier,
	color: Int = PandaTheme.Colors.TextPrimary,
	shadow: Boolean = true,
	softWrap: Boolean = true,
	maxLines: Int = Int.MAX_VALUE,
	lineSpacing: Int = 2,
	textMeasurer: TextMeasurer = MinecraftTextMeasurer
) {
	val policy = remember(text, softWrap, maxLines, lineSpacing, textMeasurer) {
		TextMeasurePolicy(
			component = text,
			softWrap = softWrap,
			maxLines = maxLines,
			lineSpacing = lineSpacing,
			textMeasurer = textMeasurer
		)
	}
	emitNode(
		typeKey = TextTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) { node ->
		node.drawCallback = {
			val lines = policy.lastLines
			val lineStep = textMeasurer.lineHeight + lineSpacing
			var y = 0
			for (line in lines) {
				if (y + textMeasurer.lineHeight > size.height && size.height > 0 && y > 0) break
				drawText(line, 0, y, color, shadow)
				y += lineStep
			}
		}
	}
}

private class TextMeasurePolicy(
	private val component: Component,
	private val softWrap: Boolean,
	private val maxLines: Int,
	private val lineSpacing: Int,
	private val textMeasurer: TextMeasurer
) : MeasurePolicy {
	var lastLines: List<FormattedCharSequence> = emptyList()
		private set

	override fun dev.pandasystems.pandalib.ui.node.MeasureScope.measure(
		measurables: List<dev.pandasystems.pandalib.ui.node.Measurable>,
		constraints: Constraints
	): dev.pandasystems.pandalib.ui.node.MeasureResult {
		val lines = computeLines(constraints)
		lastLines = lines

		val naturalWidth = if (lines.isEmpty()) {
			0
		} else {
			lines.maxOf { line ->
				// FormattedCharSequence doesn't go through String overload; measure component when unwrapped
				if (lines.size == 1 && (!softWrap || !constraints.hasBoundedWidth)) {
					textMeasurer.width(component)
				} else {
					measureLineWidth(line)
				}
			}
		}

		val lineCount = lines.size.coerceAtLeast(1)
		val naturalHeight = if (component.string.isEmpty() && lines.isEmpty()) {
			textMeasurer.lineHeight
		} else {
			lineCount * textMeasurer.lineHeight + (lineCount - 1).coerceAtLeast(0) * lineSpacing
		}

		val width = constraints.constrainWidth(naturalWidth)
		val height = constraints.constrainHeight(naturalHeight)
		return layout(width, height) {}
	}

	private fun computeLines(constraints: Constraints): List<FormattedCharSequence> {
		if (!softWrap || !constraints.hasBoundedWidth) {
			return listOf(component.visualOrderText)
		}
		val wrapWidth = constraints.maxWidth.coerceAtLeast(1)
		val splitLines = textMeasurer.split(component as FormattedText, wrapWidth)
		return if (maxLines in 1 until splitLines.size) {
			splitLines.subList(0, maxLines)
		} else if (splitLines.isEmpty()) {
			listOf(component.visualOrderText)
		} else {
			splitLines
		}
	}

	private fun measureLineWidth(sequence: FormattedCharSequence): Int {
		val sb = StringBuilder()
		sequence.accept { _, _, codePoint ->
			sb.appendCodePoint(codePoint)
			true
		}
		return textMeasurer.width(sb.toString())
	}
}
