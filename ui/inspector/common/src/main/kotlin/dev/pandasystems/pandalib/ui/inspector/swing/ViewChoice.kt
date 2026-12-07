package dev.pandasystems.pandalib.ui.inspector.swing

import java.awt.event.KeyEvent

/** What was asked for with `pandalib.inspector.view` or the switch. */
enum class ViewRequest {
	AUTO, SWING, INGAME;

	companion object {
		fun parse(value: String?): ViewRequest =
			entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: AUTO
	}
}

/** Whether to show the window rather than the in-game panel. */
fun usesWindow(
	request: ViewRequest,
	mac: Boolean,
	awtAvailable: Boolean,
	exclusiveFullscreen: Boolean,
	monitors: Int
): Boolean = when {
	// Neither can be asked away
	mac || !awtAvailable -> false
	request == ViewRequest.INGAME -> false
	request == ViewRequest.SWING -> true
	// A fullscreen game leaves no place for a window on its own monitor
	else -> !exclusiveFullscreen || monitors > 1
}

/** The AWT key code of a Minecraft key name such as `key.keyboard.f8`, or null for ones the window cannot take. */
fun awtKeyCode(name: String): Int? {
	if (!name.startsWith("key.keyboard.")) return null
	val key = name.removePrefix("key.keyboard.")
	if (key.length == 1) {
		val character = key[0].uppercaseChar()
		return if (character in 'A'..'Z' || character in '0'..'9') character.code else null
	}
	val function = key.removePrefix("f").toIntOrNull()
	if (key.startsWith("f") && function != null) {
		return when (function) {
			in 1..12 -> KeyEvent.VK_F1 + function - 1
			in 13..24 -> KeyEvent.VK_F13 + function - 13
			else -> null
		}
	}
	return when (key) {
		"insert" -> KeyEvent.VK_INSERT
		"delete" -> KeyEvent.VK_DELETE
		"home" -> KeyEvent.VK_HOME
		"end" -> KeyEvent.VK_END
		"page.up" -> KeyEvent.VK_PAGE_UP
		"page.down" -> KeyEvent.VK_PAGE_DOWN
		"grave.accent" -> KeyEvent.VK_BACK_QUOTE
		else -> null
	}
}
