package dev.pandasystems.pandalib.ui.dev

import dev.pandasystems.pandalib.ui.hotreload.HotReloadStatus
import dev.pandasystems.pandalib.ui.hotreload.HotReloadUi
import dev.pandasystems.pandalib.ui.input.KeyModifiers
import dev.pandasystems.pandalib.ui.input.Keys
import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.render.MinecraftDrawScope
import net.minecraft.client.input.MouseButtonEvent
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The dev indicator: a small box drawn over PandaLib screens (like the Next.js dev indicator).
 *
 * It shows a spinner while a hot reload runs, a red dot after an error, and is a button: click it for the dev
 * menu, drag it to another corner. On the HUD ([renderHud]) it is draw-only and only visible while busy or after
 * an error, so it can never swallow gameplay input.
 *
 * Everything here is dormant unless [HotReloadUi] is enabled, and no failure in it ever escapes into the game.
 */
object DevOverlay {
	enum class Corner { TopLeft, TopRight, BottomLeft, BottomRight }

	private val logger = System.getLogger("PandaLib-UI-Dev")

	private const val NO_BUTTON = -1
	private const val SIZE = 24
	private const val MARGIN = 6
	private const val RING = SIZE - 2
	private const val RING_THICKNESS = 2
	private const val SPIN_NANOS = 900_000_000L
	private const val DRAG_THRESHOLD = 3.0

	private const val BACKGROUND = 0xE0141418.toInt()
	private const val BORDER = 0xFF3A3A44.toInt()
	private const val BORDER_ERROR = 0xFFEF4444.toInt()
	private const val RING_BASE = 0x33FFFFFF
	private const val SPINNER_RGB = 0x60A5FA
	private const val DOT_OK = 0xFF4ADE80.toInt()
	private const val DOT_ERROR = 0xFFEF4444.toInt()
	private const val DOT_BUSY = 0xFF60A5FA.toInt()

	private const val HIGHLIGHT_FILL = 0x3360A5FA
	private const val HIGHLIGHT_BORDER = 0xFF60A5FA.toInt()
	private const val BOUNDS_OUTER = 0x88F472B6.toInt()
	private const val BOUNDS_INNER = 0x8860A5FA.toInt()

	/** Corner the box snaps to. Shared by all screens, so it stays where you put it. */
	@Volatile
	var corner: Corner = Corner.BottomLeft

	private val menu = DevMenu()

	private var posX = 0f
	private var posY = 0f
	private var placed = false
	private var lastFrameNanos = 0L

	/** A mouse button whose press the dev tools used, so its release must not reach the UI either. */
	private var swallowedButton = NO_BUTTON

	private var pressed = false
	private var dragged = false
	private var pressX = 0.0
	private var pressY = 0.0
	private var grabOffsetX = 0.0
	private var grabOffsetY = 0.0

	private var reportedFailure = false

	val isVisible: Boolean
		get() = HotReloadUi.isEnabled

	// --- Rendering ---

	/** Draws the indicator, the menu and the inspect / bounds overlays on top of a screen. [root] is its UI tree. */
	fun render(draw: MinecraftDrawScope, root: UiNode?, screenWidth: Int, screenHeight: Int, mouseX: Int, mouseY: Int) {
		if (!isVisible) return
		guard {
			if (root != null) {
				if (DevState.showBounds) drawBounds(draw, root)
				if (DevState.inspect) drawInspect(draw, root, mouseX, mouseY)
			}
			updatePosition(screenWidth, screenHeight)
			drawIndicator(draw, posX.roundToInt(), posY.roundToInt(), System.nanoTime())
			if (menu.isOpen) {
				menu.layout(posX.roundToInt(), posY.roundToInt(), SIZE, screenWidth, screenHeight)
				menu.render(draw, mouseX, mouseY)
			}
		}
	}

	/** HUD variant: draw only, and only while reloading or after an error. */
	fun renderHud(draw: MinecraftDrawScope, screenWidth: Int, screenHeight: Int) {
		if (!isVisible) return
		if (!HotReloadStatus.isBusy && !HotReloadStatus.hasError) return
		guard {
			val (x, y) = origin(corner, screenWidth, screenHeight)
			drawIndicator(draw, x, y, System.nanoTime())
		}
	}

	private fun updatePosition(screenWidth: Int, screenHeight: Int) {
		val now = System.nanoTime()
		val (targetX, targetY) = origin(corner, screenWidth, screenHeight)
		if (!placed) {
			posX = targetX.toFloat()
			posY = targetY.toFloat()
			placed = true
		} else if (!pressed || !dragged) {
			val dt = ((now - lastFrameNanos) / 1_000_000_000.0).coerceIn(0.0, 0.1)
			val k = (1.0 - exp(-dt * 20.0)).toFloat()
			posX += (targetX - posX) * k
			posY += (targetY - posY) * k
		}
		lastFrameNanos = now
	}

