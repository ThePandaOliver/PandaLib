package dev.pandasystems.pandalib.ui.fabric

import androidx.compose.runtime.Composable
import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.ui.dsl.UiScope
import dev.pandasystems.pandalib.ui.surface.ComposableHudHost
import dev.pandasystems.pandalib.ui.surface.HudAnchor
import dev.pandasystems.pandalib.ui.surface.UiClientPlatform
import dev.pandasystems.pandalib.ui.surface.VanillaHudLayer
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.resources.Identifier

@AutoService(UiClientPlatform::class)
class FabricUiClientPlatform : UiClientPlatform {
	override fun registerHud(
		id: Identifier,
		anchor: HudAnchor,
		content: @Composable UiScope.() -> Unit,
	) {
		val hudHost = ComposableHudHost(content)
		val element = HudElement { graphics, deltaTracker ->
			hudHost.extractRenderState(graphics, deltaTracker)
		}

		when (anchor) {
			HudAnchor.First -> HudElementRegistry.addFirst(id, element)
			HudAnchor.Last -> HudElementRegistry.addLast(id, element)
			is HudAnchor.Before -> HudElementRegistry.attachElementBefore(anchor.layer.toFabricId(), id, element)
			is HudAnchor.After -> HudElementRegistry.attachElementAfter(anchor.layer.toFabricId(), id, element)
		}
	}

	private fun VanillaHudLayer.toFabricId(): Identifier = when (this) {
		VanillaHudLayer.CROSSHAIR -> VanillaHudElements.CROSSHAIR
		VanillaHudLayer.HOTBAR -> VanillaHudElements.HOTBAR
		VanillaHudLayer.HEALTH -> VanillaHudElements.HEALTH_BAR
		VanillaHudLayer.ARMOR -> VanillaHudElements.ARMOR_BAR
		VanillaHudLayer.FOOD -> VanillaHudElements.FOOD_BAR
		VanillaHudLayer.AIR -> VanillaHudElements.AIR_BAR
		VanillaHudLayer.EXPERIENCE_LEVEL -> VanillaHudElements.EXPERIENCE_LEVEL
		VanillaHudLayer.EFFECTS -> VanillaHudElements.MOB_EFFECTS
		VanillaHudLayer.BOSS_BAR -> VanillaHudElements.BOSS_BAR
		VanillaHudLayer.SCOREBOARD -> VanillaHudElements.SCOREBOARD
		VanillaHudLayer.CHAT -> VanillaHudElements.CHAT
		VanillaHudLayer.PLAYER_LIST -> VanillaHudElements.PLAYER_LIST
		VanillaHudLayer.SUBTITLES -> VanillaHudElements.SUBTITLES
	}
}
