package dev.pandasystems.pandalib.networking.client

import dev.pandasystems.pandalib.networking.NetworkExecutor
import dev.pandasystems.pandalib.networking.NetworkingPlatforms
import dev.pandasystems.pandalib.networking.PacketType

object ClientConfigurationNetworkManager {
    @JvmStatic
    fun <T> register(type: PacketType<T>, handler: ClientConfigurationPacketHandler<T>) {
        NetworkingPlatforms.client.registerConfigurationReceiver(type, handler)
    }

    @JvmStatic
    fun <T> sendToServer(type: PacketType<T>, value: T) {
        NetworkingPlatforms.client.sendConfigurationToServer(type, value)
    }
}

interface ClientConfigurationPacketContext {
    val executor: NetworkExecutor

    fun <T> reply(packet: PacketType<T>, value: T)
}

class ClientConfigurationPacketContextImpl(
    override val executor: NetworkExecutor,
) : ClientConfigurationPacketContext {
    override fun <T> reply(packet: PacketType<T>, value: T) {
        ClientConfigurationNetworkManager.sendToServer(packet, value)
    }
}

fun interface ClientConfigurationPacketHandler<T> {
    fun handle(context: ClientConfigurationPacketContext, packet: T)
}
