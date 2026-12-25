package dev.pandasystems.pandalib.core.forge

import dev.pandasystems.pandalib.core.PandaLibClientMain
import dev.pandasystems.pandalib.core.forge.event.client.ClientModLifecycleEventsImpl
import dev.pandasystems.pandalib.core.forge.event.client.ClientReloadListenerEventsImpl
import dev.pandasystems.pandalib.core.forge.event.client.HudLayerEventsImpl
import dev.pandasystems.pandalib.core.forge.event.client.KeyMappingEventsImpl
import dev.pandasystems.pandalib.core.forge.event.client.MenuScreenEventsImpl
import dev.pandasystems.pandalib.core.forge.platform.NeoForgeCoreClientPlatform
import net.minecraftforge.eventbus.api.IEventBus

internal object NeoForgeClientInit {
	fun init(eventBus: IEventBus) {
		PandaLibClientMain()

		eventBus.addListener(NeoForgeCoreClientPlatform::onRegisterRenderers)
		eventBus.addListener(ClientModLifecycleEventsImpl::onClientSetup)
		eventBus.addListener(ClientReloadListenerEventsImpl::onAddClientReloadListeners)
		eventBus.addListener(HudLayerEventsImpl::onRegisterGuiLayers)
		eventBus.addListener(KeyMappingEventsImpl::onRegisterKeyMappings)
		eventBus.addListener(MenuScreenEventsImpl::onClientSetup)
	}
}

