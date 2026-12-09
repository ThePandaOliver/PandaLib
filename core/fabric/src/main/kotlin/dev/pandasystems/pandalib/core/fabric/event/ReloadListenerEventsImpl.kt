package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.RegisterServerReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.ServerReloadListenerFactory
import dev.pandasystems.pandalib.core.event.ServerReloadListenerRegistrar
import dev.pandasystems.pandalib.core.event.StickyEvent
import dev.pandasystems.pandalib.core.handles.Identifier
import net.fabricmc.fabric.api.resource.v1.DataResourceLoader
import net.fabricmc.fabric.api.resource.v1.ResourceLoader
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.PreparableReloadListener

internal object ReloadListenerEventsImpl {
	private val registrar = object : ServerReloadListenerRegistrar {
		override fun register(id: Identifier, listener: PreparableReloadListener) {
			ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(id, listener)
		}

		override fun register(id: Identifier, factory: ServerReloadListenerFactory) {
			DataResourceLoader.get().registerReloadListener(id) { registries ->
				factory.create(registries)
			}
		}

		override fun addDependency(first: Identifier, second: Identifier) {
			ResourceLoader.get(PackType.SERVER_DATA).addListenerOrdering(first, second)
		}
	}

	private val registerServerListenersEvent = StickyEvent {
		RegisterServerReloadListenersEventContext(registrar)
	}

	val registerServerListeners: Event<RegisterServerReloadListenersEventContext>
		get() = registerServerListenersEvent

	internal fun initialize() {
		registerServerListenersEvent.dispatchOnce(RegisterServerReloadListenersEventContext(registrar))
	}
}
