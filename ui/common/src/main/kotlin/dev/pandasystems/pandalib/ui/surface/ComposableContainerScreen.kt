package dev.pandasystems.pandalib.ui.surface

import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.Keys
import dev.pandasystems.pandalib.ui.animation.UiFrameClock
import dev.pandasystems.pandalib.ui.components.container.syncContainerSlotPositions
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
import dev.pandasystems.pandalib.ui.unit.IntRect
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.AbstractContainerMenu

open class ComposableContainerScreen<T : AbstractContainerMenu>(
	menu: T,
	inventory: Inventory,
	title: Component,
	content: UiScope.(T) -> Unit
) : AbstractContainerScreen<T>(menu, inventory, title), ReloadableUiSurface {
	protected val focusManager: FocusManager = FocusManager()
	protected val inputDispatcher: InputDispatcher = InputDispatcher(focusManager)

	private val reloadableContent = HotReloadUi.reloadable(content)
	private val composition = ManagedComposition(MinecraftMainDispatcher) { reloadableContent(menu) }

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
		// Slots are positioned in screen coordinates by Compose layout
		this.leftPos = 0
		this.topPos = 0
		val activeHost = composition.layout(width, height)
		syncContainerSlotPositions(activeHost.rootNode, leftPos, topPos)
	}

	override fun extractLabels(graphics: GuiGraphicsExtractor, xm: Int, ym: Int) {
		// Labels are composed declaratively in the UI tree
	}

	override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
		UiFrameClock.advanceFrame()
		val activeHost = composition.layout(width, height)
		syncContainerSlotPositions(activeHost.rootNode, leftPos, topPos)
		// While inspecting, the UI sees the pointer as off screen, so nothing hovers or shows a tooltip.
		val pointerX = if (DevOverlay.blocksInput) -1.0 else mouseX.toDouble()
		inputDispatcher.updateHover(activeHost.rootNode, pointerX, mouseY.toDouble())

		val drawScope = MinecraftDrawScope(graphics, font)
		renderUiTree(activeHost.rootNode, drawScope)

		super.extractRenderState(graphics, mouseX, mouseY, a)
		DevOverlay.render(drawScope, activeHost.rootNode, width, height, mouseX, mouseY)

		inputDispatcher.activeCursorType?.let { graphics.requestCursor(it) }
		if (hoveredSlot == null) {
			inputDispatcher.activeTooltipLines?.let { lines ->
				if (lines.isNotEmpty()) {
					graphics.setTooltipForNextFrame(lines, mouseX, mouseY)
				}
			}
		}
	}

	override fun hasClickedOutside(mx: Double, my: Double, xo: Int, yo: Int): Boolean {
		val activeHost = host ?: return super.hasClickedOutside(mx, my, xo, yo)
		val primaryBounds = activeHost.rootNode.children.firstOrNull()?.boundsInRoot
			?: IntRect.fromSize(xo, yo, imageWidth, imageHeight)
		return !primaryBounds.contains(mx, my)
	}

	override fun mouseMoved(x: Double, y: Double) {
		if (DevOverlay.blocksInput) return
		val activeHost = host ?: return
		inputDispatcher.dispatchMouseMoved(activeHost.rootNode, x, y)
	}

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
		if (DevOverlay.mouseClicked(event, doubleClick, host?.rootNode, width, height)) return true
		val activeHost = host
		val isBackButton = event.button() == MouseButtons.BACK
		// Back button is dispatched even over slots, since slots never use it
		if (activeHost != null && (hoveredSlot == null || isBackButton)) {
			if (inputDispatcher.dispatchMouseClicked(activeHost.rootNode, event, doubleClick)) {
				return true
			}
		}
		if (isBackButton && activeHost?.navigationRegistry?.dispatchBack() == true) {
			return true
		}
		return super.mouseClicked(event, doubleClick)
	}

	override fun mouseReleased(event: MouseButtonEvent): Boolean {
		if (DevOverlay.mouseReleased(event, width, height)) return true
		val activeHost = host
		if (activeHost != null && inputDispatcher.dispatchMouseReleased(activeHost.rootNode, event)) {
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
		val activeHost = host
		if (activeHost != null && inputDispatcher.dispatchMouseScrolled(activeHost.rootNode, x, y, scrollX, scrollY)) {
			return true
		}
		return super.mouseScrolled(x, y, scrollX, scrollY)
	}

	override fun keyPressed(event: KeyEvent): Boolean {
		if (DevOverlay.keyPressed(event.key())) return true
		val activeHost = host
		val keyInput = KeyInputEvent.fromMinecraft(event, isDown = true)
		if (focusManager.dispatchKeyEvent(keyInput)) {
			return true
		}
		if (activeHost != null && keyInput.isTab) {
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

	override fun removed() {
		composition.dispose()
		super.removed()
	}
}
