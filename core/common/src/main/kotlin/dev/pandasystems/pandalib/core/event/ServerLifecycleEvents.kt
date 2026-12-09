package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer

data class ServerLifecycleEventContext(val server: MinecraftServer)

data class ServerDatapackSyncEventContext(
	val player: ServerPlayer,
	val joined: Boolean,
)

object ServerLifecycleEvents {
	@JvmStatic
	val starting: Event<ServerLifecycleEventContext>
		get() = CorePlatforms.common.events.serverStarting

	@JvmStatic
	val started: Event<ServerLifecycleEventContext>
		get() = CorePlatforms.common.events.serverStarted

	@JvmStatic
	val stopping: Event<ServerLifecycleEventContext>
		get() = CorePlatforms.common.events.serverStopping

	@JvmStatic
	val stopped: Event<ServerLifecycleEventContext>
		get() = CorePlatforms.common.events.serverStopped

	@JvmStatic
	val syncDataPackContents: Event<ServerDatapackSyncEventContext>
		get() = CorePlatforms.common.events.syncDataPackContents
}

