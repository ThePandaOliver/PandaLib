package dev.pandasystems.pandalib.ui.surface

import androidx.compose.runtime.Composable
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.dsl.ManagedComposition
import dev.pandasystems.pandalib.ui.minecraft.MinecraftDrawScope
import dev.pandasystems.pandalib.ui.minecraft.MinecraftUi
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseClicked
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseDragged
import dev.pandasystems.pandalib.ui.minecraft.dispatchMouseReleased
import dev.pandasystems.pandalib.ui.minecraft.fromMinecraft
import dev.pandasystems.pandalib.ui.minecraft.toCursorType
import dev.pandasystems.pandalib.ui.minecraft.toFormattedCharSequence
import dev.pandasystems.pandalib.ui.render.drawErrorOverlay
import dev.pandasystems.pandalib.ui.render.renderUiTree
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor

class ComposableHudHost(
	content: @Composable UiScope.() -> Unit
) {
	private val composition = ManagedComposition(MinecraftUi.content(content))

	init {
		MinecraftUi.install()
	}

	fun extractRenderState(graphics: GuiGraphicsExtractor, deltaTracker: DeltaTracker) {
		val width = graphics.guiWidth()
		val height = graphics.guiHeight()
		val drawScope = MinecraftDrawScope(graphics, Minecraft.getInstance().font)
		composition.use { host ->
			host.layout(width, height)
			renderUiTree(host.rootNode, drawScope)
		}
		// Half height, so a broken overlay does not hide the whole game
		composition.error?.let { drawScope.drawErrorOverlay(it, width, height / 2) }
	}

	fun dispose() {
		composition.dispose()
	}
}
