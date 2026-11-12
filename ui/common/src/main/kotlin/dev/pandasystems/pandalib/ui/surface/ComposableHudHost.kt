package dev.pandasystems.pandalib.ui.surface

import dev.pandasystems.pandalib.ui.animation.UiFrameClock
import dev.pandasystems.pandalib.ui.dsl.CompositionHost
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.hotreload.HotReloadUi
import dev.pandasystems.pandalib.ui.render.MinecraftDrawScope
import dev.pandasystems.pandalib.ui.render.renderUiTree
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor

class ComposableHudHost(
	content: UiScope.() -> Unit
) : ReloadableUiSurface {
	private val content: UiScope.() -> Unit = HotReloadUi.autoContent(content)
	private var host: CompositionHost? = null

	init {
		UiReloadRegistry.register(this)
	}

	private fun ensureHost(): CompositionHost {
		val existing = host
		if (existing != null) return existing
		val created = UiReloadRegistry.withComposingSurface(this) {
			CompositionHost(
				coroutineContext = MinecraftMainDispatcher,
				content = content
			)
		}
		host = created
		return created
	}

	override fun reloadComposition() {
		host?.dispose()
		host = null
	}

	fun extractRenderState(graphics: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
		UiFrameClock.advanceFrame()
		val activeHost = ensureHost()
		val width = graphics.guiWidth()
		val height = graphics.guiHeight()
		activeHost.layout(width, height)
		val drawScope = MinecraftDrawScope(graphics, Minecraft.getInstance().font)
		renderUiTree(activeHost.rootNode, drawScope)
	}

	fun dispose() {
		host?.dispose()
		host = null
	}
}
