package dev.pandasystems.pandalib.ui.surface

import dev.pandasystems.pandalib.ui.animation.UiFrameClock
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.render.MinecraftDrawScope
import dev.pandasystems.pandalib.ui.render.renderUiTree
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor

class ComposableHudHost(
	content: UiScope.() -> Unit
) {
	private val composition = ManagedComposition(MinecraftMainDispatcher, content)

	fun extractRenderState(graphics: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
		UiFrameClock.advanceFrame()
		val width = graphics.guiWidth()
		val height = graphics.guiHeight()
		val activeHost = composition.layout(width, height)
		val drawScope = MinecraftDrawScope(graphics, Minecraft.getInstance().font)
		renderUiTree(activeHost.rootNode, drawScope)
	}

	fun dispose() {
		composition.dispose()
	}
}
