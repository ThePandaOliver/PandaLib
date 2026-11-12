package dev.pandasystems.pandalib.core.neoforge.platform

import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.core.command.CommandRegistrationContext
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerConfigurationConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext
import dev.pandasystems.pandalib.core.event.ServerLifecycleEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext
import dev.pandasystems.pandalib.core.event.ServerTickEventContext
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.neoforge.event.ServerConfigurationEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerLevelEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerLifecycleEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerPlayerEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerTickEventsImpl
import dev.pandasystems.pandalib.core.platform.CorePlatform
import dev.pandasystems.pandalib.core.platform.RuntimeEnvironment
import dev.pandasystems.pandalib.core.platform.RuntimeType
import dev.pandasystems.pandalib.core.registry.CompletableDeferredObject
import dev.pandasystems.pandalib.core.registry.DeferredObject
import dev.pandasystems.pandalib.core.registry.DeferredRegistry
import dev.pandasystems.pandalib.core.registry.RegistryEntryFactory
import net.minecraft.core.Registry
import net.minecraft.resources.ResourceKey
import net.neoforged.api.distmarker.Dist
import net.neoforged.fml.loading.FMLEnvironment
import net.neoforged.fml.loading.FMLPaths
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.RegisterCommandsEvent
import net.neoforged.neoforge.registries.RegisterEvent
import java.util.concurrent.ConcurrentHashMap

@AutoService(CorePlatform::class)
class NeoForgeCorePlatform : CorePlatform {
	override val runtime: CorePlatform.RuntimeInfo = CorePlatform.RuntimeInfo(
		type = RuntimeType.NEO_FORGE,
		environment = when (FMLEnvironment.getDist()) {
			Dist.CLIENT -> RuntimeEnvironment.CLIENT
			Dist.DEDICATED_SERVER -> RuntimeEnvironment.SERVER
		},
		isDevelopmentEnvironment = !FMLEnvironment.isProduction(),
	)

	override val paths: CorePlatform.PathsInfo = CorePlatform.PathsInfo(
		gamePath = FMLPaths.GAMEDIR.get(),
		configPath = FMLPaths.CONFIGDIR.get(),
		modsPath = FMLPaths.MODSDIR.get(),
	)

	override val commandRegistration: Event<CommandRegistrationContext> = event<CommandRegistrationContext>().also { event ->
		NeoForge.EVENT_BUS.addListener<RegisterCommandsEvent> { registerEvent ->
			event.invoke(
				CommandRegistrationContext(
					dispatcher = registerEvent.dispatcher,
					buildContext = registerEvent.buildContext,
					selection = registerEvent.commandSelection,
				)
			)
		}
	}

	override val serverTickPre: Event<ServerTickEventContext>
		get() = ServerTickEventsImpl.preServerTick

	override val serverTickPost: Event<ServerTickEventContext>
		get() = ServerTickEventsImpl.postServerTick

	override val serverStarting: Event<ServerLifecycleEventContext>
		get() = ServerLifecycleEventsImpl.starting

	override val serverStarted: Event<ServerLifecycleEventContext>
		get() = ServerLifecycleEventsImpl.started

	override val serverStopping: Event<ServerLifecycleEventContext>
		get() = ServerLifecycleEventsImpl.stopping

	override val serverStopped: Event<ServerLifecycleEventContext>
		get() = ServerLifecycleEventsImpl.stopped

	override val levelLoad: Event<ServerLevelEventContext>
		get() = ServerLevelEventsImpl.levelLoad

	override val levelUnload: Event<ServerLevelEventContext>
		get() = ServerLevelEventsImpl.levelUnload

	override val configurationStart: Event<ServerConfigurationConnectionEventContext>
		get() = ServerConfigurationEventsImpl.configurationStart

	override val playerServerJoin: Event<ServerPlayerConnectionEventContext>
		get() = ServerPlayerEventsImpl.playerServerJoin

	override val playerServerLeave: Event<ServerPlayerConnectionEventContext>
		get() = ServerPlayerEventsImpl.playerServerLeave

	override val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext>
		get() = ServerPlayerEventsImpl.playerServerAfterRespawn

	override val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext>
		get() = ServerPlayerEventsImpl.playerBlockBreakBefore

	override val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext>
		get() = ServerPlayerEventsImpl.playerBlockBreakAfter

	override val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext>
		get() = ServerPlayerEventsImpl.playerBlockBreakCanceled

	override fun <T : Any> createRegistry(registryKey: ResourceKey<out Registry<T>>): DeferredRegistry<T> {
		return object : DeferredRegistry<T> {
			override fun <I : T> register(key: Identifier, provider: RegistryEntryFactory<T, I>): DeferredObject<I> {
				val obj = CompletableDeferredObject<I>(key)
				@Suppress("UNCHECKED_CAST")
				queue(registryKey, key, obj as CompletableDeferredObject<T>) { resourceKey ->
					provider.create(resourceKey)
				}
				return obj
			}

			override fun finalizeRegistration() {
				// No-op: entries are registered during NeoForge RegisterEvent
			}
		}
	}

	internal class RegistrationEntry<T : Any>(
		val key: Identifier,
		val obj: CompletableDeferredObject<T>,
		val provider: (ResourceKey<T>) -> T,
	)

	companion object {
		private val registries = ConcurrentHashMap<ResourceKey<out Registry<*>>, MutableList<RegistrationEntry<*>>>()

		private fun <T : Any> queue(
			registryKey: ResourceKey<out Registry<T>>,
			key: Identifier,
			obj: CompletableDeferredObject<T>,
			provider: (ResourceKey<T>) -> T,
		) {
			val list = registries.computeIfAbsent(registryKey) { mutableListOf() }
			synchronized(list) {
				list.add(RegistrationEntry(key, obj, provider))
			}
		}

		@Suppress("UNCHECKED_CAST")
		internal fun onRegisterEvent(event: RegisterEvent) {
			val entries = registries[event.registryKey] ?: return
			synchronized(entries) {
				for (entry in entries) {
					val typedEntry = entry as RegistrationEntry<Any>
					event.register(event.registryKey as ResourceKey<out Registry<Any>>, typedEntry.key) {
						typedEntry.provider(ResourceKey.create(event.registryKey as ResourceKey<out Registry<Any>>, typedEntry.key)).also { bound ->
							typedEntry.obj.bind(bound)
						}
					}
				}
				entries.clear()
			}
		}
	}
}
