package dev.pandasystems.pandalib.ui.minecraft

import dev.pandasystems.pandalib.ui.render.SizedDrawScope
import dev.pandasystems.pandalib.ui.render.UiCursor
import dev.pandasystems.pandalib.ui.render.UiId
import dev.pandasystems.pandalib.ui.render.UiItem
import dev.pandasystems.pandalib.ui.render.UiText
import dev.pandasystems.pandalib.ui.unit.IntSize
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines

/** Draws the UI with the game's GUI graphics. */
class MinecraftDrawScope(
	val graphics: GuiGraphicsExtractor,
	val font: Font = Minecraft.getInstance().font
) : SizedDrawScope {
	private var currentSize: IntSize = IntSize.Zero
	override val size: IntSize get() = currentSize

	override fun withSize(size: IntSize, block: () -> Unit) {
		val prev = currentSize
		currentSize = size
		try {
			block()
		} finally {
			currentSize = prev
		}
	}

	override fun fillRect(x: Int, y: Int, width: Int, height: Int, color: Int) {
		if (width <= 0 || height <= 0) return
		graphics.fill(x, y, x + width, y + height, color)
	}

	override fun fillGradient(x: Int, y: Int, width: Int, height: Int, topColor: Int, bottomColor: Int) {
		if (width <= 0 || height <= 0) return
		graphics.fillGradient(x, y, x + width, y + height, topColor, bottomColor)
	}

	override fun drawBorder(x: Int, y: Int, width: Int, height: Int, thickness: Int, color: Int) {
		if (width <= 0 || height <= 0 || thickness <= 0) return
		val t = thickness.coerceAtMost(minOf(width, height))
		if (t == 1) {
			graphics.outline(x, y, width, height, color)
			return
		}
		graphics.fill(x, y, x + width, y + t, color)
		graphics.fill(x, y + height - t, x + width, y + height, color)
		graphics.fill(x, y + t, x + t, y + height - t, color)
		graphics.fill(x + width - t, y + t, x + width, y + height - t, color)
	}

	override fun drawSprite(sprite: UiId, x: Int, y: Int, width: Int, height: Int, color: Int) {
		if (width <= 0 || height <= 0) return
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite.toIdentifier(), x, y, width, height, color)
	}

	override fun drawTexture(
		texture: UiId,
		x: Int,
		y: Int,
		u: Float,
		v: Float,
		width: Int,
		height: Int,
		srcWidth: Int,
		srcHeight: Int,
		textureWidth: Int,
		textureHeight: Int,
		color: Int
	) {
		if (width <= 0 || height <= 0) return
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			texture.toIdentifier(),
			x, y, u, v, width, height, srcWidth, srcHeight, textureWidth, textureHeight, color
		)
	}

	override fun drawText(text: String, x: Int, y: Int, color: Int, shadow: Boolean) {
		graphics.text(font, text, x, y, color, shadow)
	}

	override fun drawText(text: UiText, x: Int, y: Int, color: Int, shadow: Boolean) {
		graphics.text(font, text.toFormattedCharSequence(), x, y, color, shadow)
	}

	override fun drawItem(item: UiItem, x: Int, y: Int, decorations: Boolean, countText: String?) {
		val stack = item.toItemStack()
		if (stack.isEmpty) return
		graphics.item(stack, x, y)
		if (decorations) {
			graphics.itemDecorations(font, stack, x, y, countText)
		}
	}

	override fun setTooltip(lines: List<UiText>, screenX: Int, screenY: Int) {
		graphics.setTooltipForNextFrame(lines.map { it.toFormattedCharSequence() }, screenX, screenY)
	}

	override fun requestCursor(cursor: UiCursor) {
		graphics.requestCursor(cursor.toCursorType())
	}

	override fun clipRect(x: Int, y: Int, width: Int, height: Int, block: () -> Unit) {
		graphics.enableScissor(x, y, x + width, y + height)
		try {
			block()
		} finally {
			graphics.disableScissor()
		}
	}

	override fun translate(dx: Float, dy: Float, block: () -> Unit) {
		if (dx == 0f && dy == 0f) {
			block()
			return
		}
		graphics.pose().pushMatrix()
		graphics.pose().translate(dx, dy)
		try {
			block()
		} finally {
			graphics.pose().popMatrix()
		}
	}
}
