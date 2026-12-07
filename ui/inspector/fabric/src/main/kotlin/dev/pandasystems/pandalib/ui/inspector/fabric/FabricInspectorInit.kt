package dev.pandasystems.pandalib.ui.inspector.fabric

import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorOverlay
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper

internal class FabricInspectorInit : ClientModInitializer {
	override fun onInitializeClient() {
		KeyMappingHelper.registerKeyMapping(InspectorOverlay.toggleKey)
		KeyMappingHelper.registerKeyMapping(InspectorOverlay.switchViewKey)
		InspectorOverlay.install()
	}
}
