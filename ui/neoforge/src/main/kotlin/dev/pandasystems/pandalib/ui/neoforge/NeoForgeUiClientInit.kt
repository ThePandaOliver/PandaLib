package dev.pandasystems.pandalib.ui.neoforge

import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod

@Mod(value = "pandalib_ui", dist = [Dist.CLIENT])
internal class NeoForgeUiClientInit(
	eventBus: IEventBus
) {
	init {
		eventBus.addListener(NeoForgeUiClientPlatform::onRegisterGuiLayers)
	}
}
