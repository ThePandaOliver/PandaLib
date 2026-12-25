package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.EntityTrackingEventContext
import dev.pandasystems.pandalib.core.event.Event
import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.entity.player.PlayerEvent

internal object EntityTrackingEventsImpl {
	val startTracking: Event<EntityTrackingEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.StartTracking, EntityTrackingEventContext>(
		convertToCtx = { event ->
			val serverPlayer = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
			EntityTrackingEventContext(player = serverPlayer, target = event.target)
		},
		onInvoke = { ctx ->
			MinecraftForge.EVENT_BUS.post(PlayerEvent.StartTracking(ctx.player, ctx.target))
			ctx
		}
	)

	val stopTracking: Event<EntityTrackingEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.StopTracking, EntityTrackingEventContext>(
		convertToCtx = { event ->
			val serverPlayer = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
			EntityTrackingEventContext(player = serverPlayer, target = event.target)
		},
		onInvoke = { ctx ->
			MinecraftForge.EVENT_BUS.post(PlayerEvent.StopTracking(ctx.player, ctx.target))
			ctx
		}
	)
}
