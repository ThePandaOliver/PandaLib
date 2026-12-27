package dev.pandasystems.pandalib.networking.neoforge

import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.networking.ConfigurationPacketContextImpl
import dev.pandasystems.pandalib.networking.ConfigurationPacketHandler
import dev.pandasystems.pandalib.networking.NetworkPhase
import dev.pandasystems.pandalib.networking.PacketDirection
import dev.pandasystems.pandalib.networking.PacketType
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
import net.neoforged.neoforge.network.handling.IPayloadHandler
import net.neoforged.neoforge.network.registration.PayloadRegistrar
import java.util.concurrent.ConcurrentHashMap

internal object NeoForgeConfigurationNetworkManager {
	private val packetTypes = mutableMapOf<Identifier, PacketType<*>>()
	private val clientHandlers = ConcurrentHashMap<Identifier, IPayloadHandler<NeoForgePacketPayload>>()

	private var registrar: PayloadRegistrar? = null
	private val queuedRegistrations = mutableListOf<(PayloadRegistrar) -> Unit>()

	internal fun registerClientHandler(id: Identifier, handler: IPayloadHandler<NeoForgePacketPayload>) {
		clientHandlers[id] = handler
	}

	fun <T> sendToClient(
		listener: ServerConfigurationPacketListener,
		type: PacketType<T>,
		value: T,
	) {
		checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
		listener.send(ClientboundCustomPayloadPacket(payload(type, value)))
	}

	@Suppress("UNCHECKED_CAST")
	fun <T> registerPayload(type: PacketType<T>) {
		require(type.id !in packetTypes) {
			"A configuration packet is already registered with id '${type.id}'."
		}
		require(type.phase == NetworkPhase.CONFIGURATION) {
			"Packet '${type.id}' has phase ${type.phase}; expected ${NetworkPhase.CONFIGURATION}."
		}
		require(type.direction == PacketDirection.SERVER_TO_CLIENT) {
			"Packet '${type.id}' has direction ${type.direction}; expected ${PacketDirection.SERVER_TO_CLIENT}."
		}
		packetTypes[type.id] = type

		enqueueRegistration { reg ->
			val payloadType = NeoForgePacketPayload.type(type.id)
			val payloadCodec: StreamCodec<FriendlyByteBuf, NeoForgePacketPayload> = NeoForgePacketPayload.codec(payloadType)
			reg.configurationToClient(payloadType, payloadCodec) { payload, context ->
				clientHandlers[type.id]?.handle(payload, context)
			}
		}
	}

	@Suppress("UNCHECKED_CAST")
	fun <T> register(
		type: PacketType<T>,
		handler: ConfigurationPacketHandler<T>,
	) {
		require(type.id !in packetTypes) {
			"A configuration packet is already registered with id '${type.id}'."
		}
		require(type.phase == NetworkPhase.CONFIGURATION) {
			"Packet '${type.id}' has phase ${type.phase}; expected ${NetworkPhase.CONFIGURATION}."
		}
		require(type.direction == PacketDirection.CLIENT_TO_SERVER) {
			"Packet '${type.id}' has direction ${type.direction}; expected ${PacketDirection.CLIENT_TO_SERVER}. Use ClientConfigurationNetworkManager.register for SERVER_TO_CLIENT handlers."
		}
		packetTypes[type.id] = type

		enqueueRegistration { reg ->
			val payloadType = NeoForgePacketPayload.type(type.id)
			val payloadCodec: StreamCodec<FriendlyByteBuf, NeoForgePacketPayload> = NeoForgePacketPayload.codec(payloadType)
			reg.configurationToServer(payloadType, payloadCodec) { payload, context ->
				handler.handle(
					ConfigurationPacketContextImpl(
						listener = context.listener() as ServerConfigurationPacketListener,
						executor = { task -> context.enqueueWork(task) },
					),
					type.codec.decode(payload.data)
				)
			}
		}
	}

	private fun enqueueRegistration(action: (PayloadRegistrar) -> Unit) {
		val currentRegistrar = registrar
		if (currentRegistrar != null) {
			action(currentRegistrar)
		} else {
			synchronized(queuedRegistrations) {
				queuedRegistrations.add(action)
			}
		}
	}

	internal fun registrationEvent(event: RegisterPayloadHandlersEvent) {
		val reg = event.registrar("1")
		registrar = reg
		synchronized(queuedRegistrations) {
			queuedRegistrations.forEach { it(reg) }
			queuedRegistrations.clear()
		}
	}

	internal fun <T> checkRegistered(type: PacketType<T>, expectedDirection: PacketDirection) {
		require(type.direction == expectedDirection) {
			"Packet '${type.id}' has direction ${type.direction}; expected $expectedDirection."
		}
		require(type.phase == NetworkPhase.CONFIGURATION) {
			"Packet '${type.id}' has phase ${type.phase}; expected ${NetworkPhase.CONFIGURATION}."
		}
		check(packetTypes[type.id] === type) {
			"Packet '${type.id}' must be registered before it can be used."
		}
	}

	internal fun <T> payload(type: PacketType<T>, value: T): NeoForgePacketPayload =
		NeoForgePacketPayload(
			NeoForgePacketPayload.type(type.id),
			type.codec.encode(value)
		)
}
