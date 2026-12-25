package dev.pandasystems.pandalib.core.forge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.HudLayer
import dev.pandasystems.pandalib.core.event.client.HudLayerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterHudLayersEventContext
import dev.pandasystems.pandalib.core.event.client.VanillaHudLayer
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.handles.Identifier
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent
import net.minecraftforge.client.gui.overlay.IGuiOverlay
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay

internal object HudLayerEventsImpl {
	val registerLayers: Event<RegisterHudLayersEventContext> = event()

	internal fun onRegisterGuiLayers(event: RegisterGuiOverlaysEvent) {
		registerLayers.invoke(
			RegisterHudLayersEventContext(
				object : HudLayerRegistrar {
					override fun addFirst(id: Identifier, layer: HudLayer) {
						event.registerBelowAll(id.path, layer.toForge())
					}

					override fun addLast(id: Identifier, layer: HudLayer) {
						event.registerAboveAll(id.path, layer.toForge())
					}

					override fun addBefore(anchor: Identifier, id: Identifier, layer: HudLayer) {
						event.registerBelow(anchor, id.path, layer.toForge())
					}

					override fun addAfter(anchor: Identifier, id: Identifier, layer: HudLayer) {
						event.registerAbove(anchor, id.path, layer.toForge())
					}

					override fun resolveAnchor(layer: VanillaHudLayer): Identifier = when (layer) {
						VanillaHudLayer.MISC_OVERLAYS -> VanillaGuiOverlay.VIGNETTE.id()
						VanillaHudLayer.CROSSHAIR -> VanillaGuiOverlay.CROSSHAIR.id()
						VanillaHudLayer.HOTBAR -> VanillaGuiOverlay.HOTBAR.id()
						VanillaHudLayer.HEALTH -> VanillaGuiOverlay.PLAYER_HEALTH.id()
						VanillaHudLayer.ARMOR -> VanillaGuiOverlay.ARMOR_LEVEL.id()
						VanillaHudLayer.FOOD -> VanillaGuiOverlay.FOOD_LEVEL.id()
						VanillaHudLayer.AIR -> VanillaGuiOverlay.AIR_LEVEL.id()
						VanillaHudLayer.MOUNT_HEALTH -> VanillaGuiOverlay.MOUNT_HEALTH.id()
						VanillaHudLayer.EXPERIENCE_LEVEL -> VanillaGuiOverlay.EXPERIENCE_BAR.id()
						VanillaHudLayer.HELD_ITEM_TOOLTIP -> VanillaGuiOverlay.ITEM_NAME.id()
						VanillaHudLayer.SPECTATOR_TOOLTIP -> VanillaGuiOverlay.HOTBAR.id()
						VanillaHudLayer.MOB_EFFECTS -> VanillaGuiOverlay.POTION_ICONS.id()
						VanillaHudLayer.BOSS_BAR -> VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id()
						VanillaHudLayer.SLEEP -> VanillaGuiOverlay.SLEEP_FADE.id()
						VanillaHudLayer.DEMO_OVERLAY -> VanillaGuiOverlay.DEBUG_TEXT.id()
						VanillaHudLayer.SCOREBOARD -> VanillaGuiOverlay.SCOREBOARD.id()
						VanillaHudLayer.OVERLAY_MESSAGE -> VanillaGuiOverlay.RECORD_OVERLAY.id()
						VanillaHudLayer.TITLE -> VanillaGuiOverlay.TITLE_TEXT.id()
						VanillaHudLayer.CHAT -> VanillaGuiOverlay.CHAT_PANEL.id()
						VanillaHudLayer.PLAYER_LIST -> VanillaGuiOverlay.PLAYER_LIST.id()
						VanillaHudLayer.SUBTITLES -> VanillaGuiOverlay.SUBTITLES.id()
					}
				}
			)
		)
	}

	private fun HudLayer.toForge(): IGuiOverlay = IGuiOverlay { _, graphics, partialTick, _, _ ->
		render(graphics, partialTick)
	}
}
