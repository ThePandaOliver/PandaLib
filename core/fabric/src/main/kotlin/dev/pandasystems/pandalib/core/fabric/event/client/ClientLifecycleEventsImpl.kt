package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLifecycleEventContext
import dev.pandasystems.pandalib.core.fabric.event.bindEvent
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents as FabricClientLifecycleEvents

internal object ClientLifecycleEventsImpl {
	val started: Event<ClientLifecycleEventContext> = FabricClientLifecycleEvents.CLIENT_STARTED.bindEvent(
		createListener = { subInvoker ->
			FabricClientLifecycleEvents.ClientStarted { client ->
				subInvoker(ClientLifecycleEventContext(client))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onClientStarted(ctx.client)
		}
	)

	val stopping: Event<ClientLifecycleEventContext> = FabricClientLifecycleEvents.CLIENT_STOPPING.bindEvent(
		createListener = { subInvoker ->
			FabricClientLifecycleEvents.ClientStopping { client ->
				subInvoker(ClientLifecycleEventContext(client))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onClientStopping(ctx.client)
		}
	)
}
