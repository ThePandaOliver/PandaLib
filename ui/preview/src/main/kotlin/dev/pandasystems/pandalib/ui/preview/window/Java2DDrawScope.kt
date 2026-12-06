package dev.pandasystems.pandalib.ui.preview.window

import com.mojang.blaze3d.platform.cursor.CursorType
import dev.pandasystems.pandalib.ui.render.SizedDrawScope
import dev.pandasystems.pandalib.ui.unit.IntSize
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.image.BufferedImage

/** Draws the UI into a Java2D surface, with the game's font and textures, so it can be shown without the game. */
internal class Java2DDrawScope(private val g: Graphics2D) : SizedDrawScope {
	private var currentSize = IntSize.Zero
	override val size: IntSize get() = currentSize
	override val font: Font? get() = null
	override val graphics: GuiGraphicsExtractor? get() = null

	/** The tooltip asked for during this frame, drawn on top by [drawTooltip]. */
	var pendingTooltip: List<FormattedCharSequence>? = null
		private set
	var pendingTooltipAt: Pair<Int, Int> = 0 to 0
		private set
	var requestedCursor: CursorType? = null
		private set

	override fun withSize(size: IntSize, block: () -> Unit) {
		val previous = currentSize
		currentSize = size
		try {
			block()
		} finally {
			currentSize = previous
		}
	}

	override fun fillRect(x: Int, y: Int, width: Int, height: Int, color: Int) {
		if (width <= 0 || height <= 0) return
		g.color = Color(color, true)
		g.fillRect(x, y, width, height)
	}

	override fun fillGradient(x: Int, y: Int, width: Int, height: Int, topColor: Int, bottomColor: Int) {
		if (width <= 0 || height <= 0) return
		g.paint = GradientPaint(0f, y.toFloat(), Color(topColor, true), 0f, (y + height).toFloat(), Color(bottomColor, true))
		g.fillRect(x, y, width, height)
	}

	override fun drawBorder(x: Int, y: Int, width: Int, height: Int, thickness: Int, color: Int) {
		if (width <= 0 || height <= 0 || thickness <= 0) return
		val t = thickness.coerceAtMost(minOf(width, height))
		fillRect(x, y, width, t, color)
		fillRect(x, y + height - t, width, t, color)
		fillRect(x, y + t, t, height - 2 * t, color)
		fillRect(x + width - t, y + t, t, height - 2 * t, color)
	}

	override fun drawSprite(sprite: Identifier, x: Int, y: Int, width: Int, height: Int, color: Int) {
		if (width <= 0 || height <= 0) return
		val found = PreviewAssets.sprite(sprite.namespace, sprite.path)
		if (found == null) {
			missing(x, y, width, height)
			return
		}
		val image = found.image
		val s = found.scaling
		if (!s.nineSlice) {
			g.drawImage(image, x, y, x + width, y + height, 0, 0, image.width, image.height, null)
			return
		}
		// Corners keep their size, edges and the middle stretch.
		val left = s.left.coerceAtMost(width / 2)
		val right = s.right.coerceAtMost(width - left)
		val top = s.top.coerceAtMost(height / 2)
		val bottom = s.bottom.coerceAtMost(height - top)
		val xs = intArrayOf(0, s.left, image.width - s.right, image.width)
		val ys = intArrayOf(0, s.top, image.height - s.bottom, image.height)
		val dx = intArrayOf(x, x + left, x + width - right, x + width)
		val dy = intArrayOf(y, y + top, y + height - bottom, y + height)
		for (row in 0..2) for (col in 0..2) {
			if (dx[col + 1] <= dx[col] || dy[row + 1] <= dy[row]) continue
			g.drawImage(image, dx[col], dy[row], dx[col + 1], dy[row + 1], xs[col], ys[row], xs[col + 1], ys[row + 1], null)
		}
	}

	override fun drawTexture(
		texture: Identifier, x: Int, y: Int, u: Float, v: Float, width: Int, height: Int,
		srcWidth: Int, srcHeight: Int, textureWidth: Int, textureHeight: Int, color: Int
	) {
		if (width <= 0 || height <= 0) return
		val image = PreviewAssets.image(texture.namespace, texture.path)
		if (image == null) {
			missing(x, y, width, height)
			return
		}
		val sx = image.width.toFloat() / textureWidth
		val sy = image.height.toFloat() / textureHeight
		g.drawImage(
			image, x, y, x + width, y + height,
			(u * sx).toInt(), (v * sy).toInt(), ((u + srcWidth) * sx).toInt(), ((v + srcHeight) * sy).toInt(), null
		)
	}

	override fun drawText(text: String, x: Int, y: Int, color: Int, shadow: Boolean) =
		drawChars(text.codePoints().toArray().map { StyledChar(it, net.minecraft.network.chat.Style.EMPTY) }, x, y, color, shadow)

	override fun drawText(text: Component, x: Int, y: Int, color: Int, shadow: Boolean) =
		drawChars(PreviewFont.chars(text), x, y, color, shadow)

