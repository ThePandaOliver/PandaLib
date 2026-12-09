package dev.pandasystems.pandalib.core.fabric.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerChunkLoadEventContext
import dev.pandasystems.pandalib.core.event.ServerChunkUnloadEventContext
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents as FabricServerChunkEvents

internal object ServerChunkEventsImpl {
	val chunkLoad: Event<ServerChunkLoadEventContext> = FabricServerChunkEvents.CHUNK_LOAD.bindEvent(
		createListener = { subInvoker ->
			FabricServerChunkEvents.Load { level, chunk, generated ->
				subInvoker(ServerChunkLoadEventContext(level, chunk, isNewChunk = generated))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onChunkLoad(ctx.level, ctx.chunk, ctx.isNewChunk)
		}
	)

	val chunkUnload: Event<ServerChunkUnloadEventContext> = FabricServerChunkEvents.CHUNK_UNLOAD.bindEvent(
		createListener = { subInvoker ->
			FabricServerChunkEvents.Unload { level, chunk ->
				subInvoker(ServerChunkUnloadEventContext(level, chunk))
			}
		},
		onInvoke = { ctx, eventInvoker ->
			eventInvoker.onChunkUnload(ctx.level, ctx.chunk)
		}
	)
}
