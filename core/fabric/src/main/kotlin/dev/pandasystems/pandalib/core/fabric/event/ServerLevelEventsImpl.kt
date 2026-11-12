package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerLevelEventContext
import net.minecraft.server.level.ServerLevel
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents as FabricServerLevelEvents

internal object ServerLevelEventsImpl {
	val levelLoad: Event<ServerLevelEventContext> = FabricServerLevelEvents.LOAD.bindEvent(
		createListener = { subInvoker ->
			FabricServerLevelEvents.Load { _, level ->
				subInvoker(ServerLevelEventContext(level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			val serverLevel = ctx.level as ServerLevel
			eventInvoker.onLevelLoad(serverLevel.server, serverLevel)
		}
	)

	val levelUnload: Event<ServerLevelEventContext> = FabricServerLevelEvents.UNLOAD.bindEvent(
		createListener = { subInvoker ->
			FabricServerLevelEvents.Unload { _, level ->
				subInvoker(ServerLevelEventContext(level))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			val serverLevel = ctx.level as ServerLevel
			eventInvoker.onLevelUnload(serverLevel.server, serverLevel)
		}
	)
}
