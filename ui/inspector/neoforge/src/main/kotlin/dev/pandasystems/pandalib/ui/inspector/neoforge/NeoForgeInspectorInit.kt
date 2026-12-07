package dev.pandasystems.pandalib.ui.inspector.neoforge

import dev.pandasystems.pandalib.ui.inspector.overlay.InspectorOverlay
import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent

@Mod(value = "pandalib_ui_inspector", dist = [Dist.CLIENT])
internal class NeoForgeInspectorInit(
	eventBus: IEventBus
) {
	init {
		eventBus.addListener(RegisterKeyMappingsEvent::class.java) {
			it.register(InspectorOverlay.toggleKey)
			it.register(InspectorOverlay.switchViewKey)
		}
		InspectorOverlay.install()
	}
}
