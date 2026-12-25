package dev.pandasystems.pandalib.networking.forge.client

import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.networking.NetworkingClientPlatform
import dev.pandasystems.pandalib.networking.PacketDirection
import dev.pandasystems.pandalib.networking.PacketType
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketContextImpl
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketHandler
import dev.pandasystems.pandalib.networking.forge.NeoForgePlayNetworkManager
import net.minecraft.client.Minecraft

@AutoService(NetworkingClientPlatform::class)
class NeoForgeNetworkingClientPlatform : NetworkingClientPlatform {
	override fun <T> sendPlayToServer(type: PacketType<T>, value: T) {
		NeoForgePlayNetworkManager.sendToServer(type, value)
	}

	override fun <T> registerPlayReceiver(
		type: PacketType<T>,
		handler: ClientPlayPacketHandler<T>,
	) {
		NeoForgePlayNetworkManager.checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)

		NeoForgePlayNetworkManager.registerClientHandler(type.id) { payload, context ->
			val decoded = type.codec.decode(payload.data)
			context.enqueueWork {
				val player = Minecraft.getInstance().player ?: return@enqueueWork
				handler.handle(
					ClientPlayPacketContextImpl(
						player = player,
						executor = { task -> Minecraft.getInstance().execute(task) },
					),
					decoded,
				)
			}
		}
	}
}
