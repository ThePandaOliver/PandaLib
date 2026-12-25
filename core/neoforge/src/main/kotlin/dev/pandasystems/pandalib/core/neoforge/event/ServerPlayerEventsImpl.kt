package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerChangeDimensionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerCloneEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContextForge
import dev.pandasystems.pandalib.core.event.event
import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.player.PlayerEvent

internal object ServerPlayerEventsImpl {
	val playerServerJoin: Event<ServerPlayerConnectionEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.PlayerLoggedInEvent, ServerPlayerConnectionEventContext>(
			convertToCtx = { event ->
				val player = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
				ServerPlayerConnectionEventContext(player)
			},
			onInvoke = { ctx ->
				(ctx.player as? ServerPlayer)?.let { NeoForge.EVENT_BUS.post(PlayerEvent.PlayerLoggedInEvent(it)) }
				ctx
			}
		)

	val playerServerLeave: Event<ServerPlayerConnectionEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.PlayerLoggedOutEvent, ServerPlayerConnectionEventContext>(
			convertToCtx = { event ->
				val player = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
				ServerPlayerConnectionEventContext(player)
			},
			onInvoke = { ctx ->
				(ctx.player as? ServerPlayer)?.let { NeoForge.EVENT_BUS.post(PlayerEvent.PlayerLoggedOutEvent(it)) }
				ctx
			}
		)

	val playerServerClone: Event<ServerPlayerCloneEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.Clone, ServerPlayerCloneEventContext>(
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
				NeoForge.EVENT_BUS.post(PlayerEvent.Clone(ctx.player, ctx.original, ctx.wasDeath))
				ctx
			}
		)

	val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.PlayerRespawnEvent, ServerPlayerRespawnEventContext>(
			convertToCtx = { event ->
				val player = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
				ServerPlayerRespawnEventContextForge(player)
			},
			onInvoke = { ctx ->
				(ctx.player as? ServerPlayer)?.let { NeoForge.EVENT_BUS.post(PlayerEvent.PlayerRespawnEvent(it, false)) }
				ctx
			}
		)

	val playerServerChangeDimension: Event<ServerPlayerChangeDimensionEventContext> =
		NeoForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.PlayerChangedDimensionEvent, ServerPlayerChangeDimensionEventContext>(
			convertToCtx = { event ->
				val player = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
				ServerPlayerChangeDimensionEventContext(
					player = player,
					from = event.from,
					to = event.to,
				)
			},
			onInvoke = { ctx ->
				NeoForge.EVENT_BUS.post(PlayerEvent.PlayerChangedDimensionEvent(ctx.player, ctx.from, ctx.to))
				ctx
			}
		)

	val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext> = event()
	val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext> = event()
	val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext> = event()
}

