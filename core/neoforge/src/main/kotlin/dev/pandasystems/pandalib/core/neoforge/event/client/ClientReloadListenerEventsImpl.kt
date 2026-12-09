package dev.pandasystems.pandalib.core.neoforge.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientReloadListenerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterClientReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.handles.Identifier
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent

internal object ClientReloadListenerEventsImpl {
	val registerClientListeners: Event<RegisterClientReloadListenersEventContext> = event()

	internal fun onAddClientReloadListeners(event: AddClientReloadListenersEvent) {
		registerClientListeners.invoke(
			RegisterClientReloadListenersEventContext(
				object : ClientReloadListenerRegistrar {
					override fun register(id: Identifier, listener: PreparableReloadListener) {
						event.addListener(id, listener)
					}

					override fun addDependency(first: Identifier, second: Identifier) {
						event.addDependency(first, second)
					}
				}
			)
		)
	}
}
