package dev.pandasystems.pandalib.networking.fabric

import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.lifecycle.ServerLifecycle
import dev.pandasystems.pandalib.networking.NetworkPhase
import dev.pandasystems.pandalib.networking.PacketDirection
import dev.pandasystems.pandalib.networking.PacketType
import dev.pandasystems.pandalib.networking.PlayPacketContextImpl
import dev.pandasystems.pandalib.networking.PlayPacketHandler
import dev.pandasystems.pandalib.networking.PlayerFilter
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Player

internal object FabricPlayNetworkManager {
    const val MAX_DATA_SIZE: Int = 1_048_576

    private val server: MinecraftServer? get() = ServerLifecycle.instance
    private val packetTypes = mutableMapOf<Identifier, PacketType<*>>()

    fun <T> sendToPlayer(player: Player, type: PacketType<T>, value: T) {
        checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
        ServerPlayNetworking.send(player as ServerPlayer, type.id, encodeBuf(type, value))
    }

    fun <T> broadcast(
        type: PacketType<T>,
        value: T,
        filter: PlayerFilter,
    ) {
        checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
        val currentServer = checkNotNull(server) {
            "broadcast can only be called while a Minecraft server is running."
        }
        val bytes = type.codec.encode(value)
        require(bytes.size <= MAX_DATA_SIZE) {
            "Packet payloads cannot exceed $MAX_DATA_SIZE bytes."
        }
        currentServer.playerList.players.forEach { player ->
            if (filter.matches(player)) {
                val buf = PacketByteBufs.create()
                buf.writeByteArray(bytes)
                ServerPlayNetworking.send(player, type.id, buf)
            }
        }
    }

    fun <T> registerPayload(type: PacketType<T>) {
        require(type.id !in packetTypes) {
            "A packet is already registered with id '${type.id}'."
        }
        require(type.phase == NetworkPhase.PLAY) {
            "Packet '${type.id}' has phase ${type.phase}; expected ${NetworkPhase.PLAY}."
        }
        require(type.direction == PacketDirection.SERVER_TO_CLIENT) {
            "Packet '${type.id}' has direction ${type.direction}; expected ${PacketDirection.SERVER_TO_CLIENT}."
        }

        packetTypes[type.id] = type
    }

    fun <T> register(
        type: PacketType<T>,
        handler: PlayPacketHandler<T>,
    ) {
        require(type.id !in packetTypes) {
            "A packet is already registered with id '${type.id}'."
        }
        require(type.phase == NetworkPhase.PLAY) {
            "Packet '${type.id}' has phase ${type.phase}; expected ${NetworkPhase.PLAY}."
        }
        require(type.direction == PacketDirection.CLIENT_TO_SERVER) {
            "Packet '${type.id}' has direction ${type.direction}; expected ${PacketDirection.CLIENT_TO_SERVER}. Use ClientPlayNetworkManager.register for SERVER_TO_CLIENT handlers."
        }

        check(ServerPlayNetworking.registerGlobalReceiver(type.id) { server, player, _, buf, _ ->
            val bytes = buf.readByteArray(MAX_DATA_SIZE)
            handler.handle(
                PlayPacketContextImpl(
                    player = player,
                    executor = { task -> server.execute(task) },
                ),
                type.codec.decode(bytes),
            )
        }) {
            "Fabric already has a serverbound receiver for packet '${type.id}'."
        }
        packetTypes[type.id] = type
    }

    fun <T> checkRegistered(type: PacketType<T>, expectedDirection: PacketDirection) {
        require(type.direction == expectedDirection) {
            "Packet '${type.id}' has direction ${type.direction}; expected $expectedDirection."
        }
        require(type.phase == NetworkPhase.PLAY) {
            "Packet '${type.id}' has phase ${type.phase}; expected ${NetworkPhase.PLAY}."
        }
        check(packetTypes[type.id] === type) {
            "Packet '${type.id}' must be registered before it can be used."
        }
    }

    fun <T> encodeBuf(type: PacketType<T>, value: T): FriendlyByteBuf {
        val bytes = type.codec.encode(value)
        require(bytes.size <= MAX_DATA_SIZE) {
            "Packet payloads cannot exceed $MAX_DATA_SIZE bytes."
        }
        val buf = PacketByteBufs.create()
        buf.writeByteArray(bytes)
        return buf
    }
}
