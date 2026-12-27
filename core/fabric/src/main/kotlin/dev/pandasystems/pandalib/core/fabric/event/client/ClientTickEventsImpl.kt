package dev.pandasystems.pandalib.core.fabric.event.client

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.client.ClientLevelTickEventContext
import dev.pandasystems.pandalib.core.event.client.ClientTickEventContext
import dev.pandasystems.pandalib.core.fabric.event.bindEvent
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents as FabricClientTickEvents

internal object ClientTickEventsImpl {
	val preClientTick: Event<ClientTickEventContext> = FabricClientTickEvents.START_CLIENT_TICK.bindEvent(
		createListener = { subInvoker ->
			FabricClientTickEvents.StartTick { client ->
				subInvoker(ClientTickEventContext(client))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onStartTick(ctx.client)
		}
	)

	val postClientTick: Event<ClientTickEventContext> = FabricClientTickEvents.END_CLIENT_TICK.bindEvent(
		createListener = { subInvoker ->
			FabricClientTickEvents.EndTick { client ->
				subInvoker(ClientTickEventContext(client))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onEndTick(ctx.client)
		}
	)

	val preClientLevelTick: Event<ClientLevelTickEventContext> = FabricClientTickEvents.START_WORLD_TICK.bindEvent(
		createListener = { subInvoker ->
			FabricClientTickEvents.StartWorldTick { level ->
				subInvoker(ClientLevelTickEventContext(level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onStartTick(ctx.level)
		}
	)

	val postClientLevelTick: Event<ClientLevelTickEventContext> = FabricClientTickEvents.END_WORLD_TICK.bindEvent(
		createListener = { subInvoker ->
			FabricClientTickEvents.EndWorldTick { level ->
				subInvoker(ClientLevelTickEventContext(level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onEndTick(ctx.level)
		}
	)
}
