package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.server.MinecraftServer

data class ServerTickEventContext(val server: MinecraftServer)

object ServerTickEvents {
    @JvmStatic
    val preServerTick: Event<ServerTickEventContext>
        get() = CorePlatforms.common.serverTickPre

    @JvmStatic
    val postServerTick: Event<ServerTickEventContext>
        get() = CorePlatforms.common.serverTickPost
}
