package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.EntityTrackingEventContext
import dev.pandasystems.pandalib.core.event.Event
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents as FabricEntityTrackingEvents

internal object EntityTrackingEventsImpl {
	val startTracking: Event<EntityTrackingEventContext> = FabricEntityTrackingEvents.START_TRACKING.bindEvent(
		createListener = { subInvoker ->
			FabricEntityTrackingEvents.StartTracking { trackedEntity, player ->
				subInvoker(EntityTrackingEventContext(player = player, target = trackedEntity))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onStartTracking(ctx.target, ctx.player)
		}
	)

	val stopTracking: Event<EntityTrackingEventContext> = FabricEntityTrackingEvents.STOP_TRACKING.bindEvent(
		createListener = { subInvoker ->
			FabricEntityTrackingEvents.StopTracking { trackedEntity, player ->
				subInvoker(EntityTrackingEventContext(player = player, target = trackedEntity))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onStopTracking(ctx.target, ctx.player)
		}
	)
}
