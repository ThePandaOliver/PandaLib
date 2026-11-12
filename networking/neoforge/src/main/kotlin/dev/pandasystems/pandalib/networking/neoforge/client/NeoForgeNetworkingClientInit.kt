package dev.pandasystems.pandalib.networking.neoforge.client

import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod

@Mod(value = "pandalib_networking", dist = [Dist.CLIENT])
internal class NeoForgeNetworkingClientInit(
	eventBus: IEventBus
) {
	init {
		eventBus.addListener(NeoForgeNetworkingClientPlatform::registrationEvent)
	}
}
