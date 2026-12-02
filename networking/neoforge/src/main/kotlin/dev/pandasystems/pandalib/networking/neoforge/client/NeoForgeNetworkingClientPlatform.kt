package dev.pandasystems.pandalib.networking.neoforge.client

import com.google.auto.service.AutoService
import dev.pandasystems.pandalib.networking.NetworkingClientPlatform
import dev.pandasystems.pandalib.networking.PacketDirection
import dev.pandasystems.pandalib.networking.PacketType
import dev.pandasystems.pandalib.networking.client.ClientConfigurationPacketContextImpl
import dev.pandasystems.pandalib.networking.client.ClientConfigurationPacketHandler
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketContextImpl
import dev.pandasystems.pandalib.networking.client.ClientPlayPacketHandler
import dev.pandasystems.pandalib.networking.neoforge.NeoForgeConfigurationNetworkManager
import dev.pandasystems.pandalib.networking.neoforge.NeoForgePacketPayload
import dev.pandasystems.pandalib.networking.neoforge.NeoForgePlayNetworkManager
import net.minecraft.network.Connection
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket
import net.neoforged.neoforge.client.network.ClientPacketDistributor
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent

@AutoService(NetworkingClientPlatform::class)
class NeoForgeNetworkingClientPlatform : NetworkingClientPlatform {
	override fun <T> sendPlayToServer(type: PacketType<T>, value: T) {
		NeoForgePlayNetworkManager.checkRegistered(type, PacketDirection.CLIENT_TO_SERVER)
		ClientPacketDistributor.sendToServer(NeoForgePlayNetworkManager.payload(type, value))
	}

	override fun <T> registerPlayReceiver(
		type: PacketType<T>,
		handler: ClientPlayPacketHandler<T>,
	) {
		NeoForgePlayNetworkManager.checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)

		enqueueHandler { event ->
			val payloadType = NeoForgePacketPayload.type(type.id)
			event.register(payloadType) { payload, context ->
				handler.handle(
					ClientPlayPacketContextImpl(
						player = context.player(),
						executor = { task -> context.enqueueWork(task) },
					),
					type.codec.decode(payload.data)
				)
			}
		}
	}

	override fun <T> sendConfigurationToServer(type: PacketType<T>, value: T) {
		NeoForgeConfigurationNetworkManager.checkRegistered(type, PacketDirection.CLIENT_TO_SERVER)
		// ClientPacketDistributor only works in the play phase (it needs Minecraft#getConnection()),
		// so configuration packets go straight through the configuration-phase connection.
		val connection = checkNotNull(configurationConnection) {
			"No active configuration connection; configuration packets can only be sent during the configuration phase."
		}
		connection.send(ServerboundCustomPayloadPacket(NeoForgeConfigurationNetworkManager.payload(type, value)))
	}

	override fun <T> registerConfigurationReceiver(
		type: PacketType<T>,
		handler: ClientConfigurationPacketHandler<T>,
	) {
		NeoForgeConfigurationNetworkManager.checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)

		enqueueHandler { event ->
			val payloadType = NeoForgePacketPayload.type(type.id)
			event.register(payloadType) { payload, context ->
				configurationConnection = context.connection()
				handler.handle(
					ClientConfigurationPacketContextImpl(
						executor = { task -> context.enqueueWork(task) },
					),
					type.codec.decode(payload.data)
				)
			}
		}
	}

	companion object {
		@Volatile
		private var configurationConnection: Connection? = null
		private var lastEvent: RegisterClientPayloadHandlersEvent? = null
		private val queuedClientHandlers = mutableListOf<(RegisterClientPayloadHandlersEvent) -> Unit>()

		private fun enqueueHandler(action: (RegisterClientPayloadHandlersEvent) -> Unit) {
			val currentEvent = lastEvent
			if (currentEvent != null) {
				action(currentEvent)
			} else {
				synchronized(queuedClientHandlers) {
					queuedClientHandlers.add(action)
				}
			}
		}

		internal fun registrationEvent(event: RegisterClientPayloadHandlersEvent) {
			lastEvent = event
			synchronized(queuedClientHandlers) {
				queuedClientHandlers.forEach { it(event) }
				queuedClientHandlers.clear()
			}
		}
	}
}
