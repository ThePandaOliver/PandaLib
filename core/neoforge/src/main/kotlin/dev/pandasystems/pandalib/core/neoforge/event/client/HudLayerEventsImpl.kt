package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.HudLayer
import dev.pandasystems.pandalib.core.event.client.HudLayerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext
import dev.pandasystems.pandalib.core.event.client.VanillaHudLayer
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.handles.Identifier
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent
import net.neoforged.neoforge.client.gui.HudLayer as NeoForgeHudLayer
import net.neoforged.neoforge.client.gui.VanillaHudLayers

internal object HudLayerEventsImpl {
	val registerLayers: Event<RegisterHudLayersEventContext> = event()

	internal fun onRegisterGuiLayers(event: RegisterHudLayersEvent) {
		registerLayers.invoke(
			RegisterHudLayersEventContext(
				object : HudLayerRegistrar {
					override fun addFirst(id: Identifier, layer: HudLayer) {
						event.registerBelowAll(id, layer.toNeoForge())
					}

					override fun addLast(id: Identifier, layer: HudLayer) {
						event.registerAboveAll(id, layer.toNeoForge())
					}

					override fun addBefore(anchor: Identifier, id: Identifier, layer: HudLayer) {
						event.registerBelow(anchor, id, layer.toNeoForge())
					}

					override fun addAfter(anchor: Identifier, id: Identifier, layer: HudLayer) {
						event.registerAbove(anchor, id, layer.toNeoForge())
					}

					override fun resolveAnchor(layer: VanillaHudLayer): Identifier = when (layer) {
						VanillaHudLayer.MISC_OVERLAYS -> VanillaHudLayers.CAMERA_OVERLAYS
						VanillaHudLayer.CROSSHAIR -> VanillaHudLayers.CROSSHAIR
						VanillaHudLayer.HOTBAR -> VanillaHudLayers.HOTBAR
						VanillaHudLayer.HEALTH -> VanillaHudLayers.PLAYER_HEALTH
						VanillaHudLayer.ARMOR -> VanillaHudLayers.ARMOR_LEVEL
						VanillaHudLayer.FOOD -> VanillaHudLayers.FOOD_LEVEL
						VanillaHudLayer.AIR -> VanillaHudLayers.AIR_LEVEL
						VanillaHudLayer.MOUNT_HEALTH -> VanillaHudLayers.VEHICLE_HEALTH
						VanillaHudLayer.EXPERIENCE_LEVEL -> VanillaHudLayers.EXPERIENCE_LEVEL
						VanillaHudLayer.HELD_ITEM_TOOLTIP -> VanillaHudLayers.SELECTED_ITEM_NAME
						VanillaHudLayer.SPECTATOR_TOOLTIP -> VanillaHudLayers.SPECTATOR_TOOLTIP
						VanillaHudLayer.MOB_EFFECTS -> VanillaHudLayers.EFFECTS
						VanillaHudLayer.BOSS_BAR -> VanillaHudLayers.BOSS_OVERLAY
						VanillaHudLayer.SLEEP -> VanillaHudLayers.SLEEP_OVERLAY
						VanillaHudLayer.DEMO_OVERLAY -> VanillaHudLayers.DEMO_OVERLAY
						VanillaHudLayer.SCOREBOARD -> VanillaHudLayers.SCOREBOARD_SIDEBAR
						VanillaHudLayer.OVERLAY_MESSAGE -> VanillaHudLayers.OVERLAY_MESSAGE
						VanillaHudLayer.TITLE -> VanillaHudLayers.TITLE
						VanillaHudLayer.CHAT -> VanillaHudLayers.CHAT
						VanillaHudLayer.PLAYER_LIST -> VanillaHudLayers.TAB_LIST
						VanillaHudLayer.SUBTITLES -> VanillaHudLayers.SUBTITLE_OVERLAY
					}
				}
			)
		)
	}

	private fun HudLayer.toNeoForge(): NeoForgeHudLayer = NeoForgeHudLayer { graphics ->
		render(graphics, graphics.deltaTracker())
	}
}
