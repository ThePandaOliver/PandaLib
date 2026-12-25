package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientReloadListenerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterClientReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.handles.Identifier
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent

internal object ClientReloadListenerEventsImpl {
	val registerClientListeners: Event<RegisterClientReloadListenersEventContext> = event()

	internal fun onAddClientReloadListeners(event: RegisterClientReloadListenersEvent) {
		registerClientListeners.invoke(
			RegisterClientReloadListenersEventContext(
				object : ClientReloadListenerRegistrar {
					override fun register(id: Identifier, listener: PreparableReloadListener) {
						event.registerReloadListener(listener)
					}

					override fun addDependency(first: Identifier, second: Identifier) {
						// Listener ordering is not supported on NeoForge 1.21.1
					}
				}
			)
		)
	}
}
