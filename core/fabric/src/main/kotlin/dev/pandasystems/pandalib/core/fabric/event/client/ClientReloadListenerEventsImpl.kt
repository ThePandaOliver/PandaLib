package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.StickyEvent
import dev.pandasystems.pandalib.core.event.client.ClientReloadListenerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterClientReloadListenersEventContext
import dev.pandasystems.pandalib.core.handles.Identifier
import net.fabricmc.fabric.api.resource.v1.ResourceLoader
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.PreparableReloadListener

internal object ClientReloadListenerEventsImpl {
	private val registrar = object : ClientReloadListenerRegistrar {
		override fun register(id: Identifier, listener: PreparableReloadListener) {
			ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(id, listener)
		}

		override fun addDependency(first: Identifier, second: Identifier) {
			ResourceLoader.get(PackType.CLIENT_RESOURCES).addListenerOrdering(first, second)
		}
	}

	private val registerClientListenersEvent = StickyEvent {
		RegisterClientReloadListenersEventContext(registrar)
	}

	val registerClientListeners: Event<RegisterClientReloadListenersEventContext>
		get() = registerClientListenersEvent

	internal fun initialize() {
		registerClientListenersEvent.dispatchOnce(RegisterClientReloadListenersEventContext(registrar))
	}
}
