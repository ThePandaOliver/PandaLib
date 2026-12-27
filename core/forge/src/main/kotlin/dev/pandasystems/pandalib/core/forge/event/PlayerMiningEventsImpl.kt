package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.PlayerAbortMiningEventContext
import dev.pandasystems.pandalib.core.event.PlayerBreakSpeedEventContext
import dev.pandasystems.pandalib.core.event.PlayerHarvestCheckEventContext
import dev.pandasystems.pandalib.core.event.PlayerStartMiningEventContext
import dev.pandasystems.pandalib.core.event.PlayerStopMiningEventContext
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.entity.player.PlayerInteractEvent

internal object PlayerMiningEventsImpl {
	val breakSpeed: Event<PlayerBreakSpeedEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.BreakSpeed, PlayerBreakSpeedEventContext>(
			convertToCtx = { event ->
				PlayerBreakSpeedEventContext(
					player = event.entity,
					level = event.entity.level(),
					pos = event.position.orElse(null),
					state = event.state,
					originalSpeed = event.originalSpeed,
					newSpeed = event.newSpeed,
					isCanceled = event.isCanceled,
				)
			},
			afterListener = { event, ctx ->
				event.newSpeed = ctx.newSpeed.coerceAtLeast(0.0f)
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)

	val harvestCheck: Event<PlayerHarvestCheckEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.HarvestCheck, PlayerHarvestCheckEventContext>(
			convertToCtx = { event ->
				PlayerHarvestCheckEventContext(
					player = event.entity,
					level = event.entity.level(),
					pos = event.entity.blockPosition(),
					state = event.targetBlock,
					canHarvest = event.canHarvest(),
				)
			},
			afterListener = { event, ctx ->
				event.setCanHarvest(ctx.canHarvest)
			},
		)

	val startMining: Event<PlayerStartMiningEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerInteractEvent.LeftClickBlock, PlayerStartMiningEventContext>(
			convertToCtx = { event ->
				if (event.action != PlayerInteractEvent.LeftClickBlock.Action.START) {
					return@bindFilteredEvent null
				}
				PlayerStartMiningEventContext(
					player = event.entity,
					level = event.level,
					pos = event.pos,
					direction = event.face ?: Direction.UP,
					state = event.level.getBlockState(event.pos),
					hand = event.hand,
				)
			},
			afterListener = { event, ctx ->
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)

	val stopMining: Event<PlayerStopMiningEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerInteractEvent.LeftClickBlock, PlayerStopMiningEventContext>(
			convertToCtx = { event ->
				if (event.action != PlayerInteractEvent.LeftClickBlock.Action.STOP) {
					return@bindFilteredEvent null
				}
				val serverPlayer = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
				val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
				PlayerStopMiningEventContext(
					player = serverPlayer,
					level = serverLevel,
					pos = event.pos,
					direction = event.face ?: Direction.UP,
					state = serverLevel.getBlockState(event.pos),
				)
			},
			afterListener = { event, ctx ->
				if (ctx.isCanceled) {
					event.isCanceled = true
				}
			},
		)

	val abortMining: Event<PlayerAbortMiningEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerInteractEvent.LeftClickBlock, PlayerAbortMiningEventContext>(
			convertToCtx = { event ->
				if (event.action != PlayerInteractEvent.LeftClickBlock.Action.ABORT) {
					return@bindFilteredEvent null
				}
				val serverPlayer = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
				val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
				PlayerAbortMiningEventContext(
					player = serverPlayer,
					level = serverLevel,
					pos = event.pos,
					direction = event.face ?: Direction.UP,
					state = serverLevel.getBlockState(event.pos),
				)
			},
		)
}
