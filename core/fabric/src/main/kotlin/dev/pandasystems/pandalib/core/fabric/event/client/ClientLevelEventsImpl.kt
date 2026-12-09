package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLevelEventContext
import dev.pandasystems.pandalib.core.fabric.event.bindEvent
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents as FabricClientLevelEvents

internal object ClientLevelEventsImpl {
	val levelLoad: Event<ClientLevelEventContext> = FabricClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.bindEvent(
		createListener = { subInvoker ->
			FabricClientLevelEvents.AfterClientLevelChange { client, level ->
				subInvoker(ClientLevelEventContext(client, level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.afterLevelChange(ctx.client, ctx.level)
		}
	)
}
