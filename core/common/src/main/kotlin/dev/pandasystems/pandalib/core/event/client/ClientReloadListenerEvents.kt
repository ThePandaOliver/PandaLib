package dev.pandasystems.pandalib.core.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.server.packs.resources.PreparableReloadListener

interface ClientReloadListenerRegistrar {
	fun register(id: Identifier, listener: PreparableReloadListener)
	fun addDependency(first: Identifier, second: Identifier)
}

class RegisterClientReloadListenersEventContext(
	private val registrar: ClientReloadListenerRegistrar,
) {
	fun register(id: Identifier, listener: PreparableReloadListener) {
		registrar.register(id, listener)
	}

	fun addDependency(first: Identifier, second: Identifier) {
		registrar.addDependency(first, second)
	}
}

object ClientReloadListenerEvents {
	@JvmStatic
	val registerClientListeners: Event<RegisterClientReloadListenersEventContext>
		get() = CorePlatforms.client.events.registerClientReloadListeners
}
