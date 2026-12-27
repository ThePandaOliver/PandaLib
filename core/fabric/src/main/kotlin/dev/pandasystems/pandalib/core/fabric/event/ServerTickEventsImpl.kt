package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerLevelTickEventContext
import dev.pandasystems.pandalib.core.event.ServerTickEventContext
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents as FabricServerTickEvents

internal object ServerTickEventsImpl {
	val preServerTick: Event<ServerTickEventContext> = FabricServerTickEvents.START_SERVER_TICK.bindEvent(
		createListener = { subInvoker ->
			FabricServerTickEvents.StartTick { server ->
				subInvoker(ServerTickEventContext(server))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onStartTick(ctx.server)
		}
	)

	val postServerTick: Event<ServerTickEventContext> = FabricServerTickEvents.END_SERVER_TICK.bindEvent(
		createListener = { subInvoker ->
			FabricServerTickEvents.EndTick { server ->
				subInvoker(ServerTickEventContext(server))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onEndTick(ctx.server)
		}
	)

	val preServerLevelTick: Event<ServerLevelTickEventContext> = FabricServerTickEvents.START_WORLD_TICK.bindEvent(
		createListener = { subInvoker ->
			FabricServerTickEvents.StartWorldTick { level ->
				subInvoker(ServerLevelTickEventContext(level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onStartTick(ctx.level)
		}
	)

	val postServerLevelTick: Event<ServerLevelTickEventContext> = FabricServerTickEvents.END_WORLD_TICK.bindEvent(
		createListener = { subInvoker ->
			FabricServerTickEvents.EndWorldTick { level ->
				subInvoker(ServerLevelTickEventContext(level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onEndTick(ctx.level)
		}
	)
}

