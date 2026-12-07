package dev.pandasystems.pandalib.ui.surface

import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.input.Keys
import dev.pandasystems.pandalib.ui.components.container.syncContainerSlotPositions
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
	content: @Composable UiScope.(T) -> Unit
) : AbstractContainerScreen<T>(menu, inventory, title) {
	protected val focusManager: FocusManager = FocusManager()
	protected val inputDispatcher: InputDispatcher = InputDispatcher(focusManager)

	private val composition = ManagedComposition(MinecraftUi.content { content(menu) }) { inputDispatcher.reset() }

	init {
		MinecraftUi.install()
	}

	/** The live composition, or null before the screen is first laid out and after it is removed. */
	val compositionHost: CompositionHost? get() = composition.current

	override fun init() {
		super.init()
		// Slots are positioned in screen coordinates by Compose layout
		this.leftPos = 0
		this.topPos = 0
		composition.use { host ->
			host.layout(width, height)
			syncContainerSlotPositions(host.rootNode, leftPos, topPos)
		}
	}

	override fun extractLabels(graphics: GuiGraphicsExtractor, xm: Int, ym: Int) {
		// Labels are composed declaratively in the UI tree
	}

	override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, a: Float) {
		val drawScope = MinecraftDrawScope(graphics, font)
		composition.use { host ->
			host.layout(width, height)
			syncContainerSlotPositions(host.rootNode, leftPos, topPos)
			inputDispatcher.updateHover(host.rootNode, mouseX.toDouble(), mouseY.toDouble())
			renderUiTree(host.rootNode, drawScope)
		}

		super.extractRenderState(graphics, mouseX, mouseY, a)
		composition.error?.let { drawScope.drawErrorOverlay(it, width, height) }

		inputDispatcher.activeCursorType?.let { graphics.requestCursor(it.toCursorType()) }
		if (hoveredSlot == null) {
			inputDispatcher.activeTooltipLines?.let { lines ->
				if (lines.isNotEmpty()) {
					graphics.setTooltipForNextFrame(lines.map { it.toFormattedCharSequence() }, mouseX, mouseY)
				}
			}
		}
	}

	override fun hasClickedOutside(mx: Double, my: Double, xo: Int, yo: Int): Boolean {
		val activeHost = compositionHost ?: return super.hasClickedOutside(mx, my, xo, yo)
		val primaryBounds = activeHost.rootNode.children.firstOrNull()?.boundsInRoot
			?: IntRect.fromSize(xo, yo, imageWidth, imageHeight)
		return !primaryBounds.contains(mx, my)
	}

	override fun mouseMoved(x: Double, y: Double) {
		composition.ifPresent { inputDispatcher.dispatchMouseMoved(it.rootNode, x, y) }
	}

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
		val isBackButton = event.button() == MouseButtons.BACK
		val handled = composition.ifPresent { host ->
			// Back button is dispatched even over slots, since slots never use it
			((hoveredSlot == null || isBackButton) && inputDispatcher.dispatchMouseClicked(host.rootNode, event, doubleClick)) ||
				(isBackButton && host.navigationRegistry.dispatchBack())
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

	override fun removed() {
		composition.dispose()
		super.removed()
	}
}
