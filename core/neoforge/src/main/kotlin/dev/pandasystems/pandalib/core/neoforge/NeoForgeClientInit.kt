package dev.pandasystems.pandalib.core.neoforge

import dev.pandasystems.pandalib.core.PandaLibClientMain
import dev.pandasystems.pandalib.core.neoforge.event.client.ClientModLifecycleEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.ClientReloadListenerEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.HudLayerEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.KeyMappingEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.client.MenuScreenEventsImpl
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
		eventBus.addListener(ClientModLifecycleEventsImpl::onClientSetup)
		eventBus.addListener(ClientReloadListenerEventsImpl::onAddClientReloadListeners)
		eventBus.addListener(HudLayerEventsImpl::onRegisterGuiLayers)
		eventBus.addListener(KeyMappingEventsImpl::onRegisterKeyMappings)
		eventBus.addListener(MenuScreenEventsImpl::onRegisterMenuScreens)
	}
}

