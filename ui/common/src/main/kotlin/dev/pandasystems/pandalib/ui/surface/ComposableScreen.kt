package dev.pandasystems.pandalib.ui.surface

import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.Keys
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.input.CharInputEvent
import dev.pandasystems.pandalib.ui.input.FocusManager
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.input.KeyInputEvent
import dev.pandasystems.pandalib.ui.dsl.ManagedComposition
import dev.pandasystems.pandalib.ui.minecraft.MinecraftDrawScope
import dev.pandasystems.pandalib.ui.minecraft.MinecraftUi
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseClicked
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseDragged
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseReleased
import dev.pandasystems.pandalib.ui.minecraft.fromMinecraft
import dev.pandasystems.pandalib.ui.minecraft.toCursorType
import dev.pandasystems.pandalib.ui.minecraft.toFormattedCharSequence
import dev.pandasystems.pandalib.ui.render.drawErrorOverlay
import dev.pandasystems.pandalib.ui.render.renderUiTree
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

open class ComposableScreen(
	title: Component,
	private val pauseGame: Boolean = false,
	content: @Composable UiScope.() -> Unit
) : Screen(title) {
	protected val focusManager: FocusManager = FocusManager()
	protected val inputDispatcher: InputDispatcher = InputDispatcher(focusManager)

	private val composition = ManagedComposition(MinecraftUi.content(content)) { inputDispatcher.reset() }

	init {
		MinecraftUi.install()
	}

	/** The live composition, or null before the screen is first laid out and after it is removed. */
	val compositionHost: CompositionHost? get() = composition.current

	override fun init() {
		super.init()
		composition.layout(width, height)
	}

	override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		val drawScope = MinecraftDrawScope(graphics, font)
		composition.use { host ->
			host.layout(width, height)
			inputDispatcher.updateHover(host.rootNode, mouseX.toDouble(), mouseY.toDouble())
			renderUiTree(host.rootNode, drawScope)
		}
		composition.error?.let { drawScope.drawErrorOverlay(it, width, height) }

		inputDispatcher.activeCursorType?.let { graphics.requestCursor(it.toCursorType()) }
		inputDispatcher.activeTooltipLines?.let { lines ->
			if (lines.isNotEmpty()) {
				graphics.setTooltipForNextFrame(lines.map { it.toFormattedCharSequence() }, mouseX, mouseY)
			}
		}
	}

	override fun mouseMoved(x: Double, y: Double) {
		composition.ifPresent { inputDispatcher.dispatchMouseMoved(it.rootNode, x, y) }
	}

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
		val handled = composition.ifPresent { host ->
			inputDispatcher.dispatchMouseClicked(host.rootNode, event, doubleClick) ||
				(event.button() == MouseButtons.BACK && host.navigationRegistry.dispatchBack())
		} == true
		return handled || super.mouseClicked(event, doubleClick)
	}

	override fun mouseReleased(event: MouseButtonEvent): Boolean {
		val handled = composition.ifPresent { inputDispatcher.dispatchMouseReleased(it.rootNode, event) } == true
		return handled || super.mouseReleased(event)
	}

	override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
		if (composition.guard { inputDispatcher.dispatchMouseDragged(event, dx, dy) } == true) {
			return true
		}
		return super.mouseDragged(event, dx, dy)
	}

	override fun mouseScrolled(x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean {
		val handled = composition.ifPresent {
			inputDispatcher.dispatchMouseScrolled(it.rootNode, x, y, scrollX, scrollY)
		} == true
		return handled || super.mouseScrolled(x, y, scrollX, scrollY)
	}

	override fun keyPressed(event: KeyEvent): Boolean {
		val keyInput = KeyInputEvent.fromMinecraft(event, isDown = true)
		val handled = composition.ifPresent { host ->
			focusManager.dispatchKeyEvent(keyInput) ||
				(keyInput.isTab && focusManager.moveFocus(host.rootNode, forward = !keyInput.hasShiftDown)) ||
				(keyInput.isEscape && host.navigationRegistry.dispatchClose()) ||
				(keyInput.hasAltDown && keyInput.key == Keys.LEFT && host.navigationRegistry.dispatchBack())
		} == true
		if (handled) {
			return true
		}
		if (keyInput.isEscape && focusManager.focusedNode != null) {
			composition.guard { focusManager.clearFocus() }
			return true
		}
		return super.keyPressed(event)
	}

	override fun keyReleased(event: KeyEvent): Boolean {
		val keyInput = KeyInputEvent.fromMinecraft(event, isDown = false)
		if (composition.guard { focusManager.dispatchKeyEvent(keyInput) } == true) {
			return true
		}
		return super.keyReleased(event)
	}

	override fun charTyped(event: CharacterEvent): Boolean {
		val charInput = CharInputEvent.fromMinecraft(event)
		if (composition.guard { focusManager.dispatchCharEvent(charInput) } == true) {
			return true
		}
		return super.charTyped(event)
	}

	override fun isPauseScreen(): Boolean = pauseGame

	override fun removed() {
		composition.dispose()
		super.removed()
	}
}
