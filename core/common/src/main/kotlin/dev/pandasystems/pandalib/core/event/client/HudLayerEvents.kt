package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.client.DeltaTracker
import net.minecraft.client.gui.GuiGraphicsExtractor

fun interface HudLayer {
	fun render(graphics: GuiGraphicsExtractor, deltaTracker: DeltaTracker)
}

enum class VanillaHudLayer {
	MISC_OVERLAYS,
	CROSSHAIR,
	HOTBAR,
	HEALTH,
	ARMOR,
	FOOD,
	AIR,
	MOUNT_HEALTH,
	EXPERIENCE_LEVEL,
	HELD_ITEM_TOOLTIP,
	SPECTATOR_TOOLTIP,
	MOB_EFFECTS,
	BOSS_BAR,
	SLEEP,
	DEMO_OVERLAY,
	SCOREBOARD,
	OVERLAY_MESSAGE,
	TITLE,
	CHAT,
	PLAYER_LIST,
	SUBTITLES,
}

interface HudLayerRegistrar {
	fun addFirst(id: Identifier, layer: HudLayer)
	fun addLast(id: Identifier, layer: HudLayer)
	fun addBefore(anchor: Identifier, id: Identifier, layer: HudLayer)
	fun addAfter(anchor: Identifier, id: Identifier, layer: HudLayer)
	fun resolveAnchor(layer: VanillaHudLayer): Identifier
}

class RegisterHudLayersEventContext(
	private val registrar: HudLayerRegistrar,
) {
	fun addFirst(id: Identifier, layer: HudLayer) {
		registrar.addFirst(id, layer)
	}

	fun addLast(id: Identifier, layer: HudLayer) {
		registrar.addLast(id, layer)
	}

	fun addBefore(anchor: Identifier, id: Identifier, layer: HudLayer) {
		registrar.addBefore(anchor, id, layer)
	}

	fun addBefore(anchor: VanillaHudLayer, id: Identifier, layer: HudLayer) {
		registrar.addBefore(registrar.resolveAnchor(anchor), id, layer)
	}

	fun addAfter(anchor: Identifier, id: Identifier, layer: HudLayer) {
		registrar.addAfter(anchor, id, layer)
	}

	fun addAfter(anchor: VanillaHudLayer, id: Identifier, layer: HudLayer) {
		registrar.addAfter(registrar.resolveAnchor(anchor), id, layer)
	}
}

object HudLayerEvents {
	@JvmStatic
	val registerLayers: Event<RegisterHudLayersEventContext>
		get() = CorePlatforms.client.events.registerHudLayers
}
