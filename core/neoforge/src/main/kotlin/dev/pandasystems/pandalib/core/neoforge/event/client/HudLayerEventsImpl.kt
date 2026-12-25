package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.HudLayer
import dev.pandasystems.pandalib.core.event.client.HudLayerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext
import dev.pandasystems.pandalib.core.event.client.VanillaHudLayer
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.handles.Identifier
import net.minecraft.client.gui.LayeredDraw
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent
import net.neoforged.neoforge.client.gui.VanillaGuiLayers

internal object HudLayerEventsImpl {
	val registerLayers: Event<RegisterHudLayersEventContext> = event()

	internal fun onRegisterGuiLayers(event: RegisterGuiLayersEvent) {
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
						VanillaHudLayer.MISC_OVERLAYS -> VanillaGuiLayers.CAMERA_OVERLAYS
						VanillaHudLayer.CROSSHAIR -> VanillaGuiLayers.CROSSHAIR
						VanillaHudLayer.HOTBAR -> VanillaGuiLayers.HOTBAR
						VanillaHudLayer.HEALTH -> VanillaGuiLayers.PLAYER_HEALTH
						VanillaHudLayer.ARMOR -> VanillaGuiLayers.ARMOR_LEVEL
						VanillaHudLayer.FOOD -> VanillaGuiLayers.FOOD_LEVEL
						VanillaHudLayer.AIR -> VanillaGuiLayers.AIR_LEVEL
						VanillaHudLayer.MOUNT_HEALTH -> VanillaGuiLayers.VEHICLE_HEALTH
						VanillaHudLayer.EXPERIENCE_LEVEL -> VanillaGuiLayers.EXPERIENCE_LEVEL
						VanillaHudLayer.HELD_ITEM_TOOLTIP -> VanillaGuiLayers.SELECTED_ITEM_NAME
						VanillaHudLayer.SPECTATOR_TOOLTIP -> VanillaGuiLayers.SPECTATOR_TOOLTIP
						VanillaHudLayer.MOB_EFFECTS -> VanillaGuiLayers.EFFECTS
						VanillaHudLayer.BOSS_BAR -> VanillaGuiLayers.BOSS_OVERLAY
						VanillaHudLayer.SLEEP -> VanillaGuiLayers.SLEEP_OVERLAY
						VanillaHudLayer.DEMO_OVERLAY -> VanillaGuiLayers.DEMO_OVERLAY
						VanillaHudLayer.SCOREBOARD -> VanillaGuiLayers.SCOREBOARD_SIDEBAR
						VanillaHudLayer.OVERLAY_MESSAGE -> VanillaGuiLayers.OVERLAY_MESSAGE
						VanillaHudLayer.TITLE -> VanillaGuiLayers.TITLE
						VanillaHudLayer.CHAT -> VanillaGuiLayers.CHAT
						VanillaHudLayer.PLAYER_LIST -> VanillaGuiLayers.TAB_LIST
						VanillaHudLayer.SUBTITLES -> VanillaGuiLayers.SUBTITLE_OVERLAY
					}
				}
			)
		)
	}

	private fun HudLayer.toNeoForge(): LayeredDraw.Layer = LayeredDraw.Layer { graphics, deltaTracker ->
		render(graphics, deltaTracker)
	}
}
