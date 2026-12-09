package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.RegisterServerReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.ServerReloadListenerFactory
import dev.pandasystems.pandalib.core.event.ServerReloadListenerRegistrar
import dev.pandasystems.pandalib.core.handles.Identifier
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.AddServerReloadListenersEvent

internal object ReloadListenerEventsImpl {
	val registerServerListeners: Event<RegisterServerReloadListenersEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<AddServerReloadListenersEvent, RegisterServerReloadListenersEventContext>(
			convertToCtx = { event ->
				RegisterServerReloadListenersEventContext(
					object : ServerReloadListenerRegistrar {
						override fun register(id: Identifier, listener: PreparableReloadListener) {
							event.addListener(id, listener)
						}

						override fun register(id: Identifier, factory: ServerReloadListenerFactory) {
							event.addListener(id, factory.create(event.serverResources.fullRegistries().lookup()))
						}

						override fun addDependency(first: Identifier, second: Identifier) {
							event.addDependency(first, second)
						}
					}
				)
			},
		)
}
