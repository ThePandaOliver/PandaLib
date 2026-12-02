package dev.pandasystems.pandalib.ui.surface

import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.Keys
import dev.pandasystems.pandalib.ui.animation.UiFrameClock
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.dev.DevOverlay
import dev.pandasystems.pandalib.ui.hotreload.HotReloadUi
import dev.pandasystems.pandalib.ui.input.CharInputEvent
import dev.pandasystems.pandalib.ui.input.FocusManager
import dev.pandasystems.pandalib.ui.input.InputDispatcher
import dev.pandasystems.pandalib.ui.input.KeyInputEvent
import dev.pandasystems.pandalib.ui.render.MinecraftDrawScope
import dev.pandasystems.pandalib.ui.render.renderUiTree
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.coroutines.CoroutineContext

open class ComposableScreen(
	title: Component,
	private val pauseGame: Boolean = false,
	content: UiScope.() -> Unit
) : Screen(title), ReloadableUiSurface {
	protected val focusManager: FocusManager = FocusManager()
	protected val inputDispatcher: InputDispatcher = InputDispatcher(focusManager)

	private val composition = ManagedComposition(MinecraftMainDispatcher, HotReloadUi.reloadable(content))

	private val host: CompositionHost? get() = composition.current

	init {
		UiReloadRegistry.register(this)
	}

	override fun refreshComposition() {
		composition.refresh()
	}

	override fun restartComposition(keepState: Boolean) {
		focusManager.clearFocus()
		composition.restart(keepState)
	}

	override fun init() {
		super.init()
		composition.layout(width, height)
	}

	override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
		UiFrameClock.advanceFrame()
		val activeHost = composition.layout(width, height)
		// While inspecting, the UI sees the pointer as off screen, so nothing hovers or shows a tooltip.
		val pointerX = if (DevOverlay.blocksInput) -1.0 else mouseX.toDouble()
		inputDispatcher.updateHover(activeHost.rootNode, pointerX, mouseY.toDouble())

		val drawScope = MinecraftDrawScope(graphics, font)
		renderUiTree(activeHost.rootNode, drawScope)
		DevOverlay.render(drawScope, activeHost.rootNode, width, height, mouseX, mouseY)

		inputDispatcher.activeCursorType?.let { graphics.requestCursor(it) }
		inputDispatcher.activeTooltipLines?.let { lines ->
			if (lines.isNotEmpty()) {
				graphics.setTooltipForNextFrame(lines, mouseX, mouseY)
			}
		}
	}

	override fun mouseMoved(x: Double, y: Double) {
		if (DevOverlay.blocksInput) return
		val activeHost = host ?: return
		inputDispatcher.dispatchMouseMoved(activeHost.rootNode, x, y)
	}

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
		if (DevOverlay.mouseClicked(event, doubleClick, host?.rootNode, width, height)) return true
		val activeHost = host ?: return false
		if (inputDispatcher.dispatchMouseClicked(activeHost.rootNode, event, doubleClick)) {
			return true
		}
		if (event.button() == MouseButtons.BACK && activeHost.navigationRegistry.dispatchBack()) {
			return true
		}
		return super.mouseClicked(event, doubleClick)
	}

	override fun mouseReleased(event: MouseButtonEvent): Boolean {
		if (DevOverlay.mouseReleased(event, width, height)) return true
		val activeHost = host ?: return false
		if (inputDispatcher.dispatchMouseReleased(activeHost.rootNode, event)) {
			return true
		}
		return super.mouseReleased(event)
	}

	override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
		if (DevOverlay.mouseDragged(event, width, height)) return true
		if (inputDispatcher.dispatchMouseDragged(event, dx, dy)) {
			return true
		}
		return super.mouseDragged(event, dx, dy)
	}

	override fun mouseScrolled(x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean {
		if (DevOverlay.blocksInput) return true
		val activeHost = host ?: return false
		if (inputDispatcher.dispatchMouseScrolled(activeHost.rootNode, x, y, scrollX, scrollY)) {
			return true
		}
		return super.mouseScrolled(x, y, scrollX, scrollY)
	}

	override fun keyPressed(event: KeyEvent): Boolean {
		if (DevOverlay.keyPressed(event.key())) return true
		val activeHost = host ?: return super.keyPressed(event)
		val keyInput = KeyInputEvent.fromMinecraft(event, isDown = true)
		if (focusManager.dispatchKeyEvent(keyInput)) {
			return true
		}
		if (keyInput.isTab) {
			if (focusManager.moveFocus(activeHost.rootNode, forward = !keyInput.hasShiftDown)) {
				return true
			}
		}
		if (activeHost != null) {
			if (keyInput.isEscape && activeHost.navigationRegistry.dispatchClose()) {
				return true
			}
			if (keyInput.hasAltDown && keyInput.key == Keys.LEFT && activeHost.navigationRegistry.dispatchBack()) {
				return true
			}
		}
		if (keyInput.isEscape && focusManager.focusedNode != null) {
			focusManager.clearFocus()
			return true
		}
		return super.keyPressed(event)
	}

	override fun keyReleased(event: KeyEvent): Boolean {
		if (DevOverlay.blocksInput) return true
		val keyInput = KeyInputEvent.fromMinecraft(event, isDown = false)
		if (focusManager.dispatchKeyEvent(keyInput)) {
			return true
		}
		return super.keyReleased(event)
	}

	override fun charTyped(event: CharacterEvent): Boolean {
		if (DevOverlay.blocksInput) return true
		val charInput = CharInputEvent.fromMinecraft(event)
		if (focusManager.dispatchCharEvent(charInput)) {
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

internal object MinecraftMainDispatcher : CoroutineDispatcher() {
	override fun dispatch(context: CoroutineContext, block: Runnable) {
		val mc = Minecraft.getInstance()
		if (mc.isSameThread) {
			block.run()
		} else {
			mc.execute(block)
		}
	}
}
