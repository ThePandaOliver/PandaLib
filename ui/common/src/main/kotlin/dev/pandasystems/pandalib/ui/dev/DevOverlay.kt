package dev.pandasystems.pandalib.ui.dev

import dev.pandasystems.pandalib.ui.hotreload.HotReloadStatus
import dev.pandasystems.pandalib.ui.hotreload.HotReloadUi
import dev.pandasystems.pandalib.ui.input.MouseButtons
import dev.pandasystems.pandalib.ui.render.DrawScope
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * A small dev-only box drawn on top of every UI screen (like the Next.js dev indicator).
 *
 * It can be dragged and snaps to the nearest screen corner. For now it only shows when a hot reload is in
 * progress (a spinner around its edge); it is the place for future debug options.
 *
 * It is dormant unless hot reload was enabled by the dependent project (see [HotReloadUi.init]).
 */
object DevOverlay {
	enum class Corner { TopLeft, TopRight, BottomLeft, BottomRight }

	private const val SIZE = 24
	private const val MARGIN = 6
	private const val RING = SIZE - 2
	private const val RING_THICKNESS = 2
	private const val SPIN_NANOS = 900_000_000L

	private const val BACKGROUND = 0xE0141418.toInt()
	private const val BORDER = 0xFF3A3A44.toInt()
	private const val BORDER_ERROR = 0xFFEF4444.toInt()
	private const val RING_BASE = 0x33FFFFFF
	private const val SPINNER_RGB = 0x60A5FA
	private const val DOT_OK = 0xFF4ADE80.toInt()
	private const val DOT_ERROR = 0xFFEF4444.toInt()
	private const val DOT_BUSY = 0xFF60A5FA.toInt()

	/** Corner the box snaps to. Shared by all screens, so it stays where you put it. */
	@Volatile
	var corner: Corner = Corner.BottomLeft

	private var posX = 0f
	private var posY = 0f
	private var placed = false
	private var lastFrameNanos = 0L

	private var dragging = false
	private var grabOffsetX = 0.0
	private var grabOffsetY = 0.0

	val isVisible: Boolean
		get() = HotReloadUi.isEnabled

	fun render(draw: DrawScope, screenWidth: Int, screenHeight: Int) {
		if (!isVisible) return

		val now = System.nanoTime()
		val (targetX, targetY) = origin(corner, screenWidth, screenHeight)
		if (!placed) {
			posX = targetX.toFloat()
			posY = targetY.toFloat()
			placed = true
		} else if (!dragging) {
			val dt = ((now - lastFrameNanos) / 1_000_000_000.0).coerceIn(0.0, 0.1)
			val k = (1.0 - exp(-dt * 20.0)).toFloat()
			posX += (targetX - posX) * k
			posY += (targetY - posY) * k
		}
		lastFrameNanos = now

		val x = posX.roundToInt()
		val y = posY.roundToInt()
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

		if (busy) {
			drawSpinner(draw, x + 1, y + 1, now)
		}
	}

	private fun drawSpinner(draw: DrawScope, rx: Int, ry: Int, nowNanos: Long) {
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

	fun mousePressed(x: Double, y: Double, button: Int): Boolean {
		if (!isVisible || !placed || button != MouseButtons.LEFT) return false
		if (x < posX || x >= posX + SIZE || y < posY || y >= posY + SIZE) return false
		dragging = true
		grabOffsetX = x - posX
		grabOffsetY = y - posY
		return true
	}

	fun mouseDragged(x: Double, y: Double, screenWidth: Int, screenHeight: Int): Boolean {
		if (!dragging) return false
		posX = (x - grabOffsetX).toFloat().coerceIn(0f, (screenWidth - SIZE).coerceAtLeast(0).toFloat())
		posY = (y - grabOffsetY).toFloat().coerceIn(0f, (screenHeight - SIZE).coerceAtLeast(0).toFloat())
		return true
	}

	fun mouseReleased(button: Int, screenWidth: Int, screenHeight: Int): Boolean {
		if (!dragging || button != MouseButtons.LEFT) return false
		dragging = false
		val centerX = posX + SIZE / 2f
		val centerY = posY + SIZE / 2f
		val left = centerX < screenWidth / 2f
		val top = centerY < screenHeight / 2f
		corner = when {
			top && left -> Corner.TopLeft
			top -> Corner.TopRight
			left -> Corner.BottomLeft
			else -> Corner.BottomRight
		}
		return true
	}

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
}
