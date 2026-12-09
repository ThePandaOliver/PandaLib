package dev.pandasystems.pandalib.core.fabric

import dev.pandasystems.pandalib.core.PandaLibClientMain
import dev.pandasystems.pandalib.core.fabric.event.client.ClientModLifecycleEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.client.ClientReloadListenerEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.client.HudLayerEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.client.KeyMappingEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.client.MenuScreenEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.client.ScreenEventsImpl
import net.fabricmc.api.ClientModInitializer

internal class FabricClientInit : ClientModInitializer {
	override fun onInitializeClient() {
		ClientModLifecycleEventsImpl.initialize()
		ClientReloadListenerEventsImpl.initialize()
		HudLayerEventsImpl.initialize()
		KeyMappingEventsImpl.initialize()
		MenuScreenEventsImpl.initialize()
		ScreenEventsImpl.initialize()
		PandaLibClientMain()
	}
}

