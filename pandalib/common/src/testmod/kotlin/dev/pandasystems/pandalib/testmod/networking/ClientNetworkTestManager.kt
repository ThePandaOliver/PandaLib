package dev.pandasystems.pandalib.testmod.networking

import dev.pandasystems.pandalib.networking.client.ClientPlayNetworkManager

object ClientNetworkTestManager {
    fun registerClientHandlers() {
        // Client receives Play Ping -> replies with Play Pong
        ClientPlayNetworkManager.register(TestPackets.PLAY_PING) { ctx, packet ->
            println("[TestMod] Client received play ping: ${packet.message}")
            ctx.reply(TestPackets.PLAY_PONG, PongPayload(packet.nonce, "play_pong_ack"))
        }
    }
}