	private fun drawIndicator(draw: MinecraftDrawScope, x: Int, y: Int, now: Long) {
		val busy = HotReloadStatus.isBusy
		val error = HotReloadStatus.hasError

		draw.fillRect(x, y, SIZE, SIZE, BACKGROUND)
		draw.drawBorder(x, y, SIZE, SIZE, 1, if (error && !busy) BORDER_ERROR else BORDER)

		val dotSize = if (busy) 4 else 6
		val dotColor = when {
			busy -> DOT_BUSY
			error -> DOT_ERROR
			else -> DOT_OK
		}
		draw.fillRect(x + (SIZE - dotSize) / 2, y + (SIZE - dotSize) / 2, dotSize, dotSize, dotColor)

		if (busy) drawSpinner(draw, x + 1, y + 1, now)
	}

	private fun drawSpinner(draw: MinecraftDrawScope, rx: Int, ry: Int, nowNanos: Long) {
		draw.drawBorder(rx, ry, RING, RING, RING_THICKNESS, RING_BASE)

		val side = RING - RING_THICKNESS
		val perimeter = side * 4
		val tail = perimeter / 3
		val head = ((nowNanos % SPIN_NANOS).toDouble() / SPIN_NANOS * perimeter).toInt()

		for (i in 0 until tail) {
			val t = Math.floorMod(head - tail + i, perimeter)
			val alpha = (((i + 1).toFloat() / tail) * 255).roundToInt().coerceIn(0, 255)
			val color = (alpha shl 24) or SPINNER_RGB
			val offset = t % side
			val (px, py) = when (t / side) {
				0 -> offset to 0
				1 -> side to offset
				2 -> (side - offset) to side
				else -> 0 to (side - offset)
			}
			draw.fillRect(rx + px, ry + py, RING_THICKNESS, RING_THICKNESS, color)
		}
	}

	private fun drawBounds(draw: MinecraftDrawScope, root: UiNode) {
		fun visit(node: UiNode) {
			if (node !== root) {
				val b = node.boundsInRoot
				draw.drawBorder(b.left, b.top, b.width, b.height, 1, BOUNDS_OUTER)
				val inner = node.innerNodeCoordinator
				draw.drawBorder(
					b.left + node.contentOffset.x, b.top + node.contentOffset.y,
					inner.width, inner.height, 1, BOUNDS_INNER
				)
			}
			node.children.forEach(::visit)
		}
		visit(root)
	}

	private fun drawInspect(draw: MinecraftDrawScope, root: UiNode, mouseX: Int, mouseY: Int) {
		if (overIndicator(mouseX.toDouble(), mouseY.toDouble()) || menu.contains(mouseX.toDouble(), mouseY.toDouble())) return
		val node = hitTest(root, mouseX, mouseY) ?: return
		val b = node.boundsInRoot
		draw.fillRect(b.left, b.top, b.width, b.height, HIGHLIGHT_FILL)
		draw.drawBorder(b.left, b.top, b.width, b.height, 1, HIGHLIGHT_BORDER)

		val source = nearestSource(node)?.primary?.toString() ?: "no source (refreshing...)"
		val label = "${typeName(node)} · $source · ${node.width}×${node.height}"
		val textWidth = draw.font.width(label)
		val lx = (b.left).coerceAtLeast(0)
		val ly = if (b.top >= 14) b.top - 13 else b.top + b.height + 2
		draw.fillRect(lx, ly, textWidth + 6, 12, BACKGROUND)
		draw.drawText(label, lx + 3, ly + 2, 0xFFFFFFFF.toInt(), true)
	}

	// --- Input ---

	/** True while inspecting: the UI under the pointer must not react to anything. */
	val blocksInput: Boolean
		get() = isVisible && DevState.inspect

