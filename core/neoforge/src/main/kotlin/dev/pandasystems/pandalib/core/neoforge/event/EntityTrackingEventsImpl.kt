package dev.pandasystems.pandalib.core.neoforge.event

import dev.pandasystems.pandalib.core.event.EntityTrackingEventContext
import dev.pandasystems.pandalib.core.event.Event
import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.player.PlayerEvent

internal object EntityTrackingEventsImpl {
	val startTracking: Event<EntityTrackingEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.StartTracking, EntityTrackingEventContext>(
		convertToCtx = { event ->
			val serverPlayer = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
			EntityTrackingEventContext(player = serverPlayer, target = event.target)
		},
		onInvoke = { ctx ->
			NeoForge.EVENT_BUS.post(PlayerEvent.StartTracking(ctx.player, ctx.target))
			ctx
		}
	)

	val stopTracking: Event<EntityTrackingEventContext> = NeoForge.EVENT_BUS.bindFilteredEvent<PlayerEvent.StopTracking, EntityTrackingEventContext>(
		convertToCtx = { event ->
			val serverPlayer = event.entity as? ServerPlayer ?: return@bindFilteredEvent null
			EntityTrackingEventContext(player = serverPlayer, target = event.target)
		},
		onInvoke = { ctx ->
			NeoForge.EVENT_BUS.post(PlayerEvent.StopTracking(ctx.player, ctx.target))
			ctx
		}
	)
}
