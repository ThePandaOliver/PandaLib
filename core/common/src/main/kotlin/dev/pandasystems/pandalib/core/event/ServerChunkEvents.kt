package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.chunk.LevelChunk

data class ServerChunkLoadEventContext(
	val level: ServerLevel,
	val chunk: LevelChunk,
	val isNewChunk: Boolean,
)

data class ServerChunkUnloadEventContext(
	val level: ServerLevel,
	val chunk: LevelChunk,
)

object ServerChunkEvents {
	@JvmStatic
	val chunkLoad: Event<ServerChunkLoadEventContext>
		get() = CorePlatforms.common.events.chunkLoad

	@JvmStatic
	val chunkUnload: Event<ServerChunkUnloadEventContext>
		get() = CorePlatforms.common.events.chunkUnload
}
