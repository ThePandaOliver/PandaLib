package dev.pandasystems.pandalib.networking.forge

import dev.pandasystems.pandalib.core.handles.Identifier
import dev.pandasystems.pandalib.core.lifecycle.ServerLifecycle
import dev.pandasystems.pandalib.networking.NetworkPhase
import dev.pandasystems.pandalib.networking.PacketDirection
import dev.pandasystems.pandalib.networking.PacketType
import dev.pandasystems.pandalib.networking.PlayPacketContextImpl
import dev.pandasystems.pandalib.networking.PlayPacketHandler
import dev.pandasystems.pandalib.networking.PlayerFilter
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Player
import net.minecraftforge.fml.LogicalSide
import net.minecraftforge.network.NetworkEvent
import net.minecraftforge.network.NetworkRegistry
import net.minecraftforge.network.PacketDistributor
import net.minecraftforge.network.simple.SimpleChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal object NeoForgePlayNetworkManager {
	private const val PROTOCOL_VERSION = "1"

	private val packetTypes = ConcurrentHashMap<Identifier, PacketType<*>>()
	private val serverHandlers = ConcurrentHashMap<Identifier, (NeoForgePacketPayload, NetworkEvent.Context) -> Unit>()
	private val clientHandlers = ConcurrentHashMap<Identifier, (NeoForgePacketPayload, NetworkEvent.Context) -> Unit>()
	private val initialized = AtomicBoolean(false)

	private val channel: SimpleChannel = NetworkRegistry.newSimpleChannel(
		Identifier("pandalib_networking", "main"),
		{ PROTOCOL_VERSION },
		{ it == PROTOCOL_VERSION },
		{ it == PROTOCOL_VERSION },
	)

	private val server: MinecraftServer? get() = ServerLifecycle.instance

	internal fun initialize() {
		if (!initialized.compareAndSet(false, true)) return
		channel.registerMessage(
			0,
			NeoForgePacketPayload::class.java,
			NeoForgePacketPayload::encode,
			NeoForgePacketPayload::decode,
		) { payload, contextSupplier ->
			val context = contextSupplier.get()
			if (context.direction.receptionSide == LogicalSide.SERVER) {
				serverHandlers[payload.id]?.invoke(payload, context)
			} else {
				clientHandlers[payload.id]?.invoke(payload, context)
			}
			context.packetHandled = true
		}
	}

	internal fun registerClientHandler(id: Identifier, handler: (NeoForgePacketPayload, NetworkEvent.Context) -> Unit) {
		initialize()
		clientHandlers[id] = handler
	}

	fun <T> sendToServer(type: PacketType<T>, value: T) {
		initialize()
		checkRegistered(type, PacketDirection.CLIENT_TO_SERVER)
		channel.sendToServer(payload(type, value))
	}

	fun <T> sendToPlayer(player: Player, type: PacketType<T>, value: T) {
		initialize()
		checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
		channel.send(PacketDistributor.PLAYER.with { player as ServerPlayer }, payload(type, value))
	}

	fun <T> broadcast(
		type: PacketType<T>,
		value: T,
		filter: PlayerFilter,
	) {
		initialize()
		checkRegistered(type, PacketDirection.SERVER_TO_CLIENT)
		val currentServer = checkNotNull(server) {
			"broadcast can only be called while a Minecraft server is running."
		}
		val msg = payload(type, value)
		currentServer.playerList.players.forEach { player ->
			if (filter.matches(player)) {
				channel.send(PacketDistributor.PLAYER.with { player }, msg)
			}
		}
	}

	fun <T> registerPayload(type: PacketType<T>) {
		initialize()
		require(!packetTypes.containsKey(type.id)) {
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
		initialize()
		require(!packetTypes.containsKey(type.id)) {
			"A packet is already registered with id '${type.id}'."
		}
		require(type.phase == NetworkPhase.PLAY) {
			"Packet '${type.id}' has phase ${type.phase}; expected ${NetworkPhase.PLAY}."
		}
		require(type.direction == PacketDirection.CLIENT_TO_SERVER) {
			"Packet '${type.id}' has direction ${type.direction}; expected ${PacketDirection.CLIENT_TO_SERVER}. Use ClientPlayNetworkManager.register for SERVER_TO_CLIENT handlers."
		}
		packetTypes[type.id] = type
		serverHandlers[type.id] = { payload, context ->
			val sender = context.sender
			if (sender != null) {
				handler.handle(
					PlayPacketContextImpl(
						player = sender,
						executor = { task -> context.enqueueWork(task) },
					),
					type.codec.decode(payload.data),
				)
			}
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
		NeoForgePacketPayload(type.id, type.codec.encode(value))
}
