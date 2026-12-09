package dev.pandasystems.pandalib.core.fabric

import dev.pandasystems.pandalib.core.PandaLibMain
import dev.pandasystems.pandalib.core.fabric.event.EntityAttributeEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.ModLifecycleEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.ReloadListenerEventsImpl
import net.fabricmc.api.ModInitializer

internal class FabricInit : ModInitializer {
	override fun onInitialize() {
		ModLifecycleEventsImpl.initialize()
		EntityAttributeEventsImpl.initialize()
		ReloadListenerEventsImpl.initialize()
		PandaLibMain()
	}
}