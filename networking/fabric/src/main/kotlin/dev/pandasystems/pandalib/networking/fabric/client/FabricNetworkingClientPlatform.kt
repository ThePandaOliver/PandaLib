package dev.pandasystems.pandalib.networking.fabric.client

import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.networking.NetworkingClientPlatform
import dev.pandasystems.pandalib.networking.PacketDirection
import dev.pandasystems.pandalib.networking.PacketType
import dev.pandasystems.pandalib.networking.client.ClientConfigurationPacketContextImpl
import dev.pandasystems.pandalib.networking.client.ClientConfigurationPacketHandler
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketContextImpl
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketHandler
import dev.pandasystems.pandalib.networking.fabric.FabricConfigurationNetworkManager
import dev.pandasystems.pandalib.networking.fabric.FabricPacketPayload
import dev.pandasystems.pandalib.networking.fabric.FabricPlayNetworkManager
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking

@AutoService(NetworkingClientPlatform::class)
class FabricNetworkingClientPlatform : NetworkingClientPlatform {
    override fun <T> sendPlayToServer(type: PacketType<T>, value: T) {
        FabricPlayNetworkManager.checkRegistered(type, PacketDirection.CLIENT_TO_SERVER)
        ClientPlayNetworking.send(FabricPlayNetworkManager.payload(type, value))
    }

    override fun <T> registerPlayReceiver(
        type: PacketType<T>,
        handler: ClientPlayPacketHandler<T>,
    ) {
        FabricPlayNetworkManager.checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
        val payloadType = FabricPacketPayload.type(type.id)
        check(ClientPlayNetworking.registerGlobalReceiver(payloadType) { payload, context ->
            handler.handle(
                ClientPlayPacketContextImpl(
                    player = context.player(),
                    executor = { task -> context.client().execute(task) },
                ),
                type.codec.decode(payload.data),
            )
        }) {
            "Fabric already has a clientbound receiver for packet '${type.id}'."
        }
    }

    override fun <T> sendConfigurationToServer(type: PacketType<T>, value: T) {
        FabricConfigurationNetworkManager.checkRegistered(type, PacketDirection.CLIENT_TO_SERVER)
        ClientConfigurationNetworking.send(FabricConfigurationNetworkManager.payload(type, value))
    }

    override fun <T> registerConfigurationReceiver(
        type: PacketType<T>,
        handler: ClientConfigurationPacketHandler<T>,
    ) {
        FabricConfigurationNetworkManager.checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
        val payloadType = FabricPacketPayload.type(type.id)
        check(ClientConfigurationNetworking.registerGlobalReceiver(payloadType) { payload, context ->
            handler.handle(
                ClientConfigurationPacketContextImpl(
                    executor = { task -> context.client().execute(task) },
                ),
                type.codec.decode(payload.data),
            )
        }) {
            "Fabric already has a clientbound configuration receiver for packet '${type.id}'."
        }
    }
}
