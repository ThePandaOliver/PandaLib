package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerEntityEventContext
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents as FabricServerEntityEvents

internal object ServerEntityEventsImpl {
	val entityLoad: Event<ServerEntityEventContext> = FabricServerEntityEvents.ENTITY_LOAD.bindEvent(
		createListener = { subInvoker ->
			FabricServerEntityEvents.Load { entity, level ->
				subInvoker(ServerEntityEventContext(entity, level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onLoad(ctx.entity, ctx.level)
		}
	)

	val entityUnload: Event<ServerEntityEventContext> = FabricServerEntityEvents.ENTITY_UNLOAD.bindEvent(
		createListener = { subInvoker ->
			FabricServerEntityEvents.Unload { entity, level ->
				subInvoker(ServerEntityEventContext(entity, level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onUnload(ctx.entity, ctx.level)
		}
	)
}
