package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerChangeDimensionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerCloneEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContextForge
import dev.pandasystems.pandalib.core.event.event
import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.player.PlayerEvent

internal object ServerPlayerEventsImpl {
	val playerServerJoin: Event<ServerPlayerConnectionEventContext> = MinecraftForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerPlayerConnectionEventContext(it.entity) },
		convertFromCtx = { PlayerEvent.PlayerLoggedInEvent(it.player) }
	)

	val playerServerLeave: Event<ServerPlayerConnectionEventContext> = MinecraftForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerPlayerConnectionEventContext(it.entity) },
		convertFromCtx = { PlayerEvent.PlayerLoggedOutEvent(it.player) }
	)

	val playerServerClone: Event<ServerPlayerCloneEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.Clone, ServerPlayerCloneEventContext>(
			convertToCtx = { event ->
				val original = event.original as? ServerPlayer ?: return@bindFilteredEvent null
				val player = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
				ServerPlayerCloneEventContext(
					original = original,
					player = player,
					alive = !event.isWasDeath,
				)
			},
			onInvoke = { ctx ->
				MinecraftForge.EVENT_BUS.post(PlayerEvent.Clone(ctx.player, ctx.original, ctx.wasDeath))
				ctx
			}
		)

	val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext> = MinecraftForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerPlayerRespawnEventContextForge(it.entity) },
		convertFromCtx = { PlayerEvent.PlayerRespawnEvent(it.player, false) }
	)

	val playerServerChangeDimension: Event<ServerPlayerChangeDimensionEventContext> =
		MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.PlayerChangedDimensionEvent, ServerPlayerChangeDimensionEventContext>(
			convertToCtx = { event ->
				val player = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
				ServerPlayerChangeDimensionEventContext(
					player = player,
					from = event.from,
					to = event.to,
				)
			},
			onInvoke = { ctx ->
				MinecraftForge.EVENT_BUS.post(PlayerEvent.PlayerChangedDimensionEvent(ctx.player, ctx.from, ctx.to))
				ctx
			}
		)

	val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext> = event()
	val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext> = event()
	val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext> = event()
}