	override fun drawText(text: FormattedCharSequence, x: Int, y: Int, color: Int, shadow: Boolean) =
		drawChars(PreviewFont.chars(text), x, y, color, shadow)

	private fun drawChars(chars: List<StyledChar>, x: Int, y: Int, color: Int, shadow: Boolean) {
		val base = if ((color ushr 24) == 0) color or (0xFF shl 24) else color
		if (shadow) drawPass(chars, x + 1, y + 1, base, shadowed = true)
		drawPass(chars, x, y, base, shadowed = false)
	}

	private fun drawPass(chars: List<StyledChar>, x: Int, y: Int, base: Int, shadowed: Boolean) {
		var cursor = x
		for (char in chars) {
			val styled = char.style.color?.value?.let { (base and (0xFF shl 24)) or it } ?: base
			val argb = if (shadowed) (styled and (0xFF shl 24)) or ((styled and 0xFCFCFC) ushr 2) else styled
			PreviewFont.glyph(char.codePoint, argb)?.let { glyph ->
				g.drawImage(glyph, cursor, y, null)
				if (char.style.isBold) g.drawImage(glyph, cursor + 1, y, null)
			}
			cursor += PreviewFont.advance(char.codePoint, char.style.isBold)
		}
	}

	override fun drawItem(stack: ItemStack, x: Int, y: Int, decorations: Boolean, countText: String?) {
		val name = runCatching { if (stack.isEmpty) null else BuiltInRegistries.ITEM.getKey(stack.item).let { it.namespace to it.path } }.getOrNull()
			?: return
		val texture = PreviewAssets.image(name.first, "textures/item/${name.second}.png")
		if (texture != null) {
			g.drawImage(texture, x, y, x + 16, y + 16, 0, 0, texture.width, texture.width, null)
		} else {
			// Block items have no flat texture; show a stand in with the item's initial.
			g.color = Color(Color.HSBtoRGB((name.second.hashCode() and 0xFF) / 255f, 0.4f, 0.65f))
			g.fillRect(x + 1, y + 1, 14, 14)
			drawText(name.second.take(2), x + 3, y + 4, 0xFFFFFFFF.toInt(), true)
		}
		if (decorations) {
			val label = countText ?: stack.count.takeIf { it > 1 }?.toString()
			if (label != null) drawText(label, x + 17 - PreviewFont.width(label), y + 9, 0xFFFFFFFF.toInt(), true)
		}
	}

	override fun setTooltip(text: Component, screenX: Int, screenY: Int) {
		pendingTooltip = PreviewFont.split(text, Int.MAX_VALUE / 2)
		pendingTooltipAt = screenX to screenY
	}

	override fun setTooltip(lines: List<FormattedCharSequence>, screenX: Int, screenY: Int) {
		pendingTooltip = lines
		pendingTooltipAt = screenX to screenY
	}

	override fun setTooltip(stack: ItemStack, screenX: Int, screenY: Int) = Unit

	override fun requestCursor(cursorType: CursorType) {
		requestedCursor = cursorType
	}

	override fun clipRect(x: Int, y: Int, width: Int, height: Int, block: () -> Unit) {
		val previous = g.clip
		g.clipRect(x, y, width, height)
		try {
			block()
		} finally {
			g.clip = previous
		}
	}

	override fun translate(dx: Float, dy: Float, block: () -> Unit) {
		if (dx == 0f && dy == 0f) return block()
		g.translate(dx.toDouble(), dy.toDouble())
		try {
			block()
		} finally {
			g.translate(-dx.toDouble(), -dy.toDouble())
		}
	}

	/** Draws a tooltip the way the game does, near [x], [y] but kept inside the image. */
	fun drawTooltip(lines: List<FormattedCharSequence>, x: Int, y: Int, imageWidth: Int, imageHeight: Int) {
		if (lines.isEmpty()) return
		val chars = lines.map { PreviewFont.chars(it) }
		val width = chars.maxOf { PreviewFont.advance(it) }
		val height = chars.size * 10 - 1
		val left = (x + 12).coerceAtMost(imageWidth - width - 8).coerceAtLeast(4)
		val top = (y - 12).coerceAtMost(imageHeight - height - 6).coerceAtLeast(4)
		fillRect(left - 3, top - 3, width + 6, height + 6, 0xF0100010.toInt())
		drawBorder(left - 3, top - 3, width + 6, height + 6, 1, 0xFF28007F.toInt())
		for ((index, line) in chars.withIndex()) drawChars(line, left, top + index * 10, 0xFFFFFFFF.toInt(), true)
	}

	private fun missing(x: Int, y: Int, width: Int, height: Int) {
		fillRect(x, y, width, height, 0xFFF800F8.toInt())
		fillRect(x + width / 2, y, width - width / 2, height / 2, 0xFF000000.toInt())
		fillRect(x, y + height / 2, width / 2, height - height / 2, 0xFF000000.toInt())
	}

	companion object {
		fun newImage(width: Int, height: Int) = BufferedImage(width.coerceAtLeast(1), height.coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB)
	}
}
