package dev.pandasystems.pandalib.core.event

import dev.pandasystems.pandalib.core.platform.CorePlatforms
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener

data class ServerConfigurationConnectionEventContext(
    val listener: ServerConfigurationPacketListener,
)

object ServerConfigurationEvents {
    @JvmStatic
    val configurationStart: Event<ServerConfigurationConnectionEventContext>
        get() = CorePlatforms.common.configurationStart
}
