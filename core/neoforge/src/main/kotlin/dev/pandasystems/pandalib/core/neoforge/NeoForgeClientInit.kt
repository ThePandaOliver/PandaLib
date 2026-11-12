package dev.pandasystems.pandalib.core.neoforge

import dev.pandasystems.pandalib.core.PandaLibClientMain
import dev.pandasystems.pandalib.core.neoforge.platform.NeoForgeCoreClientPlatform
import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod

@Mod(value = "pandalib_core", dist = [Dist.CLIENT])
internal class NeoForgeClientInit(
	eventBus: IEventBus
) {
	init {
		PandaLibClientMain()

		eventBus.addListener(NeoForgeCoreClientPlatform::onRegisterRenderers)
	}
}
