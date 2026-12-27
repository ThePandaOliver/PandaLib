package dev.pandasystems.pandalib.networking.neoforge

import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.lifecycle.ServerLifecycle
import dev.pandasystems.pandalib.networking.NetworkPhase
import dev.pandasystems.pandalib.networking.PacketDirection
import dev.pandasystems.pandalib.networking.PacketType
import dev.pandasystems.pandalib.networking.PlayPacketContextImpl
import dev.pandasystems.pandalib.networking.PlayPacketHandler
import dev.pandasystems.pandalib.networking.PlayerFilter
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Player
import net.neoforged.neoforge.network.PacketDistributor
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
import net.neoforged.neoforge.network.handling.IPayloadHandler
import net.neoforged.neoforge.network.registration.PayloadRegistrar
import java.util.concurrent.ConcurrentHashMap

internal object NeoForgePlayNetworkManager {
	private val packetTypes = mutableMapOf<Identifier, PacketType<*>>()
	private val clientHandlers = ConcurrentHashMap<Identifier, IPayloadHandler<NeoForgePacketPayload>>()

	private var registrar: PayloadRegistrar? = null
	private val queuedRegistrations = mutableListOf<(PayloadRegistrar) -> Unit>()

	internal fun registerClientHandler(id: Identifier, handler: IPayloadHandler<NeoForgePacketPayload>) {
		clientHandlers[id] = handler
	}

	private val server: MinecraftServer? get() = ServerLifecycle.instance

	fun <T> sendToPlayer(player: Player, type: PacketType<T>, value: T) {
		checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
		PacketDistributor.sendToPlayer(player as ServerPlayer, payload(type, value))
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
		currentServer.playerList.players.forEach { player ->
			if (filter.matches(player)) PacketDistributor.sendToPlayer(player, payload(type, value))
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

		enqueueRegistration { reg ->
			val payloadType = NeoForgePacketPayload.type(type.id)
			val payloadCodec: StreamCodec<RegistryFriendlyByteBuf, NeoForgePacketPayload> = NeoForgePacketPayload.codec(payloadType)
			reg.playToClient(payloadType, payloadCodec) { payload, context ->
				clientHandlers[type.id]?.handle(payload, context)
			}
		}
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
		packetTypes[type.id] = type

		enqueueRegistration { reg ->
			val payloadType = NeoForgePacketPayload.type(type.id)
			val payloadCodec: StreamCodec<RegistryFriendlyByteBuf, NeoForgePacketPayload> = NeoForgePacketPayload.codec(payloadType)
			reg.playToServer(payloadType, payloadCodec) { payload, context ->
				handler.handle(
					PlayPacketContextImpl(
						player = context.player(),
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
		require(type.phase == NetworkPhase.PLAY) {
			"Packet '${type.id}' has phase ${type.phase}; expected ${NetworkPhase.PLAY}."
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
