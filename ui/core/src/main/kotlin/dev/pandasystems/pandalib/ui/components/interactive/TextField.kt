package dev.pandasystems.pandalib.ui.components.interactive

import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.Keys
import dev.pandasystems.pandalib.ui.render.UiCursor
import dev.pandasystems.pandalib.ui.dsl.LocalTextClipboard
import dev.pandasystems.pandalib.ui.dsl.LocalTextMeasurer
import dev.pandasystems.pandalib.ui.components.layout.Box
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.KeyInputEvent
import dev.pandasystems.pandalib.ui.input.PointerEvent
import dev.pandasystems.pandalib.ui.input.focusable
import dev.pandasystems.pandalib.ui.input.onCharEvent
import dev.pandasystems.pandalib.ui.input.onKeyEvent
import dev.pandasystems.pandalib.ui.input.pointerInput
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.modifier.background
import dev.pandasystems.pandalib.ui.modifier.border
import dev.pandasystems.pandalib.ui.modifier.clipToBounds
import dev.pandasystems.pandalib.ui.modifier.drawBehind
import dev.pandasystems.pandalib.ui.modifier.padding
import dev.pandasystems.pandalib.ui.modifier.sizeIn
import dev.pandasystems.pandalib.ui.render.PandaTheme
import dev.pandasystems.pandalib.ui.render.TextMeasurer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.max
import kotlin.math.min

interface TextClipboard {
	fun getText(): String
	fun setText(text: String)
}

/** What a text field accepts, the same characters the game's chat does. */
private fun isAllowedChar(codePoint: Int) = codePoint != 167 && codePoint >= ' '.code && codePoint != 127

private fun filterText(text: String) = buildString { text.codePoints().filter(::isAllowedChar).forEach { appendCodePoint(it) } }

private class TextFieldController {
	var scrollX: Int = 0
	var draggingSelection: Boolean = false
}

private const val DEFAULT_TEXT_FIELD_WIDTH = 160
private const val DEFAULT_TEXT_FIELD_HEIGHT = 20

