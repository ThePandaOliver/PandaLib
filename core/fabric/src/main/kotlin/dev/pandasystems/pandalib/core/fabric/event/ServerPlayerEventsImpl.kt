package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerPlayerBlockBreakEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerChangeDimensionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerCloneEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerConnectionEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContext
import dev.pandasystems.pandalib.core.event.ServerPlayerRespawnEventContextFabric
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.Level
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents as FabricServerEntityLevelChangeEvents
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents as FabricServerPlayerEvents
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents as FabricPlayerBlockBreakEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents as FabricConnectionEvents

internal object ServerPlayerEventsImpl {
	val playerServerJoin: Event<ServerPlayerConnectionEventContext> = FabricConnectionEvents.JOIN.bindEvent(
		createListener = { subInvoker ->
			FabricConnectionEvents.Join { handler, _, _ ->
				subInvoker(ServerPlayerConnectionEventContext(handler.player))
			}
		},
		onInvoke = { _, _ -> }
	)

	val playerServerLeave: Event<ServerPlayerConnectionEventContext> = FabricConnectionEvents.DISCONNECT.bindEvent(
		createListener = { subInvoker ->
			FabricConnectionEvents.Disconnect { handler, _ ->
				subInvoker(ServerPlayerConnectionEventContext(handler.player))
			}
		},
		onInvoke = { _, _ -> }
	)

	val playerServerClone: Event<ServerPlayerCloneEventContext> = FabricServerPlayerEvents.COPY_FROM.bindEvent(
		createListener = { subInvoker ->
			FabricServerPlayerEvents.CopyFrom { oldPlayer, newPlayer, alive ->
				subInvoker(ServerPlayerCloneEventContext(original = oldPlayer, player = newPlayer, alive = alive))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.copyFromPlayer(ctx.original, ctx.player, ctx.alive)
		}
	)

	val playerServerAfterRespawn: Event<ServerPlayerRespawnEventContext> = FabricServerPlayerEvents.AFTER_RESPAWN.bindEvent(
		createListener = { subInvoker ->
			FabricServerPlayerEvents.AfterRespawn { oldPlayer, newPlayer, alive ->
				subInvoker(
					ServerPlayerRespawnEventContextFabric(
						player = newPlayer,
						oldPlayer = oldPlayer,
						alive = alive
					)
				)
			}
		},
		onInvoke = { ctx, eventInvoker ->
			val fabricCtx = ctx.fabric
			val newPlayer = ctx.player as? ServerPlayer
			val oldPlayer = fabricCtx?.oldPlayer as? ServerPlayer
			if (newPlayer != null && oldPlayer != null) {
				eventInvoker.afterRespawn(oldPlayer, newPlayer, fabricCtx.alive)
			}
		}
	)

	val playerServerChangeDimension: Event<ServerPlayerChangeDimensionEventContext> =
		FabricServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_WORLD.bindEvent(
			createListener = { subInvoker ->
				FabricServerEntityLevelChangeEvents.AfterPlayerChange { player, origin, destination ->
					subInvoker(
						ServerPlayerChangeDimensionEventContext(
							player = player,
							from = origin.dimension(),
							to = destination.dimension(),
						)
					)
				}
			},
			onInvoke = { ctx, eventInvoker ->
				val server = ctx.player.level().server ?: return@bindEvent
				val fromLevel = server.getLevel(ctx.from)
				val toLevel = server.getLevel(ctx.to)
				if (fromLevel != null && toLevel != null) {
					eventInvoker.afterChangeWorld(ctx.player, fromLevel, toLevel)
				}
			}
		)

	val playerBlockBreakBefore: Event<ServerPlayerBlockBreakEventContext> = FabricPlayerBlockBreakEvents.BEFORE.bindEvent(
		createListener = { subInvoker ->
			FabricPlayerBlockBreakEvents.Before { level, player, pos, state, entity ->
				val ctx = ServerPlayerBlockBreakEventContext(level, player, pos, state, entity)
				subInvoker(ctx)
				!ctx.isCanceled
			}
		},
		onInvoke = { ctx, eventInvoker ->
			val player = ctx.player
			if (ctx.level is Level) {
				val allowed = eventInvoker.beforeBlockBreak(ctx.level as Level, player, ctx.pos, ctx.blockState, ctx.blockEntity)
				ctx.isCanceled = !allowed
			}
		}
	)

	val playerBlockBreakAfter: Event<ServerPlayerBlockBreakEventContext> = FabricPlayerBlockBreakEvents.AFTER.bindEvent(
		createListener = { subInvoker ->
			FabricPlayerBlockBreakEvents.After { level, player, pos, state, entity ->
				subInvoker(ServerPlayerBlockBreakEventContext(level, player, pos, state, entity))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			val player = ctx.player
			if (ctx.level is Level) {
				eventInvoker.afterBlockBreak(ctx.level as Level, player, ctx.pos, ctx.blockState, ctx.blockEntity)
			}
		}
	)

	val playerBlockBreakCanceled: Event<ServerPlayerBlockBreakEventContext> = FabricPlayerBlockBreakEvents.CANCELED.bindEvent(
		createListener = { subInvoker ->
			FabricPlayerBlockBreakEvents.Canceled { level, player, pos, state, entity ->
				subInvoker(ServerPlayerBlockBreakEventContext(level, player, pos, state, entity))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			val player = ctx.player
			if (ctx.level is Level) {
				eventInvoker.onBlockBreakCanceled(ctx.level as Level, player, ctx.pos, ctx.blockState, ctx.blockEntity)
			}
		}
	)
}

