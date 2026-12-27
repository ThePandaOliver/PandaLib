package dev.pandasystems.pandalib.networking.forge

import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.networking.NetworkingPlatform
import dev.pandasystems.pandalib.networking.PacketType
import dev.pandasystems.pandalib.networking.PlayPacketHandler
import dev.pandasystems.pandalib.networking.PlayerFilter
import net.minecraft.world.entity.player.Player

@AutoService(NetworkingPlatform::class)
class NeoForgeNetworkingPlatform : NetworkingPlatform {
    override fun <T> registerPlayPayload(type: PacketType<T>) {
        NeoForgePlayNetworkManager.registerPayload(type)
    }

    override fun <T> registerPlayReceiver(type: PacketType<T>, handler: PlayPacketHandler<T>) {
        NeoForgePlayNetworkManager.register(type, handler)
    }

    override fun <T> sendToPlayer(player: Player, type: PacketType<T>, value: T) {
        NeoForgePlayNetworkManager.sendToPlayer(player, type, value)
    }

    override fun <T> broadcast(type: PacketType<T>, value: T, filter: PlayerFilter) {
        NeoForgePlayNetworkManager.broadcast(type, value, filter)
    }
}
