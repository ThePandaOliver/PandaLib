package dev.pandasystems.pandalib.ui.components.display

import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.modifier.Modifier
import dev.pandasystems.pandalib.ui.node.MeasurePolicy
import net.minecraft.resources.Identifier

private object SpriteTypeKey
private object TextureImageTypeKey

fun UiScope.Sprite(
	sprite: Identifier,
	modifier: Modifier = Modifier,
	defaultWidth: Int = 16,
	defaultHeight: Int = 16,
	tint: Int = -1
) {
	val policy = remember(defaultWidth, defaultHeight) {
		MeasurePolicy { _, constraints ->
			layout(
				constraints.constrainWidth(defaultWidth),
				constraints.constrainHeight(defaultHeight)
			) {}
		}
	}
	emitNode(
		typeKey = SpriteTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) { node ->
		node.drawCallback = {
			drawSprite(sprite, 0, 0, size.width, size.height, tint)
		}
	}
}

fun UiScope.TextureImage(
	texture: Identifier,
	width: Int,
	height: Int,
	modifier: Modifier = Modifier,
	u: Float = 0f,
	v: Float = 0f,
	srcWidth: Int = width,
	srcHeight: Int = height,
	textureWidth: Int = 256,
	textureHeight: Int = 256,
	tint: Int = -1
) {
	val policy = remember(width, height) {
		MeasurePolicy { _, constraints ->
			layout(
				constraints.constrainWidth(width),
				constraints.constrainHeight(height)
			) {}
		}
	}
	emitNode(
		typeKey = TextureImageTypeKey,
		modifier = modifier,
		measurePolicy = policy
	) { node ->
		node.drawCallback = {
			drawTexture(
				texture = texture,
				x = 0,
				y = 0,
				u = u,
				v = v,
				width = size.width,
				height = size.height,
				srcWidth = srcWidth,
				srcHeight = srcHeight,
				textureWidth = textureWidth,
				textureHeight = textureHeight,
				color = tint
			)
		}
	}
}
