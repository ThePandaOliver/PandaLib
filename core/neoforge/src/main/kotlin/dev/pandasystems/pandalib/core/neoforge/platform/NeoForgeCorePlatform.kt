package dev.pandasystems.pandalib.core.neoforge.platform

import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.core.command.CommandRegistrationContext
import dev.pandasystems.pandalib.core.event.BlockPlaceEventContext
import dev.pandasystems.pandalib.core.event.CreativeTabModifyEventContext
import dev.pandasystems.pandalib.core.event.EntityTrackingEventContext
import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ExplosionAfterBlocksEventContext
import dev.pandasystems.pandalib.core.event.ExplosionDetonateEventContext
import dev.pandasystems.pandalib.core.event.ExplosionStartEventContext
import dev.pandasystems.pandalib.core.event.LivingAfterDamageEventContext
import dev.pandasystems.pandalib.core.event.LivingAllowDamageEventContext
import dev.pandasystems.pandalib.core.event.LivingAllowDeathEventContext
import dev.pandasystems.pandalib.core.event.LivingDeathEventContext
import dev.pandasystems.pandalib.core.event.ModSetupEventContext
import dev.pandasystems.pandalib.core.event.ModifyDefaultItemComponentsEventContext
import dev.pandasystems.pandalib.core.event.PlayerAbortMiningEventContext
import dev.pandasystems.pandalib.core.event.PlayerAttackBlockEventContext
import dev.pandasystems.pandalib.core.event.PlayerAttackEntityEventContext
import dev.pandasystems.pandalib.core.event.PlayerBreakSpeedEventContext
import dev.pandasystems.pandalib.core.event.PlayerHarvestCheckEventContext
import dev.pandasystems.pandalib.core.event.PlayerStartMiningEventContext
import dev.pandasystems.pandalib.core.event.PlayerStopMiningEventContext
import dev.pandasystems.pandalib.core.event.PlayerTickEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseBlockEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseEntityEventContext
import dev.pandasystems.pandalib.core.event.PlayerUseItemEventContext
import dev.pandasystems.pandalib.core.event.RegisterEntityAttributesEventContext
import dev.pandasystems.pandalib.core.event.RegisterServerReloadListenersEventContext
import dev.pandasystems.pandalib.core.event.ServerChunkLoadEventContext
import dev.pandasystems.pandalib.core.event.ServerChunkUnloadEventContext
import dev.pandasystems.pandalib.core.event.ServerConfigurationConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerDatapackSyncEventContext
import dev.pandasystems.pandalib.core.event.ServerEntityEventContext
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext
import dev.pandasystems.pandalib.core.event.ServerLevelTickEventContext
import dev.pandasystems.pandalib.core.event.ServerLifecycleEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerChangeDimensionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerCloneEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext
import dev.pandasystems.pandalib.core.event.ServerTickEventContext
import dev.pandasystems.pandalib.core.event.TagsLoadedEventContext
import dev.pandasystems.pandalib.core.event.event
import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.mod.ModPlatform
import dev.pandasystems.pandalib.core.neoforge.event.BlockEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.CommonLifecycleEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.CreativeTabEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.EntityAttributeEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.EntityTrackingEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ExplosionEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ItemComponentEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ModLifecycleEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.PlayerInteractionEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.PlayerMiningEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.PlayerTickEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ReloadListenerEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerChunkEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerConfigurationEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerEntityEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerLevelEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerLifecycleEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerLivingEntityEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerPlayerEventsImpl
import dev.pandasystems.pandalib.core.neoforge.event.ServerTickEventsImpl
import dev.pandasystems.pandalib.core.neoforge.mod.NeoForgeModPlatform
import dev.pandasystems.pandalib.core.platform.CommonEventPlatform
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

	override val mods: ModPlatform = NeoForgeModPlatform()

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

	override val events: CommonEventPlatform = object : CommonEventPlatform {
		override val commonSetup: Event<ModSetupEventContext>
			get() = ModLifecycleEventsImpl.commonSetup
		override val tagsLoaded: Event<TagsLoadedEventContext>
			get() = CommonLifecycleEventsImpl.tagsLoaded

		override val modifyCreativeTab: Event<CreativeTabModifyEventContext>
			get() = CreativeTabEventsImpl.modifyContents
		override val modifyDefaultItemComponents: Event<ModifyDefaultItemComponentsEventContext>
			get() = ItemComponentEventsImpl.modifyDefaultComponents
		override val registerEntityAttributes: Event<RegisterEntityAttributesEventContext>
			get() = EntityAttributeEventsImpl.registerAttributes
		override val registerServerReloadListeners: Event<RegisterServerReloadListenersEventContext>
			get() = ReloadListenerEventsImpl.registerServerListeners

		override val serverTickPre: Event<ServerTickEventContext>
			get() = ServerTickEventsImpl.preServerTick
		override val serverTickPost: Event<ServerTickEventContext>
			get() = ServerTickEventsImpl.postServerTick
		override val serverLevelTickPre: Event<ServerLevelTickEventContext>
			get() = ServerTickEventsImpl.preServerLevelTick
		override val serverLevelTickPost: Event<ServerLevelTickEventContext>
			get() = ServerTickEventsImpl.postServerLevelTick

		override val playerTickPre: Event<PlayerTickEventContext>
			get() = PlayerTickEventsImpl.prePlayerTick
		override val playerTickPost: Event<PlayerTickEventContext>
			get() = PlayerTickEventsImpl.postPlayerTick

		override val serverStarting: Event<ServerLifecycleEventContext>
			get() = ServerLifecycleEventsImpl.starting
		override val serverStarted: Event<ServerLifecycleEventContext>
			get() = ServerLifecycleEventsImpl.started
		override val serverStopping: Event<ServerLifecycleEventContext>
			get() = ServerLifecycleEventsImpl.stopping
		override val serverStopped: Event<ServerLifecycleEventContext>
			get() = ServerLifecycleEventsImpl.stopped
		override val syncDataPackContents: Event<ServerDatapackSyncEventContext>
			get() = ServerLifecycleEventsImpl.syncDataPackContents

		override val levelLoad: Event<ServerLevelEventContext>
			get() = ServerLevelEventsImpl.levelLoad
		override val levelUnload: Event<ServerLevelEventContext>
			get() = ServerLevelEventsImpl.levelUnload

		override val chunkLoad: Event<ServerChunkLoadEventContext>
			get() = ServerChunkEventsImpl.chunkLoad
		override val chunkUnload: Event<ServerChunkUnloadEventContext>
			get() = ServerChunkEventsImpl.chunkUnload

		override val configurationStart: Event<ServerConfigurationConnectionEventContext>
			get() = ServerConfigurationEventsImpl.configurationStart

		override val playerServerJoin: Event<ServerPlayerConnectionEventContext>
			get() = ServerPlayerEventsImpl.playerServerJoin
		override val playerServerLeave: Event<ServerPlayerConnectionEventContext>
			get() = ServerPlayerEventsImpl.playerServerLeave
		override val playerServerClone: Event<ServerPlayerCloneEventContext>
			get() = ServerPlayerEventsImpl.playerServerClone
		override val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext>
			get() = ServerPlayerEventsImpl.playerServerAfterRespawn
		override val playerServerChangeDimension: Event<ServerPlayerChangeDimensionEventContext>
			get() = ServerPlayerEventsImpl.playerServerChangeDimension
		override val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext>
			get() = ServerPlayerEventsImpl.playerBlockBreakBefore
		override val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext>
			get() = ServerPlayerEventsImpl.playerBlockBreakAfter
		override val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext>
			get() = ServerPlayerEventsImpl.playerBlockBreakCanceled

		override val playerUseBlock: Event<PlayerUseBlockEventContext>
			get() = PlayerInteractionEventsImpl.useBlock
		override val playerUseItem: Event<PlayerUseItemEventContext>
			get() = PlayerInteractionEventsImpl.useItem
		override val playerAttackBlock: Event<PlayerAttackBlockEventContext>
			get() = PlayerInteractionEventsImpl.attackBlock
		override val playerUseEntity: Event<PlayerUseEntityEventContext>
			get() = PlayerInteractionEventsImpl.useEntity
		override val playerAttackEntity: Event<PlayerAttackEntityEventContext>
			get() = PlayerInteractionEventsImpl.attackEntity

		override val playerBreakSpeed: Event<PlayerBreakSpeedEventContext>
			get() = PlayerMiningEventsImpl.breakSpeed
		override val playerHarvestCheck: Event<PlayerHarvestCheckEventContext>
			get() = PlayerMiningEventsImpl.harvestCheck
		override val playerStartMining: Event<PlayerStartMiningEventContext>
			get() = PlayerMiningEventsImpl.startMining
		override val playerStopMining: Event<PlayerStopMiningEventContext>
			get() = PlayerMiningEventsImpl.stopMining
		override val playerAbortMining: Event<PlayerAbortMiningEventContext>
			get() = PlayerMiningEventsImpl.abortMining

		override val blockPlace: Event<BlockPlaceEventContext>
			get() = BlockEventsImpl.blockPlace

		override val entityStartTracking: Event<EntityTrackingEventContext>
			get() = EntityTrackingEventsImpl.startTracking
		override val entityStopTracking: Event<EntityTrackingEventContext>
			get() = EntityTrackingEventsImpl.stopTracking
		override val entityLoad: Event<ServerEntityEventContext>
			get() = ServerEntityEventsImpl.entityLoad
		override val entityUnload: Event<ServerEntityEventContext>
			get() = ServerEntityEventsImpl.entityUnload

		override val livingAllowDamage: Event<LivingAllowDamageEventContext>
			get() = ServerLivingEntityEventsImpl.allowDamage
		override val livingAfterDamage: Event<LivingAfterDamageEventContext>
			get() = ServerLivingEntityEventsImpl.afterDamage
		override val livingAllowDeath: Event<LivingAllowDeathEventContext>
			get() = ServerLivingEntityEventsImpl.allowDeath
		override val livingAfterDeath: Event<LivingDeathEventContext>
			get() = ServerLivingEntityEventsImpl.afterDeath

		override val explosionStart: Event<ExplosionStartEventContext>
			get() = ExplosionEventsImpl.start
		override val explosionDetonate: Event<ExplosionDetonateEventContext>
			get() = ExplosionEventsImpl.detonate
		override val explosionAfterBlocks: Event<ExplosionAfterBlocksEventContext>
			get() = ExplosionEventsImpl.afterBlocks
	}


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
