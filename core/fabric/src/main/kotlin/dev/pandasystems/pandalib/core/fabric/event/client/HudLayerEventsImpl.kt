package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.StickyEvent
import dev.pandasystems.pandalib.core.event.client.HudLayer
import dev.pandasystems.pandalib.core.event.client.HudLayerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext
import dev.pandasystems.pandalib.core.event.client.VanillaHudLayer
import dev.pandasystems.pandalib.core.handles.Identifier
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements

internal object HudLayerEventsImpl {
	private val registrar = object : HudLayerRegistrar {
		override fun addFirst(id: Identifier, layer: HudLayer) {
			HudElementRegistry.addFirst(id, layer.toFabric())
		}

		override fun addLast(id: Identifier, layer: HudLayer) {
			HudElementRegistry.addLast(id, layer.toFabric())
		}

		override fun addBefore(anchor: Identifier, id: Identifier, layer: HudLayer) {
			HudElementRegistry.attachElementBefore(anchor, id, layer.toFabric())
		}

		override fun addAfter(anchor: Identifier, id: Identifier, layer: HudLayer) {
			HudElementRegistry.attachElementAfter(anchor, id, layer.toFabric())
		}

		override fun resolveAnchor(layer: VanillaHudLayer): Identifier = when (layer) {
			VanillaHudLayer.MISC_OVERLAYS -> VanillaHudElements.MISC_OVERLAYS
			VanillaHudLayer.CROSSHAIR -> VanillaHudElements.CROSSHAIR
			VanillaHudLayer.HOTBAR -> VanillaHudElements.HOTBAR
			VanillaHudLayer.HEALTH -> VanillaHudElements.HEALTH_BAR
			VanillaHudLayer.ARMOR -> VanillaHudElements.ARMOR_BAR
			VanillaHudLayer.FOOD -> VanillaHudElements.FOOD_BAR
			VanillaHudLayer.AIR -> VanillaHudElements.AIR_BAR
			VanillaHudLayer.MOUNT_HEALTH -> VanillaHudElements.MOUNT_HEALTH
			VanillaHudLayer.EXPERIENCE_LEVEL -> VanillaHudElements.EXPERIENCE_LEVEL
			VanillaHudLayer.HELD_ITEM_TOOLTIP -> VanillaHudElements.HELD_ITEM_TOOLTIP
			VanillaHudLayer.SPECTATOR_TOOLTIP -> VanillaHudElements.SPECTATOR_TOOLTIP
			VanillaHudLayer.MOB_EFFECTS -> VanillaHudElements.MOB_EFFECTS
			VanillaHudLayer.BOSS_BAR -> VanillaHudElements.BOSS_BAR
			VanillaHudLayer.SLEEP -> VanillaHudElements.SLEEP
			VanillaHudLayer.DEMO_OVERLAY -> VanillaHudElements.DEMO_TIMER
			VanillaHudLayer.SCOREBOARD -> VanillaHudElements.SCOREBOARD
			VanillaHudLayer.OVERLAY_MESSAGE -> VanillaHudElements.OVERLAY_MESSAGE
			VanillaHudLayer.TITLE -> VanillaHudElements.TITLE_AND_SUBTITLE
			VanillaHudLayer.CHAT -> VanillaHudElements.CHAT
			VanillaHudLayer.PLAYER_LIST -> VanillaHudElements.PLAYER_LIST
			VanillaHudLayer.SUBTITLES -> VanillaHudElements.SUBTITLES
		}
	}

	private val registerLayersEvent = StickyEvent {
		RegisterHudLayersEventContext(registrar)
	}

	val registerLayers: Event<RegisterHudLayersEventContext>
		get() = registerLayersEvent

	internal fun initialize() {
		registerLayersEvent.dispatchOnce(RegisterHudLayersEventContext(registrar))
	}

	private fun HudLayer.toFabric(): HudElement = HudElement { graphics, deltaTracker ->
		render(graphics, deltaTracker)
	}
}
