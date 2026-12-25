package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerDatapackSyncEventContext
import dev.pandasystems.pandalib.core.event.ServerLifecycleEventContext
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.OnDatapackSyncEvent
import net.minecraftforge.event.server.ServerStartedEvent
import net.minecraftforge.event.server.ServerStartingEvent
import net.minecraftforge.event.server.ServerStoppedEvent
import net.minecraftforge.event.server.ServerStoppingEvent

internal object ServerLifecycleEventsImpl {
	val starting: Event<ServerLifecycleEventContext> = MinecraftForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLifecycleEventContext(it.server) },
		convertFromCtx = { ServerStartingEvent(it.server) }
	)

	val started: Event<ServerLifecycleEventContext> = MinecraftForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLifecycleEventContext(it.server) },
		convertFromCtx = { ServerStartedEvent(it.server) }
	)

	val stopping: Event<ServerLifecycleEventContext> = MinecraftForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLifecycleEventContext(it.server) },
		convertFromCtx = { ServerStoppingEvent(it.server) }
	)

	val stopped: Event<ServerLifecycleEventContext> = MinecraftForge.EVENT_BUS.bindEvent(
		convertToCtx = { ServerLifecycleEventContext(it.server) },
		convertFromCtx = { ServerStoppedEvent(it.server) }
	)

	val syncDataPackContents: Event<ServerDatapackSyncEventContext> =
		MinecraftForge.EVENT_BUS.bindMultiEvent<OnDatapackSyncEvent, ServerDatapackSyncEventContext>(
			expandToCtxs = { event, emit ->
				val joiningPlayer = event.player
				if (joiningPlayer != null) {
					emit(ServerDatapackSyncEventContext(player = joiningPlayer, joined = true))
				} else {
					event.playerList.players.forEach { player ->
						emit(ServerDatapackSyncEventContext(player = player, joined = false))
					}
				}
			}
		)
}

