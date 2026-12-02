package dev.pandasystems.pandalib.ui.fabric

import dev.pandasystems.pandalib.core.handles.id
import dev.pandasystems.pandalib.ui.dev.DevOverlay
import dev.pandasystems.pandalib.ui.render.MinecraftDrawScope
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry

/**
 * Registers the dev indicator's HUD layer. It is always registered but draws nothing unless UI dev tools are on
 * and a reload is running (or failed), and it never handles input.
 */
internal class FabricUiClientInit : ClientModInitializer {
	override fun onInitializeClient() {
		HudElementRegistry.addLast(id("pandalib_ui", "dev_indicator"), HudElement { graphics, _ ->
			DevOverlay.renderHud(MinecraftDrawScope(graphics), graphics.guiWidth(), graphics.guiHeight())
		})
	}
}
