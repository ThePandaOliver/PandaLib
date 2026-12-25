package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.RegisterServerReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.ServerReloadListenerFactory
import dev.pandasystems.pandalib.core.event.ServerReloadListenerRegistrar
import dev.pandasystems.pandalib.core.event.StickyEvent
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

internal object ReloadListenerEventsImpl {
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

	private val registrar = object : ServerReloadListenerRegistrar {
		override fun register(id: Identifier, listener: PreparableReloadListener) {
			ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(wrap(id, listener))
		}

		override fun register(id: Identifier, factory: ServerReloadListenerFactory) {
			val registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY)
			ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(wrap(id, factory.create(registries)))
		}

		override fun addDependency(first: Identifier, second: Identifier) {
			dependencies.computeIfAbsent(second) { CopyOnWriteArrayList() }.add(first)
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
