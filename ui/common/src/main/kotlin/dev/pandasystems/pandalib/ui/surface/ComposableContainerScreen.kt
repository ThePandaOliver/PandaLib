package dev.pandasystems.pandalib.ui.surface

import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.Keys
import dev.pandasystems.pandalib.ui.animation.UiFrameClock
import dev.pandasystems.pandalib.ui.components.container.syncContainerSlotPositions
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.RememberSnapshot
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
	private val content: UiScope.(T) -> Unit = HotReloadUi.autoContainerContent(content)
	protected val focusManager: FocusManager = FocusManager()
	protected val inputDispatcher: InputDispatcher = InputDispatcher(focusManager)

	private var host: CompositionHost? = null

	/** `remember`ed values captured at the last hot reload, restored into the next composition. */
	private var savedRemembered: RememberSnapshot? = null

	init {
		UiReloadRegistry.register(this)
	}

	private fun ensureHost(): CompositionHost {
		val existing = host
		if (existing != null) return existing
		val created = UiReloadRegistry.withComposingSurface(this) {
			CompositionHost(
				coroutineContext = MinecraftMainDispatcher,
				restoredState = savedRemembered.also { savedRemembered = null },
				content = { content(menu) }
			)
		}
		host = created
		return created
	}

	override fun reloadComposition() {
		focusManager.clearFocus()
		host?.let { savedRemembered = it.captureRememberedState(HotReloadUi::isRememberedValueTransferable) }
		host?.dispose()
		host = null
	}

	override fun init() {
		super.init()
		// Slots are positioned in screen coordinates by Compose layout
		this.leftPos = 0
		this.topPos = 0
		val activeHost = ensureHost()
		activeHost.layout(width, height)
		syncContainerSlotPositions(activeHost.rootNode, leftPos, topPos)
	}

	override fun extractLabels(graphics: GuiGraphicsExtractor, xm: Int, ym: Int) {
		// Labels are composed declaratively in the UI tree
	}

	override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
		UiFrameClock.advanceFrame()
		val activeHost = ensureHost()
		activeHost.layout(width, height)
		syncContainerSlotPositions(activeHost.rootNode, leftPos, topPos)
		inputDispatcher.updateHover(activeHost.rootNode, mouseX.toDouble(), mouseY.toDouble())

		val drawScope = MinecraftDrawScope(graphics, font)
		renderUiTree(activeHost.rootNode, drawScope)

		super.extractRenderState(graphics, mouseX, mouseY, a)
		DevOverlay.render(drawScope, width, height)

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
		val activeHost = host ?: return
		inputDispatcher.dispatchMouseMoved(activeHost.rootNode, x, y)
	}

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
		if (DevOverlay.mousePressed(event.x(), event.y(), event.button())) return true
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
		if (DevOverlay.mouseReleased(event.button(), width, height)) return true
		val activeHost = host
		if (activeHost != null && inputDispatcher.dispatchMouseReleased(activeHost.rootNode, event)) {
			return true
		}
		return super.mouseReleased(event)
	}

	override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
		if (DevOverlay.mouseDragged(event.x(), event.y(), width, height)) return true
		if (inputDispatcher.dispatchMouseDragged(event, dx, dy)) {
			return true
		}
		return super.mouseDragged(event, dx, dy)
	}

	override fun mouseScrolled(x: Double, y: Double, scrollX: Double, scrollY: Double): Boolean {
		val activeHost = host
		if (activeHost != null && inputDispatcher.dispatchMouseScrolled(activeHost.rootNode, x, y, scrollX, scrollY)) {
			return true
		}
		return super.mouseScrolled(x, y, scrollX, scrollY)
	}

	override fun keyPressed(event: KeyEvent): Boolean {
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
		val keyInput = KeyInputEvent.fromMinecraft(event, isDown = false)
		if (focusManager.dispatchKeyEvent(keyInput)) {
			return true
		}
		return super.keyReleased(event)
	}

	override fun charTyped(event: CharacterEvent): Boolean {
		val charInput = CharInputEvent.fromMinecraft(event)
		if (focusManager.dispatchCharEvent(charInput)) {
			return true
		}
		return super.charTyped(event)
	}

	override fun removed() {
		host?.dispose()
		host = null
		super.removed()
	}
}
