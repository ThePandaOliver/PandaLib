package dev.pandasystems.pandalib.core.platform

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

interface CommonEventPlatform {
	val commonSetup: Event<ModSetupEventContext>
	val tagsLoaded: Event<TagsLoadedEventContext>

	val modifyCreativeTab: Event<CreativeTabModifyEventContext>
	val modifyDefaultItemComponents: Event<ModifyDefaultItemComponentsEventContext>
	val registerEntityAttributes: Event<RegisterEntityAttributesEventContext>
	val registerServerReloadListeners: Event<RegisterServerReloadListenersEventContext>

	val serverTickPre: Event<ServerTickEventContext>
	val serverTickPost: Event<ServerTickEventContext>
	val serverLevelTickPre: Event<ServerLevelTickEventContext>
	val serverLevelTickPost: Event<ServerLevelTickEventContext>

	val playerTickPre: Event<PlayerTickEventContext>
	val playerTickPost: Event<PlayerTickEventContext>

	val serverStarting: Event<ServerLifecycleEventContext>
	val serverStarted: Event<ServerLifecycleEventContext>
	val serverStopping: Event<ServerLifecycleEventContext>
	val serverStopped: Event<ServerLifecycleEventContext>
	val syncDataPackContents: Event<ServerDatapackSyncEventContext>

	val levelLoad: Event<ServerLevelEventContext>
	val levelUnload: Event<ServerLevelEventContext>

	val chunkLoad: Event<ServerChunkLoadEventContext>
	val chunkUnload: Event<ServerChunkUnloadEventContext>

	val configurationStart: Event<ServerConfigurationConnectionEventContext>

	val playerServerJoin: Event<ServerPlayerConnectionEventContext>
	val playerServerLeave: Event<ServerPlayerConnectionEventContext>
	val playerServerClone: Event<ServerPlayerCloneEventContext>
	val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext>
	val playerServerChangeDimension: Event<ServerPlayerChangeDimensionEventContext>
	val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext>
	val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext>
	val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext>

	val playerUseBlock: Event<PlayerUseBlockEventContext>
	val playerUseItem: Event<PlayerUseItemEventContext>
	val playerAttackBlock: Event<PlayerAttackBlockEventContext>
	val playerUseEntity: Event<PlayerUseEntityEventContext>
	val playerAttackEntity: Event<PlayerAttackEntityEventContext>

	val playerBreakSpeed: Event<PlayerBreakSpeedEventContext>
	val playerHarvestCheck: Event<PlayerHarvestCheckEventContext>
	val playerStartMining: Event<PlayerStartMiningEventContext>
	val playerStopMining: Event<PlayerStopMiningEventContext>
	val playerAbortMining: Event<PlayerAbortMiningEventContext>

	val blockPlace: Event<BlockPlaceEventContext>

	val entityStartTracking: Event<EntityTrackingEventContext>
	val entityStopTracking: Event<EntityTrackingEventContext>
	val entityLoad: Event<ServerEntityEventContext>
	val entityUnload: Event<ServerEntityEventContext>

	val livingAllowDamage: Event<LivingAllowDamageEventContext>
	val livingAfterDamage: Event<LivingAfterDamageEventContext>
	val livingAllowDeath: Event<LivingAllowDeathEventContext>
	val livingAfterDeath: Event<LivingDeathEventContext>

	val explosionStart: Event<ExplosionStartEventContext>
	val explosionDetonate: Event<ExplosionDetonateEventContext>
	val explosionAfterBlocks: Event<ExplosionAfterBlocksEventContext>
}