@Composable
fun UiScope.TextField(
	value: String,
	onValueChange: (String) -> Unit,
	modifier: Modifier = Modifier,
	placeholder: String? = null,
	enabled: Boolean = true,
	maxLength: Int = Int.MAX_VALUE,
	textColor: Int = PandaTheme.Colors.TextPrimary,
	placeholderColor: Int = PandaTheme.Colors.TextSecondary,
	backgroundColor: Int = PandaTheme.Colors.InputBackground,
	selectionColor: Int = PandaTheme.Colors.Selection,
	clipboard: TextClipboard = LocalTextClipboard.current,
	textMeasurer: TextMeasurer = LocalTextMeasurer.current
) {
	Box(modifier = modifier, propagateMinConstraints = true) {
		var focused by remember { mutableStateOf(false) }
		var cursor by remember { mutableStateOf(value.length) }
		var selectionAnchor by remember { mutableStateOf(value.length) }
		val controller = remember { TextFieldController() }

		val safeCursor = cursor.coerceIn(0, value.length)
		val safeAnchor = selectionAnchor.coerceIn(0, value.length)
		if (safeCursor != cursor) cursor = safeCursor
		if (safeAnchor != selectionAnchor) selectionAnchor = safeAnchor

		fun selStart(): Int = min(cursor, selectionAnchor)
		fun selEnd(): Int = max(cursor, selectionAnchor)
		fun hasSelection(): Boolean = cursor != selectionAnchor

		fun setCursorPos(pos: Int, extendSelection: Boolean) {
			val clamped = pos.coerceIn(0, value.length)
			cursor = clamped
			if (!extendSelection) {
				selectionAnchor = clamped
			}
		}

		fun replaceSelection(replacement: String) {
			val s = selStart()
			val e = selEnd()
			val before = value.substring(0, s)
			val after = value.substring(e)
			val available = (maxLength - (before.length + after.length)).coerceAtLeast(0)
			val inserted = if (replacement.length > available) replacement.substring(0, available) else replacement
			val next = before + inserted + after
			val nextCursor = s + inserted.length
			cursor = nextCursor
			selectionAnchor = nextCursor
			if (next != value) {
				onValueChange(next)
			}
		}

		fun findIndexAtX(localX: Double): Int {
			val target = (localX + controller.scrollX).toInt().coerceAtLeast(0)
			var bestIdx = 0
			var bestDist = target
			for (i in 1..value.length) {
				val w = textMeasurer.width(value.substring(0, i))
				val d = kotlin.math.abs(w - target)
				if (d < bestDist) {
					bestDist = d
					bestIdx = i
				}
			}
			return bestIdx
		}

		val borderColor = when {
			!enabled -> PandaTheme.Colors.InputBorder
			focused -> PandaTheme.Colors.InputBorderFocused
			else -> PandaTheme.Colors.InputBorder
		}

		Box(
			modifier = Modifier
				.sizeIn(minWidth = DEFAULT_TEXT_FIELD_WIDTH, minHeight = DEFAULT_TEXT_FIELD_HEIGHT)
				.background(backgroundColor)
				.border(1, borderColor)
				.padding(horizontal = 6, vertical = 5)
				.clipToBounds()
				.focusable(enabled = enabled) { isFocused ->
					focused = isFocused
					if (!isFocused) {
						selectionAnchor = cursor
					}
				}
				.pointerInput(
					cursorType = if (enabled) UiCursor.IBeam else null,
					onPointerEvent = { event, bounds ->
						if (!enabled) return@pointerInput false
						when (event) {
							is PointerEvent.Press -> {
								if (event.button == MouseButtons.LEFT) {
									controller.draggingSelection = true
									val idx = findIndexAtX(event.x - bounds.left)
									setCursorPos(idx, extendSelection = false)
									true
								} else {
									false
								}
							}
							is PointerEvent.Drag -> {
								if (controller.draggingSelection && event.button == MouseButtons.LEFT) {
									val idx = findIndexAtX(event.x - bounds.left)
									setCursorPos(idx, extendSelection = true)
									true
								} else {
									false
								}
							}
							is PointerEvent.Release -> {
								if (controller.draggingSelection && event.button == MouseButtons.LEFT) {
									controller.draggingSelection = false
									true
								} else {
									false
								}
							}
							else -> false
						}
					}
				)
				.onKeyEvent { event ->
					if (!enabled || !event.isDown) return@onKeyEvent false
					val shift = event.hasShiftDown
					val ctrl = event.hasControlDown
					when (event.key) {
						Keys.LEFT -> {
							val next = if (ctrl) findWordBoundaryLeft(value, cursor) else cursor - 1
							setCursorPos(next, shift)
							true
						}
						Keys.RIGHT -> {
							val next = if (ctrl) findWordBoundaryRight(value, cursor) else cursor + 1
							setCursorPos(next, shift)
							true
						}
						Keys.HOME -> {
							setCursorPos(0, shift)
							true
						}
						Keys.END -> {
							setCursorPos(value.length, shift)
							true
						}
						Keys.BACKSPACE -> {
							if (hasSelection()) {
								replaceSelection("")
							} else if (cursor > 0) {
								val deleteFrom = if (ctrl) findWordBoundaryLeft(value, cursor) else cursor - 1
								val next = value.removeRange(deleteFrom, cursor)
								cursor = deleteFrom
								selectionAnchor = deleteFrom
								onValueChange(next)
							}
							true
						}
						Keys.DELETE -> {
							if (hasSelection()) {
								replaceSelection("")
							} else if (cursor < value.length) {
								val deleteTo = if (ctrl) findWordBoundaryRight(value, cursor) else cursor + 1
								val next = value.removeRange(cursor, deleteTo)
								onValueChange(next)
							}
							true
						}
						Keys.A -> {
							if (ctrl) {
								selectionAnchor = 0
								cursor = value.length
								true
							} else {
								true
							}
						}
						Keys.C -> {
							if (ctrl && hasSelection()) {
								clipboard.setText(value.substring(selStart(), selEnd()))
							}
							true
						}
						Keys.X -> {
							if (ctrl && hasSelection()) {
								clipboard.setText(value.substring(selStart(), selEnd()))
								replaceSelection("")
							}
							true
						}
						Keys.V -> {
							if (ctrl) {
								val pasted = filterText(clipboard.getText())
								if (pasted.isNotEmpty()) {
									replaceSelection(pasted)
								}
							}
							true
						}
						else -> !event.isEscape && !event.isTab
					}
				}
				.onCharEvent { charEvent ->
					if (!enabled) return@onCharEvent false
					if (isAllowedChar(charEvent.codepoint)) {
						replaceSelection(charEvent.text)
						true
					} else {
						false
					}
				}
				.drawBehind {
					val textY = ((size.height - textMeasurer.lineHeight) / 2).coerceAtLeast(0)
					val cursorX = textMeasurer.width(value.substring(0, cursor))

					if (cursorX - controller.scrollX > size.width - 2) {
						controller.scrollX = (cursorX - size.width + 2).coerceAtLeast(0)
					} else if (cursorX - controller.scrollX < 0) {
						controller.scrollX = cursorX.coerceAtLeast(0)
					}

					if (hasSelection()) {
						val sx1 = textMeasurer.width(value.substring(0, selStart())) - controller.scrollX
						val sx2 = textMeasurer.width(value.substring(0, selEnd())) - controller.scrollX
						fillRect(sx1, textY - 1, (sx2 - sx1).coerceAtLeast(1), textMeasurer.lineHeight + 2, selectionColor)
					}

					if (value.isEmpty() && placeholder != null && !focused) {
						drawText(placeholder, 0, textY, placeholderColor, shadow = false)
					} else if (value.isNotEmpty()) {
						drawText(
							value,
							-controller.scrollX,
							textY,
							if (enabled) textColor else PandaTheme.Colors.TextDisabled,
							shadow = true
						)
					}

					if (focused && enabled && ((System.currentTimeMillis() / 500L) % 2L == 0L)) {
						val drawCursorX = (cursorX - controller.scrollX).coerceIn(0, (size.width - 1).coerceAtLeast(0))
						fillRect(drawCursorX, textY - 1, 1, textMeasurer.lineHeight + 2, textColor)
					}
				}
		)
	}
}

private fun findWordBoundaryLeft(text: String, from: Int): Int {
	var i = from.coerceIn(0, text.length)
	while (i > 0 && text[i - 1].isWhitespace()) i--
	while (i > 0 && !text[i - 1].isWhitespace()) i--
	return i
}

private fun findWordBoundaryRight(text: String, from: Int): Int {
	var i = from.coerceIn(0, text.length)
	while (i < text.length && !text[i].isWhitespace()) i++
	while (i < text.length && text[i].isWhitespace()) i++
	return i
}
