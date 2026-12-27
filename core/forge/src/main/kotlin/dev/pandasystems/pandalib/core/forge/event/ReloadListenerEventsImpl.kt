package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.RegisterServerReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.ServerReloadListenerFactory
import dev.pandasystems.pandalib.core.event.ServerReloadListenerRegistrar
import dev.pandasystems.pandalib.core.handles.Identifier
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.AddReloadListenerEvent

internal object ReloadListenerEventsImpl {
	val registerServerListeners: Event<RegisterServerReloadListenersEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<AddReloadListenerEvent, RegisterServerReloadListenersEventContext>(
			convertToCtx = { event ->
				RegisterServerReloadListenersEventContext(
					object : ServerReloadListenerRegistrar {
						override fun register(id: Identifier, listener: PreparableReloadListener) {
							event.addListener(listener)
						}

						override fun register(id: Identifier, factory: ServerReloadListenerFactory) {
							event.addListener(factory.create(event.registryAccess))
						}

						override fun addDependency(first: Identifier, second: Identifier) {
							// Listener ordering is not supported on NeoForge 1.21.1
						}
					}
				)
			},
		)
}
