package dev.pandasystems.pandalib.networking.fabric.client

import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.networking.NetworkingClientPlatform
import dev.pandasystems.pandalib.networking.PacketDirection
import dev.pandasystems.pandalib.networking.PacketType
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketContextImpl
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketHandler
import dev.pandasystems.pandalib.networking.fabric.FabricPlayNetworkManager
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking

@AutoService(NetworkingClientPlatform::class)
class FabricNetworkingClientPlatform : NetworkingClientPlatform {
    override fun <T> sendPlayToServer(type: PacketType<T>, value: T) {
        FabricPlayNetworkManager.checkRegistered(type, PacketDirection.CLIENT_TO_SERVER)
        ClientPlayNetworking.send(type.id, FabricPlayNetworkManager.encodeBuf(type, value))
    }

    override fun <T> registerPlayReceiver(
        type: PacketType<T>,
        handler: ClientPlayPacketHandler<T>,
    ) {
        FabricPlayNetworkManager.checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
        check(ClientPlayNetworking.registerGlobalReceiver(type.id) { client, _, buf, _ ->
            val bytes = buf.readByteArray(FabricPlayNetworkManager.MAX_DATA_SIZE)
            val decoded = type.codec.decode(bytes)
            client.execute {
                val player = client.player ?: return@execute
                handler.handle(
                    ClientPlayPacketContextImpl(
                        player = player,
                        executor = { task -> client.execute(task) },
                    ),
                    decoded,
                )
            }
        }) {
            "Fabric already has a clientbound receiver for packet '${type.id}'."
        }
    }
}
