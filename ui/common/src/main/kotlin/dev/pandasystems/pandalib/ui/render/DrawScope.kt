package dev.pandasystems.pandalib.ui.render

import dev.pandasystems.pandalib.ui.dev.PandaDevApi
import com.mojang.blaze3d.platform.cursor.CursorType
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.UiNode
import dev.pandasystems.pandalib.ui.unit.IntSize
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack

interface DrawScope {
	val size: IntSize
	val font: Font?
	val graphics: GuiGraphicsExtractor?

	fun fillRect(x: Int, y: Int, width: Int, height: Int, color: Int)

	fun fillGradient(x: Int, y: Int, width: Int, height: Int, topColor: Int, bottomColor: Int)

	fun drawBorder(x: Int, y: Int, width: Int, height: Int, thickness: Int, color: Int)

	fun drawSprite(
		sprite: Identifier,
		x: Int,
		y: Int,
		width: Int,
		height: Int,
		color: Int = -1
	)

	fun drawTexture(
		texture: Identifier,
		x: Int,
		y: Int,
		u: Float,
		v: Float,
		width: Int,
		height: Int,
		srcWidth: Int = width,
		srcHeight: Int = height,
		textureWidth: Int = 256,
		textureHeight: Int = 256,
		color: Int = -1
	)

	fun drawText(
		text: String,
		x: Int,
		y: Int,
		color: Int,
		shadow: Boolean = true
	)

	fun drawText(
		text: Component,
		x: Int,
		y: Int,
		color: Int,
		shadow: Boolean = true
	)

	fun drawText(
		text: FormattedCharSequence,
		x: Int,
		y: Int,
		color: Int,
		shadow: Boolean = true
	)

	fun drawItem(
		stack: ItemStack,
		x: Int,
		y: Int,
		decorations: Boolean = true,
		countText: String? = null
	)

	fun setTooltip(text: Component, screenX: Int, screenY: Int)

	fun setTooltip(lines: List<FormattedCharSequence>, screenX: Int, screenY: Int)

	fun setTooltip(stack: ItemStack, screenX: Int, screenY: Int)

	fun requestCursor(cursorType: CursorType)

	fun clipRect(x: Int, y: Int, width: Int, height: Int, block: () -> Unit)

	fun translate(dx: Float, dy: Float, block: () -> Unit)
}

interface ContentDrawScope : DrawScope {
	fun drawContent()
}

interface DrawModifier : Modifier.Element {
	fun ContentDrawScope.draw()
}

interface ClipModifier : Modifier.Element

/** A [DrawScope] that [renderUiTree] can draw a node tree into. */
@PandaDevApi
interface SizedDrawScope : DrawScope {
	/** Runs [block] with [DrawScope.size] set to [size]. */
	fun withSize(size: IntSize, block: () -> Unit)
}

class MinecraftDrawScope(
	override val graphics: GuiGraphicsExtractor,
	override val font: Font = Minecraft.getInstance().font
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

	override fun drawSprite(
		sprite: Identifier,
		x: Int,
		y: Int,
		width: Int,
		height: Int,
		color: Int
	) {
		if (width <= 0 || height <= 0) return
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height, color)
	}

	override fun drawTexture(
		texture: Identifier,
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
			texture,
			x,
			y,
			u,
			v,
			width,
			height,
			srcWidth,
			srcHeight,
			textureWidth,
			textureHeight,
			color
		)
	}

	override fun drawText(text: String, x: Int, y: Int, color: Int, shadow: Boolean) {
		graphics.text(font, text, x, y, color, shadow)
	}

	override fun drawText(text: Component, x: Int, y: Int, color: Int, shadow: Boolean) {
		graphics.text(font, text, x, y, color, shadow)
	}

	override fun drawText(text: FormattedCharSequence, x: Int, y: Int, color: Int, shadow: Boolean) {
		graphics.text(font, text, x, y, color, shadow)
	}

	override fun drawItem(stack: ItemStack, x: Int, y: Int, decorations: Boolean, countText: String?) {
		if (stack.isEmpty) return
		graphics.item(stack, x, y)
		if (decorations) {
			graphics.itemDecorations(font, stack, x, y, countText)
		}
	}

	override fun setTooltip(text: Component, screenX: Int, screenY: Int) {
		graphics.setTooltipForNextFrame(text, screenX, screenY)
	}

	override fun setTooltip(lines: List<FormattedCharSequence>, screenX: Int, screenY: Int) {
		graphics.setTooltipForNextFrame(lines, screenX, screenY)
	}

	override fun setTooltip(stack: ItemStack, screenX: Int, screenY: Int) {
		if (!stack.isEmpty) {
			graphics.setTooltipForNextFrame(font, stack, screenX, screenY)
		}
	}

	override fun requestCursor(cursorType: CursorType) {
		graphics.requestCursor(cursorType)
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

fun renderUiTree(root: UiNode, drawScope: MinecraftDrawScope) {
	renderNode(root, drawScope)
}

@PandaDevApi
fun renderUiTree(root: UiNode, drawScope: SizedDrawScope) {
	renderNode(root, drawScope)
}

private fun renderNode(node: UiNode, drawScope: SizedDrawScope) {
	drawScope.translate(node.x.toFloat(), node.y.toFloat()) {
		renderCoordinator(node, node.coordinatorChain, drawScope)
	}
	node.needsDraw = false
}

private fun renderCoordinator(
	node: UiNode,
	coordinator: UiNode.NodeCoordinator,
	drawScope: SizedDrawScope
) {
	val coordSize = IntSize(coordinator.width, coordinator.height)
	val element = coordinator.element
	val next = coordinator.next

	fun drawNext() {
		if (next != null) {
			drawScope.translate(
				next.offsetInParentCoordinator.x.toFloat(),
				next.offsetInParentCoordinator.y.toFloat()
			) {
				renderCoordinator(node, next, drawScope)
			}
		} else {
			drawScope.withSize(coordSize) {
				node.drawCallback?.invoke(drawScope)
			}
			for (child in node.children) {
				renderNode(child, drawScope)
			}
		}
	}

	when (element) {
		is DrawModifier -> {
			drawScope.withSize(coordSize) {
				val contentScope = object : ContentDrawScope, DrawScope by drawScope {
					override fun drawContent() = drawNext()
				}
				with(element) {
					contentScope.draw()
				}
			}
		}

		is ClipModifier -> {
			drawScope.clipRect(0, 0, coordSize.width, coordSize.height) {
				drawNext()
			}
		}

		else -> drawNext()
	}
}
