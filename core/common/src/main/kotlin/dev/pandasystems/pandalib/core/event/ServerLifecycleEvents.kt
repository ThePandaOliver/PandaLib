package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.server.MinecraftServer

data class ServerLifecycleEventContext(val server: MinecraftServer)

object ServerLifecycleEvents {
    @JvmStatic
    val starting: Event<ServerLifecycleEventContext>
        get() = CorePlatforms.common.serverStarting

    @JvmStatic
    val started: Event<ServerLifecycleEventContext>
        get() = CorePlatforms.common.serverStarted

    @JvmStatic
    val stopping: Event<ServerLifecycleEventContext>
        get() = CorePlatforms.common.serverStopping

    @JvmStatic
    val stopped: Event<ServerLifecycleEventContext>
        get() = CorePlatforms.common.serverStopped
}
