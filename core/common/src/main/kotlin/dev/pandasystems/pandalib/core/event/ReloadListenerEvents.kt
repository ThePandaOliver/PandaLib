package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.core.HolderLookup
import net.minecraft.server.packs.resources.PreparableReloadListener

fun interface ServerReloadListenerFactory {
	fun create(registries: HolderLookup.Provider): PreparableReloadListener
}

interface ServerReloadListenerRegistrar {
	fun register(id: Identifier, listener: PreparableReloadListener)
	fun register(id: Identifier, factory: ServerReloadListenerFactory)
	fun addDependency(first: Identifier, second: Identifier)
}

class RegisterServerReloadListenersEventContext(
	private val registrar: ServerReloadListenerRegistrar,
) {
	fun register(id: Identifier, listener: PreparableReloadListener) {
		registrar.register(id, listener)
	}

	fun register(id: Identifier, factory: ServerReloadListenerFactory) {
		registrar.register(id, factory)
	}

	fun addDependency(first: Identifier, second: Identifier) {
		registrar.addDependency(first, second)
	}
}

object ReloadListenerEvents {
	@JvmStatic
	val registerServerListeners: Event<RegisterServerReloadListenersEventContext>
		get() = CorePlatforms.common.events.registerServerReloadListeners
}
