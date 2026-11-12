package dev.pandasystems.pandalib.networking

import dev.pandasystems.pandalib.core.platform.platformService
import dev.pandasystems.pandalib.networking.client.ClientConfigurationNetworkManager
import dev.pandasystems.pandalib.networking.client.ClientConfigurationPacketHandler
import dev.pandasystems.pandalib.networking.client.ClientPlayNetworkManager
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketHandler
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener
import net.minecraft.world.entity.player.Player

fun interface PlayerFilter {
    fun matches(player: Player): Boolean
}

/**
 * Platform SPI implemented once per loader module.
 *
 * Consumers should use [PlayNetworkManager] and [ConfigurationNetworkManager].
 */
interface NetworkingPlatform {
    fun <T> registerPlayPayload(type: PacketType<T>)

    fun <T> registerPlayReceiver(type: PacketType<T>, handler: PlayPacketHandler<T>)

    fun <T> sendToPlayer(player: Player, type: PacketType<T>, value: T)

    fun <T> broadcast(type: PacketType<T>, value: T, filter: PlayerFilter)

    fun <T> registerConfigurationPayload(type: PacketType<T>)

    fun <T> registerConfigurationReceiver(type: PacketType<T>, handler: ConfigurationPacketHandler<T>)

    fun <T> sendToClient(
        listener: ServerConfigurationPacketListener,
        type: PacketType<T>,
        value: T,
    )
}

/**
 * Client-only platform SPI implemented once per loader module.
 *
 * Consumers should use [ClientPlayNetworkManager] and [ClientConfigurationNetworkManager].
 */
interface NetworkingClientPlatform {
    fun <T> registerPlayReceiver(type: PacketType<T>, handler: ClientPlayPacketHandler<T>)

    fun <T> sendPlayToServer(type: PacketType<T>, value: T)

    fun <T> registerConfigurationReceiver(type: PacketType<T>, handler: ClientConfigurationPacketHandler<T>)

    fun <T> sendConfigurationToServer(type: PacketType<T>, value: T)
}

internal object NetworkingPlatforms {
    val common: NetworkingPlatform by platformService()
    val client: NetworkingClientPlatform by platformService()
}
