package dev.pandasystems.pandalib.ui.neoforge

import androidx.compose.runtime.Composable
import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.surface.ComposableHudHost
import dev.pandasystems.pandalib.ui.surface.HudAnchor
import dev.pandasystems.pandalib.ui.surface.UiClientPlatform
import dev.pandasystems.pandalib.ui.surface.VanillaHudLayer
import net.minecraft.resources.Identifier
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent
import net.neoforged.neoforge.client.gui.GuiLayer
import net.neoforged.neoforge.client.gui.VanillaGuiLayers

@AutoService(UiClientPlatform::class)
class NeoForgeUiClientPlatform : UiClientPlatform {
	override fun registerHud(
		id: Identifier,
		anchor: HudAnchor,
		content: @Composable UiScope.() -> Unit,
	) {
		val hudHost = ComposableHudHost(content)
		val layer = GuiLayer { graphics, deltaTracker ->
			hudHost.extractRenderState(graphics, deltaTracker)
		}

		enqueue { event ->
			when (anchor) {
				HudAnchor.First -> event.registerBelowAll(id, layer)
				HudAnchor.Last -> event.registerAboveAll(id, layer)
				is HudAnchor.Before -> event.registerBelow(anchor.layer.toNeoForgeId(), id, layer)
				is HudAnchor.After -> event.registerAbove(anchor.layer.toNeoForgeId(), id, layer)
			}
		}
	}

	private fun VanillaHudLayer.toNeoForgeId(): Identifier = when (this) {
		VanillaHudLayer.CROSSHAIR -> VanillaGuiLayers.CROSSHAIR
		VanillaHudLayer.HOTBAR -> VanillaGuiLayers.HOTBAR
		VanillaHudLayer.HEALTH -> VanillaGuiLayers.PLAYER_HEALTH
		VanillaHudLayer.ARMOR -> VanillaGuiLayers.ARMOR_LEVEL
		VanillaHudLayer.FOOD -> VanillaGuiLayers.FOOD_LEVEL
		VanillaHudLayer.AIR -> VanillaGuiLayers.AIR_LEVEL
		VanillaHudLayer.EXPERIENCE_LEVEL -> VanillaGuiLayers.EXPERIENCE_LEVEL
		VanillaHudLayer.EFFECTS -> VanillaGuiLayers.EFFECTS
		VanillaHudLayer.BOSS_BAR -> VanillaGuiLayers.BOSS_OVERLAY
		VanillaHudLayer.SCOREBOARD -> VanillaGuiLayers.SCOREBOARD_SIDEBAR
		VanillaHudLayer.CHAT -> VanillaGuiLayers.CHAT
		VanillaHudLayer.PLAYER_LIST -> VanillaGuiLayers.TAB_LIST
		VanillaHudLayer.SUBTITLES -> VanillaGuiLayers.SUBTITLE_OVERLAY
	}

	companion object {
		private val queuedActions = mutableListOf<(RegisterGuiLayersEvent) -> Unit>()

		private fun enqueue(action: (RegisterGuiLayersEvent) -> Unit) {
			synchronized(queuedActions) {
				queuedActions.add(action)
			}
		}

		internal fun onRegisterGuiLayers(event: RegisterGuiLayersEvent) {
			synchronized(queuedActions) {
				queuedActions.forEach { it(event) }
				queuedActions.clear()
			}
		}
	}
}
