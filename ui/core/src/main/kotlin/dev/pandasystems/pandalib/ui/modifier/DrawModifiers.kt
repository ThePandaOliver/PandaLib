package dev.pandasystems.pandalib.ui.modifier

import dev.pandasystems.pandalib.ui.inspector.hexColor
import dev.pandasystems.pandalib.ui.render.ClipModifier
import dev.pandasystems.pandalib.ui.render.ContentDrawScope
import dev.pandasystems.pandalib.ui.render.DrawModifier
import dev.pandasystems.pandalib.ui.render.DrawScope
import dev.pandasystems.pandalib.ui.render.UiId

fun Modifier.background(color: Int): Modifier =
	this then BackgroundColorModifier(color)

fun Modifier.background(sprite: UiId, tint: Int = -1): Modifier =
	this then BackgroundSpriteModifier(sprite, tint)

fun Modifier.border(width: Int = 1, color: Int): Modifier =
	this then BorderModifier(width, color)

fun Modifier.clipToBounds(): Modifier =
	this then ClipToBoundsModifier

fun Modifier.drawBehind(onDraw: DrawScope.() -> Unit): Modifier =
	this then DrawBehindModifier(onDraw)

fun Modifier.drawWithContent(onDraw: ContentDrawScope.() -> Unit): Modifier =
	this then DrawWithContentModifier(onDraw)

private data class BackgroundColorModifier(val color: Int) : DrawModifier {
	override val debugName get() = "background"
	override val debugProperties get() = mapOf("color" to hexColor(color))

	override fun ContentDrawScope.draw() {
		fillRect(0, 0, size.width, size.height, color)
		drawContent()
	}
}

private data class BackgroundSpriteModifier(
	val sprite: UiId,
	val tint: Int
) : DrawModifier {
	override val debugName get() = "background"
	override val debugProperties get() = mapOf("sprite" to sprite, "tint" to hexColor(tint))

	override fun ContentDrawScope.draw() {
		drawSprite(sprite, 0, 0, size.width, size.height, tint)
		drawContent()
	}
}

private data class BorderModifier(
	val borderWidth: Int,
	val color: Int
) : DrawModifier {
	override val debugName get() = "border"
	override val debugProperties get() = mapOf("width" to borderWidth, "color" to hexColor(color))

	override fun ContentDrawScope.draw() {
		drawContent()
		drawBorder(0, 0, size.width, size.height, borderWidth, color)
	}
}

private object ClipToBoundsModifier : ClipModifier {
	override val debugName get() = "clipToBounds"
}

private class DrawBehindModifier(
	private val onDraw: DrawScope.() -> Unit
) : DrawModifier {
	override val debugName get() = "drawBehind"

	override fun ContentDrawScope.draw() {
		onDraw()
		drawContent()
	}
}

private class DrawWithContentModifier(
	private val onDraw: ContentDrawScope.() -> Unit
) : DrawModifier {
	override val debugName get() = "drawWithContent"

	override fun ContentDrawScope.draw() {
		onDraw()
	}
}
