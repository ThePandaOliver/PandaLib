package dev.pandasystems.pandalib.networking

import dev.pandasystems.pandalib.core.platform.platformService
import dev.pandasystems.pandalib.networking.client.ClientPlayNetworkManager
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketHandler
import net.minecraft.world.entity.player.Player

fun interface PlayerFilter {
    fun matches(player: Player): Boolean
}

/**
 * Platform SPI implemented once per loader module.
 *
 * Consumers should use [PlayNetworkManager].
 */
interface NetworkingPlatform {
    fun <T> registerPlayPayload(type: PacketType<T>)

    fun <T> registerPlayReceiver(type: PacketType<T>, handler: PlayPacketHandler<T>)

    fun <T> sendToPlayer(player: Player, type: PacketType<T>, value: T)

    fun <T> broadcast(type: PacketType<T>, value: T, filter: PlayerFilter)
}

/**
 * Client-only platform SPI implemented once per loader module.
 *
 * Consumers should use [ClientPlayNetworkManager].
 */
interface NetworkingClientPlatform {
    fun <T> registerPlayReceiver(type: PacketType<T>, handler: ClientPlayPacketHandler<T>)

    fun <T> sendPlayToServer(type: PacketType<T>, value: T)
}

internal object NetworkingPlatforms {
    val common: NetworkingPlatform by platformService()
    val client: NetworkingClientPlatform by platformService()
}
