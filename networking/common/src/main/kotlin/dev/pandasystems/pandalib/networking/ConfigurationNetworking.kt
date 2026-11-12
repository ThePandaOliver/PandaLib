package dev.pandasystems.pandalib.networking

import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener

object ConfigurationNetworkManager {
    @JvmStatic
    fun <T> registerPayload(type: PacketType<T>) {
        NetworkingPlatforms.common.registerConfigurationPayload(type)
    }

    @JvmStatic
    fun <T> register(type: PacketType<T>, handler: ConfigurationPacketHandler<T>) {
        NetworkingPlatforms.common.registerConfigurationReceiver(type, handler)
    }

    @JvmStatic
    fun <T> sendToClient(
        listener: ServerConfigurationPacketListener,
        type: PacketType<T>,
        value: T,
    ) {
        NetworkingPlatforms.common.sendToClient(listener, type, value)
    }
}

interface ConfigurationPacketContext {
    /**
     * The network configuration listener representing the connecting client.
     */
    val listener: ServerConfigurationPacketListener

    val executor: NetworkExecutor

    fun <T> reply(packet: PacketType<T>, value: T)
}

class ConfigurationPacketContextImpl(
    override val listener: ServerConfigurationPacketListener,
    override val executor: NetworkExecutor,
) : ConfigurationPacketContext {
    override fun <T> reply(packet: PacketType<T>, value: T) {
        ConfigurationNetworkManager.sendToClient(listener, packet, value)
    }
}

fun interface ConfigurationPacketHandler<T> {
    fun handle(context: ConfigurationPacketContext, packet: T)
}
