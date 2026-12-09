package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerDatapackSyncEventContext
import dev.pandasystems.pandalib.core.event.ServerLifecycleEventContext
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents as FabricServerLifecycleEvents

internal object ServerLifecycleEventsImpl {
	val starting: Event<ServerLifecycleEventContext> = FabricServerLifecycleEvents.SERVER_STARTING.bindEvent(
		createListener = { subInvoker ->
			FabricServerLifecycleEvents.ServerStarting { server ->
				subInvoker(ServerLifecycleEventContext(server))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onServerStarting(ctx.server)
		}
	)

	val started: Event<ServerLifecycleEventContext> = FabricServerLifecycleEvents.SERVER_STARTED.bindEvent(
		createListener = { subInvoker ->
			FabricServerLifecycleEvents.ServerStarted { server ->
				subInvoker(ServerLifecycleEventContext(server))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onServerStarted(ctx.server)
		}
	)

	val stopping: Event<ServerLifecycleEventContext> = FabricServerLifecycleEvents.SERVER_STOPPING.bindEvent(
		createListener = { subInvoker ->
			FabricServerLifecycleEvents.ServerStopping { server ->
				subInvoker(ServerLifecycleEventContext(server))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onServerStopping(ctx.server)
		}
	)

	val stopped: Event<ServerLifecycleEventContext> = FabricServerLifecycleEvents.SERVER_STOPPED.bindEvent(
		createListener = { subInvoker ->
			FabricServerLifecycleEvents.ServerStopped { server ->
				subInvoker(ServerLifecycleEventContext(server))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onServerStopped(ctx.server)
		}
	)

	val syncDataPackContents: Event<ServerDatapackSyncEventContext> =
		FabricServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.bindEvent(
			createListener = { subInvoker ->
				FabricServerLifecycleEvents.SyncDataPackContents { player, joined ->
					subInvoker(ServerDatapackSyncEventContext(player, joined))
				}
			},
			onInvoke = { ctx, eventInvoker ->
				eventInvoker.onSyncDataPackContents(ctx.player, ctx.joined)
			}
		)
}

