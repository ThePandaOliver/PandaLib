package dev.pandasystems.pandalib.networking.neoforge

import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod

@Mod("pandalib_networking")
internal class NeoForgeNetworkingInit(
	eventBus: IEventBus
) {
	init {
		eventBus.addListener(NeoForgePlayNetworkManager::registrationEvent)
		eventBus.addListener(NeoForgeConfigurationNetworkManager::registrationEvent)
	}
}
