package dev.pandasystems.pandalib.networking.client

import dev.pandasystems.pandalib.networking.NetworkExecutor
import dev.pandasystems.pandalib.networking.NetworkingPlatforms
import dev.pandasystems.pandalib.networking.PacketType
import net.minecraft.world.entity.player.Player

object ClientPlayNetworkManager {
    @JvmStatic
    fun <T> register(type: PacketType<T>, handler: ClientPlayPacketHandler<T>) {
        NetworkingPlatforms.client.registerPlayReceiver(type, handler)
    }

    @JvmStatic
    fun <T> sendToServer(type: PacketType<T>, value: T) {
        NetworkingPlatforms.client.sendPlayToServer(type, value)
    }
}

interface ClientPlayPacketContext {
    /**
     * Represents the local client player receiving the packet.
     */
    val player: Player

    val executor: NetworkExecutor

    fun <T> reply(packet: PacketType<T>, value: T)
}

class ClientPlayPacketContextImpl(
    override val player: Player,
    override val executor: NetworkExecutor,
) : ClientPlayPacketContext {
    override fun <T> reply(packet: PacketType<T>, value: T) {
        ClientPlayNetworkManager.sendToServer(packet, value)
    }
}

fun interface ClientPlayPacketHandler<T> {
    fun handle(context: ClientPlayPacketContext, packet: T)
}
