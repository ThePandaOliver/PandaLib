package dev.pandasystems.pandalib.core.fabric.platform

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
import dev.pandasystems.pandalib.core.fabric.event.ServerConfigurationEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.ServerLevelEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.ServerLifecycleEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.ServerPlayerEventsImpl
import dev.pandasystems.pandalib.core.fabric.event.ServerTickEventsImpl
import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.platform.CorePlatform
import dev.pandasystems.pandalib.core.platform.RuntimeEnvironment
import dev.pandasystems.pandalib.core.platform.RuntimeType
import dev.pandasystems.pandalib.core.registry.CompletableDeferredObject
import dev.pandasystems.pandalib.core.registry.DeferredObject
import dev.pandasystems.pandalib.core.registry.DeferredRegistry
import dev.pandasystems.pandalib.core.registry.RegistryEntryFactory
import net.fabricmc.api.EnvType
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.ResourceKey

@AutoService(CorePlatform::class)
class FabricCorePlatform : CorePlatform {
	private val loader = FabricLoader.getInstance()

	override val runtime: CorePlatform.RuntimeInfo = CorePlatform.RuntimeInfo(
		type = RuntimeType.FABRIC,
		environment = when (loader.environmentType) {
			EnvType.CLIENT -> RuntimeEnvironment.CLIENT
			EnvType.SERVER -> RuntimeEnvironment.SERVER
		},
		isDevelopmentEnvironment = loader.isDevelopmentEnvironment,
	)

	override val paths: CorePlatform.PathsInfo = CorePlatform.PathsInfo(
		gamePath = loader.gameDir,
		configPath = loader.configDir,
		modsPath = loader.gameDir.resolve("mods"),
	)

	override val commandRegistration: Event<CommandRegistrationContext> = event<CommandRegistrationContext>().also { event ->
		CommandRegistrationCallback.EVENT.register { dispatcher, buildContext, selection ->
			event.invoke(CommandRegistrationContext(dispatcher, buildContext, selection))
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
			private val entries = mutableListOf<Pair<CompletableDeferredObject<T>, () -> T>>()
			private var isRegistered = false

			@Suppress("UNCHECKED_CAST")
			private val targetRegistry: Registry<T> by lazy {
				(BuiltInRegistries.REGISTRY.getValue(registryKey.identifier()) as? Registry<T>)
					?: error("Registry '${registryKey.identifier()}' not found in BuiltInRegistries.")
			}

			override fun <I : T> register(key: Identifier, provider: RegistryEntryFactory<T, I>): DeferredObject<I> {
				val obj = CompletableDeferredObject<I>(key)
				val supplier: () -> T = {
					provider.create(ResourceKey.create(registryKey, key)).also { obj.bind(it) }
				}

				if (isRegistered) {
					Registry.register(targetRegistry, key, supplier())
				} else {
					@Suppress("UNCHECKED_CAST")
					entries.add((obj to supplier) as Pair<CompletableDeferredObject<T>, () -> T>)
				}

				return obj
			}

			override fun finalizeRegistration() {
				if (isRegistered) return
				isRegistered = true
				entries.forEach { (obj, supplier) ->
					Registry.register(targetRegistry, obj.key, supplier())
				}
				entries.clear()
			}
		}
	}
}
