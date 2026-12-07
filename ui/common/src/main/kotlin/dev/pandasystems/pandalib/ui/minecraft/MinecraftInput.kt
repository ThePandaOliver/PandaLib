package dev.pandasystems.pandalib.ui.minecraft

import dev.pandasystems.pandalib.ui.input.CharInputEvent
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.input.KeyInputEvent
import dev.pandasystems.pandalib.ui.input.PointerEvent
import dev.pandasystems.pandalib.ui.node.UiNode
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent

// The game's input events, turned into the UI library's.

fun KeyInputEvent.Companion.fromMinecraft(event: KeyEvent, isDown: Boolean) =
	KeyInputEvent(event.key(), event.scancode(), event.modifiers(), isDown, nativeEvent = event)

fun CharInputEvent.Companion.fromMinecraft(event: CharacterEvent) =
	CharInputEvent(event.codepoint(), event.codepointAsString(), nativeEvent = event)

fun InputDispatcher.dispatchMouseClicked(root: UiNode, event: MouseButtonEvent, doubleClick: Boolean): Boolean =
	dispatchPress(root, PointerEvent.Press(event.x(), event.y(), event.button(), doubleClick, event.modifiers()))

fun InputDispatcher.dispatchMouseDragged(event: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean =
	dispatchDrag(PointerEvent.Drag(event.x(), event.y(), event.button(), deltaX, deltaY, event.modifiers()))

fun InputDispatcher.dispatchMouseReleased(root: UiNode, event: MouseButtonEvent): Boolean =
	dispatchRelease(root, PointerEvent.Release(event.x(), event.y(), event.button(), event.modifiers()))
