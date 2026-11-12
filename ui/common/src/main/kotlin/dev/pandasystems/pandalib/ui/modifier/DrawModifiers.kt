package dev.pandasystems.pandalib.ui.modifier

import dev.pandasystems.pandalib.ui.render.ClipModifier
import dev.pandasystems.pandalib.ui.render.ContentDrawScope
import dev.pandasystems.pandalib.ui.render.DrawModifier
import dev.pandasystems.pandalib.ui.render.DrawScope
import net.minecraft.resources.Identifier

fun Modifier.background(color: Int): Modifier =
	this then BackgroundColorModifier(color)

fun Modifier.background(sprite: Identifier, tint: Int = -1): Modifier =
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
	override fun ContentDrawScope.draw() {
		fillRect(0, 0, size.width, size.height, color)
		drawContent()
	}
}

private data class BackgroundSpriteModifier(
	val sprite: Identifier,
	val tint: Int
) : DrawModifier {
	override fun ContentDrawScope.draw() {
		drawSprite(sprite, 0, 0, size.width, size.height, tint)
		drawContent()
	}
}

private data class BorderModifier(
	val borderWidth: Int,
	val color: Int
) : DrawModifier {
	override fun ContentDrawScope.draw() {
		drawContent()
		drawBorder(0, 0, size.width, size.height, borderWidth, color)
	}
}

private object ClipToBoundsModifier : ClipModifier

private class DrawBehindModifier(
	private val onDraw: DrawScope.() -> Unit
) : DrawModifier {
	override fun ContentDrawScope.draw() {
		onDraw()
		drawContent()
	}
}

private class DrawWithContentModifier(
	private val onDraw: ContentDrawScope.() -> Unit
) : DrawModifier {
	override fun ContentDrawScope.draw() {
		onDraw()
	}
}