	/** Returns true if the dev tools used the press. Call before the screen's own handling. */
	fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean, root: UiNode?, screenWidth: Int, screenHeight: Int): Boolean {
		if (!isVisible || !placed) return false
		return guard(default = false) {
			val x = event.x()
			val y = event.y()
			val button = event.button()
			if (overIndicator(x, y) && button == MouseButtons.LEFT) {
				pressed = true
				dragged = false
				pressX = x
				pressY = y
				grabOffsetX = x - posX
				grabOffsetY = y - posY
				return@guard true
			}
			if (menu.isOpen) {
				if (menu.contains(x, y)) {
					menu.press(x, y, button, doubleClick, event.modifiers())
				} else {
					menu.close()
				}
				swallowedButton = button
				return@guard true
			}
			if (DevState.inspect) {
				swallowedButton = button
				if (button == MouseButtons.LEFT && root != null) {
					val node = hitTest(root, x.toInt(), y.toInt())
					val trace = node?.let(::nearestSource)
					val frame = trace?.let { t ->
						if ((event.modifiers() and KeyModifiers.ALT) != 0) t.frames.getOrNull(1) ?: t.primary else t.primary
					}
					if (frame != null) {
						IdeBridge.open(frame, copyOnly = (event.modifiers() and KeyModifiers.SHIFT) != 0)
					}
				} else {
					DevState.toggleInspect(false)
				}
				return@guard true
			}
			false
		}
	}

	fun mouseDragged(event: MouseButtonEvent, screenWidth: Int, screenHeight: Int): Boolean {
		if (!pressed) return blocksInput || event.button() == swallowedButton
		return guard(default = false) {
			val x = event.x()
			val y = event.y()
			if (!dragged && abs(x - pressX) < DRAG_THRESHOLD && abs(y - pressY) < DRAG_THRESHOLD) return@guard true
			dragged = true
			menu.close()
			posX = (x - grabOffsetX).toFloat().coerceIn(0f, (screenWidth - SIZE).coerceAtLeast(0).toFloat())
			posY = (y - grabOffsetY).toFloat().coerceIn(0f, (screenHeight - SIZE).coerceAtLeast(0).toFloat())
			true
		}
	}

	fun mouseReleased(event: MouseButtonEvent, screenWidth: Int, screenHeight: Int): Boolean {
		if (!isVisible) return false
		return guard(default = false) {
			if (pressed && event.button() == MouseButtons.LEFT) {
				pressed = false
				if (dragged) {
					dragged = false
					snapToCorner(screenWidth, screenHeight)
				} else if (menu.isOpen) {
					menu.close()
				} else {
					menu.open()
				}
				return@guard true
			}
			val swallowed = event.button() == swallowedButton
			if (swallowed) swallowedButton = NO_BUTTON
			if (menu.isOpen) {
				val used = menu.release(event.x(), event.y(), event.button(), event.modifiers())
				return@guard used || swallowed || menu.contains(event.x(), event.y())
			}
			swallowed || blocksInput
		}
	}

	/** Escape closes the menu or leaves inspect mode; while inspecting, other keys are swallowed. */
	fun keyPressed(key: Int): Boolean {
		if (!isVisible) return false
		if (key != Keys.ESCAPE) return blocksInput
		if (menu.isOpen) {
			menu.close()
			return true
		}
		if (DevState.inspect) {
			DevState.toggleInspect(false)
			return true
		}
		return false
	}

	private fun snapToCorner(screenWidth: Int, screenHeight: Int) {
		val left = posX + SIZE / 2f < screenWidth / 2f
		val top = posY + SIZE / 2f < screenHeight / 2f
		corner = when {
			top && left -> Corner.TopLeft
			top -> Corner.TopRight
			left -> Corner.BottomLeft
			else -> Corner.BottomRight
		}
	}

	private fun overIndicator(x: Double, y: Double): Boolean =
		x >= posX && x < posX + SIZE && y >= posY && y < posY + SIZE

	private fun origin(corner: Corner, screenWidth: Int, screenHeight: Int): Pair<Int, Int> {
		val right = screenWidth - SIZE - MARGIN
		val bottom = screenHeight - SIZE - MARGIN
		return when (corner) {
			Corner.TopLeft -> MARGIN to MARGIN
			Corner.TopRight -> right to MARGIN
			Corner.BottomLeft -> MARGIN to bottom
			Corner.BottomRight -> right to bottom
		}
	}

	// --- Helpers ---

	/** The deepest node under the point, or null. */
	internal fun hitTest(root: UiNode, x: Int, y: Int): UiNode? {
		fun visit(node: UiNode): UiNode? {
			for (child in node.children.asReversed()) {
				visit(child)?.let { return it }
			}
			return if (node !== root && node.boundsInRoot.contains(x, y)) node else null
		}
		return visit(root)
	}

	/** The node's own source, or its closest ancestor's if it was created before capturing started. */
	private fun nearestSource(node: UiNode): SourceTrace? {
		var current: UiNode? = node
		while (current != null) {
			current.debugSource?.let { return it }
			current = current.parent
		}
		return null
	}

	private fun typeName(node: UiNode): String {
		val key = node.typeKey
		val name = if (key is Class<*>) key.simpleName else key::class.java.simpleName
		return name.removeSuffix("TypeKey").ifEmpty { "Node" }
	}

	/** Dev tools must never break the game: log the first failure and carry on. */
	private inline fun <T> guard(default: T, block: () -> T): T = try {
		block()
	} catch (t: Throwable) {
		report(t)
		default
	}

	private inline fun guard(block: () -> Unit) = guard(Unit, block)

	private fun report(t: Throwable) {
		if (reportedFailure) return
		reportedFailure = true
		logger.log(System.Logger.Level.WARNING, "UI dev overlay failed; it will keep trying quietly", t)
	}
}
