package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel

data class ServerTickEventContext(val server: MinecraftServer)

data class ServerLevelTickEventContext(val level: ServerLevel)

object ServerTickEvents {
	@JvmStatic
	val preServerTick: Event<ServerTickEventContext>
		get() = CorePlatforms.common.events.serverTickPre

	@JvmStatic
	val postServerTick: Event<ServerTickEventContext>
		get() = CorePlatforms.common.events.serverTickPost

	@JvmStatic
	val preServerLevelTick: Event<ServerLevelTickEventContext>
		get() = CorePlatforms.common.events.serverLevelTickPre

	@JvmStatic
	val postServerLevelTick: Event<ServerLevelTickEventContext>
		get() = CorePlatforms.common.events.serverLevelTickPost
}

