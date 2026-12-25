package dev.pandasystems.pandalib.core.forge.event

import dev.pandasystems.pandalib.core.event.Event
import dev.pandasystems.pandalib.core.event.ServerChunkLoadEventContext
import dev.pandasystems.pandalib.core.event.ServerChunkUnloadEventContext
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.chunk.LevelChunk
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.level.ChunkEvent

internal object ServerChunkEventsImpl {
	val chunkLoad: Event<ServerChunkLoadEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<ChunkEvent.Load, ServerChunkLoadEventContext>(
		convertToCtx = { event ->
			val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
			val chunk = event.chunk as? LevelChunk ?: return@bindFilteredEvent null
			ServerChunkLoadEventContext(serverLevel, chunk, isNewChunk = event.isNewChunk)
		}
	)

	val chunkUnload: Event<ServerChunkUnloadEventContext> = MinecraftForge.EVENT_BUS.bindFilteredEvent<ChunkEvent.Unload, ServerChunkUnloadEventContext>(
		convertToCtx = { event ->
			val serverLevel = event.level as? ServerLevel ?: return@bindFilteredEvent null
			val chunk = event.chunk as? LevelChunk ?: return@bindFilteredEvent null
			ServerChunkUnloadEventContext(serverLevel, chunk)
		}
	)
}
