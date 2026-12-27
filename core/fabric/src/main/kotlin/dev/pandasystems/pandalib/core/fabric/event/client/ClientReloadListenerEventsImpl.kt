package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.StickyEvent
import dev.pandasystems.pandalib.core.event.client.ClientReloadListenerRegistrar
import dev.pandasystems.pandalib.core.event.client.RegisterClientReloadListenersEventContext
import dev.pandasystems.pandalib.core.handles.Identifier
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.util.profiling.ProfilerFiller
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor

internal object ClientReloadListenerEventsImpl {
	private val dependencies = ConcurrentHashMap<Identifier, MutableList<Identifier>>()

	private fun wrap(id: Identifier, delegate: PreparableReloadListener): IdentifiableResourceReloadListener =
		object : IdentifiableResourceReloadListener {
			override fun getFabricId(): Identifier = id
			override fun getFabricDependencies(): Collection<Identifier> = dependencies[id] ?: emptyList()
			override fun reload(
				preparationBarrier: PreparableReloadListener.PreparationBarrier,
				resourceManager: ResourceManager,
				preparationsProfiler: ProfilerFiller,
				reloadProfiler: ProfilerFiller,
				backgroundExecutor: Executor,
				gameExecutor: Executor,
			): CompletableFuture<Void> = delegate.reload(
				preparationBarrier,
				resourceManager,
				preparationsProfiler,
				reloadProfiler,
				backgroundExecutor,
				gameExecutor,
			)
		}

	private val registrar = object : ClientReloadListenerRegistrar {
		override fun register(id: Identifier, listener: PreparableReloadListener) {
			ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(wrap(id, listener))
		}

		override fun addDependency(first: Identifier, second: Identifier) {
			dependencies.computeIfAbsent(second) { CopyOnWriteArrayList() }.add(first)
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
