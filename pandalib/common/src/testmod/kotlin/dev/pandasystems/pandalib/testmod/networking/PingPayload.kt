package dev.pandasystems.pandalib.testmod.networking

import dev.pandasystems.pandalib.core.handles.id
import dev.pandasystems.pandalib.networking.*
import dev.pandasystems.pandalib.networking.codec.CborPacketCodec
import kotlinx.serialization.Serializable

@Serializable
data class PingPayload(val nonce: Long, val message: String)

@Serializable
data class PongPayload(val nonce: Long, val message: String)

object TestPackets {
    // Play Packets (In-world)
    val PLAY_PING = PacketType(
        id = id("pandalib_test", "play_ping"),
        direction = PacketDirection.SERVER_TO_CLIENT,
        codec = CborPacketCodec(PingPayload.serializer()),
        phase = NetworkPhase.PLAY
    )

    val PLAY_PONG = PacketType(
        id = id("pandalib_test", "play_pong"),
        direction = PacketDirection.CLIENT_TO_SERVER,
        codec = CborPacketCodec(PongPayload.serializer()),
        phase = NetworkPhase.PLAY
    )
}
