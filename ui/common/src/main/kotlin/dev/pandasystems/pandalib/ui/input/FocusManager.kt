package dev.pandasystems.pandalib.ui.input

import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.UiNode
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent

data class KeyInputEvent(
	val key: Int,
	val scancode: Int,
	val modifiers: Int,
	val isDown: Boolean,
	val nativeEvent: KeyEvent? = null
) {
	val hasShiftDown: Boolean get() = (modifiers and KeyModifiers.SHIFT) != 0
	val hasControlDown: Boolean get() = (modifiers and KeyModifiers.CONTROL) != 0
	val hasAltDown: Boolean get() = (modifiers and KeyModifiers.ALT) != 0

	val isSelection: Boolean get() = key == Keys.ENTER || key == Keys.KP_ENTER || key == Keys.SPACE
	val isEscape: Boolean get() = key == Keys.ESCAPE
	val isTab: Boolean get() = key == Keys.TAB

	companion object {

		fun fromMinecraft(event: KeyEvent, isDown: Boolean): KeyInputEvent = KeyInputEvent(
			key = event.key(),
			scancode = event.scancode(),
			modifiers = event.modifiers(),
			isDown = isDown,
			nativeEvent = event
		)
	}
}

data class CharInputEvent(
	val codepoint: Int,
	val text: String = Character.toString(codepoint),
	val nativeEvent: CharacterEvent? = null
) {
	companion object {
		fun fromMinecraft(event: CharacterEvent): CharInputEvent = CharInputEvent(
			codepoint = event.codepoint(),
			text = event.codepointAsString(),
			nativeEvent = event
		)
	}
}

class FocusModifier(
	val enabled: Boolean = true,
	val focusOnClick: Boolean = true,
	val onFocusChanged: ((Boolean) -> Unit)? = null
) : Modifier.Element

class KeyInputModifier(
	val onKeyEvent: ((KeyInputEvent) -> Boolean)? = null,
	val onCharEvent: ((CharInputEvent) -> Boolean)? = null
) : Modifier.Element

fun Modifier.focusable(
	enabled: Boolean = true,
	focusOnClick: Boolean = true,
	onFocusChanged: ((Boolean) -> Unit)? = null
): Modifier = this then FocusModifier(enabled, focusOnClick, onFocusChanged)

fun Modifier.onKeyEvent(handler: (KeyInputEvent) -> Boolean): Modifier =
	this then KeyInputModifier(onKeyEvent = handler)

fun Modifier.onCharEvent(handler: (CharInputEvent) -> Boolean): Modifier =
	this then KeyInputModifier(onCharEvent = handler)

class FocusManager {
	var focusedNode: UiNode? = null
		private set

	fun isFocused(node: UiNode): Boolean = focusedNode === node

	fun requestFocus(node: UiNode): Boolean {
		if (!node.isAttached) return false
		val focusMod = node.findEnabledFocusModifier() ?: return false
		if (focusedNode === node) return true
		clearFocus()
		focusedNode = node
		focusMod.onFocusChanged?.invoke(true)
		return true
	}

	fun clearFocus() {
		val previous = focusedNode ?: return
		focusedNode = null
		previous.findFocusModifiers().forEach { it.onFocusChanged?.invoke(false) }
	}

	fun moveFocus(root: UiNode, forward: Boolean): Boolean {
		val focusables = ArrayList<UiNode>()
		collectFocusableNodes(root, focusables)
		if (focusables.isEmpty()) {
			clearFocus()
			return false
		}
		val currentIndex = focusedNode?.let { focusables.indexOf(it) } ?: -1
		val nextIndex = if (currentIndex < 0) {
			if (forward) 0 else focusables.lastIndex
		} else if (forward) {
			(currentIndex + 1) % focusables.size
		} else {
			(currentIndex - 1 + focusables.size) % focusables.size
		}
		return requestFocus(focusables[nextIndex])
	}

	fun validateFocus() {
		val current = focusedNode ?: return
		if (!current.isAttached || current.findEnabledFocusModifier() == null) {
			clearFocus()
		}
	}

	fun dispatchKeyEvent(event: KeyInputEvent): Boolean {
		validateFocus()
		var current = focusedNode
		while (current != null) {
			val handlers = current.findKeyModifiers()
			for (i in handlers.indices.reversed()) {
				if (handlers[i].onKeyEvent?.invoke(event) == true) {
					return true
				}
			}
			current = current.parent
		}
		return false
	}

	fun dispatchCharEvent(event: CharInputEvent): Boolean {
		validateFocus()
		var current = focusedNode
		while (current != null) {
			val handlers = current.findKeyModifiers()
			for (i in handlers.indices.reversed()) {
				if (handlers[i].onCharEvent?.invoke(event) == true) {
					return true
				}
			}
			current = current.parent
		}
		return false
	}

	private fun collectFocusableNodes(node: UiNode, out: MutableList<UiNode>) {
		if (node.findEnabledFocusModifier() != null) {
			out.add(node)
		}
		for (child in node.children) {
			collectFocusableNodes(child, out)
		}
	}
}

internal fun UiNode.findEnabledFocusModifier(): FocusModifier? {
	var found: FocusModifier? = null
	modifier.foldIn(Unit) { _, element ->
		if (element is FocusModifier && element.enabled) {
			found = element
		}
	}
	return found
}

private fun UiNode.findFocusModifiers(): List<FocusModifier> {
	val list = ArrayList<FocusModifier>()
	modifier.foldIn(Unit) { _, element ->
		if (element is FocusModifier) list.add(element)
	}
	return list
}

private fun UiNode.findKeyModifiers(): List<KeyInputModifier> {
	val list = ArrayList<KeyInputModifier>()
	modifier.foldIn(Unit) { _, element ->
		if (element is KeyInputModifier) list.add(element)
	}
	return list
}
