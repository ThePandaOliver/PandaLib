package dev.pandasystems.pandalib.networking

import net.minecraft.world.entity.player.Player

object PlayNetworkManager {
    @JvmStatic
    fun <T> registerPayload(type: PacketType<T>) {
        NetworkingPlatforms.common.registerPlayPayload(type)
    }

    @JvmStatic
    fun <T> register(type: PacketType<T>, handler: PlayPacketHandler<T>) {
        NetworkingPlatforms.common.registerPlayReceiver(type, handler)
    }

    @JvmStatic
    fun <T> sendToPlayer(player: Player, type: PacketType<T>, value: T) {
        NetworkingPlatforms.common.sendToPlayer(player, type, value)
    }

    @JvmStatic
    @JvmOverloads
    fun <T> broadcast(
        type: PacketType<T>,
        value: T,
        filter: PlayerFilter = PlayerFilter { true },
    ) {
        NetworkingPlatforms.common.broadcast(type, value, filter)
    }
}

interface PlayPacketContext {
    /**
     * Represents the player who sent the packet to the server.
     */
    val player: Player

    val executor: NetworkExecutor

    fun <T> reply(packet: PacketType<T>, value: T)
}

class PlayPacketContextImpl(
    override val player: Player,
    override val executor: NetworkExecutor,
) : PlayPacketContext {
    override fun <T> reply(packet: PacketType<T>, value: T) {
        PlayNetworkManager.sendToPlayer(player, packet, value)
    }
}

fun interface PlayPacketHandler<T> {
    fun handle(context: PlayPacketContext, packet: T)
}
